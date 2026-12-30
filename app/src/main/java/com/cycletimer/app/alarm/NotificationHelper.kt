package com.cycletimer.app.alarm

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.cycletimer.app.MainActivity
import com.cycletimer.app.R
import com.cycletimer.app.data.RingingEvent
import com.cycletimer.app.domain.TimeFormatters

object NotificationHelper {
    const val CHANNEL_PRE_NOTIFY = "channel_pre_notify"
    const val CHANNEL_ALARM_RINGING = "channel_alarm_ringing"
    const val CHANNEL_CYCLE_END = "channel_cycle_end"

    const val RINGING_NOTIFICATION_ID = 9001
    const val EXTRA_OPEN_TIMELINE_ID = "extra_open_timeline_id"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val preChannel = NotificationChannel(
            CHANNEL_PRE_NOTIFY,
            "节点提前提醒",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "节点响铃前 10 分钟提醒，可点击进入提前打卡"
            enableVibration(true)
        }

        val alarmChannel = NotificationChannel(
            CHANNEL_ALARM_RINGING,
            "强闹钟响铃",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "节点到达时持续响铃与全屏提醒"
            setSound(null, null) // Sound is handled by AlarmRingingService MediaPlayer
            enableVibration(false) // Vibration is handled by AlarmRingingService
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
        }

        val endChannel = NotificationChannel(
            CHANNEL_CYCLE_END,
            "周期结束询问",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "未开启自动循环的时间轴结束后询问是否开启新轴"
        }

        manager.createNotificationChannel(preChannel)
        manager.createNotificationChannel(alarmChannel)
        manager.createNotificationChannel(endChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun buildRingingNotification(context: Context, queue: List<RingingEvent>): Notification {
        ensureChannels(context)

        val fullScreenIntent = Intent(context, AlarmRingingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val fullScreenPi = PendingIntent.getActivity(
            context,
            9101,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissAllIntent = Intent(context, AlarmRingingService::class.java).apply {
            action = AlarmRingingService.ACTION_DISMISS_ALL
        }
        val dismissAllPi = PendingIntent.getForegroundService(
            context,
            9102,
            dismissAllIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (queue.isEmpty()) {
            return NotificationCompat.Builder(context, CHANNEL_ALARM_RINGING)
                .setSmallIcon(R.drawable.ic_notification_alarm)
                .setContentTitle("闹钟已停止")
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
        }
        val title = if (queue.size <= 1) {
            queue.first().timelineName
        } else {
            "${queue.size} 个时间轴正在响铃"
        }
        val body = if (queue.size <= 1) {
            queue.first().nodeNote
        } else {
            queue.joinToString("、") { "${it.timelineName}(${it.nodeNote})" }
        }

        return NotificationCompat.Builder(context, CHANNEL_ALARM_RINGING)
            .setSmallIcon(R.drawable.ic_notification_alarm)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenPi)
            .setFullScreenIntent(fullScreenPi, true)
            .addAction(
                R.drawable.ic_notification_alarm,
                if (queue.size > 1) "全部关闭" else "关闭",
                dismissAllPi
            )
            .build()
    }

    fun sendPreNotify(
        context: Context,
        timelineId: String,
        timelineName: String,
        nodeId: String,
        nodeNote: String,
        triggerAtMillis: Long
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            data = android.net.Uri.parse("cycletimer://open/pre/$timelineId/$nodeId")
            putExtra(EXTRA_OPEN_TIMELINE_ID, timelineId)
        }
        val pi = PendingIntent.getActivity(
            context,
            ("pre_$nodeId").hashCode() and 0x7FFFFFFF,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val clockStr = TimeFormatters.formatClock(triggerAtMillis)
        val notification = NotificationCompat.Builder(context, CHANNEL_PRE_NOTIFY)
            .setSmallIcon(R.drawable.ic_notification_alarm)
            .setContentTitle("$timelineName · 10 分钟后响铃")
            .setContentText("「$nodeNote」将于 $clockStr 到达，点击可提前打卡")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(preNotifyId(nodeId), notification)
        } catch (_: SecurityException) {
            // Ignore if permission revoked at runtime
        }
    }

    fun cancelPreNotify(context: Context, nodeId: String) {
        NotificationManagerCompat.from(context).cancel(preNotifyId(nodeId))
    }

    fun sendCycleEndPrompt(context: Context, timelineId: String, timelineName: String) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            data = android.net.Uri.parse("cycletimer://open/end/$timelineId")
            putExtra(EXTRA_OPEN_TIMELINE_ID, timelineId)
        }
        val pi = PendingIntent.getActivity(
            context,
            ("end_$timelineId").hashCode() and 0x7FFFFFFF,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_CYCLE_END)
            .setSmallIcon(R.drawable.ic_notification_alarm)
            .setContentTitle("时间轴「$timelineName」已结束")
            .setContentText("当前没有运行中的时间轴，点击打开 App 开启新一轮")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        try {
            NotificationManagerCompat.from(context)
                .notify(("end_$timelineId").hashCode() and 0x7FFFFFFF, notification)
        } catch (_: SecurityException) {
            // Ignore if permission revoked at runtime
        }
    }

    private fun preNotifyId(nodeId: String): Int {
        return ("pre_notif_$nodeId").hashCode() and 0x7FFFFFFF
    }
}
