package com.pantech.stonemanager

import android.app.Activity
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.pantech.stonemanager.bluetooth.ConnectionStatus
import com.pantech.stonemanager.nfc.StoneNfcHandler
import com.pantech.stonemanager.permissions.PermissionSnapshot
import com.pantech.stonemanager.permissions.StonePermissions
import com.pantech.stonemanager.ui.StoneApp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class MainActivity : ComponentActivity() {

    private val stoneManager: StoneManager
        get() = (application as StoneApplication).stoneManager

    /** Pending launch/resume auto-connect attempt. */
    private var autoConnectJob: Job? = null

    /** Set when the user disconnects on purpose; cleared on the next foreground session. */
    private var userDisconnectedInSession = false

    private var permissionSnapshot by mutableStateOf(
        PermissionSnapshot(
            bluetoothGranted = false,
            notificationsGranted = false,
            exactAlarmGranted = false,
            nfcAvailable = false,
            nfcEnabled = false
        )
    )

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshPermissionsAndConnect()
    }

    private val ringtoneLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            val current = stoneManager.state.value
            stoneManager.updateAlarmConfig(
                enabled = current.alarmEnabled,
                hour = current.alarmHour,
                minute = current.alarmMinute,
                fadeSeconds = current.alarmFadeSeconds,
                targetBrightness = current.alarmTargetBrightness,
                ringtoneUri = uri?.toString() ?: ""
            )
        }
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        refreshPermissionsAndConnect()
        handleIncomingIntent(intent)

        if (!permissionSnapshot.bluetoothGranted) {
            permissionLauncher.launch(StonePermissions.requiredRuntimePermissions())
        }

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            StoneApp(
                manager = stoneManager,
                windowSizeClass = windowSizeClass,
                permissions = permissionSnapshot,
                onRequestPermissions = {
                    permissionLauncher.launch(StonePermissions.requiredRuntimePermissions())
                },
                onPickRingtone = { launchRingtonePicker() },
                onUserDisconnect = {
                    autoConnectJob?.cancel()
                    autoConnectJob = null
                    userDisconnectedInSession = true
                    stoneManager.disconnect()
                }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionsAndConnect()
        stoneManager.refreshNfcStatus()
        StoneNfcHandler.enableForegroundDispatch(this)
    }

    override fun onPause() {
        StoneNfcHandler.disableForegroundDispatch(this)
        super.onPause()
    }

    override fun onStop() {
        // A cancelled pending auto-connect dies with the foreground session, and the next session
        // is allowed to auto-connect again.
        autoConnectJob?.cancel()
        autoConnectJob = null
        userDisconnectedInSession = false
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun refreshPermissionsAndConnect() {
        val snap = StonePermissions.inspect(this)
        permissionSnapshot = snap
        if (!snap.bluetoothGranted) return
        stoneManager.refreshDevices()
        if (stoneManager.state.value.connectionStatus == ConnectionStatus.CONNECTED) {
            // A live link means the user (or a previous attempt) connected: allow auto-connect again.
            userDisconnectedInSession = false
        }
        scheduleAutoConnectIfNeeded()
    }

    /**
     * Auto-connects to the last STONE when the app opens (onCreate / onResume / after the runtime
     * permission dialog grants Bluetooth).
     *
     * - only with Bluetooth permission and the adapter on
     * - only when no link is CONNECTED or CONNECTING
     * - never right after the user disconnected on purpose in this foreground session
     * - waits for the saved device address from DataStore, which arrives asynchronously after launch
     */
    private fun scheduleAutoConnectIfNeeded() {
        if (userDisconnectedInSession) return
        if (!permissionSnapshot.bluetoothGranted) return
        val status = stoneManager.state.value.connectionStatus
        if (status == ConnectionStatus.CONNECTED || status == ConnectionStatus.CONNECTING) return

        autoConnectJob?.cancel()
        autoConnectJob = lifecycleScope.launch {
            val prefs = withTimeoutOrNull(1500L) { stoneManager.preferences.settingsFlow.first() }
            // Give the manager's own preferences collector a beat to apply the saved address.
            delay(150L)

            if (userDisconnectedInSession) return@launch
            if (!permissionSnapshot.bluetoothGranted) return@launch
            val current = stoneManager.state.value
            if (current.connectionStatus == ConnectionStatus.CONNECTED ||
                current.connectionStatus == ConnectionStatus.CONNECTING
            ) {
                return@launch
            }

            val adapterEnabled = runCatching {
                val bm = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                bm?.adapter?.isEnabled == true
            }.getOrDefault(false)
            if (!adapterEnabled) return@launch

            val savedMac = prefs?.lastDeviceMac?.takeIf { it.isNotBlank() } ?: current.lastDeviceMac
            if (savedMac.isNotBlank()) {
                stoneManager.connect(savedMac)
            } else {
                stoneManager.autoConnectLastOrPaired()
            }
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (StoneNfcHandler.isNfcIntent(intent)) {
            val parsed = StoneNfcHandler.parseIntent(intent)
            if (parsed != null) {
                stoneManager.handleNfcTag(parsed)
            }
        }
    }

    private fun launchRingtonePicker() {
        val currentUriStr = stoneManager.state.value.alarmRingtoneUri
        val existingUri = currentUriStr.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "SKY STONE 기상 알람음")
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingUri)
        }
        ringtoneLauncher.launch(intent)
    }
}
