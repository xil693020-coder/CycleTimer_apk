package com.cycletimer.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.cycletimer.app.data.TimelineStatus
import com.cycletimer.app.data.TimelineStore
import com.cycletimer.app.domain.TimelineEngine
import com.cycletimer.app.widget.WidgetUpdater

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_TIMEZONE_CHANGED
        ) {
            return
        }

        val now = System.currentTimeMillis()
        val state = TimelineStore.getState(context)
        var currentState = state
        var anyNewRinging = false

        currentState.timelines.forEach { timeline ->
            when (timeline.runtime.status) {
                TimelineStatus.RUNNING, TimelineStatus.ALARM_PAUSED -> {
                    val settled = TimelineEngine.reconcileSettledPreCheckIns(timeline, now)
                    val endAt = settled.runtime.roundEndAtMillis
                    if (endAt != null && now >= endAt) {
                        val res = TimelineEngine.handleCycleEnd(
                            currentState.copy(
                                timelines = currentState.timelines.map {
                                    if (it.id == settled.id) settled else it
                                }
                            ),
                            settled.id,
                            now
                        )
                        currentState = res.updatedState
                        if (res.newRingingEvents.isNotEmpty()) anyNewRinging = true
                        if (res.shouldSendCycleEndPrompt) {
                            NotificationHelper.sendCycleEndPrompt(context, settled.id, res.endedTimelineName)
                        }
                    } else {
                        currentState = currentState.copy(
                            timelines = currentState.timelines.map {
                                if (it.id == settled.id) settled else it
                            }
                        )
                    }
                }
                else -> Unit
            }
        }

        val updatedTimelines = currentState.timelines.map { timeline ->
            val scheduleRes = AlarmScheduler.rescheduleTimeline(context, timeline, now)
            timeline.copy(runtime = timeline.runtime.copy(scheduledAlarmRefs = scheduleRes.refs))
        }

        val finalState = currentState.copy(timelines = updatedTimelines)
        TimelineStore.mutate(context) { finalState }

        if (anyNewRinging || finalState.activeRingingQueue.isNotEmpty()) {
            AlarmRingingService.startOrUpdate(context)
        }
        WidgetUpdater.refreshAll(context)
    }
}
