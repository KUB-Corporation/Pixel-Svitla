package com.kub.pixel_svitla.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.media.AudioAttributes
import android.os.Build
import android.provider.Settings
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.kub.pixel_svitla.MainActivity
import com.kub.pixel_svitla.R
import com.kub.pixel_svitla.data.KYIV_ZONE
import com.kub.pixel_svitla.data.NotificationPreferences
import com.kub.pixel_svitla.data.ScheduleDay
import com.kub.pixel_svitla.data.ScheduleDocument
import com.kub.pixel_svitla.data.ScheduleRecord
import com.kub.pixel_svitla.data.ScheduleRepository
import com.kub.pixel_svitla.data.SegmentState
import com.kub.pixel_svitla.data.resolveMidnightContinuity
import com.kub.pixel_svitla.data.toMinutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlin.math.abs

object PixelNotifications {
    private const val STATUS_CHANNEL = "pixel_schedule_status"
    private const val CHANGE_CHANNEL = "pixel_schedule_changes"
    private const val REMINDER_CHANNEL = "pixel_schedule_reminders"
    private const val POWER_CHANNEL = "pixel_power_events"
    const val STATUS_ID = 5101
    private const val CHANGE_ID = 5102
    private const val TOMORROW_ID = 5103
    private const val REMINDER_ID = 5104
    private const val POWER_ID = 5105
    private const val TEST_ID = 5106

    fun initialize(context: Context) {
        ensureChannels(context)
    }

    fun canPost(context: Context): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun showTest(context: Context, queue: String) {
        post(
            context,
            CHANGE_CHANNEL,
            TEST_ID,
            "Pixel-Svitlo · Тестове сповіщення · Черга $queue",
            "Сповіщення про графік і стан світла працюють.",
            ongoing = false
        )
    }

    fun showTomorrow(context: Context, queue: String, summary: String) {
        post(
            context,
            CHANGE_CHANNEL,
            TOMORROW_ID,
            "Графік на завтра · Черга $queue",
            summary.ifBlank { "Відключень не заплановано" },
            ongoing = false
        )
    }

    fun showScheduleChanged(context: Context, queue: String, summary: String) {
        post(
            context,
            CHANGE_CHANNEL,
            CHANGE_ID,
            "Графік змінено · Черга $queue",
            summary.ifBlank { "Розклад оновлено" },
            ongoing = false
        )
    }

    fun showPowerEvent(context: Context, queue: String, isOff: Boolean, nextTime: String?) {
        val title = if (isOff) "Світло вимкнено · Черга $queue"
        else "Світло з'явилося · Черга $queue"
        val body = when {
            isOff && nextTime != null -> "Очікуване ввімкнення о $nextTime"
            isOff -> "Час ввімкнення уточнюється"
            nextTime != null -> "Наступне вимкнення о $nextTime"
            else -> "До кінця доби без відключень"
        }
        post(context, POWER_CHANNEL, POWER_ID, title, body, ongoing = false)
    }

    fun showReminder(context: Context, queue: String, from: String, to: String) {
        post(
            context,
            REMINDER_CHANNEL,
            REMINDER_ID,
            "Через 15 хв вимкнення · Черга $queue",
            "З $from до $to",
            ongoing = false
        )
    }

