package com.pantech.stonemanager.visualizer

/**
 * Detects kick/bass beat peaks from a low-band energy stream (20~250 Hz).
 *
 * The average bass level follows the signal slowly (exponential moving average) so a transient
 * that rises well above the current average is a beat. A minimum cooldown keeps one kick from
 * firing several pulses and bounds the lamp packet rate to roughly 4 per second at most.
 *
 * Kept free of Android imports so the timing rules can be unit tested on the JVM.
 */
class BeatPulseDetector(
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
    private val riseFactor: Float = DEFAULT_RISE_FACTOR,
    private val absoluteFloor: Float = DEFAULT_ABSOLUTE_FLOOR,
    private val averageDecay: Float = DEFAULT_AVERAGE_DECAY
) {
    private var averageBass: Float = DEFAULT_START_AVERAGE
    private var lastPulseAtMs: Long = NEVER

    val average: Float get() = averageBass

    fun reset() {
        averageBass = DEFAULT_START_AVERAGE
        lastPulseAtMs = NEVER
    }

    /**
     * Feeds one low-band energy sample.
     * @return true when this sample is a beat peak and the cooldown allows a new lamp pulse.
     */
    fun onBass(bass: Float, nowMs: Long): Boolean {
        val level = if (bass.isNaN() || bass < 0f) 0f else bass
        val threshold = (averageBass * riseFactor).coerceAtLeast(absoluteFloor)
        val isPeak = level > threshold
        averageBass = averageBass * (1f - averageDecay) + level * averageDecay

        if (!isPeak) return false
        if (nowMs - lastPulseAtMs < cooldownMs) return false
        lastPulseAtMs = nowMs
        return true
    }

    companion object {
        /** 220~260ms keeps fast double-kicks from double-triggering while still ~4 pulses/s. */
        const val DEFAULT_COOLDOWN_MS = 240L
        const val DEFAULT_RISE_FACTOR = 1.42f
        const val DEFAULT_ABSOLUTE_FLOOR = 0.16f
        const val DEFAULT_AVERAGE_DECAY = 0.06f
        const val DEFAULT_START_AVERAGE = 0.08f
        private const val NEVER = Long.MIN_VALUE / 2
    }
}
