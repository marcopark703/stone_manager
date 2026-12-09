package com.pantech.stonemanager.visualizer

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

/** One lamp packet: a colour and a brightness that are always inside the comfortable band. */
data class LampFrame(
    val brightness: Int,
    val red: Int,
    val green: Int,
    val blue: Int
)

/** What the UI shows about the music mood link. */
data class MoodLampTelemetry(
    val isRunning: Boolean = false,
    val mood: TempoMood = TempoMood.CALM,
    val estimatedBpm: Int = 0,
    val energy: Float = 0f,
    val isSilent: Boolean = true,
    val transitionSpeed: MoodTransitionSpeed = MoodTransitionSpeed.BALANCED,
    val currentRed: Int = 255,
    val currentGreen: Int = 176,
    val currentBlue: Int = 96,
    val currentBrightness: Int = 40,
    val packetsPerSecond: Float = 0f,
    val error: String? = null
)

/**
 * Reads the phone's own audio output mix through `Visualizer(audioSessionId = 0)`
 * (YouTube Music, Spotify, …) — no microphone — and drives the STONE lamp with a slow
 * music-mood colour instead of a strobe.
 *
 * The FFT only feeds [MusicMoodEngine]: tempo and energy decide *one* mood colour family, and
 * [MoodLampSmoother] then walks to that colour over seconds. The transition speed is chosen from
 * the measured tempo — [MoodTransitionSpeed] — so a candle song fades over 5.5 s and a neon song
 * over 1.3 s. Frames are dispatched at most once per [MoodTransitionSpeed.dispatchIntervalMs],
 * only when the smoothed value actually changed, and never with brightness 0 or an abrupt jump.
 * When the room goes quiet the lamp holds its last colour and no packets are sent at all.
 */
