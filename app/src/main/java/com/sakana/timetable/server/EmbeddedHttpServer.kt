package com.sakana.timetable.server

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.sakana.timetable.BuildConfig
import com.sakana.timetable.data.local.AiClientEntity
import com.sakana.timetable.data.repository.TimetableRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class HttpRequest(
    val method: String,
    val path: String,
    val queryParams: Map<String, String>,
    val headers: Map<String, String>,
    val body: String,
    val remoteIp: String,
)

class SseSession(
    val sessionId: String,
    val client: AiClientEntity,
    val socket: Socket,
    val output: OutputStream,
) {
    @Synchronized
    fun sendEvent(eventName: String, data: String): Boolean {
        return runCatching {
            val payload = "event: $eventName\ndata: $data\n\n".toByteArray(StandardCharsets.UTF_8)
            output.write(payload)
            output.flush()
            true
        }.getOrDefault(false)
    }

    @Synchronized
    fun sendKeepAlive(): Boolean {
        return runCatching {
            output.write(": keepalive\n\n".toByteArray(StandardCharsets.UTF_8))
            output.flush()
            true
        }.getOrDefault(false)
    }

    fun closeQuietly() {
        runCatching { socket.close() }
    }
}

/**
 * Lightweight, zero-bloat coroutine HTTP/1.1 + Dual-Transport MCP + OpenAPI REST server.
 * Supports:
 *  - MCP Streamable HTTP: POST /mcp (and GET/DELETE /mcp)
 *  - MCP Legacy SSE: GET /sse + POST /messages?sessionId=...
 *  - OpenAPI 3.1 Spec: GET /openapi.json
 *  - REST API v1: /api/v1/...
 */
