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
 * The three colour families are fully separated — a candle mood never shows a blue, an ocean mood
 * never shows a warm tone, and the neon mood stays in the hot magenta/purple range — so the room
 * colour alone tells which tempo band the song is in. Each mood owns three neighbouring colours and
 * the lamp travels slowly along that palette (see [MoodTempoRules.paletteColor]).
 */
enum class TempoMood(
    val labelKo: String,
    val tempoLabelKo: String,
    val descriptionKo: String,
    val bpmHint: String,
    val palette: List<Rgb>
) {
    /** Slow, quiet songs: only warm candle tones. */
    CALM(
        labelKo = "촛불",
        tempoLabelKo = "느림",
        descriptionKo = "앰버 · 딥 오렌지 · 골드",
        bpmHint = "~86 BPM 이하",
        palette = listOf(
            Rgb(255, 158, 44),   // #FF9E2C amber
            Rgb(255, 110, 26),   // #FF6E1A deep orange
            Rgb(255, 208, 107)   // #FFD06B gold
        )
    ),

    /** Mid-tempo songs: only cool blue/cyan/emerald tones. */
    GROOVE(
        labelKo = "오션",
        tempoLabelKo = "중간",
        descriptionKo = "딥 블루 · 시안 · 에메랄드",
        bpmHint = "87~108 BPM",
        palette = listOf(
            Rgb(30, 107, 255),   // #1E6BFF deep blue
            Rgb(0, 194, 255),    // #00C2FF cyan
            Rgb(36, 214, 165)    // #24D6A5 emerald
        )
    ),

    /** Fast songs: only hot magenta/coral/purple tones. */
    UPTEMPO(
        labelKo = "네온",
        tempoLabelKo = "빠름",
        descriptionKo = "핫 마젠타 · 코랄 레드 · 네온 퍼플",
        bpmHint = "109 BPM 이상",
        palette = listOf(
            Rgb(255, 46, 147),   // #FF2E93 hot magenta
            Rgb(255, 53, 84),    // #FF3554 coral red (nudged pink so it never sits in the candle orange)
            Rgb(180, 59, 255)    // #B43BFF neon purple
        )
    );

    companion object {
        fun fromKey(key: String?): TempoMood = entries.firstOrNull { it.name == key } ?: CALM
    }
}

/**
 * How quickly the lamp is allowed to move to the mood colour.
 *
 * The speed is no longer a user setting: it follows the tempo the engine measured. A slow candle
 * song gets a long, slow cross-fade; a fast neon song gets a short one, so the light keeps up with
 * the music without ever flashing.
 */
enum class MoodTransitionSpeed(
    val labelKo: String,
    val hintKo: String,
    val fadeMs: Long,
    val dispatchIntervalMs: Long
) {
    SLOW("느림", "약 5.5초에 걸쳐 서서히 섞임 · 패킷 0.85초 간격", 5_500L, 850L),
    BALANCED("보통", "약 2.6초에 걸쳐 바뀜 · 패킷 0.6초 간격", 2_600L, 600L),
    FAST("빠름", "약 1.3초에 걸쳐 바뀜 · 패킷 0.45초 간격", 1_300L, 450L);

    companion object {
        /** The speed that belongs to a mood, used when the engine already picked one. */
        fun forMood(mood: TempoMood): MoodTransitionSpeed = when (mood) {
            TempoMood.CALM -> SLOW
            TempoMood.GROOVE -> BALANCED
            TempoMood.UPTEMPO -> FAST
        }

        /** The same mapping straight from a measured tempo. */
        fun forBpm(bpm: Int): MoodTransitionSpeed = when {
            bpm <= 0 -> BALANCED
            bpm <= MoodTempoRules.CALM_MAX_BPM -> SLOW
            bpm <= MoodTempoRules.GROOVE_MAX_BPM -> BALANCED
            else -> FAST
        }
    }
}

/** Tempo/energy → mood rules, split out so they can be tested without Android. */
object MoodTempoRules {
    /** 87 BPM and up is no longer a candle song. */
    const val CALM_MAX_BPM = 86

    /** 109 BPM and up is neon: 109~119 BPM pop/dance belongs in the hot palette. */
    const val GROOVE_MAX_BPM = 108

