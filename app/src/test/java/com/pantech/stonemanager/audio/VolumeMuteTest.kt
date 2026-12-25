package com.pantech.stonemanager.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeMuteTest {

    @Test
    fun `mute drops the speaker to silence and keeps the level to restore`() {
        val muted = VolumeMute.toggle(volume = 17, lastAudibleVolume = 17)
        assertEquals(0, muted.volume)
        assertTrue(muted.isMuted)
        assertEquals(17, muted.lastAudibleVolume)
    }

    @Test
    fun `the second tap restores exactly the level the user had before muting`() {
        val muted = VolumeMute.toggle(volume = 23, lastAudibleVolume = 23)
        val unmuted = VolumeMute.toggle(muted.volume, muted.lastAudibleVolume)
        assertEquals(23, unmuted.volume)
        assertFalse(unmuted.isMuted)
        assertEquals(23, unmuted.lastAudibleVolume)
    }

    @Test
    fun `unmuting without history uses the default level instead of staying silent`() {
        val fromZero = VolumeMute.toggle(volume = 0, lastAudibleVolume = 0)
        assertEquals(VolumeMute.DEFAULT_UNMUTE_VOLUME, fromZero.volume)
        assertFalse(fromZero.isMuted)

        val fromBrokenHistory = VolumeMute.toggle(volume = 0, lastAudibleVolume = 99)
        assertEquals(VolumeMute.DEFAULT_UNMUTE_VOLUME, fromBrokenHistory.volume)
        assertFalse(fromBrokenHistory.isMuted)
    }

    @Test
    fun `dragging the gauge to zero counts as muted and dragging up unmutes`() {
        val silent = VolumeMute.afterVolumeChange(level = 0, lastAudibleVolume = 12)
        assertEquals(0, silent.volume)
        assertTrue(silent.isMuted)
        assertEquals(12, silent.lastAudibleVolume)

        val up = VolumeMute.afterVolumeChange(level = 5, lastAudibleVolume = silent.lastAudibleVolume)
        assertEquals(5, up.volume)
        assertFalse(up.isMuted)
        assertEquals(5, up.lastAudibleVolume)
    }

    @Test
    fun `volume changes stay inside the speaker range`() {
        assertEquals(0, VolumeMute.afterVolumeChange(-3, 4).volume)
        assertEquals(VolumeMute.MAX_VOLUME, VolumeMute.afterVolumeChange(99, 4).volume)
    }

    @Test
    fun `a level read back from the speaker rebuilds the mute state`() {
        assertTrue(VolumeMute.fromVolume(0, 9).isMuted)
        assertEquals(9, VolumeMute.fromVolume(0, 9).lastAudibleVolume)
        assertFalse(VolumeMute.fromVolume(4, 9).isMuted)
        assertEquals(4, VolumeMute.fromVolume(4, 9).lastAudibleVolume)
    }
}
