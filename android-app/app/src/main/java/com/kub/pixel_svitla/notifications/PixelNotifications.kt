package com.kub.pixel_svitla.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.kub.pixel_svitla.MainActivity
import com.kub.pixel_svitla.R
import com.kub.pixel_svitla.data.NotificationPreferences
import com.kub.pixel_svitla.data.ScheduleDay
import com.kub.pixel_svitla.data.ScheduleDocument
import com.kub.pixel_svitla.data.SegmentState
import com.kub.pixel_svitla.data.toClockText
import com.kub.pixel_svitla.data.toMinutes
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object PixelNotifications {
    private const val STATUS_CHANNEL = "pixel_schedule_status"
    private const val CHANGE_CHANNEL = "pixel_schedule_changes"
    private const val REMINDER_CHANNEL = "pixel_schedule_reminders"
    private const val POWER_CHANNEL = "pixel_power_events"
    private const val STATUS_ID = 5101
    private const val CHANGE_ID = 5102
    private const val TOMORROW_ID = 5103
    private const val REMINDER_ID = 5104
    private const val POWER_ID = 5105
    private const val TEST_ID = 5106
    private val kyiv = ZoneId.of("Europe/Kyiv")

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
        post(context, CHANGE_CHANNEL, TEST_ID, "Pixel-Svitla · Тестове сповіщення · Черга $queue",
            "Сповіщення про графік і стан світла працюють.", false)
    }

    fun showTomorrow(context: Context, queue: String, summary: String) {
        post(context, CHANGE_CHANNEL, TOMORROW_ID, "Графік на завтра · Черга $queue",
            summary.ifBlank { "Відключень не заплановано" }, false)
    }

    fun showScheduleChanged(context: Context, queue: String, summary: String) {
        post(context, CHANGE_CHANNEL, CHANGE_ID, "Графік змінено · Черга $queue",
            summary.ifBlank { "Розклад оновлено" }, false)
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
        post(context, POWER_CHANNEL, POWER_ID, title, body, false)
    }

    fun showReminder(context: Context, queue: String, from: String, to: String) {
        post(context, REMINDER_CHANNEL, REMINDER_ID, "Через 15 хв вимкнення · Черга $queue",
            "З $from до $to", false)
    }

    fun showLiveStatus(context: Context, schedule: ScheduleDocument?, queue: String?) {
        if (queue.isNullOrBlank()) {
            NotificationManagerCompat.from(context).cancel(STATUS_ID)
            return
        }
        if (!canPost(context)) return
        ensureChannels(context)
        val now = ZonedDateTime.now(kyiv)
        val currentDate = now.toLocalDate()
        val current = schedule?.recordForCurrentDate()?.queues?.get(queue)
        val minute = now.hour * 60 + now.minute
        val segment = current?.timeline?.firstOrNull {
            val start = it.from.toMinutes()
            val end = it.to.toMinutes()
            start != null && end != null && minute >= start && minute < end
        }
        val status = when (segment?.state ?: SegmentState.UNKNOWN) {
            SegmentState.ON -> "Світло є"
            SegmentState.OFF -> "Світла немає"
            SegmentState.POSSIBLE -> "Можливе відключення"
            SegmentState.UNKNOWN -> "Графік на сьогодні відсутній"
        }
        val segmentEnd = segment?.to?.toMinutes()
        val tomorrowRecord = schedule?.days?.values?.firstOrNull {
            it.date == currentDate.plusDays(1).toString()
        }
        val tomorrowChange = if (segmentEnd == 1440 && segment != null) {
            tomorrowRecord?.queues?.get(queue)?.timeline?.firstOrNull {
                it.state != segment.state
            }
        } else null
        val nextTime = when {
            segmentEnd != null && segmentEnd < 1440 -> segmentEnd.toClockText()
            tomorrowChange != null -> tomorrowChange.from
            else -> null
        }
        val transitionAt = when {
            segmentEnd != null && segmentEnd < 1440 ->
                currentDate.atStartOfDay(kyiv).plusMinutes(segmentEnd.toLong())
            tomorrowChange != null ->
                currentDate.plusDays(1).atStartOfDay(kyiv)
                    .plusMinutes(tomorrowChange.from.toMinutes()?.toLong() ?: 0L)
            else -> null
        }
        val text = if (nextTime != null) "$status · зміна о $nextTime" else status
        val builder = NotificationCompat.Builder(context, STATUS_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF6852F0.toInt())
            .setContentTitle("Черга $queue")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(launchIntent(context, STATUS_ID))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .addAction(
                R.drawable.ic_notification,
                "Оновити",
                refreshIntent(context)
            )
        if (transitionAt != null && transitionAt.isAfter(now)) {
            builder
                .setWhen(transitionAt.toInstant().toEpochMilli())
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
        } else {
            builder.setShowWhen(false)
        }
        val notification = builder.build()
        NotificationManagerCompat.from(context).notify(STATUS_ID, notification)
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
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF6852F0.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(launchIntent(context, id))
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(!ongoing)
            .setOngoing(ongoing)
            .build()
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    private fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(STATUS_CHANNEL, "Поточний графік", NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false); enableVibration(false) }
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

    private fun refreshIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            5203,
            Intent(context, ScheduleRefreshReceiver::class.java)
                .setAction("com.kub.pixel_svitla.REFRESH_SCHEDULE"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun launchIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

object NotificationAlarmScheduler {
    private const val BOUNDARY_REQUEST = 5201
    private const val REMINDER_REQUEST = 5202
    private val kyiv = ZoneId.of("Europe/Kyiv")

    fun schedule(context: Context, schedule: ScheduleDocument?, queue: String?, settings: NotificationPreferences) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        if (queue.isNullOrBlank() || schedule == null) {
            cancel(manager, pending(context, PowerBoundaryReceiver::class.java, BOUNDARY_REQUEST, "boundary"))
            cancel(manager, pending(context, PreOutageReceiver::class.java, REMINDER_REQUEST, "PRE_OUTAGE"))
            return
        }

        val now = ZonedDateTime.now(kyiv)
        val today = schedule.record(ScheduleDay.TODAY)?.queues?.get(queue)
        val minute = now.hour * 60 + now.minute
        val current = today?.timeline?.firstOrNull { segment ->
            val start = segment.from.toMinutes()
            val end = segment.to.toMinutes()
            start != null && end != null && minute >= start && minute < end
        }
        val todayBoundary = current?.to?.toMinutes()?.takeIf { it in 1..1439 }
        val tomorrowBoundary = current?.takeIf { it.to == "24:00" }?.let { active ->
            schedule.record(ScheduleDay.TOMORROW)?.queues?.get(queue)?.timeline
                ?.firstOrNull { it.state != active.state }
                ?.from?.toMinutes()
        }
        val boundaryAt = when {
            todayBoundary != null -> now.toLocalDate().atStartOfDay(kyiv).plusMinutes(todayBoundary.toLong())
            tomorrowBoundary != null -> now.toLocalDate().plusDays(1).atStartOfDay(kyiv)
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
                    context, BOUNDARY_REQUEST, boundaryIntent,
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
            val at = LocalDate.parse(plannedDate).atStartOfDay(kyiv).plusMinutes(start.toLong()).minusMinutes(15)
            if (at.isAfter(now)) {
                val intent = Intent(context, PreOutageReceiver::class.java).apply {
                    action = "com.kub.pixel_svitla.PRE_OUTAGE"
                    putExtra("queue", queue)
                    putExtra("date", plannedDate)
                    putExtra("from", plannedOutage.from)
                    putExtra("to", plannedOutage.to)
                    putExtra("target", at.plusMinutes(15).toInstant().toEpochMilli())
                }
                scheduleAlarm(manager, at.toInstant().toEpochMilli(), PendingIntent.getBroadcast(
                    context, REMINDER_REQUEST, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                ))
            } else {
                cancel(manager, pending(context, PreOutageReceiver::class.java, REMINDER_REQUEST, "PRE_OUTAGE"))
            }
        } else {
            cancel(manager, pending(context, PreOutageReceiver::class.java, REMINDER_REQUEST, "PRE_OUTAGE"))
        }
    }

    private fun pending(context: Context, receiver: Class<out BroadcastReceiver>, request: Int, action: String) =
        PendingIntent.getBroadcast(
            context, request, Intent(context, receiver).setAction("com.kub.pixel_svitla.$action"),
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
        com.kub.pixel_svitla.data.ScheduleRecord(date, "live", updatedAt, queues)
    } else null

private fun ScheduleDocument.recordForCurrentDate() =
    days.values.firstOrNull { it.date == LocalDate.now(ZoneId.of("Europe/Kyiv")).toString() }
        ?: record(ScheduleDay.TODAY)?.takeIf {
            it.date == LocalDate.now(ZoneId.of("Europe/Kyiv")).toString()
        }

class PowerBoundaryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repository = com.kub.pixel_svitla.data.ScheduleRepository(context)
                val schedule = repository.cachedSchedule.first()
                val queue = repository.selectedQueue.first()
                val preferences = repository.notificationPreferences.first()
                val minute = ZonedDateTime.now(ZoneId.of("Europe/Kyiv")).let { it.hour * 60 + it.minute }
                val timeline = schedule?.recordForCurrentDate()?.queues?.get(queue)?.timeline.orEmpty()
                val current = timeline.firstOrNull {
                    val start = it.from.toMinutes()
                    val end = it.to.toMinutes()
                    start != null && end != null && minute >= start && minute < end
                }
                val oldState = intent.getStringExtra("previous_state")
                val previousWasOff = oldState == SegmentState.OFF.name || oldState == SegmentState.POSSIBLE.name
                val nowIsOff = current?.state == SegmentState.OFF || current?.state == SegmentState.POSSIBLE
                val transition = current != null && current.state != SegmentState.UNKNOWN &&
                    ((oldState == SegmentState.ON.name && nowIsOff) || (previousWasOff && current.state == SegmentState.ON))
                val key = "$queue:${LocalDate.now(ZoneId.of("Europe/Kyiv"))}:${current?.from}:${current?.state}"
                if (preferences.powerEvents && transition && current != null && key != preferences.lastPowerNotice) {
                    val off = nowIsOff
                    if (current.state == SegmentState.ON || off) {
                        repository.updateNotificationTracking { it.copy(lastPowerNotice = key) }
                        PixelNotifications.showPowerEvent(context, queue.orEmpty(), off, current.to)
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
                val repository = com.kub.pixel_svitla.data.ScheduleRepository(context)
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
                    target > 0L && kotlin.math.abs(target - System.currentTimeMillis() - 15 * 60_000L) < 3 * 60_000L &&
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
