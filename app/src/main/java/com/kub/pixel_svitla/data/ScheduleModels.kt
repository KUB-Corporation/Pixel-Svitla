package com.kub.pixel_svitla.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.max
import kotlin.math.min

val KYIV_ZONE: ZoneId = ZoneId.of("Europe/Kyiv")

enum class SegmentState {
    ON,
    OFF,
    POSSIBLE,
    UNKNOWN
}

enum class ScheduleDay(val label: String, val offset: Long, val key: String) {
    YESTERDAY("Вчора", -1, "yesterday"),
    TODAY("Сьогодні", 0, "today"),
    TOMORROW("Завтра", 1, "tomorrow")
}

enum class IntervalPhase {
    PAST,
    CURRENT,
    FUTURE
}

data class OutageInterval(val from: String, val to: String)

data class TimelineSegment(
    val from: String,
    val to: String,
    val state: SegmentState
)

data class DaySchedule(
    val date: String,
    val published: Boolean,
    val updatedAt: String?,
    val lightOn: Boolean?,
    val timeline: List<TimelineSegment>,
    val outages: List<OutageInterval>
)

data class ScheduleRecord(
    val date: String,
    val sourceStatus: String,
    val updatedAt: String?,
    val queues: Map<String, DaySchedule>
)

data class ScheduleDocument(
    val date: String,
    val updatedAt: String?,
    val queues: Map<String, DaySchedule>,
    val days: Map<ScheduleDay, ScheduleRecord>
)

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

data class VisualSegment(
    val startMinute: Int,
    val endMinute: Int,
    val state: SegmentState,
    val vStartPct: Float,
    val vEndPct: Float
)

data class BoundaryLabelItem(
    val minute: Int,
    val pct: Float,
    val isPowerOn: Boolean,
    val priority: Int
)

data class MidnightContinuity(
    val hasNextChange: Boolean,
    val minutesUntilChange: Int,
    val nextChangeLabel: String?,
    val nextState: SegmentState?,
    val nextDurationMinutes: Int?,
    val totalEndMinuteFromTodayStart: Int,
    val totalEndLabel: String
)

data class ScheduleDiffSnapshot(
    val changedAt: String,
    val previousSchedules: Map<String, List<TimelineSegment>>,
    val currentSchedules: Map<String, List<TimelineSegment>>
)

data class ScheduleUiState(
    val selectedQueue: String = "1.1",
    val selectedDay: ScheduleDay = ScheduleDay.TODAY,
    val schedule: ScheduleDocument? = null,
    val historyByDate: Map<String, ScheduleRecord> = emptyMap(),
    val scheduleDiff: ScheduleDiffSnapshot? = null,
    val isRefreshing: Boolean = false,
    val lastError: String? = null,
    val syncStatus: String = "Перевірка...",
    val lastSyncTimeText: String = "—",
    val notifications: NotificationPreferences = NotificationPreferences()
)

fun ScheduleDocument.recordForDay(
    day: ScheduleDay,
    historyByDate: Map<String, ScheduleRecord> = emptyMap(),
    todayDate: LocalDate = LocalDate.now(KYIV_ZONE)
): ScheduleRecord? {
    val targetDate = todayDate.plusDays(day.offset).toString()
    days.values.firstOrNull { it.date == targetDate }?.let { rec ->
        if (rec.sourceStatus == "live" || rec.sourceStatus == "no_outages") return rec
    }
    historyByDate[targetDate]?.let { rec ->
        if (rec.sourceStatus == "live" || rec.sourceStatus == "no_outages") return rec
    }
    return days[day] ?: if (day == ScheduleDay.TODAY && date == targetDate) {
        ScheduleRecord(date, "live", updatedAt, queues)
    } else null
}

fun String.toMinutes(isEnd: Boolean = false): Int? {
    val parts = trim().split(":")
    if (parts.size != 2) return null
    val hour = parts[0].toIntOrNull() ?: return null
    val minute = parts[1].toIntOrNull() ?: return null
    if (hour == 24 && minute == 0) return 1440
    if (isEnd && hour == 24 && minute == 0) return 1440
    if (hour !in 0..23 || minute !in 0..59) return null
    return hour * 60 + minute
}

fun Int.toClockText(isEnd: Boolean = false): String =
    if ((isEnd && this == 1440) || this == 1440) "24:00"
    else {
        val norm = ((this % 1440) + 1440) % 1440
        "%02d:%02d".format(norm / 60, norm % 60)
    }

fun formatDuration(minutes: Int): String {
    val safe = minutes.coerceAtLeast(0)
    val hours = safe / 60
    val mins = safe % 60
    return when {
        hours == 0 -> "$mins хв"
        mins == 0 -> "$hours год"
        else -> "$hours год $mins хв"
    }
}

fun formatHours(minutes: Int): String = formatDuration(minutes)

fun formatIntervalCount(count: Int): String {
    val lastTwo = count % 100
    val last = count % 10
    val suffix = when {
        lastTwo in 11..14 -> "інтервалів"
        last == 1 -> "інтервал"
        last in 2..4 -> "інтервали"
        else -> "інтервалів"
    }
    return "$count $suffix"
}

