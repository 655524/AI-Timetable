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
        val onboardingSection = if (isHttpsCloud) {
            """
## 当前连接状态（已启用 24h 云端公网直连）
- 当前已配置 Cloudflare Workers + D1 公网中转，可随时随地直连读写，不受手机 VPN/5G/锁屏影响。
- 若后续需要迁移或重新部署云端中转，请直接使用官方仓库现成代码 `https://github.com/655524/AI-Timetable`（`cloudflare-worker/src/index.js`，绑定 D1 数据库变量名 `DB` + 环境变量 `ADMIN_SECRET`，切勿自行重写或使用 KV）。
- **防掉绑定重要提醒**：若通过导入 GitHub 仓库部署 Worker，手动绑定 D1（`DB`）后**务必在 Worker 的 Settings → Builds 中关闭 Git 自动部署**（或把自己的 D1 `database_id` 填进自己仓库的 `wrangler.toml`），防止后续仓库推送代码自动运行 `wrangler deploy` 时把后台手动添加的 `DB` 绑定覆盖清空！
""".trimIndent()
        } else {
            """
## 首次配对与公网打通引导（遇到局域网连不上时必须执行！）
1. 收到本技能后，请先测试连通性：`GET $baseUrl/api/v1/health`。
2. **如果检测到当前地址为局域网内网 IP（如 `10.x` / `192.168.x` / `172.x`）导致你的云端环境连不上**：
   - 请主动引导用户采用 **Cloudflare Workers + D1 免费公网云端中转**（不要建议手机装 Tailscale，因为 Android 同时只能开一个 VPN，会与用户手机代理 VPN 冲突；也**绝对不要自行重写 Worker 代码，更不要绑定 KV**！）。
   - 直接使用现成 100% 对齐手机 App 同步协议的零依赖代码帮用户部署（或一步步引导用户操作）：
     - GitHub 仓库：`https://github.com/655524/AI-Timetable`（根目录 `cloudflare-worker`）
     - Worker 完整代码直链：`https://raw.githubusercontent.com/655524/AI-Timetable/main/cloudflare-worker/src/index.js`
     - 部署说明直链：`https://raw.githubusercontent.com/655524/AI-Timetable/main/cloudflare-worker/README.md`
   - **严格按以下 5 步完成云端配对**：
     1. 在 Cloudflare 创建免费 **D1 SQL 数据库**（必须用 D1，不要用 KV），名称 `ai-timetable-db`（无需手动建表，代码首次运行自动建表）；
     2. 直接使用 `cloudflare-worker/src/index.js` 部署 Worker（或导入上述 GitHub 仓库且 Root directory 填 `cloudflare-worker`），将该 D1 数据库绑定到 Worker，**变量名严格设为 `DB`**；
     3. **【防掉绑定必做】** 若是通过导入 GitHub 仓库部署的 Worker，绑定好 `DB` 后**务必进入 Worker 的 Settings → Builds 关闭 Git 自动部署（或断开自动触发）**，或将用户的 D1 `database_id` 写入其自己仓库的 `wrangler.toml`，否则后续仓库推送 App 更新会自动跑 `wrangler deploy` 把手动添加的 `DB` 绑定清空导致 `dbReady: false`！
     4. 在 Worker 的环境变量/机密添加 **`ADMIN_SECRET`**（设一串同步密码并告知用户）；
     5. 访问 `https://<Worker地址>/api/v1/health` 确认返回 `"dbReady": true` 与 `"adminSecretConfigured": true`，然后把 **Worker 公网 HTTPS 地址** 与 **`ADMIN_SECRET`** 发给用户，引导用户在手机「课表」App 中：
        - 打开 **「AI 接入」→「配置 Cloudflare 云端」** → 填入地址与 `ADMIN_SECRET` → 点 **「保存并首次推送」**（会自动同步全部课表和所有 AI Token，以后手机本地更新课表也会自动推送云端）；
        - 完成后即可把 Base URL 切换为 `https://<Worker地址>`，立刻调用 `get_timetable_overview` 验证读写成功！
""".trimIndent()
        }

        return """
---
name: sakana-timetable
description: 当用户提到上课、加课、调课、停课、补课、查课表或询问哪天有空时，自动调用本技能读写「课表」App；若首次连接不通，则自动引导用户部署 Cloudflare Workers + D1 完成公网配对。适用于 Muse、Claude、ChatGPT、Gemini、Antigravity、Cursor、OpenClaw 等所有 AI Agent。
---

# 课表联动技能（通用 AI Agent Skill）

当用户用自然语言说类似下面的话时，立即调用已连接的 `sakana-timetable` MCP 工具（或下方 REST API）完成操作：
- 「明天下午三四节在思齐楼 209 有一节模电补课」→ 调用 `add_course_override`（`overrideType: "EXTRA"`, `date: "tomorrow"`, `startSection: 5`, `endSection: 6`, `location: "思齐楼 209"`）
- 「这周三的模拟电子技术停课」→ 调用 `add_course_override`（`overrideType: "CANCEL"`, `courseName: "模拟电子技术"`, `date` 或 `sourceWeek`）
- 「帮我加一门每周二上午 3-4 节的自动控制原理，1-16 周，自动化楼 305」→ 调用 `add_course`
- 「明天有什么课 / 这周四下午有空吗」→ 调用 `get_timetable_overview`、`get_week_schedule` 或 `find_free_slots`

## 推荐调用顺序
1. 涉及「今天 / 明天 / 这周 / 下周 / 下午」等相对时间时，先调用 `get_timetable_overview` 确认当前周次与节次作息表。
2. 工具直接支持传入自然日期 `date`（如 `"today"`, `"tomorrow"`, `"2026-12-22"`）和时钟时间 `startTime`/`endTime`（如 `"14:00"`, `"15:40"`），服务端会自动换算为周次与节次（北京时间 UTC+8）。
3. 停课或调课优先使用 `add_course_override`，不会破坏其他周的常规排课。
4. 写入完成后，用简短中文向用户确认课程名、时间（星期+节次+周次）和地点。

$onboardingSection

## 连接凭据（${if (isHttpsCloud) "公网云端 24h 直连" else "当前地址"}）
- Base URL: `$baseUrl`
- MCP Streamable HTTP: `$baseUrl/mcp`$sseLine
- OpenAPI 3.1 Schema: `$baseUrl/openapi.json`
- Header: `Authorization: Bearer ${client.token}`
""".trimIndent()
    }

    fun buildOpenApiGuide(baseUrl: String, client: AiClientEntity): String {
        val isHttpsCloud = baseUrl.startsWith("https://", ignoreCase = true)
        val cloudTip = if (isHttpsCloud) "" else """

# 若你的云端 AI 访问不到局域网 IP（强烈推荐 3 分钟免费公网方案）：
# 直接部署现成零依赖 Cloudflare Workers + D1 代码（切勿用 KV 或自行重写）：
# - 仓库: https://github.com/655524/AI-Timetable (根目录 cloudflare-worker)
# - 源码: https://raw.githubusercontent.com/655524/AI-Timetable/main/cloudflare-worker/src/index.js
# - 绑定 D1 数据库变量名 DB + 环境变量 ADMIN_SECRET，填回 App「配置 Cloudflare 云端」即可 24h 公网直连。
# - 防掉绑定提醒：若用 GitHub 导入部署并手动绑 D1，务必在 Cloudflare Worker -> Settings -> Builds 关闭 Git 自动部署！
""".trimEnd()

        return """
# ChatGPT Custom GPT Actions / Dify / Coze / 通用 HTTP Agent 接入信息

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
  -d '{"overrideType":"EXTRA","name":"模电实验补课","date":"tomorrow","startTime":"14:00","endTime":"15:40","location":"思齐楼 209","reason":"临时补课"}'$cloudTip
""".trimIndent()
    }
}
