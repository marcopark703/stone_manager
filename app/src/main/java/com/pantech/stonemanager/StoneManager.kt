package com.pantech.stonemanager

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.BatteryManager
import android.os.SystemClock
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.pantech.stonemanager.alarm.StoneAlarmScheduler
import com.pantech.stonemanager.auto.AutoMoodDecision
import com.pantech.stonemanager.auto.AutoMoodPolicy
import com.pantech.stonemanager.auto.AutoMoodSignal
import com.pantech.stonemanager.bluetooth.ConnectionStatus
import com.pantech.stonemanager.bluetooth.DiscoveredStoneDevice
import com.pantech.stonemanager.bluetooth.PacketLogEntry
import com.pantech.stonemanager.bluetooth.StoneBluetoothClient
import com.pantech.stonemanager.bluetooth.TransportChannel
import com.pantech.stonemanager.data.AudioOutputMode
import com.pantech.stonemanager.data.StonePersistedSettings
import com.pantech.stonemanager.data.StonePreferences
import com.pantech.stonemanager.data.ThemePreference
import com.pantech.stonemanager.nfc.StoneNfcHandler
import com.pantech.stonemanager.nfc.StoneNfcTagResult
import com.pantech.stonemanager.protocol.AlphaSpeakCodec
import com.pantech.stonemanager.protocol.AlphaSpeakCommand
import com.pantech.stonemanager.protocol.GaiaEventId
import com.pantech.stonemanager.protocol.GaiaStatus
import com.pantech.stonemanager.protocol.MoodColorType
import com.pantech.stonemanager.protocol.StonePowerState
import com.pantech.stonemanager.protocol.StoneProtocolEvent
import com.pantech.stonemanager.protocol.WelcomeLightType
import com.pantech.stonemanager.service.StoneService
import com.pantech.stonemanager.visualizer.LampFrame
import com.pantech.stonemanager.visualizer.MoodLampTelemetry
import com.pantech.stonemanager.visualizer.Rgb
import com.pantech.stonemanager.visualizer.StoneAudioVisualizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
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
    val lampOn: Boolean = false,
    val lampBrightness: Int = 75,
    val lampPattern: MoodColorType = MoodColorType.SOLID,
    val lampRed: Int = 255,
    val lampGreen: Int = 180,
    val lampBlue: Int = 110,

    // Music mood link
    val visualizer: MoodLampTelemetry = MoodLampTelemetry(),
    val isMusicPlaying: Boolean = false,
    val autoMoodOnWirelessCharge: Boolean = true,
    val isWirelessCharging: Boolean = false,
    val isAutoMoodActive: Boolean = false,

    // Alarm & Sleep
    val alarmEnabled: Boolean = false,
    val alarmHour: Int = 7,
    val alarmMinute: Int = 30,
    val alarmFadeSeconds: Int = 45,
    val alarmTargetBrightness: Int = 85,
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
    val lastDeviceMac: String = ""
)

