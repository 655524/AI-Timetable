package com.sakana.timetable.domain

import com.sakana.timetable.data.local.CourseEntity
import com.sakana.timetable.data.local.CourseOverrideEntity
import com.sakana.timetable.data.local.SemesterEntity
import com.sakana.timetable.data.local.TimeSlotEntity
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object IcsExporter {
    private val DT_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

    fun exportSemesterToIcs(
        semester: SemesterEntity,
        courses: List<CourseEntity>,
        overrides: List<CourseOverrideEntity>,
        timeSlots: List<TimeSlotEntity>,
    ): String {
        val slotMap = timeSlots.associateBy { it.section }
        val sb = StringBuilder()
        val tzId = ZoneId.systemDefault().id

        sb.appendLine("BEGIN:VCALENDAR")
        sb.appendLine("VERSION:2.0")
        sb.appendLine("PRODID:-//Sakana Timetable//AI Timetable 1.0//ZH")
        sb.appendLine("CALSCALE:GREGORIAN")
        sb.appendLine("X-WR-CALNAME:${escapeIcs(semester.name)}")
        sb.appendLine("X-WR-TIMEZONE:$tzId")

        val dtStamp = LocalDateTime.now().format(DT_FORMAT)

        for (week in 1..semester.totalWeeks) {
            val resolved = ScheduleResolver.resolveWeek(
                weekNumber = week,
                courses = courses,
                overrides = overrides,
                includeNonCurrentWeek = false
            )
            for (item in resolved) {
                val date = ScheduleResolver.dateForWeekAndDay(semester, week, item.dayOfWeek)
                val startT = ScheduleResolver.parseLocalTime(slotMap[item.startSection]?.startTime ?: "08:00")
                    ?: continue
                val endT = ScheduleResolver.parseLocalTime(slotMap[item.endSection]?.endTime ?: "09:40")
                    ?: continue

                val dtStart = LocalDateTime.of(date, startT).format(DT_FORMAT)
                val dtEnd = LocalDateTime.of(date, endT).format(DT_FORMAT)
                val uid = "${item.uniqueKey}@sakana.timetable"

                val summary = if (item.badgeText != null) "[${item.badgeText}] ${item.name}" else item.name
                val descParts = mutableListOf<String>()
                descParts.add("第${week}周 · 第${item.startSection}-${item.endSection}节")
                if (item.teacher.isNotBlank()) descParts.add("教师: ${item.teacher}")
                if (item.overrideReason.isNotBlank()) descParts.add("变动原因: ${item.overrideReason}")
                if (item.note.isNotBlank()) descParts.add("备注: ${item.note}")

                sb.appendLine("BEGIN:VEVENT")
                sb.appendLine("UID:$uid")
                sb.appendLine("DTSTAMP:$dtStamp")
                sb.appendLine("DTSTART;TZID=$tzId:$dtStart")
                sb.appendLine("DTEND;TZID=$tzId:$dtEnd")
                sb.appendLine("SUMMARY:${escapeIcs(summary)}")
                if (item.location.isNotBlank()) {
                    sb.appendLine("LOCATION:${escapeIcs(item.location)}")
                }
                sb.appendLine("DESCRIPTION:${escapeIcs(descParts.joinToString("\\n"))}")
                sb.appendLine("END:VEVENT")
            }
        }

        sb.appendLine("END:VCALENDAR")
        return sb.toString()
    }

    private fun escapeIcs(text: String): String = text
        .replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(",", "\\,")
        .replace("\r\n", "\\n")
        .replace("\n", "\\n")
}
