package com.sakana.timetable.server

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject

object OpenApiSpecBuilder {
    private val prettyGson = GsonBuilder().setPrettyPrinting().create()

    fun build(serverBaseUrl: String): String {
        val root = JsonObject().apply {
            addProperty("openapi", "3.1.0")
            add("info", JsonObject().apply {
                addProperty("title", "Sakana AI Timetable API")
                addProperty("version", "1.0.0")
                addProperty(
                    "description",
                    "允许外部各家 AI 助手（Muse、ChatGPT、Claude、Gemini、Antigravity、Dify 等）凭 Bearer Token 读写大学课程表、处理单周调停课与临时补课。"
                )
            })
            add("servers", JsonArray().apply {
                add(JsonObject().apply { addProperty("url", serverBaseUrl) })
            })
            add("security", JsonArray().apply {
                add(JsonObject().apply { add("bearerAuth", JsonArray()) })
            })
            add("components", JsonObject().apply {
                add("securitySchemes", JsonObject().apply {
                    add("bearerAuth", JsonObject().apply {
                        addProperty("type", "http")
                        addProperty("scheme", "bearer")
                        addProperty("bearerFormat", "API Token (sk-tb-...)")
                    })
                })
            })
            add("paths", buildPaths())
        }
        return prettyGson.toJson(root)
    }

    private fun buildPaths(): JsonObject = JsonObject().apply {
        add("/api/v1/auth/me", JsonObject().apply {
            add("get", op("verifyAuth", "验证当前 AI Token 登录状态与权限级别"))
        })
        add("/api/v1/overview", JsonObject().apply {
            add("get", op("getTimetableOverview", "获取当前日期、当前周次、活跃学期、作息时间表及今日/明日课程"))
        })
        add("/api/v1/week", JsonObject().apply {
            add("get", op("getWeekSchedule", "查询指定周次或自然日期（today/tomorrow/YYYY-MM-DD）的完整排课（含调停课）").apply {
                add("parameters", JsonArray().apply {
                    add(queryParam("week", "integer", "周次 (1-20)"))
                    add(queryParam("date", "string", "自然日期，如 today、tomorrow、2026-12-22"))
                })
            })
        })
        add("/api/v1/free-slots", JsonObject().apply {
            add("get", op("findFreeSlots", "查找某周或某天的空闲无课节次，便于 AI 自动安排补课或自习").apply {
                add("parameters", JsonArray().apply {
                    add(queryParam("week", "integer", "周次"))
                    add(queryParam("date", "string", "自然日期，如 tomorrow 或 2026-12-22"))
                    add(queryParam("dayOfWeek", "integer", "星期几 1-7"))
                    add(queryParam("minSections", "integer", "最少连续空闲节数，默认 2"))
                })
            })
        })
        add("/api/v1/courses", JsonObject().apply {
            add("get", op("listCourses", "列出当前学期的常规课程，支持按周次、星期或关键词筛选").apply {
                add("parameters", JsonArray().apply {
                    add(queryParam("week", "integer", "筛选包含该周次的课程"))
                    add(queryParam("dayOfWeek", "integer", "星期几 1-7"))
                    add(queryParam("q", "string", "课程名/教师/教室关键词"))
                })
            })
            add("post", opWithJsonBody(
                "addCourse",
                "添加一门新课程（支持 dayOfWeek 或自然日期 date、节次或 startTime/endTime、weekRule 如 1-16单）",
                jsonSchema(
                    required = listOf("name"),
                    props = mapOf(
                        "name" to prop("string", "课程名称"),
                        "teacher" to prop("string", "授课教师"),
                        "location" to prop("string", "上课教室"),
                        "dayOfWeek" to prop("integer", "星期 1(周一)-7(周日)，也可只传 date"),
                        "date" to prop("string", "自然日期，如 today、tomorrow、2026-12-22"),
                        "startSection" to prop("integer", "开始节次 (1-12)"),
                        "endSection" to prop("integer", "结束节次 (1-12)"),
                        "startTime" to prop("string", "可选：开始时间 HH:mm（自动换算节次）"),
                        "endTime" to prop("string", "可选：结束时间 HH:mm"),
                        "weekRule" to prop("string", "周次规则，如 1-16、1-15单、2-16双、1-8,10-16"),
                        "note" to prop("string", "备注")
                    )
                )
            ))
        })
        add("/api/v1/courses/{id}", JsonObject().apply {
            add("put", opWithJsonBody(
                "updateCourse",
                "按课程 ID 修改课程信息",
                jsonSchema(
                    required = emptyList(),
                    props = mapOf(
                        "name" to prop("string", "课程名称"),
                        "teacher" to prop("string", "授课教师"),
                        "location" to prop("string", "教室"),
                        "dayOfWeek" to prop("integer", "星期 1-7"),
                        "startSection" to prop("integer", "开始节次"),
                        "endSection" to prop("integer", "结束节次"),
                        "weekRule" to prop("string", "周次规则"),
                        "note" to prop("string", "备注")
                    )
                )
            ).apply {
                add("parameters", JsonArray().apply { add(pathParam("id", "integer", "课程 ID")) })
            })
            add("delete", op("deleteCourse", "按课程 ID 删除课程").apply {
                add("parameters", JsonArray().apply { add(pathParam("id", "integer", "课程 ID")) })
            })
        })
        add("/api/v1/courses/batch", JsonObject().apply {
            add("post", opWithJsonBody(
                "batchUpsertCourses",
                "批量导入多门课程（支持追加或覆盖整个学期）",
                jsonSchema(
                    required = listOf("courses"),
                    props = mapOf(
                        "replaceAll" to prop("boolean", "true 表示清空当前学期后覆盖导入，false 表示追加"),
                        "courses" to JsonObject().apply {
                            addProperty("type", "array")
                            add("items", JsonObject().apply { addProperty("type", "object") })
                        }
                    )
                )
            ))
        })
        add("/api/v1/overrides", JsonObject().apply {
            add("get", op("listOverrides", "列出全部临时调课、停课与补课记录"))
            add("post", opWithJsonBody(
                "addCourseOverride",
                "新增单次停课(CANCEL)、调课(RESCHEDULE)或临时补课(EXTRA)，支持自然日期与课程名匹配",
                jsonSchema(
                    required = listOf("overrideType"),
                    props = mapOf(
                        "overrideType" to prop("string", "CANCEL(停课) | RESCHEDULE(调课) | EXTRA(临时补课)"),
                        "courseId" to prop("integer", "目标课程 ID（停课/调课可用 courseId 或 courseName）"),
                        "courseName" to prop("string", "目标课程名称模糊匹配"),
                        "sourceWeek" to prop("integer", "原周次"),
                        "sourceDate" to prop("string", "原日期，如 today、2026-12-23"),
                        "targetWeek" to prop("integer", "目标周次"),
                        "targetDate" to prop("string", "目标日期，如 tomorrow、2026-12-24"),
                        "date" to prop("string", "简写日期（同时作为目标日期）"),
                        "targetDayOfWeek" to prop("integer", "目标星期 1-7"),
                        "targetStartSection" to prop("integer", "目标开始节次"),
                        "targetEndSection" to prop("integer", "目标结束节次"),
                        "startTime" to prop("string", "可选：时钟开始时间 HH:mm"),
                        "endTime" to prop("string", "可选：时钟结束时间 HH:mm"),
                        "name" to prop("string", "临时加课课程名或改名"),
                        "teacher" to prop("string", "教师"),
                        "location" to prop("string", "教室"),
                        "reason" to prop("string", "变动原因，如 老师出差、国庆调休")
                    )
                )
            ))
        })
        add("/api/v1/overrides/{id}", JsonObject().apply {
            add("delete", op("deleteCourseOverride", "撤销/删除一条调停课记录").apply {
                add("parameters", JsonArray().apply { add(pathParam("id", "integer", "记录 ID")) })
            })
        })
        add("/api/v1/semester", JsonObject().apply {
            add("put", opWithJsonBody(
                "updateSemester",
                "修改当前学期名称、第一周周一日期或总周数",
                jsonSchema(
                    required = emptyList(),
                    props = mapOf(
                        "name" to prop("string", "学期名称"),
                        "startDate" to prop("string", "第一周周一日期 YYYY-MM-DD"),
                        "totalWeeks" to prop("integer", "总周数 (1-30)")
                    )
                )
            ))
        })
        add("/api/v1/changes", JsonObject().apply {
            add("get", op("listAiChanges", "查看最近的 AI 修改审计日志与待审批记录"))
        })
        add("/api/v1/undo", JsonObject().apply {
            add("post", op("undoLastChange", "一键回滚最近一次生效的 AI 修改"))
        })
    }

