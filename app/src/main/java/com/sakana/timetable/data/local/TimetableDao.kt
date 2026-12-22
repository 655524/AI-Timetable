package com.sakana.timetable.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SemesterDao {
    @Query("SELECT * FROM semesters ORDER BY isActive DESC, createdAt DESC")
    fun observeAll(): Flow<List<SemesterEntity>>

    @Query("SELECT * FROM semesters WHERE isActive = 1 LIMIT 1")
    fun observeActive(): Flow<SemesterEntity?>

    @Query("SELECT * FROM semesters ORDER BY isActive DESC, createdAt DESC")
    suspend fun getAll(): List<SemesterEntity>

    @Query("SELECT * FROM semesters WHERE isActive = 1 LIMIT 1")
    suspend fun getActive(): SemesterEntity?

    @Query("SELECT * FROM semesters WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SemesterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(semester: SemesterEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(semesters: List<SemesterEntity>)

    @Query("DELETE FROM semesters")
    suspend fun clearAll()

    @Update
    suspend fun update(semester: SemesterEntity)

    @Query("UPDATE semesters SET isActive = 0")
    suspend fun clearActiveFlags()

    @Query("UPDATE semesters SET isActive = 1 WHERE id = :id")
    suspend fun setActiveById(id: Long)

    @Query("DELETE FROM semesters WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface TimeSlotDao {
    @Query("SELECT * FROM time_slots ORDER BY section ASC")
    fun observeAll(): Flow<List<TimeSlotEntity>>

    @Query("SELECT * FROM time_slots ORDER BY section ASC")
    suspend fun getAll(): List<TimeSlotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(slots: List<TimeSlotEntity>)

    @Query("DELETE FROM time_slots")
    suspend fun clearAll()
}

@Dao
interface CourseDao {
    @Query("SELECT * FROM courses WHERE semesterId = :semesterId ORDER BY dayOfWeek ASC, startSection ASC, id ASC")
    fun observeBySemester(semesterId: Long): Flow<List<CourseEntity>>

    @Query("SELECT * FROM courses ORDER BY semesterId ASC, dayOfWeek ASC, startSection ASC, id ASC")
    suspend fun getAll(): List<CourseEntity>

    @Query("SELECT * FROM courses WHERE semesterId = :semesterId ORDER BY dayOfWeek ASC, startSection ASC, id ASC")
    suspend fun getBySemester(semesterId: Long): List<CourseEntity>

    @Query("SELECT * FROM courses WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CourseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(course: CourseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(courses: List<CourseEntity>): List<Long>

    @Update
    suspend fun update(course: CourseEntity)

    @Query("DELETE FROM courses WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("DELETE FROM courses WHERE semesterId = :semesterId")
    suspend fun deleteBySemester(semesterId: Long)
}

@Dao
interface CourseOverrideDao {
    @Query("SELECT * FROM course_overrides WHERE semesterId = :semesterId ORDER BY targetWeek ASC, targetDayOfWeek ASC, targetStartSection ASC")
    fun observeBySemester(semesterId: Long): Flow<List<CourseOverrideEntity>>

    @Query("SELECT * FROM course_overrides ORDER BY semesterId ASC, targetWeek ASC, targetDayOfWeek ASC")
    suspend fun getAll(): List<CourseOverrideEntity>

    @Query("SELECT * FROM course_overrides WHERE semesterId = :semesterId ORDER BY targetWeek ASC, targetDayOfWeek ASC, targetStartSection ASC")
    suspend fun getBySemester(semesterId: Long): List<CourseOverrideEntity>

    @Query("SELECT * FROM course_overrides WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CourseOverrideEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(override: CourseOverrideEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(overrides: List<CourseOverrideEntity>)

    @Query("DELETE FROM course_overrides WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("DELETE FROM course_overrides WHERE courseId = :courseId")
    suspend fun deleteByCourseId(courseId: Long)

    @Query("DELETE FROM course_overrides WHERE semesterId = :semesterId")
    suspend fun deleteBySemester(semesterId: Long)
}

@Dao
interface AiClientDao {
    @Query("SELECT * FROM ai_clients ORDER BY enabled DESC, createdAt DESC")
    fun observeAll(): Flow<List<AiClientEntity>>

    @Query("SELECT * FROM ai_clients ORDER BY enabled DESC, createdAt DESC")
    suspend fun getAll(): List<AiClientEntity>

    @Query("SELECT * FROM ai_clients WHERE token = :token LIMIT 1")
    suspend fun findByToken(token: String): AiClientEntity?

    @Query("SELECT * FROM ai_clients WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AiClientEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(client: AiClientEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(clients: List<AiClientEntity>)

    @Query("DELETE FROM ai_clients")
    suspend fun clearAll()

    @Update
    suspend fun update(client: AiClientEntity)

    @Delete
    suspend fun delete(client: AiClientEntity)

    @Query("DELETE FROM ai_clients WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE ai_clients SET lastUsedAt = :timestamp, lastClientIp = :ip, requestCount = requestCount + 1 WHERE id = :id")
    suspend fun recordUsage(id: Long, timestamp: Long, ip: String?)
}

@Dao
interface AiChangeLogDao {
    @Query("SELECT * FROM ai_change_logs ORDER BY createdAt DESC LIMIT 100")
    fun observeRecent(): Flow<List<AiChangeLogEntity>>

    @Query("SELECT * FROM ai_change_logs WHERE status = 'PENDING' ORDER BY createdAt DESC")
    fun observePending(): Flow<List<AiChangeLogEntity>>

    @Query("SELECT * FROM ai_change_logs ORDER BY createdAt DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 50): List<AiChangeLogEntity>

    @Query("SELECT * FROM ai_change_logs WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AiChangeLogEntity?

    @Query("SELECT * FROM ai_change_logs WHERE status = 'APPLIED' AND beforeSnapshotJson != '' ORDER BY createdAt DESC LIMIT 1")
    suspend fun getLatestRollbackable(): AiChangeLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: AiChangeLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(logs: List<AiChangeLogEntity>)

    @Query("DELETE FROM ai_change_logs")
    suspend fun clearAll()

    @Query("UPDATE ai_change_logs SET status = :status, beforeSnapshotJson = :beforeSnapshotJson WHERE id = :id")
    suspend fun updateStatusAndSnapshot(id: Long, status: String, beforeSnapshotJson: String)

    @Query("UPDATE ai_change_logs SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String)

    @Query("DELETE FROM ai_change_logs WHERE status != 'PENDING'")
    suspend fun clearNonPending()
}
