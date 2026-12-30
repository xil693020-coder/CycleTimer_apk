package com.cycletimer.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.cycletimer.app.data.DynamicEditContext
import com.cycletimer.app.data.NodeDraft
import com.cycletimer.app.data.RemainingEditScope
import com.cycletimer.app.data.TimelineItem
import com.cycletimer.app.domain.TimeFormatters
import com.cycletimer.app.domain.TimelineEngine

@Composable
fun PauseModeDialog(
    timelineName: String,
    onDismiss: () -> Unit,
    onPauseAlarmOnly: () -> Unit,
    onPauseEntireTimeline: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("暂停「$timelineName」") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "请选择暂停模式：",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilledTonalButton(
                    onClick = {
                        onDismiss()
                        onPauseAlarmOnly()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.NotificationsOff, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("仅暂停闹钟", fontWeight = FontWeight.SemiBold)
                        Text(
                            "时间轴继续流逝，期间到达的节点不响铃",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                FilledTonalButton(
                    onClick = {
                        onDismiss()
                        onPauseEntireTimeline()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.PauseCircle, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("暂停整个时间轴", fontWeight = FontWeight.SemiBold)
                        Text(
                            "闹钟与时间同时冻结，恢复时可选继续或重开",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
fun ResumeChoiceDialog(
    timelineName: String,
    onDismiss: () -> Unit,
    onContinue: () -> Unit,
    onRestart: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("恢复「$timelineName」") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "该时间轴处于冻结暂停状态，请选择恢复方式：",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        onDismiss()
                        onContinue()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("继续计时（节点顺延）")
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onRestart()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("重新开始（以当前时刻为 00:00）")
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
fun EditScopeDialog(
    onDismiss: () -> Unit,
    onChooseScope: (RemainingEditScope) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("确认修改生效范围") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "你想把本次对剩余节点的修改应用到哪里？",
                    style = MaterialTheme.typography.bodyMedium
                )
                Button(
                    onClick = { onChooseScope(RemainingEditScope.THIS_ROUND_ONLY) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("仅应用于本轮周期")
                }
                OutlinedButton(
                    onClick = { onChooseScope(RemainingEditScope.UPDATE_TEMPLATE) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("永久更新该时间轴模板")
                }
                Text(
                    text = "永久更新后，后续自动循环或重新开始也会按新分段运行。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("返回修改") }
        }
    )
}

@Composable
fun StatusBadge(
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(999.dp)
    ) {
        Text(
            text = text,
            color = contentColor,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

private class EditableSegmentRow(
    val id: String,
    hoursText: String,
    noteText: String
) {
    var hours by mutableStateOf(hoursText)
    var note by mutableStateOf(noteText)
}

@Composable
fun DynamicRemainingNodesDialog(
    timeline: TimelineItem,
    editContext: DynamicEditContext,
    onDismiss: () -> Unit,
    onConfirmWithScope: (List<NodeDraft>, RemainingEditScope) -> Unit
) {
    val rows = remember(timeline.id, editContext.anchorMillis) {
        mutableStateListOf<EditableSegmentRow>().apply {
            if (editContext.editablePendingNodes.isNotEmpty()) {
                editContext.editablePendingNodes.forEach { node ->
                    add(
                        EditableSegmentRow(
                            id = node.nodeId,
                            hoursText = TimeFormatters.formatMinutesAsDecimalHours(node.durationMinutes),
                            noteText = node.note
                        )
                    )
                }
            } else {
                add(
                    EditableSegmentRow(
                        id = java.util.UUID.randomUUID().toString(),
                        hoursText = TimeFormatters.formatMinutesAsDecimalHours(
                            editContext.remainingBudgetMinutes.coerceAtLeast(60)
                        ),
                        noteText = "新节点"
                    )
                )
            }
        }
    }

    var errorText by remember { mutableStateOf<String?>(null) }
    var pendingDraftsForScope by remember { mutableStateOf<List<NodeDraft>?>(null) }

    val anchorLabel = if (editContext.hasPriorCompletedNode) {
        "从上一段结束时刻 ${TimeFormatters.formatClock(editContext.anchorMillis)} 起算"
    } else {
        "从本轮开始时刻 ${TimeFormatters.formatClock(editContext.anchorMillis)} 起算"
    }
    val allocatedMinutes = rows.sumOf { TimeFormatters.parseHoursInputToMinutes(it.hours) ?: 0 }

    if (pendingDraftsForScope != null) {
        EditScopeDialog(
            onDismiss = { pendingDraftsForScope = null },
            onChooseScope = { scope ->
                val drafts = pendingDraftsForScope ?: return@EditScopeDialog
                pendingDraftsForScope = null
                onConfirmWithScope(drafts, scope)
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("修改剩余节点") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "$anchorLabel，可分配总时长 ${TimeFormatters.formatDuration(editContext.remainingBudgetMinutes)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "已分配 ${TimeFormatters.formatDuration(allocatedMinutes)} · 支持小数小时（如 3.5 或 12.5）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }

                rows.forEachIndexed { idx, row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = row.hours,
                            onValueChange = { row.hours = it; errorText = null },
                            label = { Text("小时") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(0.36f)
                        )
                        OutlinedTextField(
                            value = row.note,
                            onValueChange = { row.note = it },
                            label = { Text("备注 ${idx + 1}") },
                            singleLine = true,
                            modifier = Modifier.weight(0.54f)
                        )
                        IconButton(
                            onClick = { if (rows.size > 1) rows.removeAt(idx) },
                            enabled = rows.size > 1
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "删除节点")
                        }
                    }
                }

                TextButton(
                    onClick = {
                        rows.add(
                            EditableSegmentRow(
                                id = java.util.UUID.randomUUID().toString(),
                                hoursText = "1",
                                noteText = "节点 ${editContext.fixedCompletedNodes.size + rows.size + 1}"
                            )
                        )
                    }
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("添加节点")
                }

                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val drafts = mutableListOf<NodeDraft>()
                    rows.forEach { row ->
                        val minutes = TimeFormatters.parseHoursInputToMinutes(row.hours)
                        if (minutes == null) {
                            errorText = "请输入有效的小时数（大于 0，例如 3.5）"
                            return@Button
                        }
                        drafts.add(
                            NodeDraft(
                                id = row.id,
                                durationMinutes = minutes,
                                note = row.note
                            )
                        )
                    }
                    val validationError = TimelineEngine.validateDynamicRemainingNodes(editContext, drafts)
                    if (validationError != null) {
                        errorText = validationError
                    } else {
                        pendingDraftsForScope = drafts
                    }
                }
            ) {
                Text("下一步")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
