(() => {
  const forceSyncBtn = document.getElementById("forceSyncBtn");
  const testNotifyBtn = document.getElementById("testNotifyBtn");
  const diagLastSync = document.getElementById("diagLastSync");
  const diagVersion = document.getElementById("diagVersion");
  if (diagVersion) {
    diagVersion.textContent = window.PIXEL_SVITLA_CONFIG?.APP_VERSION || "1.1.0";
  }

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

    let initialEnabled = true;
    try {
      const nativeGetter = window.PixelSvitlaNative?.[cfg.nativeGet];
      if (typeof nativeGetter === "function") {
        initialEnabled = Boolean(nativeGetter.call(window.PixelSvitlaNative));
        localStorage.setItem(cfg.storageKey, String(initialEnabled));
      } else {
        const saved = localStorage.getItem(cfg.storageKey);
        if (cfg.id === "notifyScheduleToggle") {
          const permissionGranted = typeof window.Notification === "function" &&
            window.Notification.permission === "granted";
          initialEnabled = saved === "true" && permissionGranted;
          if (saved === "true" && !permissionGranted) {
            localStorage.setItem(cfg.storageKey, "false");
          }
        } else {
          initialEnabled = saved === null ? true : saved === "true";
        }
      }
    } catch {
      initialEnabled = cfg.id !== "notifyScheduleToggle";
    }
    toggle.checked = initialEnabled;

    toggle.addEventListener("change", async (event) => {
      let enabled = event.currentTarget.checked;
      const requestedEnabled = enabled;
      const nativeSetter = window.PixelSvitlaNative?.[cfg.nativeSet];
      if (enabled && typeof nativeSetter !== "function") {
        if (typeof window.Notification !== "function") {
          enabled = false;
          window.PixelSvitlaUI.showToast("Цей браузер не підтримує сповіщення");
        } else {
          try {
            let permission = window.Notification.permission;
            if (permission === "default") {
              permission = await window.Notification.requestPermission();
            }
            if (permission !== "granted") {
              enabled = false;
              window.PixelSvitlaUI.showToast("Надайте браузеру дозвіл на сповіщення");
            }
          } catch (error) {
            enabled = false;
            console.error("Could not request notification permission", error);
            window.PixelSvitlaUI.showToast("Не вдалося отримати дозвіл на сповіщення");
          }
        }
        toggle.checked = enabled;
      }

      try {
        localStorage.setItem(cfg.storageKey, String(enabled));
      } catch {
        // Local storage is optional in restricted WebViews.
      }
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
      if (cfg.id !== "notifyScheduleToggle" || enabled || !requestedEnabled) {
        window.PixelSvitlaUI.showToast(enabled ? cfg.onMessage : cfg.offMessage);
      }
    });
  }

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

  if (testNotifyBtn) {
    testNotifyBtn.addEventListener("click", async () => {
      try {
        if (typeof window.PixelSvitlaNative?.sendTestNotification === "function") {
          const sent = window.PixelSvitlaNative.sendTestNotification();
          window.PixelSvitlaUI.showToast(sent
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
            new window.Notification("Pixel-Svitla · Тестове сповіщення", {
              body: "Система сповіщень працює коректно.",
              icon: "img/icons/icon.svg"
            });
            window.PixelSvitlaUI.showToast("Тестове сповіщення надіслано");
            return;
          }
        }
      } catch (error) {
        console.error("Could not show test notification", error);
        window.PixelSvitlaUI.showToast("Не вдалося показати тестове сповіщення");
        return;
      }
      if (typeof window.PixelSvitlaNative?.sendTestNotification === "function") {
        window.PixelSvitlaUI.showToast("Надайте системний дозвіл на сповіщення");
      } else if (typeof window.Notification !== "function") {
        window.PixelSvitlaUI.showToast("Цей браузер не підтримує сповіщення");
      } else if (window.Notification.permission !== "granted") {
        window.PixelSvitlaUI.showToast("Надайте браузеру дозвіл на сповіщення");
      }
    });
  }

  window.addEventListener("pixel-svitla:sync-meta", (event) => {
    if (!diagLastSync) return;
    const text = event.detail?.lastSyncText;
    if (text) diagLastSync.textContent = text;
  });
})();