    /** Energy thresholds used when no kick tempo can be measured yet. */
    private const val GROOVE_ENERGY = 0.24f
    private const val UPTEMPO_ENERGY = 0.42f

    // --- energy lift at the fast boundary ----------------------------------
    // Tempo alone leaves a 100~108 BPM club track in ocean even when it clearly feels fast. A song
    // that is this hot is lifted into neon; anything below that energy keeps the tempo's verdict.
    private const val BOUNDARY_LIFT_MIN_BPM = 100
    private const val BOUNDARY_LIFT_ENERGY = 0.45f

    // --- octave correction -------------------------------------------------
    // A ballad whose bass hits twice per beat reads as double its real tempo. Folding alone cannot
    // decide, because a genuinely fast song looks the same, so the octave is chosen from how much
    // overall energy and high-frequency content the song has.
    private const val CALM_ENERGY = 0.34f
    private const val CALM_HIGH_RATIO = 0.26f

    /** A fast song read at half speed only needs a modest level to be doubled back. */
    private const val ENERGETIC_ENERGY = 0.36f
    private const val ENERGETIC_HIGH_RATIO = 0.10f
    private const val CALM_HALVE_BPM = 118f
    private const val FAST_DOUBLE_BPM = 88f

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
            bpm >= BOUNDARY_LIFT_MIN_BPM && bpm <= GROOVE_MAX_BPM && level >= BOUNDARY_LIFT_ENERGY ->
                TempoMood.UPTEMPO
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
     * Folds a tempo into [65, 155) so intervals of one song land in a single histogram cluster,
     * while a genuinely fast song keeps its own reading. The old 140 BPM ceiling folded 140~154 BPM
     * songs to half speed (70~77 BPM), which is why fast tracks kept landing in the middle mood.
     */
    fun foldIntoBeatRange(bpm: Float): Float {
        if (bpm.isNaN() || bpm <= 0f) return 0f
        var value = bpm
        while (value < 65f) value *= 2f
        while (value >= 155f) value /= 2f
        return value
    }

