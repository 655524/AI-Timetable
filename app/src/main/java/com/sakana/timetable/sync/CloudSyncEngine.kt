package com.sakana.timetable.sync

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.sakana.timetable.data.local.AiChangeLogEntity
import com.sakana.timetable.data.local.AiClientEntity
import com.sakana.timetable.data.local.CourseEntity
import com.sakana.timetable.data.local.CourseOverrideEntity
import com.sakana.timetable.data.local.SemesterEntity
import com.sakana.timetable.data.local.TimeSlotEntity
import com.sakana.timetable.data.prefs.AppPreferences
import com.sakana.timetable.data.repository.CloudSyncBundle
import com.sakana.timetable.data.repository.TimetableRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

data class CloudSyncRuntimeState(
    val isSyncing: Boolean = false,
    val lastMessage: String? = null,
    val lastError: String? = null,
)

data class CloudSyncPushPayload(
    val baseRevision: Long,
    val force: Boolean,
    val requireApprovalForAllAi: Boolean,
    val semesters: List<SemesterEntity>,
    val timeSlots: List<TimeSlotEntity>,
    val courses: List<CourseEntity>,
    val overrides: List<CourseOverrideEntity>,
    val aiClients: List<AiClientEntity>,
)

data class CloudSyncPullResponse(
    val ok: Boolean = false,
    val conflict: Boolean = false,
    val error: String? = null,
    val revision: Long = 0L,
    val updatedAt: Long = 0L,
    val requireApprovalForAllAi: Boolean = false,
    val semesters: List<SemesterEntity> = emptyList(),
    val timeSlots: List<TimeSlotEntity> = emptyList(),
    val courses: List<CourseEntity> = emptyList(),
    val overrides: List<CourseOverrideEntity> = emptyList(),
    val aiClients: List<AiClientEntity> = emptyList(),
    val changeLogs: List<AiChangeLogEntity> = emptyList(),
)

/**
 * Bidirectional Cloudflare Workers + D1 sync client.
 * Keeps local Room database and 24/7 public HTTPS cloud relay in lockstep so Muse / external AIs
 * can read & edit the timetable anytime without phone VPN conflicts.
 */
