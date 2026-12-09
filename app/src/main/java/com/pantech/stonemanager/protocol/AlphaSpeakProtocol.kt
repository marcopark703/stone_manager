package com.pantech.stonemanager.protocol

/**
 * Ported directly from `com.pantech.devices.api.AlphaSpeak` & `AlphaSpeakLink`
 * in `pantech-stone-manager-patched-marco.apk`.
 */
object AlphaSpeakCommand {
    // Connection lifecycle (logical commands inside original service)
    const val CONNECTING = 0x0001
    const val CONNECTING_WELCOMELIGHT = 0x0010
    const val DISCONNECTING = 0x1000

    // Setters (0x02xx)
    const val SET_VOLUME = 0x0201                  // 513, payload [0..30]
    const val SET_MOODLIGHT = 0x0202               // 514, payload [0..100]
    const val SET_MOODCOLORTYPE = 0x0203           // 515, payload [1..5]
    const val SET_MOODCOLOR = 0x0204               // 516, payload [R, G, B]

    const val SET_RUNMOODLIGHT_READY = 0x0211      // 529
    const val SET_RUNMOODLIGHT_RUN = 0x0212        // 530, payload [brightness(0..100), type(1..5), R, G, B]
    const val SET_RUNMOODLIGHT_STOP = 0x0213       // 531

    const val SET_RUNALERT_READY = 0x0221          // 545
    const val SET_RUNALERT_RUN = 0x0222            // 546, payload [repetition, alertColor(1..7)]
    const val SET_RUNALERT_STOP = 0x0223           // 547

    const val SET_RUNSLEEPMODE_READY = 0x0231      // 561
    const val SET_RUNSLEEPMODE_RUN = 0x0232        // 562, payload [mm, ss]
    const val SET_RUNSLEEPMODE_STOP = 0x0233       // 563

    const val SET_RUNWELCOMELIGHTING_READY = 0x0241 // 577
    const val SET_RUNWELCOMELIGHTING_RUN = 0x0242   // 578, payload [welcomeType(1..3)]
    const val SET_RUNWELCOMELIGHTING_STOP = 0x0243  // 579

    const val SET_RUNFRONTLED_READY = 0x0281       // 641
    const val SET_RUNFRONTLED_RUN = 0x0282         // 642, payload [type, tens, units, ms]
    const val SET_RUNFRONTLED_STOP = 0x0283        // 643

    const val SET_RUNEVALUATION_READY = 0x0291     // 657
    const val SET_RUNEVALUATION_RUN = 0x0292       // 658
    const val SET_RUNEVALUATION_STOP = 0x0293      // 659
    const val SET_RUNEVALUATION_SOUND_RUN = 0x0294 // 660
    const val SET_RUNEVALUATION_SOUND_PLAY = 0x0295 // 661

    // Getters (0x04xx)
    const val GET_VOLUME = 0x0401                  // 1025
    const val GET_MOODLIGHT = 0x0402               // 1026
    const val GET_MOODCOLORTYPE = 0x0403           // 1027
    const val GET_MOODCOLOR = 0x0404               // 1028
    const val GET_RUNMOODLIGHT = 0x0411            // 1041
    const val GET_RUNALERT = 0x0421                // 1057
    const val GET_RUNSLEEPMODE = 0x0431            // 1073
    const val GET_RUNWELCOMELIGHTING = 0x0441      // 1089

    // Device telemetry (0x045x)
    const val GET_DEVICENAME = 0x0451              // 1105
    const val GET_FIRMWAREVERSION = 0x0452         // 1106
    const val GET_MACADDRESS = 0x0453              // 1107
    const val GET_CURRENTRSSI = 0x0454             // 1108
    const val GET_BATTERYLEVEL = 0x0455            // 1109
    const val GET_DCSTATE = 0x0456                 // 1110
    const val GET_COUNTWHEEL = 0x0457              // 1111
    const val GET_RUNFRONTLED = 0x0481             // 1153

    // Stone hardware identity filters (from AlphaSpeakLink & AlphaSpeakController)
    const val STONE_NAME_PREFIX = "STONE"
    val PANTECH_OUIS = listOf("2C:30:68", "00:02:5B")

    const val MAX_VOLUME = 30
    const val MAX_BRIGHTNESS = 100
}

/**
 * Exact enum ordinal order from `AlphaSpeakLink$MoodColorType`:
 * `SOLID(0->1), CANDLE(1->2), AURORA(2->3), SEA_WAVE(3->4), FireFly(4->5)`.
 */
