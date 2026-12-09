package com.pantech.stonemanager.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BeatPulseDetectorTest {

    @Test
    fun `quiet room never fires a pulse`() {
        val detector = BeatPulseDetector()
        var fired = 0
        for (i in 0 until 200) {
            if (detector.onBass(0.02f, 1_000L + i * 50L)) fired++
        }
        assertEquals(0, fired)
    }

    @Test
    fun `a single kick above the noise floor fires once`() {
        val detector = BeatPulseDetector()
        assertTrue(detector.onBass(0.5f, 1_000L))
    }

    @Test
    fun `cooldown blocks a second kick sooner than 240ms`() {
        val detector = BeatPulseDetector()
        val t0 = 1_000L
        assertTrue(detector.onBass(0.6f, t0))
        assertFalse("200ms later is inside the 240ms cooldown", detector.onBass(0.6f, t0 + 200L))
        assertTrue("250ms later is allowed again", detector.onBass(0.9f, t0 + 250L))
    }

    @Test
    fun `steady loud bass stops pulsing once the average catches up`() {
        val detector = BeatPulseDetector()
        var firedInLastHalf = 0
        var firedFirst = 0
        for (i in 0 until 200) {
            val fired = detector.onBass(0.4f, 1_000L + i * 50L)
            if (fired) {
                if (i < 100) firedFirst++ else firedInLastHalf++
            }
        }
        assertTrue("a constant level may fire early, but not every sample", firedFirst in 1..8)
        assertEquals("a steady tone is not a beat", 0, firedInLastHalf)
    }

    @Test
    fun `reset clears the cooldown window`() {
        val detector = BeatPulseDetector()
        assertTrue(detector.onBass(0.6f, 1_000L))
        assertFalse(detector.onBass(0.6f, 1_100L))
        detector.reset()
        assertTrue(detector.onBass(0.6f, 1_150L))
    }

    @Test
    fun `bass pulse is the default visualizer mode`() {
        assertEquals(VisualizerMode.BEAT_PULSE, VisualizerMode.fromKey(null))
        assertEquals(VisualizerMode.BEAT_PULSE, VisualizerMode.fromKey("unknown"))
        assertEquals(VisualizerMode.SMOOTH, VisualizerMode.fromKey("SMOOTH"))
    }
}
