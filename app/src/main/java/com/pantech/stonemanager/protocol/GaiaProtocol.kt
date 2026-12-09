package com.pantech.stonemanager.protocol

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

/**
 * Ported directly from `com.csr.gaia.library.Gaia`, `GaiaLink`, and `GaiaPacket`
 * in `pantech-stone-manager-patched-marco.apk`.
 */
object GaiaConstants {
    val GAIA_UUID: UUID = UUID.fromString("00001107-D102-11E1-9B23-00025B00A5A5")
    val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    const val SOF: Byte = 0xFF.toByte()
    const val PROTOCOL_VERSION: Byte = 0x01
    const val DEFAULT_FLAGS: Byte = 0x00
    const val FLAG_CHECK: Int = 0x01

    const val VENDOR_CSR: Int = 0x000A       // 10
    const val VENDOR_PANTECH: Int = 0x5054   // 20564 ("PT")
    const val VENDOR_NONE: Int = 0x7FFE      // 32766

    const val COMMAND_MASK: Int = 0x7FFF     // 32767
    const val ACK_MASK: Int = 0x8000         // 32768

    const val MAX_PAYLOAD: Int = 254
    const val HEADER_SIZE: Int = 8
    const val MAX_PACKET: Int = 270
}

enum class GaiaStatus(val code: Int) {
    SUCCESS(0),
    NOT_SUPPORTED(1),
    NOT_AUTHENTICATED(2),
    INSUFFICIENT_RESOURCES(3),
    AUTHENTICATING(4),
    INVALID_PARAMETER(5),
    INCORRECT_STATE(6);

    companion object {
        fun fromCode(code: Int): GaiaStatus? = entries.getOrNull(code)
    }
}

enum class GaiaEventId(val code: Int) {
    START(0),
    RSSI_LOW_THRESHOLD(1),
    RSSI_HIGH_THRESHOLD(2),
    BATTERY_LOW_THRESHOLD(3),
    BATTERY_HIGH_THRESHOLD(4),
    DEVICE_STATE_CHANGED(5),
    PIO_CHANGED(6),
    DEBUG_MESSAGE(7),
    BATTERY_CHARGED(8),
    CHARGER_CONNECTION(9),
    CAPSENSE_UPDATE(10),
    USER_ACTION(11),
    SPEECH_RECOGNITION(12),
    AV_COMMAND(13),
    REMOTE_BATTERY_LEVEL(14),
    KEY(15),
    DFU_STATE(16),
    UART_RECEIVED_DATA(17),
    VMU_PACKET(18);

    companion object {
        fun fromCode(code: Int): GaiaEventId? = entries.getOrNull(code)
    }
}

object GaiaCommand {
    // Control (0x02xx)
    const val CHANGE_VOLUME = 0x0201
    const val POWER_OFF = 0x0204
    const val SET_LED_CONTROL = 0x0207
    const val PLAY_TONE = 0x0209
    const val SET_VOICE_PROMPT_CONTROL = 0x020A
    const val SET_EQ_CONTROL = 0x0214          // 532
    const val SET_BASS_BOOST_CONTROL = 0x0215  // 533
    const val SET_3D_ENHANCEMENT_CONTROL = 0x0216 // 534
    const val SWITCH_EQ_CONTROL = 0x0217       // 535
    const val TOGGLE_BASS_BOOST_CONTROL = 0x0218 // 536
    const val TOGGLE_3D_ENHANCEMENT_CONTROL = 0x0219 // 537
    const val AV_REMOTE_CONTROL = 0x021F       // 543
    const val SET_USER_EQ_CONTROL = 0x0220     // 544

    // Getters (0x028x - 0x03xx)
    const val GET_LED_CONTROL = 0x0287         // 647
    const val GET_VOICE_PROMPT_CONTROL = 0x028A // 650
    const val GET_EQ_CONTROL = 0x0294          // 660
    const val GET_BASS_BOOST_CONTROL = 0x0295  // 661
    const val GET_3D_ENHANCEMENT_CONTROL = 0x0296 // 662
    const val GET_USER_EQ_CONTROL = 0x02A0     // 672

