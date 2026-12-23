package com.sakana.timetable.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.google.gson.Gson
import com.sakana.timetable.data.local.AiChangeLogEntity
import com.sakana.timetable.data.local.AiClientEntity
import com.sakana.timetable.data.local.ChangeStatus
import com.sakana.timetable.data.local.CourseEntity
import com.sakana.timetable.data.local.CourseOverrideEntity
import com.sakana.timetable.data.local.SemesterEntity
import com.sakana.timetable.data.local.TimeSlotEntity
import com.sakana.timetable.data.local.TimetableDatabase
import com.sakana.timetable.data.prefs.AppPreferences
import com.sakana.timetable.widget.TimetableWidgetUpdater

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

/**
 * Handles JSON snapshots, rollback restoration, and atomic Cloudflare cloud-bundle sync.
 */
internal class TimetableSnapshotSyncHelper(
    private val context: Context,
    private val db: TimetableDatabase,
    private val preferences: AppPreferences,
    private val getActiveSemester: suspend () -> SemesterEntity,
    private val ensureInitialized: suspend () -> Unit,
) {
    private val gson = Gson()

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
            db.aiChangeLogDao().clearAll()
            if (bundle.changeLogs.isNotEmpty()) {
                db.aiChangeLogDao().insertAll(bundle.changeLogs)
            }
        }
        preferences.setRequireApprovalForAllAi(bundle.requireApprovalForAllAi)
        TimetableWidgetUpdater.requestUpdateAll(context)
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
}
