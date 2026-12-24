/**
 * Sakana AI-Timetable PWA — Schedule & Base+Overrides Resolution Engine
 * Mirrors cloudflare-worker/src/index.js exact date, week, and override rules.
 */

export const COURSE_PALETTE = [
  "#4A777D",
  "#FF7868",
  "#5B8DEF",
  "#4EA584",
  "#7A74C9",
  "#E59853",
  "#C96F9B",
  "#3E96A8",
  "#8D7B68",
  "#638C6D",
];

export const DAY_LABELS = ["", "周一", "周二", "周三", "周四", "周五", "周六", "周日"];
export const DAY_SHORT = ["", "一", "二", "三", "四", "五", "六", "日"];

export function dayLabel(d) {
  return DAY_LABELS[d] || `周${d}`;
}

export function pad2(n) {
  return String(n).padStart(2, "0");
}

export function clamp(v, min, max) {
  return Math.min(max, Math.max(min, v));
}

export function colorForName(name) {
  let h = 0;
  const s = String(name || "");
  for (let i = 0; i < s.length; i++) h = (h * 31 + s.charCodeAt(i)) | 0;
  return COURSE_PALETTE[Math.abs(h) % COURSE_PALETTE.length];
}

export function isoToEpochDay(iso) {
  const m = String(iso || "").match(/^(\d{4})-(\d{1,2})-(\d{1,2})/);
  if (!m) return null;
  return Math.floor(Date.UTC(Number(m[1]), Number(m[2]) - 1, Number(m[3])) / 86_400_000);
}

export function epochDayToIso(epochDay) {
  const d = new Date(epochDay * 86_400_000);
  return `${d.getUTCFullYear()}-${pad2(d.getUTCMonth() + 1)}-${pad2(d.getUTCDate())}`;
}

export function epochDayToMonthDay(epochDay) {
  const d = new Date(epochDay * 86_400_000);
  return `${d.getUTCMonth() + 1}/${d.getUTCDate()}`;
}

export function getTodayLocalParts() {
  const now = new Date();
  const jsDow = now.getDay();
  const year = now.getFullYear();
  const month = now.getMonth() + 1;
  const day = now.getDate();
  return {
    year,
    month,
    day,
    hour: now.getHours(),
    minute: now.getMinutes(),
    dayOfWeek: jsDow === 0 ? 7 : jsDow,
    epochDay: Math.floor(Date.UTC(year, month - 1, day) / 86_400_000),
    iso: `${year}-${pad2(month)}-${pad2(day)}`,
  };
}

export function calculateRawWeek(semester, epochDay) {
  const startEpoch = isoToEpochDay(semester?.startDate);
  if (startEpoch == null) return 1;
  const diff = epochDay - startEpoch;
  return diff < 0 ? Math.trunc((diff - 6) / 7) : Math.floor(diff / 7) + 1;
}

export function getWeekDateRange(semester, weekNumber) {
  const startEpoch = isoToEpochDay(semester?.startDate);
  if (startEpoch == null) return { startEpoch: null, days: [] };
  const weekStart = startEpoch + (weekNumber - 1) * 7;
  const days = [];
  for (let i = 0; i < 7; i++) {
    const ep = weekStart + i;
    days.push({
      dayOfWeek: i + 1,
      shortLabel: DAY_SHORT[i + 1],
      fullLabel: DAY_LABELS[i + 1],
      epochDay: ep,
      iso: epochDayToIso(ep),
      md: epochDayToMonthDay(ep),
    });
  }
  return {
    startEpoch: weekStart,
    startIso: days[0].iso,
    endIso: days[6].iso,
    days,
  };
}

export function parseMinutes(hhMm) {
  const parts = String(hhMm || "").split(":");
  if (parts.length < 2) return null;
  const h = parseInt(parts[0], 10);
  const m = parseInt(parts[1], 10);
  if (!Number.isFinite(h) || !Number.isFinite(m)) return null;
  return h * 60 + m;
}

export function getCourseWeeks(course) {
  if (Array.isArray(course.weeks)) {
    return course.weeks.map(Number).filter((n) => Number.isInteger(n) && n >= 1 && n <= 30);
  }
  if (typeof course.weeksCsv === "string") {
    return course.weeksCsv
      .split(",")
      .map((x) => parseInt(x.trim(), 10))
      .filter((n) => Number.isInteger(n) && n >= 1 && n <= 30);
  }
  return [];
}

