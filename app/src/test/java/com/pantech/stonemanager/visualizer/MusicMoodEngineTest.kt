package com.pantech.stonemanager.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MusicMoodEngineTest {

    // --- tempo → mood rules -------------------------------------------------

    @Test
    fun `slow tempo maps to calm`() {
        assertEquals(TempoMood.CALM, MoodTempoRules.moodFor(78, 0.3f))
        assertEquals(TempoMood.CALM, MoodTempoRules.moodFor(85, 0.9f))
    }

    @Test
    fun `medium tempo maps to groove`() {
        assertEquals(TempoMood.GROOVE, MoodTempoRules.moodFor(86, 0.1f))
        assertEquals(TempoMood.GROOVE, MoodTempoRules.moodFor(104, 0.2f))
        assertEquals(TempoMood.GROOVE, MoodTempoRules.moodFor(120, 0.8f))
    }

    @Test
    fun `fast tempo maps to uptempo`() {
        assertEquals(TempoMood.UPTEMPO, MoodTempoRules.moodFor(121, 0.1f))
        assertEquals(TempoMood.UPTEMPO, MoodTempoRules.moodFor(158, 0.4f))
    }

    @Test
    fun `unknown tempo falls back to energy`() {
        assertEquals(TempoMood.CALM, MoodTempoRules.moodFor(0, 0.10f))
        assertEquals(TempoMood.GROOVE, MoodTempoRules.moodFor(0, 0.40f))
        assertEquals(TempoMood.UPTEMPO, MoodTempoRules.moodFor(0, 0.80f))
    }

    @Test
    fun `half and double time tempos are folded into the musical range`() {
        assertEquals(90, MoodTempoRules.foldBpm(45f))
        assertEquals(100, MoodTempoRules.foldBpm(200f))
        assertEquals(128, MoodTempoRules.foldBpm(128f))
    }

    // --- palette ------------------------------------------------------------

    @Test
    fun `palette colour stays inside its own mood palette`() {
        TempoMood.entries.forEach { mood ->
            val minRed = mood.palette.minOf { it.red }
            val maxRed = mood.palette.maxOf { it.red }
            val minGreen = mood.palette.minOf { it.green }
            val maxGreen = mood.palette.maxOf { it.green }
            val minBlue = mood.palette.minOf { it.blue }
            val maxBlue = mood.palette.maxOf { it.blue }
            for (i in 0..100) {
                val color = MoodTempoRules.paletteColor(mood, i / 100f)
                assertTrue(color.red in minRed..maxRed)
                assertTrue(color.green in minGreen..maxGreen)
                assertTrue(color.blue in minBlue..maxBlue)
            }
        }
    }

    @Test
    fun `palette wraps without a visible jump`() {
        TempoMood.entries.forEach { mood ->
            val start = MoodTempoRules.paletteColor(mood, 0f)
            val end = MoodTempoRules.paletteColor(mood, 1f)
            assertTrue("$mood wraps to its first colour", start.distanceTo(end) <= 3)
        }
    }

    @Test
    fun `different tempos never share the same palette family`() {
        val calm = MoodTempoRules.paletteColor(TempoMood.CALM, 0f)
        val groove = MoodTempoRules.paletteColor(TempoMood.GROOVE, 0f)
        val uptempo = MoodTempoRules.paletteColor(TempoMood.UPTEMPO, 0f)
        assertTrue(calm.distanceTo(groove) > 80)
        assertTrue(groove.distanceTo(uptempo) > 80)
        assertTrue(calm.distanceTo(uptempo) > 80)
    }

    // --- engine behaviour --------------------------------------------------

    @Test
    fun `100 bpm kicks settle on groove after the hold time`() {
        val engine = MusicMoodEngine()
        val start = 1_000L
        var last = engine.onFftFrame(0.02f, 0.02f, 0.01f, start)
        for (t in start..start + 8_000L step 50L) {
            val kick = (t - start) % 600L < 50L
            last = engine.onFftFrame(
                bass = if (kick) 0.9f else 0.08f,
                mid = 0.18f,
                high = 0.05f,
                nowMs = t
            )
        }
        assertEquals(TempoMood.GROOVE, last.mood)
        assertTrue("estimated tempo is around 100 BPM but was ${last.bpm}", abs(last.bpm - 100) <= 12)
    }

    @Test
    fun `a mood change waits for the hold time instead of jumping`() {
        val engine = MusicMoodEngine()
        val start = 1_000L
        var reading = engine.onFftFrame(0.02f, 0.02f, 0.01f, start)
        assertEquals(TempoMood.CALM, reading.mood)

        var atOneSecond: MoodReading? = null
        for (t in start..start + 6_000L step 20L) {
            val kick = (t - start) % 230L < 20L
            reading = engine.onFftFrame(
                bass = if (kick) 0.9f else 0.08f,
                mid = 0.18f,
                high = 0.05f,
                nowMs = t
            )
            if (t == start + 1_000L) atOneSecond = reading
        }
        assertEquals("one second of fast kicks must not repaint the room", TempoMood.CALM, atOneSecond?.mood)
        assertEquals(TempoMood.UPTEMPO, reading.mood)
    }

    @Test
    fun `quiet room is reported as silent and clears again on music`() {
        val engine = MusicMoodEngine()
        var reading = engine.onFftFrame(0.001f, 0.001f, 0.001f, 0L)
        for (t in 0L..12_000L step 200L) {
            reading = engine.onFftFrame(0.001f, 0.001f, 0.001f, t)
        }
        assertTrue(reading.isSilent)
        assertEquals(TempoMood.CALM, reading.mood)

        val loud = engine.onFftFrame(0.6f, 0.4f, 0.2f, 12_200L)
        assertFalse(loud.isSilent)
    }

    // --- brightness + smoothing --------------------------------------------

    @Test
    fun `brightness target never drops to zero`() {
        assertEquals(MoodBrightness.MIN, MoodBrightness.target(0, 0f))
        assertTrue(MoodBrightness.target(60, 0f) >= MoodBrightness.MIN)
        assertTrue(MoodBrightness.target(60, 1f) > MoodBrightness.target(60, 0f))
        assertTrue(MoodBrightness.target(100, 1f) <= 100)
    }

    @Test
    fun `a mood change crosses over in small steps`() {
        val smoother = MoodLampSmoother()
        val calm = MoodTempoRules.paletteColor(TempoMood.CALM, 0f)
        val up = MoodTempoRules.paletteColor(TempoMood.UPTEMPO, 0f)
        smoother.snap(calm, 60)

        var previous = smoother.step(up, 66, 600L, MoodFadeSpeed.SLOW.fadeMs)
        for (i in 0 until 40) {
            val next = smoother.step(up, 66, 600L, MoodFadeSpeed.SLOW.fadeMs)
            assertTrue(
                "no channel may jump more than a step",
                abs(next.color.red - previous.color.red) <= 60 &&
                    abs(next.color.green - previous.color.green) <= 60 &&
                    abs(next.color.blue - previous.color.blue) <= 60
            )
            assertTrue("brightness never flashes to black", next.brightness >= MoodBrightness.MIN)
            assertTrue("brightness steps stay gentle", abs(next.brightness - previous.brightness) <= 8)
            previous = next
        }
        assertTrue("colour converges on the new mood", previous.color.distanceTo(up) <= 6)
        assertTrue("brightness converges too", abs(previous.brightness - 66) <= 1)
    }

    @Test
    fun `fade speed defaults to balanced`() {
        assertEquals(MoodFadeSpeed.BALANCED, MoodFadeSpeed.fromKey(null))
        assertEquals(MoodFadeSpeed.SLOW, MoodFadeSpeed.fromKey("SLOW"))
        assertTrue(MoodFadeSpeed.SLOW.fadeMs > MoodFadeSpeed.BALANCED.fadeMs)
    }
}
