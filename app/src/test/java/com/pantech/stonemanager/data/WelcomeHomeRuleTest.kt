package com.pantech.stonemanager.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WelcomeHomeRuleTest {

    private val now = 1_800_000_000_000L

    @Test
    fun `triggers after at least thirty minutes away when enabled`() {
        assertTrue(WelcomeHomeRule.shouldTrigger(true, now - 30 * 60 * 1000L, now))
        assertTrue(WelcomeHomeRule.shouldTrigger(true, now - 3 * 60 * 60 * 1000L, now))
    }

    @Test
    fun `never triggers for a short disconnect or a cold launch with no disconnect history`() {
        assertFalse(WelcomeHomeRule.shouldTrigger(true, now - 29 * 60 * 1000L, now))
        assertFalse(WelcomeHomeRule.shouldTrigger(true, 0L, now))
        assertFalse(WelcomeHomeRule.shouldTrigger(true, -1L, now))
    }

    @Test
    fun `stays off while the option is disabled`() {
        assertFalse(WelcomeHomeRule.shouldTrigger(false, now - 3 * 60 * 60 * 1000L, now))
    }
}
