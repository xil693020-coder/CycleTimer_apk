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

class SmallWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        updateWidgets(context, appWidgetManager, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == WidgetUpdater.ACTION_REFRESH_WIDGETS) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS) ?: return
            updateWidgets(context, manager, ids)
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { WidgetPrefs.removeSmallWidget(context, it) }
    }

    companion object {
        fun updateWidgets(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
            val state = TimelineStore.getState(context)
            val now = System.currentTimeMillis()
            appWidgetIds.forEach { widgetId ->
                val views = RemoteViews(context.packageName, R.layout.widget_small)
                val preferredId = WidgetPrefs.getSmallTimelineId(context, widgetId)
                val (timeline, _) = WidgetPrefs.resolveTimeline(state.timelines, preferredId)

                val configIntent = Intent(context, SmallWidgetConfigActivity::class.java).apply {
                    data = android.net.Uri.parse("cycletimer://widget/small/$widgetId/config")
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val configPi = PendingIntent.getActivity(
                    context,
                    30_000 + widgetId,
                    configIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.small_btn_config, configPi)

                if (timeline == null) {
                    views.setTextViewText(R.id.small_timeline_name, context.getString(R.string.widget_empty_title))
                    views.setTextViewText(R.id.small_status_badge, "未配置")
                    views.setInt(R.id.small_status_badge, "setBackgroundResource", R.drawable.widget_badge_idle)
                    views.setTextColor(
                        R.id.small_status_badge,
                        androidx.core.content.ContextCompat.getColor(context, R.color.widget_badge_idle_fg)
                    )
                    views.setTextViewText(R.id.small_next_label, "提示")
                    views.setTextViewText(R.id.small_next_time, "点击新建")

                    val openIntent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    val openPi = PendingIntent.getActivity(
                        context,
                        31_000 + widgetId,
                        openIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(R.id.widget_small_root, openPi)
                } else {
                    val badge = WidgetUpdater.badgeForStatus(context, timeline.runtime.status)
                    val summary = WidgetUpdater.buildSummary(timeline, now)

                    views.setTextViewText(R.id.small_timeline_name, timeline.name)
                    views.setTextViewText(R.id.small_status_badge, badge.text)
                    views.setInt(R.id.small_status_badge, "setBackgroundResource", badge.bgRes)
                    views.setTextColor(R.id.small_status_badge, badge.fgColor)
                    views.setTextViewText(R.id.small_next_label, summary.nextLabel)
                    views.setTextViewText(R.id.small_next_time, summary.nextTimeText)

                    val openIntent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                        data = android.net.Uri.parse("cycletimer://widget/small/$widgetId/${timeline.id}")
                        putExtra(NotificationHelper.EXTRA_OPEN_TIMELINE_ID, timeline.id)
                    }
                    val openPi = PendingIntent.getActivity(
                        context,
                        31_000 + widgetId,
                        openIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(R.id.widget_small_root, openPi)
                }

                manager.updateAppWidget(widgetId, views)
            }
        }
    }
}