    // Status (0x03xx)
    const val GET_API_VERSION = 0x0300         // 768
    const val GET_CURRENT_RSSI = 0x0301        // 769
    const val GET_CURRENT_BATTERY_LEVEL = 0x0302 // 770
    const val GET_MODULE_ID = 0x0303           // 771
    const val GET_APPLICATION_VERSION = 0x0304 // 772
    const val GET_PIO_STATE = 0x0306           // 774

    // Notifications (0x40xx)
    const val REGISTER_NOTIFICATION = 0x4001   // 16385
    const val CANCEL_NOTIFICATION = 0x4002     // 16386
    const val EVENT_NOTIFICATION = 0x4003      // 16387
    const val GET_NOTIFICATION = 0x4081        // 16513
}

data class GaiaPacket(
    val vendorId: Int,
    val commandId: Int,
    val rawPayload: ByteArray,
    val flags: Byte = 0
) {
    val isAcknowledgement: Boolean
        get() = (commandId and GaiaConstants.ACK_MASK) != 0

    val command: Int
        get() = commandId and GaiaConstants.COMMAND_MASK

    val status: GaiaStatus?
        get() = if (isAcknowledgement && rawPayload.isNotEmpty()) {
            GaiaStatus.fromCode(rawPayload[0].toInt() and 0xFF)
        } else {
            null
        }

    val isSuccessAck: Boolean
        get() = isAcknowledgement && status == GaiaStatus.SUCCESS

    /**
     * Mirrors `AlphaSpeakPacket.buildPacket`: for ACK packets, strips byte 0 (status)
     * so payload indices match the AlphaSpeak handler offsets.
     * For non-ACK unsolicited notifications, returns [rawPayload] directly.
     */
    val payload: ByteArray
        get() = if (isAcknowledgement) {
            if (rawPayload.size > 1) rawPayload.copyOfRange(1, rawPayload.size) else ByteArray(0)
        } else {
            rawPayload
        }

    val eventId: GaiaEventId?
        get() = if (vendorId == GaiaConstants.VENDOR_CSR &&
            command == GaiaCommand.EVENT_NOTIFICATION &&
            rawPayload.isNotEmpty()
        ) {
            GaiaEventId.fromCode(rawPayload[0].toInt() and 0xFF)
        } else {
            null
        }

    fun getByte(index: Int): Int =
        if (index in payload.indices) payload[index].toInt() else 0

    fun getUnsignedByte(index: Int): Int =
        if (index in payload.indices) payload[index].toInt() and 0xFF else 0

    fun getShort(index: Int): Int {
        if (index + 1 >= payload.size) return 0
        return ((payload[index].toInt() and 0xFF) shl 8) or (payload[index + 1].toInt() and 0xFF)
    }

    fun getInt(index: Int): Int {
        if (index + 3 >= payload.size) return 0
        return ByteBuffer.wrap(payload, index, 4).order(ByteOrder.BIG_ENDIAN).int
    }

    fun getString(): String =
        if (payload.isNotEmpty()) String(payload, Charsets.UTF_8).trimEnd('\u0000') else ""

    fun toHexSummary(): String {
        val kind = if (isAcknowledgement) "ACK(${status?.name ?: "?"})" else "CMD"
        val body = rawPayload.joinToString(" ") { "%02X".format(it) }
        return "V=0x%04X C=0x%04X [$kind] %s".format(vendorId, command, body).trim()
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is GaiaPacket) return false
        return vendorId == other.vendorId &&
            commandId == other.commandId &&
            flags == other.flags &&
            rawPayload.contentEquals(other.rawPayload)
    }

    override fun hashCode(): Int {
        var result = vendorId
        result = 31 * result + commandId
        result = 31 * result + flags
        result = 31 * result + rawPayload.contentHashCode()
        return result
    }
}

