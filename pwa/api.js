/**
 * Sakana AI-Timetable PWA — Cloud Worker API & LocalStorage Layer
 * Zero hardcoded URLs or secrets: users configure Worker URL and Bearer Token on first launch.
 */

const STORAGE_KEYS = {
  CONFIG: "sakana_pwa_config_v1",
  SNAPSHOT: "sakana_pwa_snapshot_v1",
  PREFS: "sakana_pwa_prefs_v1",
};

export function normalizeBaseUrl(rawUrl) {
  const trimmed = String(rawUrl || "").trim();
  if (!trimmed) return "";
  const withProto = /^https?:\/\//i.test(trimmed) ? trimmed : `https://${trimmed}`;
  return withProto.replace(/\/+$/, "");
}

export function loadConfig() {
  try {
    const raw = localStorage.getItem(STORAGE_KEYS.CONFIG);
    if (!raw) return null;
    const parsed = JSON.parse(raw);
    if (!parsed || typeof parsed !== "object") return null;
    if (parsed.mode === "demo") {
      return { mode: "demo", workerUrl: "", token: "", clientName: "示例预览模式", permission: "READ_ONLY" };
    }
    const workerUrl = normalizeBaseUrl(parsed.workerUrl);
    const token = String(parsed.token || "").trim();
    if (!workerUrl || !token) return null;
    return {
      mode: "live",
      workerUrl,
      token,
      clientName: parsed.clientName || "",
      permission: parsed.permission || "",
    };
  } catch {
    return null;
  }
}

export function saveConfig(config) {
  localStorage.setItem(STORAGE_KEYS.CONFIG, JSON.stringify(config));
}

export function clearConfigAndCache() {
  localStorage.removeItem(STORAGE_KEYS.CONFIG);
  localStorage.removeItem(STORAGE_KEYS.SNAPSHOT);
}

export function loadSnapshot() {
  try {
    const raw = localStorage.getItem(STORAGE_KEYS.SNAPSHOT);
    if (!raw) return null;
    return JSON.parse(raw);
  } catch {
    return null;
  }
}

export function saveSnapshot(snapshot) {
  localStorage.setItem(STORAGE_KEYS.SNAPSHOT, JSON.stringify(snapshot));
}

export function clearSnapshot() {
  localStorage.removeItem(STORAGE_KEYS.SNAPSHOT);
}

export function loadPrefs() {
  const defaults = {
    theme: "auto", // auto | light | dark
    showWeekend: true,
    showCancelledGhosts: true,
    showNonCurrentWeek: false,
  };
  try {
    const raw = localStorage.getItem(STORAGE_KEYS.PREFS);
    if (!raw) return defaults;
    return { ...defaults, ...JSON.parse(raw) };
  } catch {
    return defaults;
  }
}

export function savePrefs(prefs) {
  localStorage.setItem(STORAGE_KEYS.PREFS, JSON.stringify(prefs));
}

async function fetchJson(url, token, timeoutMs = 12000) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const headers = { Accept: "application/json" };
    if (token) {
      headers.Authorization = `Bearer ${token}`;
    }
    const res = await fetch(url, {
      method: "GET",
      headers,
      mode: "cors",
      cache: "no-store",
      signal: controller.signal,
    });
    const text = await res.text();
    let data = null;
    try {
      data = text ? JSON.parse(text) : null;
    } catch {
      data = null;
    }
    if (!res.ok) {
      const msg = (data && (data.error || data.message)) || `HTTP ${res.status}`;
      const err = new Error(msg);
      err.status = res.status;
      throw err;
    }
    return data;
  } catch (err) {
    if (err && err.name === "AbortError") {
      throw new Error("请求超时，请检查 Worker 地址或网络连接");
    }
    throw err;
  } finally {
    clearTimeout(timer);
  }
}

/**
 * Verify Worker health & Bearer token before persisting credentials.
 */
