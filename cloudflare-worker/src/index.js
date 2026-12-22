/**
 * Sakana AI-Timetable — Zero-Dependency Cloudflare Workers + D1 Cloud Relay
 *
 * Provides 24/7 public HTTPS access for external AIs (Muse, Claude, ChatGPT, Antigravity, Cursor):
 *  - MCP Streamable HTTP: POST /mcp
 *  - OpenAPI 3.1 Spec:    GET  /openapi.json
 *  - REST API v1:         /api/v1/...
 *  - Phone 2-Way Sync:    /api/v1/sync/{status,pull,push,approvals,rollback}
 *
 * Required Bindings in Cloudflare Dashboard:
 *  - D1 Database binding: DB
 *  - Secret / Env var:    ADMIN_SECRET (sync password between your phone App and this Worker)
 *  - Optional Env var:    TIMEZONE_OFFSET_MINUTES (default "480" = Asia/Shanghai UTC+8)
 */

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, PUT, DELETE, OPTIONS",
  "Access-Control-Allow-Headers": "Authorization, Content-Type, X-API-Key, X-Admin-Secret, Mcp-Session-Id, Accept",
  "Access-Control-Expose-Headers": "Mcp-Session-Id",
};

const COURSE_PALETTE = [
  "#4A777D", "#FF7868", "#5B8DEF", "#4EA584", "#7A74C9",
  "#E59853", "#C96F9B", "#3E96A8", "#8D7B68", "#638C6D",
];

let schemaBootstrapped = false;

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }

    const url = new URL(request.url);
    const path = url.pathname.replace(/\/+$/, "") || "/";
    const tzOffsetMin = parseInt(env.TIMEZONE_OFFSET_MINUTES || "480", 10) || 480;

    try {
      // Landing & Public Health & OpenAPI
      if (request.method === "GET" && (path === "/" || path === "/index.html")) {
        return htmlResponse(buildLandingHtml(url.origin, !!env.DB, !!env.ADMIN_SECRET));
      }

      if (request.method === "GET" && path === "/openapi.json") {
        return jsonResponse(buildOpenApiSpec(url.origin), 200);
      }

      if (request.method === "GET" && path === "/api/v1/health") {
        let revision = 0;
        let activeSemester = null;
        let dbReady = false;
        if (env.DB) {
          await ensureSchema(env.DB);
          const doc = await loadCloudDoc(env.DB, tzOffsetMin);
          revision = doc.revision;
          activeSemester = getActiveSemester(doc)?.name || null;
          dbReady = true;
        }
        return jsonResponse({
          status: "ok",
          app: "课表 Cloud Relay (Sakana AI-Timetable)",
          version: "1.2.0",
          dbReady,
          adminSecretConfigured: !!env.ADMIN_SECRET,
          revision,
          activeSemester,
          mcpEndpoint: `${url.origin}/mcp`,
          openApiSpec: `${url.origin}/openapi.json`,
        });
      }

      if (!env.DB) {
        return jsonResponse(
          { ok: false, error: "Cloudflare D1 未绑定：请在 Worker 设置 -> 绑定中添加变量名为 DB 的 D1 数据库。" },
          503
        );
      }

      await ensureSchema(env.DB);

      // -----------------------------------------------------------------------
      // Phone App Bidirectional Sync API (/api/v1/sync/*) — ADMIN_SECRET auth
      // -----------------------------------------------------------------------
      if (path.startsWith("/api/v1/sync")) {
        if (!verifyAdminSecret(request, url, env)) {
          return jsonResponse(
            { ok: false, error: "同步密钥验证失败：请确认 Worker 环境变量 ADMIN_SECRET 与手机端填写一致。" },
            401
          );
        }
        return await handleSyncEndpoints(request, url, path, env.DB, tzOffsetMin);
      }

      // -----------------------------------------------------------------------
      // External AI Authentication (Bearer Token / X-API-Key / ?token=...)
      // -----------------------------------------------------------------------
      const token = extractToken(request, url);
      const clientIp = request.headers.get("CF-Connecting-IP") || request.headers.get("X-Forwarded-For") || "cloud";
      const client = await authenticateAiClient(env.DB, token, env.ADMIN_SECRET, clientIp);
      if (!client) {
        return jsonResponse(
          { ok: false, error: "Unauthorized: 请提供有效的 Bearer Token（先在手机 App 执行一次云端同步以同步 AI 密钥）" },
          401
        );
      }

      // -----------------------------------------------------------------------
      // MCP Streamable HTTP (/mcp)
      // -----------------------------------------------------------------------
      if (path === "/mcp") {
        if (request.method === "POST") {
          const sessionId = request.headers.get("mcp-session-id") || crypto.randomUUID();
          const rawBody = await request.text();
          const rpcReply = await handleMcpJsonRpc(rawBody, client, env.DB, tzOffsetMin);
          if (rpcReply === null) {
            return new Response(null, {
              status: 202,
              headers: { ...CORS_HEADERS, "Mcp-Session-Id": sessionId },
            });
          }
          return new Response(rpcReply, {
            status: 200,
            headers: {
              ...CORS_HEADERS,
              "Content-Type": "application/json; charset=utf-8",
              "Mcp-Session-Id": sessionId,
            },
          });
        }
        if (request.method === "DELETE") {
          return jsonResponse({ ok: true });
        }
        if (request.method === "GET") {
          return jsonResponse({
            ok: true,
            transport: "streamable-http",
            hint: "Send JSON-RPC 2.0 POST requests to /mcp with Authorization: Bearer <token>",
          });
        }
        return jsonResponse({ ok: false, error: "Method not allowed" }, 405);
      }

      // -----------------------------------------------------------------------
      // REST API v1 (/api/v1/*)
      // -----------------------------------------------------------------------
      return await handleRestEndpoints(request, url, path, client, env.DB, tzOffsetMin);
    } catch (err) {
      return jsonResponse(
        { ok: false, error: err && err.message ? err.message : String(err) },
        500
      );
    }
  },
};

// =============================================================================
// D1 Schema & State Persistence
// =============================================================================

async function ensureSchema(db) {
  if (schemaBootstrapped) return;
  await db.batch([
    db.prepare(`
      CREATE TABLE IF NOT EXISTS timetable_state (
        id INTEGER PRIMARY KEY CHECK (id = 1),
        revision INTEGER NOT NULL DEFAULT 0,
        updated_at INTEGER NOT NULL DEFAULT 0,
        require_approval_all INTEGER NOT NULL DEFAULT 0,
        doc_json TEXT NOT NULL
      )
    `),
    db.prepare(`
      CREATE TABLE IF NOT EXISTS ai_clients (
        id INTEGER PRIMARY KEY,
        name TEXT NOT NULL,
        provider_type TEXT NOT NULL,
        token TEXT NOT NULL UNIQUE,
        permission TEXT NOT NULL,
        enabled INTEGER NOT NULL DEFAULT 1,
        created_at INTEGER NOT NULL DEFAULT 0,
        last_used_at INTEGER,
        last_client_ip TEXT,
        request_count INTEGER NOT NULL DEFAULT 0
      )
    `),
    db.prepare(`
      CREATE TABLE IF NOT EXISTS ai_change_logs (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        client_id INTEGER,
        client_name TEXT NOT NULL,
        protocol TEXT NOT NULL,
        action TEXT NOT NULL,
        summary TEXT NOT NULL,
        status TEXT NOT NULL,
        payload_json TEXT NOT NULL DEFAULT '',
        before_snapshot_json TEXT NOT NULL DEFAULT '',
        created_at INTEGER NOT NULL
      )
    `),
  ]);
  schemaBootstrapped = true;
}

function createEmptyDoc(tzOffsetMin) {
  const today = getLocalDateParts(tzOffsetMin);
  const mondayEpoch = toEpochDay(today.year, today.month, today.day) - ((today.dayOfWeek - 1) + 7);
  return {
    revision: 0,
    updatedAt: Date.now(),
    requireApprovalForAllAi: false,
    semesters: [
      {
        id: 1,
        name: `${today.year} 学期`,
        startDateEpochDay: mondayEpoch,
        totalWeeks: 20,
        isActive: true,
        createdAt: Date.now(),
      },
    ],
    timeSlots: [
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
    ],
    courses: [],
    overrides: [],
  };
}

async function loadCloudDoc(db, tzOffsetMin) {
  const row = await db.prepare("SELECT revision, updated_at, require_approval_all, doc_json FROM timetable_state WHERE id = 1").first();
  if (!row) {
    const empty = createEmptyDoc(tzOffsetMin);
    await db.prepare(
      "INSERT OR REPLACE INTO timetable_state (id, revision, updated_at, require_approval_all, doc_json) VALUES (1, 0, ?, 0, ?)"
    ).bind(empty.updatedAt, JSON.stringify({
      semesters: empty.semesters,
      timeSlots: empty.timeSlots,
      courses: empty.courses,
      overrides: empty.overrides,
    })).run();
    return empty;
  }
  const parsed = JSON.parse(row.doc_json);
  return {
    revision: Number(row.revision || 0),
    updatedAt: Number(row.updated_at || Date.now()),
    requireApprovalForAllAi: Number(row.require_approval_all || 0) === 1,
    semesters: Array.isArray(parsed.semesters) ? parsed.semesters : [],
    timeSlots: Array.isArray(parsed.timeSlots) ? parsed.timeSlots : [],
    courses: Array.isArray(parsed.courses) ? parsed.courses : [],
    overrides: Array.isArray(parsed.overrides) ? parsed.overrides : [],
  };
}

