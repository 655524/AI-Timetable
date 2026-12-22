package com.sakana.timetable.ai

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.sakana.timetable.data.local.CourseEntity
import com.sakana.timetable.domain.WeekParser

data class ParsedCourseDraft(
    val tempId: Int,
    val name: String,
    val teacher: String,
    val location: String,
    val dayOfWeek: Int,
    val startSection: Int,
    val endSection: Int,
    val weeks: List<Int>,
    val weekRuleDisplay: String,
    val colorHex: String,
    val note: String,
    val selected: Boolean = true,
) {
    fun toCourseEntity(semesterId: Long): CourseEntity = CourseEntity(
        semesterId = semesterId,
        name = name,
        teacher = teacher,
        location = location,
        dayOfWeek = dayOfWeek.coerceIn(1, 7),
        startSection = startSection.coerceIn(1, 14),
        endSection = endSection.coerceIn(startSection.coerceIn(1, 14), 14),
        weeksCsv = WeekParser.toCsv(weeks),
        weekRuleDisplay = WeekParser.formatWeeks(weeks),
        colorHex = colorHex.ifBlank { WeekParser.colorForCourseName(name) },
        note = note,
    )
}

object ImportJsonParser {

    val STANDARD_IMPORT_PROMPT: String = """
请你作为大学课程表结构化解析助手，仔细识别我提供的课表截图、PDF 或教务文本中的所有课程。
请严格仅输出一个 JSON 对象（不要输出多余解释），格式如下：
```json
{
  "courses": [
    {
      "name": "模拟电子技术",
      "teacher": "寇蔷薇",
      "location": "思齐楼 209",
      "dayOfWeek": 1,
      "startSection": 1,
      "endSection": 2,
      "weekRule": "1-16",
      "note": ""
    }
  ]
}
```
解析规则：
1. dayOfWeek：1=周一，2=周二，3=周三，4=周四，5=周五，6=周六，7=周日。
2. startSection / endSection：按教务表节次填写整数（如第1-2节填 1 和 2；第5-7节填 5 和 7）。
3. weekRule：支持 "1-16"、"1-15单"、"2-16双"、"1-8,10-16" 等格式；若同一课程在不同天或不同节次出现，请拆成多条记录。
4. 尽量提取完整教室楼号与房间号、任课教师姓名与实验备注；不确定字段填空字符串 ""。
""".trimIndent()