enum class MoodColorType(val wireValue: Int, val labelKo: String, val labelEn: String) {
    SOLID(1, "단색", "Solid"),
    CANDLE(2, "캔들", "Candle"),
    AURORA(3, "오로라", "Aurora"),
    SEA_WAVE(4, "파도", "Sea Wave"),
    FIREFLY(5, "반딧불", "FireFly");

    companion object {
        fun fromWireValue(value: Int): MoodColorType? = entries.find { it.wireValue == value }
    }
}

/**
 * Exact enum ordinal order from `AlphaSpeakLink$WelcomeLightMoodColorType`:
 * `NEONSIGH(0->1), FIREFLY(1->2), STARKA(2->3)`.
 */
enum class WelcomeLightType(val wireValue: Int, val labelKo: String, val labelEn: String) {
    NEONSIGH(1, "네온사인", "Neon Sign"),
    FIREFLY(2, "반딧불", "Firefly"),
    STARKA(3, "스타카", "Starka");

    companion object {
        fun fromWireValue(value: Int): WelcomeLightType? = entries.find { it.wireValue == value }
    }
}

/**
 * Exact enum ordinal order from `AlphaSpeakLink$AlertColorType`.
 */
enum class AlertColorType(val wireValue: Int, val labelKo: String) {
    BASIC(1, "기본"),
    RED(2, "레드"),
    YELLOW(3, "옐로우"),
    GREEN(4, "그린"),
    BLUE(5, "블루"),
    PURPLE(6, "퍼플"),
    RAINBOW(7, "레인보우");

    companion object {
        fun fromWireValue(value: Int): AlertColorType? = entries.find { it.wireValue == value }
    }
}

enum class StonePowerState(val rawCode: Int, val labelKo: String) {
    BATTERY(0, "배터리 사용 중"),
    EXTERNAL_POWER_OR_FULL(1, "외부 전원 / 완충"),
    CHARGING(3, "무선·USB 충전 중"),
    UNKNOWN(-1, "알 수 없음");

    companion object {
        fun fromRaw(code: Int): StonePowerState = entries.find { it.rawCode == code } ?: UNKNOWN
    }
}

sealed interface StoneProtocolEvent {
    data class VolumeChanged(val level: Int) : StoneProtocolEvent
    data class MoodBrightnessChanged(val brightness: Int) : StoneProtocolEvent
    data class MoodColorTypeChanged(val type: MoodColorType) : StoneProtocolEvent
    data class MoodColorRgbChanged(val r: Int, val g: Int, val b: Int) : StoneProtocolEvent
    data class MoodLampFullState(
        val isOn: Boolean,
        val brightness: Int,
        val type: MoodColorType,
        val r: Int,
        val g: Int,
        val b: Int
    ) : StoneProtocolEvent
    data class SleepModeState(val isActive: Boolean, val minutes: Int, val seconds: Int) : StoneProtocolEvent
    data class AlertState(val isActive: Boolean) : StoneProtocolEvent
    data class DeviceName(val name: String) : StoneProtocolEvent
    data class FirmwareVersion(val version: String) : StoneProtocolEvent
    data class MacAddress(val mac: String) : StoneProtocolEvent
    data class Rssi(val rssi: Int) : StoneProtocolEvent
    data class BatteryLevel(val step: Int, val rawSecondByte: Int) : StoneProtocolEvent
    data class DcState(val state: StonePowerState, val rawCode: Int) : StoneProtocolEvent
    data class WheelCount(val count: Int) : StoneProtocolEvent
    data class FrontLedState(val isOn: Boolean, val mode: Int) : StoneProtocolEvent

    // CSR GAIA diagnostic events (Vendor 0x000A)
    data class CsrApiVersion(val major: Int, val minor: Int, val rawHex: String) : StoneProtocolEvent
    data class CsrApplicationVersion(val version: String) : StoneProtocolEvent
    data class CsrBatteryVoltage(val millivolts: Int) : StoneProtocolEvent
    data class CsrRssi(val rssi: Int) : StoneProtocolEvent
    data class CsrEqControl(val supported: Boolean, val status: GaiaStatus?, val preset: Int?) : StoneProtocolEvent
    data class CsrBassBoostControl(val supported: Boolean, val status: GaiaStatus?, val enabled: Boolean?) : StoneProtocolEvent
    data class Csr3dEnhancementControl(val supported: Boolean, val status: GaiaStatus?, val enabled: Boolean?) : StoneProtocolEvent
    data class CsrLedControl(val supported: Boolean, val status: GaiaStatus?, val enabled: Boolean?) : StoneProtocolEvent
    data class CsrNotification(val eventId: GaiaEventId, val payloadHex: String) : StoneProtocolEvent