async function saveCloudDoc(db, doc, incrementRevision = true) {
  const nextRevision = incrementRevision ? Number(doc.revision || 0) + 1 : Number(doc.revision || 0);
  const now = Date.now();
  const payload = JSON.stringify({
    semesters: doc.semesters,
    timeSlots: doc.timeSlots,
    courses: doc.courses,
    overrides: doc.overrides,
  });
  await db.prepare(
    "INSERT OR REPLACE INTO timetable_state (id, revision, updated_at, require_approval_all, doc_json) VALUES (1, ?, ?, ?, ?)"
  ).bind(nextRevision, now, doc.requireApprovalForAllAi ? 1 : 0, payload).run();
  doc.revision = nextRevision;
  doc.updatedAt = now;
  return nextRevision;
}

async function loadAiClients(db) {
  const res = await db.prepare("SELECT * FROM ai_clients ORDER BY enabled DESC, created_at DESC").all();
  return (res.results || []).map((r) => ({
    id: Number(r.id),
    name: r.name,
    providerType: r.provider_type,
    token: r.token,
    permission: r.permission,
    enabled: Number(r.enabled) === 1,
    createdAt: Number(r.created_at || 0),
    lastUsedAt: r.last_used_at != null ? Number(r.last_used_at) : null,
    lastClientIp: r.last_client_ip || null,
    requestCount: Number(r.request_count || 0),
  }));
}

async function loadChangeLogs(db, limit = 60) {
  const res = await db.prepare("SELECT * FROM ai_change_logs ORDER BY created_at DESC LIMIT ?").bind(limit).all();
  return (res.results || []).map((r) => ({
    id: Number(r.id),
    clientId: r.client_id != null ? Number(r.client_id) : null,
    clientName: r.client_name,
    protocol: r.protocol,
    action: r.action,
    summary: r.summary,
    status: r.status,
    payloadJson: r.payload_json || "",
    beforeSnapshotJson: r.before_snapshot_json || "",
    createdAt: Number(r.created_at || 0),
  }));
}

async function authenticateAiClient(db, token, adminSecret, clientIp) {
  if (!token) return null;
  const row = await db.prepare("SELECT * FROM ai_clients WHERE token = ? LIMIT 1").bind(token).first();
  if (row) {
    if (Number(row.enabled) !== 1) return null;
    await db.prepare(
      "UPDATE ai_clients SET last_used_at = ?, last_client_ip = ?, request_count = request_count + 1 WHERE id = ?"
    ).bind(Date.now(), clientIp, row.id).run();
    return {
      id: Number(row.id),
      name: row.name,
      providerType: row.provider_type,
      token: row.token,
      permission: row.permission,
      enabled: true,
    };
  }
  // Allow ADMIN_SECRET as a superuser fallback token
  if (adminSecret && token === adminSecret) {
    return {
      id: 0,
      name: "云端管理密钥",
      providerType: "CUSTOM",
      token,
      permission: "READ_WRITE",
      enabled: true,
    };
  }
  return null;
}

// =============================================================================
// Phone App Bidirectional Sync Endpoints
// =============================================================================

async function handleSyncEndpoints(request, url, path, db, tzOffsetMin) {
  if (request.method === "GET" && path === "/api/v1/sync/status") {
    const doc = await loadCloudDoc(db, tzOffsetMin);
    const pendingRow = await db.prepare("SELECT COUNT(*) AS cnt FROM ai_change_logs WHERE status = 'PENDING'").first();
    return jsonResponse({
      ok: true,
      revision: doc.revision,
      updatedAt: doc.updatedAt,
      courseCount: doc.courses.length,
      overrideCount: doc.overrides.length,
      pendingCount: Number(pendingRow?.cnt || 0),
    });
  }

  if (request.method === "GET" && path === "/api/v1/sync/pull") {
    const doc = await loadCloudDoc(db, tzOffsetMin);
    const aiClients = await loadAiClients(db);
    const changeLogs = await loadChangeLogs(db, 80);
    return jsonResponse({
      ok: true,
      revision: doc.revision,
      updatedAt: doc.updatedAt,
      requireApprovalForAllAi: doc.requireApprovalForAllAi,
      semesters: doc.semesters,
      timeSlots: doc.timeSlots,
      courses: doc.courses,
      overrides: doc.overrides,
      aiClients,
      changeLogs,
    });
  }

  if (request.method === "POST" && path === "/api/v1/sync/push") {
    const body = await safeReadJson(request);
    if (!body) return jsonResponse({ ok: false, error: "请求体必须为 JSON" }, 400);

    const existing = await loadCloudDoc(db, tzOffsetMin);
    const baseRevision = Number(body.baseRevision ?? -1);
    const force = Boolean(body.force);

    // Protect external AI (e.g. Muse) edits from being blindly overwritten by an older phone snapshot
    if (!force && existing.revision > 0 && baseRevision < existing.revision) {
      const aiClients = await loadAiClients(db);
      const changeLogs = await loadChangeLogs(db, 80);
      return jsonResponse({
        ok: false,
        conflict: true,
        error: "云端已有较新的 AI 修改记录，请先拉取合并后再推送",
        revision: existing.revision,
        updatedAt: existing.updatedAt,
        requireApprovalForAllAi: existing.requireApprovalForAllAi,
        semesters: existing.semesters,
        timeSlots: existing.timeSlots,
        courses: existing.courses,
        overrides: existing.overrides,
        aiClients,
        changeLogs,
      }, 409);
    }

    const nextDoc = {
      revision: existing.revision,
      updatedAt: Date.now(),
      requireApprovalForAllAi: body.requireApprovalForAllAi !== undefined
        ? Boolean(body.requireApprovalForAllAi)
        : existing.requireApprovalForAllAi,
      semesters: Array.isArray(body.semesters) && body.semesters.length > 0 ? body.semesters : existing.semesters,
      timeSlots: Array.isArray(body.timeSlots) && body.timeSlots.length > 0 ? body.timeSlots : existing.timeSlots,
      courses: Array.isArray(body.courses) ? body.courses : existing.courses,
      overrides: Array.isArray(body.overrides) ? body.overrides : existing.overrides,
    };

    // Sync AI client tokens from phone (preserving cloud request counts & lastUsedAt)
    if (Array.isArray(body.aiClients)) {
      const oldClients = await loadAiClients(db);
      const statsByToken = new Map(oldClients.map((c) => [c.token, c]));
      const stmts = [db.prepare("DELETE FROM ai_clients")];
      for (const c of body.aiClients) {
        const prev = statsByToken.get(c.token);
        const reqCount = Math.max(Number(c.requestCount || 0), Number(prev?.requestCount || 0));
        const lastUsed = Math.max(Number(c.lastUsedAt || 0), Number(prev?.lastUsedAt || 0)) || null;
        const lastIp = prev?.lastClientIp || c.lastClientIp || null;
        stmts.push(
          db.prepare(`
            INSERT OR REPLACE INTO ai_clients
              (id, name, provider_type, token, permission, enabled, created_at, last_used_at, last_client_ip, request_count)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
          `).bind(
            Number(c.id),
            String(c.name || "AI"),
            String(c.providerType || "CUSTOM"),
            String(c.token),
            String(c.permission || "READ_WRITE"),
            c.enabled === false ? 0 : 1,
            Number(c.createdAt || Date.now()),
            lastUsed,
            lastIp,
            reqCount
          )
        );
      }
      await db.batch(stmts);
    }

    const newRev = await saveCloudDoc(db, nextDoc, true);
    return jsonResponse({ ok: true, revision: newRev, updatedAt: nextDoc.updatedAt });
  }

  // Approve / Reject / Rollback cloud AI logs directly from Phone App
  const approveMatch = path.match(/^\/api\/v1\/sync\/approvals\/(\d+)\/approve$/);
  if (request.method === "POST" && approveMatch) {
    const logId = Number(approveMatch[1]);
    const res = await approveCloudProposal(db, logId, tzOffsetMin);
    return jsonResponse(res, res.ok ? 200 : 400);
  }

  const rejectMatch = path.match(/^\/api\/v1\/sync\/approvals\/(\d+)\/reject$/);
  if (request.method === "POST" && rejectMatch) {
    const logId = Number(rejectMatch[1]);
    await db.prepare("UPDATE ai_change_logs SET status = 'REJECTED' WHERE id = ? AND status = 'PENDING'").bind(logId).run();
    return jsonResponse({ ok: true });
  }

  const rollbackMatch = path.match(/^\/api\/v1\/sync\/rollback\/(\d+)$/);
  if (request.method === "POST" && rollbackMatch) {
    const logId = Number(rollbackMatch[1]);
    const res = await rollbackCloudLog(db, logId, tzOffsetMin);
    return jsonResponse(res, res.ok ? 200 : 400);
  }

  return jsonResponse({ ok: false, error: `Unknown sync endpoint: ${path}` }, 404);
}

// =============================================================================
// REST API v1 Endpoints (for ChatGPT Actions, Dify, curl, etc.)
// =============================================================================

