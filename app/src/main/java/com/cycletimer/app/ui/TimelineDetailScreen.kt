package com.cycletimer.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cycletimer.app.data.ActiveNode
import com.cycletimer.app.data.DynamicEditContext
import com.cycletimer.app.data.NodeDraft
import com.cycletimer.app.data.NodeStatus
import com.cycletimer.app.data.RemainingEditScope
import com.cycletimer.app.data.TimelineItem
import com.cycletimer.app.data.TimelineStatus
import com.cycletimer.app.domain.TimeFormatters
import com.cycletimer.app.domain.TimelineEngine
import com.cycletimer.app.ui.components.DynamicRemainingNodesDialog
import com.cycletimer.app.ui.components.PauseModeDialog
import com.cycletimer.app.ui.components.ResumeChoiceDialog
import com.cycletimer.app.ui.components.StatusBadge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineDetailScreen(
    timeline: TimelineItem,
    nowMillis: Long,
    snackbarHostState: SnackbarHostState,
    autoPromptResume: Boolean,
    onResumePromptConsumed: () -> Unit,
    onBack: () -> Unit,
    onEditTemplate: () -> Unit,
    onDelete: () -> Unit,
    onToggleAutoLoop: (Boolean) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onPauseAlarmOnly: () -> Unit,
    onPauseEntire: () -> Unit,
    onResumeAlarmOnly: () -> Unit,
    onResumeContinue: () -> Unit,
    onResumeRestart: () -> Unit,
    onPreCheckIn: (String) -> Unit,
    onApplyDynamicEdit: (DynamicEditContext, List<NodeDraft>, RemainingEditScope) -> Unit
) {
    var showPauseDialog by remember { mutableStateOf(false) }
    var showResumeDialog by remember(autoPromptResume) {
        mutableStateOf(autoPromptResume && timeline.runtime.status == TimelineStatus.TIMELINE_PAUSED)
    }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var dynamicEditCtx by remember { mutableStateOf<DynamicEditContext?>(null) }

    if (showPauseDialog) {
        PauseModeDialog(
            timelineName = timeline.name,
            onDismiss = { showPauseDialog = false },
            onPauseAlarmOnly = onPauseAlarmOnly,
            onPauseEntireTimeline = onPauseEntire
        )
    }

    if (showResumeDialog) {
        ResumeChoiceDialog(
            timelineName = timeline.name,
            onDismiss = {
                showResumeDialog = false
                onResumePromptConsumed()
            },
            onContinue = {
                onResumePromptConsumed()
                onResumeContinue()
            },
            onRestart = {
                onResumePromptConsumed()
                onResumeRestart()
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("删除时间轴") },
            text = { Text("确定要删除「${timeline.name}」吗？相关闹钟都会被取消。") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("取消") }
            }
        )
    }

    dynamicEditCtx?.let { ctx ->
        DynamicRemainingNodesDialog(
            timeline = timeline,
            editContext = ctx,
            onDismiss = { dynamicEditCtx = null },
            onConfirmWithScope = { drafts, scope ->
                dynamicEditCtx = null
                onApplyDynamicEdit(ctx, drafts, scope)
            }
        )
    }

    val status = timeline.runtime.status
    val preCheckCandidate = TimelineEngine.findPreCheckInCandidate(timeline, nowMillis)
    val nextPending = TimelineEngine.findNextPendingNodeIncludingPreChecked(timeline, nowMillis)
    val progress = TimelineEngine.computeProgress(timeline, nowMillis)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(timeline.name, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = onEditTemplate) {
                        Icon(Icons.Rounded.Edit, contentDescription = "编辑模板")
                    }
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "删除")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Prominent pre-check-in banner during 10-minute window
            if (preCheckCandidate != null) {
                item(key = "pre_checkin_banner") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "提前打卡窗口已开启",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "「${preCheckCandidate.note}」将在 ${TimeFormatters.formatCountdown(preCheckCandidate.triggerAtMillis - nowMillis)} 后响铃；提前打卡将取消本次响铃，但不改变后续节点时间。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = { onPreCheckIn(preCheckCandidate.nodeId) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("提前打卡（免响铃）")
                            }
                        }
                    }
                }
            }

            // Summary & Controls card
            item(key = "summary") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusBadge(
                                text = status.label,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "总周期 ${TimeFormatters.formatDuration(timeline.template.cycleDurationMinutes)}" +
                                    if (timeline.runtime.roundNumber > 0) " · 第 ${timeline.runtime.roundNumber} 轮" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (status != TimelineStatus.IDLE && timeline.runtime.roundStartAtMillis != null && timeline.runtime.roundEndAtMillis != null) {
                            Spacer(Modifier.height(12.dp))
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "起点 ${TimeFormatters.formatRelativeClock(timeline.runtime.roundStartAtMillis, nowMillis)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "结束 ${TimeFormatters.formatRelativeClock(timeline.runtime.roundEndAtMillis, nowMillis)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            when (status) {
                                TimelineStatus.IDLE -> {
                                    Button(
                                        onClick = onStart,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("从 00:00 开始")
                                    }
                                }
                                TimelineStatus.RUNNING -> {
                                    FilledTonalButton(
                                        onClick = { showPauseDialog = true },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Pause, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("暂停")
                                    }
                                    OutlinedButton(onClick = onStop) {
                                        Icon(Icons.Rounded.Stop, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("停止")
                                    }
                                }
                                TimelineStatus.ALARM_PAUSED -> {
                                    Button(
                                        onClick = onResumeAlarmOnly,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("恢复响铃")
                                    }
                                    OutlinedButton(onClick = onPauseEntire) {
                                        Text("冻结轴")
                                    }
                                }
                                TimelineStatus.TIMELINE_PAUSED -> {
                                    Button(
                                        onClick = { showResumeDialog = true },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("开启 / 恢复")
                                    }
                                    OutlinedButton(onClick = onStop) {
                                        Text("停止")
                                    }
                                }
                            }
                        }

                        if (status != TimelineStatus.IDLE) {
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = {
                                    dynamicEditCtx = TimelineEngine.computeDynamicEditContext(timeline, nowMillis)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Tune, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("修改本轮剩余节点")
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (status == TimelineStatus.ALARM_PAUSED) {
                                    Icon(
                                        Icons.Rounded.NotificationsOff,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                    Spacer(Modifier.width(6.dp))
                                }
                                Text("自动循环", style = MaterialTheme.typography.bodyMedium)
                            }
                            Switch(checked = timeline.autoLoop, onCheckedChange = onToggleAutoLoop)
                        }
                    }
                }
            }

            item(key = "nodes_header") {
                Text(
                    text = if (status == TimelineStatus.IDLE) "模板节点预览" else "本轮时间节点",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (status == TimelineStatus.IDLE) {
                var accMinutes = 0
                itemsIndexed(timeline.template.nodes, key = { idx, n -> "${n.id}_$idx" }) { idx, node ->
                    accMinutes += node.durationMinutes
                    TemplateNodeRow(
                        note = node.note,
                        durationMinutes = node.durationMinutes,
                        offsetMinutes = accMinutes,
                        isLast = idx == timeline.template.nodes.lastIndex
                    )
                }
            } else {
                val activeNodes = timeline.runtime.activeNodes
                itemsIndexed(activeNodes, key = { _, n -> n.nodeId }) { idx, node ->
                    val isCurrent = nextPending?.nodeId == node.nodeId
                    ActiveNodeRow(
                        node = node,
                        isCurrent = isCurrent,
                        isLast = idx == activeNodes.lastIndex,
                        isFrozen = status == TimelineStatus.TIMELINE_PAUSED,
                        nowMillis = nowMillis
                    )
                }
            }
        }
    }
}

