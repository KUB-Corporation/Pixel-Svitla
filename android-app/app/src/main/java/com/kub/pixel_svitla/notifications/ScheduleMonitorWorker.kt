package com.kub.pixel_svitla.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.kub.pixel_svitla.data.ScheduleDay
import com.kub.pixel_svitla.data.ScheduleDocument
import com.kub.pixel_svitla.data.ScheduleRecord
import com.kub.pixel_svitla.data.SegmentState
import com.kub.pixel_svitla.data.ScheduleRepository
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

class ScheduleMonitorWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val repository = ScheduleRepository(applicationContext)
        val queue = repository.selectedQueue.first()
        val manual = inputData.getBoolean("manual", false)
        val urls = listOf(
            WORKER_SCHEDULE_URL,
            ScheduleRepository.SCHEDULE_URL
        )
        val result = repository.refresh(urls)
        val newSchedule = result.getOrElse { return Result.retry() }
        val settings = repository.notificationPreferences.first()

        if (!queue.isNullOrBlank()) {
            val today = newSchedule.dayFingerprint(queue, ScheduleDay.TODAY)
            val tomorrow = newSchedule.dayFingerprint(queue, ScheduleDay.TOMORROW)
            val trackedToday = settings.todayFingerprint?.takeIf { it.startsWith("$queue|") }?.substringAfter("|")
            val trackedTomorrow = settings.tomorrowFingerprint?.takeIf { it.startsWith("$queue|") }?.substringAfter("|")
            val wasTomorrowPublished = settings.tomorrowPublished &&
                settings.tomorrowFingerprint?.startsWith("$queue|") == true
            val wasInitialized = trackedToday != null || trackedTomorrow != null
            val tomorrowNowPublished = tomorrow != null

            if (!manual && wasInitialized && settings.scheduleChanges) {
                if (!wasTomorrowPublished && tomorrowNowPublished) {
                    val noticeKey = "$queue:${newSchedule.date}:$tomorrow"
                    if (noticeKey != settings.lastTomorrowNotice && PixelNotifications.canPost(applicationContext)) {
                        repository.updateNotificationTracking { it.copy(lastTomorrowNotice = noticeKey) }
                        PixelNotifications.showTomorrow(
                            applicationContext,
                            queue,
                            newSchedule.dayRecord(ScheduleDay.TOMORROW)?.notificationSummary(queue)
                                ?: "Відключень не заплановано"
                        )
                    }
                }

                val todayChanged = trackedToday != today && (trackedToday != null || today != null)
                val tomorrowChanged = wasTomorrowPublished && trackedTomorrow != tomorrow &&
                    (trackedTomorrow != null || tomorrow != null)
                if (todayChanged || tomorrowChanged) {
                    val changeKey = "$queue:${newSchedule.date}:${today.orEmpty()}:${tomorrow.orEmpty()}"
                    if (changeKey != settings.lastScheduleNotice && PixelNotifications.canPost(applicationContext)) {
                        repository.updateNotificationTracking { it.copy(lastScheduleNotice = changeKey) }
                        val summary = when {
                            todayChanged && tomorrowChanged ->
                                "Сьогодні: ${newSchedule.dayRecord(ScheduleDay.TODAY)?.notificationSummary(queue) ?: "графік знято"} · Завтра: ${newSchedule.dayRecord(ScheduleDay.TOMORROW)?.notificationSummary(queue) ?: "графік знято"}"
                            tomorrowChanged ->
                                "Завтра: ${newSchedule.dayRecord(ScheduleDay.TOMORROW)?.notificationSummary(queue) ?: "графік знято"}"
                            else ->
                                newSchedule.dayRecord(ScheduleDay.TODAY)?.notificationSummary(queue) ?: "Графік на сьогодні знято"
                        }
                        PixelNotifications.showScheduleChanged(applicationContext, queue, summary)
                    }
                }
            }

            repository.updateNotificationTracking {
                it.copy(
                    todayFingerprint = "$queue|${today.orEmpty()}",
                    tomorrowFingerprint = "$queue|${tomorrow.orEmpty()}",
                    tomorrowPublished = tomorrowNowPublished
                )
            }
            PixelNotifications.showLiveStatus(applicationContext, newSchedule, queue)
            NotificationAlarmScheduler.schedule(applicationContext, newSchedule, queue, settings)
        }
        return Result.success()
    }

    companion object {
        private const val PERIODIC_WORK = "pixel_svitla_schedule_monitor"
        private const val REFRESH_WORK = "pixel_svitla_schedule_refresh"
        private const val WORKER_SCHEDULE_URL =
            "https://pixel-svitla-worker.pixel-svitla.workers.dev/schedule.json"

        fun ensureScheduled(context: Context) {
            val request = PeriodicWorkRequestBuilder<ScheduleMonitorWorker>(15, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun enqueueNow(context: Context, manual: Boolean = false) {
            val request = OneTimeWorkRequestBuilder<ScheduleMonitorWorker>()
                .setInputData(androidx.work.workDataOf("manual" to manual))
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                REFRESH_WORK,
                ExistingWorkPolicy.KEEP,
                request
            )
        }
    }
}

private fun ScheduleDocument.dayFingerprint(queue: String, day: ScheduleDay): String? {
    val record = dayRecord(day) ?: return null
    if (record.sourceStatus != "live" && record.sourceStatus != "no_outages") return null
    val schedule = record.queues[queue] ?: return null
    if (!schedule.published) return null
    return "${record.date}|${record.sourceStatus}|" +
        schedule.timeline.joinToString("|") { "${it.from}-${it.to}:${it.state.name}" }
}

private fun ScheduleDocument.dayRecord(day: ScheduleDay) =
    days[day] ?: if (day == ScheduleDay.TODAY) {
        ScheduleRecord(date, "live", updatedAt, queues)
    } else null

private fun ScheduleRecord.notificationSummary(queue: String): String {
    val schedule = queues[queue] ?: return "Графік знято"
    val outages = schedule.timeline.filter {
        it.state == SegmentState.OFF || it.state == SegmentState.POSSIBLE
    }
    if (outages.isEmpty()) return "Відключень не заплановано"
    return "Вимкнення: " + outages.joinToString(", ") { "${it.from}–${it.to}" }
}

class ScheduleBootReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: android.content.Intent) {
        ScheduleMonitorWorker.ensureScheduled(context)
        ScheduleMonitorWorker.enqueueNow(context)
    }
}
