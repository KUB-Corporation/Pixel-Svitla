window.PIXEL_SVITLA_CONFIG = Object.freeze({
  STATUS_URL: "https://raw.githubusercontent.com/KUB-Corporation/Pixel-Svitla/main/data/schedule.json",
  STATUS_URLS: [
    "https://raw.githubusercontent.com/KUB-Corporation/Pixel-Svitla/main/data/schedule.json",
    "./data/schedule.json",
    "./status.json"
  ],
  QUEUE_NAMES: Object.freeze(Array.from({ length: 6 }, (_, index) => [
    `${index + 1}.1`,
    `${index + 1}.2`
  ]).flat()),
  APP_VERSION: "1.1.0",
  SOURCE_NAME: "Хмельницькобленерго"
});
