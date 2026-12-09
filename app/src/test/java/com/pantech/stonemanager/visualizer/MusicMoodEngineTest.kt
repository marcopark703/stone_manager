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

    @Test
    fun `histogram folding puts 75 and 150 bpm in the same cluster`() {
        assertEquals(75f, MoodTempoRules.foldIntoBeatRange(75f), 0.01f)
        assertEquals(75f, MoodTempoRules.foldIntoBeatRange(150f), 0.01f)
        assertEquals(128f, MoodTempoRules.foldIntoBeatRange(128f), 0.01f)
        assertEquals(70f, MoodTempoRules.foldIntoBeatRange(35f), 0.01f)
    }

    @Test
    fun `octave correction follows the song energy not just the interval`() {
        // Quiet ballad read twice as fast: halve back to a candle tempo.
        assertEquals(75f, MoodTempoRules.correctOctave(150f, 0.20f, 0.10f), 0.01f)
        // A quiet song measured at 118~140 BPM is halved back to a candle tempo.
        assertEquals(66f, MoodTempoRules.correctOctave(132f, 0.18f, 0.05f), 0.01f)
        // Loud, bright fast song read at half speed: double it back.
        assertEquals(150f, MoodTempoRules.correctOctave(75f, 0.70f, 0.20f), 0.01f)
        // Already sensible tempos stay put.
        assertEquals(128f, MoodTempoRules.correctOctave(128f, 0.75f, 0.25f), 0.01f)
        assertEquals(100f, MoodTempoRules.correctOctave(100f, 0.22f, 0.08f), 0.01f)
    }

    // --- automatic transition speed ----------------------------------------

    @Test
    fun `transition speed is chosen from the tempo`() {
        assertEquals(MoodTransitionSpeed.SLOW, MoodTransitionSpeed.forMood(TempoMood.CALM))
        assertEquals(MoodTransitionSpeed.BALANCED, MoodTransitionSpeed.forMood(TempoMood.GROOVE))
        assertEquals(MoodTransitionSpeed.FAST, MoodTransitionSpeed.forMood(TempoMood.UPTEMPO))

        assertEquals(MoodTransitionSpeed.SLOW, MoodTransitionSpeed.forBpm(72))
        assertEquals(MoodTransitionSpeed.BALANCED, MoodTransitionSpeed.forBpm(104))
        assertEquals(MoodTransitionSpeed.FAST, MoodTransitionSpeed.forBpm(142))
        assertEquals(MoodTransitionSpeed.BALANCED, MoodTransitionSpeed.forBpm(0))
    }

    @Test
    fun `transition timings match the requested feel`() {
        assertEquals(5_500L, MoodTransitionSpeed.SLOW.fadeMs)
        assertEquals(850L, MoodTransitionSpeed.SLOW.dispatchIntervalMs)
        assertEquals(2_600L, MoodTransitionSpeed.BALANCED.fadeMs)
        assertEquals(600L, MoodTransitionSpeed.BALANCED.dispatchIntervalMs)
        assertEquals(1_300L, MoodTransitionSpeed.FAST.fadeMs)
        assertEquals(450L, MoodTransitionSpeed.FAST.dispatchIntervalMs)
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
    fun `mood colour families do not overlap`() {
        // Candle: warm only, no blue tone.
        TempoMood.CALM.palette.forEach { color ->
            assertTrue("촛불 is warm and must not carry blue: $color", color.blue <= 130)
            assertTrue("촛불 is warm: $color", color.red >= 250)
        }
        // Ocean: cool only, no warm red.
        TempoMood.GROOVE.palette.forEach { color ->
            assertTrue("오션 must stay cool: $color", color.red <= 60)
        }
        // Neon: hot magenta/coral/purple, never a calm tone.
        TempoMood.UPTEMPO.palette.forEach { color ->
            assertTrue("네온 stays hot: $color", color.green <= 90)
            assertTrue("네온 stays vivid: $color", color.red >= 150)
        }
        TempoMood.entries.forEach { a ->
            TempoMood.entries.filter { it != a }.forEach { b ->
                a.palette.forEach { ca ->
                    b.palette.forEach { cb ->
                        assertTrue("$a and $b share a colour zone", ca.distanceTo(cb) > 100)
                    }
                }
            }
        }
    }

    // --- engine: spectral flux beat detection ------------------------------

    @Test
    fun `spectral flux finds 100 bpm kicks and settles on groove`() {
        val engine = MusicMoodEngine()
        val start = 1_000L
        var last = engine.onFftFrame(0.02f, 0.02f, 0.01f, start, quietBands())
        for (t in start..start + 9_000L step 50L) {
            val kick = (t - start) % 600L < 50L
            last = engine.onFftFrame(
                bass = if (kick) 0.80f else 0.10f,
                mid = 0.18f,
                high = 0.05f,
                nowMs = t,
                lowBands = kickBands(kick, 0.60f, 0.05f)
            )
        }
        assertEquals(TempoMood.GROOVE, last.mood)
        assertTrue("estimated tempo is around 100 BPM but was ${last.bpm}", abs(last.bpm - 100) <= 10)
        assertEquals(MoodTransitionSpeed.BALANCED, last.transition)
    }

    @Test
    fun `a calm song whose bass doubles the beat is not pushed to neon`() {
        // 75 BPM song with a soft bass attack every 400 ms (apparent 150 BPM).
        val engine = MusicMoodEngine()
        val start = 1_000L
        var last = engine.onFftFrame(0.02f, 0.02f, 0.01f, start, quietBands())
        for (t in start..start + 10_000L step 50L) {
            val attack = (t - start) % 400L < 50L
            last = engine.onFftFrame(
                bass = if (attack) 0.30f else 0.06f,
                mid = 0.12f,
                high = 0.03f,
                nowMs = t,
                lowBands = kickBands(attack, 0.30f, 0.03f)
            )
        }
        assertEquals(TempoMood.CALM, last.mood)
        assertTrue("slow song must stay under the fast threshold, was ${last.bpm}", last.bpm in 60..90)
        assertEquals(MoodTransitionSpeed.SLOW, last.transition)
    }

    @Test
    fun `fast bright music stays uptempo with the fast transition`() {
        val engine = MusicMoodEngine()
        val start = 1_000L
        var last = engine.onFftFrame(0.02f, 0.02f, 0.01f, start, quietBands())
        for (t in start..start + 9_000L step 40L) {
            val attack = (t - start) % 470L < 40L
            last = engine.onFftFrame(
                bass = if (attack) 0.85f else 0.30f,
                mid = 0.35f,
                high = 0.28f,
                nowMs = t,
                lowBands = kickBands(attack, 0.55f, 0.18f)
            )
        }
        assertEquals(TempoMood.UPTEMPO, last.mood)
        assertTrue("tempo should sit near 128 BPM but was ${last.bpm}", last.bpm >= 115)
        assertEquals(MoodTransitionSpeed.FAST, last.transition)
    }

    @Test
    fun `a steady bass pad produces no false kicks`() {
        val engine = MusicMoodEngine()
        var last = engine.onFftFrame(0.5f, 0.2f, 0.05f, 0L, steadyBands(0.45f))
        for (t in 0L..12_000L step 50L) {
            last = engine.onFftFrame(0.5f, 0.2f, 0.05f, t, steadyBands(0.45f))
        }
        assertEquals("a held bass note is not a beat", 0, last.bpm)
    }

    @Test
    fun `bass-only frames still work through the fallback peak detector`() {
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
        assertTrue(abs(last.bpm - 100) <= 12)
    }

    // --- engine behaviour --------------------------------------------------

    @Test
    fun `a mood change waits for the hold time instead of jumping`() {
        val engine = MusicMoodEngine()
        val start = 1_000L
        var reading = engine.onFftFrame(0.02f, 0.02f, 0.01f, start, quietBands())
        assertEquals(TempoMood.CALM, reading.mood)

        var atOneSecond: MoodReading? = null
        for (t in start..start + 6_000L step 20L) {
            val kick = (t - start) % 600L < 20L
            reading = engine.onFftFrame(
                bass = if (kick) 0.9f else 0.08f,
                mid = 0.18f,
                high = 0.05f,
                nowMs = t,
                lowBands = kickBands(kick, 0.60f, 0.05f)
            )
            if (t == start + 1_000L) atOneSecond = reading
        }
        assertEquals("one second of faster kicks must not repaint the room", TempoMood.CALM, atOneSecond?.mood)
        assertEquals(TempoMood.GROOVE, reading.mood)
    }

    @Test
    fun `quiet room is reported as silent and clears again on music`() {
        val engine = MusicMoodEngine()
        var reading = engine.onFftFrame(0.001f, 0.001f, 0.001f, 0L, quietBands())
        for (t in 0L..12_000L step 200L) {
            reading = engine.onFftFrame(0.001f, 0.001f, 0.001f, t, quietBands())
        }
        assertTrue(reading.isSilent)
        assertEquals(TempoMood.CALM, reading.mood)

        val loud = engine.onFftFrame(0.6f, 0.4f, 0.2f, 12_200L, steadyBands(0.5f))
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

        var previous = smoother.step(up, 66, 850L, MoodTransitionSpeed.SLOW.fadeMs)
        for (i in 0 until 40) {
            val next = smoother.step(up, 66, 850L, MoodTransitionSpeed.SLOW.fadeMs)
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
    fun `a fast transition still converges over several packets`() {
        val smoother = MoodLampSmoother()
        smoother.snap(MoodTempoRules.paletteColor(TempoMood.CALM, 0f), 50)
        val target = MoodTempoRules.paletteColor(TempoMood.UPTEMPO, 0f)
        var lamp = smoother.step(target, 55, 450L, MoodTransitionSpeed.FAST.fadeMs)
        var packets = 1
        while (lamp.color.distanceTo(target) > 6 && packets < 12) {
            lamp = smoother.step(target, 55, 450L, MoodTransitionSpeed.FAST.fadeMs)
            packets++
        }
        assertTrue("fast fade should take a few packets, not one", packets in 3..10)
        assertTrue(lamp.color.distanceTo(target) <= 6)
    }

    // --- helpers ------------------------------------------------------------

    private fun kickBands(kick: Boolean, attackLevel: Float, restLevel: Float): FloatArray =
        FloatArray(6) { if (kick) attackLevel else restLevel }

    private fun steadyBands(level: Float): FloatArray = FloatArray(6) { level }

    private fun quietBands(): FloatArray = FloatArray(6) { 0.001f }
}