/**
 * Resolve a given teaching week into:
 * - active: REGULAR, RESCHEDULED, EXTRA (1:1 parity with Worker resolveWeekItems)
 * - ghosts: CANCELLED and MOVED_AWAY markers on original slots
 * - nonWeek: regular courses that don't run in this week
 * - weekOverrides: all override records touching this week (as source or target)
 */
export function resolveWeekSchedule(weekNumber, courses, overrides, timeSlots, semester) {
  const safeCourses = Array.isArray(courses) ? courses : [];
  const safeOverrides = Array.isArray(overrides) ? overrides : [];
  const safeSlots = Array.isArray(timeSlots) ? timeSlots : [];
  const slotMap = new Map(safeSlots.map((s) => [Number(s.section), s]));
  const courseById = new Map(safeCourses.map((c) => [Number(c.id), c]));
  const startEpoch = isoToEpochDay(semester?.startDate);

  const dateForDay = (dow) =>
    startEpoch != null ? epochDayToIso(startEpoch + (weekNumber - 1) * 7 + (dow - 1)) : "";

  const suppressedByCourse = new Map();
  for (const ov of safeOverrides) {
    if (
      ov.courseId != null &&
      Number(ov.sourceWeek) === weekNumber &&
      (ov.overrideType === "CANCEL" || ov.overrideType === "RESCHEDULE")
    ) {
      suppressedByCourse.set(Number(ov.courseId), ov);
    }
  }

  const active = [];
  const ghosts = [];
  const nonWeek = [];

  for (const c of safeCourses) {
    const weeks = getCourseWeeks(c);
    const inWeek = weeks.includes(weekNumber);
    const startSec = Number(c.startSection);
    const endSec = Number(c.endSection);
    const baseItem = {
      uid: `course-${c.id}-w${weekNumber}`,
      courseId: Number(c.id),
      overrideId: null,
      name: c.name || "未命名课程",
      teacher: c.teacher || "",
      location: c.location || "",
      dayOfWeek: Number(c.dayOfWeek),
      dayLabel: dayLabel(Number(c.dayOfWeek)),
      startSection: startSec,
      endSection: endSec,
      startTime: slotMap.get(startSec)?.startTime || "",
      endTime: slotMap.get(endSec)?.endTime || "",
      colorHex: c.colorHex || colorForName(c.name),
      weekRule: c.weekRule || "",
      weeks,
      note: c.note || "",
      date: dateForDay(Number(c.dayOfWeek)),
    };

    if (inWeek) {
      const supOv = suppressedByCourse.get(Number(c.id));
      if (!supOv) {
        active.push({
          ...baseItem,
          kind: "REGULAR",
          badge: "",
          overrideReason: "",
          override: null,
        });
      } else {
        ghosts.push({
          ...baseItem,
          uid: `ghost-${c.id}-ov${supOv.id}`,
          overrideId: supOv.id,
          kind: supOv.overrideType === "CANCEL" ? "CANCELLED" : "MOVED_AWAY",
          badge: supOv.overrideType === "CANCEL" ? "已停课" : "已调课",
          overrideReason: supOv.reason || "",
          override: supOv,
        });
      }
    } else {
      nonWeek.push({
        ...baseItem,
        uid: `nonweek-${c.id}-w${weekNumber}`,
        kind: "NON_WEEK",
        badge: "非本周",
        overrideReason: "",
        override: null,
      });
    }
  }

  for (const ov of safeOverrides) {
    if (Number(ov.targetWeek) !== weekNumber) continue;
    if (ov.overrideType !== "RESCHEDULE" && ov.overrideType !== "EXTRA") continue;
    const base = ov.courseId != null ? courseById.get(Number(ov.courseId)) : null;
    const startSec = Number(ov.targetStartSection);
    const endSec = Number(ov.targetEndSection);
    const name =
      ov.overrideName || base?.name || (ov.overrideType === "RESCHEDULE" ? "调课课程" : "临时课程");
    active.push({
      uid: `ov-${ov.id}-w${weekNumber}`,
      courseId: ov.courseId != null ? Number(ov.courseId) : null,
      overrideId: ov.id,
      name,
      teacher: ov.overrideTeacher || base?.teacher || "",
      location: ov.overrideLocation || base?.location || "",
      dayOfWeek: Number(ov.targetDayOfWeek),
      dayLabel: dayLabel(Number(ov.targetDayOfWeek)),
      startSection: startSec,
      endSection: endSec,
      startTime: slotMap.get(startSec)?.startTime || "",
      endTime: slotMap.get(endSec)?.endTime || "",
      colorHex: ov.overrideColorHex || base?.colorHex || (ov.overrideType === "EXTRA" ? "#FF7868" : colorForName(name)),
      weekRule: base?.weekRule || `第${weekNumber}周`,
      weeks: base ? getCourseWeeks(base) : [weekNumber],
      note: base?.note || "",
      date: dateForDay(Number(ov.targetDayOfWeek)),
      kind: ov.overrideType === "RESCHEDULE" ? "RESCHEDULED" : "EXTRA",
      badge: ov.overrideType === "RESCHEDULE" ? "调课" : "临时",
      overrideReason: ov.reason || "",
      override: ov,
      baseCourse: base || null,
    });
  }

  const sorter = (a, b) => a.dayOfWeek - b.dayOfWeek || a.startSection - b.startSection;
  active.sort(sorter);
  ghosts.sort(sorter);
  nonWeek.sort(sorter);

  const weekOverrides = safeOverrides.filter(
    (ov) => Number(ov.sourceWeek) === weekNumber || Number(ov.targetWeek) === weekNumber
  );

  return { active, ghosts, nonWeek, weekOverrides };
}

