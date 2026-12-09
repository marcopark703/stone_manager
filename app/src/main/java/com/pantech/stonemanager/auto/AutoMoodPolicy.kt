package com.pantech.stonemanager.auto

/**
 * Inputs for the "wireless charging + music playing → music mood" rule.
 * Plain data so the rule can be unit-tested without Android.
 */
data class AutoMoodSignal(
    /** The user's `autoMoodOnWirelessCharge` preference. */
    val enabled: Boolean,
    val stoneConnected: Boolean,
    val wirelessCharging: Boolean,
    val musicActive: Boolean,
    /** True when the music mood link is currently streaming to the lamp (manual or automatic). */
    val musicMoodRunning: Boolean
)

enum class AutoMoodDecision { IDLE, START, STOP }

/**
 * State machine behind the highest-priority automation: while the phone sits on a wireless charger
 * and something is playing, the music mood takes over the lamp even if a normal mood light was on.
 *
 * The rule is intentionally tiny and Android-free:
 *  - START needs every condition at once (enabled, STONE connected, wireless charging, music playing)
 *    and the mood link not running already.
 *  - STOP fires when the link this policy started loses one of its conditions — the phone is lifted
 *    off the charger, the STONE link drops, the switch is turned off, or the music has stayed silent
 *    for [stopGraceMs] (a pause between songs must not restore the lamp).
 *  - After the user presses the stop button the rule stays quiet until the charge session or the
 *    current playback cycle ends, so it never fights a manual stop.
 */
class AutoMoodPolicy(
    private val stopGraceMs: Long = DEFAULT_STOP_GRACE_MS
) {
    /** True while the running music mood was started by this policy. */
    var isAutoMoodActive: Boolean = false
        private set

    /** True after the user stopped the link themselves for this charge/playback session. */
    var isSuppressed: Boolean = false
        private set

    private var silentSinceMs: Long? = null

    fun update(nowMs: Long, signal: AutoMoodSignal): AutoMoodDecision {
        // The link ended outside this policy (visualizer error, lamp powered off, disconnect):
        // forget that we owned it and start from scratch.
        if (isAutoMoodActive && !signal.musicMoodRunning) {
            isAutoMoodActive = false
        }

        if (signal.musicActive) {
            silentSinceMs = null
        } else if (silentSinceMs == null) {
            silentSinceMs = nowMs
        }
        val silentForMs = silentSinceMs?.let { nowMs - it } ?: 0L

        // A new charge session or a new playback cycle ends the manual suppression.
        if (isSuppressed && (!signal.wirelessCharging || silentForMs >= stopGraceMs)) {
            isSuppressed = false
        }

        if (isAutoMoodActive) {
            val broken = !signal.enabled ||
                !signal.stoneConnected ||
                !signal.wirelessCharging ||
                (!signal.musicActive && silentForMs >= stopGraceMs)
            return if (broken) AutoMoodDecision.STOP else AutoMoodDecision.IDLE
        }

        val ready = signal.enabled &&
            signal.stoneConnected &&
            signal.wirelessCharging &&
            signal.musicActive &&
            !signal.musicMoodRunning &&
            !isSuppressed
        return if (ready) AutoMoodDecision.START else AutoMoodDecision.IDLE
    }

    /** The policy's START actually brought the link up. */
    fun onAutoStartSucceeded() {
        isAutoMoodActive = true
        isSuppressed = false
    }

    /** The link this policy owned has been stopped (restore already done by the caller). */
    fun onAutoStopped() {
        isAutoMoodActive = false
    }

    /**
     * The user pressed the stop button: keep the link off until the phone leaves the charger or a
     * new playback cycle starts.
     */
    fun onUserStopped() {
        isAutoMoodActive = false
        isSuppressed = true
    }

    fun reset() {
        isAutoMoodActive = false
        isSuppressed = false
        silentSinceMs = null
    }

    companion object {
        /** How long the music must stay silent before the automatic link gives the lamp back. */
        const val DEFAULT_STOP_GRACE_MS = 4_500L

        /** Same value as `BatteryManager.BATTERY_PLUGGED_WIRELESS`, kept here so the rule stays pure. */
        const val WIRELESS_PLUGGED_BIT = 4

        /** `EXTRA_PLUGGED` carries a bit mask; only the wireless bit counts as wireless charging. */
        fun isWirelessPlugged(plugged: Int): Boolean = plugged and WIRELESS_PLUGGED_BIT != 0
    }
}
