package com.pantech.stonemanager.bluetooth

import android.annotation.SuppressLint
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
import com.pantech.stonemanager.protocol.AlphaSpeakCodec
import com.pantech.stonemanager.protocol.AlphaSpeakCommand
import com.pantech.stonemanager.protocol.GaiaConstants
import com.pantech.stonemanager.protocol.GaiaPacket
import com.pantech.stonemanager.protocol.GaiaStreamScanner
import com.pantech.stonemanager.protocol.StoneProtocolEvent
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
    val direction: String, // "TX" or "RX"
    val summary: String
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
            _status.value = ConnectionStatus.ERROR
            _errorMessage.value = "블루투스가 꺼져 있습니다."
            return
        }
        if (!BluetoothAdapter.checkBluetoothAddress(address)) {
            _status.value = ConnectionStatus.ERROR
            _errorMessage.value = "잘못된 블루투스 MAC 주소입니다: $address"
            return
        }

        connectJob?.cancel()
        connectJob = scope.launch {
            disconnectInternal(resetStatus = false)
            _status.value = ConnectionStatus.CONNECTING
            _errorMessage.value = null

            val device = try {
                adapter.getRemoteDevice(address)
            } catch (e: Exception) {
                _status.value = ConnectionStatus.ERROR
                _errorMessage.value = "기기 조회 실패: ${e.message}"
                return@launch
            }

            try {
                if (adapter.isDiscovering) adapter.cancelDiscovery()
            } catch (_: SecurityException) {
            }

            val attempts = listOf(
                TransportChannel.GAIA to { createSocketForUuid(device, GaiaConstants.GAIA_UUID, secure = false) },
                TransportChannel.GAIA to { createSocketForUuid(device, GaiaConstants.GAIA_UUID, secure = true) },
                TransportChannel.SPP_FALLBACK to { createSocketForUuid(device, GaiaConstants.SPP_UUID, secure = false) },
                TransportChannel.SPP_FALLBACK to { createSocketForUuid(device, GaiaConstants.SPP_UUID, secure = true) },
                TransportChannel.RFCOMM_CH1 to { createReflectionSocket(device, 1) }
            )

            var connectedSocket: BluetoothSocket? = null
            var usedChannel = TransportChannel.NONE
            var lastError: Throwable? = null

            for ((channel, factory) in attempts) {
                if (!isActive) return@launch
                var candidate: BluetoothSocket? = null
                try {
                    candidate = factory()
                    candidate?.connect()
                    connectedSocket = candidate
                    usedChannel = channel
                    break
                } catch (t: Throwable) {
                    lastError = t
                    try {
                        candidate?.close()
                    } catch (_: IOException) {
                    }
                }
            }

            if (connectedSocket == null) {
                _status.value = ConnectionStatus.ERROR
                _activeTransport.value = TransportChannel.NONE
                _errorMessage.value = "스톤 연결 실패 (${lastError?.message ?: "응답 없음"})"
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
                startReaderLoop()
                onConnected?.invoke()
            } catch (e: IOException) {
                disconnectInternal(resetStatus = false)
                _status.value = ConnectionStatus.ERROR
                _errorMessage.value = "스트림 초기화 실패: ${e.message}"
            }
        }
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
