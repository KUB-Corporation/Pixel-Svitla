// === [MODULE: Конфігурація Pixel-Svitlo (черги, джерела даних, версія)] ===
(() => {
  const config = Object.freeze({
    APP_NAME: "Pixel-Svitlo",
    APP_VERSION: "2.0.0",
    SOURCE_NAME: "Хмельницькобленерго",
    KYIV_TIME_ZONE: "Europe/Kyiv",
    POLL_INTERVAL_MS: 900_000,
    RESUME_DEBOUNCE_MS: 5_000,
    STATUS_URL: "/api/schedule.json",
    STATUS_URLS: Object.freeze([
      "/api/schedule.json"
    ]),
    QUEUE_NAMES: Object.freeze(Array.from({ length: 6 }, (_, index) => [
      `${index + 1}.1`,
      `${index + 1}.2`
    ]).flat())
  });

  window.PIXEL_SVITLA_CONFIG = config;
  window.PixelSvitlo = window.PixelSvitlo || {};
  window.PixelSvitlo.config = config;
})();
