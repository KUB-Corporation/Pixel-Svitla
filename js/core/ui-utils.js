// === [MODULE: Спільні UI-хелпери (тости, плавний спінер, копіювання, завантаження)] ===
(() => {
  const toast = document.getElementById("toast");
  let toastTimer = 0;
  const spinState = new WeakMap();

  const DAY_LABELS = Object.freeze({
    yesterday: "Вчора",
    today: "Сьогодні",
    tomorrow: "Завтра"
  });

  const STATUS_LABELS = Object.freeze({
    on: "Світло є",
    off: "Світла немає",
    possible: "Можливе відключення",
    unknown: "Немає даних"
  });

  // --- [UI: Тост-сповіщення #toast] ---
  function showToast(message) {
    if (!toast) return;
    toast.textContent = message;
    toast.classList.add("show");
    window.clearTimeout(toastTimer);
    toastTimer = window.setTimeout(() => toast.classList.remove("show"), 2300);
  }

  function clearSpinTimers(btn) {
    const entry = spinState.get(btn);
    if (!entry) return;
    if (entry.fallbackTimer) window.clearTimeout(entry.fallbackTimer);
    if (entry.doneTimer) window.clearTimeout(entry.doneTimer);
    if (entry.icon && entry.onIter) {
      entry.icon.removeEventListener("animationiteration", entry.onIter);
    }
    spinState.delete(btn);
  }

  // --- [UI: Плавний старт і завершення обертання без стрибка назад на 0deg] ---
  function startRefreshSpin(btn) {
    if (!btn) return;
    clearSpinTimers(btn);
    btn.classList.remove("is-done");
    btn.classList.add("is-loading", "is-spinning");
    btn.setAttribute("aria-busy", "true");
  }

  function stopRefreshSpin(btn, showDone = true) {
    if (!btn) return;
    clearSpinTimers(btn);

    const finalize = () => {
      btn.classList.remove("is-loading", "is-spinning");
      btn.removeAttribute("aria-busy");
      if (showDone) {
        btn.classList.add("is-done");
        const doneTimer = window.setTimeout(() => {
          btn.classList.remove("is-done");
        }, 900);
        spinState.set(btn, { doneTimer });
      }
    };

    const icon = btn.querySelector(".refresh-icon");
    if (!icon || !btn.classList.contains("is-loading") || document.hidden) {
      finalize();
      return;
    }

    let finished = false;
    const finishOnce = () => {
      if (finished) return;
      finished = true;
      clearSpinTimers(btn);
      finalize();
    };

    const fallbackTimer = window.setTimeout(finishOnce, 920);
    icon.addEventListener("animationiteration", finishOnce, { once: true });
    spinState.set(btn, { icon, onIter: finishOnce, fallbackTimer });
  }

  function triggerRefreshSpin(btn) {
    startRefreshSpin(btn);
  }

  function fallbackCopyText(text) {
    const area = document.createElement("textarea");
    area.value = text;
    area.setAttribute("readonly", "");
    area.style.position = "fixed";
    area.style.opacity = "0";
    document.body.append(area);
    area.select();
    const ok = document.execCommand("copy");
    area.remove();
    return ok;
  }

  function downloadBlob(blob, filename) {
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.download = filename;
    document.body.append(link);
    link.click();
    link.remove();
    window.setTimeout(() => URL.revokeObjectURL(url), 1000);
  }

  const uiApi = Object.freeze({
    DAY_LABELS,
    STATUS_LABELS,
    showToast,
    startRefreshSpin,
    stopRefreshSpin,
    triggerRefreshSpin,
    fallbackCopyText,
    downloadBlob
  });

  window.PixelSvitlaUI = uiApi;
  window.PixelSvitlo = window.PixelSvitlo || {};
  window.PixelSvitlo.ui = uiApi;
})();
