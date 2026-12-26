package com.pantech.stonemanager.data

/**
 * v2.2.1 — 귀가 자동 웰컴 rule.
 *
 * A reconnection plays the welcome lighting/sound once when the user turned the option on and the
 * link had really been gone for at least 30 minutes. A never-disconnected cold launch
 * ([lastDisconnectedAtMs] = 0) and a quick disconnect/reconnect never trigger it.
 */
object WelcomeHomeRule {
    /** The link has to have been gone this long before a reconnection counts as "coming home". */
    const val MIN_ABSENCE_MS = 30 * 60 * 1000L

    fun shouldTrigger(enabled: Boolean, lastDisconnectedAtMs: Long, nowMs: Long): Boolean {
        if (!enabled) return false
        if (lastDisconnectedAtMs <= 0L) return false
        return nowMs - lastDisconnectedAtMs >= MIN_ABSENCE_MS
    }
}
