// === [MODULE: Хедер, вибір черги, модальні шторки та реєстрація PWA SW] ===
(() => {
  const QUEUE_NAMES = window.PIXEL_SVITLA_CONFIG.QUEUE_NAMES;
  const storage = window.PixelSvitlo.storage;
  const ui = window.PixelSvitlo.ui;

  const queueButton = document.getElementById("queueButton");
  const queueValue = document.getElementById("queueValue");
  const queueDialog = document.getElementById("queueDialog");
  const queueDialogClose = document.getElementById("queueDialogClose");
  const queueGrid = document.getElementById("queueGrid");

  const settingsButton = document.getElementById("settingsButton");
  const settingsDialog = document.getElementById("settingsDialog");
  const settingsDialogClose = document.getElementById("settingsDialogClose");

  const refreshButton = document.getElementById("refreshButton");
  const sidebarQueueTag = document.getElementById("sidebarQueueTag");
  const sidebarQueueButton = document.getElementById("sidebarQueueButton");
  const sidebarRefreshButton = document.getElementById("sidebarRefreshButton");
  const sidebarShareButton = document.getElementById("sidebarShareButton");

  // --- [MODAL: Контролер шторки / модального вікна зі свайпом 1:1 та двоступеневою висотою] ---
  function setupSheetDialog(dialog, triggerBtn, closeBtn, { expandable = false } = {}) {
    if (!dialog) return { open: () => {}, close: () => {} };

    const panel = dialog.querySelector(".sheet-panel");
    const handle = dialog.querySelector(".sheet-handle");
    const heading = dialog.querySelector(".sheet-heading");
    let dragStartY = null;
    let dragOffset = 0;
    let lastY = 0;
    let lastTime = 0;
    let velocityY = 0;
    let dragMode = null;
    let startedInHeader = false;
    let closeFallbackTimer = null;

    const isMobileSheet = () => window.innerWidth < 768;

    function isOpen() {
      return dialog.classList.contains("is-open");
    }

    function resetDragVisuals() {
      dialog.classList.remove("dragging");
      dialog.style.removeProperty("background-color");
      if (panel) panel.style.removeProperty("transform");
    }

    function expandSheet() {
      if (!expandable) return;
      dialog.classList.remove("is-half");
      dialog.classList.add("is-expanded");
    }

    function collapseSheet() {
      if (!expandable) return;
      dialog.classList.remove("is-expanded");
      dialog.classList.add("is-half");
      if (panel) panel.scrollTop = 0;
    }

    function open() {
      if (isOpen()) return;
      if (closeFallbackTimer) {
        window.clearTimeout(closeFallbackTimer);
        closeFallbackTimer = null;
      }
      dialog.classList.remove("is-closing", "is-expanded", "dragging");
      if (expandable) dialog.classList.add("is-half");
      dialog.style.removeProperty("--sheet-offset");
      dialog.style.removeProperty("background-color");
      if (panel) {
        panel.style.removeProperty("transform");
        panel.scrollTop = 0;
      }
      dialog.classList.add("is-open");
      dialog.setAttribute("aria-hidden", "false");
      document.documentElement.classList.add("sheet-open");
      document.body.classList.add("sheet-open");
    }

    function close(offset = 0) {
      if (!isOpen() || dialog.classList.contains("is-closing")) return;
      if (closeFallbackTimer) window.clearTimeout(closeFallbackTimer);
      dialog.classList.remove("dragging");
      dialog.style.removeProperty("background-color");
      dialog.style.setProperty("--sheet-offset", `${Math.max(0, offset)}px`);
      if (panel) panel.style.removeProperty("transform");
      dialog.classList.add("is-closing");
      closeFallbackTimer = window.setTimeout(() => {
        if (!dialog.classList.contains("is-closing")) return;
        dialog.classList.remove("is-open", "is-closing", "is-expanded", "is-half", "dragging");
        dialog.setAttribute("aria-hidden", "true");
        dialog.style.removeProperty("--sheet-offset");
        dialog.style.removeProperty("background-color");
        if (panel) panel.style.removeProperty("transform");
        if (!document.querySelector(".sheet-dialog.is-open")) {
          document.documentElement.classList.remove("sheet-open");
          document.body.classList.remove("sheet-open");
        }
        closeFallbackTimer = null;
      }, 320);
    }

    if (triggerBtn) triggerBtn.addEventListener("click", open);
    if (closeBtn) closeBtn.addEventListener("click", () => close());

    dialog.addEventListener("click", (event) => {
      if (event.target === dialog) close();
    });
    document.addEventListener("keydown", (event) => {
      if (event.key === "Escape" && isOpen()) close();
    });
    dialog.addEventListener("animationend", (event) => {
      if (event.target !== dialog || !dialog.classList.contains("is-closing")) return;
      if (closeFallbackTimer) {
        window.clearTimeout(closeFallbackTimer);
        closeFallbackTimer = null;
      }
      dialog.classList.remove("is-open", "is-closing", "is-expanded", "is-half", "dragging");
      dialog.setAttribute("aria-hidden", "true");
      dialog.style.removeProperty("--sheet-offset");
      dialog.style.removeProperty("background-color");
      if (panel) panel.style.removeProperty("transform");
      if (!document.querySelector(".sheet-dialog.is-open")) {
        document.documentElement.classList.remove("sheet-open");
        document.body.classList.remove("sheet-open");
      }
    });

    function applyDragVisual(offset) {
      if (!panel) return;
      panel.style.transform = `translate3d(0, ${offset}px, 0)`;
      const panelH = Math.max(240, panel.offsetHeight || 360);
      const alpha = Math.max(0, 0.72 * (1 - offset / panelH));
      dialog.style.backgroundColor = `rgba(6, 8, 16, ${alpha.toFixed(3)})`;
    }

    function completeDownwardRelease(cancelled) {
      resetDragVisuals();
      if (cancelled) return;

      if (expandable && dialog.classList.contains("is-expanded")) {
        if (velocityY > 0.65 || dragOffset > 160) {
          close(dragOffset);
        } else if (dragOffset > 48) {
          collapseSheet();
        }
        return;
      }

      if (dragOffset > 96 || velocityY > 0.42) {
        close(dragOffset);
      }
    }

    if (panel) {
      if (expandable) {
        panel.addEventListener("scroll", () => {
          if (isMobileSheet() && panel.scrollTop > 4 && !dialog.classList.contains("is-expanded")) {
            expandSheet();
          }
        }, { passive: true });
      }

      panel.addEventListener("touchstart", (event) => {
        if (!isMobileSheet() || !isOpen() || dialog.classList.contains("is-closing")) return;
        if (event.touches.length !== 1) return;
        dragStartY = event.touches[0].clientY;
        dragOffset = 0;
        lastY = dragStartY;
        lastTime = performance.now();
        velocityY = 0;
        dragMode = null;
        startedInHeader = Boolean(event.target.closest(".sheet-handle, .sheet-heading"));
      }, { passive: true });

      panel.addEventListener("touchmove", (event) => {
        if (dragStartY === null || event.touches.length !== 1) return;
        const currentY = event.touches[0].clientY;
        const now = performance.now();
        const dt = Math.max(1, now - lastTime);
        velocityY = (currentY - lastY) / dt;
        lastY = currentY;
        lastTime = now;

        const dy = currentY - dragStartY;
        if (expandable && dy < -12 && !dialog.classList.contains("is-expanded") && dragMode !== "down") {
          if (event.cancelable) event.preventDefault();
          expandSheet();
          dragStartY = null;
          dragMode = null;
          return;
        }

        const canDragDown = startedInHeader || panel.scrollTop <= 0;
        if (canDragDown && (dragMode === "down" || dy > 6)) {
          dragMode = "down";
          if (event.cancelable) event.preventDefault();
          dialog.classList.add("dragging");
          dragOffset = Math.max(0, dy);
          applyDragVisual(dragOffset);
        }
      }, { passive: false });

      const finishTouch = (cancelled = false) => {
        if (dragStartY === null) return;
        dragStartY = null;
        const wasDown = dragMode === "down";
        dragMode = null;
        if (wasDown) {
          completeDownwardRelease(cancelled);
        }
        dragOffset = 0;
        velocityY = 0;
      };

      panel.addEventListener("touchend", () => finishTouch(false), { passive: true });
      panel.addEventListener("touchcancel", () => finishTouch(true), { passive: true });
    }

    const pointerTargets = [handle, heading].filter(Boolean);
    for (const target of pointerTargets) {
      target.addEventListener("pointerdown", (event) => {
        if (event.pointerType === "touch") return;
        if (!isOpen() || dialog.classList.contains("is-closing")) return;
        if (event.target.closest("button, a, input, label")) return;
        dragStartY = event.clientY;
        dragOffset = 0;
        lastY = event.clientY;
        lastTime = performance.now();
        velocityY = 0;
        dragMode = "down";
        dialog.classList.add("dragging");
        target.setPointerCapture(event.pointerId);
      });

      target.addEventListener("pointermove", (event) => {
        if (event.pointerType === "touch" || dragStartY === null) return;
        const now = performance.now();
        const dt = Math.max(1, now - lastTime);
        velocityY = (event.clientY - lastY) / dt;
        lastY = event.clientY;
        lastTime = now;

        const dy = event.clientY - dragStartY;
        if (expandable && isMobileSheet() && dy < -12 && !dialog.classList.contains("is-expanded")) {
          expandSheet();
        }
        dragOffset = Math.max(0, dy);
        applyDragVisual(dragOffset);
      });

      const finishPointer = (event, cancelled = false) => {
        if (event.pointerType === "touch" || dragStartY === null) return;
        dragStartY = null;
        dragMode = null;
        if (target.hasPointerCapture(event.pointerId)) {
          target.releasePointerCapture(event.pointerId);
        }
        completeDownwardRelease(cancelled);
        dragOffset = 0;
        velocityY = 0;
      };

      target.addEventListener("pointerup", (event) => finishPointer(event, false));
      target.addEventListener("pointercancel", (event) => finishPointer(event, true));
    }

    return { open, close };
  }

  storage.safeRemove("pixel-svitla.theme");

  let selectedQueue = storage.resolveInitialQueue();
  const queueModal = setupSheetDialog(queueDialog, queueButton, queueDialogClose);
  setupSheetDialog(settingsDialog, settingsButton, settingsDialogClose, { expandable: true });

  // --- [BTN: Кнопка вибору черги у сайдбарі #sidebarQueueButton] ---
  if (sidebarQueueButton) {
    sidebarQueueButton.addEventListener("click", () => queueModal.open());
  }

  function syncQueueLabels(queue) {
    if (queueValue) queueValue.textContent = queue || "—";
    if (sidebarQueueTag) sidebarQueueTag.textContent = queue ? `Черга ${queue}` : "Черга —";
  }

  // --- [BLOCK: Генерація кнопок підчерг у #queueGrid] ---
  function renderQueueOptions() {
    if (!queueGrid) return;
    queueGrid.replaceChildren();

    for (const queue of QUEUE_NAMES) {
      const option = document.createElement("button");
      option.className = `queue-option${queue === selectedQueue ? " selected" : ""}`;
      option.type = "button";
      option.textContent = queue;
      option.setAttribute("aria-pressed", String(queue === selectedQueue));
      option.addEventListener("click", () => {
        selectedQueue = queue;
        syncQueueLabels(queue);
        storage.saveSelectedQueue(queue);
        renderQueueOptions();
        queueModal.close();
        window.dispatchEvent(new CustomEvent("pixel-svitla:queuechange", {
          detail: { queue }
        }));
      });
      queueGrid.append(option);
    }
  }

  syncQueueLabels(selectedQueue);
  renderQueueOptions();

  // --- [BTN: Кнопки ручного оновлення та шарингу] ---
  function triggerManualRefresh() {
    window.dispatchEvent(new CustomEvent("pixel-svitla:refresh", { detail: { manual: true } }));
  }

  if (refreshButton) {
    refreshButton.addEventListener("click", triggerManualRefresh);
    refreshButton.addEventListener("keydown", (event) => {
      if (event.key === "Enter" || event.key === " ") {
        event.preventDefault();
        triggerManualRefresh();
      }
    });
  }

  if (sidebarRefreshButton) {
    sidebarRefreshButton.addEventListener("click", triggerManualRefresh);
  }

  if (sidebarShareButton) {
    sidebarShareButton.addEventListener("click", () => {
      window.dispatchEvent(new CustomEvent("pixel-svitla:share"));
    });
  }

  // --- [PWA: Реєстрація Service Worker] ---
  if ("serviceWorker" in navigator && location.protocol !== "file:") {
    window.addEventListener("load", () => {
      navigator.serviceWorker.register("./sw.js").catch(() => {
        // Service worker registration is optional outside a supported PWA context.
      });
    });
  }
})();
