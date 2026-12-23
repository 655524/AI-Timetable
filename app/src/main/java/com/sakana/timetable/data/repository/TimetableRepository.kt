package com.sakana.timetable.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.google.gson.JsonObject
import com.sakana.timetable.data.local.AiChangeLogEntity
import com.sakana.timetable.data.local.AiClientEntity
import com.sakana.timetable.data.local.ChangeStatus
import com.sakana.timetable.data.local.CourseEntity
import com.sakana.timetable.data.local.CourseOverrideEntity
import com.sakana.timetable.data.local.SemesterEntity
import com.sakana.timetable.data.local.TimeSlotEntity
import com.sakana.timetable.data.local.TimetableDatabase
import com.sakana.timetable.data.prefs.AppPreferences
import com.sakana.timetable.domain.WeekParser
import com.sakana.timetable.widget.TimetableWidgetUpdater
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import java.time.LocalDate

/**
 * Primary facade over Room DAOs & DataStore.
 * Direct user CRUD lives here; snapshot/cloud-sync and AI query/mutation execution are cleanly
 * separated into [TimetableSnapshotSyncHelper] and [TimetableAiActionExecutor].
 */
class TimetableRepository(
    private val context: Context,
    private val db: TimetableDatabase,
    val preferences: AppPreferences,
) {
    private val snapshotHelper = TimetableSnapshotSyncHelper(
        context = context,
        db = db,
        preferences = preferences,
        getActiveSemester = ::getActiveSemester,
        ensureInitialized = ::ensureInitialized,
    )

    private val aiExecutor = TimetableAiActionExecutor(
        context = context,
        db = db,
        preferences = preferences,
        snapshotHelper = snapshotHelper,
        getActiveSemester = ::getActiveSemester,
        replaceTimeSlots = ::replaceTimeSlots,
    )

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
    // Direct User CRUD Operations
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
            if (semester.id == 0L) {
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
        TimetableWidgetUpdater.requestUpdateAll(context)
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
                        semesterId = sem.id, name = "高等数学", teacher = "林老师",
                        location = "教一 201", dayOfWeek = 1, startSection = 1, endSection = 2,
                        weeksCsv = WeekParser.toCsv(w1to16), weekRuleDisplay = WeekParser.formatWeeks(w1to16),
                        colorHex = "#4A777D", note = "课前预习例题", credits = 4.0f
                    ),
                    CourseEntity(
                        semesterId = sem.id, name = "大学英语", teacher = "张老师",
                        location = "教二 304", dayOfWeek = 1, startSection = 5, endSection = 6,
                        weeksCsv = WeekParser.toCsv(w1to16), weekRuleDisplay = WeekParser.formatWeeks(w1to16),
                        colorHex = "#5B8DEF", credits = 3.0f
                    ),
                    CourseEntity(
                        semesterId = sem.id, name = "线性代数", teacher = "李老师",
                        location = "教三 105", dayOfWeek = 2, startSection = 3, endSection = 4,
                        weeksCsv = WeekParser.toCsv(w1to16), weekRuleDisplay = WeekParser.formatWeeks(w1to16),
                        colorHex = "#FF7868", credits = 3.0f
                    ),
                    CourseEntity(
                        semesterId = sem.id, name = "计算机实验", teacher = "王老师",
                        location = "实验楼 204", dayOfWeek = 3, startSection = 5, endSection = 7,
                        weeksCsv = WeekParser.toCsv(wOdd), weekRuleDisplay = WeekParser.formatWeeks(wOdd),
                        colorHex = "#E59853", note = "单周上机实验", credits = 1.5f
                    ),
                    CourseEntity(
                        semesterId = sem.id, name = "概率论与数理统计", teacher = "陈老师",
                        location = "教一 108", dayOfWeek = 4, startSection = 1, endSection = 2,
                        weeksCsv = WeekParser.toCsv(w1to16), weekRuleDisplay = WeekParser.formatWeeks(w1to16),
                        colorHex = "#7A74C9", credits = 3.0f
                    ),
                    CourseEntity(
                        semesterId = sem.id, name = "通识选修课", teacher = "周老师",
                        location = "教二 401", dayOfWeek = 5, startSection = 3, endSection = 4,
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

    suspend fun clearProcessedLogs() {
        db.aiChangeLogDao().clearNonPending()
    }

    // -------------------------------------------------------------------------
    // Snapshot, Cloud Sync & Rollback Delegates
    // -------------------------------------------------------------------------

    suspend fun captureSnapshotJson(semesterId: Long? = null): String =
        snapshotHelper.captureSnapshotJson(semesterId)

    suspend fun exportCloudBundle(): CloudSyncBundle =
        snapshotHelper.exportCloudBundle()

    suspend fun applyCloudBundle(bundle: CloudSyncBundle) =
        snapshotHelper.applyCloudBundle(bundle)

    suspend fun rollbackChange(logId: Long): Boolean =
        snapshotHelper.rollbackChange(logId)

    // -------------------------------------------------------------------------
    // Unified AI Query & Mutation Delegates
    // -------------------------------------------------------------------------

    suspend fun getOverviewJson(): JsonObject = aiExecutor.getOverviewJson()

    suspend fun getWeekScheduleJson(weekInput: Int? = null, dateStr: String? = null): JsonObject =
        aiExecutor.getWeekScheduleJson(weekInput, dateStr)

    suspend fun listCoursesJson(week: Int? = null, dayOfWeek: Int? = null, keyword: String? = null): JsonObject =
        aiExecutor.listCoursesJson(week, dayOfWeek, keyword)

    suspend fun findFreeSlotsJson(
        weekInput: Int? = null,
        dateStr: String? = null,
        dayOfWeekFilter: Int? = null,
        minConsecutiveSections: Int = 2,
    ): JsonObject = aiExecutor.findFreeSlotsJson(weekInput, dateStr, dayOfWeekFilter, minConsecutiveSections)

    suspend fun listOverridesJson(): JsonObject = aiExecutor.listOverridesJson()

    suspend fun listChangeLogsJson(limit: Int = 30): JsonObject = aiExecutor.listChangeLogsJson(limit)

    suspend fun executeAiMutation(
        client: AiClientEntity,
        protocol: String,
        action: String,
        args: JsonObject,
    ): AiActionOutcome = aiExecutor.executeAiMutation(client, protocol, action, args)

    suspend fun approvePendingChange(logId: Long): Result<String> = aiExecutor.approvePendingChange(logId)

    suspend fun rejectPendingChange(logId: Long) = aiExecutor.rejectPendingChange(logId)

    fun parseFlexibleDate(raw: String): LocalDate? = aiExecutor.parseFlexibleDate(raw)
}