    fun parseCoursesFromText(rawText: String, maxWeek: Int = 20): Result<List<ParsedCourseDraft>> {
        val cleaned = extractJsonBlock(rawText)
        if (cleaned.isBlank()) {
            return Result.failure(IllegalArgumentException("未在内容中找到有效的 JSON 数据"))
        }

        return try {
            val root = JsonParser.parseString(cleaned)
            val arr = when {
                root.isJsonArray -> root.asJsonArray
                root.isJsonObject -> {
                    val obj = root.asJsonObject
                    when {
                        obj.has("courses") && obj.get("courses").isJsonArray -> obj.getAsJsonArray("courses")
                        obj.has("data") && obj.get("data").isJsonArray -> obj.getAsJsonArray("data")
                        obj.has("schedule") && obj.get("schedule").isJsonArray -> obj.getAsJsonArray("schedule")
                        else -> return Result.failure(IllegalArgumentException("JSON 中未找到 courses 数组"))
                    }
                }
                else -> return Result.failure(IllegalArgumentException("JSON 顶层必须是对象或数组"))
            }

            val drafts = mutableListOf<ParsedCourseDraft>()
            val colorMap = mutableMapOf<String, String>()
            var colorIndex = 0

            arr.forEachIndexed { idx, el ->
                if (!el.isJsonObject) return@forEachIndexed
                val obj = el.asJsonObject
                val name = obj.optStr("name").ifBlank { obj.optStr("courseName") }.trim()
                if (name.isBlank()) return@forEachIndexed

                val day = parseDayOfWeek(obj)
                val start = (obj.optInt("startSection") ?: obj.optInt("startNode") ?: 1).coerceIn(1, 14)
                val step = obj.optInt("step") ?: obj.optInt("duration")
                val end = (obj.optInt("endSection")
                    ?: obj.optInt("endNode")
                    ?: if (step != null) start + step - 1 else start + 1)
                    .coerceIn(start, 14)

                val weeks = parseWeeks(obj, maxWeek)
                val color = obj.optStr("colorHex").ifBlank {
                    colorMap.getOrPut(name) {
                        val c = WeekParser.COURSE_PALETTE[colorIndex % WeekParser.COURSE_PALETTE.size]
                        colorIndex++
                        c
                    }
                }

                drafts.add(
                    ParsedCourseDraft(
                        tempId = idx + 1,
                        name = name,
                        teacher = obj.optStr("teacher").trim(),
                        location = obj.optStr("location").ifBlank { obj.optStr("room") }.trim(),
                        dayOfWeek = day,
                        startSection = start,
                        endSection = end,
                        weeks = weeks,
                        weekRuleDisplay = WeekParser.formatWeeks(weeks),
                        colorHex = color,
                        note = obj.optStr("note").trim(),
                        selected = true,
                    )
                )
            }

            if (drafts.isEmpty()) {
                Result.failure(IllegalArgumentException("JSON 解析成功，但未识别出任何有效课程记录"))
            } else {
                Result.success(drafts)
            }
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("JSON 格式解析失败：${e.message}"))
        }
    }

    private fun extractJsonBlock(raw: String): String {
        val trimmed = raw.trim()
        // Extract fenced code block if present
        val fenceRegex = Regex("```(?:json)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
        val fenced = fenceRegex.find(trimmed)?.groupValues?.getOrNull(1)?.trim()
        if (!fenced.isNullOrBlank()) return fenced

        // Fallback: slice from first { or [ to matching last } or ]
        val firstObj = trimmed.indexOf('{')
        val firstArr = trimmed.indexOf('[')
        val startIdx = listOf(firstObj, firstArr).filter { it >= 0 }.minOrNull() ?: return trimmed
        val endChar = if (trimmed[startIdx] == '{') '}' else ']'
        val endIdx = trimmed.lastIndexOf(endChar)
        return if (endIdx > startIdx) trimmed.substring(startIdx, endIdx + 1) else trimmed
    }

    private fun parseDayOfWeek(obj: JsonObject): Int {
        val num = obj.optInt("dayOfWeek") ?: obj.optInt("day") ?: obj.optInt("weekday")
        if (num != null && num in 1..7) return num
        val str = obj.optStr("dayOfWeek").ifBlank { obj.optStr("day") }
        return when {
            str.contains("一") || str.equals("mon", true) || str.equals("monday", true) -> 1
            str.contains("二") || str.equals("tue", true) || str.equals("tuesday", true) -> 2
            str.contains("三") || str.equals("wed", true) || str.equals("wednesday", true) -> 3
            str.contains("四") || str.equals("thu", true) || str.equals("thursday", true) -> 4
            str.contains("五") || str.equals("fri", true) || str.equals("friday", true) -> 5
            str.contains("六") || str.equals("sat", true) || str.equals("saturday", true) -> 6
            str.contains("日") || str.contains("天") || str.equals("sun", true) || str.equals("sunday", true) -> 7
            else -> 1
        }
    }

    private fun parseWeeks(obj: JsonObject, maxWeek: Int): List<Int> {
        val el: JsonElement? = obj.get("weeks")
        if (el != null && !el.isJsonNull) {
            if (el.isJsonArray) {
                val arr = el.asJsonArray.mapNotNull { runCatching { it.asInt }.getOrNull() }
                    .filter { it in 1..30 }.distinct().sorted()
                if (arr.isNotEmpty()) return arr
            } else if (el.isJsonPrimitive) {
                return WeekParser.parseRule(el.asString, maxWeek)
            }
        }
        val rule = obj.optStr("weekRule").ifBlank { obj.optStr("weeksCsv") }
        if (rule.isNotBlank()) return WeekParser.parseRule(rule, maxWeek)

        val startW = obj.optInt("startWeek")
        val endW = obj.optInt("endWeek")
        if (startW != null && endW != null) {
            val type = obj.optInt("type") ?: 0 // WakeUp format: 0=all, 1=odd, 2=even
            return (startW.coerceIn(1, 30)..endW.coerceIn(startW, 30)).filter { w ->
                when (type) {
                    1 -> w % 2 == 1
                    2 -> w % 2 == 0
                    else -> true
                }
            }
        }
        return (1..maxWeek.coerceAtMost(16)).toList()
    }

    private fun JsonObject.optStr(key: String): String {
        val el = get(key)
        return if (el == null || el.isJsonNull) "" else runCatching { el.asString }.getOrDefault("")
    }

    private fun JsonObject.optInt(key: String): Int? {
        val el = get(key)
        return if (el == null || el.isJsonNull) null else runCatching { el.asInt }.getOrNull()
    }
}
