package com.pantech.stonemanager.visualizer

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt

/** 8-bit RGB triple, kept free of Android types so the mood logic can be unit tested on the JVM. */
data class Rgb(val red: Int, val green: Int, val blue: Int) {
    fun distanceTo(other: Rgb): Int =
        abs(red - other.red) + abs(green - other.green) + abs(blue - other.blue)

    companion object {
        /** Warm amber shown before the first frame from the music arrives. */
        val DEFAULT_WARM = Rgb(255, 176, 96)
    }
}

/**
 * The three tempo moods the lamp follows.
 *
 * Each mood owns a small palette of neighbouring colours. The lamp slowly travels along that
 * palette (see [MoodTempoRules.paletteColor]) instead of jumping to a single flat RGB value, so
 * the light keeps moving gently like the STONE's own presets while never leaving the mood's
 * family of colours.
 */
enum class TempoMood(
    val labelKo: String,
    val tempoLabelKo: String,
    val descriptionKo: String,
    val bpmHint: String,
    val palette: List<Rgb>
) {
    CALM(
        labelKo = "잔잔함",
        tempoLabelKo = "느림",
        descriptionKo = "따뜻한 앰버에서 딥 블루로",
        bpmHint = "~85 BPM 이하",
        palette = listOf(
            Rgb(255, 170, 88),   // #FFAA58 warm amber
            Rgb(96, 124, 214),   // #607CD6 deep blue
            Rgb(255, 198, 132)   // #FFC684 soft apricot
        )
    ),
    GROOVE(
        labelKo = "그루브",
        tempoLabelKo = "중간",
        descriptionKo = "에메랄드 · 시안 · 바이올렛",
        bpmHint = "85~120 BPM",
        palette = listOf(
            Rgb(62, 214, 158),   // #3ED69E emerald
            Rgb(66, 186, 255),   // #42BAFF cyan
            Rgb(150, 124, 255)   // #967CFF violet
        )
    ),
    UPTEMPO(
        labelKo = "업템포",
        tempoLabelKo = "빠름",
        descriptionKo = "마젠타 · 코랄 레드",
        bpmHint = "120 BPM 이상",
        palette = listOf(
            Rgb(255, 74, 158),   // #FF4A9E magenta
            Rgb(255, 108, 92),   // #FF6C5C coral red
            Rgb(206, 86, 214)    // #CE56D6 orchid
        )
    );

    companion object {
        fun fromKey(key: String?): TempoMood = entries.firstOrNull { it.name == key } ?: CALM
    }
}

/** How slowly the lamp is allowed to drift to a new mood colour. */
enum class MoodFadeSpeed(
    val labelKo: String,
    val hintKo: String,
    val fadeMs: Long,
    val dispatchIntervalMs: Long
) {
    SLOW("느리게", "약 6초에 걸쳐 서서히 섞임 · 패킷 0.9초 간격", 6_000L, 900L),
    BALANCED("보통", "약 2.6초에 걸쳐 바뀜 · 패킷 0.6초 간격", 2_600L, 600L);

    companion object {
        fun fromKey(key: String?): MoodFadeSpeed = entries.firstOrNull { it.name == key } ?: BALANCED
    }
}

/** Tempo/energy → mood rules, split out so they can be tested without Android. */
object MoodTempoRules {
    const val CALM_MAX_BPM = 85
    const val GROOVE_MAX_BPM = 120

    /** Energy thresholds used when no kick tempo can be measured yet. */
    private const val GROOVE_ENERGY = 0.30f
    private const val UPTEMPO_ENERGY = 0.55f

    fun moodFor(bpm: Int, energy: Float): TempoMood {
        val level = energy.coerceIn(0f, 1f)
        if (bpm <= 0) {
            return when {
                level >= UPTEMPO_ENERGY -> TempoMood.UPTEMPO
                level >= GROOVE_ENERGY -> TempoMood.GROOVE
                else -> TempoMood.CALM
            }
        }
        return when {
            bpm <= CALM_MAX_BPM -> TempoMood.CALM
            bpm <= GROOVE_MAX_BPM -> TempoMood.GROOVE
            else -> TempoMood.UPTEMPO
        }
    }

