package com.cycletimer.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.cycletimer.app.data.AlarmEventType
import com.cycletimer.app.data.ScheduledAlarmRef
import com.cycletimer.app.data.TimelineItem
import com.cycletimer.app.data.TimelineStatus
import com.cycletimer.app.domain.TimelineEngine

object AlarmScheduler {
    const val ACTION_ALARM_EVENT = "com.cycletimer.app.action.ALARM_EVENT"
    const val EXTRA_TIMELINE_ID = "extra_timeline_id"
    const val EXTRA_NODE_ID = "extra_node_id"
    const val EXTRA_EVENT_TYPE = "extra_event_type"
    const val EXTRA_ROUND_NUMBER = "extra_round_number"
    const val EXTRA_EXPECTED_TRIGGER_AT = "extra_expected_trigger_at"

    fun canScheduleExact(context: Context): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun cancelAlarmsForTimeline(context: Context, timeline: TimelineItem) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        timeline.runtime.scheduledAlarmRefs.forEach { ref ->
            val intent = Intent(context, AlarmReceiver::class.java).apply {
                action = ACTION_ALARM_EVENT
                data = Uri.parse(ref.uriKey)
            }
            val pending = PendingIntent.getBroadcast(
                context,
                ref.requestCode,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pending != null) {
                alarmManager.cancel(pending)
                pending.cancel()
            }
        }
    }

    /**
     * Schedules all future alarms for a timeline and returns the new ScheduledAlarmRef list
     * plus whether exact alarm permission was missing (so UI can show a non-crashing warning).
     */
    data class ScheduleResult(
        val refs: List<ScheduledAlarmRef>,
        val usedInexactFallback: Boolean
    )

    fun rescheduleTimeline(
        context: Context,
        timeline: TimelineItem,
        nowMillis: Long = System.currentTimeMillis()
    ): ScheduleResult {
        cancelAlarmsForTimeline(context, timeline)

        val runtime = timeline.runtime
        if (runtime.status != TimelineStatus.RUNNING && runtime.status != TimelineStatus.ALARM_PAUSED) {
            return ScheduleResult(emptyList(), false)
        }

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val exactAllowed = canScheduleExact(context)
        var usedFallback = false
        val refs = mutableListOf<ScheduledAlarmRef>()

        fun register(
            eventType: AlarmEventType,
            nodeId: String,
            slotIndex: Int,
            triggerAtMillis: Long,
            useAlarmClockWhenExact: Boolean
        ) {
            if (triggerAtMillis <= nowMillis) return
            val uriKey = "cycletimer://alarm/${timeline.id}/${runtime.roundNumber}/$nodeId/${eventType.name}"
            val requestCode = buildRequestCode(timeline.stableIntId, slotIndex, eventType)
            val intent = Intent(context, AlarmReceiver::class.java).apply {
                action = ACTION_ALARM_EVENT
                data = Uri.parse(uriKey)
                putExtra(EXTRA_TIMELINE_ID, timeline.id)
                putExtra(EXTRA_NODE_ID, nodeId)
                putExtra(EXTRA_EVENT_TYPE, eventType.name)
                putExtra(EXTRA_ROUND_NUMBER, runtime.roundNumber)
                putExtra(EXTRA_EXPECTED_TRIGGER_AT, triggerAtMillis)
            }
            val pi = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val fellBack = scheduleSafely(context, alarmManager, triggerAtMillis, pi, exactAllowed, useAlarmClockWhenExact)
            if (fellBack) usedFallback = true
            refs.add(
                ScheduledAlarmRef(
                    requestCode = requestCode,
                    uriKey = uriKey,
                    eventType = eventType,
                    triggerAtMillis = triggerAtMillis
                )
            )
        }

        if (runtime.status == TimelineStatus.RUNNING) {
            runtime.activeNodes.forEach { node ->
                if (node.status != com.cycletimer.app.data.NodeStatus.PENDING) return@forEach
                if (node.triggerAtMillis <= nowMillis) return@forEach

                if (node.preCheckedIn) {
                    // Pre-checked-in: cancel formal alarm, silently settle node at original time
                    register(
                        eventType = AlarmEventType.NODE_SETTLE,
                        nodeId = node.nodeId,
                        slotIndex = node.slotIndex,
                        triggerAtMillis = node.triggerAtMillis,
                        useAlarmClockWhenExact = false
                    )
                } else {
                    val preNotifyAt = node.triggerAtMillis - TimelineEngine.PRE_NOTIFY_LEAD_MS
                    if (!node.preNotifySent && preNotifyAt > nowMillis) {
                        register(
                            eventType = AlarmEventType.PRE_NOTIFY,
                            nodeId = node.nodeId,
                            slotIndex = node.slotIndex,
                            triggerAtMillis = preNotifyAt,
                            useAlarmClockWhenExact = false
                        )
                    }
                    if (!node.alarmTriggered) {
                        register(
                            eventType = AlarmEventType.FORMAL_ALARM,
                            nodeId = node.nodeId,
                            slotIndex = node.slotIndex,
                            triggerAtMillis = node.triggerAtMillis,
                            useAlarmClockWhenExact = true
                        )
                    }
                }
            }
        }

        // CYCLE_END is kept even during ALARM_PAUSED so auto-loop / end state progresses normally
        runtime.roundEndAtMillis?.let { endAt ->
            if (endAt > nowMillis) {
                register(
                    eventType = AlarmEventType.CYCLE_END,
                    nodeId = "cycle_end",
                    slotIndex = 999,
                    triggerAtMillis = endAt,
                    useAlarmClockWhenExact = false
                )
            }
        }

        return ScheduleResult(refs, usedFallback)
    }

    private fun scheduleSafely(
        context: Context,
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent,
        exactAllowed: Boolean,
        useAlarmClockWhenExact: Boolean
    ): Boolean {
        if (exactAllowed) {
            try {
                if (useAlarmClockWhenExact) {
                    val showIntent = Intent(context, com.cycletimer.app.MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    val showPi = PendingIntent.getActivity(
                        context,
                        0,
                        showIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    alarmManager.setAlarmClock(
                        AlarmManager.AlarmClockInfo(triggerAtMillis, showPi),
                        pendingIntent
                    )
                } else {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent
                    )
                }
                return false
            } catch (_: SecurityException) {
                // Fall through to inexact alarm fallback instead of crashing
            }
        }
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pendingIntent
        )
        return true
    }

    private fun buildRequestCode(stableIntId: Int, slotIndex: Int, eventType: AlarmEventType): Int {
        val safeSlot = slotIndex.coerceIn(0, 999)
        val raw = stableIntId * 10_000 + safeSlot * 10 + eventType.code
        return raw and 0x7FFFFFFF
    }
}
