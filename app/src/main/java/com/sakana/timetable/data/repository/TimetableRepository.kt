package com.sakana.timetable.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.sakana.timetable.data.local.AiChangeLogEntity
import com.sakana.timetable.data.local.AiClientEntity
import com.sakana.timetable.data.local.AiPermission
import com.sakana.timetable.data.local.ChangeStatus
import com.sakana.timetable.data.local.CourseEntity
import com.sakana.timetable.data.local.CourseOverrideEntity
import com.sakana.timetable.data.local.OverrideType
import com.sakana.timetable.data.local.SemesterEntity
import com.sakana.timetable.data.local.TimeSlotEntity
import com.sakana.timetable.data.local.TimetableDatabase
import com.sakana.timetable.data.prefs.AppPreferences
import com.sakana.timetable.domain.ScheduleResolver
import com.sakana.timetable.domain.WeekParser
import com.sakana.timetable.server.AiNotificationHelper
import com.sakana.timetable.widget.TimetableWidgetUpdater
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

data class SemesterSnapshot(
    val semester: SemesterEntity,
    val timeSlots: List<TimeSlotEntity>,
    val courses: List<CourseEntity>,
    val overrides: List<CourseOverrideEntity>,
)

data class CloudSyncBundle(
    val semesters: List<SemesterEntity>,
    val timeSlots: List<TimeSlotEntity>,
    val courses: List<CourseEntity>,
    val overrides: List<CourseOverrideEntity>,
    val aiClients: List<AiClientEntity>,
    val changeLogs: List<AiChangeLogEntity> = emptyList(),
    val requireApprovalForAllAi: Boolean = false,
)

data class AiActionOutcome(
    val ok: Boolean,
    val status: String, // "applied", "pending_approval", "error", "forbidden"
    val message: String,
    val data: JsonObject = JsonObject(),
    val logId: Long? = null,
)

data class FreeSlotBlock(
    val dayOfWeek: Int,
    val dayLabel: String,
    val date: String,
    val startSection: Int,
    val endSection: Int,
    val startTime: String,
    val endTime: String,
)

