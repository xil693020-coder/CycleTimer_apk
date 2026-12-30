package com.cycletimer.app.domain

import android.content.Context
import com.cycletimer.app.alarm.AlarmScheduler
import com.cycletimer.app.alarm.NotificationHelper
import com.cycletimer.app.data.DynamicEditContext
import com.cycletimer.app.data.NodeDraft
import com.cycletimer.app.data.RemainingEditScope
import com.cycletimer.app.data.SplitMode
import com.cycletimer.app.data.TimelineItem
import com.cycletimer.app.data.TimelineStore
import com.cycletimer.app.widget.WidgetUpdater

/**
 * Coordinates state persistence, AlarmManager rescheduling, notification cleanup,
 * and AppWidget broadcast refreshes in one atomic place.
 */
object TimelineCoordinator {

    /** Returns true if exact alarm permission was missing and inexact fallback was used. */
    fun createTimeline(
        context: Context,
        name: String,
        autoLoop: Boolean,
        cycleDurationMinutes: Int,
        splitMode: SplitMode,
        fixedIntervalMinutes: Int,
        customNodes: List<NodeDraft>
    ) {
        TimelineStore.mutate(context) { state ->
            TimelineEngine.createTimeline(
                state = state,
                name = name,
                autoLoop = autoLoop,
                cycleDurationMinutes = cycleDurationMinutes,
                splitMode = splitMode,
                fixedIntervalMinutes = fixedIntervalMinutes,
                customNodes = customNodes
            )
        }
        WidgetUpdater.refreshAll(context)
    }

    fun updateTimelineMetaAndTemplate(
        context: Context,
        timelineId: String,
        name: String,
        autoLoop: Boolean,
        cycleDurationMinutes: Int,
        splitMode: SplitMode,
        fixedIntervalMinutes: Int,
        customNodes: List<NodeDraft>
    ): Boolean {
        val now = System.currentTimeMillis()
        val updated = TimelineStore.update(context) { state ->
            val existing = state.timelines.find { it.id == timelineId } ?: return@update state to null
            val newNodes = TimelineEngine.buildTemplateNodes(
                cycleDurationMinutes, splitMode, fixedIntervalMinutes, customNodes
            )
            val nextTemplate = existing.template.copy(
                cycleDurationMinutes = cycleDurationMinutes,
                splitMode = splitMode,
                fixedIntervalMinutes = fixedIntervalMinutes.coerceAtLeast(1),
                nodes = newNodes
            )
            val nextItem = existing.copy(
                name = name.trim().ifEmpty { existing.name },
                autoLoop = autoLoop,
                template = nextTemplate
            )
            state.copy(
                timelines = state.timelines.map { if (it.id == timelineId) nextItem else it }
            ) to nextItem
        } ?: return false

        val fallback = rescheduleAndSaveRefs(context, updated, now)
        WidgetUpdater.refreshAll(context)
        return fallback
    }

    fun deleteTimeline(context: Context, timelineId: String) {
        val removed = TimelineStore.update(context) { state ->
            val target = state.timelines.find { it.id == timelineId }
            state.copy(
                timelines = state.timelines.filterNot { it.id == timelineId },
                activeRingingQueue = state.activeRingingQueue.filterNot { it.timelineId == timelineId }
            ) to target
        }
        removed?.let {
            AlarmScheduler.cancelAlarmsForTimeline(context, it)
            it.runtime.activeNodes.forEach { n -> NotificationHelper.cancelPreNotify(context, n.nodeId) }
        }
        WidgetUpdater.refreshAll(context)
    }

    fun toggleAutoLoop(context: Context, timelineId: String, autoLoop: Boolean) {
        TimelineStore.mutate(context) { state ->
            state.copy(
                timelines = state.timelines.map {
                    if (it.id == timelineId) it.copy(autoLoop = autoLoop) else it
                }
            )
        }
        WidgetUpdater.refreshAll(context)
    }

    fun startTimeline(context: Context, timelineId: String): Boolean {
        val now = System.currentTimeMillis()
        val updated = TimelineStore.update(context) { state ->
            val old = state.timelines.find { it.id == timelineId } ?: return@update state to null
            AlarmScheduler.cancelAlarmsForTimeline(context, old)
            val started = TimelineEngine.startNewRound(old, now)
            state.copy(
                timelines = state.timelines.map { if (it.id == timelineId) started else it }
            ) to started
        } ?: return false
        val fallback = rescheduleAndSaveRefs(context, updated, now)
        WidgetUpdater.refreshAll(context)
        return fallback
    }

    fun pauseAlarmsOnly(context: Context, timelineId: String) {
        val now = System.currentTimeMillis()
        val updated = TimelineStore.update(context) { state ->
            val old = state.timelines.find { it.id == timelineId } ?: return@update state to null
            AlarmScheduler.cancelAlarmsForTimeline(context, old)
            val paused = TimelineEngine.pauseAlarmsOnly(old, now)
            state.copy(
                timelines = state.timelines.map { if (it.id == timelineId) paused else it }
            ) to paused
        } ?: return
        rescheduleAndSaveRefs(context, updated, now)
        WidgetUpdater.refreshAll(context)
    }