async function handleRestEndpoints(request, url, path, client, db, tzOffsetMin) {
  if (request.method === "GET" && path === "/api/v1/auth/me") {
    return jsonResponse({
      ok: true,
      clientId: client.id,
      clientName: client.name,
      providerType: client.providerType,
      permission: client.permission,
    });
  }

  if (request.method === "GET" && path === "/api/v1/overview") {
    const doc = await loadCloudDoc(db, tzOffsetMin);
    return jsonResponse(buildOverviewPayload(doc, tzOffsetMin));
  }

  if (request.method === "GET" && (path === "/api/v1/week" || path.startsWith("/api/v1/week/"))) {
    const doc = await loadCloudDoc(db, tzOffsetMin);
    const pathNum = parseInt(path.replace("/api/v1/week", "").replace("/", ""), 10);
    const week = Number.isFinite(pathNum) ? pathNum : optInt(url.searchParams.get("week"));
    const dateStr = url.searchParams.get("date");
    return jsonResponse(buildWeekSchedulePayload(doc, week, dateStr, tzOffsetMin));
  }

  if (request.method === "GET" && path === "/api/v1/free-slots") {
    const doc = await loadCloudDoc(db, tzOffsetMin);
    const week = optInt(url.searchParams.get("week"));
    const dateStr = url.searchParams.get("date");
    const dow = optInt(url.searchParams.get("dayOfWeek"));
    const minSec = optInt(url.searchParams.get("minSections")) || 2;
    return jsonResponse(buildFreeSlotsPayload(doc, week, dateStr, dow, minSec, tzOffsetMin));
  }

  if (request.method === "GET" && path === "/api/v1/courses") {
    const doc = await loadCloudDoc(db, tzOffsetMin);
    const week = optInt(url.searchParams.get("week"));
    const dow = optInt(url.searchParams.get("dayOfWeek"));
    const q = url.searchParams.get("q") || url.searchParams.get("keyword") || "";
    return jsonResponse(buildListCoursesPayload(doc, week, dow, q));
  }

  if (request.method === "POST" && path === "/api/v1/courses") {
    const body = await safeReadJson(request);
    if (!body) return jsonResponse({ ok: false, error: "请求体必须是有效的 JSON 对象" }, 400);
    return respondOutcome(await executeCloudMutation(db, client, "REST", "add_course", body, tzOffsetMin));
  }

  if (request.method === "POST" && path === "/api/v1/courses/batch") {
    const body = await safeReadJson(request);
    if (!body) return jsonResponse({ ok: false, error: "请求体必须是有效的 JSON 对象" }, 400);
    return respondOutcome(await executeCloudMutation(db, client, "REST", "batch_upsert_courses", body, tzOffsetMin));
  }

  const courseIdMatch = path.match(/^\/api\/v1\/courses\/(\d+)$/);
  if (courseIdMatch && request.method === "PUT") {
    const body = await safeReadJson(request);
    if (!body) return jsonResponse({ ok: false, error: "请求体必须是有效的 JSON 对象" }, 400);
    body.courseId = Number(courseIdMatch[1]);
    return respondOutcome(await executeCloudMutation(db, client, "REST", "update_course", body, tzOffsetMin));
  }
  if (courseIdMatch && request.method === "DELETE") {
    return respondOutcome(
      await executeCloudMutation(db, client, "REST", "delete_course", { courseId: Number(courseIdMatch[1]) }, tzOffsetMin)
    );
  }

  if (request.method === "GET" && path === "/api/v1/overrides") {
    const doc = await loadCloudDoc(db, tzOffsetMin);
    const sem = getActiveSemester(doc);
    const ovs = doc.overrides.filter((o) => o.semesterId === sem.id);
    return jsonResponse({ semesterName: sem.name, count: ovs.length, overrides: ovs });
  }

  if (request.method === "POST" && path === "/api/v1/overrides") {
    const body = await safeReadJson(request);
    if (!body) return jsonResponse({ ok: false, error: "请求体必须是有效的 JSON 对象" }, 400);
    return respondOutcome(await executeCloudMutation(db, client, "REST", "add_course_override", body, tzOffsetMin));
  }

  const ovIdMatch = path.match(/^\/api\/v1\/overrides\/(\d+)$/);
  if (ovIdMatch && request.method === "DELETE") {
    return respondOutcome(
      await executeCloudMutation(db, client, "REST", "delete_course_override", { overrideId: Number(ovIdMatch[1]) }, tzOffsetMin)
    );
  }

  if (request.method === "PUT" && path === "/api/v1/semester") {
    const body = await safeReadJson(request);
    if (!body) return jsonResponse({ ok: false, error: "请求体必须是有效的 JSON 对象" }, 400);
    return respondOutcome(await executeCloudMutation(db, client, "REST", "update_semester", body, tzOffsetMin));
  }

  if (request.method === "PUT" && path === "/api/v1/time-slots") {
    const body = await safeReadJson(request);
    if (!body) return jsonResponse({ ok: false, error: "请求体必须是有效的 JSON 对象" }, 400);
    return respondOutcome(await executeCloudMutation(db, client, "REST", "update_time_slots", body, tzOffsetMin));
  }

  if (request.method === "GET" && path === "/api/v1/changes") {
    const limit = Math.min(100, Math.max(1, optInt(url.searchParams.get("limit")) || 30));
    const logs = await loadChangeLogs(db, limit);
    return jsonResponse({ count: logs.length, changes: logs });
  }

  if (request.method === "POST" && path === "/api/v1/undo") {
    return respondOutcome(await executeCloudMutation(db, client, "REST", "undo_last_ai_change", {}, tzOffsetMin));
  }

  return jsonResponse({ ok: false, error: `Endpoint not found: ${request.method} ${path}` }, 404);
}

// =============================================================================
// MCP JSON-RPC 2.0 Handler (1:1 parity with Android Embedded Server!)
// =============================================================================

async function handleMcpJsonRpc(rawBody, client, db, tzOffsetMin) {
  let req;
  try {
    req = JSON.parse(rawBody);
  } catch {
    return JSON.stringify({ jsonrpc: "2.0", id: null, error: { code: -32700, message: "Parse error" } });
  }
  if (!req || typeof req !== "object") {
    return JSON.stringify({ jsonrpc: "2.0", id: null, error: { code: -32600, message: "Invalid Request" } });
  }

  const hasId = Object.prototype.hasOwnProperty.call(req, "id");
  const method = typeof req.method === "string" ? req.method : "";
  const params = req.params && typeof req.params === "object" ? req.params : {};

  if (!hasId || method.startsWith("notifications/")) {
    return null;
  }

  const ok = (result) => JSON.stringify({ jsonrpc: "2.0", id: req.id, result });
  const err = (code, message) => JSON.stringify({ jsonrpc: "2.0", id: req.id, error: { code, message } });

  if (method === "initialize") {
    const negotiated = params.protocolVersion === "2024-11-05" ? "2024-11-05" : "2025-03-26";
    return ok({
      protocolVersion: negotiated,
      capabilities: {
        tools: { listChanged: false },
        resources: { subscribe: false, listChanged: false },
      },
      serverInfo: { name: "sakana-timetable-cloud", version: "1.2.0" },
      instructions:
        "这是用户的云端大学课程表服务（实时同步至手机课表 App）。涉及今天/明天/这周/下周/时钟时间时，先调用 get_timetable_overview 确认当前周次与节次；新增临时补课/停课/调课优先调用 add_course_override，新增常规课调用 add_course。",
    });
  }

  if (method === "ping") return ok({});

  if (method === "tools/list") {
    return ok({ tools: buildMcpTools() });
  }

  if (method === "tools/call") {
    const toolName = String(params.name || "");
    const args = params.arguments && typeof params.arguments === "object" ? params.arguments : {};
    const toolRes = await executeMcpTool(toolName, args, client, db, tzOffsetMin);
    return ok(toolRes);
  }

  if (method === "resources/list") {
    return ok({
      resources: [
        {
          uri: "timetable://current",
          name: "当前学期完整课表概览",
          description: "包含当前日期、周次、作息时间表、全部课程与调停课",
          mimeType: "application/json",
        },
        {
          uri: "timetable://week/current",
          name: "本周课表（含调停课）",
          description: "已自动应用单双周与单次调停课后的本周排课",
          mimeType: "application/json",
        },
      ],
    });
  }

  if (method === "resources/read") {
    const uri = String(params.uri || "");
    const doc = await loadCloudDoc(db, tzOffsetMin);
    let data;
    if (uri === "timetable://current") {
      data = {
        ...buildOverviewPayload(doc, tzOffsetMin),
        allCourses: buildListCoursesPayload(doc).courses,
        allOverrides: doc.overrides,
      };
    } else if (uri === "timetable://week/current") {
      data = buildWeekSchedulePayload(doc, null, null, tzOffsetMin);
    } else {
      return err(-32602, `Unknown resource URI: ${uri}`);
    }
    return ok({
      contents: [{ uri, mimeType: "application/json", text: JSON.stringify(data, null, 2) }],
    });
  }

  return err(-32601, `Method not found: ${method}`);
}

async function executeMcpTool(name, args, client, db, tzOffsetMin) {
  const wrap = (obj, isError = false) => ({
    content: [{ type: "text", text: typeof obj === "string" ? obj : JSON.stringify(obj, null, 2) }],
    ...(isError ? { isError: true } : {}),
  });

  try {
    const doc = await loadCloudDoc(db, tzOffsetMin);
    switch (name) {
      case "get_timetable_overview":
        return wrap(buildOverviewPayload(doc, tzOffsetMin));
      case "get_week_schedule":
        return wrap(buildWeekSchedulePayload(doc, optInt(args.week), args.date || null, tzOffsetMin));
      case "list_courses":
        return wrap(buildListCoursesPayload(doc, optInt(args.week), optInt(args.dayOfWeek), args.keyword || ""));
      case "find_free_slots":
        return wrap(buildFreeSlotsPayload(doc, optInt(args.week), args.date || null, optInt(args.dayOfWeek), optInt(args.minConsecutiveSections) || 2, tzOffsetMin));
      case "list_overrides": {
        const sem = getActiveSemester(doc);
        const ovs = doc.overrides.filter((o) => o.semesterId === sem.id);
        return wrap({ semesterName: sem.name, count: ovs.length, overrides: ovs });
      }
      case "add_course":
      case "update_course":
      case "delete_course":
      case "batch_upsert_courses":
      case "add_course_override":
      case "delete_course_override":
      case "update_semester":
      case "update_time_slots":
      case "undo_last_ai_change": {
        const out = await executeCloudMutation(db, client, "MCP", name, args, tzOffsetMin);
        return wrap(out, !out.ok);
      }
      default:
        return wrap(`未知工具：${name}`, true);
    }
  } catch (e) {
    return wrap(`工具执行失败：${e.message || e}`, true);
  }
}

// =============================================================================
// Core Timetable Domain & Mutation Engine
// =============================================================================

