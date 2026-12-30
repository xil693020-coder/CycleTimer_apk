package com.cycletimer.app.domain

import com.cycletimer.app.data.ActiveNode
import com.cycletimer.app.data.AppState
import com.cycletimer.app.data.DynamicEditContext
import com.cycletimer.app.data.NodeDraft
import com.cycletimer.app.data.NodeStatus
import com.cycletimer.app.data.RemainingEditScope
import com.cycletimer.app.data.RingingEvent
import com.cycletimer.app.data.SplitMode
import com.cycletimer.app.data.TemplateNode
import com.cycletimer.app.data.TimelineItem
import com.cycletimer.app.data.TimelineRuntime
import com.cycletimer.app.data.TimelineStatus
import com.cycletimer.app.data.TimelineTemplate
import java.util.UUID

object TimelineEngine {
    const val MINUTE_MS = 60_000L
    const val PRE_NOTIFY_LEAD_MS = 10L * MINUTE_MS

    fun buildTemplateNodes(
        cycleDurationMinutes: Int,
        splitMode: SplitMode,
        fixedIntervalMinutes: Int,
        customNodes: List<NodeDraft>
    ): List<TemplateNode> {
        val safeCycle = cycleDurationMinutes.coerceAtLeast(1)
        return when (splitMode) {
            SplitMode.FIXED_INTERVAL -> {
                val interval = fixedIntervalMinutes.coerceAtLeast(1).coerceAtMost(safeCycle)
                val result = mutableListOf<TemplateNode>()
                var remaining = safeCycle
                var idx = 1
                while (remaining > 0) {
                    val seg = minOf(interval, remaining)
                    result.add(
                        TemplateNode(
                            durationMinutes = seg,
                            note = "节点 $idx"
                        )
                    )
                    remaining -= seg
                    idx++
                }
                result
            }

            SplitMode.CUSTOM_SEGMENTS -> {
                customNodes
                    .filter { it.durationMinutes > 0 }
                    .mapIndexed { index, draft ->
                        TemplateNode(
                            id = draft.id,
                            durationMinutes = draft.durationMinutes,
                            note = draft.note.trim().ifEmpty { "节点 ${index + 1}" }
                        )
                    }
            }
        }
    }

    fun validateTemplate(
        cycleDurationMinutes: Int,
        splitMode: SplitMode,
        fixedIntervalMinutes: Int,
        customNodes: List<NodeDraft>
    ): String? {
        if (cycleDurationMinutes <= 0) return "周期总时长必须大于 0 分钟"
        return when (splitMode) {
            SplitMode.FIXED_INTERVAL -> {
                when {
                    fixedIntervalMinutes <= 0 -> "固定间隔必须大于 0 分钟"
                    fixedIntervalMinutes > cycleDurationMinutes -> "固定间隔不能大于周期总时长"
                    else -> null
                }
            }

            SplitMode.CUSTOM_SEGMENTS -> {
                val valid = customNodes.filter { it.durationMinutes > 0 }
                when {
                    valid.isEmpty() -> "请至少添加一个有效的时间节点"
                    valid.sumOf { it.durationMinutes } > cycleDurationMinutes -> {
                        "自定义节点总时长（${TimeFormatters.formatDuration(valid.sumOf { it.durationMinutes })}）不能超过周期总时长（${TimeFormatters.formatDuration(cycleDurationMinutes)}）"
                    }
                    else -> null
                }
            }
        }
    }

    fun createTimeline(
        state: AppState,
        name: String,
        autoLoop: Boolean,
        cycleDurationMinutes: Int,
        splitMode: SplitMode,
        fixedIntervalMinutes: Int,
        customNodes: List<NodeDraft>
    ): AppState {
        val nodes = buildTemplateNodes(cycleDurationMinutes, splitMode, fixedIntervalMinutes, customNodes)
        val template = TimelineTemplate(
            cycleDurationMinutes = cycleDurationMinutes,
            splitMode = splitMode,
            fixedIntervalMinutes = fixedIntervalMinutes.coerceAtLeast(1),
            nodes = nodes
        )
        val newItem = TimelineItem(
            stableIntId = state.nextTimelineIntId,
            name = name.trim().ifEmpty { "时间轴 ${state.nextTimelineIntId}" },
            autoLoop = autoLoop,
            template = template
        )
        return state.copy(
            nextTimelineIntId = state.nextTimelineIntId + 1,
            timelines = state.timelines + newItem
        )
    }

