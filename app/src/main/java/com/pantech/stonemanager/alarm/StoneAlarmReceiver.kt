package com.pantech.stonemanager.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.pantech.stonemanager.data.StonePreferences
import com.pantech.stonemanager.service.StoneService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class StoneAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            StoneAlarmScheduler.ACTION_WAKE_ALARM -> {
                val serviceIntent = Intent(context, StoneService::class.java).apply {
                    action = StoneService.ACTION_START_ALARM
                }
                ContextCompat.startForegroundService(context, serviceIntent)
            }
            Intent.ACTION_BOOT_COMPLETED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED" -> {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val settings = StonePreferences(context).settingsFlow.first()
                        if (settings.alarmEnabled) {
                            StoneAlarmScheduler.scheduleWakeAlarm(
                                context,
                                settings.alarmHour,
                                settings.alarmMinute,
                                StoneAlarmScheduler.leadMinutesFor(settings.alarmFadeSeconds)
                            )
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }
}
