// === [MODULE: Завантаження, валідація schedule.json та оркестрація інтерфейсу] ===
(() => {
  const cfg = window.PIXEL_SVITLA_CONFIG;
  const STATUS_URL = cfg?.STATUS_URL;
  const STATUS_URLS = Array.isArray(cfg?.STATUS_URLS) && cfg.STATUS_URLS.length
    ? cfg.STATUS_URLS
    : (STATUS_URL ? [STATUS_URL] : []);
  const POLL_INTERVAL_MS = cfg?.POLL_INTERVAL_MS || 900_000;
  const RESUME_DEBOUNCE_MS = cfg?.RESUME_DEBOUNCE_MS || 5_000;

  const storage = window.PixelSvitlo.storage;
  const time = window.PixelSvitlo.time;
  const ui = window.PixelSvitlo.ui;
  const heroCard = window.PixelSvitlo.heroCard;
  const timelineView = window.PixelSvitlo.timelineView;
  const intervalsView = window.PixelSvitlo.intervalsView;
  const shareCard = window.PixelSvitlo.shareCard;
  const notifications = window.PixelSvitlo.notifications;

  const elements = {
    view: document.getElementById("scheduleView"),
    daySwitch: document.querySelector(".day-switch"),
    yesterdayTab: document.getElementById("yesterdayTab"),
    todayTab: document.getElementById("todayTab"),
    tomorrowTab: document.getElementById("tomorrowTab"),
    yesterdayDot: document.getElementById("yesterdayDot"),
    todayDot: document.getElementById("todayDot"),
    tomorrowDot: document.getElementById("tomorrowDot"),
    shareButton: document.getElementById("shareButton"),
    balance: document.getElementById("balance"),
    empty: document.getElementById("scheduleEmpty"),
    emptyTitle: document.getElementById("scheduleEmptyTitle"),
    emptySubtitle: document.getElementById("scheduleEmptySubtitle"),
    refreshButton: document.getElementById("scheduleRefreshButton"),
    scheduleDate: document.getElementById("scheduleDate"),
    timelineCard: document.getElementById("timelineCard"),
    timelineWrap: document.getElementById("timelineWrap") || document.querySelector(".timeline-wrap"),
    timelineTopLabels: document.getElementById("timelineTopLabels") || document.querySelector(".timeline-top-labels"),
    timelineTrackArea: document.getElementById("timelineTrackArea"),
    timeline: document.getElementById("timeline"),
    timelineEmpty: document.getElementById("timelineEmpty"),
    hourLabels: document.getElementById("hourLabels") || document.querySelector(".hour-labels"),
    intervalsSection: document.getElementById("intervalsSection"),
    intervalCount: document.getElementById("intervalCount"),
    intervalList: document.getElementById("intervalList"),
    timelineTooltip: document.getElementById("timelineTooltip"),
    syncStatusText: document.getElementById("syncStatusText"),
    syncRefreshButton: document.getElementById("syncRefreshButton"),
    tomorrowDesktopSection: document.getElementById("tomorrowDesktopSection"),
    tomorrowDesktopDate: document.getElementById("tomorrowDesktopDate"),
    tomorrowDesktopBalance: document.getElementById("tomorrowDesktopBalance"),
    tomorrowDesktopEmpty: document.getElementById("tomorrowDesktopEmpty"),
    tomorrowDesktopContent: document.getElementById("tomorrowDesktopContent"),
    tomorrowTimelineWrap: document.getElementById("tomorrowTimelineWrap"),
    tomorrowTopLabels: document.getElementById("tomorrowTopLabels"),
    tomorrowTrackArea: document.getElementById("tomorrowTrackArea"),
    tomorrowTimeline: document.getElementById("tomorrowTimeline"),
    tomorrowHourLabels: document.getElementById("tomorrowHourLabels"),
    tomorrowIntervalList: document.getElementById("tomorrowIntervalList"),
    sourceNote: document.getElementById("sourceNote")
  };

  if (!elements.view) return;

  const state = {
    day: "today",
    queue: null,
    schedule: null,
    records: new Map(),
    refreshInProgress: false,
    lastFetchAt: 0,
    lastRenderedKyivDate: null,
    nowMarkerEl: null,
    visualSegments: [],
    boundaryItems: [],
    tomorrowBoundaryItems: []
  };

  function readDay(day) {
    return time.readDaySchedule(state.records, state.schedule, state.queue, day);
  }

  function loadRecords() {
    const saved = storage.loadHistoryRecords();
    for (const record of saved) time.addRecord(state.records, record, record.date, record);
    time.pruneRecords(state.records);
  }

  function syncHero() {
    const clock = time.currentKyivClock();
    if (state.lastRenderedKyivDate && clock.dateStr !== state.lastRenderedKyivDate) {
      render();
      return;
    }
    if (!state.queue) {
      elements.view.hidden = true;
      return;
    }
    heroCard.syncFromSchedule(readDay("today"), readDay("tomorrow"), state.schedule, clock);
  }

  function layoutAllHourLabels() {
    timelineView.layoutLabelsFor(
      elements.hourLabels,
      elements.timelineTopLabels,
      elements.timelineWrap,
      elements.timeline,
      state.boundaryItems
    );
    if (elements.tomorrowHourLabels && state.tomorrowBoundaryItems.length > 0) {
      timelineView.layoutLabelsFor(
        elements.tomorrowHourLabels,
        elements.tomorrowTopLabels,
        elements.tomorrowTimelineWrap,
        elements.tomorrowTimeline,
        state.tomorrowBoundaryItems
      );
    }
  }

  // --- [RENDER: Головний цикл перемальовування інтерфейсу] ---
  function render() {
    const clock = time.currentKyivClock();
    state.lastRenderedKyivDate = clock.dateStr;

    syncHero();
    if (!state.queue) {
      elements.view.hidden = true;
      return;
    }
    elements.view.hidden = false;

    const schedule = readDay(state.day);
    schedule.day = state.day;
    const scheduleDiff = storage.getScheduleDiff(state.queue);
    schedule.previousIntervals = scheduleDiff?.currentSchedules?.[schedule.date]
      ? scheduleDiff.previousSchedules?.[schedule.date] || []
      : null;
    schedule.changedIntervals = time.findChangedIntervals(schedule.intervals, schedule.previousIntervals);

    elements.daySwitch.dataset.activeDay = state.day;
    for (const name of Object.keys(time.DAY_OFFSETS)) {
      const tab = elements[`${name}Tab`];
      const active = name === state.day;
      tab.classList.toggle("active", active);
      tab.setAttribute("aria-selected", String(active));
      const dot = elements[`${name}Dot`];
      if (dot) dot.hidden = !readDay(name).published;
    }

    const hasSchedule = schedule.published && schedule.intervals.length > 0;
    elements.empty.hidden = hasSchedule;
    elements.timelineCard.hidden = !hasSchedule;
    elements.intervalsSection.hidden = !hasSchedule;

    if (!hasSchedule) {
      elements.scheduleDate.textContent = ui.DAY_LABELS[state.day].toLowerCase();
      elements.balance.innerHTML = "Зі світлом: — <span>•</span> Без світла: —";
      elements.emptyTitle.textContent = state.day === "tomorrow"
        ? "Графік на завтра ще не опубліковано"
        : state.day === "yesterday"
          ? "Графік за вчора не збережено"
          : "Графік на сьогодні ще не опубліковано";
      elements.emptySubtitle.textContent = state.day === "tomorrow"
        ? "Обленерго зазвичай оновлює дані ввечері. Перевірте трохи пізніше."
        : state.day === "yesterday"
          ? "Історичні дані за цей день недоступні або ще не збережені."
          : "Дані з’являться після наступного оновлення.";
      intervalsView.renderTomorrowDesktop(readDay("tomorrow"), state, clock.minuteExact, elements);
      return;
    }

    elements.scheduleDate.textContent = schedule.date;
    timelineView.renderTimeline(schedule, clock.minuteExact, elements, state);
    intervalsView.renderIntervals(schedule, clock.minuteExact, elements);
    intervalsView.renderTomorrowDesktop(readDay("tomorrow"), state, clock.minuteExact, elements);

    const updatedClock = time.formatClockFromIso(schedule.record?.updatedAt || state.schedule?.updatedAt);
    if (elements.sourceNote) {
      elements.sourceNote.textContent = updatedClock
        ? `Дані графіка: Хмельницькобленерго · оновлено ${updatedClock}`
        : "Дані графіка: Хмельницькобленерго";
    }
  }

  function updateScheduleData(data) {
    if (!data || typeof data !== "object" || Array.isArray(data)) return;
    if (state.schedule && !time.isPayloadFresher(data, state.schedule)) return;

    state.schedule = data;
    const incomingRecords = time.collectRecords(data);
    if (state.queue) {
      const schedules = {};
      for (const [date, record] of incomingRecords) {
        if (record.sourceStatus !== "live" && record.sourceStatus !== "no_outages") continue;
        const queueData = record.queues?.[state.queue];
        const intervals = time.normalizeIntervals(time.rawQueueIntervals(queueData), record.sourceStatus);
        if (intervals.length) schedules[date] = intervals;
      }
      storage.updateScheduleChanges(state.queue, schedules);
    }
    for (const [date, record] of incomingRecords) {
      state.records.set(date, record);
    }
    const tomorrowDate = time.targetDate("tomorrow");
    if (!incomingRecords.has(tomorrowDate)) state.records.delete(tomorrowDate);
    time.pruneRecords(state.records);
    storage.saveHistoryRecords(state.records);
    render();
  }

  function setDay(day) {
    if (!Object.prototype.hasOwnProperty.call(time.DAY_OFFSETS, day) || state.day === day) return;
    state.day = day;
    render();
  }

  function setSyncStatus(text, tone = "neutral") {
    if (elements.syncStatusText) {
      elements.syncStatusText.textContent = text;
      elements.syncStatusText.classList.toggle("is-error", tone === "error");
      elements.syncStatusText.classList.toggle("is-fresh", tone === "fresh");
    }
    const nowText = time.formatNowClock();
    window.dispatchEvent(new CustomEvent("pixel-svitla:sync-meta", {
      detail: { lastSyncText: `${nowText} (${text})` }
    }));
  }

  function payloadSignature(payload) {
    if (!payload || typeof payload !== "object") return "";
    const copy = { ...payload };
    delete copy.updatedAt;
    delete copy.checkedAt;
    return JSON.stringify(copy);
  }

  function queueScheduleSignature(payload, queue) {
    if (!payload || !queue) return "";
    const records = time.collectRecords(payload);
    const dates = [time.targetDate("today"), time.targetDate("tomorrow")];
    return JSON.stringify(dates.map((date) => {
      const record = records.get(date);
      const sourceStatus = record?.sourceStatus;
      if (!record || (sourceStatus !== "live" && sourceStatus !== "no_outages")) {
        return { date, published: false };
      }
      const intervals = time.normalizeIntervals(
        time.rawQueueIntervals(record.queues?.[queue]),
        sourceStatus
      );
      return {
        date,
        published: intervals.length > 0,
        intervals: intervals.map(({ start, end, status }) => `${start}-${end}:${status}`)
      };
    }));
  }

  // --- [FETCH: Завантаження та валідація schedule.json] ---
  async function fetchFirstValidPayload() {
    let lastError = null;
    for (const baseUrl of STATUS_URLS) {
      const controller = typeof AbortController === "function" ? new AbortController() : null;
      const timeoutId = controller ? window.setTimeout(() => controller.abort(), 8000) : 0;
      try {
        const sep = baseUrl.includes("?") ? "&" : "?";
        const response = await fetch(`${baseUrl}${sep}t=${Date.now()}`, {
          cache: "no-store",
          signal: controller?.signal
        });
        if (!response.ok) throw new Error(`HTTP ${response.status}`);
        const rawText = await response.text();
        const schedule = JSON.parse(rawText);
        if (!schedule || typeof schedule !== "object" || !schedule.queues) {
          throw new Error("Invalid schedule JSON");
        }
        return { rawText, schedule };
      } catch (err) {
        lastError = err;
      } finally {
        if (timeoutId) window.clearTimeout(timeoutId);
      }
    }
    throw lastError || new Error("No status source available");
  }

  function syncNotifications() {
    notifications.updateBrowserOutageReminder(state.queue, readDay("today"), readDay("tomorrow"));
    notifications.updateBrowserPowerBoundary(state.queue, readDay, render);
  }

  async function fetchStatus(manual = false) {
    if (state.refreshInProgress || STATUS_URLS.length === 0) return;
    state.refreshInProgress = true;
    const refreshButtons = [
      elements.syncRefreshButton,
      elements.refreshButton,
      document.getElementById("refreshButton"),
      document.getElementById("sidebarRefreshButton"),
      document.getElementById("forceSyncBtn")
    ].filter(Boolean);
    for (const btn of refreshButtons) {
      ui.startRefreshSpin(btn);
    }

    let syncSuccess = false;
    try {
      const prevSig = payloadSignature(state.schedule);
      const prevQueueSig = queueScheduleSignature(state.schedule, state.queue);
      const previousPayload = state.schedule;
      const { rawText, schedule } = await fetchFirstValidPayload();
      const accepted = !state.schedule || time.isPayloadFresher(schedule, state.schedule);
      const nextSig = payloadSignature(schedule);
      const nextQueueSig = queueScheduleSignature(schedule, state.queue);
      const changed = accepted && Boolean(prevSig && prevSig !== nextSig);
      const queueChanged = accepted && Boolean(prevQueueSig && prevQueueSig !== nextQueueSig);

      state.lastFetchAt = Date.now();
      syncSuccess = true;
      if (accepted) {
        updateScheduleData(schedule);
        storage.saveRawStatus(rawText);
        try {
          window.PixelSvitlaNative?.cacheStatusJson?.(rawText, manual);
        } catch {
          // Native bridge is optional.
        }
        if (queueChanged) {
          notifications.notifyBrowserScheduleChanged(previousPayload, schedule, state.queue);
        }
        syncNotifications();
      }

      const statusMsg = !accepted
        ? "Джерело має застарілі дані"
        : (!prevSig || changed ? "Оновлено щойно" : "Змін немає");
      setSyncStatus(statusMsg, changed ? "fresh" : "neutral");
      if (manual) {
        ui.showToast(!accepted
          ? "Джерело має застарілі дані · збережено актуальну копію"
          : (changed ? "Графік оновлено" : "Змін у графіку немає"));
      }
    } catch {
      setSyncStatus("Помилка мережі", "error");
      if (manual) {
        ui.showToast(state.records.size > 0
          ? "Офлайн · показані збережені дані"
          : "Помилка мережі");
      }
    } finally {
      state.refreshInProgress = false;
      for (const btn of refreshButtons) {
        ui.stopRefreshSpin(btn, syncSuccess);
      }
    }
  }

  function refreshSchedule(manual = true) {
    if (state.refreshInProgress) return;
    if (manual) ui.showToast("Оновлення графіка...");
    try {
      window.PixelSvitlaNative?.refreshStatus?.();
    } catch {
      // Native bridge is optional.
    }
    fetchStatus(manual);
  }

  function handleShare() {
    shareCard.shareSchedule(readDay(state.day), state.day, state.queue, time.currentKyivClock());
  }

  // --- [INIT: Початкове завантаження та підписки на події] ---
  state.queue = storage.getSelectedQueue();
  loadRecords();
  const cached = time.pickFresherPayload(storage.getNativeStatus(), storage.getStoredStatus());
  if (cached) updateScheduleData(cached);
  render();
  if (state.queue) fetchStatus(false);
  syncNotifications();

  elements.yesterdayTab.addEventListener("click", () => setDay("yesterday"));
  elements.todayTab.addEventListener("click", () => setDay("today"));
  elements.tomorrowTab.addEventListener("click", () => setDay("tomorrow"));
  elements.shareButton.addEventListener("click", handleShare);
  if (elements.refreshButton) {
    elements.refreshButton.addEventListener("click", () => refreshSchedule(true));
  }
  if (elements.syncRefreshButton) {
    elements.syncRefreshButton.addEventListener("click", () => refreshSchedule(true));
  }
  document.addEventListener("click", () => {
    timelineView.hideSegmentTooltip(elements.timelineTooltip);
  });

  let lastViewportWidth = window.innerWidth;
  window.addEventListener("resize", () => {
    if (window.innerWidth === lastViewportWidth) return;
    lastViewportWidth = window.innerWidth;
    layoutAllHourLabels();
  });

  if (typeof ResizeObserver === "function") {
    const observedWidths = new WeakMap();
    const ro = new ResizeObserver((entries) => {
      let widthChanged = false;
      for (const entry of entries) {
        const width = entry.contentRect.width;
        if (observedWidths.has(entry.target) && observedWidths.get(entry.target) !== width) {
          widthChanged = true;
        }
        observedWidths.set(entry.target, width);
      }
      if (widthChanged) layoutAllHourLabels();
    });
    if (elements.timelineTrackArea) ro.observe(elements.timelineTrackArea);
    if (elements.tomorrowTrackArea) ro.observe(elements.tomorrowTrackArea);
  }

  window.addEventListener("pixel-svitla:share", handleShare);

  window.addEventListener("pixel-svitla:queuechange", (event) => {
    const nextQueue = event.detail?.queue;
    if (!nextQueue) return;
    state.queue = nextQueue;
    render();
    syncNotifications();
    if (Date.now() - state.lastFetchAt > RESUME_DEBOUNCE_MS) {
      fetchStatus(false);
    }
  });

  window.addEventListener("pixel-svitla:refresh", (event) => {
    refreshSchedule(Boolean(event.detail?.manual ?? true));
  });
  window.addEventListener("pixel-svitla:timeboundary", () => {
    render();
    notifications.updateBrowserPowerBoundary(state.queue, readDay, render);
  });
  window.addEventListener("pixel-svitla:notifications-changed", syncNotifications);
  window.addEventListener("pixel-svitla:status-updated", () => {
    const nativeStatus = storage.getNativeStatus();
    if (nativeStatus) updateScheduleData(nativeStatus);
  });

  function triggerInstantFetch() {
    if (document.hidden || !state.queue) return;
    render();
    syncNotifications();
    if (Date.now() - state.lastFetchAt > RESUME_DEBOUNCE_MS) {
      fetchStatus(false);
    }
  }

  document.addEventListener("visibilitychange", () => {
    if (!document.hidden) triggerInstantFetch();
  });
  window.addEventListener("focus", triggerInstantFetch);
  window.addEventListener("online", () => {
    if (state.queue) fetchStatus(false);
  });

  window.setInterval(() => {
    if (!document.hidden && state.queue) fetchStatus(false);
  }, POLL_INTERVAL_MS);
  window.setInterval(() => {
    if (!document.hidden) syncHero();
  }, 60 * 1000);
  window.setInterval(() => {
    timelineView.updateNowMarker(state, render);
  }, 1000);
})();
