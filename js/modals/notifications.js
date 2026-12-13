// === [MODULE: Планування та показ браузерних сповіщень] ===
(() => {
  const time = window.PixelSvitlo.time;
  const storage = window.PixelSvitlo.storage;

  let reminderTimer = 0;
  let powerBoundaryTimer = 0;

  function notificationEnabled(key) {
    return storage.safeGet(key) === "true";
  }

  function scheduleDaySignature(payload, queue, dayName) {
    if (!payload || !queue) return null;
    const date = time.targetDate(dayName);
    const record = time.collectRecords(payload).get(date);
    const sourceStatus = record?.sourceStatus;
    if (!record || (sourceStatus !== "live" && sourceStatus !== "no_outages")) {
      return null;
    }
    const intervals = time.normalizeIntervals(time.rawQueueIntervals(record.queues?.[queue]), sourceStatus);
    return intervals.length
      ? JSON.stringify(intervals.map(({ start, end, status }) => `${start}-${end}:${status}`))
      : null;
  }

  function summarizeNotificationDay(payload, queue, dayName) {
    const signature = scheduleDaySignature(payload, queue, dayName);
    if (!signature) return "Графік знято";
    const intervals = JSON.parse(signature).map((value) => {
      const [range, status] = value.split(":");
      const [start, end] = range.split("-").map(Number);
      return { start, end, status };
    }).filter(({ status }) => status === "off" || status === "possible");
    if (!intervals.length) return "Відключень не заплановано";
    return `Вимкнення: ${intervals.map(({ start, end }) =>
      `${time.formatTime(start)}–${time.formatTime(end, end === 1440)}`
    ).join(", ")}`;
  }

  async function showBrowserNotification(title, body, tag) {
    if (window.PixelSvitlaNative || typeof window.Notification !== "function") return false;
    if (window.Notification.permission !== "granted") return false;
    const options = {
      body,
      icon: "./img/icons/icon-192.png",
      badge: "./img/icons/icon-32.png",
      tag,
      renotify: false
    };
    try {
      if ("serviceWorker" in navigator) {
        const registration = await navigator.serviceWorker.ready;
        await registration.showNotification(title, options);
      } else {
        const notification = new window.Notification(title, options);
        notification.onclick = () => {
          window.focus();
          notification.close();
        };
      }
      return true;
    } catch {
      return false;
    }
  }

  // --- [NOTIFY: Сповіщення про зміни або публікацію на завтра] ---
  function notifyBrowserScheduleChanged(previousPayload, payload, queue) {
    if (!queue || !notificationEnabled("pixel-svitla.notifyScheduleEnabled")) return;
    const tomorrowKey = "pixel-svitla.notify.tomorrow";
    const changeKey = "pixel-svitla.notify.schedule-change";
    const tomorrowSignature = scheduleDaySignature(payload, queue, "tomorrow");
    const todaySignature = scheduleDaySignature(payload, queue, "today");
    const oldTomorrowSignature = scheduleDaySignature(previousPayload, queue, "tomorrow");
    const oldTodaySignature = scheduleDaySignature(previousPayload, queue, "today");

    if (!oldTomorrowSignature && tomorrowSignature) {
      const signature = `${time.targetDate("tomorrow")}:${tomorrowSignature}`;
      if (storage.safeGet(tomorrowKey) !== signature) {
        storage.safeSet(tomorrowKey, signature);
        void showBrowserNotification(
          `Графік на завтра · Черга ${queue}`,
          summarizeNotificationDay(payload, queue, "tomorrow"),
          `pixel-svitla-tomorrow-${queue}`
        );
      }
    }

    const todayChanged = oldTodaySignature !== todaySignature && Boolean(oldTodaySignature || todaySignature);
    const tomorrowChanged = Boolean(oldTomorrowSignature) && oldTomorrowSignature !== tomorrowSignature;
    if (todayChanged || tomorrowChanged) {
      const signature = `${time.targetDate("today")}:${todaySignature || "removed"}|${time.targetDate("tomorrow")}:${tomorrowSignature || "removed"}`;
      if (storage.safeGet(changeKey) !== signature) {
        storage.safeSet(changeKey, signature);
        const summary = todayChanged && tomorrowChanged
          ? `Сьогодні: ${summarizeNotificationDay(payload, queue, "today")} · Завтра: ${summarizeNotificationDay(payload, queue, "tomorrow")}`
          : todayChanged
            ? summarizeNotificationDay(payload, queue, "today")
            : `Завтра: ${summarizeNotificationDay(payload, queue, "tomorrow")}`;
        void showBrowserNotification(
          `Графік змінено · Черга ${queue}`,
          summary,
          `pixel-svitla-schedule-${queue}`
        );
      }
    }
  }

  // --- [NOTIFY: Нагадування за 15 хв до вимкнення] ---
  function updateBrowserOutageReminder(queue, todaySchedule, tomorrowSchedule) {
    window.clearTimeout(reminderTimer);
    reminderTimer = 0;
    if (!queue || !notificationEnabled("pixel-svitla.warn15MinEnabled")) return;

    const now = time.currentKyivClock();
    let schedule = todaySchedule;
    let targetOffset = -now.minuteExact;
    let nextOutage = schedule.published ? schedule.intervals.find((item) =>
      item.start > now.minuteExact && (item.status === "off" || item.status === "possible")
    ) : null;

    if (!nextOutage) {
      schedule = tomorrowSchedule;
      if (!schedule.published) return;
      nextOutage = schedule.intervals.find((item) => item.status === "off" || item.status === "possible");
      targetOffset = 1440 - now.minuteExact;
    }
    if (!nextOutage) return;

    const reminderAt = Date.now() + (targetOffset + nextOutage.start - 15) * 60_000;
    if (reminderAt <= Date.now()) return;

    const startLabel = time.formatTime(nextOutage.start);
    const endLabel = time.formatTime(nextOutage.end, nextOutage.end === 1440);
    const key = `pixel-svitla.notify.reminded.${queue}`;
    const signature = `${schedule.date}:${startLabel}`;
    if (storage.safeGet(key) === signature) return;

    reminderTimer = window.setTimeout(() => {
      storage.safeSet(key, signature);
      void showBrowserNotification(
        `Через 15 хв вимкнення · Черга ${queue}`,
        `З ${startLabel} до ${endLabel}`,
        `pixel-svitla-reminder-${queue}`
      );
      updateBrowserOutageReminder(queue, todaySchedule, tomorrowSchedule);
    }, Math.min(reminderAt - Date.now(), 2_147_000_000));
  }

  // --- [NOTIFY: Сповіщення на межі ввімкнення/вимкнення світла] ---
  function updateBrowserPowerBoundary(queue, readScheduleFn, onBoundaryRender) {
    window.clearTimeout(powerBoundaryTimer);
    powerBoundaryTimer = 0;
    if (!queue || !notificationEnabled("pixel-svitla.notifyPowerEventsEnabled")) return;

    const schedule = readScheduleFn("today");
    if (!schedule.published) return;

    const now = time.currentKyivClock();
    const current = schedule.intervals.find((item) =>
      item.start <= now.minuteExact && now.minuteExact < item.end
    );
    if (!current) return;

    let next = schedule.intervals.find((item) =>
      item.start >= current.end && item.status !== current.status
    );
    let minutesUntilBoundary = current.end - now.minuteExact;

    if (!next && current.end === 1440) {
      const tomorrow = readScheduleFn("tomorrow");
      next = tomorrow.published && tomorrow.intervals.find((item) => item.status !== current.status);
      if (next) minutesUntilBoundary = 1440 - now.minuteExact + next.start;
    }
    if (!next) return;

    const boundaryAt = Date.now() + minutesUntilBoundary * 60_000 + 1_000;
    powerBoundaryTimer = window.setTimeout(() => {
      const currentMinute = time.currentKyivClock().minuteExact;
      const active = readScheduleFn("today").intervals.find((item) =>
        item.start <= currentMinute && currentMinute < item.end
      );
      if (active) {
        const wasOff = current.status === "off" || current.status === "possible";
        const isOff = active.status === "off" || active.status === "possible";
        if (wasOff !== isOff) {
          const key = `pixel-svitla.notify.power.${queue}`;
          const signature = `${time.targetDate("today")}:${active.start}:${isOff ? "off" : "on"}`;
          if (storage.safeGet(key) !== signature) {
            storage.safeSet(key, signature);
            void showBrowserNotification(
              isOff ? `Світло вимкнено · Черга ${queue}` : `Світло з'явилося · Черга ${queue}`,
              isOff
                ? `Очікуване ввімкнення о ${time.formatTime(active.end, active.end === 1440)}`
                : `Наступне вимкнення о ${time.formatTime(active.end, active.end === 1440)}`,
              `pixel-svitla-power-${queue}`
            );
          }
        }
      }
      if (typeof onBoundaryRender === "function") onBoundaryRender();
      updateBrowserPowerBoundary(queue, readScheduleFn, onBoundaryRender);
    }, Math.max(0, boundaryAt - Date.now()));
  }

  window.PixelSvitlo = window.PixelSvitlo || {};
  window.PixelSvitlo.notifications = Object.freeze({
    notifyBrowserScheduleChanged,
    updateBrowserOutageReminder,
    updateBrowserPowerBoundary,
    showBrowserNotification
  });
})();
