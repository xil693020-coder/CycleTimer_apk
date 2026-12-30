package com.cycletimer.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cycletimer.app.data.TimelineItem
import com.cycletimer.app.data.TimelineStatus
import com.cycletimer.app.domain.TimeFormatters
import com.cycletimer.app.domain.TimelineEngine
import com.cycletimer.app.ui.components.PauseModeDialog
import com.cycletimer.app.ui.components.ResumeChoiceDialog
import com.cycletimer.app.ui.components.StatusBadge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    timelines: List<TimelineItem>,
    nowMillis: Long,
    snackbarHostState: SnackbarHostState,
    onOpenDetail: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCreate: () -> Unit,
    onStart: (String) -> Unit,
    onPauseAlarmOnly: (String) -> Unit,
    onPauseEntire: (String) -> Unit,
    onResumeAlarmOnly: (String) -> Unit,
    onResumeContinue: (String) -> Unit,
    onResumeRestart: (String) -> Unit
) {
    var pauseTarget by remember { mutableStateOf<TimelineItem?>(null) }
    var resumeTarget by remember { mutableStateOf<TimelineItem?>(null) }

    pauseTarget?.let { target ->
        PauseModeDialog(
            timelineName = target.name,
            onDismiss = { pauseTarget = null },
            onPauseAlarmOnly = { onPauseAlarmOnly(target.id) },
            onPauseEntireTimeline = { onPauseEntire(target.id) }
        )
    }

    resumeTarget?.let { target ->
        ResumeChoiceDialog(
            timelineName = target.name,
            onDismiss = { resumeTarget = null },
            onContinue = { onResumeContinue(target.id) },
            onRestart = { onResumeRestart(target.id) }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("CycleTimer", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = "设置")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onOpenCreate) {
                Icon(Icons.Rounded.Add, contentDescription = "新建时间轴")
            }
        }
    ) { innerPadding ->
        if (timelines.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.Alarm,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "还没有时间轴",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "点击右下角「+」创建你的第一个自定义周期时间轴",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(timelines, key = { it.id }) { item ->
                    TimelineCard(
                        item = item,
                        nowMillis = nowMillis,
                        onClick = { onOpenDetail(item.id) },
                        onPrimaryAction = {
                            when (item.runtime.status) {
                                TimelineStatus.IDLE -> onStart(item.id)
                                TimelineStatus.RUNNING -> pauseTarget = item
                                TimelineStatus.ALARM_PAUSED -> onResumeAlarmOnly(item.id)
                                TimelineStatus.TIMELINE_PAUSED -> resumeTarget = item
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelineCard(
    item: TimelineItem,
    nowMillis: Long,
    onClick: () -> Unit,
    onPrimaryAction: () -> Unit
) {
    val status = item.runtime.status
    val progress = TimelineEngine.computeProgress(item, nowMillis)
    val nextAlarm = TimelineEngine.findNextUpcomingNode(item, nowMillis)
    val preCheckCandidate = TimelineEngine.findPreCheckInCandidate(item, nowMillis)

    val (badgeBg, badgeFg) = when (status) {
        TimelineStatus.RUNNING -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        TimelineStatus.TIMELINE_PAUSED -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        TimelineStatus.ALARM_PAUSED -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        TimelineStatus.IDLE -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        StatusBadge(
                            text = status.label,
                            containerColor = badgeBg,
                            contentColor = badgeFg
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "周期 ${TimeFormatters.formatDuration(item.template.cycleDurationMinutes)} · ${item.template.nodes.size} 个节点",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (item.autoLoop) {
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Rounded.Loop,
                                contentDescription = "自动循环",
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                FilledTonalIconButton(onClick = onPrimaryAction) {
                    val icon = when (status) {
                        TimelineStatus.RUNNING -> Icons.Rounded.Pause
                        TimelineStatus.ALARM_PAUSED -> Icons.Rounded.NotificationsOff
                        else -> Icons.Rounded.PlayArrow
                    }
                    val desc = when (status) {
                        TimelineStatus.RUNNING -> "暂停"
                        TimelineStatus.ALARM_PAUSED -> "恢复响铃"
                        else -> "开始或恢复"
                    }
                    Icon(icon, contentDescription = desc)
                }
            }

            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val subtitle = when (status) {
                    TimelineStatus.IDLE -> "点击右侧按钮立即从 00:00 启动"
                    TimelineStatus.TIMELINE_PAUSED -> "时间轴已冻结，点击恢复可选择继续或重开"
                    TimelineStatus.ALARM_PAUSED -> {
                        val endStr = item.runtime.roundEndAtMillis?.let {
                            TimeFormatters.formatRelativeClock(it, nowMillis)
                        } ?: "--:--"
                        "响铃暂停中 · 本轮结束 $endStr"
                    }
                    TimelineStatus.RUNNING -> {
                        if (nextAlarm != null) {
                            "下次响铃 ${TimeFormatters.formatRelativeClock(nextAlarm.triggerAtMillis, nowMillis)} · ${nextAlarm.note}"
                        } else {
                            val endStr = item.runtime.roundEndAtMillis?.let {
                                TimeFormatters.formatRelativeClock(it, nowMillis)
                            } ?: "--:--"
                            "无待响节点 · 本轮结束 $endStr"
                        }
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (preCheckCandidate != null) {
                    Spacer(Modifier.width(8.dp))
                    StatusBadge(
                        text = "可提前打卡",
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    }
}
