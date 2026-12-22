package com.sakana.timetable.server

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.sakana.timetable.data.local.AiClientEntity
import com.sakana.timetable.data.repository.TimetableRepository

/**
 * Full Model Context Protocol (MCP) JSON-RPC 2.0 handler supporting both
 * Streamable HTTP (2025-03-26) and Legacy HTTP+SSE (2024-11-05) transports.
 */
class McpHandler(private val repo: TimetableRepository) {
    private val prettyGson = GsonBuilder().setPrettyPrinting().create()

    /**
     * Processes a JSON-RPC request string.
     * Returns null when the message is a JSON-RPC notification (no id -> 202 Accepted).
     */
    suspend fun handleJsonRpc(rawBody: String, client: AiClientEntity): String? {
        val parsed = runCatching { JsonParser.parseString(rawBody) }.getOrNull()
            ?: return errorResponse(JsonNull.INSTANCE, -32700, "Parse error: invalid JSON")

        if (!parsed.isJsonObject) {
            return errorResponse(JsonNull.INSTANCE, -32600, "Invalid Request: expected JSON object")
        }

        val req = parsed.asJsonObject
        val id: JsonElement? = if (req.has("id")) req.get("id") else null
        val method = req.get("method")?.takeIf { it.isJsonPrimitive }?.asString ?: ""
        val params = req.get("params")?.takeIf { it.isJsonObject }?.asJsonObject ?: JsonObject()

        // JSON-RPC Notification (no id) -> acknowledge silently
        if (id == null || method.startsWith("notifications/")) {
            return null
        }

        return when (method) {
            "initialize" -> {
                val requestedVersion = params.get("protocolVersion")?.takeIf { it.isJsonPrimitive }?.asString
                val negotiated = when (requestedVersion) {
                    "2024-11-05" -> "2024-11-05"
                    else -> "2025-03-26"
                }
                val result = JsonObject().apply {
                    addProperty("protocolVersion", negotiated)
                    add("capabilities", JsonObject().apply {
                        add("tools", JsonObject().apply { addProperty("listChanged", false) })
                        add("resources", JsonObject().apply {
                            addProperty("subscribe", false)
                            addProperty("listChanged", false)
                        })
                    })
                    add("serverInfo", JsonObject().apply {
                        addProperty("name", "sakana-timetable")
                        addProperty("version", "1.0.0")
                    })
                    addProperty(
                        "instructions",
                        "这是用户的手机端大学课程表服务（课表 App）。涉及今天、明天、本周、下周或具体时钟时间时，请先调用 get_timetable_overview 获取当前日期、当前周次与节次作息；新增临时补课/停课/调课优先使用 add_course_override，新增常规周循环课程使用 add_course。"
                    )
                }
                okResponse(id, result)
            }

            "ping" -> okResponse(id, JsonObject())

            "tools/list" -> {
                val result = JsonObject().apply { add("tools", buildToolDefinitions()) }
                okResponse(id, result)
            }

            "tools/call" -> {
                val toolName = params.get("name")?.takeIf { it.isJsonPrimitive }?.asString ?: ""
                val args = params.get("arguments")?.takeIf { it.isJsonObject }?.asJsonObject ?: JsonObject()
                val toolResult = executeTool(toolName, args, client)
                okResponse(id, toolResult)
            }

            "resources/list" -> {
                val resources = JsonArray().apply {
                    add(JsonObject().apply {
                        addProperty("uri", "timetable://current")
                        addProperty("name", "当前学期完整课表概览")
                        addProperty("description", "包含当前日期、周次、作息时间表、全部课程与调停课")
                        addProperty("mimeType", "application/json")
                    })
                    add(JsonObject().apply {
                        addProperty("uri", "timetable://week/current")
                        addProperty("name", "本周课表（含调停课）")
                        addProperty("description", "已自动应用单双周与单次调停课后的本周最终排课")
                        addProperty("mimeType", "application/json")
                    })
                }
                okResponse(id, JsonObject().apply { add("resources", resources) })
            }

            "resources/read" -> {
                val uri = params.get("uri")?.takeIf { it.isJsonPrimitive }?.asString ?: ""
                val text = when (uri) {
                    "timetable://current" -> prettyGson.toJson(repo.getOverviewJson().apply {
                        add("allCourses", repo.listCoursesJson().getAsJsonArray("courses"))
                        add("allOverrides", repo.listOverridesJson().getAsJsonArray("overrides"))
                    })
                    "timetable://week/current" -> prettyGson.toJson(repo.getWeekScheduleJson())
                    else -> return errorResponse(id, -32602, "Unknown resource URI: $uri")
                }
                val contents = JsonArray().apply {
                    add(JsonObject().apply {
                        addProperty("uri", uri)
                        addProperty("mimeType", "application/json")
                        addProperty("text", text)
                    })
                }
                okResponse(id, JsonObject().apply { add("contents", contents) })
            }

            else -> errorResponse(id, -32601, "Method not found: $method")
        }
    }

