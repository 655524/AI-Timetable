# 课表（AI-Timetable）

一款采用 **iOS 26 液态玻璃（AGSL RuntimeShader）** 视觉语言、支持**各家 AI 凭独立 Token 登录并实时读写修改**的原生 Android 大学课程表应用。

> 强调色采用 **雾海青 `#4A777D`** 与 **锦鲤珊瑚橙 `#FF7868`**，支持深浅色主题切换。

---

## 核心特性

### 1. 各家 AI 独立密钥接入（本地局域网 + Cloudflare 云端双模式）
支持**两种接入方式**自由切换：
- **☁️ Cloudflare Workers + D1 免费公网云端中转（推荐，见 [cloudflare-worker/README.md](cloudflare-worker/README.md)）**：零依赖部署即可获得 24/7 永久公网 HTTPS 地址，彻底避免手机开 VPN 时的冲突与后台休眠；Muse（奶蛋）、Claude、ChatGPT 等随时随地直连修改，手机 App 切回前台自动双向同步；
- **📱 手机内嵌局域网服务（零云端）**：内置轻量级 HTTP/1.1 + SSE 前台常驻服务，开启后同一 Wi-Fi 或 Tailscale 内的 AI 客户端可直接连接；
- **双 MCP 协议传输**：原生支持 **MCP Streamable HTTP (`POST /mcp`)** 与 **MCP Legacy SSE (`GET /sse` + `POST /messages`)**，兼容 Muse、Claude Desktop、Antigravity、Cursor、Windsurf 等主流客户端；
- **OpenAPI 3.1 + REST API (`GET /openapi.json`)**：可直接导入 ChatGPT Custom GPT Actions、Dify、Coze、n8n 或通过 `curl` 自动化调用；
- **专为自然语言对话优化（Muse 联动）**：
  - 直接跟 Muse 说一句 *「明天下午三四节在思齐楼 209 有一节模电补课」* 或 *「这周三的模拟电子技术停课」*；
  - 服务端自动将自然日期（`today` / `tomorrow` / `YYYY-MM-DD`）换算为教学周次与星期，自动将时钟时间（`14:00`–`15:40`）映射为节次，并支持按课程名模糊匹配调停课、空闲节次查询（`find_free_slots`）；
  - App 内置一键复制 **MCP JSON**、**Muse / Agent `SKILL.md` 联动模板** 与 **OpenAPI / curl**；
- **精细权限与安全审计**：
  - 每个 AI 客户端拥有独立 `sk-tb-...` Bearer Token，支持随时轮换、停用与删除；
  - 三级权限控制：**完全读写 (`READ_WRITE`)** / **修改需审批 (`PROPOSE_ONLY`)** / **仅只读 (`READ_ONLY`)**，另提供全局人工审批开关；
  - 每次 AI 修改均生成实时系统通知、留存完整审计日志与修改前快照，支持**一键回滚撤销**。

### 2. 完整大学课表能力
- **灵活周次与单双周**：支持 `1-16`、`1-15单`、`2-16双`、`1-8,10,12-16` 任意跳周组合；
- **单周调停课与临时加课**：支持单次停课 (`CANCEL`)、临时调课 (`RESCHEDULE`) 与补课/加课 (`EXTRA`)，不破坏常规周循环排课；
- **周视图 & 今日日程**：支持左右滑动切换周次、非本周课程虚化显示、实时当前时间指示线、正在上课进度条与下一节课倒计时；
- **多学期 & 自定义作息时间表**：自由管理多学期、自定义 1–14 节上下课时间，支持导出 `.ics` 系统日历与完整 JSON 备份。

### 3. 双模式多模态智能导入
- **App 内 AI 识图 / PDF / 文本解析**：直接选取课表截图、PDF 文件（`PdfRenderer` 自动渲染页面）或粘贴教务文本，内置 OpenAI、Google Gemini、Anthropic Claude、智谱 GLM、通义千问 Qwen、DeepSeek、OpenRouter、Ollama 本地模型及自定义 OpenAI 兼容接口预设；
- **零 Key 外部 AI / JSON 桥接**：一键复制标准课表解析提示词，发给任意网页/桌面 AI 解析后粘贴 JSON 即可逐条勾选预览导入。

---

## 技术栈

- **语言与架构**：Kotlin + Jetpack Compose + Material 3 + Room + DataStore + Coroutines
- **真液态玻璃渲染**：[Kyant0/AndroidLiquidGlass (Backdrop)](https://github.com/Kyant0/AndroidLiquidGlass) AGSL `RuntimeShader` 透镜折射、色散、高光与自定义滑动水滴放大镜底部导航栏
- **网络与协议**：自研零冗余协程 HTTP/1.1 + MCP (JSON-RPC 2.0 / Streamable HTTP / SSE) + OpenAPI 3.1 服务端，OkHttp + Gson 多模态客户端

---

## 本地编译

要求 JDK 17、Android SDK (`compileSdk 36`, `minSdk 26`, `targetSdk 35`) 与 Gradle 8.10+：

```powershell
gradle assembleRelease
```

编译产物位于 `app/build/outputs/apk/release/app-release.apk`，也可直接前往本仓库 [Releases](https://github.com/655524/AI-Timetable/releases) 下载最新安装包。
