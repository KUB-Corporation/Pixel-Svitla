package com.kub.pixel_svitla.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.TimeUnit

private val Context.pixelDataStore by preferencesDataStore(name = "pixel_svitla")

private val queueKey = stringPreferencesKey("selected_queue")
private val scheduleJsonKey = stringPreferencesKey("schedule_json")
private val historyJsonKey = stringPreferencesKey("schedule_history_json")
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

class ScheduleRepository(context: Context) {
    private val appContext = context.applicationContext
    private val gson = Gson()
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val bundledSchedule: ScheduleDocument by lazy(LazyThreadSafetyMode.NONE) {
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

    val historyByDate: Flow<Map<String, ScheduleRecord>> = appContext.pixelDataStore.data.map { preferences ->
        val raw = preferences[historyJsonKey]
        if (raw.isNullOrBlank()) {
            bundledSchedule.days.values.associateBy { it.date }
        } else {
            runCatching {
                val type = object : TypeToken<Map<String, ScheduleRecord>>() {}.type
                gson.fromJson<Map<String, ScheduleRecord>>(raw, type).orEmpty()
            }.getOrDefault(emptyMap())
        }
    }

    fun diffForQueue(queue: String): Flow<ScheduleDiffSnapshot?> =
        appContext.pixelDataStore.data.map { preferences ->
            val raw = preferences[stringPreferencesKey("schedule_diff_$queue")] ?: return@map null
            runCatching { gson.fromJson(raw, ScheduleDiffSnapshot::class.java) }.getOrNull()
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

    suspend fun refresh(urls: List<String> = DEFAULT_URLS): Result<ScheduleDocument> =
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
                        persistScheduleAndDiffs(json, parsed)
                        return@withContext Result.success(parsed)
                    }
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    lastError = error
                }
            }
            Result.failure(lastError ?: IllegalStateException("Немає доступного джерела графіка"))
        }

    private suspend fun persistScheduleAndDiffs(rawJson: String, parsed: ScheduleDocument) {
        val todayKyiv = LocalDate.now(KYIV_ZONE)
        val earliestDate = todayKyiv.minusDays(1).toString()
        val latestDate = todayKyiv.plusDays(1).toString()

        appContext.pixelDataStore.edit { preferences ->
            preferences[scheduleJsonKey] = rawJson

            // Merge and prune 3-day history so yesterday remains cached even if remote drops it
            val existingHistory: MutableMap<String, ScheduleRecord> = runCatching {
                val rawHist = preferences[historyJsonKey]
                if (rawHist.isNullOrBlank()) mutableMapOf()
                else {
                    val type = object : TypeToken<MutableMap<String, ScheduleRecord>>() {}.type
                    gson.fromJson<MutableMap<String, ScheduleRecord>>(rawHist, type) ?: mutableMapOf()
                }
            }.getOrDefault(mutableMapOf())

            parsed.days.values.forEach { rec ->
                if (rec.sourceStatus == "live" || rec.sourceStatus == "no_outages") {
                    existingHistory[rec.date] = rec
                }
            }
            val pruned = existingHistory.filterKeys { it in earliestDate..latestDate }
            preferences[historyJsonKey] = gson.toJson(pruned)

            // Track per-queue timeline diffs (mirrors js/schedule-view.js updateScheduleChanges)
            for (queueId in QUEUE_IDS) {
                val schedules = mutableMapOf<String, List<TimelineSegment>>()
                parsed.days.values.forEach { rec ->
                    if (rec.sourceStatus == "live" || rec.sourceStatus == "no_outages") {
                        val timeline = rec.queues[queueId]?.timeline.orEmpty()
                        if (timeline.isNotEmpty()) {
                            schedules[rec.date] = timeline
                        }
                    }
                }
                if (schedules.isEmpty()) continue

                val prevKey = stringPreferencesKey("prev_schedule_$queueId")
                val diffKey = stringPreferencesKey("schedule_diff_$queueId")
                val prevJson = preferences[prevKey]
                val prevMap: Map<String, List<TimelineSegment>>? = prevJson?.let {
                    runCatching {
                        val type = object : TypeToken<Map<String, List<TimelineSegment>>>() {}.type
                        gson.fromJson<Map<String, List<TimelineSegment>>>(it, type)
                    }.getOrNull()
                }

                if (prevMap == null) {
                    preferences[prevKey] = gson.toJson(schedules)
                } else {
                    val changed = schedules.any { (date, tl) ->
                        prevMap.containsKey(date) && prevMap[date] != tl
                    }
                    if (changed) {
                        val snapshot = ScheduleDiffSnapshot(
                            changedAt = Instant.now().toString(),
                            previousSchedules = prevMap,
                            currentSchedules = schedules
                        )
                        preferences[diffKey] = gson.toJson(snapshot)
                    }
                    if (schedules != prevMap) {
                        preferences[prevKey] = gson.toJson(schedules)
                    }
                }
            }
        }
    }

    companion object {
        const val SCHEDULE_URL =
            "https://raw.githubusercontent.com/KUB-Corporation/Pixel-Svitla/main/data/schedule.json"
        const val WORKER_SCHEDULE_URL =
            "https://pixel-svitla-worker.pixel-svitla.workers.dev/schedule.json"
        val DEFAULT_URLS = listOf(SCHEDULE_URL, WORKER_SCHEDULE_URL)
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
                        stateText.equals("on", true) -> SegmentState.ON
                        stateText.equals("off", true) -> SegmentState.OFF
                        segment.bool("on") == true -> SegmentState.ON
                        segment.bool("on") == false -> SegmentState.OFF
                        else -> SegmentState.UNKNOWN
                    }
                    val from = segment.string("from") ?: segment.string("start") ?: return@mapNotNull null
                    val to = segment.string("to") ?: segment.string("end") ?: return@mapNotNull null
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
        val end = outage.to.toMinutes(isEnd = true)?.let { if (it == 0 && start > 0) 1440 else it }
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
