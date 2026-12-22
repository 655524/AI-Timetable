package com.sakana.timetable.portal

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.sakana.timetable.ai.ParsedCourseDraft
import com.sakana.timetable.domain.WeekParser

data class SchoolPortalPreset(
    val name: String,
    val tag: String,
    val url: String,
    val timetablePathHint: String = "",
)

data class PortalExtractionResult(
    val ok: Boolean,
    val strategy: String,
    val semesterHint: String,
    val courses: List<ParsedCourseDraft>,
    val fallbackText: String = "",
    val errorMessage: String? = null,
)

object PortalJsExtractor {

    val PRESETS: List<SchoolPortalPreset> = listOf(
        SchoolPortalPreset(
            name = "无锡学院（新正方教务）",
            tag = "已深度适配",
            url = "https://jwgl.cwxu.edu.cn/jwglxt/kbcx/xskbcx_cxXskbcxIndex.html",
            timetablePathHint = "/jwglxt/kbcx/xskbcx_cxXskbcxIndex.html",
        ),
        SchoolPortalPreset(
            name = "自定义教务网址",
            tag = "通用适配",
            url = "",
        ),
    )

    /**
     * Multi-tier asynchronous JS extractor injected when the user taps "导入课表":
     *  1) 新正方教务 (jwglxt) same-origin authenticated JSON API (xskbcx_cxXsgrkb / xskbcx_cxXsKb)
     *  2) 新正方 DOM 表格 (#kbgrid_table_0) & 列表 (#kblist_table) across document + same-origin iframes
     *  3) 强智教务 (#kbtable / .kbcontent) & 通用高校 HTML 课表表格启发式解析
     *  4) 兜底提取网页纯文本，供 App 内置 AI 二次智能解析
     *
     * Calls `window.SakanaPortalBridge.onExtractResult(jsonString)` when finished.
     */
    const val ASYNC_EXTRACT_JS: String = """
(async function() {
  function sendResult(payload) {
    try {
      if (window.SakanaPortalBridge && window.SakanaPortalBridge.onExtractResult) {
        window.SakanaPortalBridge.onExtractResult(JSON.stringify(payload));
      }
    } catch (e) {}
  }

  function collectDocs() {
    var docs = [];
    function visit(win) {
      try {
        if (!win || !win.document) return;
        if (docs.indexOf(win.document) === -1) docs.push(win.document);
        var frames = win.frames || [];
        for (var i = 0; i < frames.length; i++) {
          visit(frames[i]);
        }
      } catch (e) {}
    }
    visit(window);
    return docs;
  }

  function cleanText(s) {
    return String(s || '').replace(/\u00a0/g, ' ').replace(/[ \t]+/g, ' ').trim();
  }

  function detectDayFromHeader(txt) {
    var s = cleanText(txt);
    if (/星期一|周一|Mon/i.test(s)) return 1;
    if (/星期二|周二|Tue/i.test(s)) return 2;
    if (/星期三|周三|Wed/i.test(s)) return 3;
    if (/星期四|周四|Thu/i.test(s)) return 4;
    if (/星期五|周五|Fri/i.test(s)) return 5;
    if (/星期六|周六|Sat/i.test(s)) return 6;
    if (/星期日|星期天|周日|周天|Sun/i.test(s)) return 7;
    return 0;
  }

  function parseSections(raw, fallbackStart) {
    var s = String(raw || '');
    var m = s.match(/(\d{1,2})\s*[-~—至到]\s*(\d{1,2})/);
    if (m) {
      var a = parseInt(m[1], 10), b = parseInt(m[2], 10);
      if (a >= 1 && a <= 16) return [a, Math.max(a, Math.min(16, b))];
    }
    var mSingle = s.match(/(\d{1,2})\s*节/);
    if (mSingle) {
      var n = parseInt(mSingle[1], 10);
      if (n >= 1 && n <= 16) return [n, n];
    }
    var f = Math.max(1, Math.min(14, fallbackStart || 1));
    return [f, f];
  }

  // ---------------------------------------------------------------------------
  // TIER 1: 新正方教务系统 (ZFSoft / jwglxt) Direct Authenticated JSON API
  // ---------------------------------------------------------------------------
  async function tryZfSoftApi(docs) {
    var origin = window.location.origin || '';
    var href = window.location.href || '';
    var prefixMatch = href.match(/(https?:\/\/[^/]+(?:\/[^/]+)?\/jwglxt)/i);
    var jwBase = prefixMatch ? prefixMatch[1] : (origin + '/jwglxt');

    var xnm = '', xqm = '', semText = '';
    for (var i = 0; i < docs.length; i++) {
      var d = docs[i];
      var xnmEl = d.querySelector('#xnm, select[name="xnm"]');
      var xqmEl = d.querySelector('#xqm, select[name="xqm"]');
      if (xnmEl && xnmEl.value) {
        xnm = xnmEl.value;
        var optY = xnmEl.options && xnmEl.selectedIndex >= 0 ? xnmEl.options[xnmEl.selectedIndex].text : xnm;
        semText = cleanText(optY);
      }
      if (xqmEl && xqmEl.value) {
        xqm = xqmEl.value;
        var optT = xqmEl.options && xqmEl.selectedIndex >= 0 ? xqmEl.options[xqmEl.selectedIndex].text : '';
        if (optT) semText = (semText ? semText + ' 第' + cleanText(optT).replace(/第|学期/g, '') + '学期' : cleanText(optT));
      }
      if (xnm && xqm) break;
    }

    if (!xnm || !xqm) {
      if (!/jwglxt|xskbcx/i.test(href)) return null;
      var now = new Date();
      var y = now.getMonth() >= 7 ? now.getFullYear() : now.getFullYear() - 1;
      xnm = String(y);
      xqm = now.getMonth() >= 7 || now.getMonth() === 0 ? '3' : '12';
    }

    var endpoints = [
      jwBase + '/kbcx/xskbcx_cxXsgrkb.html?gnmkdm=N2151',
      jwBase + '/kbcx/xskbcx_cxXsKb.html?gnmkdm=N2151',
      jwBase + '/kbcx/xskbcx_cxXsgrkb.html',
      jwBase + '/kbcx/xskbcx_cxXsKb.html'
    ];

    for (var eIdx = 0; eIdx < endpoints.length; eIdx++) {
      try {
        var resp = await fetch(endpoints[eIdx], {
          method: 'POST',
          credentials: 'include',
          headers: {
            'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8',
            'X-Requested-With': 'XMLHttpRequest'
          },
          body: 'xnm=' + encodeURIComponent(xnm) + '&xqm=' + encodeURIComponent(xqm) + '&kzlx=ck&xsdm='
        });
        if (!resp.ok) continue;
        var text = await resp.text();
        if (!text || text.trim()[0] !== '{') continue;
        var data = JSON.parse(text);
        var list = data.kbList || data.items || [];
        if (Array.isArray(list) && list.length > 0) {
          var courses = [];
          for (var k = 0; k < list.length; k++) {
            var item = list[k];
            var name = cleanText(item.kcmc || item.courseName || '');
            if (!name) continue;
            var dow = parseInt(item.xqj || item.dayOfWeek || '1', 10) || 1;
            var secs = parseSections(item.jcs || item.jcor || '', 1);
            var weekRule = cleanText(item.zcd || item.weeks || '1-16周');
            var room = cleanText(item.cdmc || item.xqmc_cdmc || item.location || '');
            var teacher = cleanText(item.xm || item.teacher || '');
            var noteParts = [];
            if (item.kcxz) noteParts.push(cleanText(item.kcxz));
            if (item.xkbz) noteParts.push(cleanText(item.xkbz));
            if (item.xf) noteParts.push(cleanText(item.xf) + '学分');
            courses.push({
              name: name,
              teacher: teacher,
              location: room,
              dayOfWeek: dow,
              startSection: secs[0],
              endSection: secs[1],
              weekRule: weekRule,
              note: noteParts.join(' · ')
            });
          }
          if (courses.length > 0) {
            var xsxx = data.xsxx || {};
            var detectedSem = semText || cleanText((xsxx.XNMC || '') + (xsxx.XQMMC ? ' 第' + xsxx.XQMMC + '学期' : ''));
            return { ok: true, strategy: 'ZFSOFT_API', semesterHint: detectedSem, courses: courses };
          }
        }
      } catch (err) {}
    }
    return null;
  }

  // ---------------------------------------------------------------------------
  // TIER 2: 新正方教务 DOM 表格 (#kbgrid_table_0) & 列表 (#kblist_table)
  // ---------------------------------------------------------------------------
  function tryZfSoftDom(docs) {
    for (var i = 0; i < docs.length; i++) {
      var d = docs[i];
      var courses = [];
      var semHint = '';
      var h6 = d.querySelector('.timetable_title h6, #ylkbTable h6');
      if (h6) semHint = cleanText(h6.textContent);

      // 2a) Grid table (#kbgrid_table_0 or td.td_wrap[id*="-"])
      var cells = d.querySelectorAll('#kbgrid_table_0 td[id*="-"], td.td_wrap[id*="-"]');
      for (var c = 0; c < cells.length; c++) {
        var td = cells[c];
        var idMatch = String(td.id || '').match(/^(\d)-(\d{1,2})$/);
        if (!idMatch) continue;
        var dow = parseInt(idMatch[1], 10);
        var fallbackSec = parseInt(idMatch[2], 10);
        if (dow < 1 || dow > 7) continue;

        var blocks = td.querySelectorAll('.timetable_con');
        if (blocks.length === 0 && cleanText(td.innerText).length > 3) {
          blocks = [td];
        }
        for (var b = 0; b < blocks.length; b++) {
          var blk = blocks[b];
          var titleEl = blk.querySelector('.title, span.title, u');
          var lines = String(blk.innerText || '').split(/\n+/).map(cleanText).filter(Boolean);
          if (lines.length === 0) continue;

          var name = titleEl ? cleanText(titleEl.textContent) : lines[0];
          name = name.replace(/[▲■●△○★☆]+$/g, '').trim();
          if (!name) continue;

          var weekRule = '1-16周';
          var secs = [fallbackSec, fallbackSec + 1];
          var room = '';
          var teacher = '';

          // Try semantic title attributes first (ZFSoft puts title="节/周", title="上课地点", title="教师")
          var pTags = blk.querySelectorAll('p');
          for (var pIdx = 0; pIdx < pTags.length; pIdx++) {
            var pEl = pTags[pIdx];
            var pTxt = cleanText(pEl.textContent);
            var tipEl = pEl.querySelector('[title]');
            var tip = tipEl ? String(tipEl.getAttribute('title') || '') : '';
            if (/周|节/.test(tip) || /\(\d+-\d+节\)|周/.test(pTxt)) {
              var secM = pTxt.match(/\((\d{1,2}\s*-\s*\d{1,2})节?\)/);
              if (secM) secs = parseSections(secM[1], fallbackSec);
              var wk = pTxt.replace(/\([^)]*节\)/g, '').trim();
              if (/\d/.test(wk)) weekRule = wk;
            } else if (/地点|教室/.test(tip)) {
              room = pTxt;
            } else if (/教师|老师/.test(tip)) {
              teacher = pTxt;
            }
          }

          // Fallback heuristic from lines if semantic titles were absent
          if (!room || !teacher) {
            for (var li = 1; li < lines.length; li++) {
              var ln = lines[li];
              if (/\(\d+-\d+节\)|\d+-\d+周/.test(ln)) {
                var sm = ln.match(/\((\d{1,2}\s*-\s*\d{1,2})节?\)/);
                if (sm) secs = parseSections(sm[1], fallbackSec);
                var w2 = ln.replace(/\([^)]*节\)/g, '').trim();
                if (/\d/.test(w2)) weekRule = w2;
              } else if (!room && /(楼|中心|教室|实验|机房|馆|室|\d{3})/.test(ln)) {
                room = ln.replace(/^.*?校区\s*/, '').trim();
              } else if (!teacher && ln.length >= 2 && ln.length <= 14 && !/教学班|学分|考查|考试|人数/.test(ln)) {
                teacher = ln;
              }
            }
          }

          courses.push({
            name: name,
            teacher: teacher,
            location: room,
            dayOfWeek: dow,
            startSection: secs[0],
            endSection: secs[1],
            weekRule: weekRule,
            note: ''
          });
        }
      }
      if (courses.length > 0) {
        return { ok: true, strategy: 'ZFSOFT_DOM_GRID', semesterHint: semHint, courses: courses };
      }

      // 2b) List table (#kblist_table)
      var listTable = d.querySelector('#kblist_table');
      if (listTable) {
        var curDay = 1;
        var rows = listTable.querySelectorAll('tbody tr, tr');
        for (var r = 0; r < rows.length; r++) {
          var tr = rows[r];
          var dayHeader = tr.querySelector('span[id^="xq_"], td[rowspan]');
          if (dayHeader) {
            var dd = detectDayFromHeader(dayHeader.textContent);
            if (dd > 0) curDay = dd;
          }
          var con = tr.querySelector('.timetable_con');
          if (!con) continue;
          var tEl = con.querySelector('.title');
          var cname = cleanText(tEl ? tEl.textContent : '').replace(/[▲■●△○★☆]+$/g, '').trim();
          if (!cname) continue;
          var secCell = tr.querySelector('td span[id^="jc_"]');
          var secs2 = parseSections(secCell ? secCell.textContent : con.innerText, 1);
          var allLines = String(con.innerText || '').split(/\n+/).map(cleanText).filter(Boolean);
          var wkRule = '1-16周', loc = '', tea = '';
          for (var al = 0; al < allLines.length; al++) {
            var line = allLines[al];
            if (/周/.test(line) && /\d/.test(line)) wkRule = line.replace(/^周数[:：]?/, '').trim();
            else if (/地点|教室/.test(line)) loc = line.replace(/^.*?(?:地点|教室)[:：]?/, '').trim();
            else if (/教师/.test(line)) tea = line.replace(/^.*?教师[:：]?/, '').trim();
          }
          courses.push({
            name: cname,
            teacher: tea,
            location: loc,
            dayOfWeek: curDay,
            startSection: secs2[0],
            endSection: secs2[1],
            weekRule: wkRule,
            note: ''
          });
        }
        if (courses.length > 0) {
          return { ok: true, strategy: 'ZFSOFT_DOM_LIST', semesterHint: semHint, courses: courses };
        }
      }
    }
    return null;
  }

  // ---------------------------------------------------------------------------
  // TIER 3: 强智 / URP / 通用高校 HTML 表格启发式解析
  // ---------------------------------------------------------------------------
  function tryGenericTables(docs) {
    for (var di = 0; di < docs.length; di++) {
      var tables = docs[di].querySelectorAll('table');
      for (var ti = 0; ti < tables.length; ti++) {
        var table = tables[ti];
        var rows = table.querySelectorAll('tr');
        if (rows.length < 4) continue;

        // Detect weekday header row & column mapping
        var dayColMap = {};
        var headerRowIdx = -1;
        for (var ri = 0; ri < Math.min(3, rows.length); ri++) {
          var ths = rows[ri].querySelectorAll('th, td');
          var map = {};
          var foundDays = 0;
          for (var ci = 0; ci < ths.length; ci++) {
            var dNum = detectDayFromHeader(ths[ci].textContent);
            if (dNum > 0) {
              map[ci] = dNum;
              foundDays++;
            }
          }
          if (foundDays >= 5) {
            dayColMap = map;
            headerRowIdx = ri;
            break;
          }
        }
        if (headerRowIdx < 0) continue;

        var courses = [];
        var secCursor = 1;
        for (var r = headerRowIdx + 1; r < rows.length; r++) {
          var tds = rows[r].querySelectorAll('td, th');
          if (tds.length < 5) continue;
          var firstTxt = cleanText(tds[0].textContent) + ' ' + cleanText(tds[1] ? tds[1].textContent : '');
          var rowSecMatch = firstTxt.match(/(\d{1,2})\s*[-~至]?\s*(\d{1,2})?/);
          var rowStart = rowSecMatch ? parseInt(rowSecMatch[1], 10) : secCursor;
          var rowEnd = rowSecMatch && rowSecMatch[2] ? parseInt(rowSecMatch[2], 10) : rowStart;
          if (rowStart < 1 || rowStart > 16) rowStart = secCursor;

          // Align columns from right when leading time-period cell uses rowspan
          var headerCols = rows[headerRowIdx].querySelectorAll('th, td').length;
          var colShift = headerCols - tds.length;

          for (var c = 0; c < tds.length; c++) {
            var mappedCol = c + Math.max(0, colShift);
            var dow = dayColMap[mappedCol];
            if (!dow) continue;
            var cell = tds[c];
            var kbDivs = cell.querySelectorAll('.kbcontent, .timetable_con');
            var rawBlocks = [];
            if (kbDivs.length > 0) {
              for (var k = 0; k < kbDivs.length; k++) rawBlocks.push(cleanText(kbDivs[k].innerText));
            } else {
              var t = String(cell.innerText || '').trim();
              if (t.length >= 2) {
                rawBlocks = t.split(/[-—]{4,}|\n\s*\n/).map(cleanText).filter(function(x) { return x.length >= 2; });
              }
            }
            var rowspan = parseInt(cell.getAttribute('rowspan') || '1', 10) || 1;
            var defaultEnd = Math.max(rowEnd, rowStart + rowspan - 1);

            for (var bi = 0; bi < rawBlocks.length; bi++) {
              var lines = rawBlocks[bi].split(/\n+/).map(cleanText).filter(Boolean);
              if (lines.length === 0) continue;
              var cname = lines[0].replace(/[▲■●△○★☆]+$/g, '').trim();
              if (!cname || /^(星期|周[一二三四五六日]|第?\d+节|上午|下午|晚上|备注)$/.test(cname)) continue;

              var wk = '1-16周', room = '', tea = '';
              var secs = [rowStart, Math.min(14, defaultEnd)];
              for (var li = 1; li < lines.length; li++) {
                var ln = lines[li];
                if (/周/.test(ln) && /\d/.test(ln)) {
                  var sm = ln.match(/(\d{1,2}\s*-\s*\d{1,2})节/);
                  if (sm) secs = parseSections(sm[1], rowStart);
                  wk = ln.replace(/\(?\[?\d+-\d+节?\)?\]?/g, '').trim();
                } else if (!room && /(楼|室|馆|中心|机房|实验|\d{3})/.test(ln)) {
                  room = ln;
                } else if (!tea && ln.length >= 2 && ln.length <= 12) {
                  tea = ln;
                }
              }
              courses.push({
                name: cname,
                teacher: tea,
                location: room,
                dayOfWeek: dow,
                startSection: secs[0],
                endSection: Math.max(secs[0], secs[1]),
                weekRule: wk,
                note: ''
              });
            }
          }
          secCursor = Math.max(secCursor + 1, rowEnd + 1);
        }
        if (courses.length > 0) {
          return { ok: true, strategy: 'GENERIC_HTML_TABLE', semesterHint: '', courses: courses };
        }
      }
    }
    return null;
  }

  try {
    var docs = collectDocs();
    var r1 = await tryZfSoftApi(docs);
    if (r1) { sendResult(r1); return; }

    var r2 = tryZfSoftDom(docs);
    if (r2) { sendResult(r2); return; }

    var r3 = tryGenericTables(docs);
    if (r3) { sendResult(r3); return; }

    // Fallback: extract visible text so user can optionally hand it to AI parser
    var textChunks = [];
    for (var i = 0; i < docs.length; i++) {
      try {
        var bodyTxt = cleanText(docs[i].body ? docs[i].body.innerText : '');
        if (bodyTxt) textChunks.push(bodyTxt.slice(0, 6000));
      } catch (e) {}
    }
    sendResult({
      ok: false,
      strategy: 'FALLBACK_TEXT',
      semesterHint: '',
      courses: [],
      fallbackText: textChunks.join('\n').slice(0, 8000),
      errorMessage: '未在当前页面自动识别到标准教务课表结构。请确认已进入「个人课表查询」页面（且已点击“查询”加载出课表），或使用下方「交由 AI 解析此页面」。'
    });
  } catch (err) {
    sendResult({
      ok: false,
      strategy: 'ERROR',
      semesterHint: '',
      courses: [],
      errorMessage: '网页提取异常：' + String(err && err.message ? err.message : err)
    });
  }
})();
"""