    data class CommandError(val vendorId: Int, val command: Int, val status: GaiaStatus) : StoneProtocolEvent
    data class UnhandledPacket(val packet: GaiaPacket) : StoneProtocolEvent
}

object AlphaSpeakCodec {
    fun buildPantechFrame(command: Int, payload: ByteArray = ByteArray(0)): ByteArray =
        GaiaCodec.frame(GaiaConstants.VENDOR_PANTECH, command, payload)

    fun buildCsrFrame(command: Int, payload: ByteArray = ByteArray(0)): ByteArray =
        GaiaCodec.frame(GaiaConstants.VENDOR_CSR, command, payload)

    fun setVolume(level: Int): ByteArray =
        buildPantechFrame(
            AlphaSpeakCommand.SET_VOLUME,
            byteArrayOf(level.coerceIn(0, AlphaSpeakCommand.MAX_VOLUME).toByte())
        )

    fun setMoodBrightness(brightness: Int): ByteArray =
        buildPantechFrame(
            AlphaSpeakCommand.SET_MOODLIGHT,
            byteArrayOf(brightness.coerceIn(0, AlphaSpeakCommand.MAX_BRIGHTNESS).toByte())
        )

    fun setMoodColorType(type: MoodColorType): ByteArray =
        buildPantechFrame(AlphaSpeakCommand.SET_MOODCOLORTYPE, byteArrayOf(type.wireValue.toByte()))

    fun setMoodColor(r: Int, g: Int, b: Int): ByteArray =
        buildPantechFrame(
            AlphaSpeakCommand.SET_MOODCOLOR,
            byteArrayOf(
                (r and 0xFF).toByte(),
                (g and 0xFF).toByte(),
                (b and 0xFF).toByte()
            )
        )

    fun setRunMoodLightReady(): ByteArray =
        buildPantechFrame(AlphaSpeakCommand.SET_RUNMOODLIGHT_READY)

    fun setRunMoodLightRun(
        brightness: Int,
        type: MoodColorType,
        r: Int,
        g: Int,
        b: Int
    ): ByteArray = buildPantechFrame(
        AlphaSpeakCommand.SET_RUNMOODLIGHT_RUN,
        byteArrayOf(
            brightness.coerceIn(0, AlphaSpeakCommand.MAX_BRIGHTNESS).toByte(),
            type.wireValue.toByte(),
            (r and 0xFF).toByte(),
            (g and 0xFF).toByte(),
            (b and 0xFF).toByte()
        )
    )

    fun setRunMoodLightStop(): ByteArray =
        buildPantechFrame(AlphaSpeakCommand.SET_RUNMOODLIGHT_STOP)

    fun setRunWelcomeLightReady(): ByteArray =
        buildPantechFrame(AlphaSpeakCommand.SET_RUNWELCOMELIGHTING_READY)

    fun setRunWelcomeLightRun(type: WelcomeLightType): ByteArray =
        buildPantechFrame(AlphaSpeakCommand.SET_RUNWELCOMELIGHTING_RUN, byteArrayOf(type.wireValue.toByte()))

    fun setRunWelcomeLightStop(): ByteArray =
        buildPantechFrame(AlphaSpeakCommand.SET_RUNWELCOMELIGHTING_STOP)

    fun setRunSleepModeReady(): ByteArray =
        buildPantechFrame(AlphaSpeakCommand.SET_RUNSLEEPMODE_READY)

    fun setRunSleepModeRun(minutes: Int, seconds: Int): ByteArray =
        buildPantechFrame(
            AlphaSpeakCommand.SET_RUNSLEEPMODE_RUN,
            byteArrayOf((minutes and 0xFF).toByte(), (seconds and 0xFF).toByte())
        )

    fun setRunSleepModeStop(): ByteArray =
        buildPantechFrame(AlphaSpeakCommand.SET_RUNSLEEPMODE_STOP)

    fun setRunAlertReady(): ByteArray =
        buildPantechFrame(AlphaSpeakCommand.SET_RUNALERT_READY)

    fun setRunAlertRun(repetition: Int, colorType: AlertColorType): ByteArray =
        buildPantechFrame(
            AlphaSpeakCommand.SET_RUNALERT_RUN,
            byteArrayOf((repetition and 0xFF).toByte(), colorType.wireValue.toByte())
        )