    private suspend fun executeTool(
        name: String,
        args: JsonObject,
        client: AiClientEntity,
    ): JsonObject {
        return try {
            when (name) {
                "get_timetable_overview" -> toolTextResult(prettyGson.toJson(repo.getOverviewJson()))

                "get_week_schedule" -> {
                    val week = args.optInt("week")
                    val date = args.optString("date").takeIf { it.isNotBlank() }
                    toolTextResult(prettyGson.toJson(repo.getWeekScheduleJson(week, date)))
                }

                "list_courses" -> {
                    val week = args.optInt("week")
                    val dow = args.optInt("dayOfWeek")
                    val kw = args.optString("keyword").takeIf { it.isNotBlank() }
                    toolTextResult(prettyGson.toJson(repo.listCoursesJson(week, dow, kw)))
                }

                "find_free_slots" -> {
                    val week = args.optInt("week")
                    val date = args.optString("date").takeIf { it.isNotBlank() }
                    val dow = args.optInt("dayOfWeek")
                    val minSec = args.optInt("minConsecutiveSections") ?: 2
                    toolTextResult(prettyGson.toJson(repo.findFreeSlotsJson(week, date, dow, minSec)))
                }

                "list_overrides" -> toolTextResult(prettyGson.toJson(repo.listOverridesJson()))

                "add_course",
                "update_course",
                "delete_course",
                "batch_upsert_courses",
                "add_course_override",
                "delete_course_override",
                "update_semester",
                "update_time_slots",
                "undo_last_ai_change" -> {
                    val outcome = repo.executeAiMutation(client, "MCP", name, args)
                    val payload = JsonObject().apply {
                        addProperty("ok", outcome.ok)
                        addProperty("status", outcome.status)
                        addProperty("message", outcome.message)
                        if (outcome.data.size() > 0) add("data", outcome.data)
                    }
                    toolTextResult(prettyGson.toJson(payload), isError = !outcome.ok)
                }

                else -> toolTextResult("未知工具：$name", isError = true)
            }
        } catch (e: Exception) {
            toolTextResult("工具调用失败：${e.message ?: e.javaClass.simpleName}", isError = true)
        }
    }