class TimetableRepository(
    private val context: Context,
    private val db: TimetableDatabase,
    val preferences: AppPreferences,
) {
    private val gson = Gson()

    val semestersFlow: Flow<List<SemesterEntity>> = db.semesterDao().observeAll()
    val activeSemesterFlow: Flow<SemesterEntity?> = db.semesterDao().observeActive()
    val timeSlotsFlow: Flow<List<TimeSlotEntity>> = db.timeSlotDao().observeAll()
    val aiClientsFlow: Flow<List<AiClientEntity>> = db.aiClientDao().observeAll()
    val changeLogsFlow: Flow<List<AiChangeLogEntity>> = db.aiChangeLogDao().observeRecent()
    val pendingLogsFlow: Flow<List<AiChangeLogEntity>> = db.aiChangeLogDao().observePending()

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeCoursesFlow: Flow<List<CourseEntity>> = activeSemesterFlow.flatMapLatest { sem ->
        if (sem == null) flowOf(emptyList()) else db.courseDao().observeBySemester(sem.id)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeOverridesFlow: Flow<List<CourseOverrideEntity>> = activeSemesterFlow.flatMapLatest { sem ->
        if (sem == null) flowOf(emptyList()) else db.courseOverrideDao().observeBySemester(sem.id)
    }

    suspend fun ensureInitialized() {
        TimetableDatabase.ensureSeeded(db)
    }

    suspend fun getActiveSemester(): SemesterEntity {
        ensureInitialized()
        return db.semesterDao().getActive()
            ?: db.semesterDao().getAll().first()
    }

    suspend fun getTimeSlots(): List<TimeSlotEntity> {
        ensureInitialized()
        return db.timeSlotDao().getAll()
    }

    suspend fun getCoursesForActiveSemester(): List<CourseEntity> {
        val sem = getActiveSemester()
        return db.courseDao().getBySemester(sem.id)
    }

    suspend fun getOverridesForActiveSemester(): List<CourseOverrideEntity> {
        val sem = getActiveSemester()
        return db.courseOverrideDao().getBySemester(sem.id)
    }

    // -------------------------------------------------------------------------
    // Direct user CRUD operations
    // -------------------------------------------------------------------------

    suspend fun upsertCourse(course: CourseEntity): Long {
        val normalizedWeeks = WeekParser.parseCsv(course.weeksCsv).ifEmpty {
            WeekParser.parseRule(course.weekRuleDisplay)
        }
        val fixed = course.copy(
            dayOfWeek = course.dayOfWeek.coerceIn(1, 7),
            startSection = course.startSection.coerceIn(1, 14),
            endSection = course.endSection.coerceIn(course.startSection.coerceIn(1, 14), 14),
            weeksCsv = WeekParser.toCsv(normalizedWeeks),
            weekRuleDisplay = WeekParser.formatWeeks(normalizedWeeks),
            colorHex = course.colorHex.ifBlank { WeekParser.colorForCourseName(course.name) },
            updatedAt = System.currentTimeMillis(),
        )
        val id = if (fixed.id == 0L) {
            db.courseDao().insert(fixed)
        } else {
            db.courseDao().update(fixed)
            fixed.id
        }
        TimetableWidgetUpdater.requestUpdateAll(context)
        return id
    }

    suspend fun deleteCourse(courseId: Long) {
        db.withTransaction {
            db.courseOverrideDao().deleteByCourseId(courseId)
            db.courseDao().deleteById(courseId)
        }
        TimetableWidgetUpdater.requestUpdateAll(context)
    }

    suspend fun addOverride(override: CourseOverrideEntity): Long {
        val id = db.courseOverrideDao().insert(override)
        TimetableWidgetUpdater.requestUpdateAll(context)
        return id
    }

    suspend fun deleteOverride(overrideId: Long) {
        db.courseOverrideDao().deleteById(overrideId)
        TimetableWidgetUpdater.requestUpdateAll(context)
    }

    suspend fun saveSemester(semester: SemesterEntity, makeActive: Boolean = true): Long {
        val resultId = db.withTransaction {
            val id = if (semester.id == 0L) {
                if (makeActive) db.semesterDao().clearActiveFlags()
                db.semesterDao().insert(semester.copy(isActive = makeActive))
            } else {
                db.semesterDao().update(semester)
                if (makeActive) {
                    db.semesterDao().clearActiveFlags()
                    db.semesterDao().setActiveById(semester.id)
                }
                semester.id
            }
            id
        }
        TimetableWidgetUpdater.requestUpdateAll(context)
        return resultId
    }

    suspend fun switchActiveSemester(semesterId: Long) {
        db.withTransaction {
            db.semesterDao().clearActiveFlags()
            db.semesterDao().setActiveById(semesterId)
        }
        TimetableWidgetUpdater.requestUpdateAll(context)
    }

    suspend fun deleteSemester(semesterId: Long) {
        val all = db.semesterDao().getAll()
        if (all.size <= 1) return
        db.withTransaction {
            val wasActive = all.firstOrNull { it.id == semesterId }?.isActive == true
            db.semesterDao().deleteById(semesterId)
            if (wasActive) {
                val next = db.semesterDao().getAll().firstOrNull()
                if (next != null) db.semesterDao().setActiveById(next.id)
            }
        }
    }

    suspend fun replaceTimeSlots(slots: List<TimeSlotEntity>) {
        if (slots.isEmpty()) return
        db.withTransaction {
            db.timeSlotDao().clearAll()
            db.timeSlotDao().upsertAll(slots.sortedBy { it.section })
        }
        TimetableWidgetUpdater.requestUpdateAll(context)
    }

    suspend fun clearActiveSemesterCourses() {
        val sem = getActiveSemester()
        val before = captureSnapshotJson(sem.id)
        db.withTransaction {
            db.courseOverrideDao().deleteBySemester(sem.id)
            db.courseDao().deleteBySemester(sem.id)
        }
        db.aiChangeLogDao().insert(
            AiChangeLogEntity(
                clientName = "手动操作",
                protocol = "USER",
                action = "clear_semester",
                summary = "清空学期「${sem.name}」的全部课程与调课记录",
                status = ChangeStatus.APPLIED,
                beforeSnapshotJson = before,
            )
        )
        TimetableWidgetUpdater.requestUpdateAll(context)
    }

    suspend fun resetToDemoCourses() {
        val sem = getActiveSemester()
        val before = captureSnapshotJson(sem.id)
        val w1to16 = (1..16).toList()
        val wOdd = (1..15 step 2).toList()
        val wEven = (2..16 step 2).toList()
        db.withTransaction {
            db.courseOverrideDao().deleteBySemester(sem.id)
            db.courseDao().deleteBySemester(sem.id)
            db.courseDao().insertAll(
                listOf(
                    CourseEntity(
                        semesterId = sem.id, name = "模拟电子技术", teacher = "寇蔷薇",
                        location = "思齐楼 209", dayOfWeek = 1, startSection = 1, endSection = 2,
                        weeksCsv = WeekParser.toCsv(w1to16), weekRuleDisplay = WeekParser.formatWeeks(w1to16),
                        colorHex = "#4A777D", note = "带万用表与实验报告册", credits = 3.5f
                    ),
                    CourseEntity(
                        semesterId = sem.id, name = "数字电子技术", teacher = "张教授",
                        location = "教三 402", dayOfWeek = 1, startSection = 5, endSection = 6,
                        weeksCsv = WeekParser.toCsv(w1to16), weekRuleDisplay = WeekParser.formatWeeks(w1to16),
                        colorHex = "#5B8DEF", credits = 3.0f
                    ),
                    CourseEntity(
                        semesterId = sem.id, name = "自动控制原理", teacher = "李明远",
                        location = "自动化楼 305", dayOfWeek = 2, startSection = 3, endSection = 4,
                        weeksCsv = WeekParser.toCsv(w1to16), weekRuleDisplay = WeekParser.formatWeeks(w1to16),
                        colorHex = "#FF7868", credits = 4.0f
                    ),
                    CourseEntity(
                        semesterId = sem.id, name = "PLC 顺序控制实验", teacher = "王工",
                        location = "工程实训中心 B204", dayOfWeek = 3, startSection = 5, endSection = 7,
                        weeksCsv = WeekParser.toCsv(wOdd), weekRuleDisplay = WeekParser.formatWeeks(wOdd),
                        colorHex = "#E59853", note = "四节传送带装配流水线实验", credits = 1.5f
                    ),
                    CourseEntity(
                        semesterId = sem.id, name = "概率论与数理统计", teacher = "陈老师",
                        location = "博学楼 108", dayOfWeek = 4, startSection = 1, endSection = 2,
                        weeksCsv = WeekParser.toCsv(w1to16), weekRuleDisplay = WeekParser.formatWeeks(w1to16),
                        colorHex = "#7A74C9", credits = 3.0f
                    ),
                    CourseEntity(
                        semesterId = sem.id, name = "机器人学导论", teacher = "周博士",
                        location = "创新楼 501", dayOfWeek = 5, startSection = 3, endSection = 4,
                        weeksCsv = WeekParser.toCsv(wEven), weekRuleDisplay = WeekParser.formatWeeks(wEven),
                        colorHex = "#4EA584", note = "双周开设", credits = 2.0f
                    ),
                )
            )
        }
        db.aiChangeLogDao().insert(
            AiChangeLogEntity(
                clientName = "手动操作",
                protocol = "USER",
                action = "reset_demo",
                summary = "重置为示例大学课表",
                status = ChangeStatus.APPLIED,
                beforeSnapshotJson = before,
            )
        )
        TimetableWidgetUpdater.requestUpdateAll(context)
    }

    // -------------------------------------------------------------------------
    // AI Clients (Accounts / Tokens)
    // -------------------------------------------------------------------------

    suspend fun createAiClient(name: String, providerType: String, permission: String): AiClientEntity {
        val entity = AiClientEntity(
            name = name.trim().ifBlank { "未命名 AI 客户端" },
            providerType = providerType,
            token = TimetableDatabase.generateSecureToken(),
            permission = permission,
            enabled = true,
        )
        val id = db.aiClientDao().insert(entity)
        return entity.copy(id = id)
    }

    suspend fun updateAiClient(client: AiClientEntity) {
        db.aiClientDao().update(client)
    }

    suspend fun rotateClientToken(clientId: Long): String? {
        val existing = db.aiClientDao().getById(clientId) ?: return null
        val newToken = TimetableDatabase.generateSecureToken()
        db.aiClientDao().update(existing.copy(token = newToken))
        return newToken
    }

    suspend fun deleteAiClient(clientId: Long) {
        db.aiClientDao().deleteById(clientId)
    }

    suspend fun authenticateToken(token: String, clientIp: String?): AiClientEntity? {
        if (token.isBlank()) return null
        val client = db.aiClientDao().findByToken(token.trim()) ?: return null
        if (!client.enabled) return null
        db.aiClientDao().recordUsage(client.id, System.currentTimeMillis(), clientIp)
        return client
    }

    // -------------------------------------------------------------------------
    // Smart Snapshot & JSON Backup
    // -------------------------------------------------------------------------

    suspend fun captureSnapshotJson(semesterId: Long? = null): String {
        val sem = if (semesterId != null) {
            db.semesterDao().getById(semesterId) ?: getActiveSemester()
        } else {
            getActiveSemester()
        }
        val snapshot = SemesterSnapshot(
            semester = sem,
            timeSlots = db.timeSlotDao().getAll(),
            courses = db.courseDao().getBySemester(sem.id),
            overrides = db.courseOverrideDao().getBySemester(sem.id),
        )
        return gson.toJson(snapshot)
    }

    suspend fun exportCloudBundle(): CloudSyncBundle {
        ensureInitialized()
        val p = preferences.getSnapshot()
        return CloudSyncBundle(
            semesters = db.semesterDao().getAll(),
            timeSlots = db.timeSlotDao().getAll(),
            courses = db.courseDao().getAll(),
            overrides = db.courseOverrideDao().getAll(),
            aiClients = db.aiClientDao().getAll(),
            changeLogs = db.aiChangeLogDao().getRecent(80),
            requireApprovalForAllAi = p.requireApprovalForAllAi,
        )
    }

    suspend fun applyCloudBundle(bundle: CloudSyncBundle) {
        if (bundle.semesters.isEmpty()) return
        db.withTransaction {
            db.semesterDao().clearAll()
            db.semesterDao().insertAll(bundle.semesters)
            if (bundle.semesters.none { it.isActive }) {
                db.semesterDao().setActiveById(bundle.semesters.first().id)
            }
            if (bundle.timeSlots.isNotEmpty()) {
                db.timeSlotDao().clearAll()
                db.timeSlotDao().upsertAll(bundle.timeSlots)
            }
            if (bundle.courses.isNotEmpty()) {
                db.courseDao().insertAll(bundle.courses)
            }
            if (bundle.overrides.isNotEmpty()) {
                db.courseOverrideDao().insertAll(bundle.overrides)
            }
            if (bundle.aiClients.isNotEmpty()) {
                db.aiClientDao().clearAll()
                db.aiClientDao().insertAll(bundle.aiClients)
            }
            if (bundle.changeLogs.isNotEmpty()) {
                db.aiChangeLogDao().clearAll()
                db.aiChangeLogDao().insertAll(bundle.changeLogs)
            }
        }
        preferences.setRequireApprovalForAllAi(bundle.requireApprovalForAllAi)
        TimetableWidgetUpdater.requestUpdateAll(context)
    }

    suspend fun importCoursesDirect(
        courses: List<CourseEntity>,
        replaceExisting: Boolean,
        sourceLabel: String,
        protocol: String = "IN_APP_AI",
    ): Int {
        val sem = getActiveSemester()
        val before = captureSnapshotJson(sem.id)
        val normalized = courses.map { c ->
            val weeks = WeekParser.parseCsv(c.weeksCsv).ifEmpty {
                WeekParser.parseRule(c.weekRuleDisplay, sem.totalWeeks)
            }
            c.copy(
                id = 0,
                semesterId = sem.id,
                dayOfWeek = c.dayOfWeek.coerceIn(1, 7),
                startSection = c.startSection.coerceIn(1, 14),
                endSection = c.endSection.coerceIn(c.startSection.coerceIn(1, 14), 14),
                weeksCsv = WeekParser.toCsv(weeks),
                weekRuleDisplay = WeekParser.formatWeeks(weeks),
                colorHex = c.colorHex.ifBlank { WeekParser.colorForCourseName(c.name) },
                updatedAt = System.currentTimeMillis(),
            )
        }
        db.withTransaction {
            if (replaceExisting) {
                db.courseOverrideDao().deleteBySemester(sem.id)
                db.courseDao().deleteBySemester(sem.id)
            }
            db.courseDao().insertAll(normalized)
        }
        val modeText = if (replaceExisting) "覆盖导入" else "追加导入"
        db.aiChangeLogDao().insert(
            AiChangeLogEntity(
                clientName = sourceLabel,
                protocol = protocol,
                action = "import_courses",
                summary = "$modeText ${normalized.size} 门课程",
                status = ChangeStatus.APPLIED,
                beforeSnapshotJson = before,
            )
        )
        TimetableWidgetUpdater.requestUpdateAll(context)
        return normalized.size
    }

    // -------------------------------------------------------------------------
    // Unified AI Action Executor (Used by MCP Server, REST API, and Approvals!)
    // -------------------------------------------------------------------------

    suspend fun getOverviewJson(): JsonObject {
        val sem = getActiveSemester()
        val semesters = db.semesterDao().getAll()
        val slots = db.timeSlotDao().getAll()
        val courses = db.courseDao().getBySemester(sem.id)
        val overrides = db.courseOverrideDao().getBySemester(sem.id)
        val today = LocalDate.now()
        val rawWeek = ScheduleResolver.calculateRawWeek(sem, today)
        val clampedWeek = ScheduleResolver.calculateClampedWeek(sem, today)
        val todaySummary = ScheduleResolver.buildTodaySummary(sem, courses, overrides, slots, today)

        return JsonObject().apply {
            addProperty("todayDate", today.toString())
            addProperty("todayDayOfWeek", today.dayOfWeek.value)
            addProperty("todayWeekdayLabel", WeekParser.dayOfWeekShort(today.dayOfWeek.value))
            addProperty("currentTime", LocalTime.now().withSecond(0).withNano(0).toString())
            addProperty("rawWeekNumber", rawWeek)
            addProperty("currentWeek", clampedWeek)
            add("activeSemester", semesterToJson(sem))
            add("allSemesters", JsonArray().apply { semesters.forEach { add(semesterToJson(it)) } })
            add("timeSlots", JsonArray().apply { slots.forEach { add(timeSlotToJson(it)) } })
            addProperty("totalCourses", courses.size)
            addProperty("totalOverrides", overrides.size)
            add("todayClasses", JsonArray().apply {
                todaySummary.todayItems.forEach { add(resolvedItemToJson(it, slots)) }
            })
            add("tomorrowClasses", JsonArray().apply {
                todaySummary.tomorrowItems.forEach { add(resolvedItemToJson(it, slots)) }
            })
        }
    }

    suspend fun getWeekScheduleJson(weekInput: Int? = null, dateStr: String? = null): JsonObject {
        val sem = getActiveSemester()
        val slots = db.timeSlotDao().getAll()
        val courses = db.courseDao().getBySemester(sem.id)
        val overrides = db.courseOverrideDao().getBySemester(sem.id)

        val resolvedWeek = when {
            weekInput != null -> weekInput.coerceIn(1, sem.totalWeeks)
            !dateStr.isNullOrBlank() -> {
                val d = parseFlexibleDate(dateStr) ?: LocalDate.now()
                ScheduleResolver.calculateClampedWeek(sem, d)
            }
            else -> ScheduleResolver.calculateClampedWeek(sem, LocalDate.now())
        }

        val items = ScheduleResolver.resolveWeek(resolvedWeek, courses, overrides, includeNonCurrentWeek = false)
        val weekStart = ScheduleResolver.dateForWeekAndDay(sem, resolvedWeek, 1)
        val weekEnd = ScheduleResolver.dateForWeekAndDay(sem, resolvedWeek, 7)

        return JsonObject().apply {
            addProperty("semesterName", sem.name)
            addProperty("week", resolvedWeek)
            addProperty("startDate", weekStart.toString())
            addProperty("endDate", weekEnd.toString())
            addProperty("totalClassesInWeek", items.size)
            add("classes", JsonArray().apply {
                items.forEach { item ->
                    val itemDate = ScheduleResolver.dateForWeekAndDay(sem, resolvedWeek, item.dayOfWeek)
                    add(resolvedItemToJson(item, slots).apply {
                        addProperty("date", itemDate.toString())
                    })
                }
            })
        }
    }

    suspend fun listCoursesJson(week: Int? = null, dayOfWeek: Int? = null, keyword: String? = null): JsonObject {
        val sem = getActiveSemester()
        val courses = db.courseDao().getBySemester(sem.id)
        val filtered = courses.filter { c ->
            val matchWeek = week == null || week in WeekParser.parseCsv(c.weeksCsv)
            val matchDay = dayOfWeek == null || c.dayOfWeek == dayOfWeek
            val matchKeyword = keyword.isNullOrBlank() ||
                c.name.contains(keyword, ignoreCase = true) ||
                c.teacher.contains(keyword, ignoreCase = true) ||
                c.location.contains(keyword, ignoreCase = true)
            matchWeek && matchDay && matchKeyword
        }
        return JsonObject().apply {
            addProperty("semesterName", sem.name)
            addProperty("count", filtered.size)
            add("courses", JsonArray().apply { filtered.forEach { add(courseToJson(it)) } })
        }
    }

    suspend fun findFreeSlotsJson(
        weekInput: Int? = null,
        dateStr: String? = null,
        dayOfWeekFilter: Int? = null,
        minConsecutiveSections: Int = 2,
    ): JsonObject {
        val sem = getActiveSemester()
        val slots = db.timeSlotDao().getAll().sortedBy { it.section }
        val courses = db.courseDao().getBySemester(sem.id)
        val overrides = db.courseOverrideDao().getBySemester(sem.id)

        val resolvedDate = dateStr?.let { parseFlexibleDate(it) }
        val targetWeek = weekInput?.coerceIn(1, sem.totalWeeks)
            ?: resolvedDate?.let { ScheduleResolver.calculateClampedWeek(sem, it) }
            ?: ScheduleResolver.calculateClampedWeek(sem, LocalDate.now())
        val targetDay = dayOfWeekFilter ?: resolvedDate?.dayOfWeek?.value

        val weekItems = ScheduleResolver.resolveWeek(targetWeek, courses, overrides, includeNonCurrentWeek = false)
        val maxSec = slots.maxOfOrNull { it.section } ?: 12
        val slotMap = slots.associateBy { it.section }

        val daysToCheck = if (targetDay != null) listOf(targetDay.coerceIn(1, 7)) else (1..7).toList()
        val freeBlocks = mutableListOf<FreeSlotBlock>()

        for (day in daysToCheck) {
            val occupied = weekItems
                .filter { it.dayOfWeek == day }
                .flatMap { it.startSection..it.endSection }
                .toSet()

            var runStart: Int? = null
            val dateForDay = ScheduleResolver.dateForWeekAndDay(sem, targetWeek, day).toString()

            for (sec in 1..(maxSec + 1)) {
                val isFree = sec <= maxSec && sec !in occupied
                if (isFree && runStart == null) {
                    runStart = sec
                } else if (!isFree && runStart != null) {
                    val runEnd = sec - 1
                    if (runEnd - runStart + 1 >= minConsecutiveSections.coerceAtLeast(1)) {
                        freeBlocks.add(
                            FreeSlotBlock(
                                dayOfWeek = day,
                                dayLabel = WeekParser.dayOfWeekShort(day),
                                date = dateForDay,
                                startSection = runStart,
                                endSection = runEnd,
                                startTime = slotMap[runStart]?.startTime ?: "",
                                endTime = slotMap[runEnd]?.endTime ?: "",
                            )
                        )
                    }
                    runStart = null
                }
            }
        }

        return JsonObject().apply {
            addProperty("week", targetWeek)
            addProperty("minConsecutiveSections", minConsecutiveSections)
            add("freeSlots", JsonArray().apply {
                freeBlocks.forEach { b ->
                    add(JsonObject().apply {
                        addProperty("dayOfWeek", b.dayOfWeek)
                        addProperty("dayLabel", b.dayLabel)
                        addProperty("date", b.date)
                        addProperty("startSection", b.startSection)
                        addProperty("endSection", b.endSection)
                        addProperty("startTime", b.startTime)
                        addProperty("endTime", b.endTime)
                    })
                }
            })
        }
    }

    suspend fun listOverridesJson(): JsonObject {
        val sem = getActiveSemester()
        val overrides = db.courseOverrideDao().getBySemester(sem.id)
        return JsonObject().apply {
            addProperty("semesterName", sem.name)
            addProperty("count", overrides.size)
            add("overrides", JsonArray().apply { overrides.forEach { add(overrideToJson(it)) } })
        }
    }

    suspend fun listChangeLogsJson(limit: Int = 30): JsonObject {
        val logs = db.aiChangeLogDao().getRecent(limit.coerceIn(1, 100))
        return JsonObject().apply {
            addProperty("count", logs.size)
            add("changes", JsonArray().apply {
                logs.forEach { log ->
                    add(JsonObject().apply {
                        addProperty("id", log.id)
                        addProperty("clientName", log.clientName)
                        addProperty("protocol", log.protocol)
                        addProperty("action", log.action)
                        addProperty("summary", log.summary)
                        addProperty("status", log.status)
                        addProperty("createdAt", log.createdAt)
                    })
                }
            })
        }
    }

    /**
     * Central permission-checked, auditable, rollback-capable mutation entry point for ALL external AIs
     * (Muse, Claude, ChatGPT, Antigravity, Cursor, REST clients).
     */
    suspend fun executeAiMutation(
        client: AiClientEntity,
        protocol: String,
        action: String,
        args: JsonObject,
    ): AiActionOutcome {
        if (client.permission == AiPermission.READ_ONLY) {
            return AiActionOutcome(
                ok = false,
                status = "forbidden",
                message = "该 AI 客户端「${client.name}」仅拥有只读权限（READ_ONLY），无法修改课表。请在 App 的「AI 接入」页面调整其权限。"
            )
        }

        val prefs = preferences.getSnapshot()
        val requiresApproval = prefs.requireApprovalForAllAi || client.permission == AiPermission.PROPOSE_ONLY

        // Undo is handled directly if allowed
        if (action == "undo_last_ai_change") {
            if (requiresApproval) {
                return AiActionOutcome(
                    ok = false,
                    status = "forbidden",
                    message = "当前处于需人工审批模式，回滚操作请在手机 App 内手动点击撤销。"
                )
            }
            val latest = db.aiChangeLogDao().getLatestRollbackable()
                ?: return AiActionOutcome(ok = false, status = "error", message = "没有可回滚的历史修改记录。")
            val rolledBack = rollbackChange(latest.id)
            return if (rolledBack) {
                AiNotificationHelper.notifyAiChange(context, client.name, "已撤销修改：${latest.summary}", false)
                AiActionOutcome(
                    ok = true,
                    status = "applied",
                    message = "已成功回滚至修改前状态：${latest.summary}",
                    data = JsonObject().apply { addProperty("rolledBackLogId", latest.id) }
                )
            } else {
                AiActionOutcome(ok = false, status = "error", message = "回滚失败，快照无效。")
            }
        }

        // Build human-readable summary preview before deciding pending vs immediate execution
        val previewSummary = runCatching { buildMutationPreview(action, args) }.getOrElse {
            return AiActionOutcome(ok = false, status = "error", message = it.message ?: "参数解析失败")
        }

        if (requiresApproval) {
            val logId = db.aiChangeLogDao().insert(
                AiChangeLogEntity(
                    clientId = client.id,
                    clientName = client.name,
                    protocol = protocol,
                    action = action,
                    summary = previewSummary,
                    status = ChangeStatus.PENDING,
                    payloadJson = args.toString(),
                    beforeSnapshotJson = "",
                )
            )
            AiNotificationHelper.notifyAiChange(context, client.name, previewSummary, isPendingApproval = true)
            return AiActionOutcome(
                ok = true,
                status = "pending_approval",
                message = "已提交修改建议，等待用户在手机端「课表」App 中批准：$previewSummary",
                data = JsonObject().apply {
                    addProperty("proposalId", logId)
                    addProperty("summary", previewSummary)
                },
                logId = logId,
            )
        }

        // Direct READ_WRITE execution with snapshot + audit log
        val sem = getActiveSemester()
        val beforeSnapshot = captureSnapshotJson(sem.id)
        return try {
            val (actualSummary, resultData) = applyMutationNow(action, args)
            val logId = db.aiChangeLogDao().insert(
                AiChangeLogEntity(
                    clientId = client.id,
                    clientName = client.name,
                    protocol = protocol,
                    action = action,
                    summary = actualSummary,
                    status = ChangeStatus.APPLIED,
                    payloadJson = args.toString(),
                    beforeSnapshotJson = beforeSnapshot,
                )
            )
            AiNotificationHelper.notifyAiChange(context, client.name, actualSummary, isPendingApproval = false)
            TimetableWidgetUpdater.requestUpdateAll(context)
            AiActionOutcome(
                ok = true,
                status = "applied",
                message = actualSummary,
                data = resultData,
                logId = logId,
            )
        } catch (e: Exception) {
            AiActionOutcome(
                ok = false,
                status = "error",
                message = e.message ?: "执行修改失败"
            )
        }
    }

    suspend fun approvePendingChange(logId: Long): Result<String> {
        val log = db.aiChangeLogDao().getById(logId) ?: return Result.failure(IllegalArgumentException("记录不存在"))
        if (log.status != ChangeStatus.PENDING) return Result.failure(IllegalStateException("该建议已处理"))
        return try {
            val args = JsonParser.parseString(log.payloadJson).asJsonObject
            val sem = getActiveSemester()
            val beforeSnapshot = captureSnapshotJson(sem.id)
            val (summary, _) = applyMutationNow(log.action, args)
            db.aiChangeLogDao().updateStatusAndSnapshot(logId, ChangeStatus.APPLIED, beforeSnapshot)
            TimetableWidgetUpdater.requestUpdateAll(context)
            Result.success(summary)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun rejectPendingChange(logId: Long) {
        db.aiChangeLogDao().updateStatus(logId, ChangeStatus.REJECTED)
    }

    suspend fun rollbackChange(logId: Long): Boolean {
        val log = db.aiChangeLogDao().getById(logId) ?: return false
        if (log.beforeSnapshotJson.isBlank()) return false
        return try {
            val snap = gson.fromJson(log.beforeSnapshotJson, SemesterSnapshot::class.java) ?: return false
            db.withTransaction {
                val existingSem = db.semesterDao().getById(snap.semester.id)
                if (existingSem != null) {
                    db.semesterDao().update(snap.semester)
                } else {
                    db.semesterDao().insert(snap.semester)
                }
                if (snap.timeSlots.isNotEmpty()) {
                    db.timeSlotDao().clearAll()
                    db.timeSlotDao().upsertAll(snap.timeSlots)
                }
                db.courseOverrideDao().deleteBySemester(snap.semester.id)
                db.courseDao().deleteBySemester(snap.semester.id)
                if (snap.courses.isNotEmpty()) {
                    db.courseDao().insertAll(snap.courses)
                }
                if (snap.overrides.isNotEmpty()) {
                    db.courseOverrideDao().insertAll(snap.overrides)
                }
                db.aiChangeLogDao().updateStatus(logId, ChangeStatus.ROLLED_BACK)
            }
            TimetableWidgetUpdater.requestUpdateAll(context)
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun clearProcessedLogs() {
        db.aiChangeLogDao().clearNonPending()
    }

    // -------------------------------------------------------------------------
    // Internal Mutation Implementation (with Natural Date & Time Resolution!)
    // -------------------------------------------------------------------------

    private suspend fun buildMutationPreview(action: String, args: JsonObject): String {
        val sem = getActiveSemester()
        val slots = db.timeSlotDao().getAll()
        return when (action) {
            "add_course" -> {
                val parsed = parseCourseArgs(args, sem, slots)
                val loc = if (parsed.location.isNotBlank()) " · ${parsed.location}" else ""
                "新增课程《${parsed.name}》${WeekParser.dayOfWeekShort(parsed.dayOfWeek)} 第${parsed.startSection}-${parsed.endSection}节 (${parsed.weekRuleDisplay})$loc"
            }

            "update_course" -> {
                val target = resolveTargetCourse(args, sem.id)
                    ?: throw IllegalArgumentException("未找到要修改的课程，请提供正确的 courseId 或 courseName")
                val newName = args.optString("name").ifBlank { target.name }
                "修改课程《${target.name}》" + if (newName != target.name) " -> 《$newName》" else ""
            }

            "delete_course" -> {
                val target = resolveTargetCourse(args, sem.id)
                    ?: throw IllegalArgumentException("未找到要删除的课程，请提供正确的 courseId 或 courseName")
                "删除课程《${target.name}》(${WeekParser.dayOfWeekShort(target.dayOfWeek)} ${target.startSection}-${target.endSection}节)"
            }

            "batch_upsert_courses" -> {
                val arr = args.getAsJsonArray("courses")
                    ?: throw IllegalArgumentException("缺少 courses 数组")
                val replace = args.optBoolean("replaceAll", false)
                val mode = if (replace) "覆盖导入" else "批量新增"
                "$mode ${arr.size()} 门课程"
            }

            "add_course_override" -> {
                val ov = parseOverrideArgs(args, sem, slots)
                val baseName = ov.overrideName.ifBlank {
                    ov.courseId?.let { db.courseDao().getById(it)?.name } ?: "课程"
                }
                when (ov.overrideType) {
                    OverrideType.CANCEL -> "第${ov.sourceWeek}周停课：《$baseName》" + if (ov.reason.isNotBlank()) " (${ov.reason})" else ""
                    OverrideType.RESCHEDULE -> "调课：《$baseName》第${ov.sourceWeek}周 -> 第${ov.targetWeek}周 ${WeekParser.dayOfWeekShort(ov.targetDayOfWeek)} 第${ov.targetStartSection}-${ov.targetEndSection}节"
                    else -> "临时加课：《$baseName》第${ov.targetWeek}周 ${WeekParser.dayOfWeekShort(ov.targetDayOfWeek)} 第${ov.targetStartSection}-${ov.targetEndSection}节"
                }
            }

            "delete_course_override" -> {
                val id = args.optLong("overrideId") ?: args.optLong("id")
                    ?: throw IllegalArgumentException("缺少 overrideId")
                "删除调停课记录 #$id"
            }

            "update_semester" -> {
                val name = args.optString("name").ifBlank { sem.name }
                "更新学期设置「$name」"
            }

            "update_time_slots" -> {
                val arr = args.getAsJsonArray("timeSlots") ?: throw IllegalArgumentException("缺少 timeSlots")
                "更新作息时间表（共 ${arr.size()} 节）"
            }

            else -> throw IllegalArgumentException("未知的修改操作：$action")
        }
    }

    private suspend fun applyMutationNow(action: String, args: JsonObject): Pair<String, JsonObject> {
        val sem = getActiveSemester()
        val slots = db.timeSlotDao().getAll()

        return when (action) {
            "add_course" -> {
                val entity = parseCourseArgs(args, sem, slots)
                val id = db.courseDao().insert(entity)
                val saved = entity.copy(id = id)
                val loc = if (saved.location.isNotBlank()) " · ${saved.location}" else ""
                val summary = "新增课程《${saved.name}》${WeekParser.dayOfWeekShort(saved.dayOfWeek)} 第${saved.startSection}-${saved.endSection}节 (${saved.weekRuleDisplay})$loc"
                summary to JsonObject().apply { add("course", courseToJson(saved)) }
            }

            "update_course" -> {
                val existing = resolveTargetCourse(args, sem.id)
                    ?: throw IllegalArgumentException("未找到要修改的课程，请先调用 list_courses 确认 courseId 或 courseName")
                val (mappedStart, mappedEnd) = resolveSectionBounds(args, slots, existing.startSection, existing.endSection)
                val dateResolved = args.optString("date").takeIf { it.isNotBlank() }?.let { parseFlexibleDate(it) }
                val newDay = args.optInt("dayOfWeek") ?: dateResolved?.dayOfWeek?.value ?: existing.dayOfWeek
                val newWeeks = extractWeeksOrNull(args, sem, dateResolved) ?: WeekParser.parseCsv(existing.weeksCsv)
                val updated = existing.copy(
                    name = args.optString("name").ifBlank { existing.name },
                    teacher = if (args.has("teacher")) args.optString("teacher") else existing.teacher,
                    location = if (args.has("location")) args.optString("location") else existing.location,
                    dayOfWeek = newDay.coerceIn(1, 7),
                    startSection = mappedStart,
                    endSection = mappedEnd.coerceAtLeast(mappedStart),
                    weeksCsv = WeekParser.toCsv(newWeeks),
                    weekRuleDisplay = WeekParser.formatWeeks(newWeeks),
                    colorHex = args.optString("colorHex").ifBlank { existing.colorHex },
                    note = if (args.has("note")) args.optString("note") else existing.note,
                    credits = args.optFloat("credits") ?: existing.credits,
                    updatedAt = System.currentTimeMillis(),
                )
                db.courseDao().update(updated)
                val summary = "更新课程《${updated.name}》${WeekParser.dayOfWeekShort(updated.dayOfWeek)} 第${updated.startSection}-${updated.endSection}节 (${updated.weekRuleDisplay})"
                summary to JsonObject().apply { add("course", courseToJson(updated)) }
            }

            "delete_course" -> {
                val existing = resolveTargetCourse(args, sem.id)
                    ?: throw IllegalArgumentException("未找到要删除的课程，请提供 courseId 或 courseName")
                db.withTransaction {
                    db.courseOverrideDao().deleteByCourseId(existing.id)
                    db.courseDao().deleteById(existing.id)
                }
                val summary = "删除课程《${existing.name}》(${WeekParser.dayOfWeekShort(existing.dayOfWeek)} 第${existing.startSection}-${existing.endSection}节)"
                summary to JsonObject().apply { addProperty("deletedCourseId", existing.id) }
            }

            "batch_upsert_courses" -> {
                val arr = args.getAsJsonArray("courses")
                    ?: throw IllegalArgumentException("缺少 courses 数组")
                val replaceAll = args.optBoolean("replaceAll", false)
                val entities = arr.map { elem ->
                    parseCourseArgs(elem.asJsonObject, sem, slots)
                }
                val insertedIds = db.withTransaction {
                    if (replaceAll) {
                        db.courseOverrideDao().deleteBySemester(sem.id)
                        db.courseDao().deleteBySemester(sem.id)
                    }
                    db.courseDao().insertAll(entities)
                }
                val mode = if (replaceAll) "覆盖导入" else "批量添加"
                val summary = "$mode ${insertedIds.size} 门课程"
                summary to JsonObject().apply {
                    addProperty("insertedCount", insertedIds.size)
                    addProperty("replaceAll", replaceAll)
                }
            }

            "add_course_override" -> {
                val ov = parseOverrideArgs(args, sem, slots)
                val id = db.courseOverrideDao().insert(ov)
                val saved = ov.copy(id = id)
                val baseName = saved.overrideName.ifBlank {
                    saved.courseId?.let { db.courseDao().getById(it)?.name } ?: "课程"
                }
                val summary = when (saved.overrideType) {
                    OverrideType.CANCEL -> "第${saved.sourceWeek}周停课：《$baseName》" + if (saved.reason.isNotBlank()) " (${saved.reason})" else ""
                    OverrideType.RESCHEDULE -> "调课：《$baseName》第${saved.sourceWeek}周 -> 第${saved.targetWeek}周 ${WeekParser.dayOfWeekShort(saved.targetDayOfWeek)} 第${saved.targetStartSection}-${saved.targetEndSection}节"
                    else -> "临时加课：《$baseName》第${saved.targetWeek}周 ${WeekParser.dayOfWeekShort(saved.targetDayOfWeek)} 第${saved.targetStartSection}-${saved.targetEndSection}节"
                }
                summary to JsonObject().apply { add("override", overrideToJson(saved)) }
            }

            "delete_course_override" -> {
                val id = args.optLong("overrideId") ?: args.optLong("id")
                    ?: throw IllegalArgumentException("缺少 overrideId")
                val affected = db.courseOverrideDao().deleteById(id)
                if (affected == 0) throw IllegalArgumentException("未找到 ID 为 $id 的调停课记录")
                "删除调停课记录 #$id" to JsonObject().apply { addProperty("deletedOverrideId", id) }
            }

            "update_semester" -> {
                val newName = args.optString("name").ifBlank { sem.name }
                val newWeeks = (args.optInt("totalWeeks") ?: sem.totalWeeks).coerceIn(1, 30)
                val newStartDateStr = args.optString("startDate")
                val newEpochDay = if (newStartDateStr.isNotBlank()) {
                    parseFlexibleDate(newStartDateStr)?.toEpochDay()
                        ?: throw IllegalArgumentException("日期格式错误，应为 YYYY-MM-DD")
                } else {
                    sem.startDateEpochDay
                }
                val updated = sem.copy(
                    name = newName,
                    startDateEpochDay = newEpochDay,
                    totalWeeks = newWeeks
                )
                db.semesterDao().update(updated)
                val summary = "更新学期「${updated.name}」（开学 ${LocalDate.ofEpochDay(updated.startDateEpochDay)}，共 ${updated.totalWeeks} 周）"
                summary to JsonObject().apply { add("semester", semesterToJson(updated)) }
            }

            "update_time_slots" -> {
                val arr = args.getAsJsonArray("timeSlots")
                    ?: throw IllegalArgumentException("缺少 timeSlots 数组")
                val newSlots = arr.mapIndexed { idx, el ->
                    val obj = el.asJsonObject
                    val sec = (obj.optInt("section") ?: (idx + 1)).coerceIn(1, 16)
                    val start = obj.optString("startTime").ifBlank { "08:00" }
                    val end = obj.optString("endTime").ifBlank { "08:45" }
                    val group = obj.optString("periodGroup").ifBlank {
                        when {
                            start < "12:30" -> "MORNING"
                            start < "18:30" -> "AFTERNOON"
                            else -> "EVENING"
                        }
                    }
                    TimeSlotEntity(sec, start, end, group)
                }.sortedBy { it.section }
                replaceTimeSlots(newSlots)
                "更新作息时间表（共 ${newSlots.size} 节）" to JsonObject().apply {
                    addProperty("slotCount", newSlots.size)
                }
            }

            else -> throw IllegalArgumentException("未知的修改操作：$action")
        }
    }

    private suspend fun resolveTargetCourse(args: JsonObject, semesterId: Long): CourseEntity? {
        val id = args.optLong("courseId") ?: args.optLong("id")
        if (id != null && id > 0) {
            return db.courseDao().getById(id)
        }
        val queryName = args.optString("courseName").ifBlank { args.optString("matchName") }
        if (queryName.isBlank()) return null
        val courses = db.courseDao().getBySemester(semesterId)
        val dayFilter = args.optInt("matchDayOfWeek") ?: args.optInt("sourceDayOfWeek")
        val exact = courses.filter {
            it.name.equals(queryName, ignoreCase = true) && (dayFilter == null || it.dayOfWeek == dayFilter)
        }
        if (exact.isNotEmpty()) return exact.first()
        val fuzzy = courses.filter {
            it.name.contains(queryName, ignoreCase = true) && (dayFilter == null || it.dayOfWeek == dayFilter)
        }
        return fuzzy.firstOrNull()
    }

    private fun parseCourseArgs(
        args: JsonObject,
        sem: SemesterEntity,
        slots: List<TimeSlotEntity>,
    ): CourseEntity {
        val name = args.optString("name").trim()
        if (name.isBlank()) throw IllegalArgumentException("缺少课程名称 name")

        val dateResolved = args.optString("date").takeIf { it.isNotBlank() }?.let { parseFlexibleDate(it) }
        val dayOfWeek = (args.optInt("dayOfWeek") ?: dateResolved?.dayOfWeek?.value)
            ?.coerceIn(1, 7)
            ?: throw IllegalArgumentException("缺少星期几 dayOfWeek (1-7) 或具体日期 date (YYYY-MM-DD)")

        val (startSec, endSec) = resolveSectionBounds(args, slots, defaultStart = 1, defaultEnd = 2)
        val weeks = extractWeeksOrNull(args, sem, dateResolved)
            ?: (1..sem.totalWeeks.coerceAtMost(16)).toList()

        return CourseEntity(
            semesterId = sem.id,
            name = name,
            teacher = args.optString("teacher").trim(),
            location = args.optString("location").trim(),
            dayOfWeek = dayOfWeek,
            startSection = startSec,
            endSection = endSec.coerceAtLeast(startSec),
            weeksCsv = WeekParser.toCsv(weeks),
            weekRuleDisplay = WeekParser.formatWeeks(weeks),
            colorHex = args.optString("colorHex").ifBlank { WeekParser.colorForCourseName(name) },
            note = args.optString("note").trim(),
            credits = args.optFloat("credits") ?: 0f,
            updatedAt = System.currentTimeMillis(),
        )
    }

    private suspend fun parseOverrideArgs(
        args: JsonObject,
        sem: SemesterEntity,
        slots: List<TimeSlotEntity>,
    ): CourseOverrideEntity {
        val type = args.optString("overrideType").ifBlank { args.optString("type") }.uppercase()
        val validType = when (type) {
            "CANCEL", "停课" -> OverrideType.CANCEL
            "RESCHEDULE", "调课" -> OverrideType.RESCHEDULE
            "EXTRA", "补课", "临时加课", "TEMP" -> OverrideType.EXTRA
            else -> throw IllegalArgumentException("overrideType 必须为 CANCEL（停课）、RESCHEDULE（调课）或 EXTRA（临时加课）")
        }

        val matchedCourse = resolveTargetCourse(args, sem.id)
        if ((validType == OverrideType.CANCEL || validType == OverrideType.RESCHEDULE) && matchedCourse == null) {
            throw IllegalArgumentException("停课或调课需要提供有效的 courseId 或 courseName")
        }

        val sourceDate = args.optString("sourceDate").takeIf { it.isNotBlank() }?.let { parseFlexibleDate(it) }
        val targetDate = (args.optString("targetDate").ifBlank { args.optString("date") })
            .takeIf { it.isNotBlank() }?.let { parseFlexibleDate(it) }

        val currentWeek = ScheduleResolver.calculateClampedWeek(sem, LocalDate.now())
        val sourceWeek = (args.optInt("sourceWeek")
            ?: sourceDate?.let { ScheduleResolver.calculateClampedWeek(sem, it) }
            ?: args.optInt("week")
            ?: targetDate?.let { ScheduleResolver.calculateClampedWeek(sem, it) }
            ?: currentWeek).coerceIn(1, sem.totalWeeks)

        val targetWeek = (args.optInt("targetWeek")
            ?: targetDate?.let { ScheduleResolver.calculateClampedWeek(sem, it) }
            ?: sourceWeek).coerceIn(1, sem.totalWeeks)

        val targetDay = (args.optInt("targetDayOfWeek")
            ?: args.optInt("dayOfWeek")
            ?: targetDate?.dayOfWeek?.value
            ?: matchedCourse?.dayOfWeek
            ?: LocalDate.now().dayOfWeek.value).coerceIn(1, 7)

        val defaultStart = matchedCourse?.startSection ?: 1
        val defaultEnd = matchedCourse?.endSection ?: 2
        val (tStart, tEnd) = resolveSectionBounds(
            args,
            slots,
            defaultStart = defaultStart,
            defaultEnd = defaultEnd,
            startKey = "targetStartSection",
            endKey = "targetEndSection",
        )

        val overrideName = args.optString("overrideName").ifBlank { args.optString("name") }
        if (validType == OverrideType.EXTRA && overrideName.isBlank() && matchedCourse == null) {
            throw IllegalArgumentException("临时加课（EXTRA）需要提供课程名称 name / overrideName")
        }

        return CourseOverrideEntity(
            semesterId = sem.id,
            courseId = matchedCourse?.id,
            overrideType = validType,
            sourceWeek = sourceWeek,
            targetWeek = targetWeek,
            targetDayOfWeek = targetDay,
            targetStartSection = tStart,
            targetEndSection = tEnd.coerceAtLeast(tStart),
            overrideName = overrideName,
            overrideTeacher = args.optString("overrideTeacher").ifBlank { args.optString("teacher") },
            overrideLocation = args.optString("overrideLocation").ifBlank { args.optString("location") },
            overrideColorHex = args.optString("colorHex").ifBlank {
                matchedCourse?.colorHex ?: WeekParser.colorForCourseName(overrideName)
            },
            reason = args.optString("reason").ifBlank { args.optString("note") },
        )
    }

    private fun extractWeeksOrNull(
        args: JsonObject,
        sem: SemesterEntity,
        resolvedDate: LocalDate?,
    ): List<Int>? {
        // Explicit array: "weeks": [1,2,3]
        if (args.has("weeks")) {
            val el = args.get("weeks")
            if (el.isJsonArray) {
                val list = el.asJsonArray.mapNotNull { runCatching { it.asInt }.getOrNull() }
                    .filter { it in 1..sem.totalWeeks.coerceAtLeast(25) }
                    .distinct()
                    .sorted()
                if (list.isNotEmpty()) return list
            } else if (el.isJsonPrimitive) {
                return WeekParser.parseRule(el.asString, sem.totalWeeks)
            }
        }
        val rule = args.optString("weekRule")
        if (rule.isNotBlank()) {
            return WeekParser.parseRule(rule, sem.totalWeeks)
        }
        val singleWeek = args.optInt("week")
        if (singleWeek != null && singleWeek in 1..30) {
            return listOf(singleWeek)
        }
        if (resolvedDate != null) {
            val w = ScheduleResolver.calculateClampedWeek(sem, resolvedDate)
            return listOf(w)
        }
        return null
    }

    /**
     * Resolves class section bounds from either explicit section numbers OR natural clock times
     * like startTime="14:00", endTime="15:40"!
     */
    private fun resolveSectionBounds(
        args: JsonObject,
        slots: List<TimeSlotEntity>,
        defaultStart: Int,
        defaultEnd: Int,
        startKey: String = "startSection",
        endKey: String = "endSection",
    ): Pair<Int, Int> {
        val explicitStart = args.optInt(startKey) ?: args.optInt("startSection")
        val explicitEnd = args.optInt(endKey) ?: args.optInt("endSection")
        if (explicitStart != null) {
            val s = explicitStart.coerceIn(1, 14)
            val e = (explicitEnd ?: s).coerceIn(s, 14)
            return s to e
        }

        val startTimeStr = args.optString("startTime")
        val endTimeStr = args.optString("endTime")
        if (startTimeStr.isNotBlank() && slots.isNotEmpty()) {
            val startT = ScheduleResolver.parseLocalTime(startTimeStr)
            val endT = if (endTimeStr.isNotBlank()) ScheduleResolver.parseLocalTime(endTimeStr) else null
            if (startT != null) {
                val bestStart = slots.minByOrNull { slot ->
                    val st = ScheduleResolver.parseLocalTime(slot.startTime) ?: LocalTime.MIN
                    kotlin.math.abs(ChronoUnit.MINUTES.between(st, startT))
                }?.section ?: defaultStart
                val bestEnd = if (endT != null) {
                    slots.minByOrNull { slot ->
                        val et = ScheduleResolver.parseLocalTime(slot.endTime) ?: LocalTime.MAX
                        kotlin.math.abs(ChronoUnit.MINUTES.between(et, endT))
                    }?.section ?: bestStart
                } else {
                    bestStart
                }
                return bestStart to bestEnd.coerceAtLeast(bestStart)
            }
        }
        return defaultStart to defaultEnd.coerceAtLeast(defaultStart)
    }

    fun parseFlexibleDate(raw: String): LocalDate? {
        val s = raw.trim().lowercase()
        val today = LocalDate.now()
        return when (s) {
            "today", "今天", "今日" -> today
            "tomorrow", "明天", "明日" -> today.plusDays(1)
            "day_after_tomorrow", "后天" -> today.plusDays(2)
            "yesterday", "昨天" -> today.minusDays(1)
            else -> runCatching { LocalDate.parse(s.replace("/", "-")) }.getOrNull()
        }
    }

    // -------------------------------------------------------------------------
    // JSON Serialization Helpers
    // -------------------------------------------------------------------------

    private fun semesterToJson(s: SemesterEntity) = JsonObject().apply {
        addProperty("id", s.id)
        addProperty("name", s.name)
        addProperty("startDate", LocalDate.ofEpochDay(s.startDateEpochDay).toString())
        addProperty("totalWeeks", s.totalWeeks)
        addProperty("isActive", s.isActive)
    }

    private fun timeSlotToJson(t: TimeSlotEntity) = JsonObject().apply {
        addProperty("section", t.section)
        addProperty("startTime", t.startTime)
        addProperty("endTime", t.endTime)
        addProperty("periodGroup", t.periodGroup)
    }

    private fun courseToJson(c: CourseEntity) = JsonObject().apply {
        addProperty("id", c.id)
        addProperty("name", c.name)
        addProperty("teacher", c.teacher)
        addProperty("location", c.location)
        addProperty("dayOfWeek", c.dayOfWeek)
        addProperty("dayLabel", WeekParser.dayOfWeekShort(c.dayOfWeek))
        addProperty("startSection", c.startSection)
        addProperty("endSection", c.endSection)
        add("weeks", JsonArray().apply { WeekParser.parseCsv(c.weeksCsv).forEach { add(it) } })
        addProperty("weekRule", c.weekRuleDisplay)
        addProperty("colorHex", c.colorHex)
        addProperty("note", c.note)
        addProperty("credits", c.credits)
    }

    private fun overrideToJson(o: CourseOverrideEntity) = JsonObject().apply {
        addProperty("id", o.id)
        if (o.courseId != null) addProperty("courseId", o.courseId)
        addProperty("overrideType", o.overrideType)
        addProperty("sourceWeek", o.sourceWeek)
        addProperty("targetWeek", o.targetWeek)
        addProperty("targetDayOfWeek", o.targetDayOfWeek)
        addProperty("targetStartSection", o.targetStartSection)
        addProperty("targetEndSection", o.targetEndSection)
        addProperty("overrideName", o.overrideName)
        addProperty("overrideTeacher", o.overrideTeacher)
        addProperty("overrideLocation", o.overrideLocation)
        addProperty("reason", o.reason)
    }

    private fun resolvedItemToJson(
        item: com.sakana.timetable.domain.ResolvedCourseItem,
        slots: List<TimeSlotEntity>,
    ) = JsonObject().apply {
        val slotMap = slots.associateBy { it.section }
        if (item.courseId != null) addProperty("courseId", item.courseId)
        if (item.overrideId != null) addProperty("overrideId", item.overrideId)
        addProperty("name", item.name)
        addProperty("teacher", item.teacher)
        addProperty("location", item.location)
        addProperty("dayOfWeek", item.dayOfWeek)
        addProperty("dayLabel", WeekParser.dayOfWeekShort(item.dayOfWeek))
        addProperty("startSection", item.startSection)
        addProperty("endSection", item.endSection)
        addProperty("startTime", slotMap[item.startSection]?.startTime ?: "")
        addProperty("endTime", slotMap[item.endSection]?.endTime ?: "")
        addProperty("kind", item.kind.name)
        if (item.badgeText != null) addProperty("badge", item.badgeText)
        if (item.overrideReason.isNotBlank()) addProperty("overrideReason", item.overrideReason)
        if (item.note.isNotBlank()) addProperty("note", item.note)
    }

    private fun JsonObject.optString(key: String): String {
        val el: JsonElement? = get(key)
        return if (el == null || el.isJsonNull) "" else runCatching { el.asString }.getOrDefault("")
    }

    private fun JsonObject.optInt(key: String): Int? {
        val el: JsonElement? = get(key)
        return if (el == null || el.isJsonNull) null else runCatching { el.asInt }.getOrNull()
    }

    private fun JsonObject.optLong(key: String): Long? {
        val el: JsonElement? = get(key)
        return if (el == null || el.isJsonNull) null else runCatching { el.asLong }.getOrNull()
    }

    private fun JsonObject.optFloat(key: String): Float? {
        val el: JsonElement? = get(key)
        return if (el == null || el.isJsonNull) null else runCatching { el.asFloat }.getOrNull()
    }

    private fun JsonObject.optBoolean(key: String, default: Boolean): Boolean {
        val el: JsonElement? = get(key)
        return if (el == null || el.isJsonNull) default else runCatching { el.asBoolean }.getOrDefault(default)
    }
}
