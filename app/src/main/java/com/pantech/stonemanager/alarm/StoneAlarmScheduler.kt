package com.pantech.stonemanager.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.pantech.stonemanager.MainActivity
import java.util.Calendar

object StoneAlarmScheduler {
    const val ACTION_WAKE_ALARM = "com.pantech.stonemanager.ACTION_WAKE_ALARM"
    private const val REQUEST_CODE_WAKE = 1001

    fun canScheduleExactAlarms(context: Context): Boolean {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }

    /**
     * v2.1.0 sunrise ramp choices: 5 / 10 / 15 minutes (300 / 600 / 900 s).
     * Values saved by v2.0.x (a fade in seconds) map onto the closest ramp, defaulting to 10 min.
     */
    fun rampSecondsFor(seconds: Int): Int = when {
        seconds >= 750 -> 900
        seconds >= 450 -> 600
        seconds >= 240 -> 300
        else -> 600
    }

    fun leadMinutesFor(seconds: Int): Int = rampSecondsFor(seconds) / 60

    /**
     * [hour] and [minute] are the user's wake time. With [leadMinutes] the alarm fires that many
     * minutes earlier, so the STONE sunrise ramp reaches full warmth exactly at the wake time.
     */
    fun scheduleWakeAlarm(context: Context, hour: Int, minute: Int, leadMinutes: Int = 0): Long {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return 0L
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (leadMinutes > 0) add(Calendar.MINUTE, -leadMinutes)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        val triggerAt = cal.timeInMillis
        val receiverIntent = Intent(context, StoneAlarmReceiver::class.java).apply {
            action = ACTION_WAKE_ALARM
        }
        val alarmIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_WAKE,
            receiverIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_WAKE + 1,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (canScheduleExactAlarms(context)) {
            val info = AlarmManager.AlarmClockInfo(triggerAt, showIntent)
            am.setAlarmClock(info, alarmIntent)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, alarmIntent)
        }
        return triggerAt
    }

    fun cancelWakeAlarm(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val receiverIntent = Intent(context, StoneAlarmReceiver::class.java).apply {
            action = ACTION_WAKE_ALARM
        }
        val alarmIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_WAKE,
            receiverIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(alarmIntent)
    }
}