    fun startNewRound(
        timeline: TimelineItem,
        startAtMillis: Long,
        nextRoundNumber: Int = (timeline.runtime.roundNumber + 1).coerceAtLeast(1),
        keepAlarmPaused: Boolean = false
    ): TimelineItem {
        val nodes = mutableListOf<ActiveNode>()
        var cursor = startAtMillis
        timeline.template.nodes.forEachIndexed { index, tpl ->
            cursor += tpl.durationMinutes * MINUTE_MS
            nodes.add(
                ActiveNode(
                    nodeId = UUID.randomUUID().toString(),
                    slotIndex = index,
                    durationMinutes = tpl.durationMinutes,
                    note = tpl.note,
                    triggerAtMillis = cursor,
                    status = NodeStatus.PENDING
                )
            )
        }
        val roundEnd = startAtMillis + timeline.template.cycleDurationMinutes * MINUTE_MS
        val runtime = TimelineRuntime(
            status = if (keepAlarmPaused) TimelineStatus.ALARM_PAUSED else TimelineStatus.RUNNING,
            roundNumber = nextRoundNumber,
            roundStartAtMillis = startAtMillis,
            roundEndAtMillis = roundEnd,
            pausedAtMillis = null,
            alarmPausedAtMillis = if (keepAlarmPaused) startAtMillis else null,
            totalPausedMillis = 0L,
            activeNodes = nodes,
            scheduledAlarmRefs = emptyList()
        )
        return timeline.copy(runtime = runtime)
    }

    fun pauseAlarmsOnly(timeline: TimelineItem, nowMillis: Long): TimelineItem {
        if (timeline.runtime.status != TimelineStatus.RUNNING) return timeline
        return timeline.copy(
            runtime = timeline.runtime.copy(
                status = TimelineStatus.ALARM_PAUSED,
                alarmPausedAtMillis = nowMillis
            )
        )
    }

    fun resumeAlarmsOnly(timeline: TimelineItem, nowMillis: Long): TimelineItem {
        if (timeline.runtime.status != TimelineStatus.ALARM_PAUSED) return timeline
        val updatedNodes = timeline.runtime.activeNodes.map { node ->
            if (node.status == NodeStatus.PENDING && node.triggerAtMillis <= nowMillis) {
                // Do not retroactively ring missed nodes during alarm pause
                if (node.preCheckedIn) node.copy(status = NodeStatus.COMPLETED)
                else node.copy(status = NodeStatus.SKIPPED)
            } else node
        }
        return timeline.copy(
            runtime = timeline.runtime.copy(
                status = TimelineStatus.RUNNING,
                alarmPausedAtMillis = null,
                activeNodes = updatedNodes
            )
        )
    }

    fun pauseEntireTimeline(timeline: TimelineItem, nowMillis: Long): TimelineItem {
        val currentStatus = timeline.runtime.status
        if (currentStatus != TimelineStatus.RUNNING && currentStatus != TimelineStatus.ALARM_PAUSED) {
            return timeline
        }
        return timeline.copy(
            runtime = timeline.runtime.copy(
                status = TimelineStatus.TIMELINE_PAUSED,
                pausedAtMillis = nowMillis,
                alarmPausedAtMillis = null
            )
        )
    }

    fun resumeContinue(timeline: TimelineItem, nowMillis: Long): TimelineItem {
        val runtime = timeline.runtime
        if (runtime.status != TimelineStatus.TIMELINE_PAUSED) return timeline
        val pausedAt = runtime.pausedAtMillis ?: return startNewRound(timeline, nowMillis)
        val delta = (nowMillis - pausedAt).coerceAtLeast(0L)
        val shiftedNodes = runtime.activeNodes.map { node ->
            if (node.status == NodeStatus.PENDING) {
                node.copy(triggerAtMillis = node.triggerAtMillis + delta)
            } else node
        }
        return timeline.copy(
            runtime = runtime.copy(
                status = TimelineStatus.RUNNING,
                roundStartAtMillis = runtime.roundStartAtMillis?.plus(delta),
                roundEndAtMillis = runtime.roundEndAtMillis?.plus(delta),
                pausedAtMillis = null,
                alarmPausedAtMillis = null,
                totalPausedMillis = runtime.totalPausedMillis + delta,
                activeNodes = shiftedNodes
            )
        )
    }

