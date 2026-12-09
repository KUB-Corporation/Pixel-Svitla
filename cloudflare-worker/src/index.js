const REPOSITORY = "KUB-Corporation/Pixel-Svitla";
const DATA_PATH = "data/schedule.json";
const SOURCE_URL = "https://hoe.com.ua/page/pogodinni-vidkljuchennja";
const SOURCE_KEY = "current-schedule";
const METADATA_KEY = "sync-metadata";
const CRON = "*/2 * * * *";
const KYIV_ZONE = "Europe/Kyiv";
const QUEUE_IDS = Array.from({ length: 6 }, (_, index) => [
  `${index + 1}.1`,
  `${index + 1}.2`
]).flat();

function kyivDate(date = new Date()) {
  const parts = Object.fromEntries(new Intl.DateTimeFormat("en-CA", {
    timeZone: KYIV_ZONE,
    calendar: "gregory",
    numberingSystem: "latn",
    year: "numeric",
    month: "2-digit",
    day: "2-digit"
  }).formatToParts(date)
    .filter((part) => part.type !== "literal")
    .map((part) => [part.type, part.value]));
  return `${parts.year}-${parts.month}-${parts.day}`;
}

function addDays(date, days) {
  const [year, month, day] = date.split("-").map(Number);
  return new Date(Date.UTC(year, month - 1, day + days, 12))
    .toISOString()
    .slice(0, 10);
}

