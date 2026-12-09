package com.pantech.stonemanager.auto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoMoodPolicyTest {

    private val grace = AutoMoodPolicy.DEFAULT_STOP_GRACE_MS

    private fun signal(
        enabled: Boolean = true,
        connected: Boolean = true,
        charging: Boolean = true,
        music: Boolean = true,
        running: Boolean = false
    ) = AutoMoodSignal(
        enabled = enabled,
        stoneConnected = connected,
        wirelessCharging = charging,
        musicActive = music,
        musicMoodRunning = running
    )

    @Test
    fun `wireless charging plus music starts the mood`() {
        val policy = AutoMoodPolicy()
        assertEquals(AutoMoodDecision.START, policy.update(0L, signal()))
    }

    @Test
    fun `no start without wireless charging`() {
        val policy = AutoMoodPolicy()
        assertEquals(AutoMoodDecision.IDLE, policy.update(0L, signal(charging = false)))
    }

    @Test
    fun `no start when the switch is off or the stone is not connected`() {
        val off = AutoMoodPolicy()
        assertEquals(AutoMoodDecision.IDLE, off.update(0L, signal(enabled = false)))

        val disconnected = AutoMoodPolicy()
        assertEquals(AutoMoodDecision.IDLE, disconnected.update(0L, signal(connected = false)))
    }

    @Test
    fun `no start while music is silent`() {
        val policy = AutoMoodPolicy()
        assertEquals(AutoMoodDecision.IDLE, policy.update(0L, signal(music = false)))
    }

    @Test
    fun `a manually running mood is not started twice`() {
        val policy = AutoMoodPolicy()
        assertEquals(AutoMoodDecision.IDLE, policy.update(0L, signal(running = true)))
    }

    @Test
    fun `lifting the phone off the charger stops the auto mood`() {
        val policy = AutoMoodPolicy()
        assertEquals(AutoMoodDecision.START, policy.update(0L, signal()))
        policy.onAutoStartSucceeded()
        assertTrue(policy.isAutoMoodActive)

        assertEquals(
            AutoMoodDecision.STOP,
            policy.update(1_000L, signal(charging = false, running = true))
        )
    }

    @Test
    fun `disconnect stops the auto mood`() {
        val policy = AutoMoodPolicy()
        assertEquals(AutoMoodDecision.START, policy.update(0L, signal()))
        policy.onAutoStartSucceeded()

        assertEquals(
            AutoMoodDecision.STOP,
            policy.update(1_000L, signal(connected = false, running = true))
        )
    }

    @Test
    fun `turning the switch off stops the auto mood`() {
        val policy = AutoMoodPolicy()
        assertEquals(AutoMoodDecision.START, policy.update(0L, signal()))
        policy.onAutoStartSucceeded()

        assertEquals(
            AutoMoodDecision.STOP,
            policy.update(1_000L, signal(enabled = false, running = true))
        )
    }

    @Test
    fun `a short pause between songs keeps the auto mood running`() {
        val policy = AutoMoodPolicy()
        assertEquals(AutoMoodDecision.START, policy.update(0L, signal()))
        policy.onAutoStartSucceeded()

        // Music drops for 2 s, the lamp must stay on the mood colour.
        assertEquals(AutoMoodDecision.IDLE, policy.update(1_000L, signal(music = false, running = true)))
        assertEquals(AutoMoodDecision.IDLE, policy.update(3_000L, signal(music = false, running = true)))
        // Next song starts before the grace period ends.
        assertEquals(AutoMoodDecision.IDLE, policy.update(4_000L, signal(music = true, running = true)))
        assertEquals(AutoMoodDecision.IDLE, policy.update(10_000L, signal(music = true, running = true)))
    }

    @Test
    fun `silence beyond the grace period stops the auto mood`() {
        val policy = AutoMoodPolicy()
        assertEquals(AutoMoodDecision.START, policy.update(0L, signal()))
        policy.onAutoStartSucceeded()

        assertEquals(AutoMoodDecision.IDLE, policy.update(1_000L, signal(music = false, running = true)))
        assertEquals(AutoMoodDecision.IDLE, policy.update(1_000L + grace - 1, signal(music = false, running = true)))
        assertEquals(
            AutoMoodDecision.STOP,
            policy.update(1_000L + grace, signal(music = false, running = true))
        )
    }

    @Test
    fun `a manual stop is respected for the rest of the charge session`() {
        val policy = AutoMoodPolicy()
        assertEquals(AutoMoodDecision.START, policy.update(0L, signal()))
        policy.onAutoStartSucceeded()

        // The user taps 중지 while still charging and playing.
        policy.onUserStopped()
        assertTrue(policy.isSuppressed)
        assertEquals(AutoMoodDecision.IDLE, policy.update(1_000L, signal()))
        assertEquals(AutoMoodDecision.IDLE, policy.update(60_000L, signal()))
    }

    @Test
    fun `a new playback cycle lifts the manual suppression`() {
        val policy = AutoMoodPolicy()
        policy.onUserStopped()

        // Music stays quiet past the grace period, then a new song starts.
        assertEquals(AutoMoodDecision.IDLE, policy.update(0L, signal(music = false)))
        assertEquals(AutoMoodDecision.IDLE, policy.update(grace + 1, signal(music = false)))
        assertFalse(policy.isSuppressed)
        assertEquals(AutoMoodDecision.START, policy.update(grace + 2, signal(music = true)))
    }

    @Test
    fun `leaving the charger and coming back re-arms the rule`() {
        val policy = AutoMoodPolicy()
        policy.onUserStopped()

        assertEquals(AutoMoodDecision.IDLE, policy.update(0L, signal(charging = false)))
        assertFalse(policy.isSuppressed)
        assertEquals(AutoMoodDecision.START, policy.update(1_000L, signal(charging = true)))
    }

    @Test
    fun `a link that stopped outside the policy can start again`() {
        val policy = AutoMoodPolicy()
        assertEquals(AutoMoodDecision.START, policy.update(0L, signal()))
        policy.onAutoStartSucceeded()

        // The visualizer died (error) without the policy issuing a stop: it may start again.
        assertEquals(AutoMoodDecision.START, policy.update(1_000L, signal(running = false)))
    }

    @Test
    fun `plugged bit mask only counts the wireless bit`() {
        assertTrue(AutoMoodPolicy.isWirelessPlugged(4))
        assertTrue(AutoMoodPolicy.isWirelessPlugged(1 or 4))
        assertFalse(AutoMoodPolicy.isWirelessPlugged(0))
        assertFalse(AutoMoodPolicy.isWirelessPlugged(1))
        assertFalse(AutoMoodPolicy.isWirelessPlugged(2))
    }
}