    fun resumeRestart(timeline: TimelineItem, nowMillis: Long): TimelineItem {
        return startNewRound(timeline, nowMillis)
    }

    fun stopTimeline(timeline: TimelineItem): TimelineItem {
        return timeline.copy(
            runtime = TimelineRuntime(
                status = TimelineStatus.IDLE,
                roundNumber = timeline.runtime.roundNumber
            )
        )
    }

    /**
     * Returns the PENDING node currently inside the 10-minute pre-check-in window, if any.
     */
    fun findPreCheckInCandidate(timeline: TimelineItem, nowMillis: Long): ActiveNode? {
        if (timeline.runtime.status != TimelineStatus.RUNNING) return null
        return timeline.runtime.activeNodes
            .filter {
                it.status == NodeStatus.PENDING &&
                    !it.preCheckedIn &&
                    !it.alarmTriggered &&
                    it.triggerAtMillis > nowMillis &&
                    (it.triggerAtMillis - nowMillis) <= PRE_NOTIFY_LEAD_MS
            }
            .minByOrNull { it.triggerAtMillis }
    }

    fun markPreCheckedIn(timeline: TimelineItem, nodeId: String, nowMillis: Long): TimelineItem {
        val updatedNodes = timeline.runtime.activeNodes.map { node ->
            if (node.nodeId == nodeId && node.status == NodeStatus.PENDING) {
                node.copy(
                    preCheckedIn = true,
                    preCheckedInAtMillis = nowMillis
                )
            } else node
        }
        return timeline.copy(runtime = timeline.runtime.copy(activeNodes = updatedNodes))
    }

    fun computeDynamicEditContext(timeline: TimelineItem, nowMillis: Long): DynamicEditContext? {
        val runtime = timeline.runtime
        val start = runtime.roundStartAtMillis ?: return null
        val end = runtime.roundEndAtMillis ?: return null
        if (runtime.status == TimelineStatus.IDLE) return null

        val fixed = runtime.activeNodes.filter { it.status != NodeStatus.PENDING }
        val pending = runtime.activeNodes.filter { it.status == NodeStatus.PENDING }
        val anchorMillis = fixed.maxByOrNull { it.triggerAtMillis }?.triggerAtMillis ?: start
        val refNow = if (runtime.status == TimelineStatus.TIMELINE_PAUSED) {
            runtime.pausedAtMillis ?: nowMillis
        } else nowMillis
        val remainingBudgetMinutes = ((end - anchorMillis) / MINUTE_MS).toInt().coerceAtLeast(0)

        return DynamicEditContext(
            anchorMillis = anchorMillis,
            referenceNowMillis = refNow,
            remainingBudgetMinutes = remainingBudgetMinutes,
            fixedCompletedNodes = fixed,
            editablePendingNodes = pending,
            hasPriorCompletedNode = fixed.isNotEmpty()
        )
    }

    fun validateDynamicRemainingNodes(
        context: DynamicEditContext,
        drafts: List<NodeDraft>
    ): String? {
        val valid = drafts.filter { it.durationMinutes > 0 }
        if (valid.isEmpty()) return "请至少保留 1 个剩余节点"
        val total = valid.sumOf { it.durationMinutes }
        if (total > context.remainingBudgetMinutes) {
            return "剩余节点总时长（${TimeFormatters.formatDuration(total)}）超出可分配总时长（${TimeFormatters.formatDuration(context.remainingBudgetMinutes)}）"
        }
        val firstTrigger = context.anchorMillis + valid.first().durationMinutes * MINUTE_MS
        if (firstTrigger <= context.referenceNowMillis) {
            return "修改后的首个剩余节点触发时刻（${TimeFormatters.formatRelativeClock(firstTrigger, context.referenceNowMillis)}）已早于当前时间，请增大第一段时长"
        }
        return null
    }

