package com.pantech.stonemanager.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.pantech.stonemanager.MainActivity
import com.pantech.stonemanager.R
import com.pantech.stonemanager.StoneApplication
import com.pantech.stonemanager.StoneManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class StoneService : Service() {

    companion object {
        const val ACTION_SYNC_NOTIFICATION = "com.pantech.stonemanager.SYNC_NOTIFICATION"
        const val ACTION_STOP_FOREGROUND_IF_IDLE = "com.pantech.stonemanager.STOP_IF_IDLE"
        const val ACTION_START_ALARM = "com.pantech.stonemanager.START_ALARM"
        const val ACTION_STOP_ALARM = "com.pantech.stonemanager.STOP_ALARM"

        private const val CHANNEL_STATUS = "stone_status_channel"
        private const val CHANNEL_ALARM = "stone_alarm_channel"
        private const val NOTIFICATION_ID_STATUS = 4001
        private const val NOTIFICATION_ID_ALARM = 4002
    }

    private val stoneManager: StoneManager
        get() = (application as StoneApplication).stoneManager

    private var alarmPlayer: MediaPlayer? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var alarmRingJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_ALARM -> {
                // v2.1.0: the alarm fires at (wake time − ramp). The service goes foreground now and
                // runs the sunrise ramp; once the ramp has finished (the wake time) the chosen alarm
                // ringtone starts.
                promoteToForeground(NOTIFICATION_ID_ALARM, buildAlarmNotification(ringing = false), isAlarm = true)
                stoneManager.triggerAlarmSequence()
                alarmRingJob?.cancel()
                alarmRingJob = serviceScope.launch {
                    val rampSeconds = stoneManager.state.value.alarmFadeSeconds.coerceIn(15, 900)
                    delay(rampSeconds * 1000L)
                    if (stoneManager.state.value.isAlarmRinging) {
                        promoteToForeground(NOTIFICATION_ID_ALARM, buildAlarmNotification(ringing = true), isAlarm = true)
                        startAlarmAudio()
                    }
                }
            }
            ACTION_STOP_ALARM -> {
                alarmRingJob?.cancel()
                alarmRingJob = null
                stoneManager.clearAlarmRingingState()
                stopAlarmAudio()
                stopIfIdle()
            }
            ACTION_SYNC_NOTIFICATION -> {
                promoteToForeground(NOTIFICATION_ID_STATUS, buildStatusNotification(), isAlarm = false)
            }
            ACTION_STOP_FOREGROUND_IF_IDLE -> {
                stopIfIdle()
            }
        }
        return START_NOT_STICKY
    }

    private fun promoteToForeground(id: Int, notification: Notification, isAlarm: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val type = if (isAlarm) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            }
            startForeground(id, notification, type)
        } else {
            startForeground(id, notification)
        }
    }

    private fun stopIfIdle() {
        val state = stoneManager.state.value
        if (!state.sleepTimer.isActive && !state.isAlarmRinging) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        } else {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIFICATION_ID_STATUS, buildStatusNotification())
        }
    }

    private fun startAlarmAudio() {
        stopAlarmAudio()
        val uriString = stoneManager.state.value.alarmRingtoneUri
        val uri: Uri = if (uriString.isNotBlank()) {
            Uri.parse(uriString)
        } else {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        }
        try {
            alarmPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@StoneService, uri)
                isLooping = true
                setVolume(0.75f, 0.75f)
                prepare()
                start()
            }
        } catch (_: Exception) {
        }
    }

    private fun stopAlarmAudio() {
        try {
            alarmPlayer?.stop()
            alarmPlayer?.release()
        } catch (_: Exception) {
        }
        alarmPlayer = null
    }

    private fun buildStatusNotification(): Notification {
        val s = stoneManager.state.value
        val parts = buildList {
            if (s.sleepTimer.isActive) {
                val min = s.sleepTimer.remainingSeconds / 60
                val sec = s.sleepTimer.remainingSeconds % 60
                add("취침 타이머 %02d:%02d".format(min, sec))
            }
        }
        val text = if (parts.isEmpty()) "SKY STONE 제어 대기" else parts.joinToString(" · ")
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_STATUS)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(s.deviceName)
            .setContentText(text)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun buildAlarmNotification(ringing: Boolean): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, StoneService::class.java).apply { action = ACTION_STOP_ALARM },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ALARM)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("STONE 기상 알람")
            .setContentText(
                if (ringing) "기상 알람이 울리고 있습니다" else "무드등이 서서히 밝아지고 있습니다"
            )
            .setContentIntent(openAppIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .addAction(0, "알람 끄기", stopIntent)
            .build()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_STATUS,
                    getString(R.string.channel_connection_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.channel_connection_desc)
                }
            )
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ALARM,
                    getString(R.string.channel_alarm_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = getString(R.string.channel_alarm_desc)
                    enableVibration(true)
                }
            )
        }
    }

    override fun onDestroy() {
        alarmRingJob?.cancel()
        serviceScope.cancel()
        stopAlarmAudio()
        super.onDestroy()
    }
}