    private fun op(operationId: String, summary: String) = JsonObject().apply {
        addProperty("operationId", operationId)
        addProperty("summary", summary)
        add("responses", JsonObject().apply {
            add("200", JsonObject().apply { addProperty("description", "成功返回 JSON") })
        })
    }

    private fun opWithJsonBody(operationId: String, summary: String, schema: JsonObject) =
        op(operationId, summary).apply {
            add("requestBody", JsonObject().apply {
                addProperty("required", true)
                add("content", JsonObject().apply {
                    add("application/json", JsonObject().apply { add("schema", schema) })
                })
            })
        }

    private fun queryParam(name: String, type: String, desc: String) = JsonObject().apply {
        addProperty("name", name)
        addProperty("in", "query")
        addProperty("required", false)
        addProperty("description", desc)
        add("schema", JsonObject().apply { addProperty("type", type) })
    }

    private fun pathParam(name: String, type: String, desc: String) = JsonObject().apply {
        addProperty("name", name)
        addProperty("in", "path")
        addProperty("required", true)
        addProperty("description", desc)
        add("schema", JsonObject().apply { addProperty("type", type) })
    }

    private fun prop(type: String, desc: String) = JsonObject().apply {
        addProperty("type", type)
        addProperty("description", desc)
    }

    private fun jsonSchema(required: List<String>, props: Map<String, JsonObject>) = JsonObject().apply {
        addProperty("type", "object")
        if (required.isNotEmpty()) {
            add("required", JsonArray().apply { required.forEach { add(it) } })
        }
        add("properties", JsonObject().apply { props.forEach { (k, v) -> add(k, v) } })
    }
}
