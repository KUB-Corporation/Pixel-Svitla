// === [MODULE: Генерація скругленої PNG-картки графіка для "Поділитися"] ===
(() => {
  const time = window.PixelSvitlo.time;
  const ui = window.PixelSvitlo.ui;
  const timelineView = window.PixelSvitlo.timelineView;

  let pixelSvitlaIconImage = null;

  function drawRoundedRectPath(ctx, x, y, w, h, r) {
    const radius = Math.min(r, w / 2, h / 2);
    ctx.beginPath();
    ctx.moveTo(x + radius, y);
    ctx.lineTo(x + w - radius, y);
    ctx.quadraticCurveTo(x + w, y, x + w, y + radius);
    ctx.lineTo(x + w, y + h - radius);
    ctx.quadraticCurveTo(x + w, y + h, x + w - radius, y + h);
    ctx.lineTo(x + radius, y + h);
    ctx.quadraticCurveTo(x, y + h, x, y + h - radius);
    ctx.lineTo(x, y + radius);
    ctx.quadraticCurveTo(x, y, x + radius, y);
    ctx.closePath();
  }

  async function drawSiteIcon(ctx, x, y, size) {
    if (!pixelSvitlaIconImage) {
      pixelSvitlaIconImage = new Promise((resolve, reject) => {
        const image = new Image();
        image.onload = () => resolve(image);
        image.onerror = reject;
        image.src = "./img/icons/icon.svg";
      }).catch(() => null);
    }

    const image = await pixelSvitlaIconImage;
    if (image) {
      ctx.save();
      drawRoundedRectPath(ctx, x, y, size, size, size * 0.24);
      ctx.clip();
      ctx.drawImage(image, x, y, size, size);
      ctx.restore();
    } else {
      drawRoundedRectPath(ctx, x, y, size, size, size * 0.24);
      ctx.fillStyle = "#181D31";
      ctx.fill();
    }

    ctx.strokeStyle = "rgba(255, 255, 255, 0.14)";
    ctx.lineWidth = 1.25;
    drawRoundedRectPath(ctx, x, y, size, size, size * 0.24);
    ctx.stroke();
  }

  // --- [CANVAS: Рендер сучасної dark-UI PNG картки розкладу] ---
  async function renderScheduleCardPng(schedule, day, queue, clock) {
    if (typeof document.createElement !== "function") return null;
    const canvas = document.createElement("canvas");
    if (!canvas || typeof canvas.getContext !== "function") return null;

    if (document.fonts?.ready) {
      try {
        await document.fonts.ready;
      } catch {
        // Fallback to system sans-serif if fonts fail to preload.
      }
    }

    const FONT_UI = '"Golos Text", -apple-system, BlinkMacSystemFont, sans-serif';

    const intervals = schedule.published ? schedule.intervals : [];
    const cols = intervals.length >= 2 ? 2 : 1;
    const rowsCount = Math.max(1, Math.ceil(intervals.length / cols));
    const rowH = 44;
    const rowGap = 8;
    const listH = intervals.length > 0 ? rowsCount * rowH + (rowsCount - 1) * rowGap : 48;

    const W = 540;
    const outerPad = 18;
    const innerPad = 24;
    const cardW = W - outerPad * 2;
    const innerW = cardW - innerPad * 2;
    const cardX = outerPad;
    const cardY = outerPad;

    const headerH = 52;
    const statusH = 62;
    const timelineBlockH = 104;
    const listHeaderH = 28;
    const footerH = 38;
    const cardH = innerPad + headerH + 16 + statusH + 18 + timelineBlockH + 14 + listHeaderH + listH + 18 + footerH + innerPad;
    const H = outerPad * 2 + cardH;

    const scale = 2;
    canvas.width = W * scale;
    canvas.height = H * scale;
    const ctx = canvas.getContext("2d");
    if (!ctx) return null;
    ctx.scale(scale, scale);

    ctx.fillStyle = "#0B0D17";
    ctx.fillRect(0, 0, W, H);

    drawRoundedRectPath(ctx, cardX, cardY, cardW, cardH, 22);
    ctx.fillStyle = "#121626";
    ctx.fill();
    ctx.lineWidth = 1;
    ctx.strokeStyle = "rgba(255, 255, 255, 0.08)";
    ctx.stroke();

    const leftX = cardX + innerPad;
    let y = cardY + innerPad;

    await drawSiteIcon(ctx, leftX, y, 40);

    ctx.fillStyle = "#F4F5FA";
    ctx.font = `700 20px ${FONT_UI}`;
    ctx.fillText("Pixel-Svitlo", leftX + 52, y + 20);
    ctx.fillStyle = "#9397B8";
    ctx.font = `500 12px ${FONT_UI}`;
    ctx.fillText("Хмельницька область", leftX + 52, y + 36);

    const queueLabel = `Черга ${queue || "—"}`;
    ctx.font = `700 12px ${FONT_UI}`;
    const qWidth = ctx.measureText(queueLabel).width + 22;
    const qX = leftX + innerW - qWidth;
    drawRoundedRectPath(ctx, qX, y + 1, qWidth, 26, 13);
    ctx.fillStyle = "rgba(104, 82, 240, 0.16)";
    ctx.fill();
    ctx.strokeStyle = "rgba(167, 153, 255, 0.34)";
    ctx.lineWidth = 1;
    ctx.stroke();
    ctx.fillStyle = "#A799FF";
    ctx.textAlign = "center";
    ctx.fillText(queueLabel, qX + qWidth / 2, y + 18);

    ctx.textAlign = "right";
    ctx.fillStyle = "#9397B8";
    ctx.font = `600 11px ${FONT_UI}`;
    ctx.fillText(`${ui.DAY_LABELS[day]} · ${schedule.date}`, leftX + innerW, y + 42);
    ctx.textAlign = "left";

    y += headerH + 16;

    const onMinutes = intervals.filter((i) => i.status === "on").reduce((s, i) => s + i.end - i.start, 0);
    const offMinutes = intervals.filter((i) => i.status === "off" || i.status === "possible").reduce((s, i) => s + i.end - i.start, 0);

    let statusTitle = schedule.published ? "Розклад опубліковано" : "Графік ще не опубліковано";
    let statusColor = "#8A8FB0";
    let powerOnClock = null;

    if (schedule.published && day === "today") {
      const curr = intervals.find((i) => i.start <= clock.minuteExact && clock.minuteExact < i.end);
      if (curr) {
        statusTitle = ui.STATUS_LABELS[curr.status] || ui.STATUS_LABELS.unknown;
        statusColor = curr.status === "on" ? "#58B478" : curr.status === "off" ? "#D95F52" : "#6852F0";
        if (curr.status === "off" && curr.end < 1440) {
          powerOnClock = time.formatTime(curr.end, false);
        }
      }
    }

    drawRoundedRectPath(ctx, leftX, y, innerW, statusH, 16);
    ctx.fillStyle = "#181D31";
    ctx.fill();
    ctx.strokeStyle = "rgba(255, 255, 255, 0.08)";
    ctx.stroke();

    ctx.beginPath();
    ctx.arc(leftX + 18, y + 23, 5, 0, Math.PI * 2);
    ctx.fillStyle = statusColor;
    ctx.fill();

    ctx.fillStyle = "#F4F5FA";
    ctx.font = `700 15px ${FONT_UI}`;
    ctx.fillText(statusTitle, leftX + 32, y + 28);

    if (powerOnClock) {
      const prefix = "Увімкнення о ";
      ctx.font = `600 12px ${FONT_UI}`;
      const prefW = ctx.measureText(prefix).width;
      ctx.fillStyle = "#9397B8";
      ctx.fillText(prefix, leftX + 32, y + 48);
      ctx.fillStyle = "#58B478";
      ctx.font = `700 12px ${FONT_UI}`;
      ctx.fillText(powerOnClock, leftX + 32 + prefW, y + 48);
    } else if (schedule.published) {
      ctx.fillStyle = "#9397B8";
      ctx.font = `600 12px ${FONT_UI}`;
      ctx.fillText(
        `Зі світлом: ${time.formatDuration(onMinutes)}  ·  Без світла: ${time.formatDuration(offMinutes)}`,
        leftX + 32,
        y + 48
      );
    }

    if (schedule.published && powerOnClock) {
      ctx.textAlign = "right";
      ctx.fillStyle = "#9397B8";
      ctx.font = `600 11px ${FONT_UI}`;
      ctx.fillText(`+${time.formatDuration(onMinutes)} / -${time.formatDuration(offMinutes)}`, leftX + innerW - 14, y + 27);
      ctx.textAlign = "left";
    }

    y += statusH + 18;

    ctx.fillStyle = "#9397B8";
    ctx.font = `700 10px ${FONT_UI}`;
    ctx.fillText("24-ГОДИННА ШКАЛА", leftX, y + 10);
    ctx.textAlign = "right";
    ctx.fillText("00 — 24", leftX + innerW, y + 10);
    ctx.textAlign = "left";

    const visualSegments = schedule.published
      ? timelineView.computeVisualSegments(intervals)
      : [{ start: 0, end: 1440, status: "unknown", vStartPct: 0, vEndPct: 100 }];

    const barY = y + 42;
    const barH = 26;

    ctx.save();
    drawRoundedRectPath(ctx, leftX, barY, innerW, barH, 13);
    ctx.clip();

    ctx.fillStyle = "#181D31";
    ctx.fillRect(leftX, barY, innerW, barH);

    for (const seg of visualSegments) {
      const sx = leftX + (innerW * seg.vStartPct) / 100;
      const sw = (innerW * (seg.vEndPct - seg.vStartPct)) / 100;
      ctx.fillStyle = seg.status === "on"
        ? "#58B478"
        : seg.status === "off"
          ? "#D95F52"
          : seg.status === "possible"
            ? "#6852F0"
            : "#8A8FB0";
      ctx.fillRect(sx, barY, sw + 0.5, barH);
    }

    ctx.fillStyle = "#0B0D17";
    for (let i = 1; i < visualSegments.length; i += 1) {
      const sx = leftX + (innerW * visualSegments[i].vStartPct) / 100;
      ctx.fillRect(sx - 1, barY, 2, barH);
    }
    ctx.restore();

    if (schedule.published && day === "today") {
      const pct = timelineView.interpolateVisualPct(visualSegments, clock.minuteExact);
      const mx = leftX + (innerW * pct) / 100;
      ctx.fillStyle = "#0B0D17";
      ctx.fillRect(mx - 2, barY - 4, 4, barH + 8);
      ctx.fillStyle = "#F4F5FA";
      ctx.fillRect(mx - 1, barY - 4, 2, barH + 8);
    }

    const bItems = timelineView.buildBoundaryItems(visualSegments, schedule.published);
    ctx.font = `600 10px ${FONT_UI}`;
    const gapPx = 6;
    const bottomPlaced = [];
    const topPlaced = [];
    const overlaps = (row, candL, w) => row.some((p) => candL < p.right + gapPx && candL + w + gapPx > p.left);
    const orderedB = [...bItems].sort((a, b) => b.priority - a.priority || a.minute - b.minute);

    for (const item of orderedB) {
      const txt = time.formatTime(item.minute, item.minute === 1440);
      const tw = ctx.measureText(txt).width;
      const exactX = (innerW * item.pct) / 100;
      const centered = Math.max(0, Math.min(innerW - tw, exactX - tw / 2));
      if (!overlaps(bottomPlaced, centered, tw)) {
        bottomPlaced.push({ ...item, txt, tw, left: centered, right: centered + tw });
      } else if (!overlaps(topPlaced, centered, tw)) {
        topPlaced.push({ ...item, txt, tw, left: centered, right: centered + tw });
      }
    }

    for (const p of bottomPlaced) {
      const tickX = leftX + (innerW * p.pct) / 100;
      ctx.fillStyle = p.isPowerOn ? "#58B478" : "#9397B8";
      ctx.fillRect(tickX - 0.5, barY + barH + 2, 1, 4);
      ctx.fillText(p.txt, leftX + p.left, barY + barH + 17);
    }
    for (const p of topPlaced) {
      const tickX = leftX + (innerW * p.pct) / 100;
      ctx.fillStyle = p.isPowerOn ? "#58B478" : "#9397B8";
      ctx.fillRect(tickX - 0.5, barY - 6, 1, 4);
      ctx.fillText(p.txt, leftX + p.left, barY - 10);
    }

    y += timelineBlockH + 14;

    ctx.fillStyle = "#9397B8";
    ctx.font = `700 10px ${FONT_UI}`;
    ctx.fillText("ІНТЕРВАЛИ ДОБИ", leftX, y + 12);
    ctx.textAlign = "right";
    ctx.fillText(time.formatIntervalCount(intervals.length), leftX + innerW, y + 12);
    ctx.textAlign = "left";
    y += listHeaderH;

    if (intervals.length === 0) {
      drawRoundedRectPath(ctx, leftX, y, innerW, 46, 14);
      ctx.fillStyle = "#181D31";
      ctx.fill();
      ctx.strokeStyle = "rgba(255, 255, 255, 0.08)";
      ctx.stroke();
      ctx.fillStyle = "#9397B8";
      ctx.font = `600 12px ${FONT_UI}`;
      ctx.fillText("Графік на цей день ще не опубліковано", leftX + 14, y + 27);
      y += 48;
    } else {
      const colGap = 8;
      const cellW = cols === 2 ? (innerW - colGap) / 2 : innerW;
      for (let i = 0; i < intervals.length; i += 1) {
        const item = intervals[i];
        const col = i % cols;
        const row = Math.floor(i / cols);
        const ix = leftX + col * (cellW + colGap);
        const iy = y + row * (rowH + rowGap);

        drawRoundedRectPath(ctx, ix, iy, cellW, rowH, 14);
        ctx.fillStyle = item.status === "off" ? "rgba(217, 95, 82, 0.14)" : "#181D31";
        ctx.fill();
        ctx.strokeStyle = item.status === "off"
          ? "rgba(217, 95, 82, 0.34)"
          : "rgba(255, 255, 255, 0.08)";
        ctx.stroke();

        ctx.beginPath();
        ctx.arc(ix + 14, iy + 22, 3.5, 0, Math.PI * 2);
        ctx.fillStyle = item.status === "on" ? "#58B478" : item.status === "off" ? "#D95F52" : "#6852F0";
        ctx.fill();

        ctx.fillStyle = "#F4F5FA";
        ctx.font = `700 12.5px ${FONT_UI}`;
        ctx.fillText(`${time.formatTime(item.start)} — ${time.formatTime(item.end, true)}`, ix + 24, iy + 19);

        ctx.fillStyle = "#9397B8";
        ctx.font = `500 10.5px ${FONT_UI}`;
        ctx.fillText(
          `${time.formatDuration(item.end - item.start)} · ${ui.STATUS_LABELS[item.status] || ui.STATUS_LABELS.unknown}`,
          ix + 24,
          iy + 34
        );
      }
      y += listH;
    }

    y += 18;
    ctx.fillStyle = "rgba(255, 255, 255, 0.08)";
    ctx.fillRect(leftX, y, innerW, 1);

    ctx.fillStyle = "#9397B8";
    ctx.font = `600 11px ${FONT_UI}`;
    ctx.fillText("Джерело: Хмельницькобленерго", leftX, y + 22);
    ctx.textAlign = "right";
    ctx.fillStyle = "#A799FF";
    ctx.font = `700 11px ${FONT_UI}`;
    ctx.fillText("Pixel-Svitlo", leftX + innerW, y + 22);
    ctx.textAlign = "left";

    const dataUrl = canvas.toDataURL("image/png");
    const blob = await new Promise((resolve) => {
      if (typeof canvas.toBlob === "function") {
        canvas.toBlob((b) => resolve(b), "image/png");
      } else {
        resolve(null);
      }
    });
    return { dataUrl, blob };
  }

  // --- [ACTION: Web Share API / Нативний шаринг / Завантаження PNG] ---
  async function shareSchedule(schedule, day, queue, clock) {
    const intervals = schedule.published
      ? schedule.intervals.map((item) =>
        `${time.formatTime(item.start)}–${time.formatTime(item.end, true)} ${ui.STATUS_LABELS[item.status] || ui.STATUS_LABELS.unknown}`
      ).join("\n")
      : "Немає даних";
    const text = [
      `Pixel-Svitlo — черга ${queue}`,
      `${ui.DAY_LABELS[day]}, ${schedule.date}`,
      intervals,
      "Джерело: Хмельницькобленерго"
    ].join("\n");

    try {
      const rendered = await renderScheduleCardPng(schedule, day, queue, clock);

      if (rendered?.dataUrl && typeof window.PixelSvitlaNative?.shareImage === "function") {
        window.PixelSvitlaNative.shareImage(rendered.dataUrl, "Pixel-Svitlo — графік", text);
        return;
      }
      if (typeof window.PixelSvitlaNative?.shareText === "function") {
        window.PixelSvitlaNative.shareText("Pixel-Svitlo — графік", text);
        return;
      }

      if (rendered?.blob && typeof navigator.share === "function" && typeof File === "function") {
        const file = new File([rendered.blob], "pixel-svitlo-schedule.png", { type: "image/png" });
        if (typeof navigator.canShare === "function" && navigator.canShare({ files: [file] })) {
          await navigator.share({ files: [file], title: "Pixel-Svitlo — графік", text });
          return;
        }
      }

      if (rendered?.blob) {
        ui.downloadBlob(rendered.blob, "pixel-svitlo-schedule.png");
        if (navigator.clipboard?.writeText) {
          try {
            await navigator.clipboard.writeText(text);
          } catch {
            // Optional clipboard copy alongside download.
          }
        }
        ui.showToast("Картинку графіка збережено");
        return;
      }

      if (typeof navigator.share === "function") {
        await navigator.share({ text });
        return;
      }
      if (navigator.clipboard?.writeText) {
        await navigator.clipboard.writeText(text);
        ui.showToast("Графік скопійовано");
        return;
      }
      if (ui.fallbackCopyText(text)) {
        ui.showToast("Графік скопійовано");
        return;
      }
      ui.showToast("Не вдалося поділитися");
    } catch (error) {
      if (error?.name === "AbortError") return;
      if (ui.fallbackCopyText(text)) {
        ui.showToast("Графік скопійовано");
      } else {
        ui.showToast("Не вдалося поділитися");
      }
    }
  }

  window.PixelSvitlo = window.PixelSvitlo || {};
  window.PixelSvitlo.shareCard = Object.freeze({
    renderScheduleCardPng,
    shareSchedule
  });
})();