fun formatUpdatedAt(value: String?): String {
    if (value.isNullOrBlank()) return "Дані графіка: Хмельницькобленерго"
    val instant = runCatching { Instant.parse(value) }.getOrNull() ?: return "Оновлено нещодавно"
    val time = DateTimeFormatter.ofPattern("HH:mm")
        .withZone(KYIV_ZONE)
        .format(instant)
    return "Оновлено о $time"
}

fun durationMinutes(segment: TimelineSegment): Int {
    val start = segment.from.toMinutes() ?: return 0
    val end = segment.to.toMinutes(isEnd = true) ?: return 0
    return (end - start).coerceAtLeast(0)
}

fun intervalPhase(day: ScheduleDay, startMinute: Int, endMinute: Int, nowMinute: Int): IntervalPhase =
    when {
        day == ScheduleDay.YESTERDAY -> IntervalPhase.PAST
        day == ScheduleDay.TOMORROW -> IntervalPhase.FUTURE
        endMinute <= nowMinute -> IntervalPhase.PAST
        startMinute <= nowMinute && nowMinute < endMinute -> IntervalPhase.CURRENT
        else -> IntervalPhase.FUTURE
    }

fun computeVisualSegments(segments: List<TimelineSegment>): List<VisualSegment> {
    val slots = mutableListOf<Triple<Int, Int, SegmentState>>()
    var cursor = 0
    for (seg in segments) {
        val start = seg.from.toMinutes() ?: continue
        var end = seg.to.toMinutes(isEnd = true) ?: continue
        if (end == 0 && start > 0) end = 1440
        if (end <= start) continue
        val clampedStart = start.coerceAtLeast(cursor)
        if (clampedStart > cursor) {
            slots += Triple(cursor, clampedStart, SegmentState.UNKNOWN)
        }
        val clampedEnd = end.coerceAtLeast(clampedStart)
        if (clampedEnd > clampedStart) {
            slots += Triple(clampedStart, clampedEnd, seg.state)
            cursor = clampedEnd
        }
    }
    if (cursor < 1440) {
        slots += Triple(cursor, 1440, SegmentState.UNKNOWN)
    }
    if (slots.isEmpty()) {
        return listOf(VisualSegment(0, 1440, SegmentState.UNKNOWN, 0f, 100f))
    }
    if (slots.size == 1) {
        val only = slots.first()
        return listOf(VisualSegment(only.first, only.second, only.third, 0f, 100f))
    }

    val n = slots.size
    val minFrac = min(0.135f, 0.82f / n)
    val rawFracs = slots.map { (it.second - it.first) / 1440f }
    var deficits = 0f
    var excesses = 0f
    for (r in rawFracs) {
        if (r < minFrac) deficits += minFrac - r
        else excesses += r - minFrac
    }
    val visualFracs = rawFracs.map { r ->
        if (deficits <= 0f || excesses <= 0f) r
        else if (r < minFrac) minFrac
        else r - deficits * ((r - minFrac) / excesses)
    }

    var accPct = 0f
    return slots.mapIndexed { idx, slot ->
        val vStart = accPct
        val isLast = idx == n - 1
        accPct = if (isLast) 100f else accPct + visualFracs[idx] * 100f
        VisualSegment(slot.first, slot.second, slot.third, vStart, accPct)
    }
}

fun interpolateVisualPct(visualSegments: List<VisualSegment>, minuteExact: Float): Float {
    if (visualSegments.isEmpty()) return (minuteExact / 14.4f).coerceIn(0f, 100f)
    if (minuteExact <= 0f) return 0f
    if (minuteExact >= 1440f) return 100f
    for (seg in visualSegments) {
        if (minuteExact >= seg.startMinute && minuteExact <= seg.endMinute) {
            val span = max(1, seg.endMinute - seg.startMinute).toFloat()
            val t = (minuteExact - seg.startMinute) / span
            return seg.vStartPct + t * (seg.vEndPct - seg.vStartPct)
        }
    }
    return (minuteExact / 14.4f).coerceIn(0f, 100f)
}

fun buildBoundaryItems(visualSegments: List<VisualSegment>, published: Boolean): List<BoundaryLabelItem> {
    if (!published || visualSegments.isEmpty()) {
        return listOf(0, 360, 720, 1080, 1440).mapIndexed { idx, minute ->
            BoundaryLabelItem(
                minute = minute,
                pct = minute / 14.4f,
                isPowerOn = false,
                priority = if (idx == 0 || idx == 4) 1 else 2
            )
        }
    }
    val items = mutableListOf<BoundaryLabelItem>()
    items += BoundaryLabelItem(0, 0f, isPowerOn = false, priority = 1)
    for (i in 1 until visualSegments.size) {
        val prev = visualSegments[i - 1]
        val curr = visualSegments[i]
        val isPowerOn = (prev.state == SegmentState.OFF || prev.state == SegmentState.POSSIBLE) &&
            curr.state == SegmentState.ON
        items += BoundaryLabelItem(curr.startMinute, curr.vStartPct, isPowerOn, priority = 2)
    }
    items += BoundaryLabelItem(1440, 100f, isPowerOn = false, priority = 1)
    return items
}

