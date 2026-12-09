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

data class VisualizerTelemetry(
    val isRunning: Boolean = false,
    val bassEnergy: Float = 0f,
    val midEnergy: Float = 0f,
    val highEnergy: Float = 0f,
    val isBeat: Boolean = false,
    val currentRed: Int = 255,
    val currentGreen: Int = 180,
    val currentBlue: Int = 110,
    val currentBrightness: Int = 50,
    val packetsPerSecond: Float = 0f,
    val error: String? = null
)

private data class DelayedFrame(
    val emitAtMs: Long,
    val r: Int,
    val g: Int,
    val b: Int,
    val brightness: Int
)

/**
 * Captures internal device audio output mix via `Visualizer(audioSessionId = 0)`
 * (YouTube Music, Spotify, etc., without microphone input), extracts low-bass beat energy,
 * applies smooth HSV/RGB color interpolation, enforces 120-200ms BT SPP throttling,
 * and compensates for Bluetooth A2DP latency via a timestamped delay buffer.
 */
class StoneAudioVisualizer(
    private val onDispatchLampFrame: suspend (brightness: Int, r: Int, g: Int, b: Int) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var visualizer: Visualizer? = null
    private var dispatchLoopJob: Job? = null

    @Volatile var throttleMs: Int = 150
    @Volatile var latencyOffsetMs: Int = 140
    @Volatile var sensitivity: Float = 1.2f

    private val _telemetry = MutableStateFlow(VisualizerTelemetry())
    val telemetry: StateFlow<VisualizerTelemetry> = _telemetry.asStateFlow()

    private val frameQueue = ArrayDeque<DelayedFrame>()
    private val queueLock = Any()

    // Exponentially smoothed signal state
    private var avgBass = 0.08f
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
            startDispatchLoop()
            _telemetry.value = _telemetry.value.copy(isRunning = true, error = null)
            true
        } catch (t: Throwable) {
            _telemetry.value = VisualizerTelemetry(
                isRunning = false,
                error = "오디오 비주얼라이저 시작 실패: ${t.message ?: "권한 또는 세션 제한"}"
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
        _telemetry.value = _telemetry.value.copy(isRunning = false, packetsPerSecond = 0f)
    }

    private fun startDispatchLoop() {
        dispatchLoopJob = scope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                val minInterval = throttleMs.coerceIn(120, 200).toLong()
                var candidate: DelayedFrame? = null

                synchronized(queueLock) {
                    // Drain any expired frames; keep the most recent due frame to drop stale backlog
                    while (frameQueue.isNotEmpty() && frameQueue.first().emitAtMs <= now) {
                        candidate = frameQueue.removeFirst()
                    }
                }

                val frame = candidate
                if (frame != null && now - lastPacketSentAtMs >= minInterval) {
                    lastPacketSentAtMs = now
                    onDispatchLampFrame(frame.brightness, frame.r, frame.g, frame.b)
                    sentCountInWindow++
                }

                val windowElapsed = now - sentCountWindowStartMs
                if (windowElapsed >= 1000L) {
                    val pps = sentCountInWindow * 1000f / windowElapsed.coerceAtLeast(1L)
                    sentCountInWindow = 0
                    sentCountWindowStartMs = now
                    _telemetry.value = _telemetry.value.copy(packetsPerSecond = pps)
                }

                delay(20L)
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
                freq <= 180f -> {
                    bassSum += mag
                    bassBins++
                }
                freq <= 1800f -> {
                    midSum += mag
                    midBins++
                }
                freq <= 8000f -> {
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

        avgBass = avgBass * 0.94f + rawBass * 0.06f
        val isBeat = rawBass > (avgBass * 1.42f).coerceAtLeast(0.18f)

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

        val now = System.currentTimeMillis()
        // Positive latencyOffsetMs delays lamp emission so A2DP audio & lamp arrive in sync.
        val emitDelay = latencyOffsetMs.coerceAtLeast(0).toLong()
        synchronized(queueLock) {
            if (frameQueue.size > 48) {
                frameQueue.removeFirst()
            }
            frameQueue.addLast(
                DelayedFrame(
                    emitAtMs = now + emitDelay,
                    r = r,
                    g = g,
                    b = b,
                    brightness = bright
                )
            )
        }

        _telemetry.value = _telemetry.value.copy(
            isRunning = true,
            bassEnergy = smoothBass,
            midEnergy = smoothMid,
            highEnergy = smoothHigh,
            isBeat = isBeat,
            currentRed = r,
            currentGreen = g,
            currentBlue = b,
            currentBrightness = bright
        )
    }
}