    /**
     * Folds a raw kick-interval tempo into the 70~180 BPM band. Half/double-time mistakes are
     * common when only bass kicks are measured, so 45 BPM becomes 90 and 200 becomes 100.
     */
    fun foldBpm(rawBpm: Float): Int {
        if (rawBpm.isNaN() || rawBpm <= 0f) return 0
        var bpm = rawBpm
        while (bpm < 70f) bpm *= 2f
        while (bpm > 180f) bpm /= 2f
        return bpm.roundToInt().coerceIn(1, 240)
    }

    /**
     * Colour at [phase] (0..1) along the mood palette. The palette wraps, and each segment is
     * cosine eased so the lamp glides through the hues with no visible step at a segment edge.
     */
    fun paletteColor(mood: TempoMood, phase: Float): Rgb {
        val palette = mood.palette
        if (palette.size == 1) return palette[0]
        val wrapped = ((phase % 1f) + 1f) % 1f
        val scaled = wrapped * palette.size
        val index = scaled.toInt().coerceIn(0, palette.size - 1)
        val next = (index + 1) % palette.size
        val t = scaled - index
        val eased = ((1f - cos(t * Math.PI.toFloat())) * 0.5f).coerceIn(0f, 1f)
        return lerpRgb(palette[index], palette[next], eased)
    }

    fun lerpRgb(from: Rgb, to: Rgb, t: Float): Rgb {
        val f = t.coerceIn(0f, 1f)
        return Rgb(
            red = (from.red + (to.red - from.red) * f).roundToInt().coerceIn(0, 255),
            green = (from.green + (to.green - from.green) * f).roundToInt().coerceIn(0, 255),
            blue = (from.blue + (to.blue - from.blue) * f).roundToInt().coerceIn(0, 255)
        )
    }
}

/** One analysis result: which mood the song is in and where the lamp should be heading. */
data class MoodReading(
    val mood: TempoMood,
    val bpm: Int,
    val energy: Float,
    val targetColor: Rgb,
    val isSilent: Boolean
)

/**
 * Turns the FFT of the phone's own audio output into a slow-moving mood.
 *
 * Nothing here drives brightness frame by frame: kicks are only used to *estimate the tempo* over
 * the last [peakWindowMs] and to measure the energy level. A mood change then has to survive
 * [zoneHoldMs] before it is accepted, so a single loud fill or a quiet breakdown does not repaint
 * the room.
 */
