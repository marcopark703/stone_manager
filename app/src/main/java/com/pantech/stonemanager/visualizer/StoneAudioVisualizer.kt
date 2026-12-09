package com.pantech.stonemanager.visualizer

import android.graphics.Color
import android.media.audiofx.Visualizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

/** How the visualizer drives the lamp. */
enum class VisualizerMode(val labelKo: String, val descriptionKo: String) {
    /** Lamp stays dark and flashes once per kick/bass beat (2 packets per beat). Default. */
    BEAT_PULSE(
        "베이스 비트 펄스",
        "평소에는 꺼져 있고 저음 쿵쿵에 맞춰 짧게 점등됩니다. 패킷이 적어 BT 부하·딜레이가 가장 적습니다."
    ),

    /** Continuous smoothed HSV/RGB interpolation; lamp breathes and drifts with the music. */
    SMOOTH(
        "부드러운 흐름",
        "색과 밝기를 120~200ms 간격으로 계속 보간해 천천히 흐릅니다. 패킷이 많아 끊김이 생길 수 있습니다."
    );

    companion object {
        fun fromKey(key: String?): VisualizerMode =
            entries.firstOrNull { it.name == key } ?: BEAT_PULSE
    }
}

/** What kind of lamp frame is being dispatched, so the manager can treat pulse off-frames specially. */
enum class LampFrameKind {
    /** Continuous interpolated frame (SMOOTH mode). */
    SMOOTH,

    /** One pulse: lamp on with the pulse color. */
    PULSE_ON,

    /** One pulse end: lamp fully dark. */
    PULSE_OFF
}

data class LampFrame(
    val brightness: Int,
    val red: Int,
    val green: Int,
    val blue: Int,
    val kind: LampFrameKind
)

data class VisualizerTelemetry(
    val isRunning: Boolean = false,
    val mode: VisualizerMode = VisualizerMode.BEAT_PULSE,
    val bassEnergy: Float = 0f,
    val midEnergy: Float = 0f,
    val highEnergy: Float = 0f,
    val isBeat: Boolean = false,
    val isLit: Boolean = false,
    val estimatedBpm: Int = 0,
    val currentRed: Int = 255,
    val currentGreen: Int = 180,
    val currentBlue: Int = 110,
    val currentBrightness: Int = 50,
    val packetsPerSecond: Float = 0f,
    val error: String? = null
)

private data class DelayedFrame(
    val emitAtMs: Long,
    val brightness: Int,
    val r: Int,
    val g: Int,
    val b: Int,
    val kind: LampFrameKind
)

/**
 * Captures internal device audio output mix via `Visualizer(audioSessionId = 0)`
 * (YouTube Music, Spotify, etc., without microphone input) and drives the STONE lamp.
 *
 * Two modes:
 *  - [VisualizerMode.BEAT_PULSE] (default): the lamp stays dark and one ON + one OFF packet pair is
 *    sent per detected kick/bass peak (20~250 Hz), with a 240ms cooldown and a 95ms on-time.
 *    Nothing is sent while no beat is detected, which keeps the BT 4.2 SPP link free.
 *  - [VisualizerMode.SMOOTH]: the previous behaviour, continuous smoothed HSV/RGB interpolation
 *    throttled to 120~200ms.
 *
 * Both modes compensate the Bluetooth A2DP latency with a timestamped delay buffer
 * ([latencyOffsetMs]) so the flash lands on the beat the listener hears.
 */