    fun resumeAlarmsOnly(context: Context, timelineId: String): Boolean {
        val now = System.currentTimeMillis()
        val updated = TimelineStore.update(context) { state ->
            val old = state.timelines.find { it.id == timelineId } ?: return@update state to null
            AlarmScheduler.cancelAlarmsForTimeline(context, old)
            val resumed = TimelineEngine.resumeAlarmsOnly(old, now)
            state.copy(
                timelines = state.timelines.map { if (it.id == timelineId) resumed else it }
            ) to resumed
        } ?: return false
        val fallback = rescheduleAndSaveRefs(context, updated, now)
        WidgetUpdater.refreshAll(context)
        return fallback
    }

    fun pauseEntireTimeline(context: Context, timelineId: String) {
        val now = System.currentTimeMillis()
        val old = TimelineStore.update(context) { state ->
            val existing = state.timelines.find { it.id == timelineId } ?: return@update state to null
            val paused = TimelineEngine.pauseEntireTimeline(existing, now)
            state.copy(
                timelines = state.timelines.map {
                    if (it.id == timelineId) paused.copy(runtime = paused.runtime.copy(scheduledAlarmRefs = emptyList()))
                    else it
                }
            ) to existing
        }
        old?.let { AlarmScheduler.cancelAlarmsForTimeline(context, it) }
        WidgetUpdater.refreshAll(context)
    }

    fun resumeContinue(context: Context, timelineId: String): Boolean {
        val now = System.currentTimeMillis()
        val updated = TimelineStore.update(context) { state ->
            val old = state.timelines.find { it.id == timelineId } ?: return@update state to null
            val resumed = TimelineEngine.resumeContinue(old, now)
            state.copy(
                timelines = state.timelines.map { if (it.id == timelineId) resumed else it }
            ) to resumed
        } ?: return false
        val fallback = rescheduleAndSaveRefs(context, updated, now)
        WidgetUpdater.refreshAll(context)
        return fallback
    }

    fun resumeRestart(context: Context, timelineId: String): Boolean {
        return startTimeline(context, timelineId)
    }

    fun stopTimeline(context: Context, timelineId: String) {
        val old = TimelineStore.update(context) { state ->
            val existing = state.timelines.find { it.id == timelineId } ?: return@update state to null
            val stopped = TimelineEngine.stopTimeline(existing)
            state.copy(
                timelines = state.timelines.map { if (it.id == timelineId) stopped else it }
            ) to existing
        }
        old?.let {
            AlarmScheduler.cancelAlarmsForTimeline(context, it)
            it.runtime.activeNodes.forEach { n -> NotificationHelper.cancelPreNotify(context, n.nodeId) }
        }
        WidgetUpdater.refreshAll(context)
    }

    fun preCheckIn(context: Context, timelineId: String, nodeId: String): Boolean {
        val now = System.currentTimeMillis()
        val updated = TimelineStore.update(context) { state ->
            val old = state.timelines.find { it.id == timelineId } ?: return@update state to null
            AlarmScheduler.cancelAlarmsForTimeline(context, old)
            val checked = TimelineEngine.markPreCheckedIn(old, nodeId, now)
            state.copy(
                timelines = state.timelines.map { if (it.id == timelineId) checked else it }
            ) to checked
        } ?: return false
        NotificationHelper.cancelPreNotify(context, nodeId)
        val fallback = rescheduleAndSaveRefs(context, updated, now)
        WidgetUpdater.refreshAll(context)
        return fallback
    }

    fun applyDynamicRemainingNodes(
        context: Context,
        timelineId: String,
        editContext: DynamicEditContext,
        drafts: List<NodeDraft>,
        scope: RemainingEditScope
    ): Boolean {
        val now = System.currentTimeMillis()
        val updated = TimelineStore.update(context) { state ->
            val old = state.timelines.find { it.id == timelineId } ?: return@update state to null
            AlarmScheduler.cancelAlarmsForTimeline(context, old)
            val modified = TimelineEngine.applyDynamicRemainingNodes(old, editContext, drafts, scope)
            state.copy(
                timelines = state.timelines.map { if (it.id == timelineId) modified else it }
            ) to modified
        } ?: return false
        val fallback = rescheduleAndSaveRefs(context, updated, now)
        WidgetUpdater.refreshAll(context)
        return fallback
    }

    fun setCycleEndPromptEnabled(context: Context, enabled: Boolean) {
        TimelineStore.mutate(context) { state ->
            state.copy(settings = state.settings.copy(cycleEndPromptEnabled = enabled))
        }
    }

    fun reconcileAll(context: Context) {
        val now = System.currentTimeMillis()
        var changed = false
        TimelineStore.mutate(context) { state ->
            val nextTimelines = state.timelines.map { t ->
                val settled = TimelineEngine.reconcileSettledPreCheckIns(t, now)
                if (settled !== t) changed = true
                settled
            }
            if (changed) state.copy(timelines = nextTimelines) else state
        }
        if (changed) WidgetUpdater.refreshAll(context)
    }

    private fun rescheduleAndSaveRefs(
        context: Context,
        timeline: TimelineItem,
        nowMillis: Long
    ): Boolean {
        val result = AlarmScheduler.rescheduleTimeline(context, timeline, nowMillis)
        TimelineStore.mutate(context) { state ->
            state.copy(
                timelines = state.timelines.map {
                    if (it.id == timeline.id) {
                        it.copy(runtime = it.runtime.copy(scheduledAlarmRefs = result.refs))
                    } else it
                }
            )
        }
        return result.usedInexactFallback
    }
}
