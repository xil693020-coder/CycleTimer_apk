package com.cycletimer.app.data

import java.util.UUID

enum class SplitMode {
    FIXED_INTERVAL,
    CUSTOM_SEGMENTS
}

enum class TimelineStatus(val label: String) {
    IDLE("未开始"),
    RUNNING("运行中"),
    ALARM_PAUSED("闹钟暂停"),
    TIMELINE_PAUSED("已暂停")
}

enum class NodeStatus {
    PENDING,
    COMPLETED,
    SKIPPED
}

enum class AlarmEventType(val code: Int) {
    PRE_NOTIFY(1),
    FORMAL_ALARM(2),
    NODE_SETTLE(3),
    CYCLE_END(4)
}

enum class RemainingEditScope {
    THIS_ROUND_ONLY,
    UPDATE_TEMPLATE
}

data class AppState(
    val schemaVersion: Int = 1,
    val nextTimelineIntId: Int = 1,
    val settings: AppSettings = AppSettings(),
    val timelines: List<TimelineItem> = emptyList(),
    val activeRingingQueue: List<RingingEvent> = emptyList()
)

data class AppSettings(
    val cycleEndPromptEnabled: Boolean = true
)

data class TimelineItem(
    val id: String = UUID.randomUUID().toString(),
    val stableIntId: Int,
    val name: String,
    val autoLoop: Boolean = true,
    val template: TimelineTemplate,
    val runtime: TimelineRuntime = TimelineRuntime()
)

data class TimelineTemplate(
    val cycleDurationMinutes: Int,
    val splitMode: SplitMode,
    val fixedIntervalMinutes: Int,
    val nodes: List<TemplateNode>
)

data class TemplateNode(
    val id: String = UUID.randomUUID().toString(),
    val durationMinutes: Int,
    val note: String = ""
)

data class TimelineRuntime(
    val status: TimelineStatus = TimelineStatus.IDLE,
    val roundNumber: Int = 0,
    val roundStartAtMillis: Long? = null,
    val roundEndAtMillis: Long? = null,
    val pausedAtMillis: Long? = null,
    val alarmPausedAtMillis: Long? = null,
    val totalPausedMillis: Long = 0L,
    val activeNodes: List<ActiveNode> = emptyList(),
    val scheduledAlarmRefs: List<ScheduledAlarmRef> = emptyList()
)

data class ActiveNode(
    val nodeId: String = UUID.randomUUID().toString(),
    val slotIndex: Int,
    val durationMinutes: Int,
    val note: String = "",
    val triggerAtMillis: Long,
    val status: NodeStatus = NodeStatus.PENDING,
    val preCheckedIn: Boolean = false,
    val preCheckedInAtMillis: Long? = null,
    val preNotifySent: Boolean = false,
    val alarmTriggered: Boolean = false
)

data class ScheduledAlarmRef(
    val requestCode: Int,
    val uriKey: String,
    val eventType: AlarmEventType,
    val triggerAtMillis: Long
)

data class RingingEvent(
    val eventId: String = UUID.randomUUID().toString(),
    val dedupKey: String,
    val timelineId: String,
    val timelineName: String,
    val roundNumber: Int,
    val nodeId: String,
    val nodeNote: String,
    val triggeredAtMillis: Long
)

data class NodeDraft(
    val id: String = UUID.randomUUID().toString(),
    val durationMinutes: Int,
    val note: String = ""
)

data class DynamicEditContext(
    val anchorMillis: Long,
    val referenceNowMillis: Long,
    val remainingBudgetMinutes: Int,
    val fixedCompletedNodes: List<ActiveNode>,
    val editablePendingNodes: List<ActiveNode>,
    val hasPriorCompletedNode: Boolean
)