class CloudSyncEngine(
    private val repo: TimetableRepository,
    private val prefs: AppPreferences,
    baseHttpClient: OkHttpClient,
) {
    private val gson = Gson()
    private val mutex = Mutex()
    private val httpClient = baseHttpClient.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow(CloudSyncRuntimeState())
    val state: StateFlow<CloudSyncRuntimeState> = _state.asStateFlow()

    suspend fun testConnection(rawUrl: String, rawSecret: String): Result<String> = withContext(Dispatchers.IO) {
        val baseUrl = normalizeUrl(rawUrl)
        val secret = rawSecret.trim()
        if (baseUrl.isBlank()) return@withContext Result.failure(IllegalArgumentException("请填写云端 Worker 地址"))
        if (secret.isBlank()) return@withContext Result.failure(IllegalArgumentException("请填写同步密钥 (ADMIN_SECRET)"))

        runCatching {
            val healthReq = Request.Builder().url("$baseUrl/api/v1/health").get().build()
            httpClient.newCall(healthReq).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("健康检查失败 HTTP ${resp.code}")
                val obj = JsonParser.parseString(text).asJsonObject
                val dbReady = obj.get("dbReady")?.asBoolean ?: false
                val secretReady = obj.get("adminSecretConfigured")?.asBoolean ?: false
                if (!dbReady) throw IllegalStateException("Worker 尚未绑定 D1 数据库（变量名须为 DB）")
                if (!secretReady) throw IllegalStateException("Worker 尚未配置环境变量 ADMIN_SECRET")
            }

            val statusReq = Request.Builder()
                .url("$baseUrl/api/v1/sync/status")
                .header("X-Admin-Secret", secret)
                .get()
                .build()
            httpClient.newCall(statusReq).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (resp.code == 401) throw IllegalStateException("同步密钥 (ADMIN_SECRET) 不匹配")
                if (!resp.isSuccessful) throw IllegalStateException("同步验证失败 HTTP ${resp.code}")
                val obj = JsonParser.parseString(text).asJsonObject
                val rev = obj.get("revision")?.asLong ?: 0L
                val courses = obj.get("courseCount")?.asInt ?: 0
                "连接成功！云端版本 #$rev · 已有 $courses 门课"
            }
        }
    }

    /**
     * Smart sync: checks cloud revision; pulls if cloud has newer AI edits, pushes if cloud is empty (rev 0).
     */
    suspend fun syncSmart(): Result<String> = mutex.withLock {
        val p = prefs.getSnapshot()
        if (!p.cloudSyncEnabled || p.cloudBaseUrl.isBlank() || p.cloudAdminSecret.isBlank()) {
            return Result.failure(IllegalStateException("云端同步未开启"))
        }
        _state.update { it.copy(isSyncing = true, lastError = null) }
        return try {
            val baseUrl = normalizeUrl(p.cloudBaseUrl)
            val statusJson = withContext(Dispatchers.IO) {
                val req = Request.Builder()
                    .url("$baseUrl/api/v1/sync/status")
                    .header("X-Admin-Secret", p.cloudAdminSecret)
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) throw IllegalStateException("检查云端状态失败 HTTP ${resp.code}")
                    JsonParser.parseString(text).asJsonObject
                }
            }
            val cloudRev = statusJson.get("revision")?.asLong ?: 0L
            val localRev = p.cloudLastRevision

            val msg = when {
                cloudRev == 0L -> {
                    val newRev = pushInternal(baseUrl, p.cloudAdminSecret, localRev, force = true)
                    "已将本机课表与 AI 密钥初始化同步至云端（#$newRev）"
                }

                cloudRev > localRev -> {
                    val pulledRev = pullInternal(baseUrl, p.cloudAdminSecret)
                    "已从云端拉取最新课表（版本 #$pulledRev）"
                }

                else -> {
                    prefs.updateCloudSyncCheckpoint(cloudRev)
                    "已是最新（云端版本 #$cloudRev）"
                }
            }
            _state.update { it.copy(isSyncing = false, lastMessage = msg, lastError = null) }
            Result.success(msg)
        } catch (e: Exception) {
            val err = e.message ?: "云端同步失败"
            _state.update { it.copy(isSyncing = false, lastError = err) }
            Result.failure(e)
        }
    }

    suspend fun pushLocalToCloud(force: Boolean = false): Result<String> = mutex.withLock {
        val p = prefs.getSnapshot()
        if (!p.cloudSyncEnabled || p.cloudBaseUrl.isBlank() || p.cloudAdminSecret.isBlank()) {
            return Result.failure(IllegalStateException("云端同步未配置"))
        }
        _state.update { it.copy(isSyncing = true, lastError = null) }
        return try {
            val baseUrl = normalizeUrl(p.cloudBaseUrl)
            val newRev = pushInternal(baseUrl, p.cloudAdminSecret, p.cloudLastRevision, force)
            val msg = "已同步至云端（版本 #$newRev）"
            _state.update { it.copy(isSyncing = false, lastMessage = msg, lastError = null) }
            Result.success(msg)
        } catch (e: Exception) {
            val err = e.message ?: "推送失败"
            _state.update { it.copy(isSyncing = false, lastError = err) }
            Result.failure(e)
        }
    }

    suspend fun pullCloudToLocal(): Result<String> = mutex.withLock {
        val p = prefs.getSnapshot()
        if (!p.cloudSyncEnabled || p.cloudBaseUrl.isBlank() || p.cloudAdminSecret.isBlank()) {
            return Result.failure(IllegalStateException("云端同步未配置"))
        }
        _state.update { it.copy(isSyncing = true, lastError = null) }
        return try {
            val baseUrl = normalizeUrl(p.cloudBaseUrl)
            val rev = pullInternal(baseUrl, p.cloudAdminSecret)
            val msg = "已从云端拉取最新课表（版本 #$rev）"
            _state.update { it.copy(isSyncing = false, lastMessage = msg, lastError = null) }
            Result.success(msg)
        } catch (e: Exception) {
            val err = e.message ?: "拉取失败"
            _state.update { it.copy(isSyncing = false, lastError = err) }
            Result.failure(e)
        }
    }

    suspend fun handleCloudLogAction(endpointSuffix: String): Result<String> = mutex.withLock {
        val p = prefs.getSnapshot()
        if (!p.cloudSyncEnabled || p.cloudBaseUrl.isBlank() || p.cloudAdminSecret.isBlank()) {
            return Result.failure(IllegalStateException("云端未启用"))
        }
        val baseUrl = normalizeUrl(p.cloudBaseUrl)
        return try {
            withContext(Dispatchers.IO) {
                val req = Request.Builder()
                    .url("$baseUrl$endpointSuffix")
                    .header("X-Admin-Secret", p.cloudAdminSecret)
                    .post("{}".toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) throw IllegalStateException("云端操作失败 HTTP ${resp.code}: ${text.take(120)}")
                }
            }
            val rev = pullInternal(baseUrl, p.cloudAdminSecret)
            Result.success("云端已更新（版本 #$rev）")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun pullInternal(baseUrl: String, secret: String): Long {
        val pulled = withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("$baseUrl/api/v1/sync/pull")
                .header("X-Admin-Secret", secret)
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("拉取失败 HTTP ${resp.code}")
                gson.fromJson(text, CloudSyncPullResponse::class.java)
            }
        }
        repo.applyCloudBundle(
            CloudSyncBundle(
                semesters = pulled.semesters,
                timeSlots = pulled.timeSlots,
                courses = pulled.courses,
                overrides = pulled.overrides,
                aiClients = pulled.aiClients,
                changeLogs = pulled.changeLogs,
                requireApprovalForAllAi = pulled.requireApprovalForAllAi,
            )
        )
        prefs.updateCloudSyncCheckpoint(pulled.revision)
        return pulled.revision
    }

    private suspend fun pushInternal(baseUrl: String, secret: String, baseRev: Long, force: Boolean): Long {
        val bundle = repo.exportCloudBundle()
        val payload = CloudSyncPushPayload(
            baseRevision = baseRev,
            force = force,
            requireApprovalForAllAi = bundle.requireApprovalForAllAi,
            semesters = bundle.semesters,
            timeSlots = bundle.timeSlots,
            courses = bundle.courses,
            overrides = bundle.overrides,
            aiClients = bundle.aiClients,
        )
        val bodyStr = gson.toJson(payload)
        return withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("$baseUrl/api/v1/sync/push")
                .header("X-Admin-Secret", secret)
                .post(bodyStr.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (resp.code == 409) {
                    // Cloud has newer external AI changes: pull them safely instead of overwriting!
                    val conflictPull = gson.fromJson(text, CloudSyncPullResponse::class.java)
                    if (conflictPull.semesters.isNotEmpty()) {
                        repo.applyCloudBundle(
                            CloudSyncBundle(
                                semesters = conflictPull.semesters,
                                timeSlots = conflictPull.timeSlots,
                                courses = conflictPull.courses,
                                overrides = conflictPull.overrides,
                                aiClients = conflictPull.aiClients,
                                changeLogs = conflictPull.changeLogs,
                                requireApprovalForAllAi = conflictPull.requireApprovalForAllAi,
                            )
                        )
                        prefs.updateCloudSyncCheckpoint(conflictPull.revision)
                        throw IllegalStateException("检测到云端有新的 AI 修改，已优先拉取保留（版本 #${conflictPull.revision}）")
                    }
                }
                if (!resp.isSuccessful) {
                    throw IllegalStateException("推送失败 HTTP ${resp.code}: ${text.take(140)}")
                }
                val obj = JsonParser.parseString(text).asJsonObject
                val rev = obj.get("revision")?.asLong ?: (baseRev + 1)
                prefs.updateCloudSyncCheckpoint(rev)
                rev
            }
        }
    }

    private fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isBlank()) return ""
        return if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }
}
