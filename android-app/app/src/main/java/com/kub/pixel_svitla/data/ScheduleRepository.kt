package com.kub.pixel_svitla.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

private val Context.pixelDataStore by preferencesDataStore(name = "pixel_svitla")

private val queueKey = stringPreferencesKey("selected_queue")
private val scheduleJsonKey = stringPreferencesKey("schedule_json")
private val scheduleNotifyKey = booleanPreferencesKey("notify_schedule")
private val powerNotifyKey = booleanPreferencesKey("notify_power_events")
private val reminderNotifyKey = booleanPreferencesKey("notify_15_min")
private val todayFingerprintKey = stringPreferencesKey("notify_today_fingerprint")
private val tomorrowFingerprintKey = stringPreferencesKey("notify_tomorrow_fingerprint")
private val tomorrowPublishedKey = booleanPreferencesKey("notify_tomorrow_published")
private val lastTomorrowNoticeKey = stringPreferencesKey("notify_last_tomorrow")
private val lastScheduleNoticeKey = stringPreferencesKey("notify_last_schedule")
private val lastPowerNoticeKey = stringPreferencesKey("notify_last_power")
private val lastReminderKey = stringPreferencesKey("notify_last_reminder")

data class NotificationPreferences(
    val scheduleChanges: Boolean = true,
    val powerEvents: Boolean = true,
    val outageReminder: Boolean = true,
    val todayFingerprint: String? = null,
    val tomorrowFingerprint: String? = null,
    val tomorrowPublished: Boolean = false,
    val lastTomorrowNotice: String? = null,
    val lastScheduleNotice: String? = null,
    val lastPowerNotice: String? = null,
    val lastReminder: String? = null
)

data class OutageInterval(val from: String, val to: String)

data class TimelineSegment(
    val from: String,
    val to: String,
    val state: SegmentState
)

enum class SegmentState {
    ON,
    OFF,
    POSSIBLE,
    UNKNOWN
}

data class DaySchedule(
    val date: String,
    val published: Boolean,
    val updatedAt: String?,
    val lightOn: Boolean?,
    val timeline: List<TimelineSegment>,
    val outages: List<OutageInterval>
)

data class ScheduleDocument(
    val date: String,
    val updatedAt: String?,
    val queues: Map<String, DaySchedule>,
    val days: Map<ScheduleDay, ScheduleRecord>
)

data class ScheduleRecord(
    val date: String,
    val sourceStatus: String,
    val updatedAt: String?,
    val queues: Map<String, DaySchedule>
)

enum class ScheduleDay(val label: String, val offset: Long, val key: String) {
    YESTERDAY("Вчора", -1, "yesterday"),
    TODAY("Сьогодні", 0, "today"),
    TOMORROW("Завтра", 1, "tomorrow")
}

data class ScheduleUiState(
    val selectedQueue: String = "1.1",
    val selectedDay: ScheduleDay = ScheduleDay.TODAY,
    val schedule: ScheduleDocument? = null,
    val isRefreshing: Boolean = false,
    val lastError: String? = null,
    val syncStatus: String = "Перевірка...",
    val notifications: NotificationPreferences = NotificationPreferences()
)

class ScheduleRepository(context: Context) {
    private val appContext = context.applicationContext
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
    private val bundledSchedule by lazy(LazyThreadSafetyMode.NONE) {
        appContext.assets.open("schedule.json").bufferedReader().use { reader ->
            parseSchedule(reader.readText())
                ?: throw IllegalStateException("Некоректний вбудований графік")
        }
    }

    val selectedQueue: Flow<String> = appContext.pixelDataStore.data.map { preferences ->
        preferences[queueKey]?.takeIf(QUEUE_IDS::contains) ?: "1.1"
    }

    val cachedSchedule: Flow<ScheduleDocument?> = appContext.pixelDataStore.data.map { preferences ->
        preferences[scheduleJsonKey]?.let(::parseSchedule) ?: bundledSchedule
    }
    val notificationPreferences: Flow<NotificationPreferences> =
        appContext.pixelDataStore.data.map { preferences ->
            NotificationPreferences(
                scheduleChanges = preferences[scheduleNotifyKey] ?: true,
                powerEvents = preferences[powerNotifyKey] ?: true,
                outageReminder = preferences[reminderNotifyKey] ?: true,
                todayFingerprint = preferences[todayFingerprintKey],
                tomorrowFingerprint = preferences[tomorrowFingerprintKey],
                tomorrowPublished = preferences[tomorrowPublishedKey] ?: false,
                lastTomorrowNotice = preferences[lastTomorrowNoticeKey],
                lastScheduleNotice = preferences[lastScheduleNoticeKey],
                lastPowerNotice = preferences[lastPowerNoticeKey],
                lastReminder = preferences[lastReminderKey]
            )
        }

    suspend fun setSelectedQueue(queue: String) {
        if (queue !in QUEUE_IDS) return
        appContext.pixelDataStore.edit { it[queueKey] = queue }
    }

