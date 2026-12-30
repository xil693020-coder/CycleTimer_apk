package com.cycletimer.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.cycletimer.app.data.NodeDraft
import com.cycletimer.app.data.SplitMode
import com.cycletimer.app.data.TimelineItem
import com.cycletimer.app.domain.TimeFormatters
import com.cycletimer.app.domain.TimelineEngine
import java.util.UUID

private class DraftRow(
    val id: String = UUID.randomUUID().toString(),
    hours: String,
    note: String
) {
    var hoursText by mutableStateOf(hours)
    var noteText by mutableStateOf(note)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineEditSheet(
    existing: TimelineItem?,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        autoLoop: Boolean,
        cycleDurationMinutes: Int,
        splitMode: SplitMode,
        fixedIntervalMinutes: Int,
        customNodes: List<NodeDraft>
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember { mutableStateOf(existing?.name ?: "") }
    var autoLoop by remember { mutableStateOf(existing?.autoLoop ?: true) }

    val initialCycleMins = existing?.template?.cycleDurationMinutes ?: 1440
    var cycleHours by remember { mutableStateOf((initialCycleMins / 60).toString()) }
    var cycleMins by remember { mutableStateOf((initialCycleMins % 60).toString()) }

    var splitMode by remember { mutableStateOf(existing?.template?.splitMode ?: SplitMode.FIXED_INTERVAL) }
    var intervalHours by remember {
        mutableStateOf(
            TimeFormatters.formatMinutesAsDecimalHours(existing?.template?.fixedIntervalMinutes ?: 480)
        )
    }

    val customRows = remember {
        mutableStateListOf<DraftRow>().apply {
            if (existing != null && existing.template.nodes.isNotEmpty()) {
                existing.template.nodes.forEach { n ->
                    add(
                        DraftRow(
                            id = n.id,
                            hours = TimeFormatters.formatMinutesAsDecimalHours(n.durationMinutes),
                            note = n.note
                        )
                    )
                }
            } else {
                add(DraftRow(hours = "8", note = "第一段"))
                add(DraftRow(hours = "8", note = "第二段"))
                add(DraftRow(hours = "8", note = "第三段"))
            }
        }
    }

    var errorText by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (existing == null) "新建时间轴" else "编辑时间轴模板",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            if (existing != null && existing.runtime.status != com.cycletimer.app.data.TimelineStatus.IDLE) {
                Text(
                    text = "提示：修改模板将从下一轮生效；如需改动本轮剩余节点，请使用详情页的「修改剩余节点」。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("时间轴名称") },
                placeholder = { Text("例如：25h 作息轴 / 值班提醒") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text("总周期时长（任意正数）", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = cycleHours,
                    onValueChange = { cycleHours = it.filter { ch -> ch.isDigit() }; errorText = null },
                    label = { Text("小时") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = cycleMins,
                    onValueChange = { cycleMins = it.filter { ch -> ch.isDigit() }; errorText = null },
                    label = { Text("分钟") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("自动循环", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "开启后满周期自动无缝开启下一轮；关闭后满周期停止",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = autoLoop, onCheckedChange = { autoLoop = it })
            }

            Text("节点切分方式", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = splitMode == SplitMode.FIXED_INTERVAL,
                    onClick = { splitMode = SplitMode.FIXED_INTERVAL; errorText = null },
                    label = { Text("固定间隔切分") }
                )
                FilterChip(
                    selected = splitMode == SplitMode.CUSTOM_SEGMENTS,
                    onClick = { splitMode = SplitMode.CUSTOM_SEGMENTS; errorText = null },
                    label = { Text("自定义分段节点") }
                )
            }

            if (splitMode == SplitMode.FIXED_INTERVAL) {
                OutlinedTextField(
                    value = intervalHours,
                    onValueChange = { intervalHours = it; errorText = null },
                    label = { Text("每隔多少小时提醒一次（支持小数，如 2.5）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                val cycleTotal = (cycleHours.toIntOrNull() ?: 0) * 60 + (cycleMins.toIntOrNull() ?: 0)
                val customTotal = customRows.sumOf { TimeFormatters.parseHoursInputToMinutes(it.hoursText) ?: 0 }
                Text(
                    text = "节点总计：${TimeFormatters.formatDuration(customTotal)} / 周期总长 ${TimeFormatters.formatDuration(cycleTotal)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (customTotal > cycleTotal) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
                customRows.forEachIndexed { idx, row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = row.hoursText,
                            onValueChange = { row.hoursText = it; errorText = null },
                            label = { Text("小时") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(0.32f)
                        )
                        OutlinedTextField(
                            value = row.noteText,
                            onValueChange = { row.noteText = it },
                            label = { Text("备注 ${idx + 1}") },
                            singleLine = true,
                            modifier = Modifier.weight(0.56f)
                        )
                        IconButton(
                            onClick = { if (customRows.size > 1) customRows.removeAt(idx) },
                            enabled = customRows.size > 1
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "删除")
                        }
                    }
                }
                TextButton(
                    onClick = {
                        customRows.add(DraftRow(hours = "4", note = "节点 ${customRows.size + 1}"))
                    }
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("添加节点")
                }
            }

            if (errorText != null) {
                Text(
                    text = errorText!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("取消")
                }
                Button(
                    onClick = {
                        val totalCycle = (cycleHours.toIntOrNull() ?: 0) * 60 + (cycleMins.toIntOrNull() ?: 0)
                        val fixedMins = TimeFormatters.parseHoursInputToMinutes(intervalHours) ?: 0
                        val drafts = if (splitMode == SplitMode.CUSTOM_SEGMENTS) {
                            val list = mutableListOf<NodeDraft>()
                            customRows.forEach { row ->
                                val mins = TimeFormatters.parseHoursInputToMinutes(row.hoursText)
                                if (mins == null) {
                                    errorText = "请为每个自定义节点填写大于 0 的小时数"
                                    return@Button
                                }
                                list.add(NodeDraft(id = row.id, durationMinutes = mins, note = row.noteText))
                            }
                            list
                        } else {
                            emptyList()
                        }

                        val err = TimelineEngine.validateTemplate(totalCycle, splitMode, fixedMins, drafts)
                        if (err != null) {
                            errorText = err
                        } else {
                            onSave(name, autoLoop, totalCycle, splitMode, fixedMins.coerceAtLeast(1), drafts)
                        }
                    },
                    modifier = Modifier.weight(2f)
                ) {
                    Text("保存")
                }
            }
        }
    }
}