/**
 * Determine current class status (in progress, upcoming, or finished) for Today view.
 */
export function computeTodayStatus(todayClasses, nowMinutes) {
  if (!todayClasses.length) {
    return { state: "empty", title: "今日无课", subtitle: "享受自由安排的一天" };
  }

  const withMins = todayClasses
    .map((item) => ({
      item,
      startMin: parseMinutes(item.startTime),
      endMin: parseMinutes(item.endTime),
    }))
    .filter((x) => x.startMin != null && x.endMin != null)
    .sort((a, b) => a.startMin - b.startMin);

  for (const entry of withMins) {
    if (nowMinutes >= entry.startMin && nowMinutes <= entry.endMin) {
      const total = Math.max(1, entry.endMin - entry.startMin);
      const elapsed = nowMinutes - entry.startMin;
      const remain = Math.max(0, entry.endMin - nowMinutes);
      return {
        state: "ongoing",
        item: entry.item,
        progress: Math.min(100, Math.round((elapsed / total) * 100)),
        remainingMin: remain,
      };
    }
  }

  const next = withMins.find((entry) => entry.startMin > nowMinutes);
  if (next) {
    const diff = next.startMin - nowMinutes;
    return {
      state: "upcoming",
      item: next.item,
      startsInMin: diff,
    };
  }

  return {
    state: "done",
    title: "今日课程已全部结束",
    subtitle: `共完成 ${todayClasses.length} 节排课`,
  };
}

export function formatDuration(mins) {
  if (mins <= 0) return "即将开始";
  const h = Math.floor(mins / 60);
  const m = mins % 60;
  if (h > 0 && m > 0) return `${h} 小时 ${m} 分钟`;
  if (h > 0) return `${h} 小时`;
  return `${m} 分钟`;
}

export function formatOverrideSummary(ov, courseById) {
  const base = ov.courseId != null ? courseById.get(Number(ov.courseId)) : null;
  const name = ov.overrideName || base?.name || "课程";
  if (ov.overrideType === "CANCEL") {
    return {
      typeLabel: "停课",
      tone: "coral",
      title: name,
      detail: `第 ${ov.sourceWeek} 周${base ? ` ${dayLabel(base.dayOfWeek)} 第${base.startSection}-${base.endSection}节` : ""} 停课`,
      reason: ov.reason || "",
    };
  }
  if (ov.overrideType === "RESCHEDULE") {
    const loc = ov.overrideLocation || base?.location;
    return {
      typeLabel: "调课",
      tone: "coral",
      title: name,
      detail: `第 ${ov.sourceWeek} 周 → 第 ${ov.targetWeek} 周 ${dayLabel(ov.targetDayOfWeek)} 第${ov.targetStartSection}-${ov.targetEndSection}节${loc ? ` · ${loc}` : ""}`,
      reason: ov.reason || "",
    };
  }
  const loc = ov.overrideLocation || base?.location;
  return {
    typeLabel: "临时加课",
    tone: "teal",
    title: name,
    detail: `第 ${ov.targetWeek} 周 ${dayLabel(ov.targetDayOfWeek)} 第${ov.targetStartSection}-${ov.targetEndSection}节${loc ? ` · ${loc}` : ""}`,
    reason: ov.reason || "",
  };
}