    private fun buildToolDefinitions(): JsonArray = JsonArray().apply {
        add(toolDef(
            "get_timetable_overview",
            "获取当前真实日期、当前教学周次、学期设置、节次作息时间表，以及今天和明天的全部课程。在理解「今天/明天/这周/下午」等自然语言前建议先调用此工具。",
            schema()
        ))
        add(toolDef(
            "get_week_schedule",
            "查询某一周的完整排课（已自动应用单双周与临时调停课）。可传周次 week 或自然日期 date（如 today、tomorrow、2026-12-22）。",
            schema(
                props = mapOf(
                    "week" to prop("integer", "教学周次（如 1-20），省略则查本周"),
                    "date" to prop("string", "可选自然日期，如 today、tomorrow、2026-12-22")
                )
            )
        ))
        add(toolDef(
            "list_courses",
            "列出当前学期所有常规课程及其 courseId、周次、节次与地点，支持按周次、星期或关键词筛选。",
            schema(
                props = mapOf(
                    "week" to prop("integer", "可选：只列出包含该周次的课程"),
                    "dayOfWeek" to prop("integer", "可选：星期几 1(周一)-7(周日)"),
                    "keyword" to prop("string", "可选：按课程名/教师/教室关键词搜索")
                )
            )
        ))
        add(toolDef(
            "find_free_slots",
            "查找某周或某天的连续空闲无课时间段，便于帮用户安排补课、实验或自习且避免冲突。",
            schema(
                props = mapOf(
                    "week" to prop("integer", "教学周次"),
                    "date" to prop("string", "自然日期，如 today、tomorrow、2026-12-22"),
                    "dayOfWeek" to prop("integer", "可选：只看星期几 (1-7)"),
                    "minConsecutiveSections" to prop("integer", "最少连续空闲节数，默认 2")
                )
            )
        ))
        add(toolDef(
            "list_overrides",
            "列出所有单次停课、调课与临时加课记录。",
            schema()
        ))
        add(toolDef(
            "add_course",
            "添加一门常规课程（支持每周循环、单双周、跳周，或传自然日期 date + startTime/endTime 自动换算）。",
            schema(
                required = listOf("name"),
                props = mapOf(
                    "name" to prop("string", "课程名称，如 模拟电子技术"),
                    "teacher" to prop("string", "任课教师"),
                    "location" to prop("string", "上课地点/教室，如 思齐楼 209"),
                    "dayOfWeek" to prop("integer", "星期 1(周一)-7(周日)；若提供了 date 可省略"),
                    "date" to prop("string", "可选自然日期（如 tomorrow、2026-12-22），自动换算周次与星期"),
                    "startSection" to prop("integer", "开始节次 (1-12)"),
                    "endSection" to prop("integer", "结束节次 (1-12)"),
                    "startTime" to prop("string", "可选：开始时间 HH:mm（如 14:00），自动匹配节次"),
                    "endTime" to prop("string", "可选：结束时间 HH:mm（如 15:40），自动匹配节次"),
                    "weekRule" to prop("string", "周次规则，如 1-16、1-15单、2-16双、1-8,10-16"),
                    "weeks" to JsonObject().apply {
                        addProperty("type", "array")
                        addProperty("description", "可选：明确周次数字数组，如 [1,2,3,5]")
                        add("items", JsonObject().apply { addProperty("type", "integer") })
                    },
                    "note" to prop("string", "课程备注"),
                    "colorHex" to prop("string", "可选卡片颜色，如 #4A777D 或 #FF7868")
                )
            )
        ))
        add(toolDef(
            "update_course",
            "修改已有常规课程（支持按 courseId 或 courseName 匹配），只传需要更改的字段即可。",
            schema(
                props = mapOf(
                    "courseId" to prop("integer", "要修改的课程 ID"),
                    "courseName" to prop("string", "按课程名模糊匹配（若不知道 courseId）"),
                    "name" to prop("string", "新课程名"),
                    "teacher" to prop("string", "新教师"),
                    "location" to prop("string", "新教室"),
                    "dayOfWeek" to prop("integer", "新星期 1-7"),
                    "startSection" to prop("integer", "新开始节次"),
                    "endSection" to prop("integer", "新结束节次"),
                    "startTime" to prop("string", "可选：开始时间 HH:mm"),
                    "endTime" to prop("string", "可选：结束时间 HH:mm"),
                    "weekRule" to prop("string", "新周次规则"),
                    "note" to prop("string", "新备注")
                )
            )
        ))
        add(toolDef(
            "delete_course",
            "删除一门常规课程（支持按 courseId 或 courseName 匹配）。",
            schema(
                props = mapOf(
                    "courseId" to prop("integer", "课程 ID"),
                    "courseName" to prop("string", "课程名匹配")
                )
            )
        ))
        add(toolDef(
            "batch_upsert_courses",
            "批量导入多门课程（适合外部 AI 看完课表截图或 PDF 后一次性写入整张课表）。",
            schema(
                required = listOf("courses"),
                props = mapOf(
                    "replaceAll" to prop("boolean", "true 表示清空当前学期后覆盖导入；false 表示追加"),
                    "courses" to JsonObject().apply {
                        addProperty("type", "array")
                        addProperty("description", "课程对象列表，字段同 add_course")
                        add("items", JsonObject().apply { addProperty("type", "object") })
                    }
                )
            )
        ))
        add(toolDef(
            "add_course_override",
            "添加单次临时变动：停课(CANCEL)、调课(RESCHEDULE) 或临时补课/加课(EXTRA)。非常适合处理「明天下午三四节有补课」「这周三的模电停课」「把周二的课调到周五」等日常对话！",
            schema(
                required = listOf("overrideType"),
                props = mapOf(
                    "overrideType" to prop("string", "CANCEL(单周停课) | RESCHEDULE(单周调课) | EXTRA(临时补课/加课)"),
                    "courseId" to prop("integer", "原课程 ID（CANCEL/RESCHEDULE 用）"),
                    "courseName" to prop("string", "原课程名称模糊匹配（CANCEL/RESCHEDULE 用）"),
                    "sourceWeek" to prop("integer", "被取消/调走的原周次"),
                    "sourceDate" to prop("string", "原日期，如 today、2026-12-23"),
                    "targetWeek" to prop("integer", "目标周次（RESCHEDULE/EXTRA 用）"),
                    "targetDate" to prop("string", "目标日期，如 tomorrow、2026-12-24"),
                    "date" to prop("string", "简写日期（同 targetDate，也自动填 sourceWeek）"),
                    "targetDayOfWeek" to prop("integer", "目标星期 1-7"),
                    "targetStartSection" to prop("integer", "目标开始节次"),
                    "targetEndSection" to prop("integer", "目标结束节次"),
                    "startTime" to prop("string", "可选：时钟开始时间 HH:mm（自动换算节次）"),
                    "endTime" to prop("string", "可选：时钟结束时间 HH:mm"),
                    "name" to prop("string", "临时补课的课程名称"),
                    "teacher" to prop("string", "教师"),
                    "location" to prop("string", "教室地点"),
                    "reason" to prop("string", "变动原因，如 老师出差、实验补课、调休")
                )
            )
        ))
        add(toolDef(
            "delete_course_override",
            "删除/撤销某条临时调停课记录。",
            schema(
                required = listOf("overrideId"),
                props = mapOf("overrideId" to prop("integer", "调停课记录 ID"))
            )
        ))
        add(toolDef(
            "update_semester",
            "修改当前学期名称、第一周周一日期或总周数。",
            schema(
                props = mapOf(
                    "name" to prop("string", "学期名称"),
                    "startDate" to prop("string", "第一周周一日期 YYYY-MM-DD"),
                    "totalWeeks" to prop("integer", "总周数 (1-30)")
                )
            )
        ))
        add(toolDef(
            "update_time_slots",
            "更新大学作息节次时间表。",
            schema(
                required = listOf("timeSlots"),
                props = mapOf(
                    "timeSlots" to JsonObject().apply {
                        addProperty("type", "array")
                        addProperty("description", "每节包含 section, startTime(HH:mm), endTime(HH:mm)")
                        add("items", JsonObject().apply { addProperty("type", "object") })
                    }
                )
            )
        ))
        add(toolDef(
            "undo_last_ai_change",
            "撤销最近一次已生效的 AI 课表修改，恢复修改前快照。",
            schema()
        ))
    }

