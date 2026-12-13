// === [MODULE: Часова зона Europe/Kyiv, нормалізація інтервалів та обчислення періодів] ===
(() => {
  const KYIV_TIME_ZONE = window.PIXEL_SVITLA_CONFIG?.KYIV_TIME_ZONE || "Europe/Kyiv";

  const DAY_OFFSETS = Object.freeze({
    yesterday: -1,
    today: 0,
    tomorrow: 1
  });

  const dateFormatter = new Intl.DateTimeFormat("en-CA", {
    timeZone: KYIV_TIME_ZONE,
    calendar: "gregory",
    numberingSystem: "latn",
    year: "numeric",
    month: "2-digit",
    day: "2-digit"
  });

  const kyivClockFormatter = new Intl.DateTimeFormat("en-GB", {
    timeZone: KYIV_TIME_ZONE,
    hour: "2-digit",
    minute: "2-digit",
    second: "2-digit",
    hourCycle: "h23"
  });

  const timeFormatter = new Intl.DateTimeFormat("uk-UA", {
    timeZone: KYIV_TIME_ZONE,
    hour: "2-digit",
    minute: "2-digit",
    hourCycle: "h23"
  });

  // --- [TIME: Поточна дата та годинник у Києві] ---
  function kyivDateString(date = new Date()) {
    const parts = Object.fromEntries(
      dateFormatter.formatToParts(date)
        .filter((part) => part.type !== "literal")
        .map((part) => [part.type, part.value])
    );
    return `${parts.year}-${parts.month}-${parts.day}`;
  }

  function shiftDate(dateString, days) {
    const [year, month, day] = dateString.split("-").map(Number);
    return new Date(Date.UTC(year, month - 1, day + days, 12)).toISOString().slice(0, 10);
  }

  function targetDate(day) {
    return shiftDate(kyivDateString(), DAY_OFFSETS[day] ?? 0);
  }

  function currentKyivClock() {
    const now = new Date();
    const parts = Object.fromEntries(
      kyivClockFormatter.formatToParts(now)
        .filter((part) => part.type !== "literal")
        .map((part) => [part.type, part.value])
    );
    const hour = Number(parts.hour);
    const minute = Number(parts.minute);
    const second = Number(parts.second);
    const ms = now.getMilliseconds();
    return {
      nowMs: now.getTime(),
      dateStr: kyivDateString(now),
      minuteExact: hour * 60 + minute + second / 60 + ms / 60000
    };
  }

  // --- [FORMAT: Форматування часу, тривалості та лічильників] ---
  function formatTime(minute, isEnd = false) {
    if (isEnd && minute === 1440) return "24:00";
    const normalized = ((minute % 1440) + 1440) % 1440;
    return `${String(Math.floor(normalized / 60)).padStart(2, "0")}:${String(normalized % 60).padStart(2, "0")}`;
  }

  function formatClockFromIso(isoString) {
    if (!isoString || !Number.isFinite(Date.parse(isoString))) return null;
    return timeFormatter.format(new Date(isoString));
  }

  function formatNowClock() {
    return timeFormatter.format(new Date());
  }

  function formatDuration(minutes) {
    const safe = Math.max(0, Math.round(minutes));
    const hours = Math.floor(safe / 60);
    const mins = safe % 60;
    if (hours === 0) return `${mins} хв`;
    if (mins === 0) return `${hours} год`;
    return `${hours} год ${mins} хв`;
  }

  function formatIntervalCount(count) {
    const lastTwo = count % 100;
    const last = count % 10;
    const suffix = lastTwo >= 11 && lastTwo <= 14
      ? "інтервалів"
      : last === 1
        ? "інтервал"
        : last >= 2 && last <= 4
          ? "інтервали"
          : "інтервалів";
    return `${count} ${suffix}`;
  }

  // --- [PARSE: Розбір та нормалізація інтервалів доби] ---
  function toMinute(value, isEnd = false) {
    const match = /^(\d{1,2}):(\d{2})$/.exec((value || "").trim());
    if (!match) return NaN;
    const hours = Number(match[1]);
    const minutes = Number(match[2]);
    if (isEnd && hours === 24 && minutes === 0) return 1440;
    return hours <= 23 && minutes < 60 ? hours * 60 + minutes : NaN;
  }

  function mapIntervalStatus(item) {
    const stateName = String(
      item.state || item.status
      || (typeof item.on === "boolean" ? (item.on ? "on" : "off") : "")
    ).trim().toLowerCase();

    if (["on", "light", "true", "yes", "є"].includes(stateName)) return "on";
    if (["off", "dark", "false", "no", "немає"].includes(stateName)) return "off";
    if (["possible", "maybe", "probable", "можливе", "можливе відключення"].includes(stateName)) {
      return "possible";
    }
    return "unknown";
  }

  function rawQueueIntervals(queueData, day) {
    let raw = Array.isArray(queueData) ? queueData : queueData?.timeline;
    if (!Array.isArray(raw) || raw.length === 0) {
      const legacy = day ? queueData?.[day] : null;
      raw = Array.isArray(legacy) ? legacy : legacy?.intervals || queueData?.intervals;
    }
    if ((!Array.isArray(raw) || raw.length === 0) && Array.isArray(queueData?.outages)) {
      const normalized = [];
      let cursor = 0;
      const outages = queueData.outages
        .map((outage) => {
          const start = toMinute(outage.from ?? outage.start);
          let end = toMinute(outage.to ?? outage.end, true);
          if (end === 0 && start > 0) end = 1440;
          return { start, end };
        })
        .filter((item) => Number.isFinite(item.start) && Number.isFinite(item.end) && item.end > item.start)
        .sort((a, b) => a.start - b.start);

      for (const outage of outages) {
        const start = Math.max(outage.start, cursor);
        if (start > cursor) {
          normalized.push({ from: formatTime(cursor), to: formatTime(start), on: true });
        }
        if (outage.end > start) {
          normalized.push({ from: formatTime(start), to: formatTime(outage.end, true), on: false });
          cursor = outage.end;
        }
      }
      if (cursor < 1440) {
        normalized.push({ from: formatTime(cursor), to: "24:00", on: true });
      }
      raw = normalized;
    }
    return raw;
  }

  function normalizeIntervals(rawIntervals, sourceStatus = "") {
    if (!Array.isArray(rawIntervals)) {
      return sourceStatus === "no_outages"
        ? [{ start: 0, end: 1440, status: "on" }]
        : [];
    }

    const sorted = rawIntervals
      .filter((item) => item && typeof item === "object" && !Array.isArray(item))
      .map((item) => {
        const start = toMinute(item.from ?? item.start);
        let end = toMinute(item.to ?? item.end, true);
        if (end === 0 && start > 0) end = 1440;
        return { start, end, status: mapIntervalStatus(item) };
      })
      .filter((item) =>
        Number.isFinite(item.start)
        && Number.isFinite(item.end)
        && item.start >= 0
        && item.end <= 1440
        && item.start < item.end
      )
      .sort((a, b) => a.start - b.start || a.end - b.end);

    if (sorted.length === 0 && sourceStatus === "no_outages") {
      return [{ start: 0, end: 1440, status: "on" }];
    }

    const merged = [];
    for (const item of sorted) {
      const previous = merged[merged.length - 1];
      if (!previous) {
        merged.push({ ...item });
      } else if (item.start <= previous.end && previous.status === item.status) {
        previous.end = Math.max(previous.end, item.end);
      } else {
        const clampedStart = Math.max(item.start, previous.end);
        if (clampedStart < item.end) {
          merged.push({ start: clampedStart, end: item.end, status: item.status });
        }
      }
    }
    return merged;
  }

  // --- [DATA: Порівняння свіжості та збір записів по днях] ---
  function payloadUpdatedAtMs(payload) {
    if (!payload || typeof payload !== "object") return 0;
    let best = Date.parse(payload.updatedAt || "");
    if (!Number.isFinite(best)) best = 0;
    for (const key of ["today", "tomorrow", "yesterday"]) {
      const ts = Date.parse(payload[key]?.updatedAt || "");
      if (Number.isFinite(ts) && ts > best) best = ts;
    }
    return best;
  }

  function payloadLatestDate(payload) {
    if (!payload || typeof payload !== "object") return "";
    const candidates = [payload.date, payload.today?.date, payload.tomorrow?.date]
      .filter((d) => typeof d === "string" && /^\d{4}-\d{2}-\d{2}$/.test(d));
    if (Array.isArray(payload.days)) {
      for (const item of payload.days) {
        if (typeof item?.date === "string" && /^\d{4}-\d{2}-\d{2}$/.test(item.date)) {
          candidates.push(item.date);
        }
      }
    }
    return candidates.sort().pop() || "";
  }

  function isPayloadFresher(candidate, current) {
    if (!candidate || typeof candidate !== "object") return false;
    if (!current || typeof current !== "object") return true;
    const candTs = payloadUpdatedAtMs(candidate);
    const currTs = payloadUpdatedAtMs(current);
    if (candTs !== currTs) return candTs > currTs;
    const candDate = payloadLatestDate(candidate);
    const currDate = payloadLatestDate(current);
    return candDate >= currDate;
  }

  function pickFresherPayload(a, b) {
    if (!a) return b || null;
    if (!b) return a;
    return isPayloadFresher(a, b) ? a : b;
  }

  function addRecord(records, value, dateKey, payload) {
    if (!value || typeof value !== "object" || Array.isArray(value)) return;
    const date = value.date || dateKey;
    if (typeof date !== "string" || !/^\d{4}-\d{2}-\d{2}$/.test(date)) return;
    const hasQueues = value.queues && typeof value.queues === "object" && Object.keys(value.queues).length > 0;
    const sourceStatus = value.sourceStatus
      || (value === payload || hasQueues ? payload.sourceStatus : undefined);

    records.set(date, {
      ...value,
      date,
      sourceStatus,
      updatedAt: value.updatedAt || payload.updatedAt
    });
  }

  function collectRecords(payload) {
    const records = new Map();
    addRecord(records, payload, payload.date, payload);
    const baseDate = typeof payload.date === "string" && /^\d{4}-\d{2}-\d{2}$/.test(payload.date)
      ? payload.date
      : kyivDateString();
    for (const day of Object.keys(DAY_OFFSETS)) {
      addRecord(records, payload[day], shiftDate(baseDate, DAY_OFFSETS[day]), payload);
    }
    if (Array.isArray(payload.days)) {
      payload.days.forEach((record) => addRecord(records, record, null, payload));
    } else if (payload.days && typeof payload.days === "object") {
      for (const [date, record] of Object.entries(payload.days)) {
        addRecord(records, record, date, payload);
      }
    }
    for (const [date, record] of Object.entries(payload)) {
      if (/^\d{4}-\d{2}-\d{2}$/.test(date)) {
        addRecord(records, record, date, payload);
      }
    }
    return records;
  }

  function pruneRecords(records) {
    const earliest = targetDate("yesterday");
    const latest = targetDate("tomorrow");
    for (const date of records.keys()) {
      if (date < earliest || date > latest) records.delete(date);
    }
  }

  function readDaySchedule(records, fallbackSchedule, queue, day) {
    const date = targetDate(day);
    const record = records.get(date);
    const queueData = queue ? record?.queues?.[queue] : null;
    const sourceStatus = record?.sourceStatus || (record ? fallbackSchedule?.sourceStatus : undefined);
    const intervals = normalizeIntervals(rawQueueIntervals(queueData, day), sourceStatus);
    return {
      date,
      record,
      intervals,
      published: Boolean(record && (sourceStatus === "live" || sourceStatus === "no_outages") && intervals.length)
    };
  }

  function intervalPhase(day, interval, nowMinute) {
    if (day === "yesterday") return "past";
    if (day === "tomorrow") return "future";
    if (interval.end <= nowMinute) return "past";
    if (interval.start <= nowMinute && nowMinute < interval.end) return "current";
    return "future";
  }

  function findChangedIntervals(currentIntervals, previousIntervals) {
    const changes = new Map();
    if (!Array.isArray(previousIntervals)) return changes;
    const usedPrevious = new Set();
    const unmatched = [];
    for (const [index, current] of currentIntervals.entries()) {
      const exact = previousIntervals.findIndex((prev, prevIdx) =>
        !usedPrevious.has(prevIdx)
        && current.start === prev.start
        && current.end === prev.end
        && current.status === prev.status
      );
      if (exact >= 0) usedPrevious.add(exact);
      else unmatched.push({ index, current });
    }
    for (const { index, current } of unmatched) {
      let bestIndex = -1;
      let bestOverlap = -1;
      for (const [prevIdx, prev] of previousIntervals.entries()) {
        if (usedPrevious.has(prevIdx)) continue;
        const overlap = Math.max(0, Math.min(current.end, prev.end) - Math.max(current.start, prev.start));
        if (overlap > bestOverlap) {
          bestIndex = prevIdx;
          bestOverlap = overlap;
        }
      }
      if (bestIndex >= 0) {
        usedPrevious.add(bestIndex);
        changes.set(index, previousIntervals[bestIndex]);
      } else {
        changes.set(index, null);
      }
    }
    return changes;
  }

  function resolveMidnightContinuity(today, currentInterval, tomorrow) {
    if (currentInterval.end < 1440) {
      const nextToday = today.intervals.find((item) => item.start >= currentInterval.end);
      return {
        hasNextChange: true,
        minutesUntilChange: currentInterval.end,
        nextChangeLabel: formatTime(currentInterval.end, false),
        nextStatus: nextToday?.status || (currentInterval.status === "on" ? "off" : "on"),
        nextDurationMinutes: nextToday ? nextToday.end - nextToday.start : null,
        totalEndMinuteFromTodayStart: currentInterval.end,
        totalEndLabel: formatTime(currentInterval.end, false)
      };
    }

    if (tomorrow.published && tomorrow.intervals.length > 0) {
      let cursor = 0;
      let changeMinuteTomorrow = null;
      let nextTomorrow = null;
      for (const item of tomorrow.intervals) {
        if (item.start > cursor) {
          changeMinuteTomorrow = cursor;
          nextTomorrow = { start: cursor, end: item.start, status: "unknown" };
          break;
        }
        if (item.status !== currentInterval.status) {
          changeMinuteTomorrow = item.start;
          nextTomorrow = item;
          break;
        }
        cursor = item.end;
      }

      if (changeMinuteTomorrow !== null) {
        return {
          hasNextChange: true,
          minutesUntilChange: 1440 + changeMinuteTomorrow,
          nextChangeLabel: formatTime(changeMinuteTomorrow, changeMinuteTomorrow === 1440),
          nextStatus: nextTomorrow?.status || "unknown",
          nextDurationMinutes: nextTomorrow ? nextTomorrow.end - nextTomorrow.start : null,
          totalEndMinuteFromTodayStart: 1440 + changeMinuteTomorrow,
          totalEndLabel: formatTime(changeMinuteTomorrow, changeMinuteTomorrow === 1440)
        };
      }
    }

    return {
      hasNextChange: false,
      minutesUntilChange: 1440,
      nextChangeLabel: null,
      nextStatus: null,
      nextDurationMinutes: null,
      totalEndMinuteFromTodayStart: 1440,
      totalEndLabel: "24:00"
    };
  }

  window.PixelSvitlo = window.PixelSvitlo || {};
  window.PixelSvitlo.time = Object.freeze({
    DAY_OFFSETS,
    kyivDateString,
    shiftDate,
    targetDate,
    currentKyivClock,
    formatTime,
    formatClockFromIso,
    formatNowClock,
    formatDuration,
    formatIntervalCount,
    toMinute,
    mapIntervalStatus,
    rawQueueIntervals,
    normalizeIntervals,
    payloadUpdatedAtMs,
    payloadLatestDate,
    isPayloadFresher,
    pickFresherPayload,
    addRecord,
    collectRecords,
    pruneRecords,
    readDaySchedule,
    intervalPhase,
    findChangedIntervals,
    resolveMidnightContinuity
  });
})();