async function executeCloudMutation(db, client, protocol, action, args, tzOffsetMin) {
  if (client.permission === "READ_ONLY") {
    return {
      ok: false,
      status: "forbidden",
      message: `AI 客户端「${client.name}」仅拥有只读权限（READ_ONLY），无法修改课表。`,
    };
  }

  const doc = await loadCloudDoc(db, tzOffsetMin);
  const requiresApproval = doc.requireApprovalForAllAi || client.permission === "PROPOSE_ONLY";

  if (action === "undo_last_ai_change") {
    if (requiresApproval) {
      return { ok: false, status: "forbidden", message: "当前处于审批保护模式，回滚请在手机 App 内操作。" };
    }
    const latest = await db.prepare(
      "SELECT id, summary FROM ai_change_logs WHERE status = 'APPLIED' AND before_snapshot_json != '' ORDER BY created_at DESC LIMIT 1"
    ).first();
    if (!latest) return { ok: false, status: "error", message: "没有可回滚的历史修改记录。" };
    return await rollbackCloudLog(db, Number(latest.id), tzOffsetMin);
  }

  let previewSummary;
  try {
    previewSummary = buildMutationPreview(doc, action, args, tzOffsetMin);
  } catch (e) {
    return { ok: false, status: "error", message: e.message || "参数错误" };
  }

  if (requiresApproval) {
    const res = await db.prepare(`
      INSERT INTO ai_change_logs (client_id, client_name, protocol, action, summary, status, payload_json, before_snapshot_json, created_at)
      VALUES (?, ?, ?, ?, ?, 'PENDING', ?, '', ?)
    `).bind(client.id, client.name, protocol, action, previewSummary, JSON.stringify(args), Date.now()).run();
    const proposalId = Number(res.meta?.last_row_id || 0);
    return {
      ok: true,
      status: "pending_approval",
      message: `已提交修改建议，等待用户在手机端「课表」App 中批准：${previewSummary}`,
      data: { proposalId, summary: previewSummary },
    };
  }

  const beforeSnap = JSON.stringify({
    semesters: doc.semesters,
    timeSlots: doc.timeSlots,
    courses: doc.courses,
    overrides: doc.overrides,
  });

  try {
    const { summary, data } = applyMutationOnDoc(doc, action, args, tzOffsetMin);
    const newRev = await saveCloudDoc(db, doc, true);
    const logRes = await db.prepare(`
      INSERT INTO ai_change_logs (client_id, client_name, protocol, action, summary, status, payload_json, before_snapshot_json, created_at)
      VALUES (?, ?, ?, ?, ?, 'APPLIED', ?, ?, ?)
    `).bind(client.id, client.name, protocol, action, summary, JSON.stringify(args), beforeSnap, Date.now()).run();

    return {
      ok: true,
      status: "applied",
      message: summary,
      revision: newRev,
      logId: Number(logRes.meta?.last_row_id || 0),
      data,
    };
  } catch (e) {
    return { ok: false, status: "error", message: e.message || "执行修改失败" };
  }
}

async function approveCloudProposal(db, logId, tzOffsetMin) {
  const row = await db.prepare("SELECT * FROM ai_change_logs WHERE id = ? LIMIT 1").bind(logId).first();
  if (!row) return { ok: false, error: "记录不存在" };
  if (row.status !== "PENDING") return { ok: false, error: "该修改建议已处理" };

  const doc = await loadCloudDoc(db, tzOffsetMin);
  const beforeSnap = JSON.stringify({
    semesters: doc.semesters,
    timeSlots: doc.timeSlots,
    courses: doc.courses,
    overrides: doc.overrides,
  });
  const args = JSON.parse(row.payload_json || "{}");
  const { summary } = applyMutationOnDoc(doc, row.action, args, tzOffsetMin);
  const newRev = await saveCloudDoc(db, doc, true);
  await db.prepare(
    "UPDATE ai_change_logs SET status = 'APPLIED', summary = ?, before_snapshot_json = ? WHERE id = ?"
  ).bind(summary, beforeSnap, logId).run();
  return { ok: true, summary, revision: newRev };
}

async function rollbackCloudLog(db, logId, tzOffsetMin) {
  const row = await db.prepare("SELECT * FROM ai_change_logs WHERE id = ? LIMIT 1").bind(logId).first();
  if (!row || !row.before_snapshot_json) return { ok: false, message: "未找到可回滚快照" };
  const doc = await loadCloudDoc(db, tzOffsetMin);
  const snap = JSON.parse(row.before_snapshot_json);
  doc.semesters = snap.semesters || doc.semesters;
  doc.timeSlots = snap.timeSlots || doc.timeSlots;
  doc.courses = snap.courses || [];
  doc.overrides = snap.overrides || [];
  const newRev = await saveCloudDoc(db, doc, true);
  await db.prepare("UPDATE ai_change_logs SET status = 'ROLLED_BACK' WHERE id = ?").bind(logId).run();
  return { ok: true, status: "applied", message: `已撤销修改并恢复快照：${row.summary}`, revision: newRev };
}

function buildMutationPreview(doc, action, args, tzOffsetMin) {
  const sem = getActiveSemester(doc);
  switch (action) {
    case "add_course": {
      const c = parseCourseArgs(args, sem, doc.timeSlots, tzOffsetMin);
      const loc = c.location ? ` · ${c.location}` : "";
      return `新增课程《${c.name}》${dayShort(c.dayOfWeek)} 第${c.startSection}-${c.endSection}节 (${c.weekRuleDisplay})${loc}`;
    }
    case "update_course": {
      const target = resolveTargetCourse(doc, args, sem.id);
      if (!target) throw new Error("未找到要修改的课程，请提供 courseId 或 courseName");
      return `修改课程《${target.name}》`;
    }
    case "delete_course": {
      const target = resolveTargetCourse(doc, args, sem.id);
      if (!target) throw new Error("未找到要删除的课程");
      return `删除课程《${target.name}》(${dayShort(target.dayOfWeek)} 第${target.startSection}-${target.endSection}节)`;
    }
    case "batch_upsert_courses": {
      if (!Array.isArray(args.courses)) throw new Error("缺少 courses 数组");
      return `${args.replaceAll ? "覆盖导入" : "批量新增"} ${args.courses.length} 门课程`;
    }
    case "add_course_override": {
      const ov = parseOverrideArgs(doc, args, sem, doc.timeSlots, tzOffsetMin);
      const baseName = ov.overrideName || doc.courses.find((c) => c.id === ov.courseId)?.name || "课程";
      if (ov.overrideType === "CANCEL") return `第${ov.sourceWeek}周停课：《${baseName}》${ov.reason ? ` (${ov.reason})` : ""}`;
      if (ov.overrideType === "RESCHEDULE") return `调课：《${baseName}》第${ov.sourceWeek}周 -> 第${ov.targetWeek}周 ${dayShort(ov.targetDayOfWeek)} 第${ov.targetStartSection}-${ov.targetEndSection}节`;
      return `临时加课：《${baseName}》第${ov.targetWeek}周 ${dayShort(ov.targetDayOfWeek)} 第${ov.targetStartSection}-${ov.targetEndSection}节${ov.overrideLocation ? ` · ${ov.overrideLocation}` : ""}`;
    }
    case "delete_course_override": {
      const id = optInt(args.overrideId) ?? optInt(args.id);
      if (!id) throw new Error("缺少 overrideId");
      return `删除调停课记录 #${id}`;
    }
    case "update_semester":
      return `更新学期设置「${args.name || sem.name}」`;
    case "update_time_slots":
      if (!Array.isArray(args.timeSlots)) throw new Error("缺少 timeSlots 数组");
      return `更新作息时间表（共 ${args.timeSlots.length} 节）`;
    default:
      throw new Error(`未知操作：${action}`);
  }
}

