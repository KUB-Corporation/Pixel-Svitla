const CACHE_NAME = "pixel-svitlo-v2-2-2";
const SCHEDULE_CACHE_URL = "/api/schedule.json";
const APP_SHELL = [
  "./",
  "./index.html",
  "./manifest.webmanifest",
  "./css/index.css",
  "./css/core/reset.css",
  "./css/core/variables.css",
  "./css/core/fonts.css",
  "./css/core/layout.css",
  "./css/header/header.css",
  "./css/header/header-buttons.css",
  "./css/sidebar/hero-card.css",
  "./css/sidebar/sidebar-buttons.css",
  "./css/main/main-top.css",
  "./css/main/main-top-buttons.css",
  "./css/main/timeline.css",
  "./css/main/intervals.css",
  "./css/main/tomorrow-desktop.css",
  "./css/modals/sheet-base.css",
  "./css/modals/queue-dialog.css",
  "./css/modals/settings-dialog.css",
  "./css/modals/toast-ptr.css",
  "./js/config.js",
  "./js/core/storage.js",
  "./js/core/time-utils.js",
  "./js/core/ui-utils.js",
  "./js/header/header.js",
  "./js/sidebar/hero-card.js",
  "./js/modals/notifications.js",
  "./js/modals/settings.js",
  "./js/main/timeline-view.js",
  "./js/main/intervals-view.js",
  "./js/main/share-card.js",
  "./js/main/schedule-api.js",
  "./img/icons/icon.svg",
  "./img/icons/icon-32.png",
  "./img/icons/icon-180.png",
  "./img/icons/icon-192.png",
  "./img/icons/icon-512.png",
  "./img/icons/icon-maskable-512.png",
  "./img/icons/favicon.ico",
  "./fonts/golos-text-400.ttf",
  "./fonts/golos-text-500.ttf",
  "./fonts/golos-text-600.ttf",
  "./fonts/golos-text-700.ttf",
  "./fonts/doto-600.ttf",
  "./fonts/doto-700.ttf",
  "./fonts/doto-800.ttf"
];

function isJsonRequest(request, url) {
  return url.origin === self.location.origin &&
    (url.pathname.endsWith(".json") ||
      request.headers.get("accept")?.includes("application/json") ||
      url.pathname.endsWith("/status.json") ||
      url.pathname.endsWith("/schedule.json"));
}

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME).then((cache) => cache.addAll(APP_SHELL)).then(() => self.skipWaiting())
  );
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys
        .filter((key) => (key.startsWith("pixel-svitla-") || key.startsWith("pixel-svitlo-")) && key !== CACHE_NAME)
        .map((key) => caches.delete(key))))
      .then(() => self.clients.claim())
  );
});

self.addEventListener("notificationclick", (event) => {
  event.notification.close();
  event.waitUntil((async () => {
    const windows = await self.clients.matchAll({ type: "window", includeUncontrolled: true });
    for (const client of windows) {
      if ("focus" in client) {
        await client.focus();
        return;
      }
    }
    if (self.clients.openWindow) {
      await self.clients.openWindow(new URL("./index.html", self.registration.scope).href);
    }
  })());
});

self.addEventListener("fetch", (event) => {
  const { request } = event;
  if (request.method !== "GET") return;

  const url = new URL(request.url);
  if (url.origin !== self.location.origin) {
    return;
  }

  if (isJsonRequest(request, url)) {
    event.respondWith(
      fetch(request)
        .then((response) => {
          if (response.ok) {
            const copy = response.clone();
            caches.open(CACHE_NAME).then((cache) => cache.put(request, copy));
          }
          return response;
        })
        .catch(async () => {
          const cached = await caches.match(request);
          return cached || Response.error();
        })
    );
    return;
  }

  event.respondWith(
    caches.match(request).then((cached) => {
      if (cached) {
        const refresh = fetch(request).then((response) => {
          if (response.ok) {
            const copy = response.clone();
            caches.open(CACHE_NAME).then((cache) => cache.put(request, copy));
          }
          return response;
        }).catch(() => cached);
        event.waitUntil?.(refresh);
        return cached;
      }

      return fetch(request).then((response) => {
        if (response.ok) {
          const copy = response.clone();
          caches.open(CACHE_NAME).then((cache) => cache.put(request, copy));
        }
        return response;
      });
    })
  );
});
