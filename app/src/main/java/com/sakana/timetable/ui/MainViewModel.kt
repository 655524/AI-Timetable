package com.sakana.timetable.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sakana.timetable.TimetableApp
import com.sakana.timetable.ai.ImportJsonParser
import com.sakana.timetable.ai.MultimodalAiConfig
import com.sakana.timetable.ai.ParsedCourseDraft
import com.sakana.timetable.data.local.AiChangeLogEntity
import com.sakana.timetable.data.local.AiClientEntity
import com.sakana.timetable.data.local.CourseEntity
import com.sakana.timetable.data.local.CourseOverrideEntity
import com.sakana.timetable.data.local.OverrideType
import com.sakana.timetable.data.local.SemesterEntity
import com.sakana.timetable.data.local.TimeSlotEntity
import com.sakana.timetable.data.prefs.ThemeMode
import com.sakana.timetable.data.prefs.UserPreferences
import com.sakana.timetable.domain.IcsExporter
import com.sakana.timetable.domain.ScheduleResolver
import com.sakana.timetable.domain.TodayStatusSummary
import com.sakana.timetable.domain.WeekParser
import com.sakana.timetable.server.ServerRuntimeState
import com.sakana.timetable.sync.CloudSyncRuntimeState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

data class SmartImportUiState(
    val isLoading: Boolean = false,
    val sourceImagesBase64: List<String> = emptyList(),
    val sourceSummary: String = "",
    val parsedDrafts: List<ParsedCourseDraft> = emptyList(),
    val errorMessage: String? = null,
)

data class MainUiState(
    val isReady: Boolean = false,
    val activeSemester: SemesterEntity? = null,
    val allSemesters: List<SemesterEntity> = emptyList(),
    val timeSlots: List<TimeSlotEntity> = emptyList(),
    val courses: List<CourseEntity> = emptyList(),
    val overrides: List<CourseOverrideEntity> = emptyList(),
    val todaySummary: TodayStatusSummary? = null,
    val currentWeek: Int = 1,
    val aiClients: List<AiClientEntity> = emptyList(),
    val changeLogs: List<AiChangeLogEntity> = emptyList(),
    val pendingLogs: List<AiChangeLogEntity> = emptyList(),
    val serverState: ServerRuntimeState = ServerRuntimeState(),
    val cloudSyncState: CloudSyncRuntimeState = CloudSyncRuntimeState(),
    val prefs: UserPreferences = UserPreferences(),
    val nowDate: LocalDate = LocalDate.now(),
    val nowTime: LocalTime = LocalTime.now(),
)

private data class TimetableCoreBundle(
    val activeSemester: SemesterEntity?,
    val allSemesters: List<SemesterEntity>,
    val timeSlots: List<TimeSlotEntity>,
    val courses: List<CourseEntity>,
    val overrides: List<CourseOverrideEntity>,
)