    private fun toolDef(name: String, description: String, inputSchema: JsonObject) = JsonObject().apply {
        addProperty("name", name)
        addProperty("description", description)
        add("inputSchema", inputSchema)
    }

    private fun schema(required: List<String> = emptyList(), props: Map<String, JsonObject> = emptyMap()) =
        JsonObject().apply {
            addProperty("type", "object")
            if (required.isNotEmpty()) {
                add("required", JsonArray().apply { required.forEach { add(it) } })
            }
            add("properties", JsonObject().apply { props.forEach { (k, v) -> add(k, v) } })
        }

    private fun prop(type: String, desc: String) = JsonObject().apply {
        addProperty("type", type)
        addProperty("description", desc)
    }

    private fun toolTextResult(text: String, isError: Boolean = false) = JsonObject().apply {
        add("content", JsonArray().apply {
            add(JsonObject().apply {
                addProperty("type", "text")
                addProperty("text", text)
            })
        })
        if (isError) addProperty("isError", true)
    }

    private fun okResponse(id: JsonElement, result: JsonObject): String = JsonObject().apply {
        addProperty("jsonrpc", "2.0")
        add("id", id)
        add("result", result)
    }.toString()

    private fun errorResponse(id: JsonElement, code: Int, message: String): String = JsonObject().apply {
        addProperty("jsonrpc", "2.0")
        add("id", id)
        add("error", JsonObject().apply {
            addProperty("code", code)
            addProperty("message", message)
        })
    }.toString()

    private fun JsonObject.optString(key: String): String {
        val el = get(key)
        return if (el == null || el.isJsonNull) "" else runCatching { el.asString }.getOrDefault("")
    }

    private fun JsonObject.optInt(key: String): Int? {
        val el = get(key)
        return if (el == null || el.isJsonNull) null else runCatching { el.asInt }.getOrNull()
    }
}
