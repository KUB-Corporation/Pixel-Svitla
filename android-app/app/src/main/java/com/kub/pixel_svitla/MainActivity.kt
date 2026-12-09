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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.Role
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kub.pixel_svitla.data.ScheduleDay
import com.kub.pixel_svitla.data.ScheduleDocument
import com.kub.pixel_svitla.data.ScheduleRecord
import com.kub.pixel_svitla.data.ScheduleUiState
import com.kub.pixel_svitla.data.NotificationPreferences
import com.kub.pixel_svitla.data.SegmentState
import com.kub.pixel_svitla.data.TimelineSegment
import com.kub.pixel_svitla.data.formatHours
import com.kub.pixel_svitla.data.formatUpdatedAt
import com.kub.pixel_svitla.data.toClockText
import com.kub.pixel_svitla.data.toMinutes
import com.kub.pixel_svitla.ui.ScheduleViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import com.kub.pixel_svitla.notifications.PixelNotifications
import com.kub.pixel_svitla.notifications.ScheduleMonitorWorker

private val Base = Color(0xFF0B0D17)
private val Card = Color(0xFF111629)
private val CardHover = Color(0xFF1A2138)
private val CardAlt = Color(0xFF171D31)
private val Border = Color(0x337462F5)
private val BlueAccent = Color(0xFF6852F0)
private val BlueAccentLight = Color(0xFFA799FF)
private val TextMain = Color(0xFFF4F4F8)
private val TextMuted = Color(0xFF9496B8)
private val PowerOn = Color(0xFF58B478)
private val PowerOff = Color(0xFFD95F52)
private val PowerPossible = BlueAccent
private val GolosFontFamily = FontFamily(
    Font(R.font.golos_400, FontWeight.Normal),
    Font(R.font.golos_500, FontWeight.Medium),
    Font(R.font.golos_600, FontWeight.SemiBold),
    Font(R.font.golos_700, FontWeight.Bold)
)
private val DotoFontFamily = FontFamily(
    Font(R.font.doto_600, FontWeight.SemiBold),
    Font(R.font.doto_700, FontWeight.Bold),
    Font(R.font.doto_800, FontWeight.ExtraBold)
)
private val Jersey10FontFamily = FontFamily(Font(R.font.jersey10_400, FontWeight.Normal))

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PixelNotifications.initialize(this)
        ScheduleMonitorWorker.ensureScheduled(this)
        ScheduleMonitorWorker.enqueueNow(this)
        window.setBackgroundDrawableResource(R.color.pixel_background)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.rgb(11, 13, 23)),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.rgb(11, 13, 23))
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = BlueAccent,
                onPrimary = TextMain,
                background = Base,
                surface = Card,
                onSurface = TextMain,
                secondary = BlueAccentLight
            )) {
                CompositionLocalProvider(
                    androidx.compose.material3.LocalTextStyle provides
                        MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = GolosFontFamily,
                            color = TextMain
                        )
                ) {
                    PixelSvitlaApp()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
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
    var settingsOpen by remember { mutableStateOf(false) }
    var notificationPermissionAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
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
            action?.invoke()
        } else {
            Toast.makeText(
                context,
                "Надайте дозвіл на сповіщення в налаштуваннях Android",
                Toast.LENGTH_LONG
            ).show()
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
                delay(2 * 60 * 1_000L)
                viewModel.refresh()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF17152B), Base, Base)
                )
            )
    ) {
        PullToRefreshBox(
            isRefreshing = ui.isRefreshing,
            onRefresh = viewModel::refresh,
            state = pullState,
            modifier = Modifier.fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 10.dp,
                    bottom = 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item { TopBar(ui, viewModel::selectQueue, viewModel::refresh) { settingsOpen = true } }
                item { HeroCard(ui, now) }
                item { DayTabs(ui, viewModel::selectDay) }
                item { StatsCard(ui, viewModel::refresh) }
                item { TimelineCard(ui, now) }
                item { IntervalListCard(ui, now) }
            }
        }
        if (settingsOpen) {
            NotificationSettingsDialog(
                preferences = ui.notifications,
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
                onTest = {
                    applyNotificationChange {
                        if (!viewModel.sendTestNotification()) {
                            Toast.makeText(
                                context,
                                "Увімкніть сповіщення для Pixel-Svitla",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun TopBar(
    ui: ScheduleUiState,
    onQueueSelected: (String) -> Unit,
    onRefresh: () -> Unit,
    onSettings: () -> Unit
) {
    var queuePickerOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(R.drawable.pixel_icon_foreground),
            contentDescription = "Pixel",
            modifier = Modifier
                .size(35.dp)
                .clip(RoundedCornerShape(10.dp)),
            contentScale = ContentScale.Crop
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                "Pixel",
                color = TextMain,
                fontFamily = Jersey10FontFamily,
                fontSize = 24.sp,
                letterSpacing = 1.6.sp
            )
            Text(
                "ГРАФІК ВІДКЛЮЧЕНЬ",
                color = TextMuted,
                fontSize = 8.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp
            )
        }
        Spacer(Modifier.weight(1f))
        val selectorShape = RoundedCornerShape(14.dp)
        Row(
            modifier = Modifier
                .shadow(8.dp, selectorShape, clip = false)
                .clip(selectorShape)
                .background(Card)
                .border(1.dp, Border, selectorShape)
                .clickable(role = Role.Button) { queuePickerOpen = true }
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Черга", color = TextMuted, fontSize = 13.sp)
            Spacer(Modifier.width(8.dp))
            Text(
                ui.selectedQueue,
                color = BlueAccentLight,
                fontFamily = DotoFontFamily,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.width(7.dp))
            Text("⌄", color = BlueAccentLight, fontSize = 16.sp)
        }
        IconButton(onClick = onRefresh, modifier = Modifier.size(44.dp)) {
            Icon(Icons.Default.Refresh, contentDescription = "Оновити", tint = TextMain)
        }
        IconButton(onClick = onSettings, modifier = Modifier.size(44.dp)) {
            Icon(Icons.Default.Settings, contentDescription = "Налаштування сповіщень", tint = TextMain)
        }
        if (queuePickerOpen) {
            QueueSelectionDialog(
                selectedQueue = ui.selectedQueue,
                onDismiss = { queuePickerOpen = false },
                onSelect = { queue ->
                    onQueueSelected(queue)
                    queuePickerOpen = false
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueSelectionDialog(
    selectedQueue: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        containerColor = Card,
        contentColor = TextMain,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "ВАША ЧЕРГА",
                    color = BlueAccentLight,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp
                )
                Text("Оберіть підчергу", color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            val queues = (1..6).flatMap { group -> (1..2).map { sub -> "$group.$sub" } }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                queues.chunked(4).forEach { rowQueues ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowQueues.forEach { queue ->
                            val selected = queue == selectedQueue
                            val optionShape = RoundedCornerShape(14.dp)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(optionShape)
                                    .background(if (selected) BlueAccent.copy(alpha = 0.16f) else CardAlt)
                                    .border(
                                        1.dp,
                                        if (selected) BlueAccent.copy(alpha = 0.6f) else Border,
                                        optionShape
                                    )
                                    .clickable(role = Role.Button) {
                                        scope.launch {
                                            sheetState.hide()
                                            onSelect(queue)
                                        }
                                    }
                                    .padding(vertical = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    queue,
                                    color = if (selected) BlueAccentLight else TextMain,
                                    fontFamily = DotoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotificationSettingsDialog(
    preferences: NotificationPreferences,
    onDismiss: () -> Unit,
    onChange: (Boolean, Boolean, Boolean) -> Unit,
    onTest: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val maxSheetHeight = (LocalConfiguration.current.screenHeightDp - 64).coerceAtLeast(320).dp
    fun dismissSheet() {
        scope.launch {
            sheetState.hide()
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        containerColor = Card,
        contentColor = TextMain,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .heightIn(max = maxSheetHeight)
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "НАЛАШТУВАННЯ",
                    color = BlueAccentLight,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp
                )
                Text("Сповіщення та система", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Text(
                    "Налаштуйте події графіка й нагадування",
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NotificationSettingRow(
                    "Зміни графіка та розклад на завтра",
                    "Публікація розкладу на наступний день і правки",
                    preferences.scheduleChanges
                ) {
                    onChange(it, preferences.powerEvents, preferences.outageReminder)
                }
                NotificationSettingRow(
                    "Вимкнення та ввімкнення світла",
                    "Сповіщення в момент початку або завершення відключення",
                    preferences.powerEvents
                ) {
                    onChange(preferences.scheduleChanges, it, preferences.outageReminder)
                }
                NotificationSettingRow(
                    "Попередження за 15 хв до вимкнення",
                    "Нагадування перед найближчим плановим відключенням",
                    preferences.outageReminder
                ) {
                    onChange(preferences.scheduleChanges, preferences.powerEvents, it)
                }
                Text(
                    "Фонове оновлення графіка виконується Android у межах системного інтервалу (від 15 хв).",
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PixelDialogButton(
                    label = "Закрити",
                    primary = false,
                    modifier = Modifier.weight(1f),
                    onClick = ::dismissSheet
                )
                PixelDialogButton(
                    label = "Тест сповіщення",
                    primary = true,
                    modifier = Modifier.weight(1f),
                    onClick = onTest
                )
            }
        }
    }
}

@Composable
private fun PixelDialogButton(
    label: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val buttonShape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .clip(buttonShape)
            .background(if (primary) BlueAccent.copy(alpha = 0.15f) else CardAlt)
            .border(1.dp, if (primary) BlueAccent.copy(alpha = 0.6f) else Border, buttonShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = BlueAccentLight,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun NotificationSettingRow(
    label: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val rowShape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(CardAlt)
            .border(1.dp, Border, rowShape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                label,
                color = TextMain,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(description, color = TextMuted, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = BlueAccent,
                checkedBorderColor = BlueAccent,
                uncheckedThumbColor = TextMain,
                uncheckedTrackColor = CardHover,
                uncheckedBorderColor = Border
            )
        )
    }
}

@Composable
private fun HeroCard(ui: ScheduleUiState, now: Instant) {
    val schedule = ui.schedule?.record(ScheduleDay.TODAY)
    val queue = schedule?.queues?.get(ui.selectedQueue)
    val todayMinute = LocalDate.now(ZoneId.of("Europe/Kyiv")).let {
        java.time.LocalTime.now(ZoneId.of("Europe/Kyiv")).toSecondOfDay() / 60
    }
    val segment = queue?.timeline?.firstOrNull { part ->
        val start = part.from.toMinutes()
        val end = part.to.toMinutes()
        start != null && end != null && todayMinute >= start && todayMinute < end
    }
    val powerState = when {
        segment != null -> segment.state
        queue?.lightOn == true -> SegmentState.ON
        queue?.lightOn == false -> SegmentState.OFF
        else -> SegmentState.UNKNOWN
    }
    val tint = when (powerState) {
        SegmentState.ON -> PowerOn
        SegmentState.OFF -> PowerOff
        SegmentState.POSSIBLE -> PowerPossible
        SegmentState.UNKNOWN -> TextMuted
    }
    val nextTodayChange = queue?.timeline?.firstOrNull {
        val start = it.from.toMinutes()
        start != null && start > todayMinute && it.state != powerState
    }
    val tomorrowQueue = ui.schedule?.record(ScheduleDay.TOMORROW)?.queues?.get(ui.selectedQueue)
    val nextTomorrowChange = if (nextTodayChange == null) {
        tomorrowQueue?.timeline?.firstOrNull { it.state != powerState }
    } else null
    val nextChangeOffset = nextTodayChange?.from?.toMinutes()
        ?: nextTomorrowChange?.from?.toMinutes()?.plus(1440)
    val nextChange = nextChangeOffset?.rem(1440)
    val nextChangeState = nextTodayChange?.state ?: nextTomorrowChange?.state
    val timer = if (nextChangeOffset != null) {
        val date = LocalDate.now(ZoneId.of("Europe/Kyiv"))
        val target = date.atStartOfDay(ZoneId.of("Europe/Kyiv")).toInstant()
            .plusSeconds(nextChangeOffset * 60L)
        countdownUntil(target, now)
    } else "--:--:--"
    val title = when (powerState) {
        SegmentState.ON -> "Є світло"
        SegmentState.OFF -> "Немає світла"
        SegmentState.POSSIBLE -> "Можливе відключення"
        SegmentState.UNKNOWN -> "Очікування оновлення графіка"
    }
    val currentSegmentEnd = segment?.to
    val currentSegmentStart = segment?.from
    val progress = if (currentSegmentStart != null && currentSegmentEnd != null) {
        val start = currentSegmentStart.toMinutes() ?: 0
        val end = currentSegmentEnd.toMinutes() ?: 1440
        ((todayMinute - start).toFloat() / (end - start).coerceAtLeast(1)).coerceIn(0f, 1f)
    } else 0f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(12.dp, RoundedCornerShape(22.dp), clip = false)
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.verticalGradient(listOf(tint.copy(alpha = 0.13f), Card, Card))
            )
            .drawBehind {
                val spacing = 8.dp.toPx()
                val radius = 0.65.dp.toPx()
                var y = 0f
                while (y < size.height) {
                    var x = 0f
                    while (x < size.width) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.06f),
                            radius = radius,
                            center = Offset(x, y)
                        )
                        x += spacing
                    }
                    y += spacing
                }
            }
            .border(1.dp, tint.copy(alpha = 0.38f), RoundedCornerShape(22.dp))
            .padding(19.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.14f))
                    .border(1.dp, tint.copy(alpha = 0.35f), CircleShape)
                    .padding(horizontal = 11.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(tint))
                Spacer(Modifier.width(7.dp))
                Text(title, color = tint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.weight(1f))
            Text(
                formatUpdatedAt(queue?.updatedAt ?: schedule?.updatedAt),
                color = TextMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            when {
                nextChangeOffset == null -> "Дані про наступну зміну відсутні"
                powerState == SegmentState.ON && nextChangeState == SegmentState.POSSIBLE ->
                    "Можливе відключення"
                powerState == SegmentState.ON -> "Наступне відключення"
                powerState == SegmentState.POSSIBLE -> "Можлива зміна стану"
                else -> "Наступне увімкнення"
            },
            color = TextMain,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
        Text(
            if (nextChange != null) {
                "о ${nextChange.toClockText()}"
            } else "—",
            color = tint,
            fontSize = 23.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            timer,
            color = TextMain,
            fontFamily = DotoFontFamily,
            fontSize = 46.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            style = TextStyle(
                shadow = androidx.compose.ui.graphics.Shadow(
                    color = tint.copy(alpha = 0.45f),
                    blurRadius = 16f
                )
            )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(TextMuted.copy(alpha = 0.16f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(tint)
            )
        }
        Spacer(Modifier.height(7.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(currentSegmentStart ?: "—", color = TextMuted, fontSize = 11.sp)
            Text(currentSegmentEnd ?: "—", color = TextMuted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun DayTabs(ui: ScheduleUiState, onDaySelected: (ScheduleDay) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(14.dp), clip = false)
            .clip(RoundedCornerShape(14.dp))
            .background(Card)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        ScheduleDay.entries.forEach { option ->
            val active = option == ui.selectedDay
            val hasSchedule = ui.schedule?.record(option)
                ?.takeIf { it.sourceStatus == "live" || it.sourceStatus == "no_outages" }
                ?.queues?.get(ui.selectedQueue)?.published == true
            Surface(
                onClick = { onDaySelected(option) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                color = if (active) CardHover else Color.Transparent,
                border = if (active) androidx.compose.foundation.BorderStroke(1.dp, Border) else null
            ) {
                Box(
                    modifier = Modifier.padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            option.label,
                            color = if (active) TextMain else TextMuted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (hasSchedule) {
                            Spacer(Modifier.width(5.dp))
                            Box(
                                Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(if (active) BlueAccentLight else TextMuted)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsCard(ui: ScheduleUiState, onRefresh: () -> Unit) {
    val record = ui.schedule?.record(ui.selectedDay)
    val queue = record?.queues?.get(ui.selectedQueue)
    val timeline = queue?.timeline.orEmpty()
    val onMinutes = timeline.filter { it.state == SegmentState.ON }.sumOf { durationMinutes(it) }
    val offMinutes = timeline.filter {
        it.state == SegmentState.OFF || it.state == SegmentState.POSSIBLE
    }.sumOf { durationMinutes(it) }
    val dateText = record?.date?.let { runCatching { LocalDate.parse(it).format(DateTimeFormatter.ofPattern("d MMMM", java.util.Locale("uk"))) }.getOrNull() }
        ?: ui.selectedDay.label.lowercase()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(12.dp, RoundedCornerShape(18.dp), clip = false)
            .clip(RoundedCornerShape(18.dp))
            .background(Card)
            .border(1.dp, Border, RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("ГРАФІК НА ${ui.selectedDay.label.uppercase()}", color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text(dateText, color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.weight(1f))
            Text(formatUpdatedAt(queue?.updatedAt ?: record?.updatedAt), color = TextMuted, fontSize = 10.sp)
        }
        Spacer(Modifier.height(13.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatPill("Зі світлом", if (queue == null) "—" else formatHours(onMinutes), PowerOn, Modifier.weight(1f))
            StatPill("Без світла", if (queue == null) "—" else formatHours(offMinutes), PowerOff, Modifier.weight(1f))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                ui.syncStatus,
                modifier = Modifier.weight(1f),
                color = when {
                    ui.lastError != null -> PowerOff
                    ui.syncStatus == "Оновлено щойно" -> PowerOn
                    else -> TextMuted
                },
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(
                onClick = onRefresh,
                modifier = Modifier.size(44.dp),
                enabled = !ui.isRefreshing
            ) {
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = "Оновити дані графіка",
                    tint = TextMain
                )
            }
        }
        if (ui.lastError != null) {
            Spacer(Modifier.height(9.dp))
            Text("Офлайн · показані збережені дані", color = TextMuted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun StatPill(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.09f))
            .border(1.dp, color.copy(alpha = 0.23f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(label, color = TextMuted, fontSize = 11.sp)
        Text(value, color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TimelineCard(ui: ScheduleUiState, now: Instant) {
    val record = ui.schedule?.record(ui.selectedDay)
    val queue = record?.queues?.get(ui.selectedQueue)
    val segments = queue?.timeline.orEmpty()
    val nowMinute = LocalDate.now(ZoneId.of("Europe/Kyiv")).let {
        java.time.LocalTime.now(ZoneId.of("Europe/Kyiv")).toSecondOfDay() / 60
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(12.dp, RoundedCornerShape(18.dp), clip = false)
            .clip(RoundedCornerShape(18.dp))
            .background(Card)
            .border(1.dp, Border, RoundedCornerShape(18.dp))
            .padding(17.dp)
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column {
                Text("24-ГОДИННА ШКАЛА", color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text("Графік на ${ui.selectedDay.label.lowercase()}", color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.weight(1f))
            Text("00 — 24", color = TextMuted, fontSize = 11.sp)
        }
        Spacer(Modifier.height(22.dp))
        if (segments.isEmpty()) {
            EmptySchedule(ui)
        } else {
            TimelineBar(segments, nowMinute, ui.selectedDay == ScheduleDay.TODAY)
            Spacer(Modifier.height(7.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("00", "06", "12", "18", "24").forEach {
                    Text(it, color = TextMuted, fontSize = 10.sp, fontFamily = GolosFontFamily)
                }
            }
            Spacer(Modifier.height(15.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    LegendDot("Світло є", PowerOn)
                    LegendDot("Світла немає", PowerOff)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    LegendDot("Можливе", PowerPossible)
                    LegendDot("Немає даних", TextMuted)
                }
            }
        }
    }
}

@Composable
private fun TimelineBar(segments: List<TimelineSegment>, nowMinute: Int, showNow: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(30.dp)
            .clip(CircleShape)
            .background(CardAlt)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val total = 1440f
            segments.forEach { segment ->
                val start = (segment.from.toMinutes() ?: return@forEach).coerceIn(0, 1440)
                val end = (segment.to.toMinutes() ?: return@forEach).coerceIn(start, 1440)
                val color = segment.state.color()
                val left = size.width * start / total
                val width = size.width * (end - start) / total
                drawRect(color, topLeft = Offset(left, 0f), size = androidx.compose.ui.geometry.Size(width, size.height))
            }
            if (showNow && nowMinute in 0..1440) {
                val x = size.width * nowMinute / total
                drawLine(
                    color = TextMain,
                    start = Offset(x, -5f),
                    end = Offset(x, size.height + 5f),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawCircle(TextMain, radius = 4.dp.toPx(), center = Offset(x, 0f))
            }
        }
    }
}

@Composable
private fun IntervalListCard(ui: ScheduleUiState, now: Instant) {
    val record = ui.schedule?.record(ui.selectedDay)
    val queue = record?.queues?.get(ui.selectedQueue)
    val intervals = queue?.timeline.orEmpty()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(12.dp, RoundedCornerShape(18.dp), clip = false)
            .clip(RoundedCornerShape(18.dp))
            .background(Card)
            .border(1.dp, Border, RoundedCornerShape(18.dp))
            .padding(17.dp)
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column {
                Text("ДЕТАЛІЗАЦІЯ ДОБИ", color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text("Інтервали", color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.weight(1f))
            Text(
                "${intervals.size} ${intervalWord(intervals.size)}",
                color = TextMuted,
                fontSize = 11.sp
            )
        }
        Spacer(Modifier.height(12.dp))
        if (intervals.isEmpty()) {
            Text(
                emptyScheduleMessage(ui.selectedDay),
                color = TextMuted,
                fontSize = 13.sp
            )
        } else {
            intervals.forEachIndexed { index, segment ->
                if (index > 0) Spacer(Modifier.height(8.dp))
                IntervalRow(segment, ui.selectedDay)
            }
        }
    }
}

@Composable
private fun IntervalRow(segment: TimelineSegment, day: ScheduleDay) {
    val color = segment.state.color()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.025f))
            .border(1.dp, Border, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "${segment.from} – ${segment.to}",
            color = TextMain,
            fontFamily = GolosFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp
        )
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(7.dp))
        Text(
            when (segment.state) {
                SegmentState.ON -> "Світло є"
                SegmentState.OFF -> "Світла немає"
                SegmentState.POSSIBLE -> "Можливе"
                SegmentState.UNKNOWN -> "Немає даних"
            },
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun EmptySchedule(ui: ScheduleUiState) {
    val message = emptyScheduleMessage(ui.selectedDay)
    Column(
        Modifier.fillMaxWidth().padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("◷", color = BlueAccentLight, fontSize = 26.sp)
        Spacer(Modifier.height(7.dp))
        Text(message, color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        if (ui.selectedDay == ScheduleDay.TOMORROW) {
            Text("Обленерго зазвичай оновлює дані після 14:00.", color = TextMuted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Spacer(Modifier.width(6.dp))
        Text(label, color = TextMuted, fontSize = 11.sp)
    }
}

private fun ScheduleDocument.record(day: ScheduleDay) =
    days[day] ?: if (day == ScheduleDay.TODAY) {
        ScheduleRecord(date, "live", updatedAt, queues)
    } else null

private fun SegmentState.color(): Color = when (this) {
    SegmentState.ON -> PowerOn
    SegmentState.OFF -> PowerOff
    SegmentState.POSSIBLE -> PowerPossible
    SegmentState.UNKNOWN -> TextMuted
}

private fun durationMinutes(segment: TimelineSegment): Int {
    val start = segment.from.toMinutes() ?: return 0
    val end = segment.to.toMinutes() ?: return 0
    return (end - start).coerceAtLeast(0)
}

private fun intervalWord(count: Int): String = when {
    count % 10 == 1 && count % 100 != 11 -> "інтервал"
    count % 10 in 2..4 && count % 100 !in 12..14 -> "інтервали"
    else -> "інтервалів"
}

private fun emptyScheduleMessage(day: ScheduleDay): String = when (day) {
    ScheduleDay.YESTERDAY -> "Графік за вчора не збережено"
    ScheduleDay.TODAY -> "Графік на сьогодні ще не опубліковано"
    ScheduleDay.TOMORROW -> "Графік на завтра ще не опубліковано"
}

private fun countdownUntil(target: Instant, now: Instant): String {
    val seconds = (target.epochSecond - now.epochSecond).coerceAtLeast(0)
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val remainder = seconds % 60
    return "%02d:%02d:%02d".format(hours, minutes, remainder)
}