@Composable
private fun TemplateNodeRow(
    note: String,
    durationMinutes: Int,
    offsetMinutes: Int,
    isLast: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(28.dp)
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp)
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outline)
            )
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
            }
        }
        Card(
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp, bottom = 6.dp),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(note, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "分段时长 ${TimeFormatters.formatDuration(durationMinutes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "+${TimeFormatters.formatDuration(offsetMinutes)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun ActiveNodeRow(
    node: ActiveNode,
    isCurrent: Boolean,
    isLast: Boolean,
    isFrozen: Boolean,
    nowMillis: Long
) {
    val dotColor: Color
    val cardBg: Color
    val statusLabel: String
    val statusFg: Color
    when {
        node.status == NodeStatus.COMPLETED -> {
            dotColor = Color(0xFF2E7D5E)
            cardBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            statusLabel = if (node.preCheckedIn) "提前打卡已完成" else "已完成"
            statusFg = Color(0xFF2E7D5E)
        }
        node.status == NodeStatus.SKIPPED -> {
            dotColor = MaterialTheme.colorScheme.outline
            cardBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            statusLabel = "暂停期间已跳过"
            statusFg = MaterialTheme.colorScheme.onSurfaceVariant
        }
        isCurrent -> {
            dotColor = MaterialTheme.colorScheme.primary
            cardBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            statusLabel = when {
                isFrozen -> "已暂停·等待顺延"
                node.preCheckedIn -> "已提前打卡·等待结算"
                else -> "当前进行中"
            }
            statusFg = MaterialTheme.colorScheme.primary
        }
        else -> {
            dotColor = MaterialTheme.colorScheme.outlineVariant
            cardBg = MaterialTheme.colorScheme.surface
            statusLabel = "未到达"
            statusFg = MaterialTheme.colorScheme.onSurfaceVariant
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(28.dp)
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 14.dp)
                    .size(if (isCurrent) 14.dp else 11.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(
                            if (node.status == NodeStatus.COMPLETED) dotColor.copy(alpha = 0.5f)
                            else MaterialTheme.colorScheme.outlineVariant
                        )
                )
            }
        }

        Card(
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp, bottom = 6.dp),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = cardBg)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = node.note,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold
                    )
                    Text(
                        text = if (isFrozen && node.status == NodeStatus.PENDING) "待顺延"
                        else TimeFormatters.formatRelativeClock(node.triggerAtMillis, nowMillis),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = statusFg
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "$statusLabel · 时长 ${TimeFormatters.formatDuration(node.durationMinutes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = statusFg
                    )
                    if (isCurrent && !isFrozen && node.triggerAtMillis > nowMillis) {
                        Text(
                            text = "剩余 ${TimeFormatters.formatCountdown(node.triggerAtMillis - nowMillis)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}