function applyMutationOnDoc(doc, action, args, tzOffsetMin) {
  const sem = getActiveSemester(doc);
  switch (action) {
    case "add_course": {
      const entity = parseCourseArgs(args, sem, doc.timeSlots, tzOffsetMin);
      entity.id = nextEntityId(doc.courses);
      doc.courses.push(entity);
      const loc = entity.location ? ` · ${entity.location}` : "";
      return {
        summary: `新增课程《${entity.name}》${dayShort(entity.dayOfWeek)} 第${entity.startSection}-${entity.endSection}节 (${entity.weekRuleDisplay})${loc}`,
        data: { course: formatCourseOut(entity) },
      };
    }

    case "update_course": {
      const existing = resolveTargetCourse(doc, args, sem.id);
      if (!existing) throw new Error("未找到要修改的课程，请先调用 list_courses 确认 courseId 或 courseName");
      const [sStart, sEnd] = resolveSectionBounds(args, doc.timeSlots, existing.startSection, existing.endSection);
      const dParsed = args.date ? parseFlexibleDate(args.date, tzOffsetMin) : null;
      const newDay = clamp(optInt(args.dayOfWeek) ?? dParsed?.dayOfWeek ?? existing.dayOfWeek, 1, 7);
      const newWeeks = extractWeeksOrNull(args, sem, dParsed) || parseCsvWeeks(existing.weeksCsv);
      Object.assign(existing, {
        name: args.name ? String(args.name).trim() : existing.name,
        teacher: args.teacher !== undefined ? String(args.teacher).trim() : existing.teacher,
        location: args.location !== undefined ? String(args.location).trim() : existing.location,
        dayOfWeek: newDay,
        startSection: sStart,
        endSection: Math.max(sStart, sEnd),
        weeksCsv: newWeeks.join(","),
        weekRuleDisplay: formatWeeksDisplay(newWeeks),
        colorHex: args.colorHex ? String(args.colorHex) : existing.colorHex,
        note: args.note !== undefined ? String(args.note).trim() : existing.note,
        updatedAt: Date.now(),
      });
      return {
        summary: `更新课程《${existing.name}》${dayShort(existing.dayOfWeek)} 第${existing.startSection}-${existing.endSection}节 (${existing.weekRuleDisplay})`,
        data: { course: formatCourseOut(existing) },
      };
    }

    case "delete_course": {
      const existing = resolveTargetCourse(doc, args, sem.id);
      if (!existing) throw new Error("未找到要删除的课程");
      doc.courses = doc.courses.filter((c) => c.id !== existing.id);
      doc.overrides = doc.overrides.filter((o) => o.courseId !== existing.id);
      return {
        summary: `删除课程《${existing.name}》(${dayShort(existing.dayOfWeek)} 第${existing.startSection}-${existing.endSection}节)`,
        data: { deletedCourseId: existing.id },
      };
    }

    case "batch_upsert_courses": {
      if (!Array.isArray(args.courses)) throw new Error("缺少 courses 数组");
      const replaceAll = Boolean(args.replaceAll);
      if (replaceAll) {
        doc.courses = doc.courses.filter((c) => c.semesterId !== sem.id);
        doc.overrides = doc.overrides.filter((o) => o.semesterId !== sem.id);
      }
      let nextId = nextEntityId(doc.courses);
      let count = 0;
      for (const item of args.courses) {
        if (!item || typeof item !== "object") continue;
        const c = parseCourseArgs(item, sem, doc.timeSlots, tzOffsetMin);
        c.id = nextId++;
        doc.courses.push(c);
        count++;
      }
      return {
        summary: `${replaceAll ? "覆盖导入" : "批量添加"} ${count} 门课程`,
        data: { insertedCount: count, replaceAll },
      };
    }

    case "add_course_override": {
      const ov = parseOverrideArgs(doc, args, sem, doc.timeSlots, tzOffsetMin);
      ov.id = nextEntityId(doc.overrides);
      doc.overrides.push(ov);
      const baseName = ov.overrideName || doc.courses.find((c) => c.id === ov.courseId)?.name || "课程";
      let summary;
      if (ov.overrideType === "CANCEL") {
        summary = `第${ov.sourceWeek}周停课：《${baseName}》${ov.reason ? ` (${ov.reason})` : ""}`;
      } else if (ov.overrideType === "RESCHEDULE") {
        summary = `调课：《${baseName}》第${ov.sourceWeek}周 -> 第${ov.targetWeek}周 ${dayShort(ov.targetDayOfWeek)} 第${ov.targetStartSection}-${ov.targetEndSection}节`;
      } else {
        summary = `临时加课：《${baseName}》第${ov.targetWeek}周 ${dayShort(ov.targetDayOfWeek)} 第${ov.targetStartSection}-${ov.targetEndSection}节${ov.overrideLocation ? ` · ${ov.overrideLocation}` : ""}`;
      }
      return { summary, data: { override: ov } };
    }

    case "delete_course_override": {
      const id = optInt(args.overrideId) ?? optInt(args.id);
      const beforeLen = doc.overrides.length;
      doc.overrides = doc.overrides.filter((o) => o.id !== id);
      if (doc.overrides.length === beforeLen) throw new Error(`未找到 ID 为 ${id} 的调停课记录`);
      return { summary: `删除调停课记录 #${id}`, data: { deletedOverrideId: id } };
    }

    case "update_semester": {
      if (args.name) sem.name = String(args.name).trim();
      if (args.totalWeeks) sem.totalWeeks = clamp(Number(args.totalWeeks), 1, 30);
      if (args.startDate) {
        const d = parseFlexibleDate(args.startDate, tzOffsetMin);
        if (!d) throw new Error("startDate 格式错误，应为 YYYY-MM-DD");
        sem.startDateEpochDay = d.epochDay;
      }
      return {
        summary: `更新学期「${sem.name}」（开学 ${epochDayToIso(sem.startDateEpochDay)}，共 ${sem.totalWeeks} 周）`,
        data: { semester: formatSemesterOut(sem) },
      };
    }

    case "update_time_slots": {
      if (!Array.isArray(args.timeSlots)) throw new Error("缺少 timeSlots 数组");
      doc.timeSlots = args.timeSlots.map((s, i) => {
        const start = String(s.startTime || "08:00");
        return {
          section: clamp(optInt(s.section) ?? i + 1, 1, 16),
          startTime: start,
          endTime: String(s.endTime || "08:45"),
          periodGroup: s.periodGroup || (start < "12:30" ? "MORNING" : start < "18:30" ? "AFTERNOON" : "EVENING"),
        };
      }).sort((a, b) => a.section - b.section);
      return { summary: `更新作息时间表（共 ${doc.timeSlots.length} 节）`, data: { slotCount: doc.timeSlots.length } };
    }

    default:
      throw new Error(`未知操作：${action}`);
  }
}

// =============================================================================
// Query Builders (Overview, Week Schedule, Courses, Free Slots)
// =============================================================================

function buildOverviewPayload(doc, tzOffsetMin) {
  const sem = getActiveSemester(doc);
  const now = getLocalDateParts(tzOffsetMin);
  const todayEpoch = toEpochDay(now.year, now.month, now.day);
  const rawWeek = calculateRawWeek(sem, todayEpoch);
  const currentWeek = clamp(rawWeek, 1, Math.max(1, sem.totalWeeks));
  const semCourses = doc.courses.filter((c) => c.semesterId === sem.id);
  const semOverrides = doc.overrides.filter((o) => o.semesterId === sem.id);

  const todayClasses = rawWeek >= 1 && rawWeek <= sem.totalWeeks
    ? resolveWeekItems(rawWeek, semCourses, semOverrides, doc.timeSlots).filter((x) => x.dayOfWeek === now.dayOfWeek)
    : [];

  const tomorrowEpoch = todayEpoch + 1;
  const tomorrowDow = ((now.dayOfWeek) % 7) + 1;
  const tomorrowRawWeek = calculateRawWeek(sem, tomorrowEpoch);
  const tomorrowClasses = tomorrowRawWeek >= 1 && tomorrowRawWeek <= sem.totalWeeks
    ? resolveWeekItems(tomorrowRawWeek, semCourses, semOverrides, doc.timeSlots).filter((x) => x.dayOfWeek === tomorrowDow)
    : [];

  return {
    todayDate: epochDayToIso(todayEpoch),
    todayDayOfWeek: now.dayOfWeek,
    todayWeekdayLabel: dayShort(now.dayOfWeek),
    currentTime: `${pad2(now.hour)}:${pad2(now.minute)}`,
    rawWeekNumber: rawWeek,
    currentWeek,
    cloudRevision: doc.revision,
    activeSemester: formatSemesterOut(sem),
    allSemesters: doc.semesters.map(formatSemesterOut),
    timeSlots: doc.timeSlots,
    totalCourses: semCourses.length,
    totalOverrides: semOverrides.length,
    todayClasses,
    tomorrowClasses,
  };
}

function buildWeekSchedulePayload(doc, weekInput, dateStr, tzOffsetMin) {
  const sem = getActiveSemester(doc);
  const now = getLocalDateParts(tzOffsetMin);
  const todayEpoch = toEpochDay(now.year, now.month, now.day);
  let week;
  if (weekInput != null) {
    week = clamp(weekInput, 1, sem.totalWeeks);
  } else if (dateStr) {
    const d = parseFlexibleDate(dateStr, tzOffsetMin);
    week = clamp(calculateRawWeek(sem, d ? d.epochDay : todayEpoch), 1, sem.totalWeeks);
  } else {
    week = clamp(calculateRawWeek(sem, todayEpoch), 1, sem.totalWeeks);
  }
  const semCourses = doc.courses.filter((c) => c.semesterId === sem.id);
  const semOverrides = doc.overrides.filter((o) => o.semesterId === sem.id);
  const items = resolveWeekItems(week, semCourses, semOverrides, doc.timeSlots).map((item) => ({
    ...item,
    date: epochDayToIso(sem.startDateEpochDay + (week - 1) * 7 + (item.dayOfWeek - 1)),
  }));

  return {
    semesterName: sem.name,
    week,
    startDate: epochDayToIso(sem.startDateEpochDay + (week - 1) * 7),
    endDate: epochDayToIso(sem.startDateEpochDay + (week - 1) * 7 + 6),
    totalClassesInWeek: items.length,
    classes: items,
  };
}

function buildListCoursesPayload(doc, week = null, dayOfWeek = null, keyword = "") {
  const sem = getActiveSemester(doc);
  const kw = String(keyword || "").trim().toLowerCase();
  const filtered = doc.courses.filter((c) => {
    if (c.semesterId !== sem.id) return false;
    if (week != null && !parseCsvWeeks(c.weeksCsv).includes(week)) return false;
    if (dayOfWeek != null && c.dayOfWeek !== dayOfWeek) return false;
    if (kw && !`${c.name} ${c.teacher} ${c.location}`.toLowerCase().includes(kw)) return false;
    return true;
  });
  return {
    semesterName: sem.name,
    count: filtered.length,
    courses: filtered.map(formatCourseOut),
  };
}

