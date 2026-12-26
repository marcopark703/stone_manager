package com.pantech.stonemanager

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.pantech.stonemanager.alarm.StoneAlarmScheduler
import com.pantech.stonemanager.audio.VolumeMute
import com.pantech.stonemanager.bluetooth.ConnectionStatus
import com.pantech.stonemanager.bluetooth.DiscoveredStoneDevice
import com.pantech.stonemanager.bluetooth.PacketLogEntry
import com.pantech.stonemanager.bluetooth.StoneBluetoothClient
import com.pantech.stonemanager.bluetooth.TransportChannel
import com.pantech.stonemanager.data.AudioOutputMode
import com.pantech.stonemanager.data.ColorSlots
import com.pantech.stonemanager.data.StonePersistedSettings
import com.pantech.stonemanager.data.StonePreferences
import com.pantech.stonemanager.data.ThemePreference
import com.pantech.stonemanager.data.WelcomeHomeRule
import com.pantech.stonemanager.nfc.StoneNfcHandler
import com.pantech.stonemanager.nfc.StoneNfcTagResult
import com.pantech.stonemanager.protocol.AlphaSpeakCodec
import com.pantech.stonemanager.protocol.AlphaSpeakCommand
import com.pantech.stonemanager.protocol.AlertColorType
import com.pantech.stonemanager.protocol.GaiaEventId
import com.pantech.stonemanager.protocol.GaiaStatus
import com.pantech.stonemanager.protocol.MoodColorType
import com.pantech.stonemanager.protocol.StonePowerState
import com.pantech.stonemanager.protocol.StoneProtocolEvent
import com.pantech.stonemanager.protocol.WelcomeLightType
import com.pantech.stonemanager.service.StoneService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.pow
import kotlin.math.roundToInt

data class DiagnosticProbeResult(
    val supported: Boolean? = null,
    val detail: String = "미테스트"
)

data class StoneDiagnosticsState(
    val apiVersion: String = "-",
    val appVersion: String = "-",
    val csrBatteryMv: Int? = null,
    val eqProbe: DiagnosticProbeResult = DiagnosticProbeResult(),
    val bassBoostProbe: DiagnosticProbeResult = DiagnosticProbeResult(),
    val threeDProbe: DiagnosticProbeResult = DiagnosticProbeResult(),
    val ledProbe: DiagnosticProbeResult = DiagnosticProbeResult(),
    val eqPreset: Int = 0,
    val bassBoostOn: Boolean = false,
    val threeDOn: Boolean = false,
    val csrLedOn: Boolean = true,
    val lastWheelCount: Int? = null,
    val lastNotification: String = "-"
)

data class SleepTimerState(
    val isActive: Boolean = false,
    val totalSeconds: Int = 0,
    val remainingSeconds: Int = 0,
    val isFadingOut: Boolean = false
)

data class StoneUiState(
    val connectionStatus: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val activeTransport: TransportChannel = TransportChannel.NONE,
    val connectedDevice: DiscoveredStoneDevice? = null,
    val connectingAddress: String? = null,
    val discoveredDevices: List<DiscoveredStoneDevice> = emptyList(),
    val isScanning: Boolean = false,
    val errorMessage: String? = null,
    val isA2dpConnected: Boolean = false,
    val isA2dpConnecting: Boolean = false,
    val a2dpMessage: String? = null,
    val audioOutputMode: AudioOutputMode = AudioOutputMode.STONE_A2DP,

    // Hardware telemetry
    val deviceName: String = "SKY STONE (SL-100)",
    val firmwareVersion: String = "-",
    val hardwareMac: String = "-",
    val batteryStep: Int = -1, // 0..5 from PT_COMMAND_GET_BATTERYLEVEL
    val batteryPercentEstimate: Int? = null,
    val powerState: StonePowerState = StonePowerState.UNKNOWN,
    val rssiDbm: Int? = null,
    val wheelCount: Int = 0,

    // Audio & Lamp state
    val volume: Int = 15,
    /** The speaker is silent because the user muted it (SET_VOLUME(0)), not because they chose 0. */
    val isMuted: Boolean = false,
    /** Level the mute button restores; always 1..30. */
    val lastAudibleVolume: Int = VolumeMute.DEFAULT_UNMUTE_VOLUME,
    val lampOn: Boolean = false,
    val lampBrightness: Int = 75,
    val lampPattern: MoodColorType = MoodColorType.SOLID,
    val lampRed: Int = 255,
    val lampGreen: Int = 180,
    val lampBlue: Int = 110,

    // Media transport
    val isMusicPlaying: Boolean = false,

    // Alarm & Sleep
    val alarmEnabled: Boolean = false,
    val alarmHour: Int = 7,
    val alarmMinute: Int = 30,
    val alarmFadeSeconds: Int = 600,
    val alarmTargetBrightness: Int = 100,
    val alarmRingtoneUri: String = "",
    val isAlarmRinging: Boolean = false,
    val nextAlarmTriggerMs: Long? = null,
    val sleepMinutes: Int = 30,
    val sleepFadeSeconds: Int = 60,
    val sleepAutoDisconnect: Boolean = true,
    val sleepTimer: SleepTimerState = SleepTimerState(),

    // NFC & Welcome
    val nfcAvailable: Boolean = false,
    val nfcEnabled: Boolean = false,
    val nfcWelcomeEnabled: Boolean = true,
    val nfcWelcomeLight: WelcomeLightType = WelcomeLightType.FIREFLY,
    val nfcWelcomeSoundEnabled: Boolean = true,
    val lastNfcEventMessage: String? = null,

    // Theme & Diagnostics
    val themePreference: ThemePreference = ThemePreference.DARK,
    val diagnostics: StoneDiagnosticsState = StoneDiagnosticsState(),
    val packetLogs: List<PacketLogEntry> = emptyList(),
    val lastDeviceMac: String = "",

    // v2.2.1: six editable saved colour slots (hex or empty) + 귀가 자동 웰컴
    val savedColorSlots: List<String> = ColorSlots.DEFAULTS,
    val welcomeHomeEnabled: Boolean = false,
    val lastDisconnectedAtMs: Long = 0L
)

