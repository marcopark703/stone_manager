package com.pantech.stonemanager

import android.app.Activity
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
import com.pantech.stonemanager.nfc.StoneNfcHandler
import com.pantech.stonemanager.permissions.PermissionSnapshot
import com.pantech.stonemanager.permissions.StonePermissions
import com.pantech.stonemanager.ui.StoneApp

class MainActivity : ComponentActivity() {

    private val stoneManager: StoneManager
        get() = (application as StoneApplication).stoneManager

    private var permissionSnapshot by mutableStateOf(
        PermissionSnapshot(
            bluetoothGranted = false,
            recordAudioGranted = false,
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
                onPickRingtone = { launchRingtonePicker() }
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun refreshPermissionsAndConnect() {
        val snap = StonePermissions.inspect(this)
        permissionSnapshot = snap
        if (snap.bluetoothGranted) {
            stoneManager.refreshDevices()
            stoneManager.autoConnectLastOrPaired()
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