class MusicMoodEngine(
    private val peakWindowMs: Long = 8_000L,
    private val peakCooldownMs: Long = 220L,
    private val zoneHoldMs: Long = 2_800L,
    private val phaseCycleMs: Long = 42_000L,
    private val silenceHoldMs: Long = 9_000L
) {
    private val peakTimes = ArrayDeque<Long>()
    private var averageBass = START_AVERAGE
    private var lastPeakAtMs = NEVER

    private var smoothBass = 0f
    private var smoothMid = 0f
    private var smoothHigh = 0f
    private var lastLoudAtMs = NEVER

    private var smoothedBpm = 0
    private var activeMood = TempoMood.CALM
    private var pendingMood: TempoMood? = null
    private var pendingSinceMs = NEVER
    private var phaseOriginMs = NEVER

    val mood: TempoMood get() = activeMood
    val bpm: Int get() = smoothedBpm

    fun reset(nowMs: Long = NEVER) {
        peakTimes.clear()
        averageBass = START_AVERAGE
        lastPeakAtMs = NEVER
        smoothBass = 0f
        smoothMid = 0f
        smoothHigh = 0f
        lastLoudAtMs = NEVER
        smoothedBpm = 0
        activeMood = TempoMood.CALM
        pendingMood = null
        pendingSinceMs = NEVER
        phaseOriginMs = nowMs
    }

    /**
     * Feeds one FFT frame's band energies (each roughly 0..1).
     */
    fun onFftFrame(bass: Float, mid: Float, high: Float, nowMs: Long): MoodReading {
        if (phaseOriginMs == NEVER) phaseOriginMs = nowMs

        val b = sanitize(bass)
        val m = sanitize(mid)
        val h = sanitize(high)

        smoothBass = smoothBass * 0.55f + b.coerceAtMost(1f) * 0.45f
        smoothMid = smoothMid * 0.65f + m.coerceAtMost(1f) * 0.35f
        smoothHigh = smoothHigh * 0.65f + h.coerceAtMost(1f) * 0.35f
        val level = (smoothBass * 0.50f + smoothMid * 0.30f + smoothHigh * 0.20f).coerceIn(0f, 1f)
        if (level >= SILENCE_LEVEL) lastLoudAtMs = nowMs

        val threshold = (averageBass * PEAK_RISE).coerceAtLeast(PEAK_FLOOR)
        val isPeak = b > threshold
        averageBass = averageBass * (1f - PEAK_AVERAGE_DECAY) + b * PEAK_AVERAGE_DECAY
        if (isPeak && nowMs - lastPeakAtMs >= peakCooldownMs) {
            lastPeakAtMs = nowMs
            peakTimes.addLast(nowMs)
            while (peakTimes.size > MAX_PEAKS) peakTimes.removeFirst()
        }
        while (peakTimes.isNotEmpty() && nowMs - peakTimes.first() > peakWindowMs) {
            peakTimes.removeFirst()
        }

        smoothedBpm = estimateBpm(nowMs)
        updateMood(MoodTempoRules.moodFor(smoothedBpm, level), nowMs)

        val silent = lastLoudAtMs == NEVER || nowMs - lastLoudAtMs > silenceHoldMs
        val phase = (((nowMs - phaseOriginMs) % phaseCycleMs).toFloat() / phaseCycleMs.toFloat())
        return MoodReading(
            mood = activeMood,
            bpm = smoothedBpm,
            energy = level,
            targetColor = MoodTempoRules.paletteColor(activeMood, phase),
            isSilent = silent
        )
    }

    private fun estimateBpm(nowMs: Long): Int {
        if (lastPeakAtMs == NEVER || nowMs - lastPeakAtMs > BPM_FORGET_MS || peakTimes.size < 2) {
            smoothedBpm = 0
            return 0
        }
        val intervals = peakTimes.toList()
            .zipWithNext { a, b -> (b - a).toFloat() }
            .sorted()
        if (intervals.isEmpty()) return smoothedBpm
        val median = intervals[intervals.size / 2]
        if (median <= 0f) return smoothedBpm
        val raw = MoodTempoRules.foldBpm(60_000f / median)
        if (raw <= 0) return smoothedBpm
        // Blend so one odd interval does not flicker the BPM readout.
        smoothedBpm = if (smoothedBpm == 0) raw else (smoothedBpm * 0.55f + raw * 0.45f).roundToInt()
        return smoothedBpm
    }

    private fun updateMood(candidate: TempoMood, nowMs: Long) {
        if (candidate == activeMood) {
            pendingMood = null
            return
        }
        val pending = pendingMood
        if (pending != candidate) {
            pendingMood = candidate
            pendingSinceMs = nowMs
            return
        }
        if (nowMs - pendingSinceMs >= zoneHoldMs) {
            activeMood = candidate
            pendingMood = null
            pendingSinceMs = NEVER
        }
    }

    private fun sanitize(value: Float): Float =
        if (value.isNaN() || value < 0f) 0f else value.coerceAtMost(2f)

    companion object {
        const val NEVER = Long.MIN_VALUE / 2

        /** Below this overall level the app treats the room as quiet. */
        const val SILENCE_LEVEL = 0.035f

        private const val START_AVERAGE = 0.08f
        private const val PEAK_RISE = 1.36f
        private const val PEAK_FLOOR = 0.16f
        private const val PEAK_AVERAGE_DECAY = 0.06f
        private const val BPM_FORGET_MS = 4_000L
        private const val MAX_PEAKS = 9
    }
}

