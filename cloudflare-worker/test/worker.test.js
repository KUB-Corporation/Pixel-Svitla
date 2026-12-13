import test from "node:test";
import assert from "node:assert/strict";
import worker, { buildDocument, parseScheduleHtml, schedulesEqual, syncSchedule } from "../src/index.js";

const sourceHtml = `
  <h2>Погодинні відключення</h2>
  <p>За розпорядженням 09.12.2026 р. графіки погодинних відключень.</p>
  <p>Підчерга 1.1 – 05:00-08:00; 11:00-15:00; 18:00-21:00.</p>
  <p>Підчерга 1.2 – 05:00-08:00; 11:00-14:00; 17:00-20:00.</p>
  <p>Підчерга 2.1 – 03:00-05:00; 10:00-14:00; 18:00-22:00.</p>
  <p>Підчерга 2.2 – 06:00-08:00; 11:00-15:00; 18:00-21:00.</p>
  <p>Підчерга 3.1 – 00:00-02:00; 08:00-11:00; 15:00-18:00; 22:00-24:00.</p>
  <p>Підчерга 3.2 – 00:00-03:00; 08:00-11:00; 14:00-17:00.</p>
  <p>Підчерга 4.1 – 00:00-03:00; 08:00-11:00; 14:00-18:00; 21:00-24:00.</p>
  <p>Підчерга 4.2 – 08:00-11:00; 15:00-18:00; 21:00-24:00.</p>
  <p>Підчерга 5.1 – 03:00-06:00; 11:00-14:00; 17:00-20:00.</p>
  <p>Підчерга 5.2 – 02:00-05:00; 11:00-15:00; 19:00-22:00.</p>
  <p>Підчерга 6.1 – 08:00-11:00; 15:00-19:00.</p>
  <p>Підчерга 6.2 – 14:00-17:00; 20:00-24:00.</p>
  <h2>Архів графіків</h2>
  <p>Підчерга 1.1 – 00:00-24:00.</p>
`;

test("parses all twelve queues and ignores archived schedule text", () => {
  const parsed = parseScheduleHtml(sourceHtml);
  assert.equal(parsed.date, "2026-12-09");
  assert.equal(Object.keys(parsed.queues).length, 12);
  assert.deepEqual(parsed.queues["1.1"], [
    { start: 300, end: 480 },
    { start: 660, end: 900 },
    { start: 1080, end: 1260 }
  ]);
  assert.deepEqual(parsed.queues["6.2"], [
    { start: 840, end: 1020 },
    { start: 1200, end: 1440 }
  ]);
});

test("rejects incomplete or overlapping source schedules", () => {
  assert.throws(() => parseScheduleHtml("<p>09.12.2026 р. Графік ще не опубліковано</p>"), /incomplete/i);
  const overlapping = sourceHtml.replace(
    "Підчерга 1.1 – 05:00-08:00; 11:00-15:00; 18:00-21:00.",
    "Підчерга 1.1 – 05:00-12:00; 11:00-15:00."
  );
  assert.throws(() => parseScheduleHtml(overlapping), /overlapping/i);
});

test("schedule comparison ignores timestamps only", () => {
  assert.equal(schedulesEqual(
    { updatedAt: "a", checkedAt: "b", queues: { "1.1": { updatedAt: "c", outage: "10:00" } } },
    { updatedAt: "x", checkedAt: "y", queues: { "1.1": { updatedAt: "z", outage: "10:00" } } }
  ), true);
  assert.equal(schedulesEqual(
    { queues: { "1.1": { outage: "10:00" } } },
    { queues: { "1.1": { outage: "11:00" } } }
  ), false);
});

test("builds the site-compatible day and queue structure", () => {
  const parsed = parseScheduleHtml(sourceHtml);
  const document = buildDocument(parsed, null, new Date("2026-12-09T12:00:00.000Z"));
  assert.equal(document.date, "2026-12-09");
  assert.equal(document.sourceStatus, "live");
  assert.equal(Object.keys(document.queues).length, 12);
  assert.deepEqual(document.queues["1.1"].outages[0], { from: "05:00", to: "08:00" });
  assert.equal(document.today.date, "2026-12-09");
  assert.equal(document.tomorrow.sourceStatus, "not_published");
});