class StoneAudioVisualizer(
    private val onDispatchLampFrame: suspend (LampFrame) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var visualizer: Visualizer? = null
    private var dispatchLoopJob: Job? = null

    @Volatile var throttleMs: Int = 150
    @Volatile var latencyOffsetMs: Int = 140
    @Volatile var sensitivity: Float = 1.2f

    /** Current driving mode. Change through [setMode] so the pending queue is cleared. */
    @Volatile var mode: VisualizerMode = VisualizerMode.BEAT_PULSE
        private set

    // Pulse ON colour/brightness: follows the user's mood lamp colour and brightness.
    @Volatile private var pulseRed: Int = 255
    @Volatile private var pulseGreen: Int = 180
    @Volatile private var pulseBlue: Int = 110
    @Volatile private var pulseBrightness: Int = 80

    private val beatDetector = BeatPulseDetector()

    private val _telemetry = MutableStateFlow(VisualizerTelemetry())
    val telemetry: StateFlow<VisualizerTelemetry> = _telemetry.asStateFlow()

    private val frameQueue = ArrayDeque<DelayedFrame>()
    private val queueLock = Any()

    // Exponentially smoothed signal state (display meters + SMOOTH mode)
    private var smoothBass = 0f
    private var smoothMid = 0f
    private var smoothHigh = 0f
    private var currentHue = 28f
    private var smoothR = 255f
    private var smoothG = 180f
    private var smoothB = 110f
    private var smoothBrightness = 50f

    private var lastPacketSentAtMs = 0L
    private var sentCountWindowStartMs = 0L
    private var sentCountInWindow = 0

    private var lastPulseAtMs = 0L
    private val recentPulseTimes = ArrayDeque<Long>()
    private var smoothAverageBass = 0.08f

    fun setMode(newMode: VisualizerMode) {
        if (mode == newMode) return
        mode = newMode
        synchronized(queueLock) { frameQueue.clear() }
        beatDetector.reset()
        smoothBass = 0f
        smoothMid = 0f
        smoothHigh = 0f
        smoothAverageBass = 0.08f
        lastPulseAtMs = 0L
        recentPulseTimes.clear()
        _telemetry.value = _telemetry.value.copy(mode = newMode, isBeat = false, isLit = false)
    }

    /** Pulse ON colour: falls back to the user's mood lamp colour. */
    fun setPulseColor(r: Int, g: Int, b: Int) {
        pulseRed = r.coerceIn(0, 255)
        pulseGreen = g.coerceIn(0, 255)
        pulseBlue = b.coerceIn(0, 255)
    }

    fun setPulseBrightness(brightness: Int) {
        // Keep the flash visible even when the user keeps the mood lamp dim.
        pulseBrightness = brightness.coerceIn(PULSE_MIN_BRIGHTNESS, 100)
    }

    fun start(): Boolean {
        stop()
        return try {
            val v = Visualizer(0).apply {
                enabled = false
                captureSize = Visualizer.getCaptureSizeRange()[1].coerceAtMost(1024)
                scalingMode = Visualizer.SCALING_MODE_NORMALIZED
                measurementMode = Visualizer.MEASUREMENT_MODE_NONE
                setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(
                            vis: Visualizer?,
                            waveform: ByteArray?,
                            samplingRate: Int
                        ) = Unit

                        override fun onFftDataCapture(
                            vis: Visualizer?,
                            fft: ByteArray?,
                            samplingRate: Int
                        ) {
                            if (fft != null) {
                                processFft(fft, samplingRate)
                            }
                        }
                    },
                    (Visualizer.getMaxCaptureRate() / 2).coerceIn(8_000, 20_000),
                    false,
                    true
                )
                enabled = true
            }
            visualizer = v
            lastPacketSentAtMs = 0L
            sentCountWindowStartMs = System.currentTimeMillis()
            sentCountInWindow = 0
            beatDetector.reset()
            smoothAverageBass = 0.08f
            lastPulseAtMs = 0L
            recentPulseTimes.clear()
            _telemetry.value = _telemetry.value.copy(
                isRunning = true,
                mode = mode,
                error = null,
                isBeat = false,
                isLit = false
            )
            startDispatchLoop()
            true
        } catch (t: Throwable) {
            val reason = t.message?.takeIf { it.isNotBlank() } ?: "권한 또는 세션 제한"
            _telemetry.value = VisualizerTelemetry(
                isRunning = false,
                mode = mode,
                error = "오디오 비주얼라이저 시작 실패: $reason"
            )
            false
        }
    }

    fun stop() {
        dispatchLoopJob?.cancel()
        dispatchLoopJob = null
        synchronized(queueLock) {
            frameQueue.clear()
        }
        try {
            visualizer?.enabled = false
            visualizer?.release()
        } catch (_: Throwable) {
        }
        visualizer = null
        beatDetector.reset()
        lastPulseAtMs = 0L
        recentPulseTimes.clear()
        _telemetry.value = _telemetry.value.copy(
            isRunning = false,
            packetsPerSecond = 0f,
            isBeat = false,
            isLit = false
        )
    }

    private fun startDispatchLoop() {
        dispatchLoopJob = scope.launch {
            while (isActive) {
                val pulseMode = mode == VisualizerMode.BEAT_PULSE
                val now = System.currentTimeMillis()
                // PULSE frames are a matched ON/OFF pair: honour their schedule instead of the
                // SMOOTH throttle, only bounding the gap so two packets never collide.
                val minInterval = if (pulseMode) {
                    PULSE_PACKET_GAP_MS
                } else {
                    throttleMs.coerceIn(120, 200).toLong()
                }

                var frame: DelayedFrame? = null
                synchronized(queueLock) {
                    if (pulseMode) {
                        val head = frameQueue.firstOrNull()
                        if (head != null && head.emitAtMs <= now && now - lastPacketSentAtMs >= minInterval) {
                            frame = frameQueue.removeFirst()
                        }
                    } else {
                        // Drain expired frames; keep only the most recent one to drop stale backlog.
                        while (frameQueue.isNotEmpty() && frameQueue.first().emitAtMs <= now) {
                            frame = frameQueue.removeFirst()
                        }
                    }
                }

                val outgoing = frame
                if (outgoing != null && now - lastPacketSentAtMs >= minInterval) {
                    lastPacketSentAtMs = now
                    onDispatchLampFrame(
                        LampFrame(
                            brightness = outgoing.brightness,
                            red = outgoing.r,
                            green = outgoing.g,
                            blue = outgoing.b,
                            kind = outgoing.kind
                        )
                    )
                    sentCountInWindow++
                }

                val windowElapsed = now - sentCountWindowStartMs
                if (windowElapsed >= 1000L) {
                    val pps = sentCountInWindow * 1000f / windowElapsed.coerceAtLeast(1L)
                    sentCountInWindow = 0
                    sentCountWindowStartMs = now
                    _telemetry.value = _telemetry.value.copy(packetsPerSecond = pps)
                }

                delay(if (pulseMode) 8L else 20L)
            }
        }
    }

    private fun processFft(fft: ByteArray, samplingRateMilliHz: Int) {
        if (fft.size < 8) return
        val srHz = (samplingRateMilliHz / 1000f).coerceAtLeast(8000f)
        val n = fft.size
        val binHz = srHz / n

        var bassSum = 0f
        var bassBins = 0
        var midSum = 0f
        var midBins = 0
        var highSum = 0f
        var highBins = 0

        val maxK = n / 2
        for (k in 1 until maxK) {
            val re = fft[2 * k].toFloat()
            val im = fft[2 * k + 1].toFloat()
            val mag = hypot(re, im) / 128f
            val freq = k * binHz
            when {
                // Bass / kick band used for the beat pulse (matches the UI label 20~250 Hz)
                freq <= BASS_BAND_HZ -> {
                    bassSum += mag
                    bassBins++
                }
                freq <= MID_BAND_HZ -> {
                    midSum += mag
                    midBins++
                }
                freq <= HIGH_BAND_HZ -> {
                    highSum += mag
                    highBins++
                }
            }
        }

        val rawBass = ((if (bassBins > 0) bassSum / bassBins else 0f) * sensitivity).coerceIn(0f, 1.5f)
        val rawMid = ((if (midBins > 0) midSum / midBins else 0f) * sensitivity).coerceIn(0f, 1.5f)
        val rawHigh = ((if (highBins > 0) highSum / highBins else 0f) * sensitivity).coerceIn(0f, 1.5f)

        smoothBass = smoothBass * 0.55f + rawBass.coerceAtMost(1f) * 0.45f
        smoothMid = smoothMid * 0.65f + rawMid.coerceAtMost(1f) * 0.35f
        smoothHigh = smoothHigh * 0.65f + rawHigh.coerceAtMost(1f) * 0.35f

        when (mode) {
            VisualizerMode.BEAT_PULSE -> processBeatPulse(rawBass)
            VisualizerMode.SMOOTH -> processSmooth(rawBass)
        }
    }

    /** Beat mode: dark most of the time, one ON + one OFF packet pair per kick. */
    private fun processBeatPulse(rawBass: Float) {
        val now = System.currentTimeMillis()
        val fired = beatDetector.onBass(rawBass, now)
        if (fired) {
            lastPulseAtMs = now
            recentPulseTimes.addLast(now)
            while (recentPulseTimes.size > BPM_SAMPLE_COUNT) recentPulseTimes.removeFirst()
            enqueuePulse(now)
        }

        val litNow = fired || (now - lastPulseAtMs) in 0 until PULSE_ON_MS

        _telemetry.value = _telemetry.value.copy(
            isRunning = true,
            mode = VisualizerMode.BEAT_PULSE,
            bassEnergy = smoothBass,
            midEnergy = smoothMid,
            highEnergy = smoothHigh,
            isBeat = litNow,
            isLit = litNow,
            estimatedBpm = estimateBpm(),
            currentRed = pulseRed,
            currentGreen = pulseGreen,
            currentBlue = pulseBlue,
            currentBrightness = if (litNow) pulseBrightness else 0
        )
    }

    /** SMOOTH mode: continuous colour/brightness interpolation, throttled by the SPP slider. */
    private fun processSmooth(rawBass: Float) {
        val now = System.currentTimeMillis()
        val isBeat = rawBass > (smoothAverageBass * 1.42f).coerceAtLeast(0.18f)
        smoothAverageBass = smoothAverageBass * 0.94f + rawBass * 0.06f

        // Advance hue gently on beats and spectral balance so colors feel organic rather than strobe
        val hueStep = if (isBeat) 22f else 1.8f + smoothHigh * 3.5f
        currentHue = (currentHue + hueStep) % 360f

        val saturation = (0.62f + smoothMid * 0.35f).coerceIn(0.45f, 0.96f)
        val value = (0.65f + smoothBass * 0.35f).coerceIn(0.45f, 1f)
        val targetRgb = Color.HSVToColor(floatArrayOf(currentHue, saturation, value))

        val tr = Color.red(targetRgb).toFloat()
        val tg = Color.green(targetRgb).toFloat()
        val tb = Color.blue(targetRgb).toFloat()

        // Smooth RGB interpolation to prevent jarring jumps under 120-200ms SPP throttling
        val alpha = if (isBeat) 0.42f else 0.22f
        smoothR += (tr - smoothR) * alpha
        smoothG += (tg - smoothG) * alpha
        smoothB += (tb - smoothB) * alpha

        val targetBright = (22f + smoothBass * 78f + if (isBeat) 12f else 0f).coerceIn(15f, 100f)
        smoothBrightness += (targetBright - smoothBrightness) * 0.38f

        val r = smoothR.roundToInt().coerceIn(0, 255)
        val g = smoothG.roundToInt().coerceIn(0, 255)
        val b = smoothB.roundToInt().coerceIn(0, 255)
        val bright = smoothBrightness.roundToInt().coerceIn(10, 100)

        // Positive latencyOffsetMs delays lamp emission so A2DP audio & lamp arrive in sync.
        val emitAt = now + latencyOffsetMs.toLong()
        synchronized(queueLock) {
            while (frameQueue.size > 48) {
                frameQueue.removeFirst()
            }
            frameQueue.addLast(
                DelayedFrame(
                    emitAtMs = emitAt,
                    brightness = bright,
                    r = r,
                    g = g,
                    b = b,
                    kind = LampFrameKind.SMOOTH
                )
            )
        }

        _telemetry.value = _telemetry.value.copy(
            isRunning = true,
            mode = VisualizerMode.SMOOTH,
            bassEnergy = smoothBass,
            midEnergy = smoothMid,
            highEnergy = smoothHigh,
            isBeat = isBeat,
            isLit = true,
            currentRed = r,
            currentGreen = g,
            currentBlue = b,
            currentBrightness = bright
        )
    }

    /**
     * Queues the ON frame at the (latency compensated) beat time and the OFF frame one [PULSE_ON_MS]
     * later, so exactly two packets are sent per kick regardless of audio frame rate.
     */
    private fun enqueuePulse(beatAtMs: Long) {
        val emitAt = beatAtMs + latencyOffsetMs.toLong()
        synchronized(queueLock) {
            // A backlog this large means the link is stalling; start clean so the lamp cannot be
            // left lit by a dropped OFF frame for more than one beat.
            if (frameQueue.size > MAX_PULSE_QUEUE) {
                frameQueue.clear()
            }
            frameQueue.addLast(
                DelayedFrame(
                    emitAtMs = emitAt,
                    brightness = pulseBrightness,
                    r = pulseRed,
                    g = pulseGreen,
                    b = pulseBlue,
                    kind = LampFrameKind.PULSE_ON
                )
            )
            frameQueue.addLast(
                DelayedFrame(
                    emitAtMs = emitAt + PULSE_ON_MS,
                    brightness = 0,
                    r = 0,
                    g = 0,
                    b = 0,
                    kind = LampFrameKind.PULSE_OFF
                )
            )
        }
    }

    /** Rough tempo of the detected kicks, for the UI readout. */
    private fun estimateBpm(): Int {
        if (recentPulseTimes.size < 2) return 0
        val intervals = recentPulseTimes.zipWithNext { a, b -> (b - a).toFloat() }.sorted()
        val median = intervals[intervals.size / 2]
        if (median <= 0f) return 0
        return (60_000f / median).roundToInt().coerceIn(30, 240)
    }

    private companion object {
        const val BASS_BAND_HZ = 250f
        const val MID_BAND_HZ = 2000f
        const val HIGH_BAND_HZ = 8000f

        /** How long one pulse stays lit (80~110ms window from the brief). */
        const val PULSE_ON_MS = 95L

        /** Minimum gap between two lamp packets in pulse mode (ON -> OFF is 95ms). */
        const val PULSE_PACKET_GAP_MS = 90L

        const val PULSE_MIN_BRIGHTNESS = 35
        const val MAX_PULSE_QUEUE = 32
        const val BPM_SAMPLE_COUNT = 6
    }
}