    fun setRunAlertStop(): ByteArray =
        buildPantechFrame(AlphaSpeakCommand.SET_RUNALERT_STOP)

    fun getVolume(): ByteArray = buildPantechFrame(AlphaSpeakCommand.GET_VOLUME)
    fun getRunMoodLight(): ByteArray = buildPantechFrame(AlphaSpeakCommand.GET_RUNMOODLIGHT)
    fun getDeviceName(): ByteArray = buildPantechFrame(AlphaSpeakCommand.GET_DEVICENAME)
    fun getFirmwareVersion(): ByteArray = buildPantechFrame(AlphaSpeakCommand.GET_FIRMWAREVERSION)
    fun getMacAddress(): ByteArray = buildPantechFrame(AlphaSpeakCommand.GET_MACADDRESS)
    fun getCurrentRssi(): ByteArray = buildPantechFrame(AlphaSpeakCommand.GET_CURRENTRSSI)
    fun getBatteryLevel(): ByteArray = buildPantechFrame(AlphaSpeakCommand.GET_BATTERYLEVEL)
    fun getDcState(): ByteArray = buildPantechFrame(AlphaSpeakCommand.GET_DCSTATE)
    fun getCountWheel(): ByteArray = buildPantechFrame(AlphaSpeakCommand.GET_COUNTWHEEL)
    fun getRunSleepMode(): ByteArray = buildPantechFrame(AlphaSpeakCommand.GET_RUNSLEEPMODE)

    // CSR GAIA commands
    fun csrGetApiVersion(): ByteArray = buildCsrFrame(GaiaCommand.GET_API_VERSION)
    fun csrGetApplicationVersion(): ByteArray = buildCsrFrame(GaiaCommand.GET_APPLICATION_VERSION)
    fun csrGetBatteryLevel(): ByteArray = buildCsrFrame(GaiaCommand.GET_CURRENT_BATTERY_LEVEL)
    fun csrGetRssi(): ByteArray = buildCsrFrame(GaiaCommand.GET_CURRENT_RSSI)
    fun csrGetEqControl(): ByteArray = buildCsrFrame(GaiaCommand.GET_EQ_CONTROL)
    fun csrSetEqControl(preset: Int): ByteArray =
        buildCsrFrame(GaiaCommand.SET_EQ_CONTROL, byteArrayOf((preset and 0xFF).toByte()))
    fun csrSwitchEqControl(): ByteArray = buildCsrFrame(GaiaCommand.SWITCH_EQ_CONTROL)
    fun csrGetBassBoost(): ByteArray = buildCsrFrame(GaiaCommand.GET_BASS_BOOST_CONTROL)
    fun csrSetBassBoost(enabled: Boolean): ByteArray =
        buildCsrFrame(GaiaCommand.SET_BASS_BOOST_CONTROL, byteArrayOf(if (enabled) 1 else 0))
    fun csrToggleBassBoost(): ByteArray = buildCsrFrame(GaiaCommand.TOGGLE_BASS_BOOST_CONTROL)
    fun csrGet3dEnhancement(): ByteArray = buildCsrFrame(GaiaCommand.GET_3D_ENHANCEMENT_CONTROL)
    fun csrSet3dEnhancement(enabled: Boolean): ByteArray =
        buildCsrFrame(GaiaCommand.SET_3D_ENHANCEMENT_CONTROL, byteArrayOf(if (enabled) 1 else 0))
    fun csrToggle3dEnhancement(): ByteArray = buildCsrFrame(GaiaCommand.TOGGLE_3D_ENHANCEMENT_CONTROL)
    fun csrGetLedControl(): ByteArray = buildCsrFrame(GaiaCommand.GET_LED_CONTROL)
    fun csrSetLedControl(enabled: Boolean): ByteArray =
        buildCsrFrame(GaiaCommand.SET_LED_CONTROL, byteArrayOf(if (enabled) 1 else 0))
    fun csrRegisterNotification(eventId: GaiaEventId): ByteArray =
        buildCsrFrame(GaiaCommand.REGISTER_NOTIFICATION, byteArrayOf(eventId.code.toByte()))

    fun parsePacket(packet: GaiaPacket): StoneProtocolEvent {
        return when (packet.vendorId) {
            GaiaConstants.VENDOR_PANTECH -> parsePantechPacket(packet)
            GaiaConstants.VENDOR_CSR -> parseCsrPacket(packet)
            else -> StoneProtocolEvent.UnhandledPacket(packet)
        }
    }