    /**
     * Picks the octave that fits the song's energy.
     *
     * - A calm song (low overall energy *and* little high-frequency content) measured at 118~140
     *   BPM is almost always a slow song whose bass doubles the beat, so it is halved.
     * - A loud, bright song measured at 88 BPM or less is almost always a fast song read at half
     *   speed, so it is doubled.
     *
     * Anything else is returned unchanged.
     */
    fun correctOctave(bpm: Float, energy: Float, highRatio: Float): Float {
        if (bpm.isNaN() || bpm <= 0f) return 0f
        val level = energy.coerceIn(0f, 1f)
        val highs = highRatio.coerceIn(0f, 1f)
        val calm = level < CALM_ENERGY && highs < CALM_HIGH_RATIO
        val energetic = level >= ENERGETIC_ENERGY && highs >= ENERGETIC_HIGH_RATIO
        return when {
            calm && bpm >= CALM_HALVE_BPM -> (bpm / 2f).coerceAtLeast(50f)
            energetic && bpm <= FAST_DOUBLE_BPM -> (bpm * 2f).coerceAtMost(190f)
            else -> bpm
        }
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
    val transition: MoodTransitionSpeed,
    val isSilent: Boolean
)

/**
 * Turns the FFT of the phone's own audio output into a slow-moving mood.
 *
 * Beat detection works on the **spectral flux** of the 40~300 Hz region: the positive frame-to-frame
 * rise of each low bin, not the raw loudness. A steady bass pad keeps a high magnitude but almost no
 * flux, so it no longer registers a kick; a real attack spikes the low bins and does. Peak intervals
 * are collected in a 2 BPM histogram over 65~155 BPM, the winning cluster is averaged, and
 * [MoodTempoRules.correctOctave] then decides whether the song is really at half or double that
 * tempo from its energy and high-frequency content.
 *
 * Nothing here drives brightness frame by frame: attacks are only used to *estimate the tempo* and
 * to measure the energy level. A mood change then has to survive [zoneHoldMs] before it is accepted,
 * so a single loud fill or a quiet breakdown does not repaint the room.
 */
class MusicMoodEngine(
    private val peakWindowMs: Long = 8_000L,
    private val peakCooldownMs: Long = 200L,
    private val zoneHoldMs: Long = 2_800L,
    private val phaseCycleMs: Long = 42_000L,
    private val silenceHoldMs: Long = 9_000L
) {
    private val peakTimes = ArrayDeque<Long>()
    private var averageBass = START_AVERAGE
    private var lastPeakAtMs = NEVER

    /** Low-band magnitudes of the previous frame, for the positive spectral flux. */
    private var previousBands = FloatArray(0)
    private var fluxAverage = 0f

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
        previousBands = FloatArray(0)
        fluxAverage = 0f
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
     * Feeds one FFT frame.
     *
     * @param bass / [mid] / [high] average band magnitudes (roughly 0..1): ≤250 Hz, ≤2 kHz, ≤8 kHz.
     * @param lowBands per-bin magnitudes of the 40~300 Hz region, used for the spectral flux. When
     *   it is empty (older callers or tests without a spectrum) beat detection falls back to the
     *   plain bass-rise method.
     */
    fun onFftFrame(
        bass: Float,
        mid: Float,
        high: Float,
        nowMs: Long,
        lowBands: FloatArray = NO_BANDS
    ): MoodReading {
        if (phaseOriginMs == NEVER) phaseOriginMs = nowMs

        val b = sanitize(bass)
        val m = sanitize(mid)
        val h = sanitize(high)

        smoothBass = smoothBass * 0.55f + b.coerceAtMost(1f) * 0.45f
        smoothMid = smoothMid * 0.65f + m.coerceAtMost(1f) * 0.35f
        smoothHigh = smoothHigh * 0.65f + h.coerceAtMost(1f) * 0.35f
        val level = (smoothBass * 0.50f + smoothMid * 0.30f + smoothHigh * 0.20f).coerceIn(0f, 1f)
        if (level >= SILENCE_LEVEL) lastLoudAtMs = nowMs
        val totalBands = smoothBass + smoothMid + smoothHigh
        val highRatio = if (totalBands > 1e-4f) (smoothHigh / totalBands).coerceIn(0f, 1f) else 0f

        val attack = if (lowBands.size >= MIN_SPECTRUM_BINS) {
            val flux = spectralFlux(lowBands)
            val threshold = maxOf(FLUX_FLOOR, fluxAverage * FLUX_RISE)
            fluxAverage = fluxAverage * (1f - FLUX_DECAY) + flux * FLUX_DECAY
            flux > threshold && level > SILENCE_LEVEL
        } else {
            val threshold = (averageBass * PEAK_RISE).coerceAtLeast(PEAK_FLOOR)
            averageBass = averageBass * (1f - PEAK_AVERAGE_DECAY) + b * PEAK_AVERAGE_DECAY
            b > threshold && level > SILENCE_LEVEL
        }

        if (attack && nowMs - lastPeakAtMs >= peakCooldownMs) {
            lastPeakAtMs = nowMs
            peakTimes.addLast(nowMs)
            while (peakTimes.size > MAX_PEAKS) peakTimes.removeFirst()
        }
        while (peakTimes.isNotEmpty() && nowMs - peakTimes.first() > peakWindowMs) {
            peakTimes.removeFirst()
        }

        smoothedBpm = estimateBpm(nowMs, level, highRatio)
        updateMood(MoodTempoRules.moodFor(smoothedBpm, level), nowMs)

        val silent = lastLoudAtMs == NEVER || nowMs - lastLoudAtMs > silenceHoldMs
        val phase = (((nowMs - phaseOriginMs) % phaseCycleMs).toFloat() / phaseCycleMs.toFloat())
        return MoodReading(
            mood = activeMood,
            bpm = smoothedBpm,
            energy = level,
            targetColor = MoodTempoRules.paletteColor(activeMood, phase),
            transition = MoodTransitionSpeed.forMood(activeMood),
            isSilent = silent
        )
    }

    /** Positive frame-to-frame rise of the low bins, averaged over bins. */
    private fun spectralFlux(bands: FloatArray): Float {
        if (previousBands.size != bands.size) {
            previousBands = FloatArray(bands.size) { sanitize(bands[it]) }
            return 0f
        }
        var rise = 0f
        for (i in bands.indices) {
            val current = sanitize(bands[i])
            val delta = current - previousBands[i]
            if (delta > 0f) rise += delta
            previousBands[i] = current
        }
        return (rise / bands.size).coerceIn(0f, 2f)
    }

    /**
     * Builds a 2 BPM histogram of the peak intervals (folded into 65~155 BPM), takes the weighted
     * mean of the winning cluster, then corrects the octave from the song's energy.
     */
    private fun estimateBpm(nowMs: Long, level: Float, highRatio: Float): Int {
        if (lastPeakAtMs == NEVER || nowMs - lastPeakAtMs > BPM_FORGET_MS || peakTimes.size < 3) {
            smoothedBpm = 0
            return 0
        }
        val times = peakTimes.toList()
        val intervals = ArrayList<Float>(times.size - 1)
        for (i in 1 until times.size) {
            val ms = (times[i] - times[i - 1]).toFloat()
            if (ms in MIN_INTERVAL_MS..MAX_INTERVAL_MS) intervals.add(ms)
        }
        if (intervals.size < 2) return smoothedBpm

        val weights = FloatArray(HISTOGRAM_BINS)
        var total = 0f
        intervals.forEachIndexed { index, ms ->
            val folded = MoodTempoRules.foldIntoBeatRange(60_000f / ms)
            val recency = recencyWeight(index, intervals.size)
            weights[binOf(folded)] += recency
            total += recency
        }
        if (total <= 0f) return smoothedBpm

        var bestBin = 0
        var bestScore = -1f
        for (i in weights.indices) {
            val before = if (i > 0) weights[i - 1] else 0f
            val after = if (i < weights.lastIndex) weights[i + 1] else 0f
            val score = weights[i] + 0.5f * (before + after)
            if (score > bestScore) {
                bestScore = score
                bestBin = i
            }
        }
        if (bestScore / total < HISTOGRAM_SUPPORT) return smoothedBpm

        var sum = 0f
        var weightSum = 0f
        intervals.forEachIndexed { index, ms ->
            val folded = MoodTempoRules.foldIntoBeatRange(60_000f / ms)
            if (abs(binOf(folded) - bestBin) <= 1) {
                val recency = recencyWeight(index, intervals.size)
                sum += folded * recency
                weightSum += recency
            }
        }
        if (weightSum <= 0f) return smoothedBpm

        val candidate = MoodTempoRules.correctOctave(sum / weightSum, level, highRatio)
        if (candidate <= 0f) return smoothedBpm
        // Blend so one odd interval does not flicker the BPM readout.
        smoothedBpm = if (smoothedBpm == 0) {
            candidate.roundToInt()
        } else {
            (smoothedBpm * 0.55f + candidate * 0.45f).roundToInt()
        }
        return smoothedBpm
    }

    private fun recencyWeight(index: Int, size: Int): Float =
        0.45f + 0.55f * (index + 1).toFloat() / size.coerceAtLeast(1)

    private fun binOf(foldedBpm: Float): Int {
        if (foldedBpm <= 0f) return 0
        val raw = ((foldedBpm - BEAT_MIN_BPM) / BPM_BIN_WIDTH).toInt()
        return raw.coerceIn(0, HISTOGRAM_BINS - 1)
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

        private val NO_BANDS = FloatArray(0)
        private const val MIN_SPECTRUM_BINS = 2

        private const val START_AVERAGE = 0.08f
        private const val PEAK_RISE = 1.36f
        private const val PEAK_FLOOR = 0.16f
        private const val PEAK_AVERAGE_DECAY = 0.06f

        /** Spectral flux onset gate: absolute floor, rise over the running average, adaptation. */
        private const val FLUX_FLOOR = 0.010f
        private const val FLUX_RISE = 1.7f
        private const val FLUX_DECAY = 0.04f

        private const val BPM_FORGET_MS = 4_000L
        private const val MAX_PEAKS = 12
        private const val MIN_INTERVAL_MS = 240f
        private const val MAX_INTERVAL_MS = 2_000f

        private const val BEAT_MIN_BPM = 65f
        private const val BPM_BIN_WIDTH = 2f
        private const val HISTOGRAM_BINS = 45
        private const val HISTOGRAM_SUPPORT = 0.30f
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