    suspend fun setNotificationPreferences(
        scheduleChanges: Boolean,
        powerEvents: Boolean,
        outageReminder: Boolean
    ) {
        appContext.pixelDataStore.edit {
            it[scheduleNotifyKey] = scheduleChanges
            it[powerNotifyKey] = powerEvents
            it[reminderNotifyKey] = outageReminder
        }
    }

    suspend fun updateNotificationTracking(update: (NotificationPreferences) -> NotificationPreferences) {
        appContext.pixelDataStore.edit { preferences ->
            val current = NotificationPreferences(
                scheduleChanges = preferences[scheduleNotifyKey] ?: true,
                powerEvents = preferences[powerNotifyKey] ?: true,
                outageReminder = preferences[reminderNotifyKey] ?: true,
                todayFingerprint = preferences[todayFingerprintKey],
                tomorrowFingerprint = preferences[tomorrowFingerprintKey],
                tomorrowPublished = preferences[tomorrowPublishedKey] ?: false,
                lastTomorrowNotice = preferences[lastTomorrowNoticeKey],
                lastScheduleNotice = preferences[lastScheduleNoticeKey],
                lastPowerNotice = preferences[lastPowerNoticeKey],
                lastReminder = preferences[lastReminderKey]
            )
            val next = update(current)
            next.todayFingerprint?.let { preferences[todayFingerprintKey] = it }
                ?: preferences.remove(todayFingerprintKey)
            next.tomorrowFingerprint?.let { preferences[tomorrowFingerprintKey] = it }
                ?: preferences.remove(tomorrowFingerprintKey)
            preferences[tomorrowPublishedKey] = next.tomorrowPublished
            next.lastTomorrowNotice?.let { preferences[lastTomorrowNoticeKey] = it }
                ?: preferences.remove(lastTomorrowNoticeKey)
            next.lastScheduleNotice?.let { preferences[lastScheduleNoticeKey] = it }
                ?: preferences.remove(lastScheduleNoticeKey)
            next.lastPowerNotice?.let { preferences[lastPowerNoticeKey] = it }
                ?: preferences.remove(lastPowerNoticeKey)
            next.lastReminder?.let { preferences[lastReminderKey] = it }
                ?: preferences.remove(lastReminderKey)
        }
    }

    suspend fun refresh(urls: List<String> = listOf(SCHEDULE_URL)): Result<ScheduleDocument> =
        withContext(Dispatchers.IO) {
            var lastError: Exception? = null
            for (baseUrl in urls) {
                if (baseUrl.isBlank()) continue
                try {
                    val url = "$baseUrl${if (baseUrl.contains("?")) "&" else "?"}t=${System.currentTimeMillis()}"
                    val request = Request.Builder().url(url).get().build()
                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            throw IllegalStateException("HTTP ${response.code} for $baseUrl")
                        }
                        val json = response.body?.string()
                            ?: throw IllegalStateException("Порожня відповідь")
                        val parsed = parseSchedule(json)
                            ?: throw IllegalStateException("Некоректний формат графіка")
                        appContext.pixelDataStore.edit { it[scheduleJsonKey] = json }
                        return@withContext Result.success(parsed)
                    }
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    lastError = error
                }
            }
            Result.failure(lastError ?: IllegalStateException("Немає доступного джерела графіка"))
        }

    companion object {
        const val SCHEDULE_URL =
            "https://raw.githubusercontent.com/KUB-Corporation/Pixel-Svitla/main/data/schedule.json"
        val QUEUE_IDS = (1..6).flatMap { group -> listOf("$group.1", "$group.2") }

        fun parseSchedule(raw: String): ScheduleDocument? {
            return try {
                val root = JsonParser.parseString(raw).asJsonObject
                val rootDate = root.string("date") ?: return null
                val rootUpdated = root.string("updatedAt")
                val rootStatus = root.string("sourceStatus") ?: "not_published"
                val rootQueues = parseQueues(
                    root.obj("queues"),
                    rootDate,
                    rootUpdated,
                    rootStatus == "no_outages"
                )
                val dayRecords = ScheduleDay.entries.associateWith { day ->
                    val date = runCatching { LocalDate.parse(rootDate).plusDays(day.offset).toString() }
                        .getOrDefault(rootDate)
                    val record = root.obj(day.key)
                    if (record == null) {
                        if (day == ScheduleDay.TODAY && rootQueues.isNotEmpty()) {
                            ScheduleRecord(rootDate, rootStatus, rootUpdated, rootQueues)
                        } else {
                            ScheduleRecord(date, "not_published", null, emptyMap())
                        }
                    } else {
                        val recordDate = record.string("date") ?: date
                        val updated = record.string("updatedAt") ?: rootUpdated
                        val sourceStatus = record.string("sourceStatus") ?: "not_published"
                        ScheduleRecord(
                            date = recordDate,
                            sourceStatus = sourceStatus,
                            updatedAt = updated,
                            queues = parseQueues(
                                record.obj("queues"),
                                recordDate,
                                updated,
                                sourceStatus == "no_outages"
                            )
                        )
                    }
                }
                ScheduleDocument(rootDate, rootUpdated, rootQueues, dayRecords)
            } catch (_: Exception) {
                null
            }
        }

        private fun parseQueues(
            queuesJson: JsonObject?,
            date: String,
            defaultUpdatedAt: String?,
            noOutages: Boolean
        ): Map<String, DaySchedule> {
            return QUEUE_IDS.mapNotNull { queueId ->
                val queue = queuesJson?.obj(queueId)
                if (queue == null && !noOutages) return@mapNotNull null
                val rawTimeline = queue?.array("timeline")
                val outages = queue?.array("outages")?.mapNotNull { element ->
                    if (!element.isJsonObject) return@mapNotNull null
                    val outage = element.asJsonObject
                    val from = outage.string("from") ?: outage.string("start") ?: return@mapNotNull null
                    val to = outage.string("to") ?: outage.string("end") ?: return@mapNotNull null
                    OutageInterval(from, to)
                }.orEmpty()
                val parsedTimeline = rawTimeline?.mapNotNull { element ->
                    if (!element.isJsonObject) return@mapNotNull null
                    val segment = element.asJsonObject
                    val stateText = segment.string("state") ?: segment.string("status")
                    val state = when {
                        stateText.equals("possible", true) -> SegmentState.POSSIBLE
                        stateText.equals("unknown", true) -> SegmentState.UNKNOWN
                        segment.bool("on") == true -> SegmentState.ON
                        segment.bool("on") == false -> SegmentState.OFF
                        else -> SegmentState.UNKNOWN
                    }
                    val from = segment.string("from") ?: return@mapNotNull null
                    val to = segment.string("to") ?: return@mapNotNull null
                    TimelineSegment(from, to, state)
                }.orEmpty()
                val timeline = when {
                    parsedTimeline.isNotEmpty() -> parsedTimeline
                    outages.isNotEmpty() -> timelineFromOutages(outages)
                    noOutages -> listOf(TimelineSegment("00:00", "24:00", SegmentState.ON))
                    else -> emptyList()
                }
                queueId to DaySchedule(
                    date = queue?.string("date") ?: date,
                    published = timeline.isNotEmpty() || outages.isNotEmpty(),
                    updatedAt = queue?.string("updatedAt") ?: defaultUpdatedAt,
                    lightOn = queue?.bool("isLightOn"),
                    timeline = timeline,
                    outages = outages
                )
            }.toMap()
        }

        private fun JsonObject.string(key: String): String? =
            get(key)?.takeUnless { it.isJsonNull }?.asString

        private fun JsonObject.bool(key: String): Boolean? =
            get(key)?.takeUnless { it.isJsonNull }?.asBoolean

        private fun JsonObject.obj(key: String): JsonObject? =
            get(key)?.takeIf { it.isJsonObject }?.asJsonObject

        private fun JsonObject.array(key: String) =
            get(key)?.takeIf { it.isJsonArray }?.asJsonArray
    }
}

