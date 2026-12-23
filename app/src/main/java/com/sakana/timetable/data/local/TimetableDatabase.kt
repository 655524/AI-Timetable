package com.sakana.timetable.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import com.sakana.timetable.domain.WeekParser
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.SecureRandom
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

@Database(
    entities = [
        SemesterEntity::class,
        TimeSlotEntity::class,
        CourseEntity::class,
        CourseOverrideEntity::class,
        AiClientEntity::class,
        AiChangeLogEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class TimetableDatabase : RoomDatabase() {
    abstract fun semesterDao(): SemesterDao
    abstract fun timeSlotDao(): TimeSlotDao
    abstract fun courseDao(): CourseDao
    abstract fun courseOverrideDao(): CourseOverrideDao
    abstract fun aiClientDao(): AiClientDao
    abstract fun aiChangeLogDao(): AiChangeLogDao

    companion object {
        @Volatile
        private var INSTANCE: TimetableDatabase? = null
        private val seedMutex = Mutex()

        fun getInstance(context: Context): TimetableDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TimetableDatabase::class.java,
                    "sakana_timetable.db"
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        fun defaultTimeSlots(): List<TimeSlotEntity> = listOf(
            TimeSlotEntity(1, "08:00", "08:45", "MORNING"),
            TimeSlotEntity(2, "08:55", "09:40", "MORNING"),
            TimeSlotEntity(3, "10:00", "10:45", "MORNING"),
            TimeSlotEntity(4, "10:55", "11:40", "MORNING"),
            TimeSlotEntity(5, "14:00", "14:45", "AFTERNOON"),
            TimeSlotEntity(6, "14:55", "15:40", "AFTERNOON"),
            TimeSlotEntity(7, "16:00", "16:45", "AFTERNOON"),
            TimeSlotEntity(8, "16:55", "17:40", "AFTERNOON"),
            TimeSlotEntity(9, "19:00", "19:45", "EVENING"),
            TimeSlotEntity(10, "19:55", "20:40", "EVENING"),
            TimeSlotEntity(11, "20:50", "21:35", "EVENING"),
            TimeSlotEntity(12, "21:45", "22:30", "EVENING"),
        )

        fun generateSecureToken(): String {
            val bytes = ByteArray(16)
            SecureRandom().nextBytes(bytes)
            val hex = bytes.joinToString("") { "%02x".format(it) }
            return "sk-tb-$hex"
        }

        suspend fun ensureSeeded(db: TimetableDatabase) = seedMutex.withLock {
            db.withTransaction {
                if (db.timeSlotDao().getAll().isEmpty()) {
                    db.timeSlotDao().upsertAll(defaultTimeSlots())
                }
                val existingSemesters = db.semesterDao().getAll()
                if (existingSemesters.isEmpty()) {
                    // Default semester starts on the Monday 1 week prior (so today is Week 2) for natural showcase
                    val today = LocalDate.now()
                    val mondayThisWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                    val startMonday = mondayThisWeek.minusWeeks(1)
                    val year = today.year
                    val termLabel = if (today.monthValue in 2..7) "${year} 春季学期" else "${year} 秋季学期"

                    val semId = db.semesterDao().insert(
                        SemesterEntity(
                            name = termLabel,
                            startDateEpochDay = startMonday.toEpochDay(),
                            totalWeeks = 20,
                            isActive = true,
                        )
                    )

                    val w1to16 = (1..16).toList()
                    val wOdd = (1..15 step 2).toList()
                    val wEven = (2..16 step 2).toList()

                    db.courseDao().insertAll(
                        listOf(
                            CourseEntity(
                                semesterId = semId,
                                name = "高等数学",
                                teacher = "林老师",
                                location = "教一 201",
                                dayOfWeek = 1,
                                startSection = 1,
                                endSection = 2,
                                weeksCsv = WeekParser.toCsv(w1to16),
                                weekRuleDisplay = WeekParser.formatWeeks(w1to16),
                                colorHex = "#4A777D",
                                note = "课前预习例题",
                                credits = 4.0f,
                            ),
                            CourseEntity(
                                semesterId = semId,
                                name = "大学英语",
                                teacher = "张老师",
                                location = "教二 304",
                                dayOfWeek = 1,
                                startSection = 5,
                                endSection = 6,
                                weeksCsv = WeekParser.toCsv(w1to16),
                                weekRuleDisplay = WeekParser.formatWeeks(w1to16),
                                colorHex = "#5B8DEF",
                                note = "听力与阅读练习",
                                credits = 3.0f,
                            ),
                            CourseEntity(
                                semesterId = semId,
                                name = "线性代数",
                                teacher = "李老师",
                                location = "教三 105",
                                dayOfWeek = 2,
                                startSection = 3,
                                endSection = 4,
                                weeksCsv = WeekParser.toCsv(w1to16),
                                weekRuleDisplay = WeekParser.formatWeeks(w1to16),
                                colorHex = "#FF7868",
                                note = "矩阵与向量空间",
                                credits = 3.0f,
                            ),
                            CourseEntity(
                                semesterId = semId,
                                name = "计算机实验",
                                teacher = "王老师",
                                location = "实验楼 204",
                                dayOfWeek = 3,
                                startSection = 5,
                                endSection = 7,
                                weeksCsv = WeekParser.toCsv(wOdd),
                                weekRuleDisplay = WeekParser.formatWeeks(wOdd),
                                colorHex = "#E59853",
                                note = "单周上机实验",
                                credits = 1.5f,
                            ),
                            CourseEntity(
                                semesterId = semId,
                                name = "概率论与数理统计",
                                teacher = "陈老师",
                                location = "教一 108",
                                dayOfWeek = 4,
                                startSection = 1,
                                endSection = 2,
                                weeksCsv = WeekParser.toCsv(w1to16),
                                weekRuleDisplay = WeekParser.formatWeeks(w1to16),
                                colorHex = "#7A74C9",
                                credits = 3.0f,
                            ),
                            CourseEntity(
                                semesterId = semId,
                                name = "通识选修课",
                                teacher = "周老师",
                                location = "教二 401",
                                dayOfWeek = 5,
                                startSection = 3,
                                endSection = 4,
                                weeksCsv = WeekParser.toCsv(wEven),
                                weekRuleDisplay = WeekParser.formatWeeks(wEven),
                                colorHex = "#4EA584",
                                note = "双周开设",
                                credits = 2.0f,
                            ),
                        )
                    )
                } else if (db.semesterDao().getActive() == null) {
                    db.semesterDao().setActiveById(existingSemesters.first().id)
                }

                if (db.aiClientDao().getAll().isEmpty()) {
                    db.aiClientDao().insert(
                        AiClientEntity(
                            name = "Muse AI 助手",
                            providerType = AiClientProvider.MUSE,
                            token = generateSecureToken(),
                            permission = AiPermission.READ_WRITE,
                            enabled = true,
                        )
                    )
                    db.aiClientDao().insert(
                        AiClientEntity(
                            name = "Claude / Antigravity MCP",
                            providerType = AiClientProvider.CLAUDE,
                            token = generateSecureToken(),
                            permission = AiPermission.READ_WRITE,
                            enabled = true,
                        )
                    )
                    db.aiClientDao().insert(
                        AiClientEntity(
                            name = "ChatGPT / 审批模式助手",
                            providerType = AiClientProvider.CHATGPT,
                            token = generateSecureToken(),
                            permission = AiPermission.PROPOSE_ONLY,
                            enabled = true,
                        )
                    )
                }
            }
        }
    }
}
