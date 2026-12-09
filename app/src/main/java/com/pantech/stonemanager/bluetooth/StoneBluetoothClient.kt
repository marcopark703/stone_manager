package com.pantech.stonemanager.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.SystemClock
import com.pantech.stonemanager.protocol.AlphaSpeakCodec
import com.pantech.stonemanager.protocol.AlphaSpeakCommand
import com.pantech.stonemanager.protocol.GaiaConstants
import com.pantech.stonemanager.protocol.GaiaPacket
import com.pantech.stonemanager.protocol.GaiaStreamScanner
import com.pantech.stonemanager.protocol.StoneProtocolEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.lang.reflect.InvocationTargetException
import java.util.UUID

enum class ConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
}

enum class TransportChannel(val label: String) {
    GAIA("GAIA UUID (1107)"),
    SPP_FALLBACK("SPP UUID (1101)"),
    RFCOMM_CH1("RFCOMM Ch.1"),
    RFCOMM_CH2("RFCOMM Ch.2"),
    RFCOMM_CH3("RFCOMM Ch.3"),
    NONE("-")
}

data class DiscoveredStoneDevice(
    val name: String,
    val address: String,
    val isBonded: Boolean,
    val isLikelyStone: Boolean,
    val rssi: Int? = null
)

data class PacketLogEntry(
    val timestampMs: Long,
    val direction: String, // "TX", "RX", "SYS" (연결/진단 안내), "ERR" (연결 시도 실패)
    val summary: String
)

/**
 * Outcome of trying to bring up the A2DP (speaker) profile next to the GAIA SPP link.
 * [manualRequired] means Android refused the programmatic connect (hidden-API/security policy),
 * so the user has to finish it in the system Bluetooth settings.
 */
data class A2dpLinkAttempt(
    val connected: Boolean,
    val manualRequired: Boolean = false,
    val message: String? = null
)

/**
 * One connection attempt: which transport/channel is tried and how the socket is created.
 * [label] is written into the packet log so a failed connect shows exactly where it broke.
 */
private data class ConnectAttempt(
    val channel: TransportChannel,
    val label: String,
    val factory: () -> BluetoothSocket
)

/**
 * Coroutine-based Bluetooth SPP/GAIA transport for Pantech SKY STONE (SL-100).
 * Connects via GAIA UUID `00001107-D102-11E1-9B23-00025B00A5A5` first, then falls back
 * to standard SPP `00001101-0000-1000-8000-00805F9B34FB` and reflection channel 1.
 */
