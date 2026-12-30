package com.cycletimer.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.cycletimer.app.R
import com.cycletimer.app.data.TimelineItem
import com.cycletimer.app.data.TimelineStatus
import com.cycletimer.app.domain.TimeFormatters
import com.cycletimer.app.domain.TimelineEngine

object WidgetUpdater {
    const val ACTION_REFRESH_WIDGETS = "com.cycletimer.app.action.REFRESH_WIDGETS"

    fun refreshAll(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)

        val smallIds = manager.getAppWidgetIds(ComponentName(appContext, SmallWidgetProvider::class.java))
        if (smallIds.isNotEmpty()) {
            SmallWidgetProvider.updateWidgets(appContext, manager, smallIds)
            appContext.sendBroadcast(Intent(appContext, SmallWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_WIDGETS
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, smallIds)
            })
        }

        val mediumIds = manager.getAppWidgetIds(ComponentName(appContext, MediumWidgetProvider::class.java))
        if (mediumIds.isNotEmpty()) {
            MediumWidgetProvider.updateWidgets(appContext, manager, mediumIds)
            appContext.sendBroadcast(Intent(appContext, MediumWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_WIDGETS
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, mediumIds)
            })
        }
    }

    data class BadgeStyle(
        val text: String,
        val bgRes: Int,
        val fgColor: Int
    )

    fun badgeForStatus(context: Context, status: TimelineStatus): BadgeStyle {
        return when (status) {
            TimelineStatus.RUNNING -> BadgeStyle(
                text = "运行中",
                bgRes = R.drawable.widget_badge_running,
                fgColor = ContextCompat.getColor(context, R.color.widget_badge_running_fg)
            )
            TimelineStatus.TIMELINE_PAUSED -> BadgeStyle(
                text = "暂停中",
                bgRes = R.drawable.widget_badge_paused,
                fgColor = ContextCompat.getColor(context, R.color.widget_badge_paused_fg)
            )
            TimelineStatus.ALARM_PAUSED -> BadgeStyle(
                text = "闹钟暂停",
                bgRes = R.drawable.widget_badge_alarm_paused,
                fgColor = ContextCompat.getColor(context, R.color.widget_badge_alarm_paused_fg)
            )
            TimelineStatus.IDLE -> BadgeStyle(
                text = "未开始",
                bgRes = R.drawable.widget_badge_idle,
                fgColor = ContextCompat.getColor(context, R.color.widget_badge_idle_fg)
            )
        }
    }

    data class WidgetTimeSummary(
        val nextLabel: String,
        val nextTimeText: String,
        val detailText: String
    )

    fun buildSummary(timeline: TimelineItem, nowMillis: Long = System.currentTimeMillis()): WidgetTimeSummary {
        return when (timeline.runtime.status) {
            TimelineStatus.IDLE -> WidgetTimeSummary(
                nextLabel = "周期长度",
                nextTimeText = TimeFormatters.formatDuration(timeline.template.cycleDurationMinutes),
                detailText = if (timeline.autoLoop) "点击进入开始 · 自动循环" else "点击进入开始 · 单轮"
            )
            TimelineStatus.TIMELINE_PAUSED -> {
                val next = TimelineEngine.findNextPendingNodeIncludingPreChecked(timeline, nowMillis)
                WidgetTimeSummary(
                    nextLabel = "已冻结",
                    nextTimeText = "暂停中",
                    detailText = if (next != null) "恢复后顺延 · ${next.note}" else "点击选择继续或重开"
                )
            }
            TimelineStatus.ALARM_PAUSED -> {
                val end = timeline.runtime.roundEndAtMillis
                WidgetTimeSummary(
                    nextLabel = "本轮结束",
                    nextTimeText = end?.let { TimeFormatters.formatRelativeClock(it, nowMillis) } ?: "--:--",
                    detailText = "计时中，期间闹钟静音"
                )
            }
            TimelineStatus.RUNNING -> {
                val nextAlarm = TimelineEngine.findNextUpcomingNode(timeline, nowMillis)
                if (nextAlarm != null) {
                    WidgetTimeSummary(
                        nextLabel = "下次响铃",
                        nextTimeText = TimeFormatters.formatRelativeClock(nextAlarm.triggerAtMillis, nowMillis),
                        detailText = nextAlarm.note
                    )
                } else {
                    val end = timeline.runtime.roundEndAtMillis
                    WidgetTimeSummary(
                        nextLabel = "本轮结束",
                        nextTimeText = end?.let { TimeFormatters.formatRelativeClock(it, nowMillis) } ?: "--:--",
                        detailText = if (timeline.autoLoop) "尾段运行中 · 将自动循环" else "本轮即将完成"
                    )
                }
            }
        }
    }
}