function buildFreeSlotsPayload(doc, weekInput, dateStr, dayFilter, minSec, tzOffsetMin) {
  const sem = getActiveSemester(doc);
  const now = getLocalDateParts(tzOffsetMin);
  const todayEpoch = toEpochDay(now.year, now.month, now.day);
  const parsedDate = dateStr ? parseFlexibleDate(dateStr, tzOffsetMin) : null;
  const targetWeek = clamp(
    weekInput ?? (parsedDate ? calculateRawWeek(sem, parsedDate.epochDay) : calculateRawWeek(sem, todayEpoch)),
    1,
    sem.totalWeeks
  );
  const targetDay = dayFilter ?? parsedDate?.dayOfWeek ?? null;
  const semCourses = doc.courses.filter((c) => c.semesterId === sem.id);
  const semOverrides = doc.overrides.filter((o) => o.semesterId === sem.id);
  const weekItems = resolveWeekItems(targetWeek, semCourses, semOverrides, doc.timeSlots);

  const slotMap = new Map(doc.timeSlots.map((s) => [s.section, s]));
  const maxSec = doc.timeSlots.reduce((m, s) => Math.max(m, s.section), 12);
  const days = targetDay != null ? [clamp(targetDay, 1, 7)] : [1, 2, 3, 4, 5, 6, 7];
  const freeSlots = [];

  for (const d of days) {
    const occupied = new Set();
    for (const item of weekItems) {
      if (item.dayOfWeek === d) {
        for (let s = item.startSection; s <= item.endSection; s++) occupied.add(s);
      }
    }
    const isoDate = epochDayToIso(sem.startDateEpochDay + (targetWeek - 1) * 7 + (d - 1));
    let runStart = null;
    for (let s = 1; s <= maxSec + 1; s++) {
      const isFree = s <= maxSec && !occupied.has(s);
      if (isFree && runStart === null) {
        runStart = s;
      } else if (!isFree && runStart !== null) {
        const runEnd = s - 1;
        if (runEnd - runStart + 1 >= Math.max(1, minSec)) {
          freeSlots.push({
            dayOfWeek: d,
            dayLabel: dayShort(d),
            date: isoDate,
            startSection: runStart,
            endSection: runEnd,
            startTime: slotMap.get(runStart)?.startTime || "",
            endTime: slotMap.get(runEnd)?.endTime || "",
          });
        }
        runStart = null;
      }
    }
  }

  return { week: targetWeek, minConsecutiveSections: minSec, freeSlots };
}

function resolveWeekItems(weekNumber, courses, overrides, timeSlots) {
  const slotMap = new Map(timeSlots.map((s) => [s.section, s]));
  const courseById = new Map(courses.map((c) => [c.id, c]));
  const suppressed = new Set(
    overrides
      .filter((o) => o.courseId != null && o.sourceWeek === weekNumber && (o.overrideType === "CANCEL" || o.overrideType === "RESCHEDULE"))
      .map((o) => o.courseId)
  );

  const items = [];
  for (const c of courses) {
    if (parseCsvWeeks(c.weeksCsv).includes(weekNumber) && !suppressed.has(c.id)) {
      items.push({
        courseId: c.id,
        name: c.name,
        teacher: c.teacher || "",
        location: c.location || "",
        dayOfWeek: c.dayOfWeek,
        dayLabel: dayShort(c.dayOfWeek),
        startSection: c.startSection,
        endSection: c.endSection,
        startTime: slotMap.get(c.startSection)?.startTime || "",
        endTime: slotMap.get(c.endSection)?.endTime || "",
        kind: "REGULAR",
        note: c.note || "",
      });
    }
  }

  for (const ov of overrides) {
    if (ov.targetWeek !== weekNumber) continue;
    if (ov.overrideType === "RESCHEDULE" || ov.overrideType === "EXTRA") {
      const base = ov.courseId != null ? courseById.get(ov.courseId) : null;
      items.push({
        ...(ov.courseId != null ? { courseId: ov.courseId } : {}),
        overrideId: ov.id,
        name: ov.overrideName || base?.name || (ov.overrideType === "RESCHEDULE" ? "调课课程" : "临时课程"),
        teacher: ov.overrideTeacher || base?.teacher || "",
        location: ov.overrideLocation || base?.location || "",
        dayOfWeek: ov.targetDayOfWeek,
        dayLabel: dayShort(ov.targetDayOfWeek),
        startSection: ov.targetStartSection,
        endSection: ov.targetEndSection,
        startTime: slotMap.get(ov.targetStartSection)?.startTime || "",
        endTime: slotMap.get(ov.targetEndSection)?.endTime || "",
        kind: ov.overrideType === "RESCHEDULE" ? "RESCHEDULED" : "EXTRA",
        badge: ov.overrideType === "RESCHEDULE" ? "调课" : "临时",
        overrideReason: ov.reason || "",
      });
    }
  }

  return items.sort((a, b) => a.dayOfWeek - b.dayOfWeek || a.startSection - b.startSection);
}

// =============================================================================
// Parsers & Helpers (Natural Dates, Clock Times, Weeks)
// =============================================================================

function getActiveSemester(doc) {
  return doc.semesters.find((s) => s.isActive) || doc.semesters[0];
}

function nextEntityId(list) {
  return list.reduce((max, item) => Math.max(max, Number(item.id || 0)), 0) + 1;
}

function resolveTargetCourse(doc, args, semesterId) {
  const id = optInt(args.courseId) ?? optInt(args.id);
  if (id) return doc.courses.find((c) => c.id === id) || null;
  const q = String(args.courseName || args.matchName || "").trim().toLowerCase();
  if (!q) return null;
  const dayFilter = optInt(args.matchDayOfWeek) ?? optInt(args.sourceDayOfWeek);
  const candidates = doc.courses.filter((c) => c.semesterId === semesterId && (dayFilter == null || c.dayOfWeek === dayFilter));
  return candidates.find((c) => c.name.toLowerCase() === q) ||
    candidates.find((c) => c.name.toLowerCase().includes(q)) ||
    null;
}

function parseCourseArgs(args, sem, slots, tzOffsetMin) {
  const name = String(args.name || "").trim();
  if (!name) throw new Error("缺少课程名称 name");
  const dParsed = args.date ? parseFlexibleDate(args.date, tzOffsetMin) : null;
  const dayOfWeek = optInt(args.dayOfWeek) ?? dParsed?.dayOfWeek;
  if (!dayOfWeek) throw new Error("缺少星期几 dayOfWeek (1-7) 或自然日期 date");
  const [startSection, endSection] = resolveSectionBounds(args, slots, 1, 2);
  const weeks = extractWeeksOrNull(args, sem, dParsed) || range(1, Math.min(sem.totalWeeks, 16));
  return {
    id: 0,
    semesterId: sem.id,
    name,
    teacher: String(args.teacher || "").trim(),
    location: String(args.location || "").trim(),
    dayOfWeek: clamp(dayOfWeek, 1, 7),
    startSection,
    endSection: Math.max(startSection, endSection),
    weeksCsv: weeks.join(","),
    weekRuleDisplay: formatWeeksDisplay(weeks),
    colorHex: String(args.colorHex || "").trim() || colorForName(name),
    note: String(args.note || "").trim(),
    credits: Number(args.credits || 0) || 0,
    updatedAt: Date.now(),
  };
}

function parseOverrideArgs(doc, args, sem, slots, tzOffsetMin) {
  const rawType = String(args.overrideType || args.type || "").toUpperCase();
  let validType;
  if (rawType === "CANCEL" || rawType === "停课") validType = "CANCEL";
  else if (rawType === "RESCHEDULE" || rawType === "调课") validType = "RESCHEDULE";
  else if (["EXTRA", "补课", "临时加课", "TEMP"].includes(rawType)) validType = "EXTRA";
  else throw new Error("overrideType 必须为 CANCEL、RESCHEDULE 或 EXTRA");

  const matched = resolveTargetCourse(doc, args, sem.id);
  if ((validType === "CANCEL" || validType === "RESCHEDULE") && !matched) {
    throw new Error("停课或调课需要提供有效的 courseId 或 courseName");
  }

  const now = getLocalDateParts(tzOffsetMin);
  const todayEpoch = toEpochDay(now.year, now.month, now.day);
  const currentWeek = clamp(calculateRawWeek(sem, todayEpoch), 1, sem.totalWeeks);

  const sourceDate = args.sourceDate ? parseFlexibleDate(args.sourceDate, tzOffsetMin) : null;
  const targetDate = (args.targetDate || args.date) ? parseFlexibleDate(args.targetDate || args.date, tzOffsetMin) : null;

  const sourceWeek = clamp(
    optInt(args.sourceWeek) ??
      (sourceDate ? calculateRawWeek(sem, sourceDate.epochDay) : null) ??
      optInt(args.week) ??
      (targetDate ? calculateRawWeek(sem, targetDate.epochDay) : null) ??
      currentWeek,
    1,
    sem.totalWeeks
  );
  const targetWeek = clamp(
    optInt(args.targetWeek) ?? (targetDate ? calculateRawWeek(sem, targetDate.epochDay) : null) ?? sourceWeek,
    1,
    sem.totalWeeks
  );
  const targetDay = clamp(
    optInt(args.targetDayOfWeek) ?? optInt(args.dayOfWeek) ?? targetDate?.dayOfWeek ?? matched?.dayOfWeek ?? now.dayOfWeek,
    1,
    7
  );
  const [tStart, tEnd] = resolveSectionBounds(
    args,
    slots,
    matched?.startSection || 1,
    matched?.endSection || 2,
    "targetStartSection",
    "targetEndSection"
  );

  const overrideName = String(args.overrideName || args.name || "").trim();
  if (validType === "EXTRA" && !overrideName && !matched) {
    throw new Error("临时加课 (EXTRA) 需要提供课程名称 name / overrideName");
  }

  return {
    id: 0,
    semesterId: sem.id,
    courseId: matched ? matched.id : null,
    overrideType: validType,
    sourceWeek,
    targetWeek,
    targetDayOfWeek: targetDay,
    targetStartSection: tStart,
    targetEndSection: Math.max(tStart, tEnd),
    overrideName,
    overrideTeacher: String(args.overrideTeacher || args.teacher || "").trim(),
    overrideLocation: String(args.overrideLocation || args.location || "").trim(),
    overrideColorHex: String(args.colorHex || "").trim() || matched?.colorHex || colorForName(overrideName),
    reason: String(args.reason || args.note || "").trim(),
    createdAt: Date.now(),
  };
}

function extractWeeksOrNull(args, sem, resolvedDate) {
  if (Array.isArray(args.weeks)) {
    const arr = [...new Set(args.weeks.map(Number).filter((n) => Number.isInteger(n) && n >= 1 && n <= 30))].sort((a, b) => a - b);
    if (arr.length) return arr;
  } else if (typeof args.weeks === "string" && args.weeks.trim()) {
    return parseWeekRule(args.weeks, sem.totalWeeks);
  }
  if (args.weekRule && String(args.weekRule).trim()) {
    return parseWeekRule(String(args.weekRule), sem.totalWeeks);
  }
  const single = optInt(args.week);
  if (single && single >= 1 && single <= 30) return [single];
  if (resolvedDate) return [clamp(calculateRawWeek(sem, resolvedDate.epochDay), 1, sem.totalWeeks)];
  return null;
}

