// === [MODULE: Рендер 24-годинної піксельної шкали, міток і маркера "Зараз"] ===
(() => {
  const time = window.PixelSvitlo.time;
  const ui = window.PixelSvitlo.ui;

  // --- [TIMELINE: Розрахунок сегментів із мінімальною видимою шириною] ---
  function computeVisualSegments(intervals) {
    const slots = [];
    let cursor = 0;
    for (const item of intervals) {
      if (item.start > cursor) {
        slots.push({ start: cursor, end: item.start, status: "unknown", changed: false });
      }
      slots.push({ ...item });
      cursor = item.end;
    }
    if (cursor < 1440) {
      slots.push({ start: cursor, end: 1440, status: "unknown", changed: false });
    }
    if (slots.length === 0) {
      return [{ start: 0, end: 1440, status: "unknown", vStartPct: 0, vEndPct: 100 }];
    }
    if (slots.length === 1) {
      return [{ ...slots[0], vStartPct: 0, vEndPct: 100 }];
    }

    const n = slots.length;
    const minFrac = Math.min(0.135, 0.82 / n);
    const rawFracs = slots.map((s) => (s.end - s.start) / 1440);
    let deficits = 0;
    let excesses = 0;
    for (const r of rawFracs) {
      if (r < minFrac) deficits += minFrac - r;
      else excesses += r - minFrac;
    }

    const visualFracs = rawFracs.map((r) => {
      if (deficits <= 0 || excesses <= 0) return r;
      if (r < minFrac) return minFrac;
      return r - deficits * ((r - minFrac) / excesses);
    });

    let accPct = 0;
    return slots.map((slot, idx) => {
      const vStartPct = accPct;
      const isLast = idx === n - 1;
      accPct = isLast ? 100 : accPct + visualFracs[idx] * 100;
      return {
        ...slot,
        vStartPct,
        vEndPct: accPct
      };
    });
  }

  function interpolateVisualPct(visualSegments, minute) {
    if (!Array.isArray(visualSegments) || visualSegments.length === 0) {
      return Math.max(0, Math.min(100, minute / 14.4));
    }
    if (minute <= 0) return 0;
    if (minute >= 1440) return 100;
    for (const seg of visualSegments) {
      if (minute >= seg.start && minute <= seg.end) {
        const span = Math.max(1, seg.end - seg.start);
        const t = (minute - seg.start) / span;
        return seg.vStartPct + t * (seg.vEndPct - seg.vStartPct);
      }
    }
    return Math.max(0, Math.min(100, minute / 14.4));
  }

  function buildBoundaryItems(visualSegments, published) {
    if (!published || visualSegments.length === 0) {
      return [0, 360, 720, 1080, 1440].map((minute, idx, arr) => ({
        minute,
        pct: minute / 14.4,
        isPowerOn: false,
        priority: idx === 0 || idx === arr.length - 1 ? 1 : 2
      }));
    }

    const items = [{
      minute: 0,
      pct: 0,
      isPowerOn: false,
      priority: 1
    }];

    for (let i = 1; i < visualSegments.length; i += 1) {
      const prev = visualSegments[i - 1];
      const curr = visualSegments[i];
      const isPowerOn = (prev.status === "off" || prev.status === "possible") && curr.status === "on";
      items.push({
        minute: curr.start,
        pct: curr.vStartPct,
        isPowerOn,
        priority: 2
      });
    }

    items.push({
      minute: 1440,
      pct: 100,
      isPowerOn: false,
      priority: 1
    });
    return items;
  }

  // --- [LABELS: Дворівнева розкладка міток часу без накладання] ---
  function layoutLabelsFor(bottomContainer, topContainer, wrapEl, trackEl, items) {
    if (!bottomContainer) return;
    bottomContainer.replaceChildren();
    if (topContainer) topContainer.replaceChildren();

    if (!items || items.length === 0) {
      if (wrapEl) wrapEl.classList.remove("has-top-labels");
      return;
    }

    const width = bottomContainer.clientWidth || trackEl?.clientWidth || 300;
    const gap = 6;
    const measured = items.map((item) => {
      const el = document.createElement("span");
      el.className = `hour-label${item.isPowerOn ? " is-power-on" : ""}`;
      el.textContent = time.formatTime(item.minute, item.minute === 1440);
      bottomContainer.append(el);
      const textW = el.offsetWidth > 0 ? el.offsetWidth : 34;
      el.remove();
      const exactX = (width * item.pct) / 100;
      return {
        ...item,
        textW,
        exactX
      };
    });

    const clampLeft = (left, textW) => Math.max(0, Math.min(Math.max(0, width - textW), left));
    const overlapsRow = (row, candLeft, textW) => {
      const candRight = candLeft + textW;
      return row.some((placed) => candLeft < placed.right + gap && candRight + gap > placed.left);
    };

    const tryFit = (row, item, allowNudge) => {
      const centered = clampLeft(item.exactX - item.textW / 2, item.textW);
      if (!overlapsRow(row, centered, item.textW)) return centered;
      if (!allowNudge) return null;

      for (const delta of [-8, 8, -14, 14, -20, 20]) {
        const nudged = clampLeft(item.exactX - item.textW / 2 + delta, item.textW);
        if (Math.abs(nudged + item.textW / 2 - item.exactX) <= 22 && !overlapsRow(row, nudged, item.textW)) {
          return nudged;
        }
      }
      return null;
    };

    const bottomRow = [];
    const topRow = [];
    const ordered = [...measured].sort((a, b) =>
      b.priority - a.priority || a.minute - b.minute
    );

    for (const item of ordered) {
      let placedLeft = tryFit(bottomRow, item, false);
      if (placedLeft !== null) {
        bottomRow.push({ ...item, left: placedLeft, right: placedLeft + item.textW });
        continue;
      }
      if (topContainer) {
        placedLeft = tryFit(topRow, item, false);
        if (placedLeft !== null) {
          topRow.push({ ...item, left: placedLeft, right: placedLeft + item.textW });
          continue;
        }
      }
      placedLeft = tryFit(bottomRow, item, true);
      if (placedLeft !== null) {
        bottomRow.push({ ...item, left: placedLeft, right: placedLeft + item.textW });
        continue;
      }
      if (topContainer) {
        placedLeft = tryFit(topRow, item, true);
        if (placedLeft !== null) {
          topRow.push({ ...item, left: placedLeft, right: placedLeft + item.textW });
        }
      }
    }

    const appendPlaced = (container, placedList) => {
      for (const p of placedList.sort((a, b) => a.minute - b.minute)) {
        const tick = document.createElement("span");
        tick.className = `boundary-tick${p.isPowerOn ? " is-power-on" : ""}`;
        tick.style.left = `${p.pct.toFixed(4)}%`;

        const label = document.createElement("span");
        label.className = `hour-label${p.isPowerOn ? " is-power-on" : ""}`;
        label.textContent = time.formatTime(p.minute, p.minute === 1440);
        label.style.left = `${p.left.toFixed(2)}px`;
        container.append(tick, label);
      }
    };

    appendPlaced(bottomContainer, bottomRow);
    if (topContainer) {
      appendPlaced(topContainer, topRow);
    }
    if (wrapEl) {
      wrapEl.classList.toggle("has-top-labels", topRow.length > 0);
    }
  }

  function showSegmentTooltip(tooltipEl, text, centerPct) {
    if (!tooltipEl) return;
    tooltipEl.textContent = text;
    tooltipEl.style.left = `${Math.max(12, Math.min(88, centerPct)).toFixed(2)}%`;
    tooltipEl.hidden = false;
  }

  function hideSegmentTooltip(tooltipEl) {
    if (!tooltipEl) return;
    tooltipEl.hidden = true;
  }

  // --- [RENDER: Побудова сегментів 24-год шкали та маркера .now-marker] ---
  function renderTimeline(schedule, nowMinute, elements, state) {
    elements.timeline.replaceChildren();
    hideSegmentTooltip(elements.timelineTooltip);

    if (state.nowMarkerEl) {
      state.nowMarkerEl.remove();
      state.nowMarkerEl = null;
    }

    const changedSet = new Map();
    for (const [index, interval] of schedule.intervals.entries()) {
      if (schedule.changedIntervals.has(index)) {
        changedSet.set(`${interval.start}-${interval.end}`, true);
      }
    }

    const visualSegments = schedule.published
      ? computeVisualSegments(schedule.intervals)
      : [{ start: 0, end: 1440, status: "unknown", vStartPct: 0, vEndPct: 100 }];
    state.visualSegments = visualSegments;

    for (const [index, segmentData] of visualSegments.entries()) {
      const segment = document.createElement("span");
      const changed = changedSet.has(`${segmentData.start}-${segmentData.end}`);
      const phase = time.intervalPhase(schedule.day, segmentData, nowMinute);
      const seamClass = index > 0 ? " has-seam" : "";
      const centerPct = (segmentData.vStartPct + segmentData.vEndPct) / 2;
      const durationStr = time.formatDuration(segmentData.end - segmentData.start);
      const stateLabel = (ui.STATUS_LABELS[segmentData.status] || ui.STATUS_LABELS.unknown).toLowerCase();
      const tooltipText = `${time.formatTime(segmentData.start)} – ${time.formatTime(segmentData.end, true)} · ${durationStr} ${stateLabel}`;

      segment.className = `timeline-segment ${segmentData.status} is-${phase}${seamClass}${changed ? " changed" : ""}`;
      segment.style.left = `${segmentData.vStartPct.toFixed(4)}%`;
      segment.style.width = `${(segmentData.vEndPct - segmentData.vStartPct).toFixed(4)}%`;
      segment.title = tooltipText;
      segment.addEventListener("mouseenter", () => showSegmentTooltip(elements.timelineTooltip, tooltipText, centerPct));
      segment.addEventListener("mouseleave", () => hideSegmentTooltip(elements.timelineTooltip));
      segment.addEventListener("click", (event) => {
        event.stopPropagation();
        showSegmentTooltip(elements.timelineTooltip, tooltipText, centerPct);
      });
      elements.timeline.append(segment);
    }

    state.boundaryItems = buildBoundaryItems(visualSegments, schedule.published);
    layoutLabelsFor(
      elements.hourLabels,
      elements.timelineTopLabels,
      elements.timelineWrap,
      elements.timeline,
      state.boundaryItems
    );

    if (schedule.day === "today" && schedule.published) {
      const marker = document.createElement("span");
      marker.className = "now-marker";
      marker.setAttribute("aria-hidden", "true");
      const pct = interpolateVisualPct(visualSegments, nowMinute);
      marker.style.setProperty(
        "--now-marker-pct",
        `${Math.max(0, Math.min(100, pct)).toFixed(4)}%`
      );
      (elements.timelineTrackArea || elements.timelineWrap || elements.timeline).append(marker);
      state.nowMarkerEl = marker;
    }
    elements.timelineEmpty.hidden = true;
  }

  function updateNowMarker(state, onDateChange) {
    if (document.hidden || state.day !== "today" || !state.queue || !state.nowMarkerEl) return;
    const clock = time.currentKyivClock();
    if (state.lastRenderedKyivDate && clock.dateStr !== state.lastRenderedKyivDate) {
      if (typeof onDateChange === "function") onDateChange();
      return;
    }
    const pct = interpolateVisualPct(state.visualSegments, clock.minuteExact);
    state.nowMarkerEl.style.setProperty(
      "--now-marker-pct",
      `${Math.max(0, Math.min(100, pct)).toFixed(4)}%`
    );
  }

  window.PixelSvitlo = window.PixelSvitlo || {};
  window.PixelSvitlo.timelineView = Object.freeze({
    computeVisualSegments,
    interpolateVisualPct,
    buildBoundaryItems,
    layoutLabelsFor,
    renderTimeline,
    updateNowMarker,
    hideSegmentTooltip
  });
})();
