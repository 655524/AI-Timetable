package com.sakana.timetable.domain

import com.sakana.timetable.data.local.CourseEntity
import com.sakana.timetable.data.local.CourseOverrideEntity
import com.sakana.timetable.data.local.OverrideType
import com.sakana.timetable.data.local.SemesterEntity
import com.sakana.timetable.data.local.TimeSlotEntity
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

enum class ResolvedItemKind {
    REGULAR,
    RESCHEDULED,
    EXTRA,
    NON_CURRENT_WEEK,
}

data class ResolvedCourseItem(
    val uniqueKey: String,
    val courseId: Long?,
    val overrideId: Long?,
    val name: String,
    val teacher: String,
    val location: String,
    val dayOfWeek: Int,
    val startSection: Int,
    val endSection: Int,
    val colorHex: String,
    val note: String,
    val weekRuleDisplay: String,
    val kind: ResolvedItemKind,
    val badgeText: String? = null,
    val overrideReason: String = "",
    val baseCourse: CourseEntity? = null,
    val sourceOverride: CourseOverrideEntity? = null,
)

data class TodayStatusSummary(
    val currentWeek: Int,
    val isBeforeSemester: Boolean,
    val isAfterSemester: Boolean,
    val todayDayOfWeek: Int,
    val todayItems: List<ResolvedCourseItem>,
    val tomorrowItems: List<ResolvedCourseItem>,
    val ongoingItem: ResolvedCourseItem?,
    val ongoingMinutesLeft: Int?,
    val ongoingProgress: Float?,
    val nextItem: ResolvedCourseItem?,
    val minutesUntilNext: Int?,
)

object ScheduleResolver {

    fun calculateRawWeek(semester: SemesterEntity, date: LocalDate = LocalDate.now()): Int {
        val start = LocalDate.ofEpochDay(semester.startDateEpochDay)
        val daysBetween = ChronoUnit.DAYS.between(start, date)
        return if (daysBetween < 0) {
            ((daysBetween - 6) / 7).toInt()
        } else {
            (daysBetween / 7).toInt() + 1
        }
    }

    fun calculateClampedWeek(semester: SemesterEntity, date: LocalDate = LocalDate.now()): Int {
        return calculateRawWeek(semester, date).coerceIn(1, semester.totalWeeks.coerceAtLeast(1))
    }

    fun dateForWeekAndDay(semester: SemesterEntity, week: Int, dayOfWeek: Int): LocalDate {
        val start = LocalDate.ofEpochDay(semester.startDateEpochDay)
        return start.plusDays(((week - 1) * 7L) + (dayOfWeek - 1L))
    }