    fun applyDynamicRemainingNodes(
        timeline: TimelineItem,
        context: DynamicEditContext,
        drafts: List<NodeDraft>,
        scope: RemainingEditScope
    ): TimelineItem {
        val validDrafts = drafts.filter { it.durationMinutes > 0 }
        val startIndex = context.fixedCompletedNodes.size
        var cursor = context.anchorMillis

        val newPendingNodes = validDrafts.mapIndexed { idx, draft ->
            cursor += draft.durationMinutes * MINUTE_MS
            ActiveNode(
                nodeId = UUID.randomUUID().toString(),
                slotIndex = startIndex + idx,
                durationMinutes = draft.durationMinutes,
                note = draft.note.trim().ifEmpty { "节点 ${startIndex + idx + 1}" },
                triggerAtMillis = cursor,
                status = NodeStatus.PENDING
            )
        }

        val mergedActiveNodes = context.fixedCompletedNodes + newPendingNodes
        val newTemplate = if (scope == RemainingEditScope.UPDATE_TEMPLATE) {
            val tplNodes = mergedActiveNodes.map {
                TemplateNode(
                    durationMinutes = it.durationMinutes,
                    note = it.note
                )
            }
            timeline.template.copy(
                splitMode = SplitMode.CUSTOM_SEGMENTS,
                nodes = tplNodes
            )
        } else {
            timeline.template
        }

        return timeline.copy(
            template = newTemplate,
            runtime = timeline.runtime.copy(activeNodes = mergedActiveNodes)
        )
    }

    /**
     * Ensures pre-checked-in nodes past their scheduled time are cleanly settled as COMPLETED.
     */
    fun reconcileSettledPreCheckIns(timeline: TimelineItem, nowMillis: Long): TimelineItem {
        if (timeline.runtime.status != TimelineStatus.RUNNING &&
            timeline.runtime.status != TimelineStatus.ALARM_PAUSED
        ) {
            return timeline
        }
        var changed = false
        val updatedNodes = timeline.runtime.activeNodes.map { node ->
            if (node.status == NodeStatus.PENDING &&
                node.preCheckedIn &&
                node.triggerAtMillis <= nowMillis
            ) {
                changed = true
                node.copy(status = NodeStatus.COMPLETED)
            } else node
        }
        return if (changed) {
            timeline.copy(runtime = timeline.runtime.copy(activeNodes = updatedNodes))
        } else timeline
    }

    fun findNextUpcomingNode(timeline: TimelineItem, nowMillis: Long): ActiveNode? {
        val refNow = if (timeline.runtime.status == TimelineStatus.TIMELINE_PAUSED) {
            timeline.runtime.pausedAtMillis ?: nowMillis
        } else nowMillis
        return timeline.runtime.activeNodes
            .filter { it.status == NodeStatus.PENDING && !it.preCheckedIn && it.triggerAtMillis > refNow }
            .minByOrNull { it.triggerAtMillis }
    }

    fun findNextPendingNodeIncludingPreChecked(timeline: TimelineItem, nowMillis: Long): ActiveNode? {
        val refNow = if (timeline.runtime.status == TimelineStatus.TIMELINE_PAUSED) {
            timeline.runtime.pausedAtMillis ?: nowMillis
        } else nowMillis
        return timeline.runtime.activeNodes
            .filter { it.status == NodeStatus.PENDING && it.triggerAtMillis > refNow }
            .minByOrNull { it.triggerAtMillis }
    }

    fun computeProgress(timeline: TimelineItem, nowMillis: Long): Float {
        val start = timeline.runtime.roundStartAtMillis ?: return 0f
        val end = timeline.runtime.roundEndAtMillis ?: return 0f
        if (end <= start) return 0f
        val refNow = when (timeline.runtime.status) {
            TimelineStatus.IDLE -> return 0f
            TimelineStatus.TIMELINE_PAUSED -> timeline.runtime.pausedAtMillis ?: nowMillis
            TimelineStatus.RUNNING, TimelineStatus.ALARM_PAUSED -> nowMillis
        }
        return ((refNow - start).toFloat() / (end - start).toFloat()).coerceIn(0f, 1f)
    }

    fun buildRingingEvent(timeline: TimelineItem, node: ActiveNode): RingingEvent {
        val round = timeline.runtime.roundNumber
        val dedupKey = "${timeline.id}#$round#${node.nodeId}"
        return RingingEvent(
            dedupKey = dedupKey,
            timelineId = timeline.id,
            timelineName = timeline.name,
            roundNumber = round,
            nodeId = node.nodeId,
            nodeNote = node.note,
            triggeredAtMillis = node.triggerAtMillis
        )
    }