fun resolveMidnightContinuity(
    todayTimeline: List<TimelineSegment>,
    currentSegment: TimelineSegment,
    tomorrowTimeline: List<TimelineSegment>,
    tomorrowPublished: Boolean
): MidnightContinuity {
    val currentEnd = currentSegment.to.toMinutes(isEnd = true) ?: 1440
    if (currentEnd < 1440) {
        val nextToday = todayTimeline.firstOrNull {
            val start = it.from.toMinutes() ?: 0
            start >= currentEnd
        }
        val nextDur = nextToday?.let { durationMinutes(it) }
        return MidnightContinuity(
            hasNextChange = true,
            minutesUntilChange = currentEnd,
            nextChangeLabel = currentEnd.toClockText(isEnd = false),
            nextState = nextToday?.state
                ?: if (currentSegment.state == SegmentState.ON) SegmentState.OFF else SegmentState.ON,
            nextDurationMinutes = nextDur,
            totalEndMinuteFromTodayStart = currentEnd,
            totalEndLabel = currentEnd.toClockText(isEnd = false)
        )
    }

    if (tomorrowPublished && tomorrowTimeline.isNotEmpty()) {
        var cursor = 0
        var changeMinuteTomorrow: Int? = null
        var nextTomorrow: TimelineSegment? = null
        for (item in tomorrowTimeline) {
            val start = item.from.toMinutes() ?: continue
            val end = item.to.toMinutes(isEnd = true) ?: continue
            if (start > cursor) {
                changeMinuteTomorrow = cursor
                nextTomorrow = TimelineSegment(cursor.toClockText(), start.toClockText(isEnd = true), SegmentState.UNKNOWN)
                break
            }
            if (item.state != currentSegment.state) {
                changeMinuteTomorrow = start
                nextTomorrow = item
                break
            }
            cursor = end
        }
        if (changeMinuteTomorrow != null) {
            return MidnightContinuity(
                hasNextChange = true,
                minutesUntilChange = 1440 + changeMinuteTomorrow,
                nextChangeLabel = changeMinuteTomorrow.toClockText(isEnd = changeMinuteTomorrow == 1440),
                nextState = nextTomorrow?.state ?: SegmentState.UNKNOWN,
                nextDurationMinutes = nextTomorrow?.let { durationMinutes(it) },
                totalEndMinuteFromTodayStart = 1440 + changeMinuteTomorrow,
                totalEndLabel = changeMinuteTomorrow.toClockText(isEnd = changeMinuteTomorrow == 1440)
            )
        }
    }

    return MidnightContinuity(
        hasNextChange = false,
        minutesUntilChange = 1440,
        nextChangeLabel = null,
        nextState = null,
        nextDurationMinutes = null,
        totalEndMinuteFromTodayStart = 1440,
        totalEndLabel = "24:00"
    )
}

fun findChangedIntervals(
    currentIntervals: List<TimelineSegment>,
    previousIntervals: List<TimelineSegment>?
): Map<Int, TimelineSegment?> {
    val changes = mutableMapOf<Int, TimelineSegment?>()
    if (previousIntervals == null) return changes
    val usedPrevious = mutableSetOf<Int>()
    val unmatched = mutableListOf<Pair<Int, TimelineSegment>>()

    currentIntervals.forEachIndexed { index, current ->
        val exact = previousIntervals.indexOfFirst { prev ->
            prev.from == current.from && prev.to == current.to && prev.state == current.state
        }.takeIf { it >= 0 && !usedPrevious.contains(it) }
            ?: previousIntervals.indices.firstOrNull { prevIdx ->
                !usedPrevious.contains(prevIdx) &&
                    previousIntervals[prevIdx].from == current.from &&
                    previousIntervals[prevIdx].to == current.to &&
                    previousIntervals[prevIdx].state == current.state
            }
        if (exact != null) {
            usedPrevious += exact
        } else {
            unmatched += index to current
        }
    }

    for ((index, current) in unmatched) {
        val cStart = current.from.toMinutes() ?: 0
        val cEnd = current.to.toMinutes(isEnd = true) ?: 0
        var bestIndex = -1
        var bestOverlap = -1
        previousIntervals.forEachIndexed { prevIdx, prev ->
            if (usedPrevious.contains(prevIdx)) return@forEachIndexed
            val pStart = prev.from.toMinutes() ?: 0
            val pEnd = prev.to.toMinutes(isEnd = true) ?: 0
            val overlap = max(0, min(cEnd, pEnd) - max(cStart, pStart))
            if (overlap > bestOverlap) {
                bestIndex = prevIdx
                bestOverlap = overlap
            }
        }
        if (bestIndex >= 0) {
            usedPrevious += bestIndex
            changes[index] = previousIntervals[bestIndex]
        } else {
            changes[index] = null
        }
    }
    return changes
}