    fun parseExtractorJson(rawJson: String, maxWeek: Int = 20): PortalExtractionResult {
        return try {
            val root = JsonParser.parseString(rawJson).asJsonObject
            val ok = root.get("ok")?.asBoolean ?: false
            val strategy = root.get("strategy")?.asString ?: "UNKNOWN"
            val semesterHint = root.get("semesterHint")?.asString.orEmpty().trim()
            val fallbackText = root.get("fallbackText")?.asString.orEmpty()
            val errorMsg = root.get("errorMessage")?.takeIf { !it.isJsonNull }?.asString

            if (!ok) {
                return PortalExtractionResult(
                    ok = false,
                    strategy = strategy,
                    semesterHint = semesterHint,
                    courses = emptyList(),
                    fallbackText = fallbackText,
                    errorMessage = errorMsg ?: "未识别到课程数据",
                )
            }

            val arr = root.getAsJsonArray("courses")
            val drafts = mutableListOf<ParsedCourseDraft>()
            val colorMap = mutableMapOf<String, String>()
            val dedupKeys = mutableSetOf<String>()
            var colorIdx = 0

            arr?.forEach { el ->
                if (!el.isJsonObject) return@forEach
                val obj = el.asJsonObject
                val name = obj.optStr("name").trim()
                if (name.isBlank()) return@forEach

                val dow = (obj.optInt("dayOfWeek") ?: 1).coerceIn(1, 7)
                val startSec = (obj.optInt("startSection") ?: 1).coerceIn(1, 14)
                val endSec = (obj.optInt("endSection") ?: startSec).coerceIn(startSec, 14)
                val weekRule = obj.optStr("weekRule").ifBlank { "1-16周" }
                val weeks = WeekParser.parseRule(weekRule, maxWeek)
                val teacher = obj.optStr("teacher").trim()
                val location = obj.optStr("location").trim()
                val note = obj.optStr("note").trim()

                val key = "$name|$dow|$startSec|$endSec|${WeekParser.toCsv(weeks)}|$location"
                if (!dedupKeys.add(key)) return@forEach

                val color = colorMap.getOrPut(name) {
                    val c = WeekParser.COURSE_PALETTE[colorIdx % WeekParser.COURSE_PALETTE.size]
                    colorIdx++
                    c
                }

                drafts.add(
                    ParsedCourseDraft(
                        tempId = drafts.size + 1,
                        name = name,
                        teacher = teacher,
                        location = location,
                        dayOfWeek = dow,
                        startSection = startSec,
                        endSection = endSec,
                        weeks = weeks,
                        weekRuleDisplay = WeekParser.formatWeeks(weeks),
                        colorHex = color,
                        note = note,
                        selected = true,
                    )
                )
            }

            if (drafts.isEmpty()) {
                PortalExtractionResult(
                    ok = false,
                    strategy = strategy,
                    semesterHint = semesterHint,
                    courses = emptyList(),
                    fallbackText = fallbackText,
                    errorMessage = "当前页面已解析，但没有提取到有效课程（请先在教务页点击「查询」加载课表）",
                )
            } else {
                PortalExtractionResult(
                    ok = true,
                    strategy = strategy,
                    semesterHint = semesterHint,
                    courses = drafts.sortedWith(compareBy({ it.dayOfWeek }, { it.startSection })),
                    fallbackText = fallbackText,
                )
            }
        } catch (e: Exception) {
            PortalExtractionResult(
                ok = false,
                strategy = "PARSE_ERROR",
                semesterHint = "",
                courses = emptyList(),
                errorMessage = "解析教务提取结果失败：${e.message}",
            )
        }
    }

    private fun JsonObject.optStr(key: String): String {
        val el = get(key)
        return if (el == null || el.isJsonNull) "" else runCatching { el.asString }.getOrDefault("")
    }

    private fun JsonObject.optInt(key: String): Int? {
        val el = get(key)
        return if (el == null || el.isJsonNull) null else runCatching { el.asInt }.getOrNull()
    }
}