export async function testConnection(rawUrl, rawToken) {
  const workerUrl = normalizeBaseUrl(rawUrl);
  const token = String(rawToken || "").trim();
  if (!workerUrl) throw new Error("请输入 Cloudflare Worker 地址");
  if (!token) throw new Error("请输入 Bearer Token 或 ADMIN_SECRET");

  let parsedUrl;
  try {
    parsedUrl = new URL(workerUrl);
  } catch {
    throw new Error("Worker 地址格式不正确，请输入完整 HTTPS 地址");
  }
  if (!["https:", "http:"].includes(parsedUrl.protocol)) {
    throw new Error("Worker 地址必须以 https:// 或 http:// 开头");
  }

  const health = await fetchJson(`${workerUrl}/api/v1/health`, null);
  if (!health || health.status !== "ok") {
    throw new Error("该地址未返回有效的课表 Worker 健康状态");
  }
  if (health.dbReady === false) {
    throw new Error("Worker 尚未绑定 D1 数据库（dbReady: false）");
  }

  const me = await fetchJson(`${workerUrl}/api/v1/auth/me`, token);
  if (!me || !me.ok) {
    throw new Error("Token 验证失败，请检查密钥是否正确");
  }

  return {
    workerUrl,
    token,
    health,
    me,
  };
}

/**
 * Pull full read-only snapshot from Worker REST API v1 in parallel.
 */
export async function syncTimetable(config) {
  if (config.mode === "demo") {
    const demo = buildDemoSnapshot();
    saveSnapshot(demo);
    return demo;
  }

  const { workerUrl, token } = config;
  const [overview, coursesRes, overridesRes] = await Promise.all([
    fetchJson(`${workerUrl}/api/v1/overview`, token),
    fetchJson(`${workerUrl}/api/v1/courses`, token),
    fetchJson(`${workerUrl}/api/v1/overrides`, token),
  ]);

  const snapshot = {
    syncedAt: Date.now(),
    mode: "live",
    overview,
    courses: Array.isArray(coursesRes?.courses) ? coursesRes.courses : [],
    overrides: Array.isArray(overridesRes?.overrides) ? overridesRes.overrides : [],
  };

  saveSnapshot(snapshot);
  return snapshot;
}

/**
 * Offline demo data for previewing the Liquid Glass UI without entering credentials.
 */
