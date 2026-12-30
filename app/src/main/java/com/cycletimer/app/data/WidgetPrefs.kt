package com.cycletimer.app.data

import android.content.Context

/**
 * Stores bound timelineId (not list index) for both 2x2 and 4x2 widgets,
 * preventing out-of-bounds or mismatched display when timelines are deleted/reordered.
 */
object WidgetPrefs {
    private const val PREFS_NAME = "cycle_timer_widget_prefs"
    private const val KEY_SMALL_PREFIX = "small_timeline_id_"
    private const val KEY_MEDIUM_PREFIX = "medium_timeline_id_"

    fun getSmallTimelineId(context: Context, appWidgetId: Int): String? {
        return prefs(context).getString("$KEY_SMALL_PREFIX$appWidgetId", null)
    }

    fun setSmallTimelineId(context: Context, appWidgetId: Int, timelineId: String?) {
        prefs(context).edit().apply {
            if (timelineId.isNullOrBlank()) remove("$KEY_SMALL_PREFIX$appWidgetId")
            else putString("$KEY_SMALL_PREFIX$appWidgetId", timelineId)
        }.apply()
    }

    fun getMediumTimelineId(context: Context, appWidgetId: Int): String? {
        return prefs(context).getString("$KEY_MEDIUM_PREFIX$appWidgetId", null)
    }

    fun setMediumTimelineId(context: Context, appWidgetId: Int, timelineId: String?) {
        prefs(context).edit().apply {
            if (timelineId.isNullOrBlank()) remove("$KEY_MEDIUM_PREFIX$appWidgetId")
            else putString("$KEY_MEDIUM_PREFIX$appWidgetId", timelineId)
        }.apply()
    }

    fun removeSmallWidget(context: Context, appWidgetId: Int) {
        prefs(context).edit().remove("$KEY_SMALL_PREFIX$appWidgetId").apply()
    }

    fun removeMediumWidget(context: Context, appWidgetId: Int) {
        prefs(context).edit().remove("$KEY_MEDIUM_PREFIX$appWidgetId").apply()
    }

    fun resolveTimeline(timelines: List<TimelineItem>, preferredId: String?): Pair<TimelineItem?, Int> {
        if (timelines.isEmpty()) return null to -1
        val idx = timelines.indexOfFirst { it.id == preferredId }
        return if (idx >= 0) timelines[idx] to idx else timelines.first() to 0
    }

    fun cycleMediumTimeline(
        context: Context,
        appWidgetId: Int,
        timelines: List<TimelineItem>,
        step: Int
    ): TimelineItem? {
        if (timelines.isEmpty()) {
            setMediumTimelineId(context, appWidgetId, null)
            return null
        }
        val currentId = getMediumTimelineId(context, appWidgetId)
        val (_, currentIdx) = resolveTimeline(timelines, currentId)
        val size = timelines.size
        val nextIdx = ((currentIdx + step) % size + size) % size
        val next = timelines[nextIdx]
        setMediumTimelineId(context, appWidgetId, next.id)
        return next
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
