package com.pantech.stonemanager.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ColorSlotsTest {

    @Test
    fun `first install with no saved value gives the six curated swatches`() {
        val slots = ColorSlots.parse(null)
        assertEquals(6, slots.size)
        assertEquals(ColorSlots.DEFAULTS, slots)
    }

    @Test
    fun `encode then parse keeps the order and empty slots`() {
        val edited = ColorSlots.withSlot(ColorSlots.DEFAULTS, 2, null)
        val roundTrip = ColorSlots.parse(ColorSlots.encode(edited))
        assertEquals(edited, roundTrip)
        assertEquals("", roundTrip[2])
        assertEquals("FFBE73", roundTrip[0])
    }

    @Test
    fun `trailing empty slots survive the round trip`() {
        val cleared = ColorSlots.withSlot(ColorSlots.DEFAULTS, 5, "")
        val roundTrip = ColorSlots.parse(ColorSlots.encode(cleared))
        assertEquals(6, roundTrip.size)
        assertEquals("", roundTrip[5])
    }

    @Test
    fun `hex and rgb conversions use uppercase six digit values`() {
        assertEquals("FFBE73", ColorSlots.hexOf(255, 190, 115))
        assertEquals("FFFFFF", ColorSlots.hexOf(999, 255, -5))
        assertEquals(Triple(255, 190, 115), ColorSlots.rgbOf("#ffbe73"))
        assertEquals(null, ColorSlots.rgbOf(""))
        assertNull(ColorSlots.rgbOf("not-a-color"))
    }
}