export function buildDemoSnapshot() {
  const now = new Date();
  const jsDow = now.getDay();
  const todayDow = jsDow === 0 ? 7 : jsDow;
  const todayIso = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, "0")}-${String(now.getDate()).padStart(2, "0")}`;

  const monday = new Date(now.getFullYear(), now.getMonth(), now.getDate() - (todayDow - 1) - 28);
  const startIso = `${monday.getFullYear()}-${String(monday.getMonth() + 1).padStart(2, "0")}-${String(monday.getDate()).padStart(2, "0")}`;

  const timeSlots = [
    { section: 1, startTime: "08:00", endTime: "08:45", periodGroup: "MORNING" },
    { section: 2, startTime: "08:55", endTime: "09:40", periodGroup: "MORNING" },
    { section: 3, startTime: "10:00", endTime: "10:45", periodGroup: "MORNING" },
    { section: 4, startTime: "10:55", endTime: "11:40", periodGroup: "MORNING" },
    { section: 5, startTime: "14:00", endTime: "14:45", periodGroup: "AFTERNOON" },
    { section: 6, startTime: "14:55", endTime: "15:40", periodGroup: "AFTERNOON" },
    { section: 7, startTime: "16:00", endTime: "16:45", periodGroup: "AFTERNOON" },
    { section: 8, startTime: "16:55", endTime: "17:40", periodGroup: "AFTERNOON" },
    { section: 9, startTime: "19:00", endTime: "19:45", periodGroup: "EVENING" },
    { section: 10, startTime: "19:55", endTime: "20:40", periodGroup: "EVENING" },
    { section: 11, startTime: "20:50", endTime: "21:35", periodGroup: "EVENING" },
    { section: 12, startTime: "21:45", endTime: "22:30", periodGroup: "EVENING" },
  ];

  const allWeeks = Array.from({ length: 16 }, (_, i) => i + 1);
  const oddWeeks = allWeeks.filter((w) => w % 2 === 1);
  const evenWeeks = allWeeks.filter((w) => w % 2 === 0);

  const courses = [
    {
      id: 1,
      name: "高等数学（上）",
      teacher: "陈明远",
      location: "教一 201",
      dayOfWeek: 1,
      dayLabel: "周一",
      startSection: 1,
      endSection: 2,
      weeks: allWeeks,
      weekRule: "1-16周",
      colorHex: "#4A777D",
      note: "需带习题集，随堂小测",
    },
    {
      id: 2,
      name: "模拟电子技术",
      teacher: "林知行",
      location: "工科楼 B305",
      dayOfWeek: 2,
      dayLabel: "周二",
      startSection: 3,
      endSection: 4,
      weeks: allWeeks,
      weekRule: "1-16周",
      colorHex: "#5B8DEF",
      note: "放大电路分析章节",
    },
    {
      id: 3,
      name: "大学物理实验",
      teacher: "周婉清",
      location: "实验楼 402",
      dayOfWeek: 3,
      dayLabel: "周三",
      startSection: 5,
      endSection: 7,
      weeks: oddWeeks,
      weekRule: "1-15单周",
      colorHex: "#4EA584",
      note: "提前写好预习报告",
    },
    {
      id: 4,
      name: "机器人运动学",
      teacher: "许景行",
      location: "信控楼 A108",
      dayOfWeek: 4,
      dayLabel: "周四",
      startSection: 1,
      endSection: 2,
      weeks: allWeeks,
      weekRule: "1-16周",
      colorHex: "#7A74C9",
      note: "D-H 参数推导",
    },
    {
      id: 5,
      name: "嵌入式系统设计",
      teacher: "韩致远",
      location: "创新楼 310",
      dayOfWeek: 5,
      dayLabel: "周五",
      startSection: 5,
      endSection: 6,
      weeks: allWeeks,
      weekRule: "1-16周",
      colorHex: "#3E96A8",
      note: "携带 STM32 开发板",
    },
    {
      id: 6,
      name: "工程制图实训",
      teacher: "赵思齐",
      location: "机房 C202",
      dayOfWeek: 3,
      dayLabel: "周三",
      startSection: 1,
      endSection: 2,
      weeks: evenWeeks,
      weekRule: "2-16双周",
      colorHex: "#E59853",
      note: "双周上机",
    },
  ];

  const overrides = [
    {
      id: 101,
      semesterId: 1,
      courseId: 2,
      overrideType: "RESCHEDULE",
      sourceWeek: 5,
      targetWeek: 5,
      targetDayOfWeek: 4,
      targetStartSection: 5,
      targetEndSection: 6,
      overrideName: "",
      overrideTeacher: "",
      overrideLocation: "工科楼 B412",
      overrideColorHex: "#FF7868",
      reason: "教师学术会议，本周调至周四下午",
      createdAt: Date.now() - 86400000,
    },
    {
      id: 102,
      semesterId: 1,
      courseId: 5,
      overrideType: "CANCEL",
      sourceWeek: 5,
      targetWeek: 5,
      targetDayOfWeek: 5,
      targetStartSection: 5,
      targetEndSection: 6,
      overrideName: "",
      overrideTeacher: "",
      overrideLocation: "",
      overrideColorHex: "#FF7868",
      reason: "实验室设备维护，本周停课一次",
      createdAt: Date.now() - 43200000,
    },
    {
      id: 103,
      semesterId: 1,
      courseId: null,
      overrideType: "EXTRA",
      sourceWeek: 5,
      targetWeek: 5,
      targetDayOfWeek: todayDow,
      targetStartSection: 9,
      targetEndSection: 10,
      overrideName: "高数期中串讲补课",
      overrideTeacher: "陈明远",
      overrideLocation: "教一 105",
      overrideColorHex: "#FF7868",
      reason: "考前重点答疑",
      createdAt: Date.now() - 3600000,
    },
  ];

  return {
    syncedAt: Date.now(),
    mode: "demo",
    overview: {
      todayDate: todayIso,
      todayDayOfWeek: todayDow,
      todayWeekdayLabel: ["", "周一", "周二", "周三", "周四", "周五", "周六", "周日"][todayDow],
      currentTime: `${String(now.getHours()).padStart(2, "0")}:${String(now.getMinutes()).padStart(2, "0")}`,
      rawWeekNumber: 5,
      currentWeek: 5,
      cloudRevision: 1,
      activeSemester: {
        id: 1,
        name: "示例学期（预览模式）",
        startDate: startIso,
        totalWeeks: 20,
        isActive: true,
      },
      allSemesters: [],
      timeSlots,
      totalCourses: courses.length,
      totalOverrides: overrides.length,
    },
    courses,
    overrides,
  };
}
