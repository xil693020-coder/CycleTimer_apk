package com.cycletimer.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.cycletimer.app.MainActivity
import com.cycletimer.app.R
import com.cycletimer.app.alarm.NotificationHelper
import com.cycletimer.app.data.TimelineStore
import com.cycletimer.app.data.WidgetPrefs

class MediumWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        updateWidgets(context, appWidgetManager, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val manager = AppWidgetManager.getInstance(context)
        when (intent.action) {
            WidgetUpdater.ACTION_REFRESH_WIDGETS -> {
                val ids = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS) ?: return
                updateWidgets(context, manager, ids)
            }
            ACTION_PREV -> {
                val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    val timelines = TimelineStore.getState(context).timelines
                    WidgetPrefs.cycleMediumTimeline(context, widgetId, timelines, -1)
                    updateWidgets(context, manager, intArrayOf(widgetId))
                }
            }
            ACTION_NEXT -> {
                val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    val timelines = TimelineStore.getState(context).timelines
                    WidgetPrefs.cycleMediumTimeline(context, widgetId, timelines, +1)
                    updateWidgets(context, manager, intArrayOf(widgetId))
                }
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { WidgetPrefs.removeMediumWidget(context, it) }
    }

    companion object {
        const val ACTION_PREV = "com.cycletimer.app.action.WIDGET_PREV"
        const val ACTION_NEXT = "com.cycletimer.app.action.WIDGET_NEXT"

        fun updateWidgets(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
            val state = TimelineStore.getState(context)
            val now = System.currentTimeMillis()
            val total = state.timelines.size

            appWidgetIds.forEach { widgetId ->
                val views = RemoteViews(context.packageName, R.layout.widget_medium)
                val preferredId = WidgetPrefs.getMediumTimelineId(context, widgetId)
                val (timeline, index) = WidgetPrefs.resolveTimeline(state.timelines, preferredId)

                if (timeline != null && timeline.id != preferredId) {
                    WidgetPrefs.setMediumTimelineId(context, widgetId, timeline.id)
                }

                val prevIntent = Intent(context, MediumWidgetProvider::class.java).apply {
                    action = ACTION_PREV
                    data = android.net.Uri.parse("cycletimer://widget/medium/$widgetId/prev")
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                }
                val prevPi = PendingIntent.getBroadcast(
                    context,
                    40_000 + widgetId,
                    prevIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.medium_btn_prev, prevPi)

                val nextIntent = Intent(context, MediumWidgetProvider::class.java).apply {
                    action = ACTION_NEXT
                    data = android.net.Uri.parse("cycletimer://widget/medium/$widgetId/next")
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                }
                val nextPi = PendingIntent.getBroadcast(
                    context,
                    41_000 + widgetId,
                    nextIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.medium_btn_next, nextPi)

                if (timeline == null) {
                    views.setTextViewText(R.id.medium_timeline_name, context.getString(R.string.widget_empty_title))
                    views.setTextViewText(R.id.medium_status_badge, "未配置")
                    views.setInt(R.id.medium_status_badge, "setBackgroundResource", R.drawable.widget_badge_idle)
                    views.setTextColor(
                        R.id.medium_status_badge,
                        androidx.core.content.ContextCompat.getColor(context, R.color.widget_badge_idle_fg)
                    )
                    views.setTextViewText(R.id.medium_next_time, "--:--")
                    views.setTextViewText(R.id.medium_detail_text, context.getString(R.string.widget_empty_sub))
                    views.setTextViewText(R.id.medium_meta_text, "0 / 0")

                    val openIntent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    val openPi = PendingIntent.getActivity(
                        context,
                        42_000 + widgetId,
                        openIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(R.id.medium_content_area, openPi)
                } else {
                    val badge = WidgetUpdater.badgeForStatus(context, timeline.runtime.status)
                    val summary = WidgetUpdater.buildSummary(timeline, now)

                    views.setTextViewText(R.id.medium_timeline_name, timeline.name)
                    views.setTextViewText(R.id.medium_status_badge, badge.text)
                    views.setInt(R.id.medium_status_badge, "setBackgroundResource", badge.bgRes)
                    views.setTextColor(R.id.medium_status_badge, badge.fgColor)
                    views.setTextViewText(R.id.medium_next_time, summary.nextTimeText)
                    views.setTextViewText(R.id.medium_detail_text, summary.detailText)
                    val loopText = if (timeline.autoLoop) "自动循环" else "单轮"
                    views.setTextViewText(R.id.medium_meta_text, "${index + 1} / $total · ${summary.nextLabel} · $loopText")

                    val openIntent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                        data = android.net.Uri.parse("cycletimer://widget/medium/$widgetId/${timeline.id}")
                        putExtra(NotificationHelper.EXTRA_OPEN_TIMELINE_ID, timeline.id)
                    }
                    val openPi = PendingIntent.getActivity(
                        context,
                        42_000 + widgetId,
                        openIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(R.id.medium_content_area, openPi)
                }

                manager.updateAppWidget(widgetId, views)
            }
        }
    }
}
