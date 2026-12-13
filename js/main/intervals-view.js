// === [MODULE: Рендер списку інтервалів, змін графіка та десктопного прогнозу на завтра] ===
(() => {
  const time = window.PixelSvitlo.time;
  const ui = window.PixelSvitlo.ui;
  const timelineView = window.PixelSvitlo.timelineView;

  // --- [ROW: Побудова однієї картки інтервалу .interval-row] ---
  function buildIntervalRow(interval, changedIntervals, index, day, nowMinute) {
    const row = document.createElement("div");
    const previousInterval = changedIntervals.get(index);
    const changed = changedIntervals.has(index);
    const phase = time.intervalPhase(day, interval, nowMinute);
    row.className = `interval-row ${interval.status} is-${phase}${changed ? " changed" : ""}`;

    const timeBox = document.createElement("div");
    timeBox.className = "interval-time";

    const rangeRow = document.createElement("div");
    rangeRow.className = "interval-range-row";

    const currentTime = document.createElement("span");
    currentTime.className = "interval-time-current";
    currentTime.textContent = `${time.formatTime(interval.start)} — ${time.formatTime(interval.end, true)}`;
    rangeRow.append(currentTime);

    const duration = document.createElement("span");
    duration.className = "interval-duration";
    duration.textContent = time.formatDuration(interval.end - interval.start);
    rangeRow.append(duration);

    timeBox.append(rangeRow);

    if (previousInterval) {
      const prevTime = document.createElement("span");
      prevTime.className = "interval-time-previous";
      prevTime.textContent = `було ${time.formatTime(previousInterval.start)} — ${time.formatTime(previousInterval.end, true)}`;
      timeBox.append(prevTime);
    }

    const meta = document.createElement("div");
    meta.className = "interval-meta";

    if (phase === "current") {
      const nowBadge = document.createElement("span");
      nowBadge.className = "interval-now-badge";
      nowBadge.textContent = "Зараз";
      meta.append(nowBadge);
    }

    if (changed) {
      const badge = document.createElement("span");
      badge.className = "interval-change-badge";
      badge.textContent = "Змінено";
      meta.append(badge);
    }

    const stateLabel = document.createElement("span");
    stateLabel.className = "interval-state";
    const dot = document.createElement("i");
    dot.setAttribute("aria-hidden", "true");
    stateLabel.append(dot, document.createTextNode(ui.STATUS_LABELS[interval.status] || ui.STATUS_LABELS.unknown));
    meta.append(stateLabel);

    row.append(timeBox, meta);
    return row;
  }

  // --- [RENDER: Заповнення списку інтервалів і балансу годин] ---
  function renderIntervals(schedule, nowMinute, elements) {
    elements.intervalList.replaceChildren();
    const onMinutes = schedule.intervals
      .filter((item) => item.status === "on")
      .reduce((sum, item) => sum + item.end - item.start, 0);
    const offMinutes = schedule.intervals
      .filter((item) => item.status === "off" || item.status === "possible")
      .reduce((sum, item) => sum + item.end - item.start, 0);

    elements.balance.innerHTML = schedule.published
      ? `Зі світлом: <strong>${time.formatDuration(onMinutes)}</strong> <span>•</span> Без світла: <strong>${time.formatDuration(offMinutes)}</strong>`
      : "Зі світлом: — <span>•</span> Без світла: —";
    elements.intervalCount.textContent = time.formatIntervalCount(schedule.intervals.length);

    for (const [index, interval] of schedule.intervals.entries()) {
      elements.intervalList.append(
        buildIntervalRow(interval, schedule.changedIntervals, index, schedule.day, nowMinute)
      );
    }
  }

  // --- [RENDER: Десктоп-блок прогнозу на завтра #tomorrowDesktopSection] ---
  function renderTomorrowDesktop(tomorrow, state, nowMinute, elements) {
    if (!elements.tomorrowDesktopSection) return;
    if (state.day !== "today" || !state.queue) {
      elements.tomorrowDesktopSection.hidden = true;
      state.tomorrowBoundaryItems = [];
      return;
    }

    elements.tomorrowDesktopSection.hidden = false;
    if (elements.tomorrowDesktopDate) elements.tomorrowDesktopDate.textContent = tomorrow.date;

    const hasSchedule = tomorrow.published && tomorrow.intervals.length > 0;
    if (elements.tomorrowDesktopEmpty) elements.tomorrowDesktopEmpty.hidden = hasSchedule;
    if (elements.tomorrowDesktopContent) elements.tomorrowDesktopContent.hidden = !hasSchedule;

    if (!hasSchedule) {
      if (elements.tomorrowDesktopBalance) elements.tomorrowDesktopBalance.textContent = "Очікується";
      state.tomorrowBoundaryItems = [];
      return;
    }

    const onMin = tomorrow.intervals
      .filter((i) => i.status === "on")
      .reduce((sum, i) => sum + i.end - i.start, 0);
    const offMin = tomorrow.intervals
      .filter((i) => i.status === "off" || i.status === "possible")
      .reduce((sum, i) => sum + i.end - i.start, 0);
    if (elements.tomorrowDesktopBalance) {
      elements.tomorrowDesktopBalance.textContent = `+${time.formatDuration(onMin)} / -${time.formatDuration(offMin)}`;
    }

    const visualSegments = timelineView.computeVisualSegments(tomorrow.intervals);
    if (elements.tomorrowTimeline) {
      elements.tomorrowTimeline.replaceChildren();
      for (const [index, seg] of visualSegments.entries()) {
        const el = document.createElement("span");
        const seamClass = index > 0 ? " has-seam" : "";
        el.className = `timeline-segment ${seg.status} is-future${seamClass}`;
        el.style.left = `${seg.vStartPct.toFixed(4)}%`;
        el.style.width = `${(seg.vEndPct - seg.vStartPct).toFixed(4)}%`;
        el.title = `${time.formatTime(seg.start)} – ${time.formatTime(seg.end, true)} · ${time.formatDuration(seg.end - seg.start)}`;
        elements.tomorrowTimeline.append(el);
      }
    }

    state.tomorrowBoundaryItems = timelineView.buildBoundaryItems(visualSegments, true);
    timelineView.layoutLabelsFor(
      elements.tomorrowHourLabels,
      elements.tomorrowTopLabels,
      elements.tomorrowTimelineWrap,
      elements.tomorrowTimeline,
      state.tomorrowBoundaryItems
    );

    if (elements.tomorrowIntervalList) {
      elements.tomorrowIntervalList.replaceChildren();
      const emptyChanges = new Map();
      for (const [idx, interval] of tomorrow.intervals.entries()) {
        elements.tomorrowIntervalList.append(
          buildIntervalRow(interval, emptyChanges, idx, "tomorrow", nowMinute)
        );
      }
    }
  }

  window.PixelSvitlo = window.PixelSvitlo || {};
  window.PixelSvitlo.intervalsView = Object.freeze({
    buildIntervalRow,
    renderIntervals,
    renderTomorrowDesktop
  });
})();
