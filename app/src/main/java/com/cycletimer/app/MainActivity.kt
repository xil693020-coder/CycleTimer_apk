package com.cycletimer.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.cycletimer.app.alarm.AlarmRingingActivity
import com.cycletimer.app.alarm.NotificationHelper
import com.cycletimer.app.data.TimelineItem
import com.cycletimer.app.data.TimelineStatus
import com.cycletimer.app.data.TimelineStore
import com.cycletimer.app.domain.TimelineCoordinator
import com.cycletimer.app.ui.HomeScreen
import com.cycletimer.app.ui.SettingsScreen
import com.cycletimer.app.ui.TimelineDetailScreen
import com.cycletimer.app.ui.TimelineEditSheet
import com.cycletimer.app.ui.theme.CycleTimerTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private sealed class AppRoute {
    data object Home : AppRoute()
    data class Detail(val timelineId: String, val autoPromptResume: Boolean = false) : AppRoute()
    data object Settings : AppRoute()
}

class MainActivity : ComponentActivity() {
    private val pendingOpenTimelineId = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TimelineStore.init(this)
        TimelineCoordinator.reconcileAll(this)
        extractDeepLink(intent)

        setContent {
            CycleTimerTheme {
                val state by TimelineStore.stateFlow.collectAsState()
                val snackbarHostState = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()

                var route by remember { mutableStateOf<AppRoute>(AppRoute.Home) }
                var editingTimeline by remember { mutableStateOf<TimelineItem?>(null) }
                var showEditSheet by remember { mutableStateOf(false) }
                var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

                // Tick every second only while foreground UI is visible (no background polling)
                LaunchedEffect(Unit) {
                    while (true) {
                        nowMillis = System.currentTimeMillis()
                        delay(1000L)
                    }
                }

                // Open ringing screen immediately if any alarm is actively ringing
                LaunchedEffect(state.activeRingingQueue.isNotEmpty()) {
                    if (state.activeRingingQueue.isNotEmpty()) {
                        startActivity(Intent(this@MainActivity, AlarmRingingActivity::class.java))
                    }
                }

                // Handle deep link from pre-notify, cycle-end notification, or desktop widgets
                val deepLinkId by pendingOpenTimelineId
                LaunchedEffect(deepLinkId, state.timelines.size) {
                    val targetId = deepLinkId ?: return@LaunchedEffect
                    val target = state.timelines.find { it.id == targetId }
                    if (target != null) {
                        route = AppRoute.Detail(
                            timelineId = target.id,
                            autoPromptResume = target.runtime.status == TimelineStatus.TIMELINE_PAUSED
                        )
                    }
                    pendingOpenTimelineId.value = null
                }

                fun notifyFallbackIfNeeded(usedFallback: Boolean) {
                    if (usedFallback) {
                        scope.launch {
                            val res = snackbarHostState.showSnackbar(
                                message = "未开启精确闹钟权限，已降级调度（可能略有延迟）",
                                actionLabel = "去设置",
                                duration = SnackbarDuration.Long
                            )
                            if (res == SnackbarResult.ActionPerformed) {
                                route = AppRoute.Settings
                            }
                        }
                    }
                }

                BackHandler(enabled = route !is AppRoute.Home) {
                    route = AppRoute.Home
                }

                when (val current = route) {
                    is AppRoute.Home -> {
                        HomeScreen(
                            timelines = state.timelines,
                            nowMillis = nowMillis,
                            snackbarHostState = snackbarHostState,
                            onOpenDetail = { id -> route = AppRoute.Detail(id) },
                            onOpenSettings = { route = AppRoute.Settings },
                            onOpenCreate = {
                                editingTimeline = null
                                showEditSheet = true
                            },
                            onStart = { id ->
                                notifyFallbackIfNeeded(TimelineCoordinator.startTimeline(this@MainActivity, id))
                            },
                            onPauseAlarmOnly = { id ->
                                TimelineCoordinator.pauseAlarmsOnly(this@MainActivity, id)
                            },
                            onPauseEntire = { id ->
                                TimelineCoordinator.pauseEntireTimeline(this@MainActivity, id)
                            },
                            onResumeAlarmOnly = { id ->
                                notifyFallbackIfNeeded(TimelineCoordinator.resumeAlarmsOnly(this@MainActivity, id))
                            },
                            onResumeContinue = { id ->
                                notifyFallbackIfNeeded(TimelineCoordinator.resumeContinue(this@MainActivity, id))
                            },
                            onResumeRestart = { id ->
                                notifyFallbackIfNeeded(TimelineCoordinator.resumeRestart(this@MainActivity, id))
                            }
                        )
                    }

                    is AppRoute.Detail -> {
                        val timeline = state.timelines.find { it.id == current.timelineId }
                        if (timeline == null) {
                            route = AppRoute.Home
                        } else {
                            TimelineDetailScreen(
                                timeline = timeline,
                                nowMillis = nowMillis,
                                snackbarHostState = snackbarHostState,
                                autoPromptResume = current.autoPromptResume,
                                onResumePromptConsumed = {
                                    route = current.copy(autoPromptResume = false)
                                },
                                onBack = { route = AppRoute.Home },
                                onEditTemplate = {
                                    editingTimeline = timeline
                                    showEditSheet = true
                                },
                                onDelete = {
                                    TimelineCoordinator.deleteTimeline(this@MainActivity, timeline.id)
                                    route = AppRoute.Home
                                },
                                onToggleAutoLoop = { enabled ->
                                    TimelineCoordinator.toggleAutoLoop(this@MainActivity, timeline.id, enabled)
                                },
                                onStart = {
                                    notifyFallbackIfNeeded(TimelineCoordinator.startTimeline(this@MainActivity, timeline.id))
                                },
                                onStop = {
                                    TimelineCoordinator.stopTimeline(this@MainActivity, timeline.id)
                                },
                                onPauseAlarmOnly = {
                                    TimelineCoordinator.pauseAlarmsOnly(this@MainActivity, timeline.id)
                                },
                                onPauseEntire = {
                                    TimelineCoordinator.pauseEntireTimeline(this@MainActivity, timeline.id)
                                },
                                onResumeAlarmOnly = {
                                    notifyFallbackIfNeeded(TimelineCoordinator.resumeAlarmsOnly(this@MainActivity, timeline.id))
                                },
                                onResumeContinue = {
                                    notifyFallbackIfNeeded(TimelineCoordinator.resumeContinue(this@MainActivity, timeline.id))
                                },
                                onResumeRestart = {
                                    notifyFallbackIfNeeded(TimelineCoordinator.resumeRestart(this@MainActivity, timeline.id))
                                },
                                onPreCheckIn = { nodeId ->
                                    notifyFallbackIfNeeded(TimelineCoordinator.preCheckIn(this@MainActivity, timeline.id, nodeId))
                                    scope.launch {
                                        snackbarHostState.showSnackbar("已提前打卡，本次将不再响铃")
                                    }
                                },
                                onApplyDynamicEdit = { ctx, drafts, editScope ->
                                    notifyFallbackIfNeeded(
                                        TimelineCoordinator.applyDynamicRemainingNodes(
                                            this@MainActivity, timeline.id, ctx, drafts, editScope
                                        )
                                    )
                                    scope.launch {
                                        snackbarHostState.showSnackbar("已更新剩余节点并重新调度闹钟")
                                    }
                                }
                            )
                        }
                    }

                    is AppRoute.Settings -> {
                        SettingsScreen(
                            cycleEndPromptEnabled = state.settings.cycleEndPromptEnabled,
                            onToggleCycleEndPrompt = { enabled ->
                                TimelineCoordinator.setCycleEndPromptEnabled(this@MainActivity, enabled)
                            },
                            onBack = { route = AppRoute.Home }
                        )
                    }
                }

                if (showEditSheet) {
                    TimelineEditSheet(
                        existing = editingTimeline,
                        onDismiss = { showEditSheet = false },
                        onSave = { name, autoLoop, cycleMins, splitMode, fixedMins, customNodes ->
                            val target = editingTimeline
                            showEditSheet = false
                            if (target == null) {
                                TimelineCoordinator.createTimeline(
                                    this@MainActivity, name, autoLoop, cycleMins, splitMode, fixedMins, customNodes
                                )
                            } else {
                                val fallback = TimelineCoordinator.updateTimelineMetaAndTemplate(
                                    this@MainActivity, target.id, name, autoLoop, cycleMins, splitMode, fixedMins, customNodes
                                )
                                notifyFallbackIfNeeded(fallback)
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDeepLink(intent)
    }

    override fun onResume() {
        super.onResume()
        TimelineCoordinator.reconcileAll(this)
    }

    private fun extractDeepLink(intent: Intent?) {
        val timelineId = intent?.getStringExtra(NotificationHelper.EXTRA_OPEN_TIMELINE_ID)
        if (!timelineId.isNullOrBlank()) {
            pendingOpenTimelineId.value = timelineId
            intent.removeExtra(NotificationHelper.EXTRA_OPEN_TIMELINE_ID)
        }
    }
}