class StoneManager(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val preferences = StonePreferences(appContext)
    val bluetooth = StoneBluetoothClient(appContext)

    private val _state = MutableStateFlow(
        StoneUiState(
            nfcAvailable = StoneNfcHandler.isNfcAvailable(appContext),
            nfcEnabled = StoneNfcHandler.isNfcEnabled(appContext)
        )
    )
    val state: StateFlow<StoneUiState> = _state.asStateFlow()

    private var telemetryPollJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var alarmFadeJob: Job? = null
    private var pendingWelcomeAfterConnect: WelcomeLightType? = null
    private var lastManualColorSendAt = 0L

    /**
     * v2.2.1: the user pressed '제어 해제' on purpose. Kept for the whole app session (it lives in
     * the Application-level manager, so backgrounding and returning no longer re-arms auto-connect)
     * until an explicit 다시 연결 / connect() or a live connection clears it.
     */
    var manuallyDisconnected: Boolean = false
        private set

    init {
        observePreferences()
        observeBluetooth()
        startMediaPlaybackPolling()
        refreshNfcStatus()
    }

    private fun observePreferences() {
        scope.launch {
            preferences.settingsFlow.collectLatest { prefs ->
                applyPersistedSettings(prefs)
            }
        }
    }

    private fun applyPersistedSettings(prefs: StonePersistedSettings) {
        _state.value = _state.value.copy(
            lastDeviceMac = prefs.lastDeviceMac,
            deviceName = if (_state.value.connectionStatus != ConnectionStatus.CONNECTED) prefs.lastDeviceName else _state.value.deviceName,
            volume = if (_state.value.connectionStatus != ConnectionStatus.CONNECTED) prefs.volume else _state.value.volume,
            isMuted = if (_state.value.connectionStatus != ConnectionStatus.CONNECTED) prefs.volume == 0 else _state.value.isMuted,
            lastAudibleVolume = if (_state.value.connectionStatus != ConnectionStatus.CONNECTED) {
                VolumeMute.audibleFloor(prefs.volumeRestore)
            } else {
                _state.value.lastAudibleVolume
            },
            lampOn = if (_state.value.connectionStatus != ConnectionStatus.CONNECTED) prefs.lampOn else _state.value.lampOn,
            lampBrightness = if (_state.value.connectionStatus != ConnectionStatus.CONNECTED) prefs.lampBrightness else _state.value.lampBrightness,
            lampPattern = if (_state.value.connectionStatus != ConnectionStatus.CONNECTED) prefs.lampPattern else _state.value.lampPattern,
            lampRed = if (_state.value.connectionStatus != ConnectionStatus.CONNECTED) prefs.lampRed else _state.value.lampRed,
            lampGreen = if (_state.value.connectionStatus != ConnectionStatus.CONNECTED) prefs.lampGreen else _state.value.lampGreen,
            lampBlue = if (_state.value.connectionStatus != ConnectionStatus.CONNECTED) prefs.lampBlue else _state.value.lampBlue,
            audioOutputMode = prefs.audioOutputMode,
            alarmEnabled = prefs.alarmEnabled,
            alarmHour = prefs.alarmHour,
            alarmMinute = prefs.alarmMinute,
            // v2.1.0: the sunrise ramp is one of 5 / 10 / 15 minutes before the wake time.
            alarmFadeSeconds = StoneAlarmScheduler.rampSecondsFor(prefs.alarmFadeSeconds),
            alarmTargetBrightness = 100,
            alarmRingtoneUri = prefs.alarmRingtoneUri,
            sleepMinutes = prefs.sleepMinutes,
            sleepFadeSeconds = prefs.sleepFadeSeconds,
            sleepAutoDisconnect = prefs.sleepAutoDisconnect,
            nfcWelcomeEnabled = prefs.nfcWelcomeEnabled,
            nfcWelcomeLight = prefs.nfcWelcomeLight,
            nfcWelcomeSoundEnabled = prefs.nfcWelcomeSoundEnabled,
            themePreference = prefs.themePreference,
            savedColorSlots = prefs.colorSlots,
            welcomeHomeEnabled = prefs.welcomeHomeEnabled,
            lastDisconnectedAtMs = prefs.lastDisconnectedAtMs
        )
    }

    private fun observeBluetooth() {
        scope.launch {
            bluetooth.status.collect { status ->
                val previous = _state.value.connectionStatus
                _state.value = _state.value.copy(
                    connectionStatus = status,
                    isA2dpConnected = bluetooth.isA2dpAudioConnected()
                )
                if (status == ConnectionStatus.CONNECTED) {
                    // A live link means someone connected on purpose or NFC did: allow auto-connect again.
                    manuallyDisconnected = false
                    if (previous != ConnectionStatus.CONNECTED) {
                        onStoneConnected()
                    }
                } else if (status == ConnectionStatus.DISCONNECTED || status == ConnectionStatus.ERROR) {
                    if (previous == ConnectionStatus.CONNECTED) {
                        // Remember when the link really dropped so 귀가 자동 웰컴 can tell how long it was gone.
                        recordDisconnectedNow()
                    }
                    telemetryPollJob?.cancel()
                }
            }
        }
        scope.launch {
            bluetooth.activeTransport.collect { transport ->
                _state.value = _state.value.copy(activeTransport = transport)
            }
        }
        scope.launch {
            bluetooth.connectedDevice.collect { dev ->
                _state.value = _state.value.copy(connectedDevice = dev)
                if (dev != null) {
                    preferences.saveLastDevice(dev.address, dev.name)
                }
            }
        }
        scope.launch {
            bluetooth.connectingAddress.collect { address ->
                _state.value = _state.value.copy(connectingAddress = address)
            }
        }
        scope.launch {
            bluetooth.discoveredDevices.collect { list ->
                _state.value = _state.value.copy(discoveredDevices = list)
            }
        }
        scope.launch {
            bluetooth.isScanning.collect { scanning ->
                _state.value = _state.value.copy(isScanning = scanning)
            }
        }
        scope.launch {
            bluetooth.errorMessage.collect { err ->
                _state.value = _state.value.copy(errorMessage = err)
            }
        }
        scope.launch {
            bluetooth.packetLogs.collect { logs ->
                _state.value = _state.value.copy(packetLogs = logs)
            }
        }
        scope.launch {
            bluetooth.a2dpConnected.collect { connected ->
                _state.value = _state.value.copy(isA2dpConnected = connected)
            }
        }
        scope.launch {
            bluetooth.a2dpMessage.collect { msg ->
                _state.value = _state.value.copy(a2dpMessage = msg)
            }
        }
        scope.launch {
            bluetooth.events.collect { event ->
                handleProtocolEvent(event)
            }
        }
    }

    fun refreshNfcStatus() {
        _state.value = _state.value.copy(
            nfcAvailable = StoneNfcHandler.isNfcAvailable(appContext),
            nfcEnabled = StoneNfcHandler.isNfcEnabled(appContext)
        )
    }

    fun refreshDevices() {
        bluetooth.refreshPairedDevices()
        _state.value = _state.value.copy(isA2dpConnected = bluetooth.isA2dpAudioConnected())
    }

    fun startScan() = bluetooth.startScan()
    fun stopScan() = bluetooth.stopScan()

    fun connect(address: String) {
        manuallyDisconnected = false
        bluetooth.connect(address)
    }

    fun autoConnectLastOrPaired() {
        manuallyDisconnected = false
        val lastMac = _state.value.lastDeviceMac
        if (lastMac.isNotBlank()) {
            bluetooth.connect(lastMac)
            return
        }
        val best = bluetooth.findBestPairedStoneDevice()
        if (best != null) {
            bluetooth.connect(best.address)
        } else {
            refreshDevices()
        }
    }

    /** Closes the GAIA control link only — the A2DP speaker audio stays connected so music keeps playing. */
    fun disconnect() {
        cancelSleepTimer()
        bluetooth.disconnect()
    }

    /**
     * v2.2.1 — 설정의 '제어 해제'. Releases the app lighting control (GAIA) only, leaves the
     * Bluetooth speaker audio (A2DP) alone, and keeps auto-connect off for the rest of the session.
     */
    fun disconnectManually() {
        manuallyDisconnected = true
        _state.value = _state.value.copy(errorMessage = null)
        cancelSleepTimer()
        bluetooth.disconnect()
    }

    private fun recordDisconnectedNow() {
        val now = System.currentTimeMillis()
        _state.value = _state.value.copy(lastDisconnectedAtMs = now)
        scope.launch { preferences.saveLastDisconnectedAt(now) }
    }

    private suspend fun clearLastDisconnectedAt() {
        if (_state.value.lastDisconnectedAtMs != 0L) {
            _state.value = _state.value.copy(lastDisconnectedAtMs = 0L)
        }
        preferences.saveLastDisconnectedAt(0L)
    }

    private fun onStoneConnected() {
        scope.launch {
            delay(150)
            requestInitialStatus()
            val pendingNfcWelcome = pendingWelcomeAfterConnect
            pendingWelcomeAfterConnect = null
            if (pendingNfcWelcome != null) {
                delay(180)
                triggerWelcomeEffect(pendingNfcWelcome, playSound = _state.value.nfcWelcomeSoundEnabled)
            } else {
                maybeTriggerWelcomeHome()
            }
            startTelemetryPolling()
            // Bring the speaker profile up next to the control link when the user wants STONE audio.
            if (_state.value.audioOutputMode == AudioOutputMode.STONE_A2DP && !bluetooth.isA2dpAudioConnected()) {
                delay(400)
                attemptA2dpConnect()
            }
        }
    }

    /**
     * v2.2.1 — 귀가 자동 웰컴: when the option is on and this reconnection follows a real disconnect
     * at least 30 minutes ago, play the selected welcome lighting (+ sound) once. The marker is
     * always cleared, so one absence never fires twice and a quick reconnect never fires at all.
     */
    private suspend fun maybeTriggerWelcomeHome() {
        val cur = _state.value
        val lastDisconnectedAt = cur.lastDisconnectedAtMs
        if (lastDisconnectedAt <= 0L) return
        val eligible = WelcomeHomeRule.shouldTrigger(
            enabled = cur.welcomeHomeEnabled,
            lastDisconnectedAtMs = lastDisconnectedAt,
            nowMs = System.currentTimeMillis()
        )
        clearLastDisconnectedAt()
        if (eligible) {
            delay(220)
            triggerWelcomeEffect(_state.value.nfcWelcomeLight, playSound = _state.value.nfcWelcomeSoundEnabled)
        }
    }

    private suspend fun requestInitialStatus() {
        send(AlphaSpeakCodec.getDeviceName(), "GET_DEVICENAME")
        delay(45)
        send(AlphaSpeakCodec.getFirmwareVersion(), "GET_FIRMWAREVERSION")
        delay(45)
        send(AlphaSpeakCodec.getMacAddress(), "GET_MACADDRESS")
        delay(45)
        send(AlphaSpeakCodec.getBatteryLevel(), "GET_BATTERYLEVEL")
        delay(45)
        send(AlphaSpeakCodec.getDcState(), "GET_DCSTATE")
        delay(45)
        send(AlphaSpeakCodec.getVolume(), "GET_VOLUME")
        delay(45)
        send(AlphaSpeakCodec.getRunMoodLight(), "GET_RUNMOODLIGHT")
        delay(45)
        send(AlphaSpeakCodec.getCurrentRssi(), "GET_CURRENTRSSI")
        delay(45)
        send(AlphaSpeakCodec.getCountWheel(), "GET_COUNTWHEEL")
        delay(45)
        send(AlphaSpeakCodec.csrRegisterNotification(GaiaEventId.KEY), "CSR_REG_NOTIF(KEY)")
    }

    private fun startTelemetryPolling() {
        telemetryPollJob?.cancel()
        telemetryPollJob = scope.launch {
            while (isActive && _state.value.connectionStatus == ConnectionStatus.CONNECTED) {
                delay(12_000L)
                send(AlphaSpeakCodec.getBatteryLevel(), "POLL_BATTERY")
                delay(80)
                send(AlphaSpeakCodec.getDcState(), "POLL_DCSTATE")
                delay(80)
                send(AlphaSpeakCodec.getCurrentRssi(), "POLL_RSSI")
            }
        }
    }

    private fun handleProtocolEvent(event: StoneProtocolEvent) {
        val cur = _state.value
        when (event) {
            is StoneProtocolEvent.VolumeChanged -> {
                val next = VolumeMute.fromVolume(event.level, cur.lastAudibleVolume)
                _state.value = cur.copy(
                    volume = next.volume,
                    isMuted = next.isMuted,
                    lastAudibleVolume = next.lastAudibleVolume
                )
                scope.launch { preferences.saveVolume(next.volume, next.lastAudibleVolume) }
            }
            is StoneProtocolEvent.MoodBrightnessChanged -> {
                _state.value = cur.copy(lampBrightness = event.brightness.coerceIn(0, 100))
            }
            is StoneProtocolEvent.MoodColorTypeChanged -> {
                _state.value = cur.copy(lampPattern = event.type)
            }
            is StoneProtocolEvent.MoodColorRgbChanged -> {
                _state.value = cur.copy(lampRed = event.r, lampGreen = event.g, lampBlue = event.b)
            }
            is StoneProtocolEvent.MoodLampFullState -> {
                _state.value = cur.copy(
                    lampOn = event.isOn,
                    lampBrightness = event.brightness.coerceIn(0, 100),
                    lampPattern = event.type,
                    lampRed = event.r,
                    lampGreen = event.g,
                    lampBlue = event.b
                )
                scope.launch {
                    preferences.saveLampState(
                        event.isOn,
                        event.brightness,
                        event.type,
                        event.r,
                        event.g,
                        event.b
                    )
                }
            }
            is StoneProtocolEvent.DeviceName -> {
                _state.value = cur.copy(deviceName = event.name.ifBlank { cur.deviceName })
            }
            is StoneProtocolEvent.FirmwareVersion -> {
                _state.value = cur.copy(firmwareVersion = event.version.ifBlank { "-" })
            }
            is StoneProtocolEvent.MacAddress -> {
                _state.value = cur.copy(hardwareMac = event.mac.ifBlank { "-" })
            }
            is StoneProtocolEvent.Rssi -> {
                _state.value = cur.copy(rssiDbm = event.rssi)
            }
            is StoneProtocolEvent.BatteryLevel -> {
                val pct = when (event.step) {
                    0 -> 5
                    1 -> 20
                    2 -> 40
                    3 -> 60
                    4 -> 80
                    5 -> 100
                    else -> event.step.coerceIn(0, 100)
                }
                _state.value = cur.copy(batteryStep = event.step, batteryPercentEstimate = pct)
            }
            is StoneProtocolEvent.DcState -> {
                _state.value = cur.copy(powerState = event.state)
            }
            is StoneProtocolEvent.WheelCount -> {
                _state.value = cur.copy(
                    wheelCount = event.count,
                    diagnostics = cur.diagnostics.copy(lastWheelCount = event.count)
                )
            }
            is StoneProtocolEvent.CsrApiVersion -> {
                _state.value = cur.copy(
                    diagnostics = cur.diagnostics.copy(apiVersion = "${event.major}.${event.minor} (${event.rawHex})")
                )
            }
            is StoneProtocolEvent.CsrApplicationVersion -> {
                _state.value = cur.copy(
                    diagnostics = cur.diagnostics.copy(appVersion = event.version.ifBlank { "-" })
                )
            }
            is StoneProtocolEvent.CsrBatteryVoltage -> {
                _state.value = cur.copy(
                    diagnostics = cur.diagnostics.copy(csrBatteryMv = event.millivolts)
                )
            }
            is StoneProtocolEvent.CsrEqControl -> {
                _state.value = cur.copy(
                    diagnostics = cur.diagnostics.copy(
                        eqProbe = DiagnosticProbeResult(
                            supported = event.supported,
                            detail = if (event.supported) "응답 성공 (Preset=${event.preset ?: "?"})"
                            else "미지원 (${event.status?.name ?: "ERR"})"
                        ),
                        eqPreset = event.preset ?: cur.diagnostics.eqPreset
                    )
                )
            }
            is StoneProtocolEvent.CsrBassBoostControl -> {
                _state.value = cur.copy(
                    diagnostics = cur.diagnostics.copy(
                        bassBoostProbe = DiagnosticProbeResult(
                            supported = event.supported,
                            detail = if (event.supported) "응답 성공 (${if (event.enabled == true) "ON" else "OFF"})"
                            else "미지원 (${event.status?.name ?: "ERR"})"
                        ),
                        bassBoostOn = event.enabled ?: cur.diagnostics.bassBoostOn
                    )
                )
            }
            is StoneProtocolEvent.Csr3dEnhancementControl -> {
                _state.value = cur.copy(
                    diagnostics = cur.diagnostics.copy(
                        threeDProbe = DiagnosticProbeResult(
                            supported = event.supported,
                            detail = if (event.supported) "응답 성공 (${if (event.enabled == true) "ON" else "OFF"})"
                            else "미지원 (${event.status?.name ?: "ERR"})"
                        ),
                        threeDOn = event.enabled ?: cur.diagnostics.threeDOn
                    )
                )
            }
            is StoneProtocolEvent.CsrLedControl -> {
                _state.value = cur.copy(
                    diagnostics = cur.diagnostics.copy(
                        ledProbe = DiagnosticProbeResult(
                            supported = event.supported,
                            detail = if (event.supported) "응답 성공 (${if (event.enabled == true) "ON" else "OFF"})"
                            else "미지원 (${event.status?.name ?: "ERR"})"
                        ),
                        csrLedOn = event.enabled ?: cur.diagnostics.csrLedOn
                    )
                )
            }
            is StoneProtocolEvent.CsrNotification -> {
                _state.value = cur.copy(
                    diagnostics = cur.diagnostics.copy(
                        lastNotification = "${event.eventId.name} [${event.payloadHex}]"
                    )
                )
                if (event.eventId == GaiaEventId.KEY) {
                    scope.launch { send(AlphaSpeakCodec.getCountWheel(), "GET_COUNTWHEEL(EVENT)") }
                }
            }
            is StoneProtocolEvent.CommandError -> {
                if (event.vendorId == 0x000A) {
                    handleCsrError(event.command, event.status)
                }
            }
            else -> Unit
        }
    }

    private fun handleCsrError(command: Int, status: GaiaStatus) {
        val diag = _state.value.diagnostics
        val msg = "미지원/오류 (${status.name})"
        val updated = when (command) {
            0x0214, 0x0294, 0x0217 -> diag.copy(eqProbe = DiagnosticProbeResult(false, msg))
            0x0215, 0x0295, 0x0218 -> diag.copy(bassBoostProbe = DiagnosticProbeResult(false, msg))
            0x0216, 0x0296, 0x0219 -> diag.copy(threeDProbe = DiagnosticProbeResult(false, msg))
            0x0207, 0x0287 -> diag.copy(ledProbe = DiagnosticProbeResult(false, msg))
            else -> diag
        }
        _state.value = _state.value.copy(diagnostics = updated)
    }

    // --- Mood Lamp Controls ---

    fun setLampPower(on: Boolean) {
        val cur = _state.value
        _state.value = cur.copy(lampOn = on)
        scope.launch {
            preferences.saveLampState(
                on,
                cur.lampBrightness,
                cur.lampPattern,
                cur.lampRed,
                cur.lampGreen,
                cur.lampBlue
            )
            if (on) {
                // Every lamp action (built-in pattern, preset or plain power-on) ends on this Run
                // frame: the firmware drives the LEDs from Run, so this is what makes power,
                // brightness and pattern behave the same for all eight choices.
                send(
                    AlphaSpeakCodec.setRunMoodLightRun(
                        cur.lampBrightness,
                        cur.lampPattern,
                        cur.lampRed,
                        cur.lampGreen,
                        cur.lampBlue
                    ),
                    "RUN_MOODLIGHT(B=${cur.lampBrightness}, ${cur.lampPattern.name}, RGB=${cur.lampRed},${cur.lampGreen},${cur.lampBlue})"
                )
            } else {
                send(AlphaSpeakCodec.setRunMoodLightStop(), "STOP_MOODLIGHT")
            }
        }
    }

    /** v2.1.0: every lamp action ends on this Run frame. Brightness may go all the way to 0%. */
    fun setLampBrightness(brightness: Int, commitToDevice: Boolean = true) {
        val clamped = brightness.coerceIn(0, 100)
        val cur = _state.value
        _state.value = cur.copy(lampBrightness = clamped)
        if (!commitToDevice) return
        scope.launch {
            preferences.saveLampState(
                cur.lampOn,
                clamped,
                cur.lampPattern,
                cur.lampRed,
                cur.lampGreen,
                cur.lampBlue
            )
            if (cur.lampOn) {
                send(AlphaSpeakCodec.setMoodBrightness(clamped), "SET_MOODLIGHT($clamped)")
                // A built-in pattern only changes its light through the Run frame, so the stored
                // brightness alone left the panel at its old level. Re-sending Run with the new
                // brightness makes the gauge move the panel immediately.
                delay(30)
                send(
                    AlphaSpeakCodec.setRunMoodLightRun(
                        clamped,
                        cur.lampPattern,
                        cur.lampRed,
                        cur.lampGreen,
                        cur.lampBlue
                    ),
                    "RUN_MOODLIGHT(B=$clamped)"
                )
            }
        }
    }

    fun setLampPattern(pattern: MoodColorType) {
        val cur = _state.value
        _state.value = cur.copy(lampPattern = pattern, lampOn = true)
        scope.launch {
            preferences.saveLampState(true, cur.lampBrightness, pattern, cur.lampRed, cur.lampGreen, cur.lampBlue)
            // The firmware keeps the type in its own settings and runs the LEDs from the Run frame,
            // so a pattern picked while the lamp was off used to leave the panel dark. Send both:
            // the type first, then Run, which is also what turns the lamp on.
            send(AlphaSpeakCodec.setMoodColorType(pattern), "SET_MOODCOLORTYPE(${pattern.name})")
            delay(35)
            send(
                AlphaSpeakCodec.setRunMoodLightRun(
                    cur.lampBrightness,
                    pattern,
                    cur.lampRed,
                    cur.lampGreen,
                    cur.lampBlue
                ),
                "RUN_MOODLIGHT(B=${cur.lampBrightness}, ${pattern.name})"
            )
        }
    }

    fun setLampColor(r: Int, g: Int, b: Int, forceImmediate: Boolean = false) {
        val cr = r.coerceIn(0, 255)
        val cg = g.coerceIn(0, 255)
        val cb = b.coerceIn(0, 255)
        val cur = _state.value
        _state.value = cur.copy(
            lampRed = cr,
            lampGreen = cg,
            lampBlue = cb,
            lampPattern = MoodColorType.SOLID,
            lampOn = true
        )
        val now = System.currentTimeMillis()
        if (!forceImmediate && now - lastManualColorSendAt < 110L) return
        lastManualColorSendAt = now

        scope.launch {
            preferences.saveLampState(true, cur.lampBrightness, MoodColorType.SOLID, cr, cg, cb)
            if (!cur.lampOn || cur.lampPattern != MoodColorType.SOLID) {
                send(
                    AlphaSpeakCodec.setRunMoodLightRun(cur.lampBrightness, MoodColorType.SOLID, cr, cg, cb),
                    "RUN_MOODLIGHT(SOLID, $cr,$cg,$cb)"
                )
            } else {
                send(AlphaSpeakCodec.setMoodColor(cr, cg, cb), "SET_MOODCOLOR($cr,$cg,$cb)")
            }
        }
    }

    fun setVolume(level: Int, commitToDevice: Boolean = true) {
        val next = VolumeMute.afterVolumeChange(level, _state.value.lastAudibleVolume)
        _state.value = _state.value.copy(
            volume = next.volume,
            isMuted = next.isMuted,
            lastAudibleVolume = next.lastAudibleVolume
        )
        if (!commitToDevice) return
        scope.launch {
            preferences.saveVolume(next.volume, next.lastAudibleVolume)
            send(AlphaSpeakCodec.setVolume(next.volume), "SET_VOLUME(${next.volume})")
        }
    }

    /**
     * Round mute button: silence the speaker now, or bring back the level the user had before.
     *
     * Muting is the firmware's own `SET_VOLUME(0)` — there is no separate mute command — so the
     * gauge drops with the sound and the button shows the muted state.
     */
    fun toggleMute() {
        val cur = _state.value
        val next = VolumeMute.toggle(cur.volume, cur.lastAudibleVolume)
        _state.value = cur.copy(
            volume = next.volume,
            isMuted = next.isMuted,
            lastAudibleVolume = next.lastAudibleVolume
        )
        scope.launch {
            preferences.saveVolume(next.volume, next.lastAudibleVolume)
            send(
                AlphaSpeakCodec.setVolume(next.volume),
                if (next.isMuted) "MUTE" else "UNMUTE(${next.volume})"
            )
        }
    }

    fun refreshStatus() {
        scope.launch { requestInitialStatus() }
    }

    // --- Media control (previous / play-pause / next) ---

    fun mediaPrevious() = dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)

    fun mediaNext() = dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)

    fun mediaTogglePlayPause() {
        dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        scope.launch {
            delay(260L)
            refreshMediaPlaybackState()
        }
    }

    private fun dispatchMediaKey(keyCode: Int) {
        val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val now = SystemClock.uptimeMillis()
        try {
            audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
            audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
        } catch (_: Throwable) {
        }
    }

    private fun refreshMediaPlaybackState() {
        val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val playing = try {
            audio.isMusicActive
        } catch (_: Throwable) {
            false
        }
        if (_state.value.isMusicPlaying != playing) {
            _state.value = _state.value.copy(isMusicPlaying = playing)
        }
    }

    private fun startMediaPlaybackPolling() {
        scope.launch {
            while (isActive) {
                refreshMediaPlaybackState()
                delay(MEDIA_POLL_MS)
            }
        }
    }

    // --- Audio output (A2DP speaker vs lamp only) ---

    fun setAudioOutputMode(mode: AudioOutputMode) {
        _state.value = _state.value.copy(audioOutputMode = mode)
        scope.launch { preferences.saveAudioOutputMode(mode) }
        if (mode == AudioOutputMode.STONE_A2DP) {
            attemptA2dpConnect()
        } else {
            _state.value = _state.value.copy(a2dpMessage = null, isA2dpConnecting = false)
        }
    }

    /** Re-runs the A2DP connect attempt, e.g. after the user linked it in Bluetooth settings. */
    fun retryA2dpConnection() {
        if (_state.value.audioOutputMode != AudioOutputMode.STONE_A2DP) {
            _state.value = _state.value.copy(audioOutputMode = AudioOutputMode.STONE_A2DP)
            scope.launch { preferences.saveAudioOutputMode(AudioOutputMode.STONE_A2DP) }
        }
        attemptA2dpConnect()
    }

    private fun attemptA2dpConnect() {
        val cur = _state.value
        val address = cur.connectedDevice?.address
            ?: cur.lastDeviceMac.takeIf { it.isNotBlank() }
        if (cur.connectionStatus != ConnectionStatus.CONNECTED || address == null) {
            _state.value = cur.copy(
                a2dpMessage = "스톤이 GAIA로 연결된 뒤에 오디오를 연결할 수 있습니다."
            )
            return
        }
        if (bluetooth.isA2dpAudioConnected()) {
            bluetooth.refreshA2dpState()
            _state.value = cur.copy(isA2dpConnected = true, isA2dpConnecting = false, a2dpMessage = null)
            return
        }

        _state.value = cur.copy(isA2dpConnecting = true, a2dpMessage = "스톤 오디오(A2DP) 연결 시도 중…")
        scope.launch {
            val attempt = bluetooth.requestA2dpConnection(address)
            val connected = attempt.connected || bluetooth.isA2dpAudioConnected()
            _state.value = _state.value.copy(
                isA2dpConnecting = false,
                isA2dpConnected = connected,
                a2dpMessage = if (connected) null else attempt.message
            )
        }
    }

    // --- Alarm & Sleep Timer ---

    fun updateAlarmConfig(
        enabled: Boolean,
        hour: Int,
        minute: Int,
        fadeSeconds: Int,
        targetBrightness: Int,
        ringtoneUri: String
    ) {
        // The wake alarm fires at (wake time − ramp), so the lamp reaches full warmth at the wake
        // time. When ramp is 0 (legacy saved settings) it fires right at the wake time.
        val leadMinutes = if (enabled) StoneAlarmScheduler.leadMinutesFor(fadeSeconds) else 0
        val triggerAt = if (enabled) {
            StoneAlarmScheduler.scheduleWakeAlarm(appContext, hour, minute, leadMinutes)
        } else {
            StoneAlarmScheduler.cancelWakeAlarm(appContext)
            null
        }
        _state.value = _state.value.copy(
            alarmEnabled = enabled,
            alarmHour = hour,
            alarmMinute = minute,
            alarmFadeSeconds = fadeSeconds,
            alarmTargetBrightness = targetBrightness,
            alarmRingtoneUri = ringtoneUri,
            nextAlarmTriggerMs = triggerAt
        )
        scope.launch {
            preferences.saveAlarmConfig(enabled, hour, minute, fadeSeconds, targetBrightness, ringtoneUri)
        }
    }

    fun triggerAlarmSequence() {
        val cur = _state.value
        _state.value = cur.copy(isAlarmRinging = true)

        alarmFadeJob?.cancel()
        alarmFadeJob = scope.launch {
            // Try connecting to STONE if not already connected
            if (_state.value.connectionStatus != ConnectionStatus.CONNECTED) {
                autoConnectLastOrPaired()
                var waited = 0
                while (waited < 8_000 && _state.value.connectionStatus != ConnectionStatus.CONNECTED) {
                    delay(250L)
                    waited += 250
                }
            }

            val targetBright = _state.value.alarmTargetBrightness.coerceIn(20, 100)
            // AlarmManager fires at (wake time − ramp): the lamp ramps up over the whole lead time
            // and the phone's alarm ringtone starts when the wake time is reached.
            val fadeSec = _state.value.alarmFadeSeconds.coerceIn(15, 900)
            val steps = (fadeSec / 5).coerceIn(12, 180)
            val stepDelay = (fadeSec * 1000L) / steps

            if (_state.value.connectionStatus == ConnectionStatus.CONNECTED) {
                send(
                    AlphaSpeakCodec.setRunMoodLightRun(5, MoodColorType.SOLID, 255, 130, 45),
                    "ALARM_SUNRISE_START"
                )
                for (i in 1..steps) {
                    if (!isActive || !_state.value.isAlarmRinging) break
                    val frac = i / steps.toFloat()
                    val b = (5 + (targetBright - 5) * frac).roundToInt()
                    val r = 255
                    val g = (130 + (225 - 130) * frac).roundToInt()
                    val blue = (45 + (175 - 45) * frac).roundToInt()
                    _state.value = _state.value.copy(
                        lampOn = true,
                        lampPattern = MoodColorType.SOLID,
                        lampBrightness = b,
                        lampRed = r,
                        lampGreen = g,
                        lampBlue = blue
                    )
                    send(
                        AlphaSpeakCodec.setRunMoodLightRun(b, MoodColorType.SOLID, r, g, blue),
                        "ALARM_SUNRISE($b%)"
                    )
                    delay(stepDelay)
                }
            }
            // At the wake time StoneService itself starts the ringtone (it owns the timer while the
            // alarm is running), so no background service start is needed from here.
        }
    }

    fun dismissAlarm() {
        clearAlarmRingingState()
        val intent = Intent(appContext, StoneService::class.java).apply {
            action = StoneService.ACTION_STOP_ALARM
        }
        runCatching { appContext.startService(intent) }
    }

    fun clearAlarmRingingState() {
        alarmFadeJob?.cancel()
        _state.value = _state.value.copy(isAlarmRinging = false)
    }

    fun updateSleepConfig(minutes: Int, fadeSeconds: Int, autoDisconnect: Boolean) {
        _state.value = _state.value.copy(
            sleepMinutes = minutes,
            sleepFadeSeconds = fadeSeconds,
            sleepAutoDisconnect = autoDisconnect
        )
        scope.launch { preferences.saveSleepConfig(minutes, fadeSeconds, autoDisconnect) }
    }

    fun startSleepTimer() {
        val cur = _state.value
        val totalSec = (cur.sleepMinutes * 60).coerceAtLeast(30)
        val fadeSec = cur.sleepFadeSeconds.coerceIn(10, totalSec)
        sleepTimerJob?.cancel()
        _state.value = cur.copy(
            sleepTimer = SleepTimerState(
                isActive = true,
                totalSeconds = totalSec,
                remainingSeconds = totalSec,
                isFadingOut = false
            )
        )
        startForegroundServiceAction(StoneService.ACTION_SYNC_NOTIFICATION)

        sleepTimerJob = scope.launch {
            val startVolume = _state.value.volume
            val startBrightness = _state.value.lampBrightness.coerceAtLeast(1)
            var remaining = totalSec

            while (isActive && remaining > 0) {
                delay(1000L)
                remaining--
                val elapsed = totalSec - remaining
                val fading = remaining <= fadeSec
                _state.value = _state.value.copy(
                    sleepTimer = SleepTimerState(
                        isActive = true,
                        totalSeconds = totalSec,
                        remainingSeconds = remaining,
                        isFadingOut = fading
                    )
                )

                if (_state.value.connectionStatus == ConnectionStatus.CONNECTED) {
                    // Web 수면 디밍: the STONE lamp dims over the whole sleep window
                    // (amber → deep red), while the speaker volume fades in the last fadeSec.
                    // A running sunrise owns the lamp, so the dim step yields to it.
                    if (elapsed % 4 == 0 && _state.value.lampOn && !_state.value.isAlarmRinging) {
                        val progress = (elapsed.toFloat() / totalSec).coerceIn(0f, 1f)
                        val nextBright = (startBrightness * (1f - progress)).roundToInt()
                            .coerceIn(1, startBrightness)
                        val r = (255f - progress * 45f).roundToInt().coerceIn(0, 255)
                        val g = (145f * (1f - progress).coerceAtLeast(0f).pow(1.4f)).roundToInt().coerceIn(0, 255)
                        val b = (52f * (1f - progress).coerceAtLeast(0f).pow(2.0f)).roundToInt().coerceIn(0, 255)
                        _state.value = _state.value.copy(
                            lampOn = true,
                            lampPattern = MoodColorType.SOLID,
                            lampBrightness = nextBright,
                            lampRed = r,
                            lampGreen = g,
                            lampBlue = b
                        )
                        send(
                            AlphaSpeakCodec.setRunMoodLightRun(nextBright, MoodColorType.SOLID, r, g, b),
                            "SLEEP_DIM(B=$nextBright, RGB=$r,$g,$b)"
                        )
                    }

                    // Throttle the volume fade every 3 seconds to avoid SPP congestion
                    if (fading && (remaining % 3 == 0 || remaining == 0)) {
                        val ratio = remaining.toFloat() / fadeSec.toFloat()
                        val nextVol = (startVolume * ratio).roundToInt().coerceIn(0, startVolume)
                        _state.value = _state.value.copy(
                            volume = nextVol,
                            isMuted = nextVol == 0
                        )
                        delay(40)
                        send(AlphaSpeakCodec.setVolume(nextVol), "SLEEP_FADE_VOL($nextVol)")
                    }
                }
            }

            if (isActive && remaining <= 0) {
                finishSleepTimer()
            }
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _state.value = _state.value.copy(sleepTimer = SleepTimerState())
        updateServiceNotificationState()
    }

    private suspend fun finishSleepTimer() {
        // A sunrise wake sequence is running: leave the lamp and the Bluetooth link to it and only
        // close the sleep timer, so the two timers can be armed and run at the same time.
        if (_state.value.isAlarmRinging) {
            _state.value = _state.value.copy(sleepTimer = SleepTimerState())
            updateServiceNotificationState()
            return
        }
        pauseSystemMediaPlayback()
        if (_state.value.connectionStatus == ConnectionStatus.CONNECTED) {
            send(AlphaSpeakCodec.setRunMoodLightStop(), "SLEEP_STOP_LAMP")
            delay(60)
            send(AlphaSpeakCodec.setRunSleepModeRun(0, 0), "SLEEP_MODE_EXEC")
            delay(80)
            if (_state.value.sleepAutoDisconnect) {
                bluetooth.disconnect()
            }
        }
        _state.value = _state.value.copy(
            lampOn = false,
            sleepTimer = SleepTimerState()
        )
        updateServiceNotificationState()
    }

    private fun pauseSystemMediaPlayback() {
        val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val now = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE, 0))
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE, 0))
    }

    // --- NFC & Welcome Lighting ---

    fun updateNfcConfig(enabled: Boolean, light: WelcomeLightType, soundEnabled: Boolean) {
        _state.value = _state.value.copy(
            nfcWelcomeEnabled = enabled,
            nfcWelcomeLight = light,
            nfcWelcomeSoundEnabled = soundEnabled
        )
        scope.launch { preferences.saveNfcConfig(enabled, light, soundEnabled) }
    }

    fun handleNfcTag(result: StoneNfcTagResult) {
        val cur = _state.value
        _state.value = cur.copy(lastNfcEventMessage = result.payloadSummary)
        if (!cur.nfcWelcomeEnabled) return

        val targetMac = result.detectedMac
            ?: cur.lastDeviceMac.takeIf { it.isNotBlank() }
            ?: bluetooth.findBestPairedStoneDevice()?.address

        if (cur.connectionStatus == ConnectionStatus.CONNECTED) {
            scope.launch {
                triggerWelcomeEffect(cur.nfcWelcomeLight, cur.nfcWelcomeSoundEnabled)
            }
        } else if (targetMac != null) {
            pendingWelcomeAfterConnect = cur.nfcWelcomeLight
            bluetooth.connect(targetMac)
        } else {
            _state.value = _state.value.copy(
                lastNfcEventMessage = "${result.payloadSummary} · 페어링된 STONE 기기를 먼저 선택해 주세요"
            )
        }
    }

    fun testWelcomeEffect(type: WelcomeLightType = _state.value.nfcWelcomeLight) {
        // v2.2.1: never play the chime or light effect while the STONE is not connected.
        if (_state.value.connectionStatus != ConnectionStatus.CONNECTED) return
        scope.launch {
            triggerWelcomeEffect(type, _state.value.nfcWelcomeSoundEnabled)
        }
    }

    /** 기기 tab 알람 라이팅: preview one of the 7 hardware alert colours. */
    fun testAlertEffect(color: AlertColorType) {
        scope.launch {
            if (_state.value.connectionStatus == ConnectionStatus.CONNECTED) {
                send(AlphaSpeakCodec.setRunAlertReady(), "ALERT_READY")
                delay(50)
                send(AlphaSpeakCodec.setRunAlertRun(2, color), "ALERT_RUN(${color.name})")
            }
        }
    }

    private suspend fun triggerWelcomeEffect(type: WelcomeLightType, playSound: Boolean) {
        // Guarded here too: the phone chime must only sound for a live STONE link.
        if (_state.value.connectionStatus != ConnectionStatus.CONNECTED) return
        send(AlphaSpeakCodec.setRunWelcomeLightReady(), "WELCOME_READY")
        delay(50)
        send(AlphaSpeakCodec.setRunWelcomeLightRun(type), "WELCOME_RUN(${type.name})")
        if (playSound) {
            StoneNfcHandler.playWelcomeChime()
        }
    }

    // --- v2.2.1: editable colour slots & 귀가 자동 웰컴 ---

    /** Saves the colour currently on the wheel into slot [index] (replacing what was there). */
    fun saveCurrentColorToSlot(index: Int) {
        if (index !in 0 until ColorSlots.COUNT) return
        val cur = _state.value
        val hex = ColorSlots.hexOf(cur.lampRed, cur.lampGreen, cur.lampBlue)
        val next = ColorSlots.withSlot(cur.savedColorSlots, index, hex)
        _state.value = cur.copy(savedColorSlots = next)
        scope.launch { preferences.saveColorSlots(next) }
    }

    /** Empties slot [index]. */
    fun clearColorSlot(index: Int) {
        if (index !in 0 until ColorSlots.COUNT) return
        val cur = _state.value
        val next = ColorSlots.withSlot(cur.savedColorSlots, index, null)
        _state.value = cur.copy(savedColorSlots = next)
        scope.launch { preferences.saveColorSlots(next) }
    }

    fun setWelcomeHomeEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(welcomeHomeEnabled = enabled)
        scope.launch { preferences.saveWelcomeHomeEnabled(enabled) }
    }

    // --- Hidden CSR GAIA Diagnostics ---

    fun probeAllHiddenGaiaFeatures() {
        scope.launch {
            send(AlphaSpeakCodec.csrGetApiVersion(), "CSR_GET_API_VER")
            delay(70)
            send(AlphaSpeakCodec.csrGetApplicationVersion(), "CSR_GET_APP_VER")
            delay(70)
            send(AlphaSpeakCodec.csrGetBatteryLevel(), "CSR_GET_BATT_MV")
            delay(70)
            send(AlphaSpeakCodec.csrGetEqControl(), "CSR_GET_EQ")
            delay(70)
            send(AlphaSpeakCodec.csrGetBassBoost(), "CSR_GET_BASS_BOOST")
            delay(70)
            send(AlphaSpeakCodec.csrGet3dEnhancement(), "CSR_GET_3D")
            delay(70)
            send(AlphaSpeakCodec.csrGetLedControl(), "CSR_GET_LED_CTRL")
        }
    }

    fun setCsrEqPreset(preset: Int) {
        scope.launch {
            send(AlphaSpeakCodec.csrSetEqControl(preset), "CSR_SET_EQ($preset)")
        }
    }

    fun toggleCsrBassBoost(enabled: Boolean) {
        scope.launch {
            send(AlphaSpeakCodec.csrSetBassBoost(enabled), "CSR_SET_BASS_BOOST($enabled)")
        }
    }

    fun toggleCsr3dEnhancement(enabled: Boolean) {
        scope.launch {
            send(AlphaSpeakCodec.csrSet3dEnhancement(enabled), "CSR_SET_3D($enabled)")
        }
    }

    fun toggleCsrLedControl(enabled: Boolean) {
        scope.launch {
            send(AlphaSpeakCodec.csrSetLedControl(enabled), "CSR_SET_LED_CTRL($enabled)")
        }
    }

    fun setThemePreference(pref: ThemePreference) {
        _state.value = _state.value.copy(themePreference = pref)
        scope.launch { preferences.saveThemePreference(pref) }
    }

    fun clearError() {
        _state.value = _state.value.copy(errorMessage = null)
    }

    private suspend fun send(frame: ByteArray, summary: String = "") {
        bluetooth.sendBytes(frame, summary)
    }

    private fun startForegroundServiceAction(action: String) {
        val intent = Intent(appContext, StoneService::class.java).apply { this.action = action }
        ContextCompat.startForegroundService(appContext, intent)
    }

    private fun updateServiceNotificationState() {
        val cur = _state.value
        val intent = Intent(appContext, StoneService::class.java).apply {
            action = if (cur.sleepTimer.isActive || cur.isAlarmRinging) {
                StoneService.ACTION_SYNC_NOTIFICATION
            } else {
                StoneService.ACTION_STOP_FOREGROUND_IF_IDLE
            }
        }
        runCatching { appContext.startService(intent) }
    }

    private companion object {
        /** How often the play/pause button state is refreshed. */
        const val MEDIA_POLL_MS = 2_500L
    }
}