function resolveSectionBounds(args, slots, defStart, defEnd, startKey = "startSection", endKey = "endSection") {
  const sExplicit = optInt(args[startKey]) ?? optInt(args.startSection);
  const eExplicit = optInt(args[endKey]) ?? optInt(args.endSection);
  if (sExplicit != null) {
    const s = clamp(sExplicit, 1, 14);
    const e = clamp(eExplicit ?? s, s, 14);
    return [s, e];
  }
  const sTime = args.startTime ? parseMinutesOfDay(args.startTime) : null;
  const eTime = args.endTime ? parseMinutesOfDay(args.endTime) : null;
  if (sTime != null && slots.length > 0) {
    let bestStart = defStart;
    let bestStartDiff = Infinity;
    for (const slot of slots) {
      const m = parseMinutesOfDay(slot.startTime);
      if (m != null && Math.abs(m - sTime) < bestStartDiff) {
        bestStartDiff = Math.abs(m - sTime);
        bestStart = slot.section;
      }
    }
    let bestEnd = bestStart;
    if (eTime != null) {
      let bestEndDiff = Infinity;
      for (const slot of slots) {
        const m = parseMinutesOfDay(slot.endTime);
        if (m != null && Math.abs(m - eTime) < bestEndDiff) {
          bestEndDiff = Math.abs(m - eTime);
          bestEnd = slot.section;
        }
      }
    }
    return [bestStart, Math.max(bestStart, bestEnd)];
  }
  return [defStart, Math.max(defStart, defEnd)];
}

function parseMinutesOfDay(hhMm) {
  const parts = String(hhMm || "").trim().split(":");
  if (parts.length < 2) return null;
  const h = parseInt(parts[0], 10);
  const m = parseInt(parts[1], 10);
  if (!Number.isFinite(h) || !Number.isFinite(m)) return null;
  return h * 60 + m;
}

function parseWeekRule(rule, maxWeek = 20) {
  const cleaned = String(rule || "")
    .replace(/[，、；;]/g, ",")
    .replace(/[～~—至到]/g, "-")
    .replace(/第/g, "")
    .trim();
  if (!cleaned) return range(1, Math.min(maxWeek, 16));
  const set = new Set();
  for (const part of cleaned.split(",").map((s) => s.trim()).filter(Boolean)) {
    const isOdd = /单|odd/i.test(part);
    const isEven = /双|even/i.test(part);
    const stripped = part.replace(/[^0-9-]/g, "").replace(/^-+|-+$/g, "");
    if (!stripped) continue;
    if (stripped.includes("-")) {
      const [a, b] = stripped.split("-").map((x) => parseInt(x, 10));
      if (Number.isFinite(a) && Number.isFinite(b)) {
        const start = clamp(a, 1, 30);
        const end = clamp(b, start, 30);
        for (let w = start; w <= end; w++) {
          if (isOdd && w % 2 === 1) set.add(w);
          else if (isEven && w % 2 === 0) set.add(w);
          else if (!isOdd && !isEven) set.add(w);
        }
      }
    } else {
      const n = parseInt(stripped, 10);
      if (Number.isFinite(n) && n >= 1 && n <= 30) set.add(n);
    }
  }
  return set.size ? [...set].sort((a, b) => a - b) : range(1, Math.min(maxWeek, 16));
}

function parseCsvWeeks(csv) {
  return [...new Set(String(csv || "").split(",").map((x) => parseInt(x.trim(), 10)).filter((n) => n >= 1 && n <= 30))].sort((a, b) => a - b);
}

function formatWeeksDisplay(weeks) {
  const sorted = [...new Set(weeks.filter((n) => n >= 1 && n <= 30))].sort((a, b) => a - b);
  if (!sorted.length) return "未设周次";
  if (sorted.length === 1) return `第${sorted[0]}周`;
  const allOdd = sorted.every((w) => w % 2 === 1);
  const allEven = sorted.every((w) => w % 2 === 0);
  if ((allOdd || allEven) && sorted.every((w, i) => i === 0 || w - sorted[i - 1] === 2)) {
    return `${sorted[0]}-${sorted[sorted.length - 1]}${allOdd ? "单周" : "双周"}`;
  }
  const segs = [];
  let start = sorted[0], prev = sorted[0];
  for (let i = 1; i < sorted.length; i++) {
    if (sorted[i] === prev + 1) prev = sorted[i];
    else {
      segs.push(start === prev ? `${start}` : `${start}-${prev}`);
      start = prev = sorted[i];
    }
  }
  segs.push(start === prev ? `${start}` : `${start}-${prev}`);
  return `${segs.join(",")}周`;
}

function getLocalDateParts(tzOffsetMin) {
  const shifted = new Date(Date.now() + tzOffsetMin * 60_000);
  const jsDow = shifted.getUTCDay(); // 0=Sun..6=Sat
  return {
    year: shifted.getUTCFullYear(),
    month: shifted.getUTCMonth() + 1,
    day: shifted.getUTCDate(),
    hour: shifted.getUTCHours(),
    minute: shifted.getUTCMinutes(),
    dayOfWeek: jsDow === 0 ? 7 : jsDow,
  };
}

function toEpochDay(y, m, d) {
  return Math.floor(Date.UTC(y, m - 1, d) / 86_400_000);
}

function epochDayToIso(epochDay) {
  const d = new Date(epochDay * 86_400_000);
  return `${d.getUTCFullYear()}-${pad2(d.getUTCMonth() + 1)}-${pad2(d.getUTCDate())}`;
}

function epochDayToDow(epochDay) {
  const jsDow = new Date(epochDay * 86_400_000).getUTCDay();
  return jsDow === 0 ? 7 : jsDow;
}

