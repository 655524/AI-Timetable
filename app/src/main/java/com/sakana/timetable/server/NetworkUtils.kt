package com.sakana.timetable.server

import com.sakana.timetable.data.local.AiClientEntity
import java.net.Inet4Address
import java.net.NetworkInterface

data class DetectedAddress(
    val label: String,
    val ip: String,
    val priority: Int,
    val explicitBaseUrl: String? = null,
) {
    fun baseUrl(port: Int): String = explicitBaseUrl?.trimEnd('/') ?: "http://$ip:$port"
    val isCloudHttps: Boolean get() = explicitBaseUrl?.startsWith("https://", ignoreCase = true) == true
}

object NetworkUtils {

    fun detectLocalAddresses(): List<DetectedAddress> {
        val list = mutableListOf<DetectedAddress>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            for (ni in interfaces) {
                if (!ni.isUp || ni.isLoopback) continue
                val ifaceName = ni.name.lowercase()
                for (addr in ni.inetAddresses.toList()) {
                    if (addr !is Inet4Address || addr.isLoopbackAddress) continue
                    val ip = addr.hostAddress ?: continue
                    val (label, priority) = when {
                        ip.startsWith("100.") -> "Tailscale / VPN" to 1
                        ifaceName.startsWith("wlan") || ifaceName.startsWith("ap") -> "Wi-Fi 局域网" to 0
                        ifaceName.startsWith("tun") || ifaceName.startsWith("wg") -> "VPN 隧道" to 2
                        ip.startsWith("192.168.") || ip.startsWith("10.") || ip.startsWith("172.") -> "局域网 ($ifaceName)" to 3
                        else -> "网络 ($ifaceName)" to 4
                    }
                    if (list.none { it.ip == ip }) {
                        list.add(DetectedAddress(label, ip, priority))
                    }
                }
            }
        }
        val sorted = list.sortedBy { it.priority }.toMutableList()
        sorted.add(DetectedAddress("本机 / ADB 转发", "127.0.0.1", 99))
        return sorted
    }

    fun primaryBaseUrl(port: Int): String {
        val addrs = detectLocalAddresses()
        val best = addrs.firstOrNull { it.ip != "127.0.0.1" } ?: addrs.first()
        return best.baseUrl(port)
    }

    fun buildMcpStreamableJson(baseUrl: String, client: AiClientEntity): String = """
{
  "mcpServers": {
    "sakana-timetable": {
      "type": "streamable-http",
      "url": "$baseUrl/mcp",
      "headers": {
        "Authorization": "Bearer ${client.token}"
      }
    }
  }
}
""".trimIndent()

    fun buildMcpLegacySseJson(baseUrl: String, client: AiClientEntity): String = """
{
  "mcpServers": {
    "sakana-timetable": {
      "url": "$baseUrl/sse?token=${client.token}"
    }
  }
}
""".trimIndent()

    fun buildMuseSkillMarkdown(baseUrl: String, client: AiClientEntity): String {
        val isHttpsCloud = baseUrl.startsWith("https://", ignoreCase = true)
        val sseLine = if (isHttpsCloud) "" else "\n- MCP SSE: `$baseUrl/sse?token=${client.token}`"
        return """
---
name: sakana-timetable
description: 当用户提到上课、加课、调课、停课、补课、查课表或询问哪天有空时，自动调用本技能读写「课表」App。
---

# 课表联动技能（Muse / Agent Skill）

当用户用自然语言说类似下面的话时，立即调用已连接的 `sakana-timetable` MCP 工具（或下方 REST API）完成操作：
- 「明天下午三四节在思齐楼 209 有一节模电补课」→ 调用 `add_course_override`（`overrideType: "EXTRA"`, `date: "tomorrow"`, `startSection: 5`, `endSection: 6`, `location: "思齐楼 209"`）
- 「这周三的模拟电子技术停课」→ 调用 `add_course_override`（`overrideType: "CANCEL"`, `courseName: "模拟电子技术"`, `date` 或 `sourceWeek`）
- 「帮我加一门每周二上午 3-4 节的自动控制原理，1-16 周，自动化楼 305」→ 调用 `add_course`
- 「明天有什么课 / 这周四下午有空吗」→ 调用 `get_timetable_overview`、`get_week_schedule` 或 `find_free_slots`

## 推荐调用顺序
1. 涉及「今天 / 明天 / 这周 / 下周 / 下午」等相对时间时，先调用 `get_timetable_overview` 确认当前周次与节次作息表。
2. 工具直接支持传入自然日期 `date`（如 `"today"`, `"tomorrow"`, `"2026-12-22"`）和时钟时间 `startTime`/`endTime`（如 `"14:00"`, `"15:40"`），服务端会自动换算为周次与节次。
3. 停课或调课优先使用 `add_course_override`，不会破坏其他周的常规排课。
4. 写入完成后，用简短中文向用户确认课程名、时间（星期+节次+周次）和地点。

## 连接凭据（${if (isHttpsCloud) "公网云端 24h 直连" else "局域网直连"}）
- Base URL: `$baseUrl`
- MCP Streamable HTTP: `$baseUrl/mcp`$sseLine
- OpenAPI 3.1 Schema: `$baseUrl/openapi.json`
- Header: `Authorization: Bearer ${client.token}`
""".trimIndent()
    }

    fun buildOpenApiGuide(baseUrl: String, client: AiClientEntity): String = """
# ChatGPT Custom GPT Actions / Dify / Coze 接入信息

OpenAPI Schema URL:
$baseUrl/openapi.json

Authentication:
- Type: API Key (Bearer)
- Header: Authorization: Bearer ${client.token}

快速测试 (curl):
curl -H "Authorization: Bearer ${client.token}" "$baseUrl/api/v1/overview"

自然日期快速加一节临时补课 (curl):
curl -X POST "$baseUrl/api/v1/overrides" \
  -H "Authorization: Bearer ${client.token}" \
  -H "Content-Type: application/json" \
  -d '{"overrideType":"EXTRA","name":"模电实验补课","date":"tomorrow","startTime":"14:00","endTime":"15:40","location":"思齐楼 209","reason":"临时补课"}'
""".trimIndent()
}
