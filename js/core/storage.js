// === [MODULE: Сховище localStorage, 3-денний кеш та нативний міст] ===
(() => {
  const cfg = window.PIXEL_SVITLA_CONFIG;
  const QUEUE_NAMES = cfg.QUEUE_NAMES;
  const STATUS_KEY = "pixel-svitla.schedule.v1";
  const HISTORY_KEY = "pixel-svitla.schedule.days.v1";

  function safeGet(key) {
    try {
      return localStorage.getItem(key);
    } catch {
      return null;
    }
  }

  function safeSet(key, value) {
    try {
      localStorage.setItem(key, value);
    } catch {
      // Storage is optional in restricted browsing modes.
    }
  }

  function safeRemove(key) {
    try {
      localStorage.removeItem(key);
    } catch {
      // Ignore storage cleanup errors.
    }
  }

  function safeGetJson(key, fallback = null) {
    try {
      const raw = safeGet(key);
      return raw ? JSON.parse(raw) : fallback;
    } catch {
      return fallback;
    }
  }

  // --- [STORAGE: Ініціалізація та збереження вибраної черги] ---
  function getSelectedQueue() {
    let nativeQueue = null;
    try {
      nativeQueue = window.PixelSvitlaNative?.getSelectedQueue?.() || null;
    } catch {
      nativeQueue = null;
    }
    const localQueue = safeGet("selectedQueue") || safeGet("pixel-svitla.queue");
    if (nativeQueue && QUEUE_NAMES.includes(nativeQueue)) return nativeQueue;
    if (localQueue && QUEUE_NAMES.includes(localQueue)) return localQueue;
    return QUEUE_NAMES[0];
  }

  function resolveInitialQueue() {
    let nativeQueue = null;
    try {
      nativeQueue = window.PixelSvitlaNative?.getSelectedQueue?.() || null;
    } catch {
      nativeQueue = null;
    }
    const localQueue = safeGet("selectedQueue") || safeGet("pixel-svitla.queue");
    const candidate = nativeQueue && QUEUE_NAMES.includes(nativeQueue)
      ? nativeQueue
      : localQueue && QUEUE_NAMES.includes(localQueue)
        ? localQueue
        : QUEUE_NAMES[0];

    if (localQueue !== candidate) {
      safeSet("pixel-svitla.queue", candidate);
      safeSet("selectedQueue", candidate);
    }
    if (nativeQueue !== candidate && window.PixelSvitlaNative?.setSelectedQueue) {
      try {
        window.PixelSvitlaNative.setSelectedQueue(candidate);
      } catch {
        // Ignore bridge errors.
      }
    }
    return candidate;
  }

  function saveSelectedQueue(queue) {
    safeSet("pixel-svitla.queue", queue);
    safeSet("selectedQueue", queue);
    try {
      window.PixelSvitlaNative?.setSelectedQueue?.(queue);
    } catch {
      // Ignore bridge errors.
    }
  }

  // --- [STORAGE: Кеш розкладу та історії] ---
  function getNativeStatus() {
    try {
      if (!window.PixelSvitlaNative?.getStatusJson) return null;
      const json = window.PixelSvitlaNative.getStatusJson();
      return json ? JSON.parse(json) : null;
    } catch {
      return null;
    }
  }

  function getStoredStatus() {
    return safeGetJson(STATUS_KEY, null);
  }

  function saveRawStatus(rawText) {
    safeSet(STATUS_KEY, rawText);
  }

  function loadHistoryRecords() {
    const saved = safeGetJson(HISTORY_KEY, []);
    return Array.isArray(saved) ? saved : [];
  }

  function saveHistoryRecords(recordsMap) {
    safeSet(HISTORY_KEY, JSON.stringify([...recordsMap.values()]));
  }

  // --- [STORAGE: Відстеження змін графіка (diff)] ---
  function updateScheduleChanges(queue, schedules) {
    if (!queue || !schedules || !Object.keys(schedules).length) return;
    const prevKey = `pixel-svitla-prev_schedule_${queue}`;
    const diffKey = `pixel-svitla-schedule_diff_${queue}`;
    try {
      const previous = safeGetJson(prevKey, null);
      if (!previous || previous.version !== 1 || !previous.schedules) {
        safeSet(prevKey, JSON.stringify({ version: 1, schedules }));
        return;
      }
      const changed = Object.keys(schedules).some((date) =>
        Object.prototype.hasOwnProperty.call(previous.schedules, date)
        && JSON.stringify(schedules[date]) !== JSON.stringify(previous.schedules[date])
      );
      if (changed) {
        safeSet(diffKey, JSON.stringify({
          changedAt: new Date().toISOString(),
          previousSchedules: previous.schedules,
          currentSchedules: schedules
        }));
      }
      if (JSON.stringify(schedules) !== JSON.stringify(previous.schedules)) {
        safeSet(prevKey, JSON.stringify({ version: 1, schedules }));
      }
    } catch {
      // Storage is optional.
    }
  }

  function getScheduleDiff(queue) {
    if (!queue) return null;
    return safeGetJson(`pixel-svitla-schedule_diff_${queue}`, null);
  }

  window.PixelSvitlo = window.PixelSvitlo || {};
  window.PixelSvitlo.storage = Object.freeze({
    safeGet,
    safeSet,
    safeRemove,
    safeGetJson,
    getSelectedQueue,
    resolveInitialQueue,
    saveSelectedQueue,
    getNativeStatus,
    getStoredStatus,
    saveRawStatus,
    loadHistoryRecords,
    saveHistoryRecords,
    updateScheduleChanges,
    getScheduleDiff
  });
})();
