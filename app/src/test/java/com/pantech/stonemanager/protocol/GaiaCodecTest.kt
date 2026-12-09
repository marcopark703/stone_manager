package com.pantech.stonemanager.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GaiaCodecTest {
    @Test
    fun `frame encodes pantech set mood color identically to Gaia frame`() {
        val bytes = AlphaSpeakCodec.setMoodColor(0xFF, 0x80, 0x20)
        assertArrayEquals(
            byteArrayOf(
                0xFF.toByte(), 0x01, 0x00, 0x03,
                0x50, 0x54,
                0x02, 0x04,
                0xFF.toByte(), 0x80.toByte(), 0x20
            ),
            bytes
        )
    }

    @Test
    fun `frame with checksum computes XOR over header and payload`() {
        val bytes = GaiaCodec.frame(
            vendorId = GaiaConstants.VENDOR_CSR,
            commandId = GaiaCommand.GET_EQ_CONTROL,
            payload = ByteArray(0),
            useChecksum = true
        )
        assertEquals(9, bytes.size)
        var xor = 0
        for (i in 0 until bytes.size - 1) {
            xor = xor xor (bytes[i].toInt() and 0xFF)
        }
        assertEquals(xor.toByte(), bytes.last())
    }

    @Test
    fun `scanner parses fragmented stream and strips ack status byte`() {
        val ackFrame = GaiaCodec.frame(
            vendorId = GaiaConstants.VENDOR_PANTECH,
            commandId = AlphaSpeakCommand.GET_RUNMOODLIGHT or GaiaConstants.ACK_MASK,
            payload = byteArrayOf(0x00, 0x01, 0x50, 0x03, 0x10, 0x20, 0x30)
        )
        val scanner = GaiaStreamScanner()
        val packets = mutableListOf<GaiaPacket>()
        scanner.feed(ackFrame.copyOfRange(0, 4)) { packets.add(it) }
        scanner.feed(ackFrame.copyOfRange(4, ackFrame.size)) { packets.add(it) }

        assertEquals(1, packets.size)
        val event = AlphaSpeakCodec.parsePacket(packets.first())
        assertTrue(event is StoneProtocolEvent.MoodLampFullState)
        val state = event as StoneProtocolEvent.MoodLampFullState
        assertTrue(state.isOn)
        assertEquals(80, state.brightness)
        assertEquals(MoodColorType.AURORA, state.type)
        assertEquals(0x10, state.r)
        assertEquals(0x20, state.g)
        assertEquals(0x30, state.b)
    }
}
