package com.sakana.timetable.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.sakana.timetable.domain.WeekParser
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

        suspend fun ensureSeeded(db: TimetableDatabase) {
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
                            name = "模拟电子技术",
                            teacher = "寇蔷薇",
                            location = "思齐楼 209",
                            dayOfWeek = 1,
                            startSection = 1,
                            endSection = 2,
                            weeksCsv = WeekParser.toCsv(w1to16),
                            weekRuleDisplay = WeekParser.formatWeeks(w1to16),
                            colorHex = "#4A777D",
                            note = "记得带万用表与实验报告册",
                            credits = 3.5f,
                        ),
                        CourseEntity(
                            semesterId = semId,
                            name = "数字电子技术",
                            teacher = "张教授",
                            location = "教三 402",
                            dayOfWeek = 1,
                            startSection = 5,
                            endSection = 6,
                            weeksCsv = WeekParser.toCsv(w1to16),
                            weekRuleDisplay = WeekParser.formatWeeks(w1to16),
                            colorHex = "#5B8DEF",
                            note = "译码器与触发器章节重点复习",
                            credits = 3.0f,
                        ),
                        CourseEntity(
                            semesterId = semId,
                            name = "自动控制原理",
                            teacher = "李明远",
                            location = "自动化楼 305",
                            dayOfWeek = 2,
                            startSection = 3,
                            endSection = 4,
                            weeksCsv = WeekParser.toCsv(w1to16),
                            weekRuleDisplay = WeekParser.formatWeeks(w1to16),
                            colorHex = "#FF7868",
                            note = "根轨迹与频域分析",
                            credits = 4.0f,
                        ),
                        CourseEntity(
                            semesterId = semId,
                            name = "PLC 顺序控制实验",
                            teacher = "王工",
                            location = "工程实训中心 B204",
                            dayOfWeek = 3,
                            startSection = 5,
                            endSection = 7,
                            weeksCsv = WeekParser.toCsv(wOdd),
                            weekRuleDisplay = WeekParser.formatWeeks(wOdd),
                            colorHex = "#E59853",
                            note = "四节传送带装配流水线实验",
                            credits = 1.5f,
                        ),
                        CourseEntity(
                            semesterId = semId,
                            name = "概率论与数理统计",
                            teacher = "陈老师",
                            location = "博学楼 108",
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
                            name = "机器人学导论",
                            teacher = "周博士",
                            location = "创新楼 501",
                            dayOfWeek = 5,
                            startSection = 3,
                            endSection = 4,
                            weeksCsv = WeekParser.toCsv(wEven),
                            weekRuleDisplay = WeekParser.formatWeeks(wEven),
                            colorHex = "#4EA584",
                            note = "双周开设 · 运动学正逆解",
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