function decodeHtml(text) {
  return text
    .replace(/&nbsp;|&#160;|&#x0*a0;/gi, " ")
    .replace(/&ndash;|&#8211;|&#x2013;/gi, "–")
    .replace(/&mdash;|&#8212;|&#x2014;/gi, "—")
    .replace(/&amp;/gi, "&")
    .replace(/&quot;/gi, "\"")
    .replace(/&#39;|&apos;/gi, "'")
    .replace(/&#(x[\da-f]+|\d+);/gi, (match, code) => {
      const value = code[0].toLowerCase() === "x"
        ? Number.parseInt(code.slice(1), 16)
        : Number.parseInt(code, 10);
      return Number.isFinite(value) ? String.fromCodePoint(value) : match;
    });
}

function htmlToText(html) {
  return decodeHtml(html
    .replace(/<(script|style|noscript)\b[^>]*>[\s\S]*?<\/\1\s*>/gi, " ")
    .replace(/<br\b[^>]*\/?>|<\/(?:p|li|div|h[1-6])\s*>/gi, "\n")
    .replace(/<[^>]*>/g, " "))
    .replace(/\u00a0/g, " ")
    .replace(/[ \t\r\n]+/g, " ")
    .trim();
}

function parseClock(value, allowEndOfDay = false) {
  const match = /^(\d{1,2}):(\d{2})$/.exec(value);
  if (!match) return null;
  const hour = Number(match[1]);
  const minute = Number(match[2]);
  if (allowEndOfDay && hour === 24 && minute === 0) return 1440;
  if (hour < 0 || hour > 23 || minute < 0 || minute > 59) return null;
  return hour * 60 + minute;
}

function formatClock(minutes) {
  if (minutes === 1440) return "24:00";
  return `${String(Math.floor(minutes / 60)).padStart(2, "0")}:${String(minutes % 60).padStart(2, "0")}`;
}

export function parseScheduleHtml(html) {
  if (typeof html !== "string" || html.length === 0) {
    throw new Error("Source page is empty");
  }

  const text = htmlToText(html);
  const archiveIndex = text.toLocaleLowerCase("uk").indexOf("архів графіків");
  const currentSection = archiveIndex >= 0 ? text.slice(0, archiveIndex) : text;
  const dateMatch = /(\d{2})\.(\d{2})\.(20\d{2})\s*р\.?/u.exec(currentSection);
  if (!dateMatch) throw new Error("Could not find schedule date");

  const date = `${dateMatch[3]}-${dateMatch[2]}-${dateMatch[1]}`;
  const parsedDate = new Date(`${date}T12:00:00Z`);
  if (Number.isNaN(parsedDate.getTime())
    || parsedDate.toISOString().slice(0, 10) !== date) {
    throw new Error("Source contains an invalid date");
  }

  const queues = {};
  const queuePattern = /Підчерга\s*([1-6]\.[12])\s*[–—−-]\s*((?:\d{1,2}:\d{2}\s*[-–—−]\s*\d{1,2}:\d{2}\s*(?:;\s*)?)+)/giu;
  for (const match of currentSection.matchAll(queuePattern)) {
    const queueId = match[1];
    if (queues[queueId]) continue;

    const intervals = [];
    const intervalPattern = /(\d{1,2}:\d{2})\s*[-–—−]\s*(\d{1,2}:\d{2})/gu;
    for (const intervalMatch of match[2].matchAll(intervalPattern)) {
      const start = parseClock(intervalMatch[1]);
      const end = parseClock(intervalMatch[2], true);
      if (start === null || end === null || end <= start) {
        throw new Error(`Invalid outage interval for queue ${queueId}`);
      }
      intervals.push({ start, end });
    }

    intervals.sort((a, b) => a.start - b.start);
    for (let index = 1; index < intervals.length; index += 1) {
      if (intervals[index].start < intervals[index - 1].end) {
        throw new Error(`Overlapping outage intervals for queue ${queueId}`);
      }
    }
    if (intervals.length === 0) {
      throw new Error(`No outage intervals found for queue ${queueId}`);
    }
    queues[queueId] = intervals;
  }

  const missingQueues = QUEUE_IDS.filter((queueId) => !queues[queueId]);
  if (missingQueues.length > 0) {
    throw new Error(`Source schedule is incomplete; missing queues: ${missingQueues.join(", ")}`);
  }

  return { date, queues };
}

function makeQueueRecord(intervals, updatedAt, active = false, previousOutages = [], now = new Date()) {
  const outages = intervals.map(({ start, end }) => ({
    from: formatClock(start),
    to: formatClock(end)
  }));
  const timeline = [];
  let cursor = 0;
  for (const interval of intervals) {
    if (cursor < interval.start) {
      timeline.push({
        from: formatClock(cursor),
        to: formatClock(interval.start),
        on: true
      });
    }
    timeline.push({
      from: formatClock(interval.start),
      to: formatClock(interval.end),
      on: false
    });
    cursor = interval.end;
  }
  if (cursor < 1440) {
    timeline.push({ from: formatClock(cursor), to: "24:00", on: true });
  }

  const nowParts = Object.fromEntries(new Intl.DateTimeFormat("en-GB", {
    timeZone: KYIV_ZONE,
    hour: "2-digit",
    minute: "2-digit",
    hourCycle: "h23"
  }).formatToParts(now)
    .filter((part) => part.type !== "literal")
    .map((part) => [part.type, part.value]));
  const nowMinutes = Number(nowParts.hour) * 60 + Number(nowParts.minute);
  const currentIndex = active
    ? timeline.findIndex((segment) => {
      const from = parseClock(segment.from);
      const to = parseClock(segment.to, true);
      return nowMinutes >= from && nowMinutes < to;
    })
    : -1;
  const nextChange = timeline.find((segment) =>
    parseClock(segment.to, true) > nowMinutes);

  return {
    isLightOn: currentIndex >= 0 ? timeline[currentIndex].on : null,
    currentPeriod: currentIndex >= 0
      ? { from: timeline[currentIndex].from, to: timeline[currentIndex].to }
      : null,
    nextChangeAt: nextChange?.to || null,
    shifted: false,
    previousEnd: null,
    previousStart: null,
    shiftDetectedAt: null,
    timeline,
    outages,
    previousOutages,
    updatedAt
  };
}

function getRecordForDate(document, date) {
  if (!document || typeof document !== "object") return null;
  for (const key of ["today", "tomorrow", "yesterday"]) {
    if (document[key]?.date === date) return document[key];
  }
  if (document.date === date && document.queues) return document;
  if (Array.isArray(document.days)) {
    return document.days.find((record) => record?.date === date) || null;
  }
  return null;
}

export function buildDocument(parsed, previous, now = new Date()) {
  const todayDate = kyivDate(now);
  const tomorrowDate = addDays(todayDate, 1);
  const yesterdayDate = addDays(todayDate, -1);
  if (![yesterdayDate, todayDate, tomorrowDate].includes(parsed.date)) {
    throw new Error(`Source schedule date ${parsed.date} is outside the expected date range`);
  }

  const updatedAt = now.toISOString();
  const records = {};
  for (const [label, date] of [
    ["yesterday", yesterdayDate],
    ["today", todayDate],
    ["tomorrow", tomorrowDate]
  ]) {
    const previousRecord = getRecordForDate(previous, date);
    const isSourceDate = parsed.date === date;
    const priorQueues = isSourceDate ? previousRecord?.queues : null;
    const queues = isSourceDate
      ? Object.fromEntries(QUEUE_IDS.map((queueId) => [
        queueId,
        makeQueueRecord(
          parsed.queues[queueId],
          updatedAt,
          date === todayDate,
          priorQueues?.[queueId]?.outages || [],
          now
        )
      ]))
      : (previousRecord?.queues || {});

    records[label] = {
      date,
      source: SOURCE_URL,
      sourceStatus: isSourceDate || previousRecord?.sourceStatus === "live"
        ? "live"
        : "not_published",
      region: "Хмельницька область",
      timezone: KYIV_ZONE,
      updatedAt: isSourceDate ? updatedAt : (previousRecord?.updatedAt || null),
      queues
    };
  }

  const today = records.today;
  return {
    ...today,
    checkedAt: updatedAt,
    date: todayDate,
    source: SOURCE_URL,
    sourceStatus: today.sourceStatus,
    region: "Хмельницька область",
    timezone: KYIV_ZONE,
    yesterday: records.yesterday,
    today,
    tomorrow: records.tomorrow
  };
}

function canonicalize(value) {
  if (Array.isArray(value)) return value.map(canonicalize);
  if (!value || typeof value !== "object") return value;
  return Object.fromEntries(Object.keys(value)
    .filter((key) => key !== "updatedAt" && key !== "checkedAt")
    .sort()
    .map((key) => [key, canonicalize(value[key])]));
}

export function schedulesEqual(left, right) {
  return JSON.stringify(canonicalize(left)) === JSON.stringify(canonicalize(right));
}

async function fetchSource(url, fetchImpl = fetch, sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms))) {
  let lastError;
  for (let attempt = 1; attempt <= 3; attempt += 1) {
    try {
      const response = await fetchImpl(url, {
        headers: {
          "User-Agent": "Pixel-Svitla-ScheduleBot/1.0 (+https://github.com/KUB-Corporation/Pixel-Svitla)",
          "Accept": "text/html,application/xhtml+xml"
        },
        signal: AbortSignal.timeout(15000)
      });
      if (!response.ok) {
        const error = new Error(`Source returned HTTP ${response.status}`);
        if (response.status < 500 && response.status !== 429) {
          error.retryable = false;
          throw error;
        }
        lastError = error;
      } else {
        return await response.text();
      }
    } catch (error) {
      if (error.retryable === false) throw error;
      lastError = error;
    }
    if (attempt < 3) await sleep(500 * attempt);
  }
  throw lastError || new Error("Could not fetch source page");
}

async function githubRequest(path, token, options = {}) {
  return fetch(`https://api.github.com${path}`, {
    ...options,
    headers: {
      "Accept": "application/vnd.github+json",
      "Authorization": `Bearer ${token}`,
      "X-GitHub-Api-Version": "2022-11-28",
      "User-Agent": "Pixel-Svitla-Cloudflare-Worker",
      ...options.headers
    }
  });
}

function encodeBase64Utf8(text) {
  const bytes = new TextEncoder().encode(text);
  let binary = "";
  for (let index = 0; index < bytes.length; index += 0x8000) {
    binary += String.fromCharCode(...bytes.subarray(index, index + 0x8000));
  }
  return btoa(binary);
}

async function updateGitHubFile(document, token) {
  if (!token) throw new Error("GITHUB_TOKEN is not configured");
  const path = `/repos/${REPOSITORY}/contents/${DATA_PATH}?ref=main`;
  const currentResponse = await githubRequest(path, token);
  let sha;
  if (currentResponse.ok) {
    const currentFile = await currentResponse.json();
    sha = currentFile.sha;
  } else if (currentResponse.status !== 404) {
    throw new Error(`GitHub contents GET failed: HTTP ${currentResponse.status} ${await currentResponse.text()}`);
  }

  const body = {
    message: `chore: update schedule ${document.date}`,
    content: encodeBase64Utf8(`${JSON.stringify(document, null, 2)}\n`),
    branch: "main"
  };
  if (sha) body.sha = sha;
  const putResponse = await githubRequest(
    `/repos/${REPOSITORY}/contents/${DATA_PATH}`,
    token,
    {
      method: "PUT",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(body)
    }
  );
  if (!putResponse.ok) {
    throw new Error(`GitHub contents PUT failed: HTTP ${putResponse.status} ${await putResponse.text()}`);
  }
  const result = await putResponse.json();
  return result.commit?.html_url || null;
}

export async function syncSchedule(env, dependencies = {}) {
  if (!env.SCHEDULE_KV) throw new Error("SCHEDULE_KV binding is not configured");
  const checkedAt = new Date(dependencies.now || Date.now()).toISOString();
  const previousMetadata = await env.SCHEDULE_KV.get(METADATA_KEY, "json");
  const metadata = {
    lastCheckedAt: checkedAt,
    lastUpdatedAt: previousMetadata?.lastUpdatedAt || null,
    scheduleDate: previousMetadata?.scheduleDate || null,
    sourceStatus: previousMetadata?.sourceStatus || null
  };
  await env.SCHEDULE_KV.put(METADATA_KEY, JSON.stringify(metadata));

  const sourceUrl = env.SOURCE_URL || SOURCE_URL;
  const html = await fetchSource(sourceUrl, dependencies.fetch || fetch, dependencies.sleep);
  const parsed = parseScheduleHtml(html);
  const previous = await env.SCHEDULE_KV.get(SOURCE_KEY, "json");
  const document = buildDocument(parsed, previous, new Date(checkedAt));
  const checkedMetadata = {
    ...metadata,
    scheduleDate: parsed.date,
    sourceStatus: document.sourceStatus
  };
  await env.SCHEDULE_KV.put(METADATA_KEY, JSON.stringify(checkedMetadata));

  if (schedulesEqual(document, previous)) {
    await env.SCHEDULE_KV.put(SOURCE_KEY, JSON.stringify(document));
    return { status: "unchanged", date: document.date, checkedAt: document.checkedAt };
  }

  const commitUrl = await updateGitHubFile(document, env.GITHUB_TOKEN);
  await env.SCHEDULE_KV.put(SOURCE_KEY, JSON.stringify(document));
  await env.SCHEDULE_KV.put(METADATA_KEY, JSON.stringify({
    ...checkedMetadata,
    lastUpdatedAt: document.updatedAt
  }));
  return {
    status: "updated",
    date: document.date,
    updatedAt: document.updatedAt,
    commitUrl
  };
}

function jsonResponse(body, status = 200) {
  return new Response(JSON.stringify(body, null, 2), {
    status,
    headers: { "Content-Type": "application/json; charset=utf-8" }
  });
}

export default {
  async scheduled(_event, env, ctx) {
    ctx.waitUntil(syncSchedule(env).then((result) => {
      console.log(JSON.stringify(result));
    }).catch((error) => {
      console.error(JSON.stringify({ status: "error", message: error.message }));
    }));
  },

  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname === "/" || url.pathname === "/health") {
      if (!env.SCHEDULE_KV) {
        return jsonResponse({ error: "SCHEDULE_KV binding is not configured" }, 503);
      }
      const metadata = await env.SCHEDULE_KV.get(METADATA_KEY, "json");
      return jsonResponse({
        name: "pixel-svitla-worker",
        status: "ok",
        cron: CRON,
        lastCheckedAt: metadata?.lastCheckedAt || null,
        lastUpdatedAt: metadata?.lastUpdatedAt || null,
        scheduleDate: metadata?.scheduleDate || null,
        sourceStatus: metadata?.sourceStatus || null,
        trigger: "POST /trigger"
      });
    }
    if (url.pathname === "/trigger") {
      if (request.method !== "POST") {
        return jsonResponse({ error: "Use POST /trigger with a bearer token" }, 405);
      }
      if (!env.GITHUB_TOKEN) {
        return jsonResponse({ error: "GITHUB_TOKEN is not configured" }, 503);
      }
      if (request.headers.get("Authorization") !== `Bearer ${env.GITHUB_TOKEN}`) {
        return jsonResponse({ error: "Unauthorized" }, 401);
      }
      try {
        return jsonResponse(await syncSchedule(env));
      } catch (error) {
        console.error(error);
        return jsonResponse({ status: "error", message: error.message }, 502);
      }
    }
    return jsonResponse({ error: "Not found" }, 404);
  }
};
