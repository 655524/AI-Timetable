# 课表云端中转服务（Cloudflare Workers + D1）

本目录是 **课表（AI-Timetable）** 的免费公网云端中转与同步后端（零依赖纯 ES Module，无需本地安装 Node.js）。

部署完成后你会得到一个**永久公网 HTTPS 地址**（例如 `https://ai-timetable-cloud.你的子域名.workers.dev`）：
- **Muse / Claude / ChatGPT / Antigravity** 24 小时直连这个公网 HTTPS 地址，随时帮你加课、调课、停课、查空档，**完全不受手机开 VPN、切 5G 或锁屏休眠影响**；
- 手机「课表」App 填入该地址与同步密钥后，**打开 App 自动双向同步**。

---

## 零代码网页部署指南（3 分钟完成，全免费）

### 1. 创建免费 D1 数据库
1. 登录 [Cloudflare 控制台](https://dash.cloudflare.com/)；
2. 左侧菜单进入 **存储和数据库（Storage & Databases）→ D1 SQL 数据库**；
3. 点击 **创建（Create）**，名称填 `ai-timetable-db`，地区选离自己近的（如亚太 APAC），点击创建即可（无需手动建表，Worker 启动后会自动建表）。

### 2. 部署 Worker（两种方式任选其一）
- **方式 A（推荐 · 绑定 GitHub 自动部署）**：
  1. 左侧进入 **Compute (Workers) → Workers & Pages → 创建 → 导入存储库（Import a repository）**；
  2. 选择你的仓库 `655524/AI-Timetable`，根目录（Root directory）填写 `cloudflare-worker`，构建命令留空，部署命令保持默认 `npx wrangler deploy`；
  3. 点击部署！
- **方式 B（纯网页复制粘贴，最直接）**：
  1. 左侧进入 **Workers & Pages → 创建 → 从 Hello World 开始**，名称填 `ai-timetable-cloud`；
  2. 点击 **编辑代码（Edit code）**，把本仓库 `cloudflare-worker/src/index.js` 的全部代码复制粘贴覆盖进去，点右上角 **部署（Deploy）**。

### 3. 绑定数据库与同步密钥（最关键一步！）
进入刚部署好的 Worker → **设置（Settings）**：
1. **绑定（Bindings）→ 添加（Add）→ D1 数据库**：
   - 变量名称（Variable name）严格填写：`DB`
   - D1 数据库选择刚才创建的 `ai-timetable-db`，保存。
2. **变量和机密（Variables and Secrets）→ 添加（Add）**：
   - 类型选 **机密（Secret）**（或文本）
   - 变量名称严格填写：`ADMIN_SECRET`
   - 值填写你自己定的一串同步密码（例如 `my-timetable-secret-2026`），保存并重新部署。
3. **【防掉绑定必做】如果第 2 步是通过「导入 GitHub 仓库」部署的**：
   - 绑定好 `DB` 后，务必进入 Worker → **设置（Settings）→ 构建（Builds）**，**关闭 Git 自动部署（或断开自动触发）**；
   - 否则后续仓库推送手机 App 新代码时，Cloudflare 会自动执行 `wrangler deploy`，按仓库里的通用 `wrangler.toml` 覆盖并清空你后台手动添加的 `DB` 绑定（导致出现 `dbReady: false`）。若想保留自动部署，请把你自己的 D1 `database_id` 填进自己分支的 `cloudflare-worker/wrangler.toml` 中。

### 4. 连接手机 App 与外部 AI
1. 在浏览器打开 `https://你的Worker地址/api/v1/health`，看到 `"status": "ok"` 且 `"dbReady": true` 即部署成功；
2. 打开手机 **「课表」App → 底部「AI 接入」→ 点「配置 Cloudflare 云端」**，填入你的 Worker 地址与 `ADMIN_SECRET`，点 **「保存并首次推送」**；
3. 点对应 AI 卡片的 **「接入套件」→「AI 技能」**，顶部选中 **☁️ 云端公网 HTTPS**，复制新的 `SKILL.md` 发给你的 AI 助手，就能随时随地丝滑联动了！