function parseFlexibleDate(raw, tzOffsetMin) {
  const s = String(raw || "").trim().toLowerCase();
  const now = getLocalDateParts(tzOffsetMin);
  const todayEpoch = toEpochDay(now.year, now.month, now.day);
  let targetEpoch = null;
  if (["today", "今天", "今日"].includes(s)) targetEpoch = todayEpoch;
  else if (["tomorrow", "明天", "明日"].includes(s)) targetEpoch = todayEpoch + 1;
  else if (["day_after_tomorrow", "后天"].includes(s)) targetEpoch = todayEpoch + 2;
  else if (["yesterday", "昨天"].includes(s)) targetEpoch = todayEpoch - 1;
  else {
    const m = s.replace(/\//g, "-").match(/^(\d{4})-(\d{1,2})-(\d{1,2})$/);
    if (m) targetEpoch = toEpochDay(parseInt(m[1], 10), parseInt(m[2], 10), parseInt(m[3], 10));
  }
  if (targetEpoch === null) return null;
  return { epochDay: targetEpoch, dayOfWeek: epochDayToDow(targetEpoch) };
}

function calculateRawWeek(sem, epochDay) {
  const diff = epochDay - Number(sem.startDateEpochDay || 0);
  return diff < 0 ? Math.trunc((diff - 6) / 7) : Math.floor(diff / 7) + 1;
}

function formatSemesterOut(s) {
  return {
    id: s.id,
    name: s.name,
    startDate: epochDayToIso(s.startDateEpochDay),
    totalWeeks: s.totalWeeks,
    isActive: s.isActive,
  };
}

function formatCourseOut(c) {
  return {
    id: c.id,
    name: c.name,
    teacher: c.teacher || "",
    location: c.location || "",
    dayOfWeek: c.dayOfWeek,
    dayLabel: dayShort(c.dayOfWeek),
    startSection: c.startSection,
    endSection: c.endSection,
    weeks: parseCsvWeeks(c.weeksCsv),
    weekRule: c.weekRuleDisplay,
    colorHex: c.colorHex,
    note: c.note || "",
  };
}

function colorForName(name) {
  let h = 0;
  for (let i = 0; i < name.length; i++) h = (h * 31 + name.charCodeAt(i)) | 0;
  return COURSE_PALETTE[Math.abs(h) % COURSE_PALETTE.length];
}

function dayShort(d) {
  return ["", "周一", "周二", "周三", "周四", "周五", "周六", "周日"][d] || `周${d}`;
}

function pad2(n) { return String(n).padStart(2, "0"); }
function clamp(v, min, max) { return Math.min(max, Math.max(min, v)); }
function range(a, b) { const r = []; for (let i = a; i <= b; i++) r.push(i); return r; }
function optInt(v) {
  if (v === null || v === undefined || v === "") return null;
  const n = Number(v);
  return Number.isInteger(n) ? n : null;
}

function verifyAdminSecret(request, url, env) {
  const expected = env.ADMIN_SECRET;
  if (!expected) return false;
  const headerSecret = request.headers.get("X-Admin-Secret");
  if (headerSecret && headerSecret.trim() === expected) return true;
  const token = extractToken(request, url);
  return token === expected;
}

function extractToken(request, url) {
  const auth = request.headers.get("Authorization") || "";
  if (auth.toLowerCase().startsWith("bearer ")) return auth.slice(7).trim();
  const apiKey = request.headers.get("X-API-Key");
  if (apiKey) return apiKey.trim();
  const q = url.searchParams.get("token");
  if (q) return q.trim();
  return "";
}

async function safeReadJson(request) {
  try {
    const text = await request.text();
    if (!text.trim()) return {};
    const obj = JSON.parse(text);
    return obj && typeof obj === "object" ? obj : null;
  } catch {
    return null;
  }
}

function respondOutcome(outcome) {
  const code = outcome.ok ? 200 : outcome.status === "forbidden" ? 403 : 400;
  return jsonResponse(outcome, code);
}

function jsonResponse(obj, status = 200) {
  return new Response(JSON.stringify(obj, null, 2), {
    status,
    headers: { ...CORS_HEADERS, "Content-Type": "application/json; charset=utf-8" },
  });
}

function htmlResponse(html, status = 200) {
  return new Response(html, {
    status,
    headers: { ...CORS_HEADERS, "Content-Type": "text/html; charset=utf-8" },
  });
}

// =============================================================================
// MCP Tool Schemas & OpenAPI 3.1 Spec
// =============================================================================

function buildMcpTools() {
  const p = (type, description) => ({ type, description });
  const schema = (props = {}, required = []) => ({
    type: "object",
    properties: props,
    ...(required.length ? { required } : {}),
  });
  return [
    { name: "get_timetable_overview", description: "获取当前真实日期（UTC+8）、当前教学周次、学期设置、作息时间表以及今天和明天的全部课程。", inputSchema: schema() },
    { name: "get_week_schedule", description: "查询指定教学周或自然日期（today/tomorrow/YYYY-MM-DD）的完整排课（含调停课）。", inputSchema: schema({ week: p("integer", "教学周次"), date: p("string", "自然日期如 today、tomorrow、2026-12-22") }) },
    { name: "list_courses", description: "列出当前学期全部常规课程及其 courseId、周次与地点。", inputSchema: schema({ week: p("integer", "按周次筛选"), dayOfWeek: p("integer", "星期 1-7"), keyword: p("string", "关键词搜索") }) },
    { name: "find_free_slots", description: "查找某周或某天的连续空闲无课节次，避免排课冲突。", inputSchema: schema({ week: p("integer", "周次"), date: p("string", "自然日期"), dayOfWeek: p("integer", "星期 1-7"), minConsecutiveSections: p("integer", "最少连续空闲节数，默认2") }) },
    { name: "list_overrides", description: "列出所有单次停课、调课与临时加课记录。", inputSchema: schema() },
    {
      name: "add_course",
      description: "添加常规周循环课程（支持 dayOfWeek 或自然日期 date、节次或 startTime/endTime 自动换算）。",
      inputSchema: schema({
        name: p("string", "课程名称"), teacher: p("string", "教师"), location: p("string", "教室"),
        dayOfWeek: p("integer", "星期 1-7"), date: p("string", "可选自然日期"),
        startSection: p("integer", "开始节次"), endSection: p("integer", "结束节次"),
        startTime: p("string", "可选开始时间 HH:mm"), endTime: p("string", "可选结束时间 HH:mm"),
        weekRule: p("string", "周次规则如 1-16、1-15单、2-16双"), note: p("string", "备注"),
      }, ["name"]),
    },
    {
      name: "update_course",
      description: "修改已有常规课程（支持按 courseId 或 courseName 匹配）。",
      inputSchema: schema({
        courseId: p("integer", "课程 ID"), courseName: p("string", "按课程名模糊匹配"),
        name: p("string", "新课程名"), teacher: p("string", "新教师"), location: p("string", "新教室"),
        dayOfWeek: p("integer", "新星期"), startSection: p("integer", "开始节次"), endSection: p("integer", "结束节次"),
        weekRule: p("string", "新周次规则"), note: p("string", "新备注"),
      }),
    },
    { name: "delete_course", description: "删除一门常规课程（支持 courseId 或 courseName）。", inputSchema: schema({ courseId: p("integer", "课程 ID"), courseName: p("string", "课程名") }) },
    {
      name: "batch_upsert_courses",
      description: "批量导入多门课程（适合看图识别课表后一次性写入）。",
      inputSchema: schema({ replaceAll: p("boolean", "true 覆盖当前学期，false 追加"), courses: { type: "array", items: { type: "object" }, description: "课程列表" } }, ["courses"]),
    },
    {
      name: "add_course_override",
      description: "添加单次临时变动：停课(CANCEL)、调课(RESCHEDULE)或临时补课(EXTRA)，支持自然日期与时钟时间自动换算。",
      inputSchema: schema({
        overrideType: p("string", "CANCEL | RESCHEDULE | EXTRA"),
        courseId: p("integer", "原课程 ID"), courseName: p("string", "原课程名模糊匹配"),
        sourceWeek: p("integer", "原周次"), sourceDate: p("string", "原日期"),
        targetWeek: p("integer", "目标周次"), targetDate: p("string", "目标日期"), date: p("string", "简写日期"),
        targetDayOfWeek: p("integer", "目标星期 1-7"), targetStartSection: p("integer", "开始节次"), targetEndSection: p("integer", "结束节次"),
        startTime: p("string", "可选时钟开始时间 HH:mm"), endTime: p("string", "可选时钟结束时间 HH:mm"),
        name: p("string", "临时补课名称"), teacher: p("string", "教师"), location: p("string", "教室"), reason: p("string", "变动原因"),
      }, ["overrideType"]),
    },
    { name: "delete_course_override", description: "删除某条调停课记录。", inputSchema: schema({ overrideId: p("integer", "记录 ID") }, ["overrideId"]) },
    { name: "update_semester", description: "更新当前学期名称、第一周周一日期或总周数。", inputSchema: schema({ name: p("string", "学期名"), startDate: p("string", "YYYY-MM-DD"), totalWeeks: p("integer", "总周数") }) },
    { name: "update_time_slots", description: "更新上课作息时间表。", inputSchema: schema({ timeSlots: { type: "array", items: { type: "object" }, description: "节次列表" } }, ["timeSlots"]) },
    { name: "undo_last_ai_change", description: "撤销最近一次生效的 AI 修改，恢复修改前快照。", inputSchema: schema() },
  ];
}

function buildOpenApiSpec(origin) {
  return {
    openapi: "3.1.0",
    info: {
      title: "Sakana AI Timetable Cloud API",
      version: "1.2.0",
      description: "24/7 公网云端大学课程表 API，实时双向同步至手机「课表」App。",
    },
    servers: [{ url: origin }],
    security: [{ bearerAuth: [] }],
    components: {
      securitySchemes: {
        bearerAuth: { type: "http", scheme: "bearer", bearerFormat: "sk-tb-..." },
      },
    },
    paths: {
      "/api/v1/auth/me": { get: { operationId: "verifyAuth", summary: "验证登录身份与权限" } },
      "/api/v1/overview": { get: { operationId: "getTimetableOverview", summary: "获取今日日期、当前周次、作息时间与今日/明日课程" } },
      "/api/v1/week": { get: { operationId: "getWeekSchedule", summary: "查询指定周次或自然日期的排课" } },
      "/api/v1/free-slots": { get: { operationId: "findFreeSlots", summary: "查找连续空闲节次" } },
      "/api/v1/courses": {
        get: { operationId: "listCourses", summary: "列出常规课程" },
        post: { operationId: "addCourse", summary: "添加常规课程" },
      },
      "/api/v1/courses/{id}": {
        put: { operationId: "updateCourse", summary: "修改课程" },
        delete: { operationId: "deleteCourse", summary: "删除课程" },
      },
      "/api/v1/courses/batch": { post: { operationId: "batchUpsertCourses", summary: "批量导入课程" } },
      "/api/v1/overrides": {
        get: { operationId: "listOverrides", summary: "列出调停课与补课" },
        post: { operationId: "addCourseOverride", summary: "添加单次停课/调课/补课" },
      },
      "/api/v1/overrides/{id}": { delete: { operationId: "deleteCourseOverride", summary: "撤销调停课" } },
      "/api/v1/semester": { put: { operationId: "updateSemester", summary: "更新学期配置" } },
      "/api/v1/changes": { get: { operationId: "listAiChanges", summary: "查看审计日志" } },
      "/api/v1/undo": { post: { operationId: "undoLastChange", summary: "撤销最近一次 AI 修改" } },
    },
  };
}

function buildLandingHtml(origin, hasDb, hasSecret) {
  return `<!doctype html>
<html lang="zh-CN">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1"/>
<title>课表 · 云端 AI 中转服务</title>
<style>
  body{font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',sans-serif;background:#f5f5f7;color:#111113;margin:0;padding:32px 18px;}
  .card{max-width:600px;margin:0 auto;background:#fff;border:1px solid rgba(0,0,0,.07);border-radius:24px;padding:28px;box-shadow:0 16px 36px rgba(0,0,0,.06);}
  h1{margin:0 0 8px;font-size:24px;color:#4A777D;}
  .badge{display:inline-block;padding:4px 12px;border-radius:999px;font-size:12px;font-weight:600;margin-right:6px;margin-bottom:14px;}
  .ok{background:#e4f0f2;color:#396166;}
  .warn{background:#ffece9;color:#ff7868;}
  code{background:#f0f2f5;padding:2px 6px;border-radius:6px;font-size:13px;}
  li{margin:8px 0;line-height:1.6;}
  a{color:#4A777D;text-decoration:none;font-weight:600;}
</style>
</head>
<body>
  <div class="card">
    <span class="badge ${hasDb ? "ok" : "warn"}">${hasDb ? "D1 数据库已就绪" : "请绑定 D1 (DB)"}</span>
    <span class="badge ${hasSecret ? "ok" : "warn"}">${hasSecret ? "ADMIN_SECRET 已配置" : "请配置 ADMIN_SECRET"}</span>
    <h1>课表 · Cloud AI Relay</h1>
    <p>24/7 公网云端中转，支持 Muse（奶蛋）、Claude、ChatGPT、Antigravity 等随时读写，手机 App 自动双向同步。</p>
    <ul>
      <li>MCP Streamable HTTP: <code>${origin}/mcp</code></li>
      <li>OpenAPI 3.1 规范: <a href="/openapi.json">${origin}/openapi.json</a></li>
      <li>健康检查: <a href="/api/v1/health">${origin}/api/v1/health</a></li>
    </ul>
  </div>
</body>
</html>`;
}