object GaiaCodec {
    /**
     * Frames a GAIA packet identically to `Gaia.frame(vendorId, commandId, payload, length, flags)`:
     * `[0xFF, 0x01, flags, payloadLen, vendorHi, vendorLo, cmdHi, cmdLo, ...payload, (xorChecksum?)]`
     */
    fun frame(
        vendorId: Int,
        commandId: Int,
        payload: ByteArray = ByteArray(0),
        useChecksum: Boolean = false
    ): ByteArray {
        require(payload.size <= GaiaConstants.MAX_PAYLOAD) {
            "GAIA payload length ${payload.size} exceeds max ${GaiaConstants.MAX_PAYLOAD}"
        }
        val flags: Byte = if (useChecksum) GaiaConstants.FLAG_CHECK.toByte() else GaiaConstants.DEFAULT_FLAGS
        val totalLen = GaiaConstants.HEADER_SIZE + payload.size + if (useChecksum) 1 else 0
        val out = ByteArray(totalLen)
        out[0] = GaiaConstants.SOF
        out[1] = GaiaConstants.PROTOCOL_VERSION
        out[2] = flags
        out[3] = payload.size.toByte()
        out[4] = ((vendorId ushr 8) and 0xFF).toByte()
        out[5] = (vendorId and 0xFF).toByte()
        out[6] = ((commandId ushr 8) and 0xFF).toByte()
        out[7] = (commandId and 0xFF).toByte()
        if (payload.isNotEmpty()) {
            System.arraycopy(payload, 0, out, GaiaConstants.HEADER_SIZE, payload.size)
        }
        if (useChecksum) {
            var xor = 0
            for (i in 0 until totalLen - 1) {
                xor = xor xor (out[i].toInt() and 0xFF)
            }
            out[totalLen - 1] = xor.toByte()
        }
        return out
    }

    fun parse(frameBytes: ByteArray, length: Int = frameBytes.size): GaiaPacket? {
        if (length < GaiaConstants.HEADER_SIZE) return null
        if (frameBytes[0] != GaiaConstants.SOF) return null
        val flags = frameBytes[2]
        val hasChecksum = (flags.toInt() and GaiaConstants.FLAG_CHECK) != 0
        val payloadLen = length - GaiaConstants.HEADER_SIZE - if (hasChecksum) 1 else 0
        if (payloadLen < 0) return null

        if (hasChecksum) {
            var xor = 0
            for (i in 0 until length - 1) {
                xor = xor xor (frameBytes[i].toInt() and 0xFF)
            }
            if (xor.toByte() != frameBytes[length - 1]) {
                return null
            }
        }

        val vendorId = ((frameBytes[4].toInt() and 0xFF) shl 8) or (frameBytes[5].toInt() and 0xFF)
        val commandId = ((frameBytes[6].toInt() and 0xFF) shl 8) or (frameBytes[7].toInt() and 0xFF)
        val rawPayload = if (payloadLen > 0) {
            frameBytes.copyOfRange(GaiaConstants.HEADER_SIZE, GaiaConstants.HEADER_SIZE + payloadLen)
        } else {
            ByteArray(0)
        }
        return GaiaPacket(vendorId = vendorId, commandId = commandId, rawPayload = rawPayload, flags = flags)
    }
}

/**
 * Stateful byte-stream frame scanner ported from `GaiaLink$Reader.scanStream`.
 */
class GaiaStreamScanner {
    private val buffer = ByteArray(GaiaConstants.MAX_PACKET)
    private var packetLength = 0
    private var expected = GaiaConstants.MAX_PAYLOAD
    private var flags = 0

    fun feed(chunk: ByteArray, count: Int = chunk.size, onPacket: (GaiaPacket) -> Unit) {
        for (i in 0 until count) {
            val b = chunk[i]
            if (packetLength > 0 && packetLength < GaiaConstants.MAX_PACKET) {
                buffer[packetLength] = b
                when (packetLength) {
                    2 -> flags = b.toInt() and 0xFF
                    3 -> {
                        val payloadLen = b.toInt() and 0xFF
                        val checksumByte = if ((flags and GaiaConstants.FLAG_CHECK) != 0) 1 else 0
                        expected = GaiaConstants.HEADER_SIZE + payloadLen + checksumByte
                    }
                }
                packetLength++
                if (packetLength >= expected) {
                    GaiaCodec.parse(buffer, packetLength)?.let(onPacket)
                    reset()
                } else if (packetLength >= GaiaConstants.MAX_PACKET) {
                    reset()
                }
            } else if (b == GaiaConstants.SOF) {
                buffer[0] = b
                packetLength = 1
                expected = GaiaConstants.MAX_PAYLOAD
                flags = 0
            }
        }
    }

    fun reset() {
        packetLength = 0
        expected = GaiaConstants.MAX_PAYLOAD
        flags = 0
    }
}