    private fun parsePantechPacket(packet: GaiaPacket): StoneProtocolEvent {
        if (packet.isAcknowledgement && packet.status != GaiaStatus.SUCCESS) {
            return StoneProtocolEvent.CommandError(
                vendorId = packet.vendorId,
                command = packet.command,
                status = packet.status ?: GaiaStatus.NOT_SUPPORTED
            )
        }
        val cmd = packet.command
        return when (cmd) {
            AlphaSpeakCommand.GET_VOLUME,
            AlphaSpeakCommand.SET_VOLUME -> {
                if (packet.payload.isNotEmpty()) {
                    StoneProtocolEvent.VolumeChanged(packet.getUnsignedByte(0))
                } else {
                    StoneProtocolEvent.UnhandledPacket(packet)
                }
            }
            AlphaSpeakCommand.GET_MOODLIGHT -> {
                if (packet.payload.isNotEmpty()) {
                    StoneProtocolEvent.MoodBrightnessChanged(packet.getUnsignedByte(0))
                } else {
                    StoneProtocolEvent.UnhandledPacket(packet)
                }
            }
            AlphaSpeakCommand.GET_MOODCOLORTYPE -> {
                val type = MoodColorType.fromWireValue(packet.getUnsignedByte(0))
                if (type != null) StoneProtocolEvent.MoodColorTypeChanged(type)
                else StoneProtocolEvent.UnhandledPacket(packet)
            }
            AlphaSpeakCommand.GET_MOODCOLOR -> {
                if (packet.payload.size >= 3) {
                    StoneProtocolEvent.MoodColorRgbChanged(
                        r = packet.getUnsignedByte(0),
                        g = packet.getUnsignedByte(1),
                        b = packet.getUnsignedByte(2)
                    )
                } else {
                    StoneProtocolEvent.UnhandledPacket(packet)
                }
            }
            AlphaSpeakCommand.GET_RUNMOODLIGHT -> {
                if (packet.payload.size >= 6) {
                    val isOn = packet.getUnsignedByte(0) == 1
                    val brightness = packet.getUnsignedByte(1)
                    val type = MoodColorType.fromWireValue(packet.getUnsignedByte(2)) ?: MoodColorType.SOLID
                    val r = packet.getUnsignedByte(3)
                    val g = packet.getUnsignedByte(4)
                    val b = packet.getUnsignedByte(5)
                    StoneProtocolEvent.MoodLampFullState(isOn, brightness, type, r, g, b)
                } else {
                    StoneProtocolEvent.UnhandledPacket(packet)
                }
            }
            AlphaSpeakCommand.GET_RUNSLEEPMODE -> {
                if (packet.payload.size >= 3) {
                    StoneProtocolEvent.SleepModeState(
                        isActive = packet.getUnsignedByte(0) == 1,
                        minutes = packet.getUnsignedByte(1),
                        seconds = packet.getUnsignedByte(2)
                    )
                } else {
                    StoneProtocolEvent.UnhandledPacket(packet)
                }
            }
            AlphaSpeakCommand.SET_RUNALERT_READY -> {
                StoneProtocolEvent.AlertState(isActive = packet.getUnsignedByte(0) == 1)
            }
            AlphaSpeakCommand.GET_DEVICENAME -> StoneProtocolEvent.DeviceName(packet.getString())
            AlphaSpeakCommand.GET_FIRMWAREVERSION -> StoneProtocolEvent.FirmwareVersion(packet.getString())
            AlphaSpeakCommand.GET_MACADDRESS -> {
                val raw = packet.getString()
                val formatted = if (raw.contains(":")) raw else raw.replace(Regex("(..)(?!$)"), "$1:")
                StoneProtocolEvent.MacAddress(formatted)
            }
            AlphaSpeakCommand.GET_CURRENTRSSI -> StoneProtocolEvent.Rssi(packet.getByte(0))
            AlphaSpeakCommand.GET_BATTERYLEVEL -> {
                val step = packet.getUnsignedByte(0)
                val second = packet.getUnsignedByte(1)
                StoneProtocolEvent.BatteryLevel(step, second)
            }
            AlphaSpeakCommand.GET_DCSTATE -> {
                val code = packet.getUnsignedByte(0)
                StoneProtocolEvent.DcState(StonePowerState.fromRaw(code), code)
            }
            AlphaSpeakCommand.GET_COUNTWHEEL -> {
                if (packet.payload.size >= 4) {
                    StoneProtocolEvent.WheelCount(packet.getInt(0))
                } else if (packet.payload.isNotEmpty()) {
                    StoneProtocolEvent.WheelCount(packet.getByte(0))
                } else {
                    StoneProtocolEvent.UnhandledPacket(packet)
                }
            }
            AlphaSpeakCommand.GET_RUNFRONTLED -> {
                StoneProtocolEvent.FrontLedState(
                    isOn = packet.getUnsignedByte(0) == 1,
                    mode = packet.getUnsignedByte(1)
                )
            }
            else -> StoneProtocolEvent.UnhandledPacket(packet)
        }
    }

