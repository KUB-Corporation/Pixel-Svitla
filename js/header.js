(() => {
  const QUEUE_NAMES = window.PIXEL_SVITLA_CONFIG.QUEUE_NAMES;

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

  function safeGetStorage(key) {
    try {
      return localStorage.getItem(key);
    } catch {
      return null;
    }
  }

  function safeSetStorage(key, value) {
    try {
      localStorage.setItem(key, value);
    } catch {
      // Storage is optional in restricted browsing modes.
    }
  }

  function resolveInitialQueue() {
    let nativeQueue = null;
    try {
      nativeQueue = window.PixelSvitlaNative?.getSelectedQueue?.() || null;
    } catch {
      nativeQueue = null;
    }
    const localQueue = safeGetStorage("selectedQueue") || safeGetStorage("pixel-svitla.queue");
    const candidate = nativeQueue && QUEUE_NAMES.includes(nativeQueue)
      ? nativeQueue
      : localQueue && QUEUE_NAMES.includes(localQueue)
        ? localQueue
        : QUEUE_NAMES[0];

    if (localQueue !== candidate) {
      safeSetStorage("pixel-svitla.queue", candidate);
      safeSetStorage("selectedQueue", candidate);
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

  function setupSheetDialog(dialog, triggerBtn, closeBtn) {
    if (!dialog) return { open: () => {}, close: () => {} };

    const panel = dialog.querySelector(".sheet-panel");
    const handle = dialog.querySelector(".sheet-handle");
    let dragStartY = null;
    let dragOffset = 0;

    function isOpen() {
      return dialog.classList.contains("is-open");
    }

    function open() {
      if (isOpen()) return;
      dialog.classList.remove("is-closing");
      if (panel) panel.style.removeProperty("transform");
      dialog.style.removeProperty("--sheet-offset");
      dialog.classList.add("is-open");
      dialog.setAttribute("aria-hidden", "false");
      document.documentElement.classList.add("sheet-open");
      document.body.classList.add("sheet-open");
    }

    function close(offset = 0) {
      if (!isOpen() || dialog.classList.contains("is-closing")) return;
      dialog.style.setProperty("--sheet-offset", `${Math.max(0, offset)}px`);
      dialog.classList.add("is-closing");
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
      dialog.classList.remove("is-open", "is-closing");
      dialog.setAttribute("aria-hidden", "true");
      if (panel) panel.style.removeProperty("transform");
      dialog.style.removeProperty("--sheet-offset");
      if (!document.querySelector(".sheet-dialog.is-open")) {
        document.documentElement.classList.remove("sheet-open");
        document.body.classList.remove("sheet-open");
      }
    });

    if (handle) {
      handle.addEventListener("pointerdown", (event) => {
        if (!isOpen() || dialog.classList.contains("is-closing")) return;
        dragStartY = event.clientY;
        dragOffset = 0;
        dialog.classList.add("dragging");
        handle.setPointerCapture(event.pointerId);
      });

      handle.addEventListener("pointermove", (event) => {
        if (dragStartY === null) return;
        dragOffset = Math.max(0, event.clientY - dragStartY);
        if (panel) panel.style.transform = `translateY(${dragOffset}px)`;
      });

      const finishDrag = (event, cancelled = false) => {
        if (dragStartY === null) return;
        dragStartY = null;
        dialog.classList.remove("dragging");
        if (handle.hasPointerCapture(event.pointerId)) {
          handle.releasePointerCapture(event.pointerId);
        }
        if (!cancelled && dragOffset >= 90) {
          close(dragOffset);
        } else {
          if (panel) panel.style.removeProperty("transform");
        }
        dragOffset = 0;
      };

      handle.addEventListener("pointerup", (event) => finishDrag(event));
      handle.addEventListener("pointercancel", (event) => finishDrag(event, true));
    }

    return { open, close };
  }

  try {
    localStorage.removeItem("pixel-svitla.theme");
  } catch {
    // Ignore storage cleanup errors.
  }

  let selectedQueue = resolveInitialQueue();
  const queueModal = setupSheetDialog(queueDialog, queueButton, queueDialogClose);
  setupSheetDialog(settingsDialog, settingsButton, settingsDialogClose);

  if (sidebarQueueButton) {
    sidebarQueueButton.addEventListener("click", () => queueModal.open());
  }

  function syncQueueLabels(queue) {
    if (queueValue) queueValue.textContent = queue || "—";
    if (sidebarQueueTag) sidebarQueueTag.textContent = queue ? `Черга ${queue}` : "Черга —";
  }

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
        safeSetStorage("pixel-svitla.queue", queue);
        safeSetStorage("selectedQueue", queue);
        try {
          window.PixelSvitlaNative?.setSelectedQueue?.(queue);
        } catch {
          // Ignore bridge errors.
        }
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

  function triggerManualRefresh(btn) {
    if (btn) {
      btn.classList.remove("refreshing");
      window.requestAnimationFrame(() => btn.classList.add("refreshing"));
    }
    window.dispatchEvent(new CustomEvent("pixel-svitla:refresh", { detail: { manual: true } }));
  }

  if (refreshButton) {
    refreshButton.addEventListener("click", () => triggerManualRefresh(refreshButton));
    refreshButton.addEventListener("keydown", (event) => {
      if (event.key === "Enter" || event.key === " ") {
        event.preventDefault();
        triggerManualRefresh(refreshButton);
      }
    });
    refreshButton.addEventListener("animationend", () => {
      refreshButton.classList.remove("refreshing");
    });
  }

  if (sidebarRefreshButton) {
    sidebarRefreshButton.addEventListener("click", () => triggerManualRefresh(refreshButton));
  }

  if (sidebarShareButton) {
    sidebarShareButton.addEventListener("click", () => {
      window.dispatchEvent(new CustomEvent("pixel-svitla:share"));
    });
  }

  if ("serviceWorker" in navigator && location.protocol !== "file:") {
    window.addEventListener("load", () => {
      navigator.serviceWorker.register("./sw.js").catch(() => {
        // Service worker registration is optional outside a supported PWA context.
      });
    });
  }
})();
