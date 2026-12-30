package com.cycletimer.app.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cycletimer.app.data.TimelineStore
import com.cycletimer.app.data.WidgetPrefs
import com.cycletimer.app.domain.TimeFormatters
import com.cycletimer.app.ui.theme.CycleTimerTheme

@OptIn(ExperimentalMaterial3Api::class)
class SmallWidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(Activity.RESULT_CANCELED)

        val appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        TimelineStore.init(this)
        val timelines = TimelineStore.getState(this).timelines
        val currentBoundId = WidgetPrefs.getSmallTimelineId(this, appWidgetId)

        setContent {
            CycleTimerTheme {
                var selectedId by remember {
                    mutableStateOf(
                        timelines.find { it.id == currentBoundId }?.id
                            ?: timelines.firstOrNull()?.id
                    )
                }
                Scaffold(
                    topBar = {
                        TopAppBar(title = { Text("绑定 2×2 桌面小部件") })
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(16.dp)
                    ) {
                        if (timelines.isEmpty()) {
                            Text(
                                text = "当前还没有创建任何时间轴，请先完成添加，稍后打开 App 新建时间轴即可自动显示。",
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Spacer(Modifier.height(20.dp))
                            Button(
                                onClick = { saveAndFinish(appWidgetId, null) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("先添加到桌面")
                            }
                        } else {
                            Text(
                                text = "请选择要固定展示的时间轴：",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(Modifier.height(12.dp))
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(timelines, key = { it.id }) { item ->
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { selectedId = item.id }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            RadioButton(
                                                selected = selectedId == item.id,
                                                onClick = { selectedId = item.id }
                                            )
                                            Column(modifier = Modifier.padding(start = 8.dp)) {
                                                Text(
                                                    text = item.name,
                                                    style = MaterialTheme.typography.titleMedium
                                                )
                                                Text(
                                                    text = "周期 ${TimeFormatters.formatDuration(item.template.cycleDurationMinutes)} · ${item.runtime.status.label}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = { saveAndFinish(appWidgetId, selectedId) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("确认绑定")
                            }
                        }
                    }
                }
            }
        }
    }

    private fun saveAndFinish(appWidgetId: Int, timelineId: String?) {
        WidgetPrefs.setSmallTimelineId(this, appWidgetId, timelineId)
        val manager = AppWidgetManager.getInstance(this)
        SmallWidgetProvider.updateWidgets(this, manager, intArrayOf(appWidgetId))
        val resultIntent = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        setResult(Activity.RESULT_OK, resultIntent)
        finish()
    }
}