class EmbeddedHttpServer(
    private val port: Int,
    private val repo: TimetableRepository,
    private val onStatsChanged: (sseCount: Int, totalRequests: Int, lastClientName: String?) -> Unit,
) {
    private val mcpHandler = McpHandler(repo)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sseSessions = ConcurrentHashMap<String, SseSession>()
    private val requestCounter = AtomicInteger(0)
    @Volatile
    private var serverSocket: ServerSocket? = null
    @Volatile
    private var acceptJob: Job? = null

    fun start() {
        val ss = ServerSocket().apply {
            reuseAddress = true
            bind(InetSocketAddress("0.0.0.0", port))
        }
        serverSocket = ss

        acceptJob = scope.launch {
            while (isActive && !ss.isClosed) {
                val socket = runCatching { ss.accept() }.getOrNull() ?: break
                launch { handleConnection(socket) }
            }
        }
    }

    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        sseSessions.values.forEach { it.closeQuietly() }
        sseSessions.clear()
        acceptJob?.cancel()
        scope.cancel()
    }

    private suspend fun handleConnection(socket: Socket) {
        var keepOpenForSse = false
        try {
            socket.soTimeout = 30_000
            val input = BufferedInputStream(socket.getInputStream())
            val output = socket.getOutputStream()
            val remoteIp = socket.inetAddress?.hostAddress ?: "unknown"

            val req = readHttpRequest(input, remoteIp) ?: return

            // Handle CORS preflight without auth
            if (req.method.equals("OPTIONS", ignoreCase = true)) {
                writeResponse(output, 204, "No Content", "text/plain; charset=utf-8", "")
                return
            }

            // Public endpoints
            when {
                req.method == "GET" && (req.path == "/" || req.path == "/index.html") -> {
                    val html = buildLandingHtml(req.headers["host"] ?: "localhost:$port")
                    writeResponse(output, 200, "OK", "text/html; charset=utf-8", html)
                    return
                }

                req.method == "GET" && req.path == "/api/v1/health" -> {
                    val sem = repo.getActiveSemester()
                    val json = JsonObject().apply {
                        addProperty("status", "ok")
                        addProperty("app", "课表 (Sakana Timetable)")
                        addProperty("version", BuildConfig.VERSION_NAME)
                        addProperty("activeSemester", sem.name)
                        addProperty("mcpStreamableHttp", "/mcp")
                        addProperty("mcpLegacySse", "/sse")
                        addProperty("openApiSpec", "/openapi.json")
                    }
                    writeJson(output, 200, "OK", json.toString())
                    return
                }

                req.method == "GET" && req.path == "/openapi.json" -> {
                    val host = req.headers["host"] ?: NetworkUtils.primaryBaseUrl(port).removePrefix("http://")
                    val spec = OpenApiSpecBuilder.build("http://$host")
                    writeJson(output, 200, "OK", spec)
                    return
                }
            }

            // Authenticate all MCP and REST endpoints
            val token = extractToken(req)
            val client = repo.authenticateToken(token, req.remoteIp)
            if (client == null) {
                val err = JsonObject().apply {
                    addProperty("ok", false)
                    addProperty("error", "Unauthorized: 请提供有效的 Bearer Token（Header Authorization: Bearer sk-tb-... 或 ?token=...）")
                }
                writeJson(output, 401, "Unauthorized", err.toString())
                return
            }

            val total = requestCounter.incrementAndGet()
            onStatsChanged(sseSessions.size, total, client.name)

            // 1) MCP Legacy SSE Endpoint: GET /sse
            if (req.method == "GET" && req.path == "/sse") {
                keepOpenForSse = true
                handleLegacySse(socket, output, client, token)
                return
            }

            // 2) MCP Legacy SSE Messages Endpoint: POST /messages?sessionId=...
            if (req.method == "POST" && req.path == "/messages") {
                val sessionId = req.queryParams["sessionId"] ?: ""
                val session = sseSessions[sessionId]
                val responseJson = mcpHandler.handleJsonRpc(req.body, client)
                if (session != null && responseJson != null) {
                    session.sendEvent("message", responseJson)
                    writeResponse(output, 202, "Accepted", "text/plain; charset=utf-8", "Accepted")
                } else if (responseJson != null) {
                    writeJson(output, 200, "OK", responseJson)
                } else {
                    writeResponse(output, 202, "Accepted", "text/plain; charset=utf-8", "Accepted")
                }
                return
            }

            // 3) MCP Streamable HTTP Endpoint: /mcp
            if (req.path == "/mcp") {
                when (req.method) {
                    "POST" -> {
                        val sessionId = req.headers["mcp-session-id"] ?: UUID.randomUUID().toString()
                        val responseJson = mcpHandler.handleJsonRpc(req.body, client)
                        if (responseJson == null) {
                            writeResponse(
                                output,
                                202,
                                "Accepted",
                                "application/json; charset=utf-8",
                                "",
                                extraHeaders = mapOf("Mcp-Session-Id" to sessionId)
                            )
                        } else {
                            writeResponse(
                                output,
                                200,
                                "OK",
                                "application/json; charset=utf-8",
                                responseJson,
                                extraHeaders = mapOf("Mcp-Session-Id" to sessionId)
                            )
                        }
                    }

                    "GET" -> {
                        keepOpenForSse = true
                        handleStreamableGetSse(socket, output, client)
                    }

                    "DELETE" -> {
                        writeResponse(output, 200, "OK", "application/json; charset=utf-8", """{"ok":true}""")
                    }

                    else -> writeJson(output, 405, "Method Not Allowed", """{"error":"Method not allowed"}""")
                }
                return
            }

            // 4) REST API v1
            handleRestApi(req, client, output)
        } catch (_: Exception) {
            // Connection dropped or malformed socket; ignore gracefully
        } finally {
            if (!keepOpenForSse) {
                runCatching { socket.close() }
            }
        }
    }

    private suspend fun handleLegacySse(
        socket: Socket,
        output: OutputStream,
        client: AiClientEntity,
        token: String,
    ) {
        socket.soTimeout = 0
        val sessionId = UUID.randomUUID().toString()
        val header = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: text/event-stream; charset=utf-8\r\n")
            append("Cache-Control: no-cache, no-transform\r\n")
            append("Connection: keep-alive\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("\r\n")
        }
        output.write(header.toByteArray(StandardCharsets.UTF_8))
        output.flush()

        val session = SseSession(sessionId, client, socket, output)
        sseSessions[sessionId] = session
        onStatsChanged(sseSessions.size, requestCounter.get(), client.name)

        try {
            val endpointUrl = "/messages?sessionId=$sessionId&token=$token"
            if (!session.sendEvent("endpoint", endpointUrl)) return
            while (!socket.isClosed && scope.isActive) {
                delay(15_000)
                if (!session.sendKeepAlive()) break
            }
        } finally {
            sseSessions.remove(sessionId)
            session.closeQuietly()
            onStatsChanged(sseSessions.size, requestCounter.get(), client.name)
        }
    }

    private suspend fun handleStreamableGetSse(
        socket: Socket,
        output: OutputStream,
        client: AiClientEntity,
    ) {
        socket.soTimeout = 0
        val sessionId = UUID.randomUUID().toString()
        val header = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: text/event-stream; charset=utf-8\r\n")
            append("Cache-Control: no-cache, no-transform\r\n")
            append("Connection: keep-alive\r\n")
            append("Mcp-Session-Id: $sessionId\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Expose-Headers: Mcp-Session-Id\r\n")
            append("\r\n")
        }
        output.write(header.toByteArray(StandardCharsets.UTF_8))
        output.flush()

        val session = SseSession(sessionId, client, socket, output)
        sseSessions[sessionId] = session
        onStatsChanged(sseSessions.size, requestCounter.get(), client.name)
        try {
            while (!socket.isClosed && scope.isActive) {
                delay(15_000)
                if (!session.sendKeepAlive()) break
            }
        } finally {
            sseSessions.remove(sessionId)
            session.closeQuietly()
            onStatsChanged(sseSessions.size, requestCounter.get(), client.name)
        }
    }

    private suspend fun handleRestApi(req: HttpRequest, client: AiClientEntity, output: OutputStream) {
        val path = req.path.trimEnd('/')
        when {
            req.method == "GET" && path == "/api/v1/auth/me" -> {
                val res = JsonObject().apply {
                    addProperty("ok", true)
                    addProperty("clientId", client.id)
                    addProperty("clientName", client.name)
                    addProperty("providerType", client.providerType)
                    addProperty("permission", client.permission)
                }
                writeJson(output, 200, "OK", res.toString())
            }

            req.method == "GET" && path == "/api/v1/overview" -> {
                writeJson(output, 200, "OK", repo.getOverviewJson().toString())
            }

            req.method == "GET" && (path == "/api/v1/week" || path.startsWith("/api/v1/week/")) -> {
                val weekFromPath = path.removePrefix("/api/v1/week").removePrefix("/").toIntOrNull()
                val weekParam = weekFromPath ?: req.queryParams["week"]?.toIntOrNull()
                val dateParam = req.queryParams["date"]
                writeJson(output, 200, "OK", repo.getWeekScheduleJson(weekParam, dateParam).toString())
            }

            req.method == "GET" && path == "/api/v1/free-slots" -> {
                val week = req.queryParams["week"]?.toIntOrNull()
                val date = req.queryParams["date"]
                val dow = req.queryParams["dayOfWeek"]?.toIntOrNull()
                val minSec = req.queryParams["minSections"]?.toIntOrNull() ?: 2
                writeJson(output, 200, "OK", repo.findFreeSlotsJson(week, date, dow, minSec).toString())
            }

            req.method == "GET" && path == "/api/v1/courses" -> {
                val week = req.queryParams["week"]?.toIntOrNull()
                val dow = req.queryParams["dayOfWeek"]?.toIntOrNull()
                val q = req.queryParams["q"] ?: req.queryParams["keyword"]
                writeJson(output, 200, "OK", repo.listCoursesJson(week, dow, q).toString())
            }

            req.method == "POST" && path == "/api/v1/courses" -> {
                val bodyObj = parseJsonBody(req.body) ?: return badJson(output)
                respondOutcome(output, repo.executeAiMutation(client, "REST", "add_course", bodyObj))
            }

            req.method == "POST" && path == "/api/v1/courses/batch" -> {
                val bodyObj = parseJsonBody(req.body) ?: return badJson(output)
                respondOutcome(output, repo.executeAiMutation(client, "REST", "batch_upsert_courses", bodyObj))
            }

            req.method == "PUT" && path.startsWith("/api/v1/courses/") -> {
                val id = path.substringAfterLast("/").toLongOrNull()
                    ?: return writeJson(output, 400, "Bad Request", """{"ok":false,"error":"无效的课程 ID"}""")
                val bodyObj = parseJsonBody(req.body) ?: return badJson(output)
                bodyObj.addProperty("courseId", id)
                respondOutcome(output, repo.executeAiMutation(client, "REST", "update_course", bodyObj))
            }

            req.method == "DELETE" && path.startsWith("/api/v1/courses/") -> {
                val id = path.substringAfterLast("/").toLongOrNull()
                    ?: return writeJson(output, 400, "Bad Request", """{"ok":false,"error":"无效的课程 ID"}""")
                val args = JsonObject().apply { addProperty("courseId", id) }
                respondOutcome(output, repo.executeAiMutation(client, "REST", "delete_course", args))
            }

            req.method == "GET" && path == "/api/v1/overrides" -> {
                writeJson(output, 200, "OK", repo.listOverridesJson().toString())
            }

            req.method == "POST" && path == "/api/v1/overrides" -> {
                val bodyObj = parseJsonBody(req.body) ?: return badJson(output)
                respondOutcome(output, repo.executeAiMutation(client, "REST", "add_course_override", bodyObj))
            }

            req.method == "DELETE" && path.startsWith("/api/v1/overrides/") -> {
                val id = path.substringAfterLast("/").toLongOrNull()
                    ?: return writeJson(output, 400, "Bad Request", """{"ok":false,"error":"无效的记录 ID"}""")
                val args = JsonObject().apply { addProperty("overrideId", id) }
                respondOutcome(output, repo.executeAiMutation(client, "REST", "delete_course_override", args))
            }

            req.method == "PUT" && path == "/api/v1/semester" -> {
                val bodyObj = parseJsonBody(req.body) ?: return badJson(output)
                respondOutcome(output, repo.executeAiMutation(client, "REST", "update_semester", bodyObj))
            }

            req.method == "PUT" && path == "/api/v1/time-slots" -> {
                val bodyObj = parseJsonBody(req.body) ?: return badJson(output)
                respondOutcome(output, repo.executeAiMutation(client, "REST", "update_time_slots", bodyObj))
            }

            req.method == "GET" && path == "/api/v1/changes" -> {
                val limit = req.queryParams["limit"]?.toIntOrNull() ?: 30
                writeJson(output, 200, "OK", repo.listChangeLogsJson(limit).toString())
            }

            req.method == "POST" && path == "/api/v1/undo" -> {
                respondOutcome(output, repo.executeAiMutation(client, "REST", "undo_last_ai_change", JsonObject()))
            }

            else -> {
                writeJson(output, 404, "Not Found", """{"ok":false,"error":"Endpoint not found: ${req.method} $path"}""")
            }
        }
    }

    private fun respondOutcome(output: OutputStream, outcome: com.sakana.timetable.data.repository.AiActionOutcome) {
        val code = when {
            outcome.ok -> 200
            outcome.status == "forbidden" -> 403
            else -> 400
        }
        val statusText = when (code) {
            200 -> "OK"
            403 -> "Forbidden"
            else -> "Bad Request"
        }
        val json = JsonObject().apply {
            addProperty("ok", outcome.ok)
            addProperty("status", outcome.status)
            addProperty("message", outcome.message)
            if (outcome.data.size() > 0) add("data", outcome.data)
        }
        writeJson(output, code, statusText, json.toString())
    }

    private fun badJson(output: OutputStream) {
        writeJson(output, 400, "Bad Request", """{"ok":false,"error":"请求体必须是有效的 JSON 对象"}""")
    }

    private fun parseJsonBody(raw: String): JsonObject? {
        if (raw.isBlank()) return JsonObject()
        return runCatching {
            val el = JsonParser.parseString(raw)
            if (el.isJsonObject) el.asJsonObject else null
        }.getOrNull()
    }

    private fun extractToken(req: HttpRequest): String {
        val auth = req.headers["authorization"] ?: ""
        if (auth.startsWith("Bearer ", ignoreCase = true)) {
            return auth.substring(7).trim()
        }
        val apiKey = req.headers["x-api-key"]
        if (!apiKey.isNullOrBlank()) return apiKey.trim()
        val queryToken = req.queryParams["token"]
        if (!queryToken.isNullOrBlank()) return queryToken.trim()
        return ""
    }

    private fun readHttpRequest(input: BufferedInputStream, remoteIp: String): HttpRequest? {
        val requestLine = readLineCrlf(input) ?: return null
        if (requestLine.isBlank()) return null
        val parts = requestLine.split(" ")
        if (parts.size < 2) return null

        val method = parts[0].uppercase()
        val rawTarget = parts[1]
        val qIdx = rawTarget.indexOf('?')
        val path = if (qIdx >= 0) rawTarget.substring(0, qIdx) else rawTarget
        val queryParams = mutableMapOf<String, String>()
        if (qIdx >= 0 && qIdx + 1 < rawTarget.length) {
            rawTarget.substring(qIdx + 1).split("&").forEach { kv ->
                val eq = kv.indexOf('=')
                if (eq > 0) {
                    val k = decodeUrl(kv.substring(0, eq))
                    val v = decodeUrl(kv.substring(eq + 1))
                    queryParams[k] = v
                }
            }
        }

        val headers = mutableMapOf<String, String>()
        var headerCount = 0
        while (headerCount < 100) {
            val line = readLineCrlf(input) ?: break
            if (line.isEmpty()) break
            headerCount++
            val colon = line.indexOf(':')
            if (colon > 0) {
                val key = line.substring(0, colon).trim().lowercase()
                val value = line.substring(colon + 1).trim()
                headers[key] = value
            }
        }

        val bodyBytes = when {
            headers["transfer-encoding"]?.contains("chunked", ignoreCase = true) == true -> {
                readChunkedBody(input)
            }
            else -> {
                val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 8 * 1024 * 1024) ?: 0
                if (contentLength > 0) readExactBytes(input, contentLength) else ByteArray(0)
            }
        }

        return HttpRequest(
            method = method,
            path = path,
            queryParams = queryParams,
            headers = headers,
            body = String(bodyBytes, StandardCharsets.UTF_8),
            remoteIp = remoteIp,
        )
    }

    private fun readLineCrlf(input: BufferedInputStream): String? {
        val out = ByteArrayOutputStream()
        var any = false
        while (true) {
            val b = input.read()
            if (b == -1) return if (any) out.toString("UTF-8") else null
            any = true
            if (b == '\n'.code) {
                val bytes = out.toByteArray()
                val len = if (bytes.isNotEmpty() && bytes.last() == '\r'.code.toByte()) bytes.size - 1 else bytes.size
                return String(bytes, 0, len, StandardCharsets.UTF_8)
            }
            out.write(b)
            if (out.size() > 65536) break
        }
        return out.toString("UTF-8")
    }

    private fun readExactBytes(input: BufferedInputStream, count: Int): ByteArray {
        val buf = ByteArray(count)
        var read = 0
        while (read < count) {
            val n = input.read(buf, read, count - read)
            if (n <= 0) break
            read += n
        }
        return if (read == count) buf else buf.copyOf(read)
    }

    private fun readChunkedBody(input: BufferedInputStream): ByteArray {
        val out = ByteArrayOutputStream()
        while (true) {
            val sizeLine = readLineCrlf(input)?.trim() ?: break
            val semi = sizeLine.indexOf(';')
            val hex = if (semi >= 0) sizeLine.substring(0, semi).trim() else sizeLine
            val chunkSize = hex.toIntOrNull(16) ?: break
            if (chunkSize == 0) {
                readLineCrlf(input)
                break
            }
            val chunk = readExactBytes(input, chunkSize.coerceAtMost(4 * 1024 * 1024))
            out.write(chunk)
            readLineCrlf(input) // trailing CRLF
            if (out.size() > 8 * 1024 * 1024) break
        }
        return out.toByteArray()
    }

    private fun writeJson(output: OutputStream, code: Int, statusText: String, json: String) {
        writeResponse(output, code, statusText, "application/json; charset=utf-8", json)
    }

    private fun writeResponse(
        output: OutputStream,
        code: Int,
        statusText: String,
        contentType: String,
        body: String,
        extraHeaders: Map<String, String> = emptyMap(),
    ) {
        val bodyBytes = body.toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $code $statusText\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${bodyBytes.size}\r\n")
            append("Connection: close\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Methods: GET, POST, PUT, DELETE, OPTIONS\r\n")
            append("Access-Control-Allow-Headers: Authorization, Content-Type, X-API-Key, Mcp-Session-Id, Accept\r\n")
            append("Access-Control-Expose-Headers: Mcp-Session-Id\r\n")
            extraHeaders.forEach { (k, v) -> append("$k: $v\r\n") }
            append("\r\n")
        }
        output.write(headers.toByteArray(StandardCharsets.UTF_8))
        if (bodyBytes.isNotEmpty()) output.write(bodyBytes)
        output.flush()
    }

    private fun decodeUrl(s: String): String =
        runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)

    private fun buildLandingHtml(host: String): String = """
<!doctype html>
<html lang="zh-CN">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1"/>
<title>课表 · AI MCP & REST 服务</title>
<style>
  body{font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',sans-serif;background:#f3f6f8;color:#172126;margin:0;padding:32px 18px;}
  .card{max-width:620px;margin:0 auto;background:rgba(255,255,255,.82);backdrop-filter:blur(18px);border:1px solid rgba(74,119,125,.18);border-radius:24px;padding:28px;box-shadow:0 16px 40px rgba(23,33,38,.08);}
  h1{margin:0 0 8px;font-size:24px;color:#4A777D;}
  .pill{display:inline-block;padding:4px 12px;border-radius:999px;background:#FF7868;color:#fff;font-size:12px;font-weight:600;margin-bottom:16px;}
  code{background:#e7eff1;padding:2px 6px;border-radius:6px;font-size:13px;}
  li{margin:8px 0;line-height:1.6;}
  a{color:#4A777D;text-decoration:none;font-weight:600;}
</style>
</head>
<body>
  <div class="card">
    <div class="pill">AI 课表服务运行中</div>
    <h1>课表 · Multi-AI MCP & REST</h1>
    <p>支持 Muse、Claude、ChatGPT、Gemini、Antigravity、Cursor 等各家 AI 凭独立 Token 接入并实时修改课表。</p>
    <ul>
      <li>MCP Streamable HTTP: <code>http://$host/mcp</code></li>
      <li>MCP Legacy SSE: <code>http://$host/sse?token=YOUR_TOKEN</code></li>
      <li>OpenAPI 3.1 规范: <a href="/openapi.json">/openapi.json</a></li>
      <li>健康检查: <a href="/api/v1/health">/api/v1/health</a></li>
    </ul>
  </div>
</body>
</html>
""".trimIndent()
}