    private fun parseCsrPacket(packet: GaiaPacket): StoneProtocolEvent {
        if (packet.command == GaiaCommand.EVENT_NOTIFICATION) {
            val event = packet.eventId
            if (event != null) {
                val extra = if (packet.rawPayload.size > 1) {
                    packet.rawPayload.copyOfRange(1, packet.rawPayload.size)
                        .joinToString(" ") { "%02X".format(it) }
                } else ""
                return StoneProtocolEvent.CsrNotification(event, extra)
            }
        }

        val status = packet.status
        val success = !packet.isAcknowledgement || status == GaiaStatus.SUCCESS
        return when (packet.command) {
            GaiaCommand.GET_API_VERSION -> if (success && packet.payload.size >= 3) {
                StoneProtocolEvent.CsrApiVersion(
                    major = packet.getUnsignedByte(1),
                    minor = packet.getUnsignedByte(2),
                    rawHex = packet.payload.joinToString(" ") { "%02X".format(it) }
                )
            } else {
                StoneProtocolEvent.CommandError(packet.vendorId, packet.command, status ?: GaiaStatus.NOT_SUPPORTED)
            }
            GaiaCommand.GET_APPLICATION_VERSION -> if (success) {
                StoneProtocolEvent.CsrApplicationVersion(packet.getString())
            } else {
                StoneProtocolEvent.CommandError(packet.vendorId, packet.command, status ?: GaiaStatus.NOT_SUPPORTED)
            }
            GaiaCommand.GET_CURRENT_BATTERY_LEVEL -> if (success && packet.payload.size >= 2) {
                StoneProtocolEvent.CsrBatteryVoltage(packet.getShort(0))
            } else {
                StoneProtocolEvent.CommandError(packet.vendorId, packet.command, status ?: GaiaStatus.NOT_SUPPORTED)
            }
            GaiaCommand.GET_CURRENT_RSSI -> if (success && packet.payload.isNotEmpty()) {
                StoneProtocolEvent.CsrRssi(packet.getByte(0))
            } else {
                StoneProtocolEvent.CommandError(packet.vendorId, packet.command, status ?: GaiaStatus.NOT_SUPPORTED)
            }
            GaiaCommand.GET_EQ_CONTROL,
            GaiaCommand.SET_EQ_CONTROL,
            GaiaCommand.SWITCH_EQ_CONTROL -> StoneProtocolEvent.CsrEqControl(
                supported = success,
                status = status,
                preset = if (success && packet.payload.isNotEmpty()) packet.getUnsignedByte(0) else null
            )
            GaiaCommand.GET_BASS_BOOST_CONTROL,
            GaiaCommand.SET_BASS_BOOST_CONTROL,
            GaiaCommand.TOGGLE_BASS_BOOST_CONTROL -> StoneProtocolEvent.CsrBassBoostControl(
                supported = success,
                status = status,
                enabled = if (success && packet.payload.isNotEmpty()) packet.getUnsignedByte(0) != 0 else null
            )
            GaiaCommand.GET_3D_ENHANCEMENT_CONTROL,
            GaiaCommand.SET_3D_ENHANCEMENT_CONTROL,
            GaiaCommand.TOGGLE_3D_ENHANCEMENT_CONTROL -> StoneProtocolEvent.Csr3dEnhancementControl(
                supported = success,
                status = status,
                enabled = if (success && packet.payload.isNotEmpty()) packet.getUnsignedByte(0) != 0 else null
            )
            GaiaCommand.GET_LED_CONTROL,
            GaiaCommand.SET_LED_CONTROL -> StoneProtocolEvent.CsrLedControl(
                supported = success,
                status = status,
                enabled = if (success && packet.payload.isNotEmpty()) packet.getUnsignedByte(0) != 0 else null
            )
            else -> StoneProtocolEvent.UnhandledPacket(packet)
        }
    }
}