class StoneBluetoothClient(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeMutex = Mutex()
    private val scanner = GaiaStreamScanner()

    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private var socket: BluetoothSocket? = null
    private var inputStream: InputStream? = null
    private var outputStream: OutputStream? = null
    private var readerJob: Job? = null
    private var connectJob: Job? = null

    private val _status = MutableStateFlow(ConnectionStatus.DISCONNECTED)
    val status: StateFlow<ConnectionStatus> = _status.asStateFlow()

    private val _activeTransport = MutableStateFlow(TransportChannel.NONE)
    val activeTransport: StateFlow<TransportChannel> = _activeTransport.asStateFlow()

    private val _connectedDevice = MutableStateFlow<DiscoveredStoneDevice?>(null)
    val connectedDevice: StateFlow<DiscoveredStoneDevice?> = _connectedDevice.asStateFlow()

    /** MAC address of the device currently being attempted, so the UI can show a spinner on that row. */
    private val _connectingAddress = MutableStateFlow<String?>(null)
    val connectingAddress: StateFlow<String?> = _connectingAddress.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<DiscoveredStoneDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<DiscoveredStoneDevice>> = _discoveredDevices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _events = MutableSharedFlow<StoneProtocolEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<StoneProtocolEvent> = _events.asSharedFlow()

    private val _packetLogs = MutableStateFlow<List<PacketLogEntry>>(emptyList())
    val packetLogs: StateFlow<List<PacketLogEntry>> = _packetLogs.asStateFlow()

    private var discoveryReceiverRegistered = false
    private var a2dpReceiverRegistered = false
    private var a2dpProxy: BluetoothA2dp? = null
    private var pendingA2dpAddress: String? = null

    private val _a2dpConnected = MutableStateFlow(false)

    /** Whether any device is currently linked on the A2DP profile (speaker routing). */
    val a2dpConnected: StateFlow<Boolean> = _a2dpConnected.asStateFlow()

    private val _a2dpMessage = MutableStateFlow<String?>(null)

    /** Guidance text for the UI when Android blocks the automatic A2DP connect. */
    val a2dpMessage: StateFlow<String?> = _a2dpMessage.asStateFlow()

    private val profileServiceListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
            if (profile != BluetoothProfile.A2DP) return
            a2dpProxy = proxy as? BluetoothA2dp
            refreshA2dpState()
            val pending = pendingA2dpAddress
            if (pending != null) {
                pendingA2dpAddress = null
                val attempt = requestA2dpConnection(pending)
                _a2dpMessage.value = attempt.message
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile == BluetoothProfile.A2DP) a2dpProxy = null
        }
    }

    private val a2dpReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action != BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED) return
            refreshA2dpState()
            when (intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1)) {
                BluetoothProfile.STATE_CONNECTED -> {
                    appendLog("SYS", "A2DP 오디오 연결됨 (스톤 스피커)")
                    _a2dpMessage.value = null
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    appendLog("SYS", "A2DP 오디오 연결 해제됨")
                }
            }
        }
    }

    private val discoveryReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
                        .takeIf { it != Short.MIN_VALUE }?.toInt()
                    device?.let { addOrUpdateDiscovered(it, rssi) }
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    _isScanning.value = false
                }
            }
        }
    }

    fun isBluetoothSupported(): Boolean = bluetoothAdapter != null
    fun isBluetoothEnabled(): Boolean = bluetoothAdapter?.isEnabled == true

    @SuppressLint("MissingPermission")
    fun refreshPairedDevices(): List<DiscoveredStoneDevice> {
        val adapter = bluetoothAdapter ?: return emptyList()
        val paired = try {
            adapter.bondedDevices.orEmpty().map { it.toModel() }
        } catch (_: SecurityException) {
            emptyList()
        }
        val sorted = paired.sortedWith(
            compareByDescending<DiscoveredStoneDevice> { it.isLikelyStone }
                .thenBy { it.name }
        )
        _discoveredDevices.value = sorted
        return sorted
    }

    @SuppressLint("MissingPermission")
    fun findBestPairedStoneDevice(): DiscoveredStoneDevice? {
        val list = refreshPairedDevices()
        return list.firstOrNull { it.isLikelyStone }
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        val adapter = bluetoothAdapter ?: return
        if (!adapter.isEnabled) return
        refreshPairedDevices()
        if (!discoveryReceiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_FOUND)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(discoveryReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                context.registerReceiver(discoveryReceiver, filter)
            }
            discoveryReceiverRegistered = true
        }
        try {
            if (adapter.isDiscovering) adapter.cancelDiscovery()
            _isScanning.value = adapter.startDiscovery()
        } catch (se: SecurityException) {
            _isScanning.value = false
            _errorMessage.value = "블루투스 검색 권한이 필요합니다."
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        try {
            if (bluetoothAdapter?.isDiscovering == true) {
                bluetoothAdapter?.cancelDiscovery()
            }
        } catch (_: SecurityException) {
        }
        _isScanning.value = false
    }

    @SuppressLint("MissingPermission")
    fun connect(address: String, onConnected: (() -> Unit)? = null) {
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            _connectingAddress.value = null
            _status.value = ConnectionStatus.ERROR
            _errorMessage.value = "블루투스가 꺼져 있습니다."
            return
        }
        if (!BluetoothAdapter.checkBluetoothAddress(address)) {
            _connectingAddress.value = null
            _status.value = ConnectionStatus.ERROR
            _errorMessage.value = "잘못된 블루투스 MAC 주소입니다: $address"
            return
        }

        connectJob?.cancel()
        connectJob = scope.launch {
            disconnectInternal(resetStatus = false)
            _status.value = ConnectionStatus.CONNECTING
            _connectingAddress.value = address
            _errorMessage.value = null
            appendLog("SYS", "연결 시도 시작 $address")

            val device = try {
                adapter.getRemoteDevice(address)
            } catch (e: Exception) {
                _connectingAddress.value = null
                _status.value = ConnectionStatus.ERROR
                _errorMessage.value = "기기 조회 실패: ${e.message}"
                return@launch
            }

            try {
                if (adapter.isDiscovering) adapter.cancelDiscovery()
            } catch (_: SecurityException) {
            }

            val attempts = listOf(
                ConnectAttempt(TransportChannel.GAIA, "GAIA insecure") {
                    createSocketForUuid(device, GaiaConstants.GAIA_UUID, secure = false)
                },
                ConnectAttempt(TransportChannel.GAIA, "GAIA secure") {
                    createSocketForUuid(device, GaiaConstants.GAIA_UUID, secure = true)
                },
                ConnectAttempt(TransportChannel.SPP_FALLBACK, "SPP insecure") {
                    createSocketForUuid(device, GaiaConstants.SPP_UUID, secure = false)
                },
                ConnectAttempt(TransportChannel.SPP_FALLBACK, "SPP secure") {
                    createSocketForUuid(device, GaiaConstants.SPP_UUID, secure = true)
                },
                ConnectAttempt(TransportChannel.RFCOMM_CH1, "RFCOMM ch.1") { createReflectionSocket(device, 1) },
                ConnectAttempt(TransportChannel.RFCOMM_CH2, "RFCOMM ch.2") { createReflectionSocket(device, 2) },
                ConnectAttempt(TransportChannel.RFCOMM_CH3, "RFCOMM ch.3") { createReflectionSocket(device, 3) }
            )

            var connectedSocket: BluetoothSocket? = null
            var usedChannel = TransportChannel.NONE
            val failures = mutableListOf<Pair<String, String>>()
            val startedAt = SystemClock.elapsedRealtime()

            for (attempt in attempts) {
                if (!isActive) return@launch
                // Keep the spinner from running forever: skip the rest once the overall budget is spent.
                if (SystemClock.elapsedRealtime() - startedAt > CONNECT_ATTEMPT_BUDGET_MS) {
                    failures += attempt.label to "시간 초과로 건너뜀"
                    appendLog("ERR", "${attempt.label}: 시간 초과로 건너뜀")
                    continue
                }
                var candidate: BluetoothSocket? = null
                val attemptStartedAt = SystemClock.elapsedRealtime()
                try {
                    candidate = attempt.factory()
                    candidate.connect()
                    connectedSocket = candidate
                    usedChannel = attempt.channel
                    appendLog(
                        "SYS",
                        "${attempt.label}: 연결 성공 (${SystemClock.elapsedRealtime() - attemptStartedAt}ms)"
                    )
                    break
                } catch (cancel: CancellationException) {
                    try {
                        candidate?.close()
                    } catch (_: IOException) {
                    }
                    throw cancel
                } catch (t: Throwable) {
                    val reason = (t.message?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName)
                        .replace('\n', ' ')
                    val elapsed = SystemClock.elapsedRealtime() - attemptStartedAt
                    failures += attempt.label to reason
                    appendLog("ERR", "${attempt.label}: 실패 (${elapsed}ms, ${reason.take(90)})")
                    try {
                        candidate?.close()
                    } catch (_: IOException) {
                    }
                }
            }

            if (connectedSocket == null) {
                _connectingAddress.value = null
                _status.value = ConnectionStatus.ERROR
                _activeTransport.value = TransportChannel.NONE
                _errorMessage.value = buildConnectionFailureMessage(failures)
                return@launch
            }

            try {
                socket = connectedSocket
                inputStream = connectedSocket.inputStream
                outputStream = connectedSocket.outputStream
                scanner.reset()
                _activeTransport.value = usedChannel
                _connectedDevice.value = device.toModel()
                _status.value = ConnectionStatus.CONNECTED
                _connectingAddress.value = null
                startReaderLoop()
                onConnected?.invoke()
            } catch (e: IOException) {
                disconnectInternal(resetStatus = false)
                _connectingAddress.value = null
                _status.value = ConnectionStatus.ERROR
                _errorMessage.value = "스트림 초기화 실패: ${e.message}"
            }
        }
    }

    /**
     * Two-line banner text. Per-channel detail already sits in the packet log, so this keeps only
     * the counts plus the most telling reasons.
     */
    private fun buildConnectionFailureMessage(failures: List<Pair<String, String>>): String {
        if (failures.isEmpty()) return "스톤 연결 실패 · 시도한 채널에서 응답이 없습니다"
        val reasons = failures.map { it.second }.distinct()
        val detail = reasons.take(2).joinToString(" / ").replace('\n', ' ')
        return "스톤 연결 실패 · ${failures.size}개 채널 시도 실패\n${detail.take(110)}"
    }

    @SuppressLint("MissingPermission")
    fun isA2dpAudioConnected(): Boolean {
        val adapter = bluetoothAdapter ?: return false
        return try {
            adapter.getProfileConnectionState(BluetoothProfile.A2DP) == BluetoothProfile.STATE_CONNECTED
        } catch (_: SecurityException) {
            false
        }
    }

    /** Re-reads the A2DP profile state into [a2dpConnected]. */
    fun refreshA2dpState() {
        _a2dpConnected.value = isA2dpAudioConnected()
    }

    /**
     * Tries to connect [address] on the A2DP profile so phone audio really plays through the STONE.
     *
     * Uses `BluetoothA2dp.connect(BluetoothDevice)` through reflection: it is not part of the
     * public SDK, and newer Android versions may refuse it for apps. When that happens the attempt
     * reports [A2dpLinkAttempt.manualRequired] and the UI points the user to Bluetooth settings.
     */
    @SuppressLint("MissingPermission")
    fun requestA2dpConnection(address: String): A2dpLinkAttempt {
        val adapter = bluetoothAdapter
            ?: return A2dpLinkAttempt(false, message = "블루투스가 준비되지 않았습니다")
        val device = try {
            adapter.getRemoteDevice(address)
        } catch (t: Throwable) {
            return A2dpLinkAttempt(false, message = "기기 조회 실패: ${t.message ?: "알 수 없는 오류"}")
        }

        if (isA2dpAudioConnected()) {
            _a2dpConnected.value = true
            appendLog("SYS", "A2DP 이미 연결됨")
            return A2dpLinkAttempt(true, message = null)
        }

        ensureA2dpReceiver()
        val proxy = a2dpProxy
        if (proxy == null) {
            pendingA2dpAddress = address
            if (adapter.getProfileProxy(context, profileServiceListener, BluetoothProfile.A2DP)) {
                appendLog("SYS", "A2DP 프로필 준비 중…")
                return A2dpLinkAttempt(false, message = "오디오 프로필(A2DP) 준비 중…")
            }
            return A2dpLinkAttempt(
                false,
                manualRequired = true,
                message = "오디오 프로필을 열 수 없습니다. 블루투스 설정에서 스톤을 연결해 주세요."
            )
        }

        return try {
            val method = proxy.javaClass.getMethod("connect", BluetoothDevice::class.java)
            val ret = method.invoke(proxy, device) as? Boolean
            val connected = isA2dpAudioConnected()
            _a2dpConnected.value = connected
            if (connected) {
                appendLog("SYS", "A2DP 연결 성공 (${device.address})")
                A2dpLinkAttempt(true, message = null)
            } else if (ret == false) {
                appendLog("ERR", "A2DP connect() 거부됨")
                A2dpLinkAttempt(
                    false,
                    manualRequired = true,
                    message = "시스템이 자동 연결을 거부했습니다. 블루투스 설정에서 SKY STONE을 연결해 주세요."
                )
            } else {
                appendLog("SYS", "A2DP 연결 요청됨 (${device.address})")
                A2dpLinkAttempt(false, message = "오디오 연결 요청 중… (몇 초 걸릴 수 있습니다)")
            }
        } catch (e: NoSuchMethodException) {
            appendLog("ERR", "A2DP connect(): 이 Android에서 숨김 API 차단")
            A2dpLinkAttempt(
                false,
                manualRequired = true,
                message = "이 Android 버전은 앱의 자동 오디오 연결을 막습니다. 블루투스 설정에서 SKY STONE을 연결해 주세요."
            )
        } catch (e: SecurityException) {
            appendLog("ERR", "A2DP connect(): 보안 정책 거부")
            A2dpLinkAttempt(
                false,
                manualRequired = true,
                message = "근처 기기 권한 또는 보안 정책 때문에 자동 연결이 막혔습니다. 블루투스 설정에서 연결해 주세요."
            )
        } catch (e: InvocationTargetException) {
            val cause = e.cause
            appendLog("ERR", "A2DP connect() 실패: ${cause?.javaClass?.simpleName ?: "unknown"}")
            A2dpLinkAttempt(
                false,
                manualRequired = true,
                message = "자동 오디오 연결이 실패했습니다. 블루투스 설정에서 SKY STONE을 연결해 주세요."
            )
        } catch (t: Throwable) {
            appendLog("ERR", "A2DP connect() 오류: ${t.javaClass.simpleName}")
            A2dpLinkAttempt(false, message = "오디오 연결 오류: ${t.message ?: t.javaClass.simpleName}")
        }
    }

    private fun ensureA2dpReceiver() {
        if (a2dpReceiverRegistered) return
        val filter = IntentFilter(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(a2dpReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                context.registerReceiver(a2dpReceiver, filter)
            }
            a2dpReceiverRegistered = true
        } catch (_: Exception) {
        }
    }

    private fun releaseA2dpProfile() {
        val adapter = bluetoothAdapter
        val proxy = a2dpProxy
        if (adapter != null && proxy != null) {
            try {
                adapter.closeProfileProxy(BluetoothProfile.A2DP, proxy)
            } catch (_: Exception) {
            }
        }
        a2dpProxy = null
        pendingA2dpAddress = null
        if (a2dpReceiverRegistered) {
            try {
                context.unregisterReceiver(a2dpReceiver)
            } catch (_: IllegalArgumentException) {
            }
            a2dpReceiverRegistered = false
        }
    }

    suspend fun sendBytes(frame: ByteArray, summary: String = ""): Boolean = withContext(Dispatchers.IO) {
        val out = outputStream ?: return@withContext false
        writeMutex.withLock {
            try {
                out.write(frame)
                out.flush()
                if (summary.isNotEmpty()) {
                    appendLog("TX", summary)
                }
                true
            } catch (e: IOException) {
                _errorMessage.value = "전송 실패: ${e.message}"
                handleUnexpectedDisconnect()
                false
            }
        }
    }

    fun disconnect() {
        connectJob?.cancel()
        scope.launch {
            disconnectInternal(resetStatus = true)
        }
    }

    fun release() {
        stopScan()
        releaseA2dpProfile()
        if (discoveryReceiverRegistered) {
            try {
                context.unregisterReceiver(discoveryReceiver)
            } catch (_: IllegalArgumentException) {
            }
            discoveryReceiverRegistered = false
        }
        disconnect()
    }

    private fun startReaderLoop() {
        readerJob?.cancel()
        readerJob = scope.launch {
            val buf = ByteArray(1024)
            val stream = inputStream ?: return@launch
            try {
                while (isActive) {
                    val read = stream.read(buf)
                    if (read < 0) break
                    scanner.feed(buf, read) { packet ->
                        handleIncomingPacket(packet)
                    }
                }
            } catch (_: IOException) {
                // Socket closed or link lost
            } finally {
                if (_status.value == ConnectionStatus.CONNECTED) {
                    handleUnexpectedDisconnect()
                }
            }
        }
    }

    private fun handleIncomingPacket(packet: GaiaPacket) {
        appendLog("RX", packet.toHexSummary())
        val event = AlphaSpeakCodec.parsePacket(packet)
        _events.tryEmit(event)
    }

    private fun handleUnexpectedDisconnect() {
        scope.launch {
            disconnectInternal(resetStatus = true)
        }
    }

    private suspend fun disconnectInternal(resetStatus: Boolean) {
        readerJob?.cancel()
        readerJob = null
        writeMutex.withLock {
            try {
                inputStream?.close()
            } catch (_: IOException) {
            }
            try {
                outputStream?.close()
            } catch (_: IOException) {
            }
            try {
                socket?.close()
            } catch (_: IOException) {
            }
            inputStream = null
            outputStream = null
            socket = null
        }
        _activeTransport.value = TransportChannel.NONE
        _connectedDevice.value = null
        _connectingAddress.value = null
        if (resetStatus) {
            _status.value = ConnectionStatus.DISCONNECTED
        }
    }

    private fun appendLog(dir: String, summary: String) {
        val current = _packetLogs.value
        val updated = (listOf(PacketLogEntry(System.currentTimeMillis(), dir, summary)) + current)
            .take(80)
        _packetLogs.value = updated
    }

    @SuppressLint("MissingPermission")
    private fun createSocketForUuid(device: BluetoothDevice, uuid: UUID, secure: Boolean): BluetoothSocket {
        return if (secure) {
            device.createRfcommSocketToServiceRecord(uuid)
        } else {
            device.createInsecureRfcommSocketToServiceRecord(uuid)
        }
    }

    private fun createReflectionSocket(device: BluetoothDevice, channel: Int): BluetoothSocket {
        val method = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
        return method.invoke(device, channel) as BluetoothSocket
    }

    private companion object {
        /** Upper bound for one full connect() sweep (GAIA x2, SPP x2, RFCOMM ch.1-3). */
        const val CONNECT_ATTEMPT_BUDGET_MS = 45_000L
    }

    @SuppressLint("MissingPermission")
    private fun addOrUpdateDiscovered(device: BluetoothDevice, rssi: Int?) {
        val model = device.toModel(rssi)
        val existing = _discoveredDevices.value.filterNot { it.address == model.address }
        _discoveredDevices.value = (existing + model).sortedWith(
            compareByDescending<DiscoveredStoneDevice> { it.isLikelyStone }
                .thenByDescending { it.isBonded }
                .thenBy { it.name }
        )
    }

    @SuppressLint("MissingPermission")
    private fun BluetoothDevice.toModel(rssi: Int? = null): DiscoveredStoneDevice {
        val deviceName = try {
            name?.takeIf { it.isNotBlank() } ?: "Unknown Device"
        } catch (_: SecurityException) {
            "STONE Device"
        }
        val bonded = try {
            bondState == BluetoothDevice.BOND_BONDED
        } catch (_: SecurityException) {
            false
        }
        val upperAddr = address.uppercase()
        val likelyStone = deviceName.uppercase().startsWith(AlphaSpeakCommand.STONE_NAME_PREFIX) ||
            AlphaSpeakCommand.PANTECH_OUIS.any { upperAddr.startsWith(it) }
        return DiscoveredStoneDevice(
            name = deviceName,
            address = address,
            isBonded = bonded,
            isLikelyStone = likelyStone,
            rssi = rssi
        )
    }
}
