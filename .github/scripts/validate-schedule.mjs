import { readFileSync } from "node:fs";

const schedule = JSON.parse(readFileSync("data/schedule.json", "utf8"));
if (!schedule || typeof schedule !== "object" || Array.isArray(schedule)) {
  throw new Error("Schedule root must be a JSON object");
}

const date = schedule.date;
const parsedDate = typeof date === "string" && /^\d{4}-\d{2}-\d{2}$/.test(date)
  ? new Date(`${date}T00:00:00.000Z`)
  : null;
if (!parsedDate || Number.isNaN(parsedDate.getTime())
  || parsedDate.toISOString().slice(0, 10) !== date) {
  throw new Error("Schedule must have a valid YYYY-MM-DD date");
}

if (!schedule.queues || typeof schedule.queues !== "object"
  || Array.isArray(schedule.queues)) {
  throw new Error("Schedule queues must be a JSON object");
}

const queueIds = Array.from({ length: 6 }, (_, index) => [
  `${index + 1}.1`,
  `${index + 1}.2`
]).flat();

function parseClock(value) {
  if (typeof value !== "string" || !/^(?:[01]\d|2[0-3]):[0-5]\d$/.test(value)) {
    if (value === "24:00") return 1440;
    throw new Error(`Invalid time value: ${value}`);
  }
  const [hours, minutes] = value.split(":").map(Number);
  return hours * 60 + minutes;
}

function validateIntervals(intervals, queueId, kind) {
  let previousEnd = 0;
  for (const interval of intervals) {
    if (!interval || typeof interval !== "object"
      || Array.isArray(interval) || typeof interval.from !== "string"
      || typeof interval.to !== "string") {
      throw new Error(`Queue ${queueId} has an invalid ${kind} interval`);
    }

    const start = parseClock(interval.from);
    const end = parseClock(interval.to);
    if (start >= end || start < previousEnd) {
      throw new Error(`Queue ${queueId} has an invalid or overlapping ${kind} interval`);
    }
    previousEnd = end;
  }
}

for (const id of queueIds) {
  const queue = schedule.queues[id];
  if (!queue || typeof queue !== "object"
    || !Array.isArray(queue.timeline) || !Array.isArray(queue.outages)) {
    throw new Error(`Queue ${id} is missing timeline or outages`);
  }
  validateIntervals(queue.timeline, id, "timeline");
  validateIntervals(queue.outages, id, "outage");
  if (queue.timeline.some((interval) => typeof interval.on !== "boolean")) {
    throw new Error(`Queue ${id} has a timeline interval without an on/off state`);
  }
}

console.log(`Validated schedule for ${date} (${queueIds.length} queues)`);
