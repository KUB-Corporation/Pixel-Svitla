package com.kub.pixel_svitla

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kub.pixel_svitla.data.KYIV_ZONE
import com.kub.pixel_svitla.data.ScheduleDay
import com.kub.pixel_svitla.data.ScheduleUiState
import com.kub.pixel_svitla.data.SegmentState
import com.kub.pixel_svitla.data.formatUpdatedAt
import com.kub.pixel_svitla.data.recordForDay
import com.kub.pixel_svitla.data.toMinutes
import com.kub.pixel_svitla.notifications.LiveStatusService
import com.kub.pixel_svitla.notifications.PixelNotifications
import com.kub.pixel_svitla.notifications.ScheduleMonitorWorker
import com.kub.pixel_svitla.ui.ScheduleShareHelper
import com.kub.pixel_svitla.ui.ScheduleViewModel
import com.kub.pixel_svitla.ui.components.DayTabsWithShare
import com.kub.pixel_svitla.ui.components.HeroCard
import com.kub.pixel_svitla.ui.components.IntervalListCard
import com.kub.pixel_svitla.ui.components.NotificationSettingsDialog
import com.kub.pixel_svitla.ui.components.QueueSelectionDialog
import com.kub.pixel_svitla.ui.components.SidebarQuickCard
import com.kub.pixel_svitla.ui.components.StatsCard
import com.kub.pixel_svitla.ui.components.TimelineCard
import com.kub.pixel_svitla.ui.components.TopBar
import com.kub.pixel_svitla.ui.theme.PixelColors
import com.kub.pixel_svitla.ui.theme.PixelSvitlaTheme
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZonedDateTime

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PixelNotifications.initialize(this)
        ScheduleMonitorWorker.ensureScheduled(this)
        ScheduleMonitorWorker.enqueueNow(this)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        LiveStatusService.startOrUpdate(this)
        setContent {
            PixelSvitlaTheme {
                PixelSvitlaApp()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        LiveStatusService.startOrUpdate(this)
        ScheduleMonitorWorker.enqueueNow(this)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PixelSvitlaApp(viewModel: ScheduleViewModel = viewModel()) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    var now by remember { mutableStateOf(Instant.now()) }
    val pullState = rememberPullToRefreshState()
    val lifecycleOwner = LocalLifecycleOwner.current
    var queuePickerOpen by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var notificationPermissionAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val context = LocalContext.current

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = notificationPermissionAction
        notificationPermissionAction = null
        context.getSharedPreferences("pixel_svitla_permissions", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("notification_permission_denied", !granted)
            .apply()
        if (granted) {
            LiveStatusService.startOrUpdate(context)
            action?.invoke()
        } else if (action != null) {
            Toast.makeText(
                context,
                "Надайте дозвіл на сповіщення в налаштуваннях Android",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("pixel_svitla_permissions", Context.MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            if (!prefs.getBoolean("startup_notification_prompted", false)) {
                prefs.edit().putBoolean("startup_notification_prompted", true).apply()
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else if (PixelNotifications.canPost(context)) {
            LiveStatusService.startOrUpdate(context)
        }
    }

    fun openNotificationSettings() {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        )
    }

    fun applyNotificationChange(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            val permissionPreferences =
                context.getSharedPreferences("pixel_svitla_permissions", Context.MODE_PRIVATE)
            if (permissionPreferences.getBoolean("notification_permission_denied", false)) {
                openNotificationSettings()
                return
            }
            notificationPermissionAction = action
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            openNotificationSettings()
            return
        }
        action()
    }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = Instant.now()
                delay(1_000)
            }
        }
    }
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(120_000L)
                viewModel.refresh()
            }
        }
    }

    val ambientTarget = remember(ui.schedule, ui.historyByDate, ui.selectedQueue, now) {
        val kyivNow = ZonedDateTime.ofInstant(now, KYIV_ZONE)
        val todayDate = kyivNow.toLocalDate()
        val todayRecord = ui.schedule?.recordForDay(ScheduleDay.TODAY, ui.historyByDate, todayDate)
        val queue = todayRecord?.queues?.get(ui.selectedQueue)
        val timeline = queue?.timeline.orEmpty()
        val nowMinuteInt = kyivNow.hour * 60 + kyivNow.minute
        val currentSeg = timeline.firstOrNull { part ->
            val start = part.from.toMinutes()
            val end = part.to.toMinutes(isEnd = true)
            start != null && end != null && nowMinuteInt in start until end
        }
        when (currentSeg?.state) {
            SegmentState.ON -> PixelColors.PowerOn
            SegmentState.OFF -> PixelColors.PowerOff
            else -> PixelColors.AccentPrimary
        }
    }
    val ambientGlow by animateColorAsState(
        targetValue = ambientTarget,
        animationSpec = tween(durationMillis = 600),
        label = "ambient_glow"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PixelColors.Base)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ambientGlow.copy(alpha = 0.22f),
                            PixelColors.TopGlow.copy(alpha = 0.45f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.82f, size.height * 0.08f),
                        radius = size.maxDimension * 0.65f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            PixelColors.AccentPrimary.copy(alpha = 0.14f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.12f, size.height * 0.24f),
                        radius = size.maxDimension * 0.48f
                    )
                )
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
                .background(PixelColors.Base)
        )
        PullToRefreshBox(
            isRefreshing = ui.isRefreshing,
            onRefresh = viewModel::refresh,
            state = pullState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = ui.isRefreshing,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                )
            },
            modifier = Modifier.fillMaxSize()
        ) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                val isExpanded = maxWidth >= 840.dp
                if (isExpanded) {
                    ExpandedDashboard(
                        ui = ui,
                        now = now,
                        onOpenQueuePicker = { queuePickerOpen = true },
                        onOpenSettings = { settingsOpen = true },
                        onRefresh = viewModel::refresh,
                        onDaySelected = viewModel::selectDay,
                        onShare = { ScheduleShareHelper.shareSchedule(context, ui) }
                    )
                } else {
                    CompactDashboard(
                        ui = ui,
                        now = now,
                        onOpenQueuePicker = { queuePickerOpen = true },
                        onOpenSettings = { settingsOpen = true },
                        onRefresh = viewModel::refresh,
                        onDaySelected = viewModel::selectDay,
                        onShare = { ScheduleShareHelper.shareSchedule(context, ui) }
                    )
                }
            }
        }

        if (queuePickerOpen) {
            QueueSelectionDialog(
                selectedQueue = ui.selectedQueue,
                onDismiss = { queuePickerOpen = false },
                onSelect = { queue ->
                    viewModel.selectQueue(queue)
                    queuePickerOpen = false
                }
            )
        }

        if (settingsOpen) {
            NotificationSettingsDialog(
                preferences = ui.notifications,
                lastSyncTimeText = ui.lastSyncTimeText,
                onDismiss = { settingsOpen = false },
                onChange = { schedule, power, reminder ->
                    val enablingNotification =
                        (schedule && !ui.notifications.scheduleChanges) ||
                            (power && !ui.notifications.powerEvents) ||
                            (reminder && !ui.notifications.outageReminder)
                    val savePreferences = {
                        viewModel.setNotificationPreferences(schedule, power, reminder)
                    }
                    if (enablingNotification) applyNotificationChange(savePreferences)
                    else savePreferences()
                },
                onForceSync = {
                    viewModel.refresh()
                    Toast.makeText(context, "Синхронізація запущена", Toast.LENGTH_SHORT).show()
                },
                onTest = {
                    applyNotificationChange {
                        if (!viewModel.sendTestNotification()) {
                            Toast.makeText(
                                context,
                                "Увімкніть сповіщення для Pixel-Svitlo",
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            Toast.makeText(
                                context,
                                "Тестове сповіщення надіслано",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun CompactDashboard(
    ui: ScheduleUiState,
    now: Instant,
    onOpenQueuePicker: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefresh: () -> Unit,
    onDaySelected: (ScheduleDay) -> Unit,
    onShare: () -> Unit
) {
    val activeRecord = ui.schedule?.recordForDay(ui.selectedDay, ui.historyByDate)
    val sourceBase = stringResource(R.string.source_note_base)
    val sourceText = activeRecord?.updatedAt?.let { "$sourceBase · ${formatUpdatedAt(it).lowercase()}" } ?: sourceBase

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 600.dp),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = statusBarTop + 10.dp,
            bottom = navBarBottom + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { TopBar(ui, onOpenQueuePicker, onOpenSettings) }
        item { HeroCard(ui, now, onRefresh) }
        item { DayTabsWithShare(ui, onDaySelected, onShare) }
        item { StatsCard(ui) }
        item { TimelineCard(ui, now, onRefresh = onRefresh) }
        item { IntervalListCard(ui, now) }
        item {
            Text(
                text = sourceText,
                color = PixelColors.TextMuted,
                fontFamily = com.kub.pixel_svitla.ui.theme.Jersey10FontFamily,
                fontSize = 12.5.sp,
                letterSpacing = 0.6.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun ExpandedDashboard(
    ui: ScheduleUiState,
    now: Instant,
    onOpenQueuePicker: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefresh: () -> Unit,
    onDaySelected: (ScheduleDay) -> Unit,
    onShare: () -> Unit
) {
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 1120.dp)
            .statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        TopBar(ui, onOpenQueuePicker, onOpenSettings)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(0.42f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = navBarBottom + 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                HeroCard(ui, now, onRefresh)
                SidebarQuickCard(
                    queue = ui.selectedQueue,
                    onChangeQueue = onOpenQueuePicker,
                    onRefresh = onRefresh,
                    onShare = onShare
                )
            }
            LazyColumn(
                modifier = Modifier.weight(0.58f),
                contentPadding = PaddingValues(bottom = navBarBottom + 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item { DayTabsWithShare(ui, onDaySelected, onShare) }
                item { StatsCard(ui) }
                item { TimelineCard(ui, now, onRefresh = onRefresh) }
                item { IntervalListCard(ui, now) }
                if (ui.selectedDay == ScheduleDay.TODAY) {
                    item { TimelineCard(ui, now, overrideDay = ScheduleDay.TOMORROW, onRefresh = onRefresh) }
                    item { IntervalListCard(ui, now, overrideDay = ScheduleDay.TOMORROW) }
                }
            }
        }
    }
}