/** Keeps the lamp's brightness inside a comfortable band and lets energy nudge it a little. */
object MoodBrightness {
    const val MIN = 18

    fun target(baseBrightness: Int, energy: Float): Int {
        val base = baseBrightness.coerceIn(MIN, 100)
        val lift = (energy.coerceIn(0f, 1f) * 10f).roundToInt() - 3
        return (base + lift).coerceIn(MIN, 100)
    }
}

/** One smoothed lamp value ready to be sent. */
data class SmoothedLamp(val color: Rgb, val brightness: Int, val changed: Boolean)

/**
 * Long-cycle interpolator between the lamp's current colour and the mood's target colour.
 *
 * A mood change is never sent as a single packet: each dispatch step moves only a fraction of the
 * remaining difference ([fadeMs] divided by the dispatch interval), with a hard per-step cap, so
 * the light always crosses over gradually and can never flash or go dark.
 */
class MoodLampSmoother {
    private var red: Float? = null
    private var green: Float? = null
    private var blue: Float? = null
    private var brightness: Float? = null

    @Synchronized
    fun reset() {
        red = null
        green = null
        blue = null
        brightness = null
    }

    @Synchronized
    fun snap(color: Rgb, brightness: Int) {
        red = color.red.toFloat()
        green = color.green.toFloat()
        blue = color.blue.toFloat()
        this.brightness = brightness.coerceIn(MoodBrightness.MIN, 100).toFloat()
    }

    @Synchronized
    fun currentColor(): Rgb = Rgb(
        red = (red ?: Rgb.DEFAULT_WARM.red.toFloat()).roundToInt().coerceIn(0, 255),
        green = (green ?: Rgb.DEFAULT_WARM.green.toFloat()).roundToInt().coerceIn(0, 255),
        blue = (blue ?: Rgb.DEFAULT_WARM.blue.toFloat()).roundToInt().coerceIn(0, 255)
    )

    @Synchronized
    fun currentBrightness(): Int = (brightness ?: DEFAULT_BRIGHTNESS.toFloat())
        .roundToInt()
        .coerceIn(MoodBrightness.MIN, 100)

    @Synchronized
    fun step(targetColor: Rgb, targetBrightness: Int, dtMs: Long, fadeMs: Long): SmoothedLamp {
        if (red == null) {
            snap(targetColor, targetBrightness)
            return SmoothedLamp(currentColor(), currentBrightness(), changed = true)
        }
        val before = Snapshot(currentColor(), currentBrightness())

        val dt = dtMs.coerceIn(1L, 4_000L)
        val fraction = (dt.toFloat() / fadeMs.coerceAtLeast(200L)).coerceIn(0.04f, 0.5f)

        red = approach(red!!, targetColor.red.toFloat(), fraction, MAX_COLOR_STEP)
        green = approach(green!!, targetColor.green.toFloat(), fraction, MAX_COLOR_STEP)
        blue = approach(blue!!, targetColor.blue.toFloat(), fraction, MAX_COLOR_STEP)
        brightness = approach(brightness!!, targetBrightness.toFloat(), fraction, MAX_BRIGHTNESS_STEP)

        val after = Snapshot(currentColor(), currentBrightness())
        return SmoothedLamp(after.color, after.brightness, changed = after != before)
    }

    private fun approach(current: Float, target: Float, fraction: Float, maxStep: Float): Float {
        val diff = target - current
        if (abs(diff) < 1f) return target
        return current + (diff * fraction).coerceIn(-maxStep, maxStep)
    }

    private data class Snapshot(val color: Rgb, val brightness: Int)

    companion object {
        private const val DEFAULT_BRIGHTNESS = 40
        private const val MAX_COLOR_STEP = 60f
        private const val MAX_BRIGHTNESS_STEP = 8f
    }
}