    fun resolveWeek(
        weekNumber: Int,
        courses: List<CourseEntity>,
        overrides: List<CourseOverrideEntity>,
        includeNonCurrentWeek: Boolean = false,
    ): List<ResolvedCourseItem> {
        val result = mutableListOf<ResolvedCourseItem>()

        val courseById = courses.associateBy { it.id }

        // Courses cancelled or rescheduled AWAY from weekNumber
        val suppressedCourseIds = overrides
            .filter {
                it.courseId != null &&
                    it.sourceWeek == weekNumber &&
                    (it.overrideType == OverrideType.CANCEL || it.overrideType == OverrideType.RESCHEDULE)
            }
            .mapNotNull { it.courseId }
            .toSet()

        // 1) Active regular courses for this week
        for (course in courses) {
            val weeks = WeekParser.parseCsv(course.weeksCsv)
            val isInThisWeek = weekNumber in weeks
            if (isInThisWeek) {
                if (course.id !in suppressedCourseIds) {
                    result.add(
                        ResolvedCourseItem(
                            uniqueKey = "course_${course.id}_w$weekNumber",
                            courseId = course.id,
                            overrideId = null,
                            name = course.name,
                            teacher = course.teacher,
                            location = course.location,
                            dayOfWeek = course.dayOfWeek,
                            startSection = course.startSection,
                            endSection = course.endSection,
                            colorHex = course.colorHex,
                            note = course.note,
                            weekRuleDisplay = course.weekRuleDisplay,
                            kind = ResolvedItemKind.REGULAR,
                            baseCourse = course,
                        )
                    )
                }
            } else if (includeNonCurrentWeek) {
                result.add(
                    ResolvedCourseItem(
                        uniqueKey = "ghost_${course.id}_w$weekNumber",
                        courseId = course.id,
                        overrideId = null,
                        name = course.name,
                        teacher = course.teacher,
                        location = course.location,
                        dayOfWeek = course.dayOfWeek,
                        startSection = course.startSection,
                        endSection = course.endSection,
                        colorHex = course.colorHex,
                        note = course.note,
                        weekRuleDisplay = course.weekRuleDisplay,
                        kind = ResolvedItemKind.NON_CURRENT_WEEK,
                        badgeText = "非本周",
                        baseCourse = course,
                    )
                )
            }
        }

        // 2) Overrides arriving INTO weekNumber (RESCHEDULE & EXTRA)
        for (ov in overrides) {
            if (ov.targetWeek != weekNumber) continue
            when (ov.overrideType) {
                OverrideType.RESCHEDULE -> {
                    val base = ov.courseId?.let { courseById[it] }
                    result.add(
                        ResolvedCourseItem(
                            uniqueKey = "override_${ov.id}",
                            courseId = ov.courseId,
                            overrideId = ov.id,
                            name = ov.overrideName.ifBlank { base?.name ?: "调课课程" },
                            teacher = ov.overrideTeacher.ifBlank { base?.teacher ?: "" },
                            location = ov.overrideLocation.ifBlank { base?.location ?: "" },
                            dayOfWeek = ov.targetDayOfWeek,
                            startSection = ov.targetStartSection,
                            endSection = ov.targetEndSection,
                            colorHex = base?.colorHex ?: ov.overrideColorHex,
                            note = base?.note ?: "",
                            weekRuleDisplay = "第${ov.targetWeek}周调课",
                            kind = ResolvedItemKind.RESCHEDULED,
                            badgeText = "调课",
                            overrideReason = ov.reason,
                            baseCourse = base,
                            sourceOverride = ov,
                        )
                    )
                }

                OverrideType.EXTRA -> {
                    val base = ov.courseId?.let { courseById[it] }
                    result.add(
                        ResolvedCourseItem(
                            uniqueKey = "override_${ov.id}",
                            courseId = ov.courseId,
                            overrideId = ov.id,
                            name = ov.overrideName.ifBlank { base?.name ?: "临时课程" },
                            teacher = ov.overrideTeacher.ifBlank { base?.teacher ?: "" },
                            location = ov.overrideLocation.ifBlank { base?.location ?: "" },
                            dayOfWeek = ov.targetDayOfWeek,
                            startSection = ov.targetStartSection,
                            endSection = ov.targetEndSection,
                            colorHex = ov.overrideColorHex.ifBlank { "#FF7868" },
                            note = ov.reason,
                            weekRuleDisplay = "第${ov.targetWeek}周临时",
                            kind = ResolvedItemKind.EXTRA,
                            badgeText = "临时",
                            overrideReason = ov.reason,
                            baseCourse = base,
                            sourceOverride = ov,
                        )
                    )
                }
            }
        }

        // Keep active courses prioritized over non-current-week ghosts if occupying same slot
        val activeSlots = result
            .filter { it.kind != ResolvedItemKind.NON_CURRENT_WEEK }
            .flatMap { item -> (item.startSection..item.endSection).map { item.dayOfWeek to it } }
            .toSet()

        return result
            .filter { item ->
                if (item.kind != ResolvedItemKind.NON_CURRENT_WEEK) {
                    true
                } else {
                    (item.startSection..item.endSection).none { (item.dayOfWeek to it) in activeSlots }
                }
            }
            .sortedWith(
                compareBy<ResolvedCourseItem>(
                    { it.dayOfWeek },
                    { it.startSection },
                    { if (it.kind == ResolvedItemKind.NON_CURRENT_WEEK) 1 else 0 }
                )
            )
    }

