package com.sakana.timetable.domain

/**
 * Parses flexible university week specifications such as:
 *  - "1-16" / "1-16周"
 *  - "1-16单" / "1-16(单)" / "1-15单周"
 *  - "2-16双" / "1-16(双)"
 *  - "1-8,10,12-16"
 *  - "1,3,5,7"
 */
object WeekParser {

    val COURSE_PALETTE: List<String> = listOf(
        "#4A777D", // 雾海青 (Signature Primary)
        "#FF7868", // 锦鲤珊瑚橙 (Signature Accent)
        "#5B8DEF", // 晴空钴蓝
        "#4EA584", // 青翠松绿
        "#7A74C9", // 紫藤暮色
        "#E59853", // 暖琥珀橙
        "#C96F9B", // 樱花莓粉
        "#3E96A8", // 浅海青碧
        "#8D7B68", // 暖砂棕褐
        "#638C6D", // 苔藓青绿
    )

    fun colorForCourseName(name: String): String {
        if (name.isBlank()) return COURSE_PALETTE.first()
        val idx = (name.hashCode() and 0x7FFFFFFF) % COURSE_PALETTE.size
        return COURSE_PALETTE[idx]
    }

    fun parseCsv(csv: String): List<Int> =
        csv.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1..30 }
            .distinct()
            .sorted()

    fun toCsv(weeks: Collection<Int>): String =
        weeks.filter { it in 1..30 }.distinct().sorted().joinToString(",")

    fun parseRule(rule: String, maxWeek: Int = 20): List<Int> {
        val cleaned = rule
            .replace("，", ",")
            .replace("、", ",")
            .replace("；", ",")
            .replace(";", ",")
            .replace("～", "-")
            .replace("~", "-")
            .replace("—", "-")
            .replace("至", "-")
            .replace("到", "-")
            .replace("第", "")
            .trim()

        if (cleaned.isBlank()) return (1..maxWeek.coerceAtMost(16)).toList()

        val result = sortedSetOf<Int>()
        val parts = cleaned.split(",").map { it.trim() }.filter { it.isNotEmpty() }

        for (rawPart in parts) {
            val isOdd = rawPart.contains("单") || rawPart.contains("odd", ignoreCase = true)
            val isEven = rawPart.contains("双") || rawPart.contains("even", ignoreCase = true)
            val stripped = rawPart
                .replace(Regex("[^0-9\\-]"), "")
                .trim('-')

            if (stripped.isEmpty()) continue

            if (stripped.contains("-")) {
                val bounds = stripped.split("-").mapNotNull { it.toIntOrNull() }
                if (bounds.size >= 2) {
                    val start = bounds[0].coerceIn(1, 30)
                    val end = bounds[1].coerceIn(start, 30)
                    for (w in start..end) {
                        when {
                            isOdd && w % 2 == 1 -> result.add(w)
                            isEven && w % 2 == 0 -> result.add(w)
                            !isOdd && !isEven -> result.add(w)
                        }
                    }
                }
            } else {
                val single = stripped.toIntOrNull()
                if (single != null && single in 1..30) {
                    result.add(single)
                }
            }
        }

        return if (result.isEmpty()) (1..maxWeek.coerceAtMost(16)).toList() else result.toList()
    }

    fun formatWeeks(weeks: List<Int>): String {
        val sorted = weeks.filter { it in 1..30 }.distinct().sorted()
        if (sorted.isEmpty()) return "未设周次"
        if (sorted.size == 1) return "第${sorted.first()}周"

        // Check pure odd or pure even progression
        val allOdd = sorted.all { it % 2 == 1 }
        val allEven = sorted.all { it % 2 == 0 }
        if ((allOdd || allEven) && sorted.size >= 2) {
            val isStepTwo = (0 until sorted.lastIndex).all { sorted[it + 1] - sorted[it] == 2 }
            if (isStepTwo) {
                val tag = if (allOdd) "单周" else "双周"
                return "${sorted.first()}-${sorted.last()}$tag"
            }
        }

        // Collapse contiguous runs
        val segments = mutableListOf<String>()
        var runStart = sorted.first()
        var runPrev = runStart
        for (i in 1 until sorted.size) {
            val cur = sorted[i]
            if (cur == runPrev + 1) {
                runPrev = cur
            } else {
                segments.add(if (runStart == runPrev) "$runStart" else "$runStart-$runPrev")
                runStart = cur
                runPrev = cur
            }
        }
        segments.add(if (runStart == runPrev) "$runStart" else "$runStart-$runPrev")
        return segments.joinToString(",") + "周"
    }

    fun dayOfWeekShort(day: Int): String = when (day) {
        1 -> "周一"
        2 -> "周二"
        3 -> "周三"
        4 -> "周四"
        5 -> "周五"
        6 -> "周六"
        7 -> "周日"
        else -> "周$day"
    }
}
