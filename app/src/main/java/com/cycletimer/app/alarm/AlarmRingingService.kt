package com.cycletimer.app.alarm

import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.ContextCompat
import com.cycletimer.app.data.TimelineStore
import com.cycletimer.app.widget.WidgetUpdater

class AlarmRingingService : Service() {
    companion object {
        const val ACTION_START_OR_UPDATE = "com.cycletimer.app.action.START_OR_UPDATE_RINGING"
        const val ACTION_DISMISS_EVENT = "com.cycletimer.app.action.DISMISS_EVENT"
        const val ACTION_DISMISS_ALL = "com.cycletimer.app.action.DISMISS_ALL"
        const val EXTRA_EVENT_ID = "extra_event_id"

        fun startOrUpdate(context: Context) {
            val intent = Intent(context, AlarmRingingService::class.java).apply {
                action = ACTION_START_OR_UPDATE
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun dismissEvent(context: Context, eventId: String) {
            val intent = Intent(context, AlarmRingingService::class.java).apply {
                action = ACTION_DISMISS_EVENT
                putExtra(EXTRA_EVENT_ID, eventId)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun dismissAll(context: Context) {
            val intent = Intent(context, AlarmRingingService::class.java).apply {
                action = ACTION_DISMISS_ALL
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var isAlerting = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        TimelineStore.init(this)
        NotificationHelper.ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISMISS_ALL -> {
                promoteToForeground(emptyList())
                TimelineStore.mutate(this) { state ->
                    state.copy(activeRingingQueue = emptyList())
                }
                stopAndFinish()
                return START_NOT_STICKY
            }

            ACTION_DISMISS_EVENT -> {
                val eventId = intent.getStringExtra(EXTRA_EVENT_ID)
                val remaining = TimelineStore.update(this) { state ->
                    val nextQueue = state.activeRingingQueue.filterNot { it.eventId == eventId }
                    state.copy(activeRingingQueue = nextQueue) to nextQueue
                }
                if (remaining.isEmpty()) {
                    promoteToForeground(emptyList())
                    stopAndFinish()
                } else {
                    promoteToForeground(remaining)
                    WidgetUpdater.refreshAll(this)
                }
                return START_STICKY
            }

            else -> {
                val queue = TimelineStore.getState(this).activeRingingQueue
                if (queue.isEmpty()) {
                    promoteToForeground(emptyList())
                    stopAndFinish()
                    return START_NOT_STICKY
                }
                promoteToForeground(queue)
                if (!isAlerting) {
                    startAlarmAudio()
                    startVibration()
                    isAlerting = true
                }
                launchRingingScreenIfPossible()
                WidgetUpdater.refreshAll(this)
                return START_STICKY
            }
        }
    }

    private fun promoteToForeground(queue: List<com.cycletimer.app.data.RingingEvent>) {
        val notification = NotificationHelper.buildRingingNotification(this, queue)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NotificationHelper.RINGING_NOTIFICATION_ID,
                notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NotificationHelper.RINGING_NOTIFICATION_ID, notification)
        }
    }

    private fun startAlarmAudio() {
        try {
            val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: return

            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@AlarmRingingService, alarmUri)
                isLooping = true
                prepare()
                start()
            }
            mediaPlayer = player
        } catch (_: Exception) {
            // Keep vibration & UI alive even if device has no playable alarm tone
        }
    }

    private fun startVibration() {
        try {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            vibrator = vib
            if (vib.hasVibrator()) {
                val pattern = longArrayOf(0L, 650L, 350L, 650L, 600L)
                vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
            }
        } catch (_: Exception) {
            // Ignore if vibration unsupported
        }
    }

    private fun launchRingingScreenIfPossible() {
        try {
            val uiIntent = Intent(this, AlarmRingingActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            startActivity(uiIntent)
        } catch (_: Exception) {
            // On Android 10+ background restrictions, full-screen intent notification handles lock screen wake
        }
    }

    private fun stopAlertHardware() {
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
        vibrator = null
        isAlerting = false
    }

    private fun stopAndFinish() {
        stopAlertHardware()
        stopForeground(STOP_FOREGROUND_REMOVE)
        WidgetUpdater.refreshAll(this)
        stopSelf()
    }

    override fun onDestroy() {
        stopAlertHardware()
        super.onDestroy()
    }
}