    fun buildTodaySummary(
        semester: SemesterEntity,
        courses: List<CourseEntity>,
        overrides: List<CourseOverrideEntity>,
        timeSlots: List<TimeSlotEntity>,
        today: LocalDate = LocalDate.now(),
        nowTime: LocalTime = LocalTime.now(),
    ): TodayStatusSummary {
        val rawWeek = calculateRawWeek(semester, today)
        val clampedWeek = rawWeek.coerceIn(1, semester.totalWeeks.coerceAtLeast(1))
        val todayDow = today.dayOfWeek.value // 1..7

        val todayItems = if (rawWeek in 1..semester.totalWeeks) {
            resolveWeek(rawWeek, courses, overrides, includeNonCurrentWeek = false)
                .filter { it.dayOfWeek == todayDow }
        } else {
            emptyList()
        }

        val tomorrow = today.plusDays(1)
        val tomorrowRawWeek = calculateRawWeek(semester, tomorrow)
        val tomorrowDow = tomorrow.dayOfWeek.value
        val tomorrowItems = if (tomorrowRawWeek in 1..semester.totalWeeks) {
            resolveWeek(tomorrowRawWeek, courses, overrides, includeNonCurrentWeek = false)
                .filter { it.dayOfWeek == tomorrowDow }
        } else {
            emptyList()
        }

        val slotMap = timeSlots.associateBy { it.section }
        var ongoing: ResolvedCourseItem? = null
        var ongoingLeft: Int? = null
        var ongoingProg: Float? = null
        var next: ResolvedCourseItem? = null
        var minUntilNext: Int? = null

        for (item in todayItems) {
            val startStr = slotMap[item.startSection]?.startTime ?: continue
            val endStr = slotMap[item.endSection]?.endTime ?: continue
            val startT = parseLocalTime(startStr) ?: continue
            val endT = parseLocalTime(endStr) ?: continue

            if (!nowTime.isBefore(startT) && nowTime.isBefore(endT)) {
                ongoing = item
                val totalMin = ChronoUnit.MINUTES.between(startT, endT).coerceAtLeast(1)
                val elapsed = ChronoUnit.MINUTES.between(startT, nowTime).coerceIn(0, totalMin)
                ongoingLeft = (totalMin - elapsed).toInt()
                ongoingProg = elapsed.toFloat() / totalMin.toFloat()
            } else if (nowTime.isBefore(startT) && next == null) {
                next = item
                minUntilNext = ChronoUnit.MINUTES.between(nowTime, startT).toInt().coerceAtLeast(1)
            }
        }

        return TodayStatusSummary(
            currentWeek = clampedWeek,
            isBeforeSemester = rawWeek < 1,
            isAfterSemester = rawWeek > semester.totalWeeks,
            todayDayOfWeek = todayDow,
            todayItems = todayItems,
            tomorrowItems = tomorrowItems,
            ongoingItem = ongoing,
            ongoingMinutesLeft = ongoingLeft,
            ongoingProgress = ongoingProg,
            nextItem = next,
            minutesUntilNext = minUntilNext,
        )
    }

    fun parseLocalTime(hhMm: String): LocalTime? {
        val parts = hhMm.trim().split(":")
        if (parts.size < 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return runCatching { LocalTime.of(h, m) }.getOrNull()
    }

    /**
     * Returns fractional section index (1-based) for drawing the real-time horizontal line on the grid,
     * or null if current time is outside class hours.
     */
    fun currentTimeSectionFraction(
        timeSlots: List<TimeSlotEntity>,
        now: LocalTime = LocalTime.now()
    ): Float? {
        if (timeSlots.isEmpty()) return null
        val sorted = timeSlots.sortedBy { it.section }
        val firstStart = parseLocalTime(sorted.first().startTime) ?: return null
        val lastEnd = parseLocalTime(sorted.last().endTime) ?: return null
        if (now.isBefore(firstStart.minusMinutes(20)) || now.isAfter(lastEnd.plusMinutes(20))) return null

        for (i in sorted.indices) {
            val slot = sorted[i]
            val s = parseLocalTime(slot.startTime) ?: continue
            val e = parseLocalTime(slot.endTime) ?: continue
            if (!now.isBefore(s) && !now.isAfter(e)) {
                val total = ChronoUnit.SECONDS.between(s, e).coerceAtLeast(1)
                val passed = ChronoUnit.SECONDS.between(s, now).coerceIn(0, total)
                return i.toFloat() + (passed.toFloat() / total.toFloat())
            }
            if (i < sorted.lastIndex) {
                val nextStart = parseLocalTime(sorted[i + 1].startTime) ?: continue
                if (now.isAfter(e) && now.isBefore(nextStart)) {
                    return (i + 1).toFloat()
                }
            }
        }
        return if (now.isBefore(firstStart)) 0f else sorted.size.toFloat()
    }
}
