const CACHE_NAME = "pixel-svitla-os-shade-fix-1";
const APP_SHELL = [
  "./",
  "./index.html",
  "./manifest.webmanifest",
  "./config.js",
  "./data/schedule.json",
  "./css/index.css",
  "./css/reset.css",
  "./css/variables.css",
  "./css/base-style.css",
  "./css/fonts.css",
  "./css/header/header.css",
  "./css/hero-card/hero-card.css",
  "./css/settings.css",
  "./css/schedule.css",
  "./js/header.js",
  "./js/hero-card.js",
  "./js/ui-utils.js",
  "./js/settings.js",
  "./js/schedule-view.js",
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
  "./fonts/doto-800.ttf",
  "./fonts/jersey10-400.ttf"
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
        .filter((key) => key.startsWith("pixel-svitla-") && key !== CACHE_NAME)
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