class StoneManager(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val preferences = StonePreferences(appContext)
    val bluetooth = StoneBluetoothClient(appContext)

    private val visualizer = StoneAudioVisualizer { frame ->
        sendMoodLampFrame(frame)
    }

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
    private var lampBeforeMood: LampSnapshot? = null

    private val autoMoodPolicy = AutoMoodPolicy()
    private var wirelessReceiver: BroadcastReceiver? = null
    private var lastAutoMoodStartAttemptMs = 0L

    /** The lamp exactly as the user left it before the music mood took over, restored on stop. */
    private data class LampSnapshot(
        val on: Boolean,
        val brightness: Int,
        val pattern: MoodColorType,
        val red: Int,
        val green: Int,
        val blue: Int
    )

    init {
        observePreferences()
        observeBluetooth()
        observeVisualizer()
        startMediaPlaybackPolling()
        observeWirelessCharging()
        startAutoMoodMonitor()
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
            alarmFadeSeconds = prefs.alarmFadeSeconds,
            alarmTargetBrightness = prefs.alarmTargetBrightness,
            alarmRingtoneUri = prefs.alarmRingtoneUri,
            sleepMinutes = prefs.sleepMinutes,
            sleepFadeSeconds = prefs.sleepFadeSeconds,
            sleepAutoDisconnect = prefs.sleepAutoDisconnect,
            nfcWelcomeEnabled = prefs.nfcWelcomeEnabled,
            nfcWelcomeLight = prefs.nfcWelcomeLight,
            nfcWelcomeSoundEnabled = prefs.nfcWelcomeSoundEnabled,
            autoMoodOnWirelessCharge = prefs.autoMoodOnWirelessCharge,
            themePreference = prefs.themePreference
        )

        // The music mood keeps its brightness anchored to the user's mood lamp brightness.
        visualizer.setBaseBrightness(_state.value.lampBrightness)
    }

    private fun observeBluetooth() {
        scope.launch {
            bluetooth.status.collect { status ->
                _state.value = _state.value.copy(
                    connectionStatus = status,
                    isA2dpConnected = bluetooth.isA2dpAudioConnected()
                )
                if (status == ConnectionStatus.CONNECTED) {
                    onStoneConnected()
                } else if (status == ConnectionStatus.DISCONNECTED || status == ConnectionStatus.ERROR) {
                    telemetryPollJob?.cancel()
                    if (_state.value.visualizer.isRunning) {
                        stopMusicMood(userInitiated = false)
                    } else {
                        publishAutoMoodState()
                    }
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

    private fun observeVisualizer() {
        scope.launch {
            visualizer.telemetry.collect { vis ->
                _state.value = _state.value.copy(visualizer = vis)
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
        bluetooth.connect(address)
    }

    fun autoConnectLastOrPaired() {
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

    fun disconnect() {
        stopMusicMood()
        cancelSleepTimer()
        bluetooth.disconnect()
    }

    private fun onStoneConnected() {
        scope.launch {
            delay(150)
            requestInitialStatus()
            pendingWelcomeAfterConnect?.let { welcome ->
                pendingWelcomeAfterConnect = null
                delay(180)
                triggerWelcomeEffect(welcome, playSound = _state.value.nfcWelcomeSoundEnabled)
            }
            startTelemetryPolling()
            // Bring the speaker profile up next to the control link when the user wants STONE audio.
            if (_state.value.audioOutputMode == AudioOutputMode.STONE_A2DP && !bluetooth.isA2dpAudioConnected()) {
                delay(400)
                attemptA2dpConnect()
            }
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
                // Avoid extra polling traffic while visualizer is streaming at 5-8 Hz
                if (!_state.value.visualizer.isRunning) {
                    send(AlphaSpeakCodec.getBatteryLevel(), "POLL_BATTERY")
                    delay(80)
                    send(AlphaSpeakCodec.getDcState(), "POLL_DCSTATE")
                    delay(80)
                    send(AlphaSpeakCodec.getCurrentRssi(), "POLL_RSSI")
                }
            }
        }
    }

    private fun handleProtocolEvent(event: StoneProtocolEvent) {
        val cur = _state.value
        when (event) {
            is StoneProtocolEvent.VolumeChanged -> {
                _state.value = cur.copy(volume = event.level.coerceIn(0, AlphaSpeakCommand.MAX_VOLUME))
                scope.launch { preferences.saveVolume(event.level) }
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
                if (cur.visualizer.isRunning) stopMusicMood()
                send(AlphaSpeakCodec.setRunMoodLightStop(), "STOP_MOODLIGHT")
            }
        }
    }

    fun setLampBrightness(brightness: Int, commitToDevice: Boolean = true) {
        val clamped = brightness.coerceIn(1, 100)
        val cur = _state.value
        _state.value = cur.copy(lampBrightness = clamped)
        visualizer.setBaseBrightness(clamped)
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
            }
        }
    }

    fun setLampPattern(pattern: MoodColorType) {
        val cur = _state.value
        _state.value = cur.copy(lampPattern = pattern, lampOn = true)
        scope.launch {
            preferences.saveLampState(true, cur.lampBrightness, pattern, cur.lampRed, cur.lampGreen, cur.lampBlue)
            send(AlphaSpeakCodec.setMoodColorType(pattern), "SET_MOODCOLORTYPE(${pattern.name})")
            if (pattern == MoodColorType.SOLID) {
                delay(35)
                send(
                    AlphaSpeakCodec.setMoodColor(cur.lampRed, cur.lampGreen, cur.lampBlue),
                    "SET_MOODCOLOR(${cur.lampRed},${cur.lampGreen},${cur.lampBlue})"
                )
            }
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
        val clamped = level.coerceIn(0, AlphaSpeakCommand.MAX_VOLUME)
        _state.value = _state.value.copy(volume = clamped)
        if (!commitToDevice) return
        scope.launch {
            preferences.saveVolume(clamped)
            send(AlphaSpeakCodec.setVolume(clamped), "SET_VOLUME($clamped)")
        }
    }

    fun refreshStatus() {
        scope.launch { requestInitialStatus() }
    }

    // --- Music mood link ---

    /**
     * Starts the music mood link: the mood lamp follows the tempo/energy colour family of whatever
     * the phone is playing, fading slowly between colours and never going dark.
     */
    fun startMusicMood(): Boolean {
        val cur = _state.value
        var snapshotJustCaptured = false
        if (lampBeforeMood == null) {
            lampBeforeMood = LampSnapshot(
                on = cur.lampOn,
                brightness = cur.lampBrightness,
                pattern = cur.lampPattern,
                red = cur.lampRed,
                green = cur.lampGreen,
                blue = cur.lampBlue
            )
            snapshotJustCaptured = true
        }
        val started = visualizer.start(Rgb(cur.lampRed, cur.lampGreen, cur.lampBlue))
        if (!started && snapshotJustCaptured) {
            lampBeforeMood = null
        }
        if (started) {
            visualizer.setBaseBrightness(cur.lampBrightness)
            _state.value = cur.copy(lampOn = true, lampPattern = MoodColorType.SOLID)
            // Show the lamp at the user's own colour first; the mood colour fades in from there.
            scope.launch {
                send(
                    AlphaSpeakCodec.setRunMoodLightRun(
                        cur.lampBrightness,
                        MoodColorType.SOLID,
                        cur.lampRed,
                        cur.lampGreen,
                        cur.lampBlue
                    ),
                    "MOOD_INIT_LAMP"
                )
            }
            startForegroundServiceAction(StoneService.ACTION_SYNC_NOTIFICATION)
        }
        return started
    }

    /**
     * Stops the music mood link and puts the lamp back the way the user had it.
     *
     * @param userInitiated true for a tap on the stop button or the lamp power switch; the automatic
     *   rule then stays quiet until the charge session or the current playback cycle ends.
     */
    fun stopMusicMood(userInitiated: Boolean = true) {
        if (userInitiated) autoMoodPolicy.onUserStopped() else autoMoodPolicy.onAutoStopped()
        visualizer.stop()
        val cur = _state.value
        val snapshot = lampBeforeMood
        lampBeforeMood = null
        val restoreOn = snapshot?.on ?: cur.lampOn
        val restoreBrightness = cur.lampBrightness
        val restorePattern = snapshot?.pattern ?: cur.lampPattern
        val restoreRed = snapshot?.red ?: cur.lampRed
        val restoreGreen = snapshot?.green ?: cur.lampGreen
        val restoreBlue = snapshot?.blue ?: cur.lampBlue
        _state.value = cur.copy(
            lampOn = restoreOn,
            lampBrightness = restoreBrightness,
            lampPattern = restorePattern,
            lampRed = restoreRed,
            lampGreen = restoreGreen,
            lampBlue = restoreBlue,
            isAutoMoodActive = autoMoodPolicy.isAutoMoodActive
        )
        visualizer.setBaseBrightness(restoreBrightness)
        if (cur.connectionStatus == ConnectionStatus.CONNECTED) {
            scope.launch {
                if (restoreOn) {
                    send(
                        AlphaSpeakCodec.setRunMoodLightRun(
                            restoreBrightness,
                            restorePattern,
                            restoreRed,
                            restoreGreen,
                            restoreBlue
                        ),
                        "MOOD_RESTORE_LAMP"
                    )
                } else {
                    send(AlphaSpeakCodec.setRunMoodLightStop(), "MOOD_RESTORE_OFF")
                }
            }
        }
        updateServiceNotificationState()
    }

    private suspend fun sendMoodLampFrame(frame: LampFrame) {
        if (_state.value.connectionStatus != ConnectionStatus.CONNECTED) return
        // The persisted lamp preset (colour/brightness) is left untouched so stopping the mood
        // link restores exactly what the user had set.
        send(
            AlphaSpeakCodec.setRunMoodLightRun(
                frame.brightness,
                MoodColorType.SOLID,
                frame.red,
                frame.green,
                frame.blue
            ),
            "MOOD_RGB(${frame.red},${frame.green},${frame.blue} B=${frame.brightness})"
        )
    }

    // --- Automatic music mood: wireless charging + music playing ---

    fun setAutoMoodOnWirelessCharge(enabled: Boolean) {
        _state.value = _state.value.copy(autoMoodOnWirelessCharge = enabled)
        scope.launch { preferences.saveAutoMoodOnWirelessCharge(enabled) }
        if (!enabled) {
            // Turning the automation off releases the lamp: hand it back to the user's own preset.
            if (autoMoodPolicy.isAutoMoodActive && _state.value.visualizer.isRunning) {
                stopMusicMood(userInitiated = false)
            }
            autoMoodPolicy.reset()
            publishAutoMoodState()
        } else {
            lastAutoMoodStartAttemptMs = 0L
            evaluateAutoMood()
        }
    }

    /** Registers the battery broadcast and seeds the current plugged state from its sticky intent. */
    private fun observeWirelessCharging() {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action != Intent.ACTION_BATTERY_CHANGED) return
                applyWirelessCharging(
                    AutoMoodPolicy.isWirelessPlugged(intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0))
                )
            }
        }
        wirelessReceiver = receiver
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
        refreshWirelessChargingFromSticky()
    }

    /** ACTION_BATTERY_CHANGED is sticky: a null receiver returns the last broadcast. */
    private fun refreshWirelessChargingFromSticky() {
        val sticky = runCatching {
            appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull() ?: return
        applyWirelessCharging(
            AutoMoodPolicy.isWirelessPlugged(sticky.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0))
        )
    }

    private fun applyWirelessCharging(charging: Boolean) {
        if (_state.value.isWirelessCharging == charging) return
        _state.value = _state.value.copy(isWirelessCharging = charging)
        evaluateAutoMood()
    }

    private fun startAutoMoodMonitor() {
        scope.launch {
            var tick = 0
            while (isActive) {
                delay(AUTO_MOOD_POLL_MS)
                // Battery broadcast misses nothing, but re-read the sticky value now and then in case
                // the process was restarted while the phone sat on the charger.
                if (tick++ % 5 == 0) refreshWirelessChargingFromSticky()
                evaluateAutoMood()
            }
        }
    }

    private fun evaluateAutoMood() {
        val cur = _state.value
        val musicActive = isMusicActiveNow()
        if (cur.isMusicPlaying != musicActive) {
            _state.value = cur.copy(isMusicPlaying = musicActive)
        }
        val signal = AutoMoodSignal(
            enabled = cur.autoMoodOnWirelessCharge,
            stoneConnected = cur.connectionStatus == ConnectionStatus.CONNECTED,
            wirelessCharging = cur.isWirelessCharging,
            musicActive = musicActive,
            // Read the visualizer directly: telemetry reaches StoneUiState one frame later, and the
            // rule must not mistake that gap for "the link died" and start it twice.
            musicMoodRunning = visualizer.telemetry.value.isRunning
        )
        when (autoMoodPolicy.update(SystemClock.elapsedRealtime(), signal)) {
            AutoMoodDecision.START -> attemptAutoMoodStart()
            AutoMoodDecision.STOP -> stopMusicMood(userInitiated = false)
            AutoMoodDecision.IDLE -> publishAutoMoodState()
        }
    }

    private fun attemptAutoMoodStart() {
        val now = SystemClock.elapsedRealtime()
        // Without the audio-capture permission the visualizer cannot start: wait for the user
        // instead of retrying (and logging an error) every second.
        if (!hasRecordAudioPermission()) return
        if (now - lastAutoMoodStartAttemptMs < AUTO_MOOD_RETRY_MS) return
        lastAutoMoodStartAttemptMs = now
        if (startMusicMood()) {
            autoMoodPolicy.onAutoStartSucceeded()
        }
        publishAutoMoodState()
    }

    private fun hasRecordAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun isMusicActiveNow(): Boolean = try {
        (appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.isMusicActive == true
    } catch (_: Throwable) {
        false
    }

    private fun publishAutoMoodState() {
        if (_state.value.isAutoMoodActive == autoMoodPolicy.isAutoMoodActive) return
        _state.value = _state.value.copy(isAutoMoodActive = autoMoodPolicy.isAutoMoodActive)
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
        val triggerAt = if (enabled) {
            StoneAlarmScheduler.scheduleWakeAlarm(appContext, hour, minute)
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
                repeat(16) {
                    if (_state.value.connectionStatus == ConnectionStatus.CONNECTED) return@repeat
                    delay(500L)
                }
            }

            if (_state.value.connectionStatus == ConnectionStatus.CONNECTED) {
                val targetBright = cur.alarmTargetBrightness.coerceIn(20, 100)
                val fadeSec = cur.alarmFadeSeconds.coerceIn(10, 120)
                val steps = 20
                val stepDelay = (fadeSec * 1000L) / steps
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
                    send(AlphaSpeakCodec.setRunMoodLightRun(b, MoodColorType.SOLID, r, g, blue))
                    delay(stepDelay)
                }
            }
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
        val totalSec = (_state.value.sleepMinutes * 60).coerceAtLeast(30)
        val fadeSec = _state.value.sleepFadeSeconds.coerceIn(10, totalSec)
        sleepTimerJob?.cancel()
        _state.value = _state.value.copy(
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
            val startBrightness = _state.value.lampBrightness
            var remaining = totalSec

            while (isActive && remaining > 0) {
                delay(1000L)
                remaining--
                val fading = remaining <= fadeSec
                _state.value = _state.value.copy(
                    sleepTimer = SleepTimerState(
                        isActive = true,
                        totalSeconds = totalSec,
                        remainingSeconds = remaining,
                        isFadingOut = fading
                    )
                )

                if (fading && _state.value.connectionStatus == ConnectionStatus.CONNECTED) {
                    val ratio = remaining.toFloat() / fadeSec.toFloat()
                    // Throttle fade updates every 3 seconds to avoid SPP congestion
                    if (remaining % 3 == 0 || remaining == 0) {
                        val nextVol = (startVolume * ratio).roundToInt().coerceIn(0, startVolume)
                        val nextBright = (startBrightness * ratio).roundToInt().coerceIn(0, startBrightness)
                        _state.value = _state.value.copy(volume = nextVol, lampBrightness = nextBright)
                        send(AlphaSpeakCodec.setVolume(nextVol), "SLEEP_FADE_VOL($nextVol)")
                        delay(40)
                        if (_state.value.lampOn && nextBright > 0) {
                            send(AlphaSpeakCodec.setMoodBrightness(nextBright), "SLEEP_FADE_LAMP($nextBright)")
                        }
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
        scope.launch {
            triggerWelcomeEffect(type, _state.value.nfcWelcomeSoundEnabled)
        }
    }

    private suspend fun triggerWelcomeEffect(type: WelcomeLightType, playSound: Boolean) {
        if (_state.value.connectionStatus == ConnectionStatus.CONNECTED) {
            send(AlphaSpeakCodec.setRunWelcomeLightReady(), "WELCOME_READY")
            delay(50)
            send(AlphaSpeakCodec.setRunWelcomeLightRun(type), "WELCOME_RUN(${type.name})")
        }
        if (playSound) {
            StoneNfcHandler.playWelcomeChime()
        }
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
            action = if (cur.visualizer.isRunning || cur.sleepTimer.isActive || cur.isAlarmRinging) {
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

        /** How often the wireless-charging + playback rule is checked. */
        const val AUTO_MOOD_POLL_MS = 1_000L

        /** Minimum gap between two automatic start attempts (e.g. while audio is starting up). */
        const val AUTO_MOOD_RETRY_MS = 15_000L
    }
}
