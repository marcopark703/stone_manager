package com.pantech.stonemanager.permissions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.pantech.stonemanager.alarm.StoneAlarmScheduler
import com.pantech.stonemanager.nfc.StoneNfcHandler

data class PermissionSnapshot(
    val bluetoothGranted: Boolean,
    val recordAudioGranted: Boolean,
    val notificationsGranted: Boolean,
    val exactAlarmGranted: Boolean,
    val nfcAvailable: Boolean,
    val nfcEnabled: Boolean
) {
    val allCriticalGranted: Boolean
        get() = bluetoothGranted && recordAudioGranted && notificationsGranted && exactAlarmGranted
}

object StonePermissions {

    fun requiredRuntimePermissions(): Array<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Manifest.permission.BLUETOOTH_CONNECT)
            add(Manifest.permission.BLUETOOTH_SCAN)
        } else {
            add(Manifest.permission.BLUETOOTH)
            add(Manifest.permission.BLUETOOTH_ADMIN)
        }
        add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }.toTypedArray()

    fun bluetoothPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            )
        } else {
            arrayOf(Manifest.permission.BLUETOOTH, Manifest.permission.BLUETOOTH_ADMIN)
        }

    fun inspect(context: Context): PermissionSnapshot {
        val btOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            has(context, Manifest.permission.BLUETOOTH_CONNECT) &&
                has(context, Manifest.permission.BLUETOOTH_SCAN)
        } else {
            has(context, Manifest.permission.BLUETOOTH)
        }
        val audioOk = has(context, Manifest.permission.RECORD_AUDIO)
        val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            has(context, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }
        val alarmOk = StoneAlarmScheduler.canScheduleExactAlarms(context)
        return PermissionSnapshot(
            bluetoothGranted = btOk,
            recordAudioGranted = audioOk,
            notificationsGranted = notifOk,
            exactAlarmGranted = alarmOk,
            nfcAvailable = StoneNfcHandler.isNfcAvailable(context),
            nfcEnabled = StoneNfcHandler.isNfcEnabled(context)
        )
    }

    private fun has(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun openAppSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun openExactAlarmSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.fromParts("package", context.packageName, null)
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } else {
            openAppSettings(context)
        }
    }

    fun openNfcSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NFC_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            openAppSettings(context)
        }
    }

    /** System Bluetooth screen, where the user can complete an A2DP link Android blocked for apps. */
    fun openBluetoothSettings(context: Context) {
        val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            openAppSettings(context)
        }
    }
}