    fun buildLiveStatusNotification(
        context: Context,
        schedule: ScheduleDocument?,
        queue: String
    ): Notification {
        ensureChannels(context)
        val nowInstant = Instant.now()
        val nowKyiv = ZonedDateTime.ofInstant(nowInstant, KYIV_ZONE)
        val todayDate = nowKyiv.toLocalDate()
        val nowMinuteInt = nowKyiv.hour * 60 + nowKyiv.minute
        val nowMinuteExact = nowKyiv.hour * 60f + nowKyiv.minute + nowKyiv.second / 60f

        val todayRecord = schedule?.recordForCurrentDate()
        val queueData = todayRecord?.queues?.get(queue)
        val timeline = queueData?.timeline.orEmpty()
        val published = todayRecord != null &&
            (todayRecord.sourceStatus == "live" || todayRecord.sourceStatus == "no_outages") &&
            timeline.isNotEmpty()

        val currentSegment = if (published) {
            timeline.firstOrNull { seg ->
                val s = seg.from.toMinutes()
                val e = seg.to.toMinutes(isEnd = true)
                s != null && e != null && nowMinuteInt in s until e
            }
        } else null

        val tomorrowRecord = schedule?.days?.values?.firstOrNull {
            it.date == todayDate.plusDays(1).toString()
        }
        val tomorrowTimeline = tomorrowRecord?.queues?.get(queue)?.timeline.orEmpty()
        val tomorrowPublished = tomorrowRecord != null &&
            (tomorrowRecord.sourceStatus == "live" || tomorrowRecord.sourceStatus == "no_outages") &&
            tomorrowTimeline.isNotEmpty()

        val continuity = if (currentSegment != null) {
            resolveMidnightContinuity(timeline, currentSegment, tomorrowTimeline, tomorrowPublished)
        } else null

        // Dynamic countdown format: HH:MM:SS -> MM:SS -> SSс
        val timerText = if (continuity != null && continuity.hasNextChange) {
            val targetInstant = todayDate.atStartOfDay(KYIV_ZONE).toInstant()
                .plusSeconds(continuity.minutesUntilChange * 60L)
            formatDynamicCountdown((targetInstant.epochSecond - nowInstant.epochSecond).coerceAtLeast(0))
        } else {
            ""
        }

        val nextChangeMinuteToday = if (continuity != null && continuity.hasNextChange && continuity.minutesUntilChange < 1440) {
            continuity.minutesUntilChange
        } else null

        val isNightMode = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

        val timelineBitmap = NotificationTimelineRenderer.renderTimelineBitmap(
            context = context,
            segments = timeline,
            published = published,
            nowMinuteExact = nowMinuteExact,
            nextChangeMinute = nextChangeMinuteToday,
            nextChangeState = continuity?.nextState,
            isNightMode = isNightMode
        )

        val baseTextColor = if (isNightMode) Color.parseColor("#F4F4F8") else Color.parseColor("#141622")
        val timerAccentColor: Int? = when {
            currentSegment?.state == SegmentState.OFF ->
                if (isNightMode) Color.parseColor("#58B478") else Color.parseColor("#2E7D4E")
            currentSegment?.state == SegmentState.ON && continuity?.hasNextChange == true ->
                if (isNightMode) Color.parseColor("#E06354") else Color.parseColor("#D14334")
            else -> null
        }

        val queueBitmap = NotificationTimelineRenderer.renderPixelTextBitmap(
            text = "Черга $queue",
            typeface = com.kub.pixel_svitla.ui.theme.PixelTypefaceHelper.uiPixelTypeface(context, weight = 700),
            textColor = baseTextColor,
            textSizePx = 50f,
            letterSpacingEm = 0.04f
        )
        val timerBitmap = if (timerText.isNotEmpty()) {
            NotificationTimelineRenderer.renderPixelTextBitmap(
                text = timerText,
                typeface = com.kub.pixel_svitla.ui.theme.PixelTypefaceHelper.dotoTypeface(context, extraBold = true),
                textColor = timerAccentColor ?: baseTextColor,
                textSizePx = 54f,
                letterSpacingEm = 0.04f
            )
        } else null

        val collapsedViews = RemoteViews(context.packageName, R.layout.notification_live_collapsed).apply {
            setImageViewBitmap(R.id.notif_queue_image, queueBitmap)
            if (timerBitmap != null) {
                setViewVisibility(R.id.notif_timer_image, View.VISIBLE)
                setImageViewBitmap(R.id.notif_timer_image, timerBitmap)
            } else {
                setViewVisibility(R.id.notif_timer_image, View.GONE)
            }
            setImageViewBitmap(R.id.notif_timeline_image, timelineBitmap)
        }

        return NotificationCompat.Builder(context, STATUS_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification_empty)
            .setColor(0xFF6852F0.toInt())
            .setContentTitle("Черга $queue")
            .setContentText(timerText.ifEmpty { "00:00 – 24:00" })
            .setCustomContentView(collapsedViews)
            .setContentIntent(launchIntent(context, STATUS_ID))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    fun showLiveStatus(context: Context, schedule: ScheduleDocument?, queue: String?) {
        if (queue.isNullOrBlank()) {
            NotificationManagerCompat.from(context).cancel(STATUS_ID)
            return
        }
        if (!canPost(context)) return
        val notification = buildLiveStatusNotification(context, schedule, queue)
        runCatching {
            NotificationManagerCompat.from(context).notify(STATUS_ID, notification)
        }
    }

    private fun formatDynamicCountdown(totalSeconds: Long): String {
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return when {
            hours > 0 -> "%02d:%02d:%02d".format(hours, minutes, seconds)
            minutes > 0 -> "%02d:%02d".format(minutes, seconds)
            else -> "${seconds}с"
        }
    }

    private fun post(
        context: Context,
        channel: String,
        id: Int,
        title: String,
        body: String,
        ongoing: Boolean
    ) {
        if (!canPost(context)) return
        ensureChannels(context)
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification_logo)
            .setColor(0xFF6852F0.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(launchIntent(context, id))
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(!ongoing)
            .setOngoing(ongoing)
        runCatching {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        }
    }

    private fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(STATUS_CHANNEL, "Поточний графік", NotificationManager.IMPORTANCE_LOW)
                .apply {
                    setShowBadge(false)
                    enableVibration(false)
                    setSound(null, null)
                }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANGE_CHANNEL, "Зміни графіка та розклад на завтра", NotificationManager.IMPORTANCE_HIGH)
                .withSoundAndVibration()
        )
        manager.createNotificationChannel(
            NotificationChannel(POWER_CHANNEL, "Вимкнення та ввімкнення світла", NotificationManager.IMPORTANCE_HIGH)
                .withSoundAndVibration()
        )
        manager.createNotificationChannel(
            NotificationChannel(REMINDER_CHANNEL, "Попередження за 15 хв до вимкнення", NotificationManager.IMPORTANCE_HIGH)
                .withSoundAndVibration()
        )
    }

    private fun NotificationChannel.withSoundAndVibration() = apply {
        enableVibration(true)
        setSound(
            Settings.System.DEFAULT_NOTIFICATION_URI,
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
    }

    private fun launchIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

object NotificationAlarmScheduler {
    private const val BOUNDARY_REQUEST = 5201
    private const val REMINDER_REQUEST = 5202

    fun schedule(
        context: Context,
        schedule: ScheduleDocument?,
        queue: String?,
        settings: NotificationPreferences
    ) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        if (queue.isNullOrBlank() || schedule == null) {
            cancel(manager, pending(context, PowerBoundaryReceiver::class.java, BOUNDARY_REQUEST, "boundary"))
            cancel(manager, pending(context, PreOutageReceiver::class.java, REMINDER_REQUEST, "PRE_OUTAGE"))
            return
        }

        val now = ZonedDateTime.now(KYIV_ZONE)
        val today = schedule.record(ScheduleDay.TODAY)?.queues?.get(queue)
        val minute = now.hour * 60 + now.minute
        val current = today?.timeline?.firstOrNull { segment ->
            val start = segment.from.toMinutes()
            val end = segment.to.toMinutes(isEnd = true)
            start != null && end != null && minute >= start && minute < end
        }
        val todayBoundary = current?.to?.toMinutes(isEnd = true)?.takeIf { it in 1..1439 }
        val tomorrowBoundary = current?.takeIf { it.to == "24:00" }?.let { active ->
            schedule.record(ScheduleDay.TOMORROW)?.queues?.get(queue)?.timeline
                ?.firstOrNull { it.state != active.state }
                ?.from?.toMinutes()
        }
        val boundaryAt = when {
            todayBoundary != null -> now.toLocalDate().atStartOfDay(KYIV_ZONE).plusMinutes(todayBoundary.toLong())
            tomorrowBoundary != null -> now.toLocalDate().plusDays(1).atStartOfDay(KYIV_ZONE)
                .plusMinutes(tomorrowBoundary.toLong())
            else -> null
        }
        if (settings.powerEvents && boundaryAt != null && current != null) {
            val at = boundaryAt.plusSeconds(1)
            val boundaryIntent = Intent(context, PowerBoundaryReceiver::class.java).apply {
                action = "com.kub.pixel_svitla.boundary"
                putExtra("previous_state", current.state.name)
            }
            scheduleAlarm(
                manager,
                at.toInstant().toEpochMilli(),
                PendingIntent.getBroadcast(
                    context,
                    BOUNDARY_REQUEST,
                    boundaryIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
        } else {
            cancel(manager, pending(context, PowerBoundaryReceiver::class.java, BOUNDARY_REQUEST, "boundary"))
        }

        var outage = today?.timeline?.firstOrNull { segment ->
            val start = segment.from.toMinutes()
            start != null && start > minute &&
                (segment.state == SegmentState.OFF || segment.state == SegmentState.POSSIBLE)
        }
        var outageDate = today?.date
        if (outage == null) {
            val tomorrow = schedule.record(ScheduleDay.TOMORROW)?.queues?.get(queue)
            outage = tomorrow?.timeline?.firstOrNull {
                it.state == SegmentState.OFF || it.state == SegmentState.POSSIBLE
            }
            outageDate = tomorrow?.date
        }
        val plannedOutage = outage
        val plannedDate = outageDate
        if (settings.outageReminder && plannedOutage != null && plannedDate != null) {
            val start = plannedOutage.from.toMinutes() ?: return
            val at = LocalDate.parse(plannedDate).atStartOfDay(KYIV_ZONE)
                .plusMinutes(start.toLong())
                .minusMinutes(15)
            if (at.isAfter(now)) {
                val intent = Intent(context, PreOutageReceiver::class.java).apply {
                    action = "com.kub.pixel_svitla.PRE_OUTAGE"
                    putExtra("queue", queue)
                    putExtra("date", plannedDate)
                    putExtra("from", plannedOutage.from)
                    putExtra("to", plannedOutage.to)
                    putExtra("target", at.plusMinutes(15).toInstant().toEpochMilli())
                }
                scheduleAlarm(
                    manager,
                    at.toInstant().toEpochMilli(),
                    PendingIntent.getBroadcast(
                        context,
                        REMINDER_REQUEST,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
            } else {
                cancel(manager, pending(context, PreOutageReceiver::class.java, REMINDER_REQUEST, "PRE_OUTAGE"))
            }
        } else {
            cancel(manager, pending(context, PreOutageReceiver::class.java, REMINDER_REQUEST, "PRE_OUTAGE"))
        }
    }

    private fun pending(
        context: Context,
        receiver: Class<out BroadcastReceiver>,
        request: Int,
        action: String
    ) = PendingIntent.getBroadcast(
        context,
        request,
        Intent(context, receiver).setAction("com.kub.pixel_svitla.$action"),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun scheduleAlarm(manager: AlarmManager, at: Long, intent: PendingIntent) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !manager.canScheduleExactAlarms()) {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
            } else {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
            }
        } catch (_: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        }
    }

    private fun cancel(manager: AlarmManager, intent: PendingIntent) {
        manager.cancel(intent)
        intent.cancel()
    }
}

private fun ScheduleDocument.record(day: ScheduleDay) =
    days[day] ?: if (day == ScheduleDay.TODAY) {
        ScheduleRecord(date, "live", updatedAt, queues)
    } else null

private fun ScheduleDocument.recordForCurrentDate() =
    days.values.firstOrNull { it.date == LocalDate.now(KYIV_ZONE).toString() }
        ?: record(ScheduleDay.TODAY)?.takeIf {
            it.date == LocalDate.now(KYIV_ZONE).toString()
        }

class PowerBoundaryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repository = ScheduleRepository(context)
                val schedule = repository.cachedSchedule.first()
                val queue = repository.selectedQueue.first()
                val preferences = repository.notificationPreferences.first()
                val minute = ZonedDateTime.now(KYIV_ZONE).let { it.hour * 60 + it.minute }
                val timeline = schedule?.recordForCurrentDate()?.queues?.get(queue)?.timeline.orEmpty()
                val current = timeline.firstOrNull {
                    val start = it.from.toMinutes()
                    val end = it.to.toMinutes(isEnd = true)
                    start != null && end != null && minute >= start && minute < end
                }
                val oldState = intent.getStringExtra("previous_state")
                val previousWasOff = oldState == SegmentState.OFF.name || oldState == SegmentState.POSSIBLE.name
                val nowIsOff = current?.state == SegmentState.OFF || current?.state == SegmentState.POSSIBLE
                val transition = current != null && current.state != SegmentState.UNKNOWN &&
                    ((oldState == SegmentState.ON.name && nowIsOff) || (previousWasOff && current.state == SegmentState.ON))
                val key = "$queue:${LocalDate.now(KYIV_ZONE)}:${current?.from}:${current?.state}"
                if (preferences.powerEvents && transition && current != null && key != preferences.lastPowerNotice) {
                    if (current.state == SegmentState.ON || nowIsOff) {
                        repository.updateNotificationTracking { it.copy(lastPowerNotice = key) }
                        PixelNotifications.showPowerEvent(context, queue, nowIsOff, current.to)
                    }
                }
                PixelNotifications.showLiveStatus(context, schedule, queue)
                NotificationAlarmScheduler.schedule(context, schedule, queue, preferences)
                ScheduleMonitorWorker.enqueueNow(context)
            } finally {
                pending.finish()
            }
        }
    }
}

class PreOutageReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repository = ScheduleRepository(context)
                val settings = repository.notificationPreferences.first()
                val queue = intent.getStringExtra("queue").orEmpty()
                val from = intent.getStringExtra("from").orEmpty()
                val to = intent.getStringExtra("to").orEmpty()
                val date = intent.getStringExtra("date").orEmpty()
                val target = intent.getLongExtra("target", 0L)
                val schedule = repository.cachedSchedule.first()
                val day = schedule?.days?.values?.firstOrNull { it.date == date }
                val daySchedule = day?.queues?.get(queue)
                val valid = settings.outageReminder &&
                    target > 0L &&
                    abs(target - System.currentTimeMillis() - 15 * 60_000L) < 3 * 60_000L &&
                    daySchedule?.timeline?.any { it.from == from && it.to == to && it.state != SegmentState.ON } == true
                val key = "$queue:$date:$from"
                if (valid && key != settings.lastReminder) {
                    repository.updateNotificationTracking { it.copy(lastReminder = key) }
                    PixelNotifications.showReminder(context, queue, from, to)
                }
                ScheduleMonitorWorker.enqueueNow(context)
            } finally {
                pending.finish()
            }
        }
    }
}

class ScheduleRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ScheduleMonitorWorker.enqueueNow(context, manual = true)
    }
}