private data class AiBundle(
    val clients: List<AiClientEntity>,
    val logs: List<AiChangeLogEntity>,
    val pending: List<AiChangeLogEntity>,
    val server: ServerRuntimeState,
    val prefs: UserPreferences,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as TimetableApp
    private val repo = app.repository
    private val prefs = app.preferences
    private val serverManager = app.serverManager
    private val importEngine = app.importEngine
    private val cloudSync = app.cloudSyncEngine
    private var autoPushJob: Job? = null

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private val _importState = MutableStateFlow(SmartImportUiState())
    val importState: StateFlow<SmartImportUiState> = _importState.asStateFlow()

    private val _clockRefreshSignal = MutableStateFlow(0L)

    /**
     * Battery-friendly minute ticker: emits immediately and aligns subsequent emissions to the
     * start of each minute. Automatically stops collecting while app is backgrounded via WhileSubscribed.
     */
    private val minuteClockFlow = combine(
        flow {
            while (true) {
                emit(LocalDateTime.now())
                val nowMs = System.currentTimeMillis()
                val sleepMs = (60_000L - (nowMs % 60_000L) + 150L).coerceIn(1_000L, 61_000L)
                delay(sleepMs)
            }
        },
        _clockRefreshSignal,
    ) { _, _ -> LocalDateTime.now() }

    private val coreFlow = combine(
        repo.activeSemesterFlow,
        repo.semestersFlow,
        repo.timeSlotsFlow,
        repo.activeCoursesFlow,
        repo.activeOverridesFlow,
    ) { activeSem, allSems, slots, courses, overrides ->
        TimetableCoreBundle(activeSem, allSems, slots, courses, overrides)
    }

    private val aiFlow = combine(
        repo.aiClientsFlow,
        repo.changeLogsFlow,
        repo.pendingLogsFlow,
        serverManager.state,
        prefs.preferencesFlow,
    ) { clients, logs, pending, server, userPrefs ->
        AiBundle(clients, logs, pending, server, userPrefs)
    }

    val uiState: StateFlow<MainUiState> = combine(coreFlow, aiFlow, cloudSync.state, minuteClockFlow) { core, ai, cloud, nowDt ->
        val sem = core.activeSemester
        val nowDate = nowDt.toLocalDate()
        val nowTime = nowDt.toLocalTime()
        val curWeek = sem?.let { ScheduleResolver.calculateClampedWeek(it, nowDate) } ?: 1
        val summary = sem?.let {
            ScheduleResolver.buildTodaySummary(it, core.courses, core.overrides, core.timeSlots, today = nowDate, nowTime = nowTime)
        }
        MainUiState(
            isReady = sem != null,
            activeSemester = sem,
            allSemesters = core.allSemesters,
            timeSlots = core.timeSlots,
            courses = core.courses,
            overrides = core.overrides,
            todaySummary = summary,
            currentWeek = curWeek,
            aiClients = ai.clients,
            changeLogs = ai.logs,
            pendingLogs = ai.pending,
            serverState = ai.server,
            cloudSyncState = cloud,
            prefs = ai.prefs,
            nowDate = nowDate,
            nowTime = nowTime,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MainUiState())

    fun refreshClock() {
        _clockRefreshSignal.value = System.currentTimeMillis()
    }

    init {
        viewModelScope.launch {
            repo.ensureInitialized()
            val p = prefs.getSnapshot()
            if (p.cloudSyncEnabled && p.cloudBaseUrl.isNotBlank() && p.cloudAdminSecret.isNotBlank()) {
                cloudSync.syncSmart()
            }
        }
    }

    private fun toast(msg: String) {
        _toastEvents.tryEmit(msg)
    }

    private fun scheduleAutoPush(showSyncToast: Boolean = false) {
        autoPushJob?.cancel()
        autoPushJob = viewModelScope.launch {
            delay(450L)
            val p = prefs.getSnapshot()
            if (p.cloudSyncEnabled && p.cloudBaseUrl.isNotBlank() && p.cloudAdminSecret.isNotBlank()) {
                // Force-push local timetable update (equivalent to auto "保存并首次推送") so external AIs
                // immediately see the newest local/portal-imported schedule without stale cloud overwrites.
                cloudSync.pushLocalToCloud(force = true)
                    .onSuccess { msg ->
                        if (showSyncToast) toast("已自动推送至 Cloudflare 云端（$msg）")
                    }
                    .onFailure { err ->
                        if (showSyncToast) toast("云端自动推送失败：${err.message ?: "请检查网络"}")
                    }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Cloudflare Workers Cloud Sync Actions
    // -------------------------------------------------------------------------

    fun testCloudConnection(baseUrl: String, secret: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            cloudSync.testConnection(baseUrl, secret)
                .onSuccess { onResult(true, it) }
                .onFailure { onResult(false, it.message ?: "连接失败") }
        }
    }

    fun saveCloudSyncConfig(enabled: Boolean, baseUrl: String, secret: String, pushImmediately: Boolean = false) {
        viewModelScope.launch {
            prefs.updateCloudSyncConfig(enabled, baseUrl, secret)
            if (enabled && baseUrl.isNotBlank() && secret.isNotBlank()) {
                if (pushImmediately) {
                    cloudSync.pushLocalToCloud(force = true)
                        .onSuccess { toast(it) }
                        .onFailure { toast(it.message ?: "云端推送失败") }
                } else {
                    cloudSync.syncSmart()
                        .onSuccess { toast(it) }
                        .onFailure { toast(it.message ?: "云端同步失败") }
                }
            } else {
                toast("已保存云端同步设置")
            }
        }
    }

    fun syncCloudNow(silent: Boolean = false) {
        viewModelScope.launch {
            val p = prefs.getSnapshot()
            if (!p.cloudSyncEnabled || p.cloudBaseUrl.isBlank() || p.cloudAdminSecret.isBlank()) {
                if (!silent) toast("请先配置云端同步地址与密钥")
                return@launch
            }
            cloudSync.syncSmart()
                .onSuccess { msg ->
                    if (!silent || msg.contains("拉取最新")) toast(msg)
                }
                .onFailure { err ->
                    if (!silent) toast(err.message ?: "云端同步失败")
                }
        }
    }

    fun pushLocalToCloudForce() {
        viewModelScope.launch {
            cloudSync.pushLocalToCloud(force = true)
                .onSuccess { toast("已将本机课表与 AI 密钥覆盖推送到云端") }
                .onFailure { toast(it.message ?: "推送失败") }
        }
    }

    fun pullCloudToLocalForce() {
        viewModelScope.launch {
            cloudSync.pullCloudToLocal()
                .onSuccess { toast(it) }
                .onFailure { toast(it.message ?: "拉取失败") }
        }
    }

    // -------------------------------------------------------------------------
    // Course & Override Actions
    // -------------------------------------------------------------------------

    fun saveCourse(
        courseId: Long,
        name: String,
        teacher: String,
        location: String,
        dayOfWeek: Int,
        startSection: Int,
        endSection: Int,
        weekRule: String,
        colorHex: String,
        note: String,
    ) {
        viewModelScope.launch {
            val sem = repo.getActiveSemester()
            val weeks = WeekParser.parseRule(weekRule, sem.totalWeeks)
            repo.upsertCourse(
                CourseEntity(
                    id = courseId,
                    semesterId = sem.id,
                    name = name.trim(),
                    teacher = teacher.trim(),
                    location = location.trim(),
                    dayOfWeek = dayOfWeek,
                    startSection = startSection,
                    endSection = endSection.coerceAtLeast(startSection),
                    weeksCsv = WeekParser.toCsv(weeks),
                    weekRuleDisplay = WeekParser.formatWeeks(weeks),
                    colorHex = colorHex,
                    note = note.trim(),
                )
            )
            toast(if (courseId == 0L) "已添加课程《$name》" else "已更新课程《$name》")
            scheduleAutoPush()
        }
    }

    fun deleteCourse(courseId: Long, courseName: String) {
        viewModelScope.launch {
            repo.deleteCourse(courseId)
            toast("已删除课程《$courseName》")
            scheduleAutoPush()
        }
    }

    fun cancelCourseForWeek(course: CourseEntity, week: Int, reason: String) {
        viewModelScope.launch {
            repo.addOverride(
                CourseOverrideEntity(
                    semesterId = course.semesterId,
                    courseId = course.id,
                    overrideType = OverrideType.CANCEL,
                    sourceWeek = week,
                    targetWeek = week,
                    targetDayOfWeek = course.dayOfWeek,
                    targetStartSection = course.startSection,
                    targetEndSection = course.endSection,
                    overrideName = course.name,
                    reason = reason.ifBlank { "本周停课" },
                )
            )
            toast("已设置第${week}周《${course.name}》停课")
            scheduleAutoPush()
        }
    }

    fun rescheduleCourseForWeek(
        course: CourseEntity,
        sourceWeek: Int,
        targetWeek: Int,
        targetDayOfWeek: Int,
        targetStartSection: Int,
        targetEndSection: Int,
        newLocation: String,
        reason: String,
    ) {
        viewModelScope.launch {
            repo.addOverride(
                CourseOverrideEntity(
                    semesterId = course.semesterId,
                    courseId = course.id,
                    overrideType = OverrideType.RESCHEDULE,
                    sourceWeek = sourceWeek,
                    targetWeek = targetWeek,
                    targetDayOfWeek = targetDayOfWeek,
                    targetStartSection = targetStartSection,
                    targetEndSection = targetEndSection.coerceAtLeast(targetStartSection),
                    overrideName = course.name,
                    overrideTeacher = course.teacher,
                    overrideLocation = newLocation.ifBlank { course.location },
                    overrideColorHex = course.colorHex,
                    reason = reason.ifBlank { "临时调课" },
                )
            )
            toast("已将《${course.name}》调至第${targetWeek}周 ${WeekParser.dayOfWeekShort(targetDayOfWeek)} 第${targetStartSection}-${targetEndSection}节")
            scheduleAutoPush()
        }
    }

    fun addExtraClass(
        name: String,
        teacher: String,
        location: String,
        targetWeek: Int,
        dayOfWeek: Int,
        startSection: Int,
        endSection: Int,
        reason: String,
    ) {
        viewModelScope.launch {
            val sem = repo.getActiveSemester()
            repo.addOverride(
                CourseOverrideEntity(
                    semesterId = sem.id,
                    courseId = null,
                    overrideType = OverrideType.EXTRA,
                    sourceWeek = targetWeek,
                    targetWeek = targetWeek,
                    targetDayOfWeek = dayOfWeek,
                    targetStartSection = startSection,
                    targetEndSection = endSection.coerceAtLeast(startSection),
                    overrideName = name.trim(),
                    overrideTeacher = teacher.trim(),
                    overrideLocation = location.trim(),
                    overrideColorHex = "#FF7868",
                    reason = reason.ifBlank { "临时加课" },
                )
            )
            toast("已添加第${targetWeek}周临时课程《$name》")
            scheduleAutoPush()
        }
    }

    fun deleteOverride(overrideId: Long) {
        viewModelScope.launch {
            repo.deleteOverride(overrideId)
            toast("已撤销该条调停课记录")
            scheduleAutoPush()
        }
    }

    // -------------------------------------------------------------------------
    // AI Server & Client Token Actions
    // -------------------------------------------------------------------------

    fun toggleServer(start: Boolean) {
        viewModelScope.launch {
            val port = uiState.value.prefs.serverPort
            if (start) {
                serverManager.requestStart(port)
            } else {
                serverManager.requestStop()
            }
        }
    }

    fun updateServerPort(port: Int) {
        viewModelScope.launch {
            val safePort = port.coerceIn(1024, 65535)
            prefs.setServerPort(safePort)
            if (serverManager.state.value.isRunning) {
                serverManager.requestStart(safePort)
                toast("AI 服务已重启至端口 $safePort")
            } else {
                toast("已保存服务端口 $safePort")
            }
        }
    }

    fun refreshNetworkAddresses() {
        serverManager.refreshAddresses()
        toast("已刷新本机局域网 / Tailscale 地址")
    }

    fun setRequireApprovalForAllAi(require: Boolean) {
        viewModelScope.launch {
            prefs.setRequireApprovalForAllAi(require)
            scheduleAutoPush()
        }
    }

    fun setServerAutoStart(auto: Boolean) {
        viewModelScope.launch { prefs.setServerAutoStart(auto) }
    }

    fun createAiClient(name: String, providerType: String, permission: String) {
        viewModelScope.launch {
            val created = repo.createAiClient(name, providerType, permission)
            toast("已创建 AI 凭据「${created.name}」")
            scheduleAutoPush()
        }
    }

    fun toggleAiClientEnabled(client: AiClientEntity) {
        viewModelScope.launch {
            repo.updateAiClient(client.copy(enabled = !client.enabled))
            scheduleAutoPush()
        }
    }

    fun changeAiClientPermission(client: AiClientEntity, newPermission: String) {
        viewModelScope.launch {
            repo.updateAiClient(client.copy(permission = newPermission))
            toast("已更新「${client.name}」权限")
            scheduleAutoPush()
        }
    }

    fun rotateClientToken(clientId: Long) {
        viewModelScope.launch {
            repo.rotateClientToken(clientId)
            toast("已重新生成访问密钥，旧密钥立即失效")
            scheduleAutoPush()
        }
    }

    fun deleteAiClient(client: AiClientEntity) {
        viewModelScope.launch {
            repo.deleteAiClient(client.id)
            toast("已移除 AI 客户端「${client.name}」")
            scheduleAutoPush()
        }
    }

    fun approvePendingChange(logId: Long) {
        viewModelScope.launch {
            val p = prefs.getSnapshot()
            if (p.cloudSyncEnabled && p.cloudBaseUrl.isNotBlank() && p.cloudAdminSecret.isNotBlank()) {
                cloudSync.handleCloudLogAction("/api/v1/sync/approvals/$logId/approve")
                    .onSuccess { toast("已批准云端修改并同步完成") }
                    .onFailure {
                        repo.approvePendingChange(logId)
                            .onSuccess { s -> toast("已批准生效：$s"); scheduleAutoPush() }
                            .onFailure { e -> toast("批准失败：${e.message}") }
                    }
            } else {
                repo.approvePendingChange(logId)
                    .onSuccess { toast("已批准生效：$it") }
                    .onFailure { toast("批准失败：${it.message}") }
            }
        }
    }

    fun rejectPendingChange(logId: Long) {
        viewModelScope.launch {
            val p = prefs.getSnapshot()
            if (p.cloudSyncEnabled && p.cloudBaseUrl.isNotBlank() && p.cloudAdminSecret.isNotBlank()) {
                cloudSync.handleCloudLogAction("/api/v1/sync/approvals/$logId/reject")
                    .onSuccess { toast("已拒绝云端修改建议") }
                    .onFailure { repo.rejectPendingChange(logId); toast("已拒绝该条 AI 修改建议") }
            } else {
                repo.rejectPendingChange(logId)
                toast("已拒绝该条 AI 修改建议")
            }
        }
    }

    fun rollbackChange(logId: Long) {
        viewModelScope.launch {
            val p = prefs.getSnapshot()
            if (p.cloudSyncEnabled && p.cloudBaseUrl.isNotBlank() && p.cloudAdminSecret.isNotBlank()) {
                cloudSync.handleCloudLogAction("/api/v1/sync/rollback/$logId")
                    .onSuccess { toast("已回滚云端修改并同步本机课表") }
                    .onFailure {
                        if (repo.rollbackChange(logId)) {
                            toast("已一键撤销并恢复修改前课表")
                            scheduleAutoPush()
                        } else {
                            toast("回滚失败，未找到有效快照")
                        }
                    }
            } else if (repo.rollbackChange(logId)) {
                toast("已一键撤销并恢复修改前课表")
            } else {
                toast("回滚失败，未找到有效快照")
            }
        }
    }

    fun clearChangeLogs() {
        viewModelScope.launch {
            repo.clearProcessedLogs()
            toast("已清空历史审计日志")
        }
    }

    // -------------------------------------------------------------------------
    // Dual-Mode Multimodal Smart Import Actions
    // -------------------------------------------------------------------------

    fun saveAiImportConfig(preset: String, baseUrl: String, apiKey: String, model: String) {
        viewModelScope.launch {
            prefs.updateAiImportConfig(preset, baseUrl, apiKey, model)
            toast("已保存 AI 识别配置")
        }
    }

    fun loadImageForImport(uri: Uri) {
        viewModelScope.launch {
            _importState.update { it.copy(isLoading = true, errorMessage = null) }
            importEngine.prepareImageFromUri(uri)
                .onSuccess { prepared ->
                    _importState.update {
                        it.copy(
                            isLoading = false,
                            sourceImagesBase64 = prepared.base64Jpegs,
                            sourceSummary = prepared.sourceDescription,
                        )
                    }
                    toast(prepared.sourceDescription)
                }
                .onFailure { err ->
                    _importState.update { it.copy(isLoading = false, errorMessage = err.message) }
                }
        }
    }

    fun loadPdfForImport(uri: Uri) {
        viewModelScope.launch {
            _importState.update { it.copy(isLoading = true, errorMessage = null) }
            importEngine.preparePdfFromUri(uri)
                .onSuccess { prepared ->
                    _importState.update {
                        it.copy(
                            isLoading = false,
                            sourceImagesBase64 = prepared.base64Jpegs,
                            sourceSummary = prepared.sourceDescription,
                        )
                    }
                    toast(prepared.sourceDescription)
                }
                .onFailure { err ->
                    _importState.update { it.copy(isLoading = false, errorMessage = err.message) }
                }
        }
    }

    fun clearImportSource() {
        _importState.value = SmartImportUiState()
    }

    fun runInAppAiParse(
        preset: String,
        baseUrl: String,
        apiKey: String,
        model: String,
        rawText: String,
    ) {
        viewModelScope.launch {
            prefs.updateAiImportConfig(preset, baseUrl, apiKey, model)
            _importState.update { it.copy(isLoading = true, errorMessage = null) }
            val maxWeek = uiState.value.activeSemester?.totalWeeks ?: 20
            val images = _importState.value.sourceImagesBase64
            val result = importEngine.parseWithAi(
                config = MultimodalAiConfig(preset, baseUrl, apiKey, model),
                rawText = rawText,
                imagesBase64 = images,
                maxWeek = maxWeek,
            )
            result.onSuccess { drafts ->
                _importState.update {
                    it.copy(isLoading = false, parsedDrafts = drafts, errorMessage = null)
                }
                toast("AI 成功解析出 ${drafts.size} 门课程，请确认后导入")
            }.onFailure { err ->
                _importState.update {
                    it.copy(isLoading = false, errorMessage = err.message ?: "解析失败")
                }
            }
        }
    }

    fun parseExternalJson(rawJson: String) {
        val maxWeek = uiState.value.activeSemester?.totalWeeks ?: 20
        ImportJsonParser.parseCoursesFromText(rawJson, maxWeek)
            .onSuccess { drafts ->
                _importState.update { it.copy(parsedDrafts = drafts, errorMessage = null) }
                toast("成功识别 ${drafts.size} 门课程，请预览确认")
            }
            .onFailure { err ->
                _importState.update { it.copy(errorMessage = err.message) }
            }
    }

    fun toggleDraftSelected(tempId: Int) {
        _importState.update { state ->
            state.copy(
                parsedDrafts = state.parsedDrafts.map {
                    if (it.tempId == tempId) it.copy(selected = !it.selected) else it
                }
            )
        }
    }

    fun savePortalUrl(url: String) {
        viewModelScope.launch { prefs.savePortalUrl(url) }
    }

    fun setPortalDesktopMode(desktop: Boolean) {
        viewModelScope.launch { prefs.setPortalDesktopMode(desktop) }
    }

    fun commitPortalImport(
        drafts: List<ParsedCourseDraft>,
        replaceExisting: Boolean,
        detectedSemesterName: String?,
    ) {
        viewModelScope.launch {
            val sem = repo.getActiveSemester()
            if (!detectedSemesterName.isNullOrBlank() && replaceExisting) {
                repo.saveSemester(sem.copy(name = detectedSemesterName), makeActive = true)
            }
            val entities = drafts.map { it.toCourseEntity(sem.id) }
            val count = repo.importCoursesDirect(entities, replaceExisting, "教务系统导课", protocol = "PORTAL")
            toast("已从教务系统成功导入 $count 门课程！")
            scheduleAutoPush(showSyncToast = true)
        }
    }

    fun commitParsedDrafts(replaceExisting: Boolean, sourceLabel: String) {
        viewModelScope.launch {
            val sem = repo.getActiveSemester()
            val selected = _importState.value.parsedDrafts.filter { it.selected }
            if (selected.isEmpty()) {
                toast("请至少勾选一门课程")
                return@launch
            }
            val entities = selected.map { it.toCourseEntity(sem.id) }
            val count = repo.importCoursesDirect(entities, replaceExisting, sourceLabel)
            _importState.value = SmartImportUiState()
            toast("成功导入 $count 门课程！")
            scheduleAutoPush(showSyncToast = true)
        }
    }

    // -------------------------------------------------------------------------
    // Semester, TimeSlots, Export & Display Preferences
    // -------------------------------------------------------------------------

    fun saveSemester(id: Long, name: String, startDate: LocalDate, totalWeeks: Int, makeActive: Boolean = true) {
        viewModelScope.launch {
            repo.saveSemester(
                SemesterEntity(
                    id = id,
                    name = name.trim().ifBlank { "新学期" },
                    startDateEpochDay = startDate.toEpochDay(),
                    totalWeeks = totalWeeks.coerceIn(1, 30),
                    isActive = makeActive,
                ),
                makeActive = makeActive
            )
            toast("已保存学期「$name」")
            scheduleAutoPush()
        }
    }

    fun switchSemester(id: Long) {
        viewModelScope.launch {
            repo.switchActiveSemester(id)
            toast("已切换当前学期")
            scheduleAutoPush()
        }
    }

    fun deleteSemester(id: Long) {
        viewModelScope.launch {
            repo.deleteSemester(id)
            toast("已删除学期")
            scheduleAutoPush()
        }
    }

    fun saveTimeSlots(slots: List<TimeSlotEntity>) {
        viewModelScope.launch {
            repo.replaceTimeSlots(slots)
            toast("已更新作息时间表")
            scheduleAutoPush()
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefs.setThemeMode(mode) }
    }

    fun setShowWeekend(show: Boolean) {
        viewModelScope.launch { prefs.setShowWeekend(show) }
    }

    fun setShowNonCurrentWeek(show: Boolean) {
        viewModelScope.launch { prefs.setShowNonCurrentWeekCourses(show) }
    }

    fun markOnboardingCompleted() {
        viewModelScope.launch { prefs.setOnboardingCompleted(true) }
    }

    fun clearCurrentSemesterCourses() {
        viewModelScope.launch {
            repo.clearActiveSemesterCourses()
            toast("已清空当前学期全部课程（可在 AI 记录中撤销）")
            scheduleAutoPush()
        }
    }

    fun resetDemoCourses() {
        viewModelScope.launch {
            repo.resetToDemoCourses()
            toast("已重置为示例课程表")
            scheduleAutoPush()
        }
    }

    suspend fun buildIcsExportContent(): String? {
        val state = uiState.value
        val sem = state.activeSemester ?: return null
        return IcsExporter.exportSemesterToIcs(sem, state.courses, state.overrides, state.timeSlots)
    }

    suspend fun buildJsonBackupContent(): String = repo.captureSnapshotJson()
}
