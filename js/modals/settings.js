// === [MODULE: Логіка модалки налаштувань, перемикачів та діагностики] ===
(() => {
  const storage = window.PixelSvitlo.storage;
  const ui = window.PixelSvitlo.ui;

  const forceSyncBtn = document.getElementById("forceSyncBtn");
  const testNotifyBtn = document.getElementById("testNotifyBtn");
  const diagLastSync = document.getElementById("diagLastSync");
  const diagVersion = document.getElementById("diagVersion");

  if (diagVersion) {
    diagVersion.textContent = window.PIXEL_SVITLA_CONFIG?.APP_VERSION || "2.0.0";
  }

  // --- [TOGGLES: Конфігурація перемикачів сповіщень] ---
  const settingsConfig = [
    {
      id: "notifyScheduleToggle",
      storageKey: "pixel-svitla.notifyScheduleEnabled",
      nativeGet: "isScheduleNotifyEnabled",
      nativeSet: "setScheduleNotifyEnabled",
      onMessage: "Сповіщення про зміни графіка увімкнено",
      offMessage: "Сповіщення про зміни графіка вимкнено"
    },
    {
      id: "notifyPowerEventsToggle",
      storageKey: "pixel-svitla.notifyPowerEventsEnabled",
      nativeGet: "isPowerEventNotifyEnabled",
      nativeSet: "setPowerEventNotifyEnabled",
      onMessage: "Сповіщення про світло увімкнено",
      offMessage: "Сповіщення про світло вимкнено"
    },
    {
      id: "warn15MinToggle",
      storageKey: "pixel-svitla.warn15MinEnabled",
      nativeGet: "isWarn15MinEnabled",
      nativeSet: "setWarn15MinEnabled",
      onMessage: "Попередження за 15 хв увімкнено",
      offMessage: "Попередження за 15 хв вимкнено"
    }
  ];

  for (const cfg of settingsConfig) {
    const toggle = document.getElementById(cfg.id);
    if (!toggle) continue;

    let initialEnabled = false;
    try {
      const nativeGetter = window.PixelSvitlaNative?.[cfg.nativeGet];
      if (typeof nativeGetter === "function") {
        initialEnabled = Boolean(nativeGetter.call(window.PixelSvitlaNative));
        storage.safeSet(cfg.storageKey, String(initialEnabled));
      } else {
        const saved = storage.safeGet(cfg.storageKey);
        const permissionGranted = typeof window.Notification === "function"
          && window.Notification.permission === "granted";
        initialEnabled = saved === "true" && permissionGranted;
        if (saved === "true" && !permissionGranted) {
          storage.safeSet(cfg.storageKey, "false");
        }
      }
    } catch {
      initialEnabled = false;
    }
    toggle.checked = initialEnabled;

    toggle.addEventListener("change", async (event) => {
      let enabled = event.currentTarget.checked;
      const requestedEnabled = enabled;
      const nativeSetter = window.PixelSvitlaNative?.[cfg.nativeSet];

      if (enabled && typeof nativeSetter !== "function") {
        if (typeof window.Notification !== "function") {
          enabled = false;
          ui.showToast("Цей браузер не підтримує сповіщення");
        } else {
          try {
            let permission = window.Notification.permission;
            if (permission === "default") {
              permission = await window.Notification.requestPermission();
            }
            if (permission !== "granted") {
              enabled = false;
              ui.showToast("Надайте браузеру дозвіл на сповіщення");
            }
          } catch {
            enabled = false;
            ui.showToast("Не вдалося отримати дозвіл на сповіщення");
          }
        }
        toggle.checked = enabled;
      }

      storage.safeSet(cfg.storageKey, String(enabled));

      try {
        if (typeof nativeSetter === "function") {
          nativeSetter.call(window.PixelSvitlaNative, enabled);
        }
        if (enabled && typeof window.PixelSvitlaNative?.requestNotificationPermission === "function") {
          window.PixelSvitlaNative.requestNotificationPermission();
        }
      } catch {
        // Ignore native bridge errors.
      }

      window.dispatchEvent(new CustomEvent("pixel-svitla:notifications-changed"));
      if (enabled || !requestedEnabled) {
        ui.showToast(enabled ? cfg.onMessage : cfg.offMessage);
      }
    });
  }

  // --- [BTN: Примусове оновлення графіка #forceSyncBtn] ---
  if (forceSyncBtn) {
    forceSyncBtn.addEventListener("click", () => {
      try {
        if (typeof window.PixelSvitlaNative?.forceSyncNow === "function") {
          window.PixelSvitlaNative.forceSyncNow();
        } else {
          window.PixelSvitlaNative?.refreshStatus?.();
        }
      } catch {
        // Ignore bridge errors.
      }
      window.dispatchEvent(new CustomEvent("pixel-svitla:refresh", { detail: { manual: true } }));
    });
  }

  // --- [BTN: Надсилання тестового сповіщення #testNotifyBtn] ---
  if (testNotifyBtn) {
    testNotifyBtn.addEventListener("click", async () => {
      try {
        if (typeof window.PixelSvitlaNative?.sendTestNotification === "function") {
          const sent = window.PixelSvitlaNative.sendTestNotification();
          ui.showToast(sent
            ? "Тестове сповіщення надіслано"
            : "Надайте системний дозвіл на сповіщення");
          return;
        }
        if (typeof window.Notification === "function") {
          let permission = window.Notification.permission;
          if (permission === "default") {
            permission = await window.Notification.requestPermission();
          }
          if (permission === "granted") {
            const title = "Pixel-Svitlo · Тестове сповіщення";
            const options = {
              body: "Система сповіщень працює коректно.",
              icon: "./img/icons/icon-192.png",
              badge: "./img/icons/icon-32.png"
            };
            if ("serviceWorker" in navigator) {
              const registration = await navigator.serviceWorker.ready;
              await registration.showNotification(title, options);
            } else {
              new window.Notification(title, options);
            }
            ui.showToast("Тестове сповіщення надіслано");
            return;
          }
        }
      } catch {
        ui.showToast("Не вдалося показати тестове сповіщення");
        return;
      }

      if (typeof window.Notification !== "function") {
        ui.showToast("Цей браузер не підтримує сповіщення");
      } else if (window.Notification.permission !== "granted") {
        ui.showToast("Надайте браузеру дозвіл на сповіщення");
      }
    });
  }

  window.addEventListener("pixel-svitla:sync-meta", (event) => {
    if (!diagLastSync) return;
    const text = event.detail?.lastSyncText;
    if (text) diagLastSync.textContent = text;
  });
})();
