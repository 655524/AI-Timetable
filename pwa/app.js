/**
 * Sakana AI-Timetable PWA — Main Application Controller
 */

import {
  loadConfig,
  saveConfig,
  clearConfigAndCache,
  loadSnapshot,
  clearSnapshot,
  loadPrefs,
  savePrefs,
  testConnection,
  syncTimetable,
} from "./api.js";

import {
  clamp,
  dayLabel,
  getTodayLocalParts,
  calculateRawWeek,
  getWeekDateRange,
  parseMinutes,
  resolveWeekSchedule,
  computeTodayStatus,
  formatDuration,
  formatOverrideSummary,
} from "./schedule.js";

const state = {
  config: null,
  snapshot: null,
  prefs: loadPrefs(),
  activeTab: "week", // week | today | settings
  selectedWeek: 1,
  isSyncing: false,
  renderedItemsByUid: new Map(),
};

const $ = (id) => document.getElementById(id);

function esc(str) {
  return String(str ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

let toastTimer = null;
function showToast(msg, durationMs = 2600) {
  const el = $("toast");
  el.textContent = msg;
  el.classList.remove("hidden");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.classList.add("hidden"), durationMs);
}

function applyTheme(theme) {
  const root = document.documentElement;
  if (theme === "light" || theme === "dark") {
    root.setAttribute("data-theme", theme);
  } else {
    root.removeAttribute("data-theme");
  }
}

function getSemester() {
  return (
    state.snapshot?.overview?.activeSemester || {
      id: 1,
      name: "当前学期",
      startDate: getTodayLocalParts().iso,
      totalWeeks: 20,
      isActive: true,
    }
  );
}

function getTimeSlots() {
  const slots = state.snapshot?.overview?.timeSlots;
  if (Array.isArray(slots) && slots.length > 0) {
    return [...slots].sort((a, b) => Number(a.section) - Number(b.section));
  }
  return Array.from({ length: 12 }, (_, i) => ({
    section: i + 1,
    startTime: "",
    endTime: "",
    periodGroup: i < 4 ? "MORNING" : i < 8 ? "AFTERNOON" : "EVENING",
  }));
}

function getCurrentWeekClamped() {
  const sem = getSemester();
  const today = getTodayLocalParts();
  const raw = calculateRawWeek(sem, today.epochDay);
  return clamp(raw, 1, Math.max(1, Number(sem.totalWeeks || 20)));
}

function getSlotHeightPx() {
  const raw = getComputedStyle(document.documentElement).getPropertyValue("--slot-height");
  const n = parseFloat(raw);
  return Number.isFinite(n) && n > 20 ? n : 54;
}

// ============================================================================
// Header & Tab Navigation
// ============================================================================

function renderHeader() {
  const sem = getSemester();
  const curWeek = getCurrentWeekClamped();
  const weekTitleBtn = $("weekTitleBtn");
  const headerTitle = $("headerTitle");
  const headerSub = $("headerSubtitle");
  const backBtn = $("backTodayBtn");
  const prevBtn = $("prevWeekBtn");
  const nextBtn = $("nextWeekBtn");
  const chevron = weekTitleBtn.querySelector(".week-title-chevron");

  if (state.activeTab === "week") {
    const range = getWeekDateRange(sem, state.selectedWeek);
    headerTitle.textContent = `第 ${state.selectedWeek} 周`;
    chevron.classList.remove("hidden");
    const isCur = state.selectedWeek === curWeek;
    const dateSpan = range.startIso ? `${range.startIso.slice(5)} ~ ${range.endIso.slice(5)}` : "";
    headerSub.textContent = `${sem.name}${dateSpan ? ` · ${dateSpan}` : ""}${isCur ? " · 本周" : ""}`;
    backBtn.classList.toggle("hidden", isCur);
    prevBtn.classList.remove("hidden");
    nextBtn.classList.remove("hidden");
  } else if (state.activeTab === "today") {
    const today = getTodayLocalParts();
    headerTitle.textContent = `${today.month}月${today.day}日 ${dayLabel(today.dayOfWeek)}`;
    chevron.classList.add("hidden");
    const rawWeek = calculateRawWeek(sem, today.epochDay);
    const weekText =
      rawWeek >= 1 && rawWeek <= sem.totalWeeks ? `第 ${rawWeek} 周` : rawWeek < 1 ? "未开学" : "已结课";
    headerSub.textContent = `${sem.name} · ${weekText}`;
    backBtn.classList.add("hidden");
    prevBtn.classList.add("hidden");
    nextBtn.classList.add("hidden");
  } else {
    headerTitle.textContent = "连接与设置";
    chevron.classList.add("hidden");
    headerSub.textContent = state.config?.mode === "live" ? "Cloudflare Workers 云端同步" : "示例预览模式";
    backBtn.classList.add("hidden");
    prevBtn.classList.add("hidden");
    nextBtn.classList.add("hidden");
  }
}

function switchTab(tab) {
  state.activeTab = tab;
  document.querySelectorAll(".view").forEach((v) => v.classList.remove("active"));
  const targetMap = { week: "viewWeek", today: "viewToday", settings: "viewSettings" };
  $(targetMap[tab])?.classList.add("active");

  document.querySelectorAll(".nav-item").forEach((btn) => {
    const active = btn.dataset.tab === tab;
    btn.classList.toggle("active", active);
    if (active) btn.setAttribute("aria-current", "page");
    else btn.removeAttribute("aria-current");
  });

  renderHeader();
  if (tab === "week") renderWeekView();
  if (tab === "today") renderTodayView();
  if (tab === "settings") renderSettingsView();
}

// ============================================================================
// Week Timetable Grid Renderer
// ============================================================================

function sectionsOverlap(a, b) {
  return a.startSection <= b.endSection && b.startSection <= a.endSection;
}

function layoutDayBlocks(items) {
  const sorted = [...items].sort((a, b) => a.startSection - b.startSection || a.endSection - b.endSection);
  const placed = [];
  for (const item of sorted) {
    const overlapping = placed.filter((p) => sectionsOverlap(p.item, item));
    const usedCols = new Set(overlapping.map((p) => p.col));
    let col = 0;
    while (usedCols.has(col)) col++;
    placed.push({ item, col, cols: 1 });
  }
  for (const p of placed) {
    const group = placed.filter((q) => sectionsOverlap(p.item, q.item));
    const maxCol = Math.max(...group.map((g) => g.col)) + 1;
    p.cols = maxCol;
  }
  return placed;
}

function renderWeekView() {
  const sem = getSemester();
  const slots = getTimeSlots();
  const today = getTodayLocalParts();
  const dayCount = state.prefs.showWeekend ? 7 : 5;
  const weekRange = getWeekDateRange(sem, state.selectedWeek);
  const days = weekRange.days.slice(0, dayCount);

  const gridCard = $("weekGridCard");
  gridCard.style.setProperty("--day-cols", String(dayCount));

  const resolved = resolveWeekSchedule(
    state.selectedWeek,
    state.snapshot?.courses || [],
    state.snapshot?.overrides || [],
    slots,
    sem
  );

  const ovBar = $("weekOverrideBar");
  if (resolved.weekOverrides.length > 0) {
    const counts = { CANCEL: 0, RESCHEDULE: 0, EXTRA: 0 };
    resolved.weekOverrides.forEach((o) => {
      if (counts[o.overrideType] !== undefined) counts[o.overrideType]++;
    });
    const parts = [];
    if (counts.RESCHEDULE) parts.push(`${counts.RESCHEDULE} 节调课`);
    if (counts.EXTRA) parts.push(`${counts.EXTRA} 节临时加课`);
    if (counts.CANCEL) parts.push(`${counts.CANCEL} 节停课`);
    ovBar.innerHTML = `
      <div class="override-banner-left">
        <span class="override-dot"></span>
        <span class="override-banner-text">本周变动：${esc(parts.join(" · "))}</span>
      </div>
      <span class="override-banner-cta">查看详情 ›</span>
    `;
    ovBar.classList.remove("hidden");
  } else {
    ovBar.classList.add("hidden");
  }

  const firstMonth = days[0] ? `${Number(days[0].iso.slice(5, 7))}月` : "";
  $("dayHeaderRow").innerHTML = `
    <div class="corner-month">${esc(firstMonth)}</div>
    ${days
      .map((d) => {
        const isToday = d.iso === today.iso;
        return `
          <div class="day-col-head ${isToday ? "is-today" : ""}">
            <span class="d-name">${esc(d.shortLabel)}</span>
            <span class="d-date">${esc(d.md)}</span>
          </div>
        `;
      })
      .join("")}
  `;

  $("timeAxis").innerHTML = slots
    .map(
      (s) => `
      <div class="time-slot-label">
        <span class="sec-num">${esc(s.section)}</span>
        <span class="sec-time">${esc(s.startTime || "")}</span>
      </div>
    `
    )
    .join("");

  const slotHeight = getSlotHeightPx();
  const minSection = Number(slots[0]?.section || 1);
  const totalHeight = slots.length * slotHeight;
  const canvas = $("daysCanvas");
  canvas.style.height = `${totalHeight}px`;

  const bgColsHtml = days
    .map((d) => {
      const isToday = d.iso === today.iso;
      const cells = slots.map(() => `<div class="grid-bg-cell"></div>`).join("");
      return `<div class="grid-bg-col ${isToday ? "is-today-col" : ""}">${cells}</div>`;
    })
    .join("");

  state.renderedItemsByUid.clear();
  const allBlocksHtml = [];

  for (let dayIdx = 0; dayIdx < dayCount; dayIdx++) {
    const dow = dayIdx + 1;
    const dayActive = resolved.active.filter((x) => x.dayOfWeek === dow);
    const dayGhosts = state.prefs.showCancelledGhosts
      ? resolved.ghosts.filter((g) => g.dayOfWeek === dow && !dayActive.some((a) => sectionsOverlap(a, g)))
      : [];
    const dayNonWeek = state.prefs.showNonCurrentWeek
      ? resolved.nonWeek.filter(
          (n) =>
            n.dayOfWeek === dow &&
            !dayActive.some((a) => sectionsOverlap(a, n)) &&
            !dayGhosts.some((g) => sectionsOverlap(g, n))
        )
      : [];

    const packedActive = layoutDayBlocks(dayActive);
    const colWidthPct = 100 / dayCount;
    const baseLeftPct = dayIdx * colWidthPct;

    const emitCard = (item, subCol = 0, subCols = 1) => {
      state.renderedItemsByUid.set(item.uid, item);
      const top = (item.startSection - minSection) * slotHeight + 2;
      const span = Math.max(1, item.endSection - item.startSection + 1);
      const height = span * slotHeight - 4;
      const wPct = colWidthPct / subCols;
      const lPct = baseLeftPct + subCol * wPct;
      const bgStyle =
        item.kind === "CANCELLED" || item.kind === "MOVED_AWAY" || item.kind === "NON_WEEK"
          ? ""
          : `background: linear-gradient(155deg, ${esc(item.colorHex)}EE, ${esc(item.colorHex)}CC);`;

      allBlocksHtml.push(`
        <button
          type="button"
          class="course-block kind-${esc(item.kind)}"
          data-uid="${esc(item.uid)}"
          style="top:${top}px;height:${height}px;left:calc(${lPct}% + 2px);width:calc(${wPct}% - 4px);${bgStyle}"
          aria-label="${esc(item.name)} ${esc(item.location)}"
        >
          <div class="course-block-top">
            ${item.badge ? `<span class="course-badge">${esc(item.badge)}</span>` : ""}
            <span class="course-name">${esc(item.name)}</span>
          </div>
          ${item.location ? `<span class="course-loc">@${esc(item.location)}</span>` : ""}
        </button>
      `);
    };

    packedActive.forEach((p) => emitCard(p.item, p.col, p.cols));
    dayGhosts.forEach((g) => emitCard(g, 0, 1));
    dayNonWeek.forEach((n) => emitCard(n, 0, 1));
  }

  let nowLineHtml = "";
  const todayIdx = days.findIndex((d) => d.iso === today.iso);
  if (todayIdx !== -1) {
    const nowMin = today.hour * 60 + today.minute;
    const lineY = computeNowLineOffset(slots, nowMin, slotHeight);
    if (lineY != null) {
      const colWidthPct = 100 / dayCount;
      nowLineHtml = `<div class="now-line" style="top:${lineY}px;left:${todayIdx * colWidthPct}%;width:${colWidthPct}%;"></div>`;
    }
  }

  canvas.innerHTML = `<div class="grid-bg-cells">${bgColsHtml}</div>${allBlocksHtml.join("")}${nowLineHtml}`;
}

function computeNowLineOffset(slots, nowMin, slotHeight) {
  if (!slots.length) return null;
  const parsed = slots.map((s) => ({
    start: parseMinutes(s.startTime),
    end: parseMinutes(s.endTime),
  }));
  const firstStart = parsed[0].start;
  const lastEnd = parsed[parsed.length - 1].end;
  if (firstStart == null || lastEnd == null || nowMin < firstStart - 15 || nowMin > lastEnd + 15) {
    return null;
  }

  for (let i = 0; i < parsed.length; i++) {
    const { start, end } = parsed[i];
    if (start == null || end == null) continue;
    if (nowMin >= start && nowMin <= end) {
      const frac = (nowMin - start) / Math.max(1, end - start);
      return (i + frac) * slotHeight;
    }
    if (i < parsed.length - 1 && parsed[i + 1].start != null && nowMin > end && nowMin < parsed[i + 1].start) {
      return (i + 1) * slotHeight;
    }
  }
  return nowMin < firstStart ? 0 : parsed.length * slotHeight;
}

// ============================================================================
// Today Schedule View
// ============================================================================

function renderTodayView() {
  const sem = getSemester();
  const slots = getTimeSlots();
  const today = getTodayLocalParts();
  const nowMin = today.hour * 60 + today.minute;
  const rawWeek = calculateRawWeek(sem, today.epochDay);
  const inTerm = rawWeek >= 1 && rawWeek <= Number(sem.totalWeeks || 20);

  let todayActive = [];
  let todayGhosts = [];
  if (inTerm) {
    const res = resolveWeekSchedule(rawWeek, state.snapshot?.courses || [], state.snapshot?.overrides || [], slots, sem);
    todayActive = res.active.filter((x) => x.dayOfWeek === today.dayOfWeek);
    todayGhosts = res.ghosts.filter((x) => x.dayOfWeek === today.dayOfWeek);
  }

  const tomorrowEpoch = today.epochDay + 1;
  const tomorrowDow = (today.dayOfWeek % 7) + 1;
  const tomorrowRawWeek = calculateRawWeek(sem, tomorrowEpoch);
  let tomorrowActive = [];
  let tomorrowGhosts = [];
  if (tomorrowRawWeek >= 1 && tomorrowRawWeek <= Number(sem.totalWeeks || 20)) {
    const resTom = resolveWeekSchedule(
      tomorrowRawWeek,
      state.snapshot?.courses || [],
      state.snapshot?.overrides || [],
      slots,
      sem
    );
    tomorrowActive = resTom.active.filter((x) => x.dayOfWeek === tomorrowDow);
    tomorrowGhosts = resTom.ghosts.filter((x) => x.dayOfWeek === tomorrowDow);
  }

  const hero = $("todayHeroCard");
  if (!inTerm) {
    hero.innerHTML = `
      <div class="hero-eyebrow">${esc(sem.name)}</div>
      <h2 class="hero-title">${rawWeek < 1 ? "新学期尚未开始" : "本学期已结课"}</h2>
      <p class="hero-sub">开学日期：${esc(sem.startDate)} · 共 ${esc(sem.totalWeeks)} 周</p>
    `;
  } else {
    const status = computeTodayStatus(todayActive, nowMin);
    if (status.state === "ongoing") {
      hero.innerHTML = `
        <div class="hero-eyebrow is-coral">● 正在上课 · 剩余 ${esc(formatDuration(status.remainingMin))}</div>
        <h2 class="hero-title">${esc(status.item.name)}</h2>
        <p class="hero-sub">${esc(status.item.startTime)}-${esc(status.item.endTime)}${status.item.location ? ` · ${esc(status.item.location)}` : ""}${status.item.teacher ? ` · ${esc(status.item.teacher)}` : ""}</p>
        <div class="progress-track"><div class="progress-fill" style="width:${status.progress}%"></div></div>
      `;
    } else if (status.state === "upcoming") {
      hero.innerHTML = `
        <div class="hero-eyebrow">下一节课 · ${esc(formatDuration(status.startsInMin))}后开始</div>
        <h2 class="hero-title">${esc(status.item.name)}</h2>
        <p class="hero-sub">${esc(status.item.startTime)}-${esc(status.item.endTime)} · 第${status.item.startSection}-${status.item.endSection}节${status.item.location ? ` · ${esc(status.item.location)}` : ""}</p>
      `;
    } else {
      hero.innerHTML = `
        <div class="hero-eyebrow">第 ${rawWeek} 周 · ${esc(dayLabel(today.dayOfWeek))}</div>
        <h2 class="hero-title">${esc(status.title)}</h2>
        <p class="hero-sub">${esc(status.subtitle)}</p>
      `;
    }
  }

  const todayOvItems = [
    ...todayActive.filter((x) => x.kind !== "REGULAR"),
    ...todayGhosts,
  ];
  const strip = $("todayOverridesStrip");
  if (todayOvItems.length > 0) {
    strip.innerHTML = `
      <div class="override-banner-left">
        <span class="override-dot"></span>
        <span class="override-banner-text">今日有 ${todayOvItems.length} 条调停课 / 临时变动</span>
      </div>
      <span class="override-banner-cta">全部变动 ›</span>
    `;
    strip.classList.remove("hidden");
  } else {
    strip.classList.add("hidden");
  }

  $("todayCountBadge").textContent = `${todayActive.length} 节`;
  $("tomorrowCountBadge").textContent = `${tomorrowActive.length} 节`;

  const renderDayCardList = (activeList, ghostList, containerId, emptyMsg) => {
    const container = $(containerId);
    const combined = [...activeList, ...ghostList].sort((a, b) => a.startSection - b.startSection);
    if (!combined.length) {
      container.innerHTML = `<div class="empty-state glass-surface">${esc(emptyMsg)}</div>`;
      return;
    }
    container.innerHTML = combined
      .map((item) => {
        state.renderedItemsByUid.set(item.uid, item);
        const isGhost = item.kind === "CANCELLED" || item.kind === "MOVED_AWAY";
        const tagClass = item.kind === "EXTRA" ? "tag-teal" : "tag-coral";
        const metaParts = [];
        if (item.location) metaParts.push(item.location);
        if (item.teacher) metaParts.push(item.teacher);
        return `
          <button type="button" class="today-item glass-surface ${isGhost ? "is-ghost" : ""}" data-uid="${esc(item.uid)}">
            <span class="today-accent-bar" style="background:${esc(isGhost ? "#FF7868" : item.colorHex)};"></span>
            <div class="today-time-col">
              <span class="today-time-start">${esc(item.startTime || `第${item.startSection}节`)}</span>
              <span class="today-time-end">${esc(item.endTime || "")}</span>
              <span class="today-time-sec">${item.startSection}-${item.endSection}节</span>
            </div>
            <div class="today-body">
              <div class="today-title-row">
                <span class="today-name">${esc(item.name)}</span>
                ${item.badge ? `<span class="tag ${tagClass}">${esc(item.badge)}</span>` : ""}
              </div>
              <div class="today-meta">${esc(metaParts.join(" · ") || "未填写教室与教师")}</div>
              ${item.overrideReason ? `<div class="today-reason">变动说明：${esc(item.overrideReason)}</div>` : ""}
            </div>
          </button>
        `;
      })
      .join("");
  };

  renderDayCardList(todayActive, todayGhosts, "todayList", "今日没有安排课程，好好休息或自由安排吧");
  renderDayCardList(tomorrowActive, tomorrowGhosts, "tomorrowList", "明日无课");
}

// ============================================================================
// Course Detail Bottom Sheet
// ============================================================================

function openCourseDetail(item) {
  if (!item) return;
  const allOverrides = state.snapshot?.overrides || [];
  const relatedOverrides = item.courseId != null
    ? allOverrides.filter((o) => Number(o.courseId) === Number(item.courseId))
    : item.override
      ? [item.override]
      : [];

  const courseById = new Map((state.snapshot?.courses || []).map((c) => [Number(c.id), c]));

  let overrideCallout = "";
  if (item.override) {
    const info = formatOverrideSummary(item.override, courseById);
    overrideCallout = `
      <div class="detail-override-box">
        <div class="detail-label">${esc(info.typeLabel)}变动详情</div>
        <div class="detail-value">${esc(info.detail)}</div>
        ${info.reason ? `<div class="today-reason" style="margin-top:6px;">原因：${esc(info.reason)}</div>` : ""}
      </div>
    `;
  }

  let relatedHtml = "";
  if (relatedOverrides.length > 0 && !item.override) {
    const rows = relatedOverrides
      .map((o) => {
        const info = formatOverrideSummary(o, courseById);
        return `
          <div class="override-list-item">
            <div class="override-list-head">
              <span class="tag ${info.tone === "coral" ? "tag-coral" : "tag-teal"}">${esc(info.typeLabel)}</span>
            </div>
            <div class="override-list-detail">${esc(info.detail)}</div>
            ${info.reason ? `<div class="override-list-reason">${esc(info.reason)}</div>` : ""}
          </div>
        `;
      })
      .join("");
    relatedHtml = `
      <div class="detail-cell full">
        <div class="detail-label">该课程关联的调停课记录（${relatedOverrides.length}）</div>
        <div class="card-stack" style="margin-top:8px;">${rows}</div>
      </div>
    `;
  }

  const timeRange =
    item.startTime && item.endTime ? `${item.startTime} - ${item.endTime}` : "未配置作息时间";
  const secRange =
    item.startSection === item.endSection
      ? `第 ${item.startSection} 节`
      : `第 ${item.startSection} - ${item.endSection} 节`;

  $("courseDetailContent").innerHTML = `
    <div class="detail-head">
      <span class="detail-color-dot" style="background:${esc(item.colorHex || "#4A777D")};"></span>
      <div class="detail-title-wrap">
        <h3 class="detail-title" id="detailTitle">${esc(item.name)}</h3>
        <div class="detail-badges">
          ${item.badge ? `<span class="tag tag-coral">${esc(item.badge)}</span>` : `<span class="tag tag-teal">常规课程</span>`}
          ${item.date ? `<span class="tag tag-teal">${esc(item.date)} ${esc(item.dayLabel)}</span>` : `<span class="tag tag-teal">${esc(item.dayLabel)}</span>`}
        </div>
      </div>
      <button type="button" class="pill-btn" id="closeDetailBtn">关闭</button>
    </div>

    ${overrideCallout}

    <div class="detail-grid">
      <div class="detail-cell">
        <div class="detail-label">上课节次</div>
        <div class="detail-value">${esc(secRange)}</div>
      </div>
      <div class="detail-cell">
        <div class="detail-label">起止时间</div>
        <div class="detail-value">${esc(timeRange)}</div>
      </div>
      <div class="detail-cell">
        <div class="detail-label">教室地点</div>
        <div class="detail-value">${esc(item.location || "未填写")}</div>
      </div>
      <div class="detail-cell">
        <div class="detail-label">授课教师</div>
        <div class="detail-value">${esc(item.teacher || "未填写")}</div>
      </div>
      <div class="detail-cell full">
        <div class="detail-label">上课周次</div>
        <div class="detail-value">${esc(item.weekRule || `第 ${state.selectedWeek} 周`)}</div>
      </div>
      ${
        item.note
          ? `<div class="detail-cell full">
               <div class="detail-label">课程备注</div>
               <div class="detail-value">${esc(item.note)}</div>
             </div>`
          : ""
      }
      ${relatedHtml}
    </div>
  `;

  $("courseSheetBackdrop").classList.remove("hidden");
  $("closeDetailBtn").addEventListener("click", closeCourseDetail);
}

function closeCourseDetail() {
  $("courseSheetBackdrop").classList.add("hidden");
}

// ============================================================================
// Week Picker & All Overrides Sheets
// ============================================================================

function openWeekPicker() {
  const sem = getSemester();
  const total = Math.max(1, Number(sem.totalWeeks || 20));
  const curWeek = getCurrentWeekClamped();
  const grid = $("weekPickerGrid");

  grid.innerHTML = Array.from({ length: total }, (_, idx) => {
    const w = idx + 1;
    const cls = [
      "week-chip",
      w === state.selectedWeek ? "is-selected" : "",
      w === curWeek ? "is-current" : "",
    ]
      .filter(Boolean)
      .join(" ");
    return `<button type="button" class="${cls}" data-pick-week="${w}">第 ${w} 周</button>`;
  }).join("");

  $("weekPickerBackdrop").classList.remove("hidden");
}

function closeWeekPicker() {
  $("weekPickerBackdrop").classList.add("hidden");
}

function openOverridesSheet() {
  const overrides = state.snapshot?.overrides || [];
  const courseById = new Map((state.snapshot?.courses || []).map((c) => [Number(c.id), c]));
  const listEl = $("overridesModalList");

  if (!overrides.length) {
    listEl.innerHTML = `<div class="empty-state glass-surface">本学期暂无调课、停课或临时加课记录</div>`;
  } else {
    listEl.innerHTML = overrides
      .map((ov) => {
        const info = formatOverrideSummary(ov, courseById);
        return `
          <div class="override-list-item">
            <div class="override-list-head">
              <span class="override-list-title">${esc(info.title)}</span>
              <span class="tag ${info.tone === "coral" ? "tag-coral" : "tag-teal"}">${esc(info.typeLabel)}</span>
            </div>
            <div class="override-list-detail">${esc(info.detail)}</div>
            ${info.reason ? `<div class="override-list-reason">原因：${esc(info.reason)}</div>` : ""}
          </div>
        `;
      })
      .join("");
  }

  $("overridesBackdrop").classList.remove("hidden");
}

function closeOverridesSheet() {
  $("overridesBackdrop").classList.add("hidden");
}

// ============================================================================
// Settings View & Connection Modal
// ============================================================================

function renderSettingsView() {
  const cfg = state.config;
  const snap = state.snapshot;
  const badge = $("connStatusBadge");
  const statusText = $("connStatusText");
  const kv = $("connMetaList");

  if (!cfg) {
    badge.textContent = "未连接";
    badge.className = "status-pill";
    statusText.textContent = "尚未配置 Cloudflare Worker";
    kv.innerHTML = "";
  } else if (cfg.mode === "demo") {
    badge.textContent = "预览模式";
    badge.className = "status-pill is-demo";
    statusText.textContent = "当前正在浏览本地示例课表，未连接真实 Worker";
    kv.innerHTML = `
      <div class="kv-row"><span class="kv-key">课程数量</span><span class="kv-val">${snap?.courses?.length || 0} 门</span></div>
      <div class="kv-row"><span class="kv-key">调停课记录</span><span class="kv-val">${snap?.overrides?.length || 0} 条</span></div>
    `;
  } else {
    badge.textContent = "已连接";
    badge.className = "status-pill is-live";
    statusText.textContent = cfg.workerUrl;
    const syncedStr = snap?.syncedAt ? new Date(snap.syncedAt).toLocaleString("zh-CN") : "尚未同步";
    kv.innerHTML = `
      <div class="kv-row"><span class="kv-key">客户端身份</span><span class="kv-val">${esc(cfg.clientName || "已认证")}</span></div>
      <div class="kv-row"><span class="kv-key">权限级别</span><span class="kv-val">${esc(cfg.permission || "-")}</span></div>
      <div class="kv-row"><span class="kv-key">当前学期</span><span class="kv-val">${esc(snap?.overview?.activeSemester?.name || "-")}</span></div>
      <div class="kv-row"><span class="kv-key">云端版本</span><span class="kv-val">rev.${esc(snap?.overview?.cloudRevision ?? 0)}</span></div>
      <div class="kv-row"><span class="kv-key">最近同步</span><span class="kv-val">${esc(syncedStr)}</span></div>
    `;
  }

  const ovCount = snap?.overrides?.length || 0;
  $("overridesSummaryText").textContent =
    ovCount > 0 ? `当前学期共有 ${ovCount} 条调课 / 停课 / 临时加课记录` : "当前学期暂无变动记录";

  document.querySelectorAll("#themeSegmented button").forEach((btn) => {
    btn.classList.toggle("active", btn.dataset.themeOpt === state.prefs.theme);
  });
  $("prefWeekend").checked = Boolean(state.prefs.showWeekend);
  $("prefCancelled").checked = Boolean(state.prefs.showCancelledGhosts);
  $("prefNonWeek").checked = Boolean(state.prefs.showNonCurrentWeek);
}

function openSetupModal(allowCancel = false) {
  $("setupError").classList.add("hidden");
  $("setupCancelBtn").classList.toggle("hidden", !allowCancel);
  $("inputWorkerUrl").value = state.config?.mode === "live" ? state.config.workerUrl : "";
  $("inputToken").value = state.config?.mode === "live" ? state.config.token : "";
  $("inputToken").type = "password";
  $("toggleTokenVis").textContent = "显示";
  $("setupBackdrop").classList.remove("hidden");
}

function closeSetupModal() {
  $("setupBackdrop").classList.add("hidden");
}

// ============================================================================
// Sync & Lifecycle
// ============================================================================

async function runSync(silent = false) {
  if (!state.config || state.isSyncing) return;
  state.isSyncing = true;
  $("refreshBtn").classList.add("spinning");
  try {
    const snap = await syncTimetable(state.config);
    state.snapshot = snap;
    const totalWeeks = Number(snap.overview?.activeSemester?.totalWeeks || 20);
    state.selectedWeek = clamp(state.selectedWeek, 1, Math.max(1, totalWeeks));
    renderAll();
    if (!silent) {
      showToast(state.config.mode === "demo" ? "已刷新示例课表" : `同步成功 · rev.${snap.overview?.cloudRevision ?? 0}`);
    }
  } catch (err) {
    if (!silent) {
      showToast(`同步失败：${err.message || "网络异常"}`, 3600);
    }
  } finally {
    state.isSyncing = false;
    $("refreshBtn").classList.remove("spinning");
  }
}

function renderAll() {
  renderHeader();
  renderWeekView();
  renderTodayView();
  renderSettingsView();
}

function changeWeek(delta) {
  const total = Math.max(1, Number(getSemester().totalWeeks || 20));
  const next = clamp(state.selectedWeek + delta, 1, total);
  if (next === state.selectedWeek) return;
  state.selectedWeek = next;
  renderHeader();
  renderWeekView();
}

// ============================================================================
// Event Bindings & Initialization
// ============================================================================

function bindEvents() {
  $("bottomNav").addEventListener("click", (e) => {
    const btn = e.target.closest(".nav-item");
    if (!btn) return;
    switchTab(btn.dataset.tab);
  });

  $("weekTitleBtn").addEventListener("click", () => {
    if (state.activeTab === "week") openWeekPicker();
  });
  $("prevWeekBtn").addEventListener("click", () => changeWeek(-1));
  $("nextWeekBtn").addEventListener("click", () => changeWeek(1));
  $("backTodayBtn").addEventListener("click", () => {
    state.selectedWeek = getCurrentWeekClamped();
    renderHeader();
    renderWeekView();
  });
  $("refreshBtn").addEventListener("click", () => {
    if (!state.config) {
      openSetupModal(false);
    } else {
      runSync(false);
    }
  });

  $("daysCanvas").addEventListener("click", (e) => {
    const card = e.target.closest(".course-block");
    if (!card) return;
    openCourseDetail(state.renderedItemsByUid.get(card.dataset.uid));
  });
  ["todayList", "tomorrowList"].forEach((id) => {
    $(id).addEventListener("click", (e) => {
      const card = e.target.closest(".today-item");
      if (!card) return;
      openCourseDetail(state.renderedItemsByUid.get(card.dataset.uid));
    });
  });

  let touchStartX = 0;
  let touchStartY = 0;
  const gridCard = $("weekGridCard");
  gridCard.addEventListener(
    "touchstart",
    (e) => {
      if (e.touches.length !== 1) return;
      touchStartX = e.touches[0].clientX;
      touchStartY = e.touches[0].clientY;
    },
    { passive: true }
  );
  gridCard.addEventListener(
    "touchend",
    (e) => {
      if (!e.changedTouches.length) return;
      const dx = e.changedTouches[0].clientX - touchStartX;
      const dy = e.changedTouches[0].clientY - touchStartY;
      if (Math.abs(dx) > 56 && Math.abs(dx) > Math.abs(dy) * 1.4) {
        changeWeek(dx < 0 ? 1 : -1);
      }
    },
    { passive: true }
  );

  $("weekOverrideBar").addEventListener("click", openOverridesSheet);
  $("todayOverridesStrip").addEventListener("click", openOverridesSheet);
  $("openOverridesBtn").addEventListener("click", openOverridesSheet);
  $("closeOverridesBtn").addEventListener("click", closeOverridesSheet);

  $("weekPickerGrid").addEventListener("click", (e) => {
    const chip = e.target.closest("[data-pick-week]");
    if (!chip) return;
    state.selectedWeek = Number(chip.dataset.pickWeek);
    closeWeekPicker();
    renderHeader();
    renderWeekView();
  });
  $("pickerCurrentWeekBtn").addEventListener("click", () => {
    state.selectedWeek = getCurrentWeekClamped();
    closeWeekPicker();
    renderHeader();
    renderWeekView();
  });

  $("courseSheetBackdrop").addEventListener("click", (e) => {
    if (e.target === $("courseSheetBackdrop")) closeCourseDetail();
  });
  $("weekPickerBackdrop").addEventListener("click", (e) => {
    if (e.target === $("weekPickerBackdrop")) closeWeekPicker();
  });
  $("overridesBackdrop").addEventListener("click", (e) => {
    if (e.target === $("overridesBackdrop")) closeOverridesSheet();
  });

  $("editConnBtn").addEventListener("click", () => openSetupModal(true));
  $("settingsSyncBtn").addEventListener("click", () => runSync(false));

  $("themeSegmented").addEventListener("click", (e) => {
    const btn = e.target.closest("[data-theme-opt]");
    if (!btn) return;
    state.prefs.theme = btn.dataset.themeOpt;
    savePrefs(state.prefs);
    applyTheme(state.prefs.theme);
    renderSettingsView();
  });

  $("prefWeekend").addEventListener("change", (e) => {
    state.prefs.showWeekend = e.target.checked;
    savePrefs(state.prefs);
    renderWeekView();
  });
  $("prefCancelled").addEventListener("change", (e) => {
    state.prefs.showCancelledGhosts = e.target.checked;
    savePrefs(state.prefs);
    renderWeekView();
  });
  $("prefNonWeek").addEventListener("change", (e) => {
    state.prefs.showNonCurrentWeek = e.target.checked;
    savePrefs(state.prefs);
    renderWeekView();
  });

  $("clearCacheBtn").addEventListener("click", () => {
    clearSnapshot();
    showToast("已清除本地课表缓存，正在重新同步…");
    runSync(false);
  });

  $("logoutBtn").addEventListener("click", () => {
    clearConfigAndCache();
    state.config = null;
    state.snapshot = null;
    renderAll();
    openSetupModal(false);
    showToast("已清除本地 Worker 地址与密钥");
  });

  $("toggleTokenVis").addEventListener("click", () => {
    const input = $("inputToken");
    const show = input.type === "password";
    input.type = show ? "text" : "password";
    $("toggleTokenVis").textContent = show ? "隐藏" : "显示";
  });

  $("setupCancelBtn").addEventListener("click", closeSetupModal);

  $("setupDemoBtn").addEventListener("click", async () => {
    const demoCfg = { mode: "demo", workerUrl: "", token: "", clientName: "示例预览模式", permission: "READ_ONLY" };
    saveConfig(demoCfg);
    state.config = demoCfg;
    closeSetupModal();
    await runSync(true);
    state.selectedWeek = getCurrentWeekClamped();
    renderAll();
    showToast("已进入示例课表预览模式");
  });

  $("setupForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    const errBox = $("setupError");
    const submitBtn = $("setupSubmitBtn");
    errBox.classList.add("hidden");
    submitBtn.disabled = true;
    submitBtn.textContent = "正在验证连接…";

    try {
      const result = await testConnection($("inputWorkerUrl").value, $("inputToken").value);
      const newCfg = {
        mode: "live",
        workerUrl: result.workerUrl,
        token: result.token,
        clientName: result.me.clientName || "Cloud Client",
        permission: result.me.permission || "READ_ONLY",
      };
      saveConfig(newCfg);
      state.config = newCfg;
      closeSetupModal();
      await runSync(true);
      state.selectedWeek = getCurrentWeekClamped();
      renderAll();
      showToast(`已连接：${newCfg.clientName}`);
    } catch (err) {
      errBox.textContent = err.message || "连接失败，请检查地址与密钥";
      errBox.classList.remove("hidden");
    } finally {
      submitBtn.disabled = false;
      submitBtn.textContent = "验证并连接";
    }
  });

  setInterval(() => {
    if (!state.snapshot) return;
    if (state.activeTab === "week") renderWeekView();
    if (state.activeTab === "today") renderTodayView();
  }, 60_000);
}

