package com.sakana.timetable.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

object OverrideType {
    const val CANCEL = "CANCEL"
    const val RESCHEDULE = "RESCHEDULE"
    const val EXTRA = "EXTRA"
}

object AiPermission {
    const val READ_ONLY = "READ_ONLY"
    const val PROPOSE_ONLY = "PROPOSE_ONLY"
    const val READ_WRITE = "READ_WRITE"

    fun displayName(permission: String): String = when (permission) {
        READ_ONLY -> "仅只读"
        PROPOSE_ONLY -> "修改需审批"
        READ_WRITE -> "完全读写"
        else -> permission
    }
}

object AiClientProvider {
    const val MUSE = "MUSE"
    const val CLAUDE = "CLAUDE"
    const val CHATGPT = "CHATGPT"
    const val GEMINI = "GEMINI"
    const val CURSOR = "CURSOR"
    const val ANTIGRAVITY = "ANTIGRAVITY"
    const val DEEPSEEK = "DEEPSEEK"
    const val CUSTOM = "CUSTOM"

    val all: List<Pair<String, String>> = listOf(
        MUSE to "Muse AI 助手",
        CLAUDE to "Claude",
        CHATGPT to "ChatGPT",
        GEMINI to "Gemini",
        ANTIGRAVITY to "Antigravity",
        CURSOR to "Cursor / Windsurf",
        DEEPSEEK to "DeepSeek / 国产大模型",
        CUSTOM to "其他 AI / Agent",
    )

    fun displayName(type: String): String =
        all.firstOrNull { it.first == type }?.second ?: type
}

object ChangeStatus {
    const val APPLIED = "APPLIED"
    const val PENDING = "PENDING"
    const val REJECTED = "REJECTED"
    const val ROLLED_BACK = "ROLLED_BACK"
}

@Entity(tableName = "semesters")
data class SemesterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Monday of Week 1 as java.time.LocalDate.toEpochDay() */
    val startDateEpochDay: Long,
    val totalWeeks: Int = 20,
    val isActive: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "time_slots")
data class TimeSlotEntity(
    @PrimaryKey val section: Int,
    val startTime: String,
    val endTime: String,
    /** MORNING, AFTERNOON, EVENING */
    val periodGroup: String = "MORNING",
)

@Entity(
    tableName = "courses",
    foreignKeys = [
        ForeignKey(
            entity = SemesterEntity::class,
            parentColumns = ["id"],
            childColumns = ["semesterId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("semesterId"), Index("dayOfWeek")]
)
data class CourseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val semesterId: Long,
    val name: String,
    val teacher: String = "",
    val location: String = "",
    /** 1 = Monday .. 7 = Sunday */
    val dayOfWeek: Int,
    val startSection: Int,
    val endSection: Int,
    /** Sorted comma-separated week numbers, e.g. "1,2,3,4,5,6,7,8" */
    val weeksCsv: String,
    /** Human-readable week rule, e.g. "1-16周", "1-15单周" */
    val weekRuleDisplay: String,
    val colorHex: String = "#4A777D",
    val note: String = "",
    val credits: Float = 0f,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "course_overrides",
    foreignKeys = [
        ForeignKey(
            entity = SemesterEntity::class,
            parentColumns = ["id"],
            childColumns = ["semesterId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("semesterId"), Index("courseId"), Index("sourceWeek"), Index("targetWeek")]
)
data class CourseOverrideEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val semesterId: Long,
    /** Target recurring course id (null for EXTRA standalone classes) */
    val courseId: Long? = null,
    /** CANCEL, RESCHEDULE, EXTRA */
    val overrideType: String,
    /** Original week being cancelled/moved, or target week for EXTRA */
    val sourceWeek: Int,
    /** Destination week for RESCHEDULE or EXTRA */
    val targetWeek: Int,
    val targetDayOfWeek: Int = 1,
    val targetStartSection: Int = 1,
    val targetEndSection: Int = 2,
    val overrideName: String = "",
    val overrideTeacher: String = "",
    val overrideLocation: String = "",
    val overrideColorHex: String = "#FF7868",
    val reason: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "ai_clients",
    indices = [Index(value = ["token"], unique = true)]
)
data class AiClientEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val providerType: String = AiClientProvider.CUSTOM,
    val token: String,
    /** READ_ONLY, PROPOSE_ONLY, READ_WRITE */
    val permission: String = AiPermission.READ_WRITE,
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val lastUsedAt: Long? = null,
    val lastClientIp: String? = null,
    val requestCount: Int = 0,
)

@Entity(
    tableName = "ai_change_logs",
    indices = [Index("status"), Index("createdAt")]
)
data class AiChangeLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val clientId: Long? = null,
    val clientName: String,
    /** MCP, REST, IN_APP_AI, USER */
    val protocol: String,
    val action: String,
    val summary: String,
    /** APPLIED, PENDING, REJECTED, ROLLED_BACK */
    val status: String = ChangeStatus.APPLIED,
    /** JSON arguments payload for replaying PENDING proposals on approval */
    val payloadJson: String = "",
    /** Full semester snapshot JSON before applying, enabling 1-tap rollback */
    val beforeSnapshotJson: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)