private fun timelineFromOutages(outages: List<OutageInterval>): List<TimelineSegment> {
    val sorted = outages.mapNotNull { outage ->
        val start = outage.from.toMinutes() ?: return@mapNotNull null
        val end = outage.to.toMinutes()?.let { if (it == 0 && start > 0) 1440 else it }
            ?: return@mapNotNull null
        if (end <= start) null else start to end
    }.sortedBy { it.first }

    val timeline = mutableListOf<TimelineSegment>()
    var cursor = 0
    for ((start, end) in sorted) {
        val clippedStart = start.coerceAtLeast(cursor)
        if (clippedStart > cursor) {
            timeline += TimelineSegment(cursor.toClockText(), clippedStart.toClockText(), SegmentState.ON)
        }
        val clippedEnd = end.coerceAtLeast(clippedStart)
        if (clippedEnd > clippedStart) {
            timeline += TimelineSegment(clippedStart.toClockText(), clippedEnd.toClockText(), SegmentState.OFF)
            cursor = clippedEnd
        }
    }
    if (cursor < 1440) {
        timeline += TimelineSegment(cursor.toClockText(), "24:00", SegmentState.ON)
    }
    return timeline
}

fun String.toMinutes(): Int? {
    val parts = split(":")
    if (parts.size != 2) return null
    val hour = parts[0].toIntOrNull() ?: return null
    val minute = parts[1].toIntOrNull() ?: return null
    if (hour == 24 && minute == 0) return 1440
    if (hour !in 0..23 || minute !in 0..59) return null
    return hour * 60 + minute
}

fun Int.toClockText(): String = if (this == 1440) "24:00" else
    "%02d:%02d".format(this / 60, this % 60)

fun formatHours(minutes: Int): String {
    val hours = minutes / 60
    val remaining = minutes % 60
    return if (remaining == 0) "$hours год" else "$hours год ${remaining} хв"
}

fun formatUpdatedAt(value: String?): String {
    if (value.isNullOrBlank()) return "Дані графіка: Хмельницькобленерго"
    val instant = runCatching { Instant.parse(value) }.getOrNull() ?: return "Оновлення: —"
    val time = DateTimeFormatter.ofPattern("HH:mm")
        .withZone(ZoneId.of("Europe/Kyiv"))
        .format(instant)
    return "Оновлено о $time"
}

