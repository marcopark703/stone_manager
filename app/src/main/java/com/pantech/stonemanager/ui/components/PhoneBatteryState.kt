package com.pantech.stonemanager.ui.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/**
 * The phone's own battery, read from the sticky `ACTION_BATTERY_CHANGED` broadcast.
 *
 * This is the APK-only upgrade over the web app: a browser can only say "charging", while
 * Android's `EXTRA_PLUGGED` tells wireless charging apart from a cable, so the charging capsule on
 * the STONE's top pad can stay hidden for wired charging.
 */
data class PhoneBatteryState(
    val levelPercent: Int? = null,
    val status: Int = BatteryManager.BATTERY_STATUS_UNKNOWN,
    val plugged: Int = 0
) {
    /** True only when the phone sits on a wireless pad (the STONE's top pad). */
    val isWirelessCharging: Boolean get() = plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS

    val isFull: Boolean get() = (levelPercent ?: 0) >= 100

    val isCharging: Boolean
        get() = plugged != 0 ||
            status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

    /** Charging type shown on the device tab: 무선 충전 중 / 유선 충전 중 / 배터리. */
    val chargeTypeLabel: String
        get() = when {
            plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS -> "무선 충전 중"
            plugged == BatteryManager.BATTERY_PLUGGED_AC ||
                plugged == BatteryManager.BATTERY_PLUGGED_USB -> "유선 충전 중"
            status == BatteryManager.BATTERY_STATUS_CHARGING -> "충전 중"
            status == BatteryManager.BATTERY_STATUS_FULL -> "완충"
            else -> "배터리"
        }

    /** Text of the floating paper capsule over the STONE's wireless charging pad (null = hidden). */
    val wirelessBadgeText: String?
        get() = when {
            !isWirelessCharging -> null
            isFull -> "⚡ 100% 완충"
            levelPercent != null -> "⚡ ${levelPercent}% 충전 중"
            else -> "⚡ 무선 충전 중"
        }

    val deviceTabLabel: String
        get() = listOfNotNull(levelPercent?.let { "$it%" }, chargeTypeLabel).joinToString(" · ")
}

private fun readBatteryState(intent: Intent): PhoneBatteryState {
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else null
    return PhoneBatteryState(
        levelPercent = pct,
        status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN),
        plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
    )
}

/**
 * Registers for `ACTION_BATTERY_CHANGED` for as long as the caller is composed. The sticky
 * broadcast delivers the current level the moment it registers, and every level / plug change
 * after that updates the returned state.
 */
@Composable
fun rememberPhoneBatteryState(): PhoneBatteryState {
    val context = LocalContext.current
    var battery by remember { mutableStateOf(PhoneBatteryState()) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_BATTERY_CHANGED) {
                    battery = readBatteryState(intent)
                }
            }
        }
        val sticky: Intent? = ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        if (sticky != null) {
            battery = readBatteryState(sticky)
        }
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }
    return battery
}