test("health exposes persisted schedule synchronization metadata", async () => {
  const response = await worker.fetch(
    new Request("https://worker.example/health"),
    {
      SCHEDULE_KV: {
        async get(key) {
          assert.equal(key, "sync-metadata");
          return {
            lastCheckedAt: "2026-12-09T12:00:00.000Z",
            lastUpdatedAt: "2026-12-09T11:00:00.000Z",
            scheduleDate: "2026-12-09",
            sourceStatus: "live"
          };
        }
      }
    }
  );
  const body = await response.json();

  assert.equal(response.status, 200);
  assert.equal(body.cron, "*/15 * * * *");
  assert.equal(body.lastCheckedAt, "2026-12-09T12:00:00.000Z");
  assert.equal(body.lastUpdatedAt, "2026-12-09T11:00:00.000Z");
  assert.equal(body.scheduleDate, "2026-12-09");
  assert.equal(body.sourceStatus, "live");
});

test("trigger rejects requests when the secret is missing or the Bearer token does not match", async () => {
  const missingSecretResponse = await worker.fetch(
    new Request("https://worker.example/trigger", { method: "POST" }),
    {}
  );
  const wrongTokenResponse = await worker.fetch(
    new Request("https://worker.example/trigger", {
      method: "POST",
      headers: { Authorization: "Bearer wrong-secret" }
    }),
    { TRIGGER_SECRET: "expected-secret" }
  );
  const missingTokenResponse = await worker.fetch(
    new Request("https://worker.example/trigger", { method: "POST" }),
    { TRIGGER_SECRET: "expected-secret" }
  );

  assert.equal(missingSecretResponse.status, 401);
  assert.equal(wrongTokenResponse.status, 401);
  assert.equal(missingTokenResponse.status, 401);
});

test("trigger runs schedule synchronization with a matching Bearer token", async () => {
  const originalFetch = globalThis.fetch;
  const values = new Map();
  const dateParts = Object.fromEntries(new Intl.DateTimeFormat("en-CA", {
    timeZone: "Europe/Kyiv",
    calendar: "gregory",
    numberingSystem: "latn",
    year: "numeric",
    month: "2-digit",
    day: "2-digit"
  }).formatToParts(new Date())
    .filter((part) => part.type !== "literal")
    .map((part) => [part.type, part.value]));
  const scheduleDate = `${dateParts.year}-${dateParts.month}-${dateParts.day}`;
  const sourceDate = `${dateParts.day}.${dateParts.month}.${dateParts.year}`;
  const currentSourceHtml = sourceHtml.replace("09.12.2026", sourceDate);
  globalThis.fetch = async () => new Response(currentSourceHtml);

  try {
    const response = await worker.fetch(
      new Request("https://worker.example/trigger", {
        method: "POST",
        headers: { Authorization: "Bearer expected-secret" }
      }),
      {
        TRIGGER_SECRET: "expected-secret",
        SCHEDULE_KV: {
          async get(key) {
            return values.get(key) || null;
          },
          async put(key, value) {
            values.set(key, JSON.parse(value));
          }
        }
      }
    );
    const body = await response.json();

    assert.equal(response.status, 200);
    assert.equal(body.status, "updated");
    assert.equal(body.date, scheduleDate);
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test("successful unchanged checks advance lastCheckedAt without changing lastUpdatedAt", async () => {
  const now = new Date("2026-12-09T12:00:00.000Z");
  const parsed = parseScheduleHtml(sourceHtml);
  const initialSchedule = buildDocument(parsed, null, now);
  const previousSchedule = buildDocument(parsed, initialSchedule, now);
  const values = new Map([
    ["current-schedule", previousSchedule],
    ["sync-metadata", {
      lastCheckedAt: "2026-12-09T11:00:00.000Z",
      lastUpdatedAt: "2026-12-09T10:00:00.000Z",
      scheduleDate: "2026-12-09",
      sourceStatus: "live"
    }]
  ]);
  const kv = {
    async get(key) {
      return values.get(key) || null;
    },
    async put(key, value) {
      values.set(key, JSON.parse(value));
    }
  };

  const result = await syncSchedule(
    { SCHEDULE_KV: kv },
    {
      now,
      fetch: async () => new Response(sourceHtml)
    }
  );

  assert.equal(result.status, "unchanged");
  assert.deepEqual(values.get("sync-metadata"), {
    lastCheckedAt: "2026-12-09T12:00:00.000Z",
    lastUpdatedAt: "2026-12-09T10:00:00.000Z",
    scheduleDate: "2026-12-09",
    sourceStatus: "live"
  });
});
