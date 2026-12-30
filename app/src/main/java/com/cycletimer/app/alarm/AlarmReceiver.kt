package com.cycletimer.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.cycletimer.app.data.AlarmEventType
import com.cycletimer.app.data.NodeStatus
import com.cycletimer.app.data.TimelineStatus
import com.cycletimer.app.data.TimelineStore
import com.cycletimer.app.domain.TimelineEngine
import com.cycletimer.app.widget.WidgetUpdater

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AlarmScheduler.ACTION_ALARM_EVENT) return

        val timelineId = intent.getStringExtra(AlarmScheduler.EXTRA_TIMELINE_ID) ?: return
        val nodeId = intent.getStringExtra(AlarmScheduler.EXTRA_NODE_ID) ?: return
        val eventTypeName = intent.getStringExtra(AlarmScheduler.EXTRA_EVENT_TYPE) ?: return
        val roundNumber = intent.getIntExtra(AlarmScheduler.EXTRA_ROUND_NUMBER, -1)
        val eventType = runCatching { AlarmEventType.valueOf(eventTypeName) }.getOrNull() ?: return

        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CycleTimer:AlarmReceiver")
        wakeLock.acquire(10_000L)

        try {
            val now = System.currentTimeMillis()
            when (eventType) {
                AlarmEventType.PRE_NOTIFY -> handlePreNotify(context, timelineId, roundNumber, nodeId)
                AlarmEventType.FORMAL_ALARM -> handleFormalAlarm(context, timelineId, roundNumber, nodeId)
                AlarmEventType.NODE_SETTLE -> handleNodeSettle(context, timelineId, roundNumber, nodeId)
                AlarmEventType.CYCLE_END -> handleCycleEnd(context, timelineId, roundNumber, now)
            }
        } finally {
            if (wakeLock.isHeld) wakeLock.release()
        }
    }

    private fun handlePreNotify(context: Context, timelineId: String, roundNumber: Int, nodeId: String) {
        data class NotifyPayload(val name: String, val note: String, val triggerAt: Long)
        val payload = TimelineStore.update(context) { state ->
            val timeline = state.timelines.find { it.id == timelineId } ?: return@update state to null
            if (timeline.runtime.status != TimelineStatus.RUNNING ||
                timeline.runtime.roundNumber != roundNumber
            ) {
                return@update state to null
            }
            val node = timeline.runtime.activeNodes.find { it.nodeId == nodeId } ?: return@update state to null
            if (node.status != NodeStatus.PENDING || node.preCheckedIn || node.preNotifySent) {
                return@update state to null
            }
            val updatedTimeline = timeline.copy(
                runtime = timeline.runtime.copy(
                    activeNodes = timeline.runtime.activeNodes.map {
                        if (it.nodeId == nodeId) it.copy(preNotifySent = true) else it
                    }
                )
            )
            val nextState = state.copy(
                timelines = state.timelines.map { if (it.id == timelineId) updatedTimeline else it }
            )
            nextState to NotifyPayload(timeline.name, node.note, node.triggerAtMillis)
        }

        if (payload != null) {
            NotificationHelper.sendPreNotify(
                context = context,
                timelineId = timelineId,
                timelineName = payload.name,
                nodeId = nodeId,
                nodeNote = payload.note,
                triggerAtMillis = payload.triggerAt
            )
        }
    }

    private fun handleFormalAlarm(context: Context, timelineId: String, roundNumber: Int, nodeId: String) {
        val shouldStartService = TimelineStore.update(context) { state ->
            val timeline = state.timelines.find { it.id == timelineId } ?: return@update state to false
            if (timeline.runtime.status != TimelineStatus.RUNNING ||
                timeline.runtime.roundNumber != roundNumber
            ) {
                return@update state to false
            }
            val node = timeline.runtime.activeNodes.find { it.nodeId == nodeId } ?: return@update state to false
            if (node.status != NodeStatus.PENDING || node.preCheckedIn || node.alarmTriggered) {
                return@update state to false
            }

            val event = TimelineEngine.buildRingingEvent(timeline, node)
            val updatedTimeline = timeline.copy(
                runtime = timeline.runtime.copy(
                    activeNodes = timeline.runtime.activeNodes.map {
                        if (it.nodeId == nodeId) {
                            it.copy(alarmTriggered = true, status = NodeStatus.COMPLETED)
                        } else it
                    }
                )
            )
            val nextState = state.copy(
                timelines = state.timelines.map { if (it.id == timelineId) updatedTimeline else it },
                activeRingingQueue = TimelineEngine.enqueueRingingEvents(
                    state.activeRingingQueue,
                    listOf(event)
                )
            )
            nextState to true
        }

        NotificationHelper.cancelPreNotify(context, nodeId)
        if (shouldStartService) {
            AlarmRingingService.startOrUpdate(context)
        }
        WidgetUpdater.refreshAll(context)
    }

    private fun handleNodeSettle(context: Context, timelineId: String, roundNumber: Int, nodeId: String) {
        TimelineStore.mutate(context) { state ->
            val timeline = state.timelines.find { it.id == timelineId } ?: return@mutate state
            if (timeline.runtime.roundNumber != roundNumber) return@mutate state
            val updatedTimeline = timeline.copy(
                runtime = timeline.runtime.copy(
                    activeNodes = timeline.runtime.activeNodes.map {
                        if (it.nodeId == nodeId && it.status == NodeStatus.PENDING) {
                            it.copy(status = NodeStatus.COMPLETED)
                        } else it
                    }
                )
            )
            state.copy(
                timelines = state.timelines.map { if (it.id == timelineId) updatedTimeline else it }
            )
        }
        WidgetUpdater.refreshAll(context)
    }

    private fun handleCycleEnd(context: Context, timelineId: String, roundNumber: Int, nowMillis: Long) {
        val result = TimelineStore.update(context) { state ->
            val current = state.timelines.find { it.id == timelineId } ?: return@update state to null
            if (current.runtime.roundNumber != roundNumber) return@update state to null
            val cycleEndResult = TimelineEngine.handleCycleEnd(state, timelineId, nowMillis)
            cycleEndResult.updatedState to cycleEndResult
        } ?: return

        // Reschedule new round alarms if auto-loop restarted it
        val updatedTimeline = result.updatedState.timelines.find { it.id == timelineId }
        if (updatedTimeline != null) {
            val scheduleResult = AlarmScheduler.rescheduleTimeline(context, updatedTimeline, nowMillis)
            TimelineStore.mutate(context) { state ->
                state.copy(
                    timelines = state.timelines.map {
                        if (it.id == timelineId) {
                            it.copy(runtime = it.runtime.copy(scheduledAlarmRefs = scheduleResult.refs))
                        } else it
                    }
                )
            }
        }

        if (result.newRingingEvents.isNotEmpty()) {
            AlarmRingingService.startOrUpdate(context)
        }
        if (result.shouldSendCycleEndPrompt) {
            NotificationHelper.sendCycleEndPrompt(context, timelineId, result.endedTimelineName)
        }
        WidgetUpdater.refreshAll(context)
    }
}