    fun enqueueRingingEvents(
        existing: List<RingingEvent>,
        incoming: List<RingingEvent>
    ): List<RingingEvent> {
        if (incoming.isEmpty()) return existing
        val keys = existing.map { it.dedupKey }.toMutableSet()
        val merged = existing.toMutableList()
        incoming.forEach { event ->
            if (keys.add(event.dedupKey)) {
                merged.add(event)
            }
        }
        return merged
    }

    /**
     * Handles CYCLE_END safely:
     * Before switching to the next round (or IDLE), inspects whether any PENDING node
     * with triggerAtMillis <= roundEndAtMillis was not pre-checked-in and not yet triggered.
     * If the timeline is RUNNING, those due nodes are pushed into activeRingingQueue so
     * auto-loop NEVER swallows the last node alarm.
     */
    data class CycleEndResult(
        val updatedState: AppState,
        val newRingingEvents: List<RingingEvent>,
        val shouldSendCycleEndPrompt: Boolean,
        val endedTimelineName: String
    )

    fun handleCycleEnd(state: AppState, timelineId: String, nowMillis: Long): CycleEndResult {
        val target = state.timelines.find { it.id == timelineId }
            ?: return CycleEndResult(state, emptyList(), false, "")
        val runtime = target.runtime
        if (runtime.status != TimelineStatus.RUNNING && runtime.status != TimelineStatus.ALARM_PAUSED) {
            return CycleEndResult(state, emptyList(), false, target.name)
        }
        val roundEnd = runtime.roundEndAtMillis ?: nowMillis

        val dueRingingEvents = mutableListOf<RingingEvent>()
        val settledNodes = runtime.activeNodes.map { node ->
            if (node.status == NodeStatus.PENDING && node.triggerAtMillis <= roundEnd) {
                if (!node.preCheckedIn && !node.alarmTriggered && runtime.status == TimelineStatus.RUNNING) {
                    dueRingingEvents.add(buildRingingEvent(target, node))
                    node.copy(alarmTriggered = true, status = NodeStatus.COMPLETED)
                } else if (node.preCheckedIn) {
                    node.copy(status = NodeStatus.COMPLETED)
                } else {
                    node.copy(status = NodeStatus.SKIPPED)
                }
            } else node
        }

        val updatedTimeline = if (target.autoLoop) {
            val keepAlarmPaused = runtime.status == TimelineStatus.ALARM_PAUSED
            // Seamless rollover starting from roundEnd (unless clock jumped far ahead)
            val cycleMs = target.template.cycleDurationMinutes * MINUTE_MS
            var nextStart = roundEnd
            var nextRound = runtime.roundNumber + 1
            if (nowMillis - roundEnd > cycleMs) {
                val skippedCycles = (nowMillis - roundEnd) / cycleMs
                nextStart += skippedCycles * cycleMs
                nextRound += skippedCycles.toInt()
            }
            startNewRound(
                timeline = target.copy(runtime = runtime.copy(activeNodes = settledNodes)),
                startAtMillis = nextStart,
                nextRoundNumber = nextRound,
                keepAlarmPaused = keepAlarmPaused
            )
        } else {
            target.copy(
                runtime = TimelineRuntime(
                    status = TimelineStatus.IDLE,
                    roundNumber = runtime.roundNumber,
                    roundStartAtMillis = runtime.roundStartAtMillis,
                    roundEndAtMillis = roundEnd,
                    activeNodes = settledNodes,
                    scheduledAlarmRefs = emptyList()
                )
            )
        }

        val updatedTimelines = state.timelines.map { if (it.id == target.id) updatedTimeline else it }
        val updatedQueue = enqueueRingingEvents(state.activeRingingQueue, dueRingingEvents)
        val anyOtherRunning = updatedTimelines.any {
            it.id != target.id &&
                (it.runtime.status == TimelineStatus.RUNNING || it.runtime.status == TimelineStatus.ALARM_PAUSED)
        }
        val shouldPrompt = !target.autoLoop && state.settings.cycleEndPromptEnabled && !anyOtherRunning

        return CycleEndResult(
            updatedState = state.copy(
                timelines = updatedTimelines,
                activeRingingQueue = updatedQueue
            ),
            newRingingEvents = dueRingingEvents,
            shouldSendCycleEndPrompt = shouldPrompt,
            endedTimelineName = target.name
        )
    }
}