function registerServiceWorker() {
  if ("serviceWorker" in navigator) {
    window.addEventListener("load", () => {
      navigator.serviceWorker.register("./sw.js").catch(() => {
        // Ignore SW registration failure on insecure non-localhost origins
      });
    });
  }
}

function ensureIosPngTouchIcon() {
  const link = document.getElementById("appleTouchIcon");
  if (!link) return;
  const img = new Image();
  img.onload = () => {
    try {
      const canvas = document.createElement("canvas");
      canvas.width = 180;
      canvas.height = 180;
      const ctx = canvas.getContext("2d");
      if (!ctx) return;
      ctx.drawImage(img, 0, 0, 180, 180);
      link.href = canvas.toDataURL("image/png");
    } catch {
      // Fallback to SVG icon if canvas export is unavailable
    }
  };
  img.src = "./icons/icon-maskable.svg";
}

async function init() {
  ensureIosPngTouchIcon();
  applyTheme(state.prefs.theme);
  bindEvents();
  registerServiceWorker();

  state.config = loadConfig();
  state.snapshot = loadSnapshot();

  if (state.snapshot) {
    state.selectedWeek = getCurrentWeekClamped();
    renderAll();
  }

  if (!state.config) {
    openSetupModal(false);
    return;
  }

  await runSync(Boolean(state.snapshot));
  if (!state.snapshot) {
    state.selectedWeek = getCurrentWeekClamped();
    renderAll();
  }
}

init();