class StoneAudioVisualizer(
    private val onDispatchLampFrame: suspend (LampFrame) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var visualizer: Visualizer? = null
    private var dispatchLoopJob: Job? = null

    private val engine = MusicMoodEngine()
    private val smoother = MoodLampSmoother()

    /** The user's mood lamp brightness the music mood is anchored to. */
    @Volatile private var lastTransition: MoodTransitionSpeed = MoodTransitionSpeed.BALANCED
    @Volatile private var baseBrightness: Int = 40

    private val _telemetry = MutableStateFlow(MoodLampTelemetry())
    val telemetry: StateFlow<MoodLampTelemetry> = _telemetry.asStateFlow()

    @Volatile private var latestReading: LatestReading? = null

    private var lastDispatchAtMs = 0L
    private var lastSmoothingAtMs = 0L
    private var sentCountWindowStartMs = 0L
    private var sentCountInWindow = 0
    private var lastSentColor: Rgb? = null
    private var lastSentBrightness = -1

    /** Wraps the last reading so the dispatch loop can pick it up from another thread. */
    private data class LatestReading(val reading: MoodReading)

    fun setBaseBrightness(brightness: Int) {
        baseBrightness = brightness.coerceIn(MoodBrightness.MIN, 100)
    }

    /** First shallow step of the mood link: seeds from the user's current lamp colour. */
    fun setSeedColor(r: Int, g: Int, b: Int) {
        smoother.snap(Rgb(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255)), baseBrightness)
    }

    fun start(seedColor: Rgb = Rgb.DEFAULT_WARM): Boolean {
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

            val now = System.currentTimeMillis()
            engine.reset(now)
            smoother.snap(seedColor, baseBrightness)
            latestReading = null
            lastSentColor = null
            lastSentBrightness = -1
            lastDispatchAtMs = now
            lastSmoothingAtMs = now
            sentCountWindowStartMs = now
            sentCountInWindow = 0

            _telemetry.value = MoodLampTelemetry(
                isRunning = true,
                mood = TempoMood.CALM,
                transitionSpeed = lastTransition,
                currentRed = seedColor.red,
                currentGreen = seedColor.green,
                currentBlue = seedColor.blue,
                currentBrightness = smoother.currentBrightness(),
                isSilent = true,
                error = null
            )
            startDispatchLoop()
            true
        } catch (t: Throwable) {
            val reason = t.message?.takeIf { it.isNotBlank() } ?: "권한 또는 세션 제한"
            _telemetry.value = MoodLampTelemetry(
                isRunning = false,
                transitionSpeed = lastTransition,
                error = "음악 무드 연동 시작 실패: $reason"
            )
            false
        }
    }

    fun stop() {
        dispatchLoopJob?.cancel()
        dispatchLoopJob = null
        try {
            visualizer?.enabled = false
            visualizer?.release()
        } catch (_: Throwable) {
        }
        visualizer = null
        latestReading = null
        lastSentColor = null
        lastSentBrightness = -1
        engine.reset()
        _telemetry.value = _telemetry.value.copy(
            isRunning = false,
            packetsPerSecond = 0f,
            isSilent = true
        )
    }

    /**
     * Owns all lamp emission: one slow step per [MoodTransitionSpeed.dispatchIntervalMs], with the
     * fade duration that the current tempo picked.
     */
    private fun startDispatchLoop() {
        dispatchLoopJob = scope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                val reading = latestReading?.reading
                val transition = reading?.let { MoodTransitionSpeed.forMood(it.mood) } ?: lastTransition

                if (reading != null && now - lastDispatchAtMs >= transition.dispatchIntervalMs) {
                    lastTransition = transition
                    if (reading.isSilent) {
                        // Quiet: keep the lamp exactly as it is and send nothing.
                        lastSentColor = null
                        lastSentBrightness = -1
                        _telemetry.value = _telemetry.value.copy(isSilent = true)
                    } else {
                        val dt = (now - lastSmoothingAtMs).coerceIn(1L, 4_000L)
                        val targetBrightness = MoodBrightness.target(baseBrightness, reading.energy)
                        val lamp = smoother.step(
                            targetColor = reading.targetColor,
                            targetBrightness = targetBrightness,
                            dtMs = dt,
                            fadeMs = transition.fadeMs
                        )
                        val color = lamp.color
                        if (color != lastSentColor || lamp.brightness != lastSentBrightness) {
                            lastSentColor = color
                            lastSentBrightness = lamp.brightness
                            onDispatchLampFrame(
                                LampFrame(
                                    brightness = lamp.brightness,
                                    red = color.red,
                                    green = color.green,
                                    blue = color.blue
                                )
                            )
                            sentCountInWindow++
                        }
                        _telemetry.value = _telemetry.value.copy(
                            isRunning = true,
                            mood = reading.mood,
                            estimatedBpm = reading.bpm,
                            energy = reading.energy,
                            isSilent = false,
                            transitionSpeed = transition,
                            currentRed = color.red,
                            currentGreen = color.green,
                            currentBlue = color.blue,
                            currentBrightness = lamp.brightness
                        )
                    }
                    lastDispatchAtMs = now
                    lastSmoothingAtMs = now
                }

                val elapsed = now - sentCountWindowStartMs
                if (elapsed >= 1_000L) {
                    _telemetry.value = _telemetry.value.copy(
                        packetsPerSecond = sentCountInWindow * 1000f / elapsed.coerceAtLeast(1L)
                    )
                    sentCountInWindow = 0
                    sentCountWindowStartMs = now
                }

                delay(TICK_MS)
            }
        }
    }

    private fun processFft(fft: ByteArray, samplingRateMilliHz: Int) {
        if (fft.size < 8) return
        val srHz = (samplingRateMilliHz / 1000f).coerceAtLeast(8000f)
        val n = fft.size
        val binHz = srHz / n

        // Per-bin magnitudes of 40~300 Hz: the spectral-flux beat detector works on these.
        val lowBands = ArrayList<Float>(16)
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
            if (freq >= LOW_BAND_MIN_HZ && freq <= LOW_BAND_MAX_HZ) {
                lowBands.add(mag.coerceIn(0f, 2f))
            }
            when {
                // Bass band: used for the energy reading and as the fallback onset source.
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

        val rawBass = (if (bassBins > 0) bassSum / bassBins else 0f).coerceIn(0f, 1.5f)
        val rawMid = (if (midBins > 0) midSum / midBins else 0f).coerceIn(0f, 1.5f)
        val rawHigh = (if (highBins > 0) highSum / highBins else 0f).coerceIn(0f, 1.5f)

        val reading = engine.onFftFrame(
            bass = rawBass,
            mid = rawMid,
            high = rawHigh,
            nowMs = System.currentTimeMillis(),
            lowBands = lowBands.toFloatArray()
        )
        latestReading = LatestReading(reading)

        _telemetry.value = _telemetry.value.copy(
            isRunning = true,
            mood = reading.mood,
            estimatedBpm = reading.bpm,
            energy = reading.energy,
            isSilent = reading.isSilent,
            transitionSpeed = reading.transition
        )
    }

    private companion object {
        const val LOW_BAND_MIN_HZ = 40f
        const val LOW_BAND_MAX_HZ = 300f
        const val BASS_BAND_HZ = 250f
        const val MID_BAND_HZ = 2000f
        const val HIGH_BAND_HZ = 8000f
        const val TICK_MS = 100L
    }
}
