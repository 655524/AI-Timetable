# 课表 iOS PWA（纯静态前端）

本目录是 **Sakana AI-Timetable** 的纯静态 **PWA（Progressive Web App）** 客户端，无需任何构建工具或打包步骤，直接连接你已部署的 Cloudflare Workers + D1 云端课表 API，适合在 iPhone / iPad Safari 中「添加到主屏幕」作为原生风格液态玻璃课表使用。

## 功能特性

- **iOS 26 液态玻璃视觉**：采用雾海青 `#4A777D` 与锦鲤珊瑚橙 `#FF7868` 配色，支持浅色 / 深色 / 跟随系统主题，适配 iPhone 刘海屏与底部安全区（`viewport-fit=cover`）。
- **周课表视图 & 丝滑切周**：支持左右滑动手势切周、顶部按钮切周、点击周次标题弹窗直达任意周、一键「回本周」、实时当前时间线，以及可选显示周末与非本周课程。
- **今日课程视图**：展示当前正在上的课程进度条、下一节课倒计时、今日完整排课与明日预告。
- **完整 Overrides（调停课 / 补课）支持**：与 `cloudflare-worker/src/index.js` 保持 1:1 排课解析一致，正确呈现单次停课（`CANCEL`）、临时调课（`RESCHEDULE`）与临时加课（`EXTRA`），支持在原时段以虚线标记提示并查看变动原因。
- **课程详情弹窗**：点击任意课程卡片查看节次、起止时间、教室、教师、周次规则、备注及该课程全部关联调停课记录。
- **零硬编码密钥 & 离线缓存**：首次打开时手动输入 Worker 地址与 Token，仅保存在当前浏览器 `localStorage` 中；内置 `manifest.webmanifest` 与 `sw.js` Service Worker 离线壳缓存（API 响应不写入 Service Worker 缓存）。

---

## 目录结构

```text
pwa/
├── index.html              # 主页面（含 iOS PWA Meta 标签）
├── styles.css              # 液态玻璃设计系统与深浅色主题
├── api.js                  # Worker REST API v1 客户端与 localStorage 管理
├── schedule.js             # 周次与 Base + Overrides 排课解析引擎
├── app.js                  # 视图渲染与交互控制器
├── manifest.webmanifest    # PWA 应用清单
├── sw.js                   # Service Worker（静态资源离线缓存）
├── icons/
│   ├── icon.svg
│   └── icon-maskable.svg
└── README.md
```

---

## 部署方式

### 方式一：Cloudflare Pages（推荐，免费且免配置）

1. 登录 [Cloudflare Dashboard](https://dash.cloudflare.com/) → **Workers & Pages** → **创建（Create）** → 切换到 **Pages** → **连接到 Git（Connect to Git）**。
2. 选择仓库 `655524/AI-Timetable`，生产分支选择 **`pwa-ios`**。
3. 构建配置填写：
   - **Framework preset**：`None`
   - **Build command**：留空
   - **Build output directory**：`pwa`
4. 点击 **Save and Deploy**，部署完成后即可获得 `https://<项目名>.pages.dev` 专属 HTTPS 地址。

### 方式二：GitHub Pages

1. 进入仓库 **Settings → Pages**。
2. 若希望直接托管 `pwa/` 目录，可使用 GitHub Actions 将 `pwa-ios` 分支的 `pwa/` 目录发布到 GitHub Pages（或通过第三方静态托管如 Vercel / Netlify，将输出根目录设为 `pwa`）。
3. 所有资源路径均采用相对路径（`./`），兼容根域名与子路径部署。

### 方式三：本地预览调试

在仓库根目录运行任意静态 HTTP 服务器（因 ES Module 与 Service Worker 需要 HTTP 协议，请勿直接 `file://` 打开）：

```bash
python3 -m http.server 8080 --directory pwa
```

随后在浏览器打开 `http://localhost:8080`。

---

## 在 iPhone / iPad 上安装到主屏幕

1. 使用 **Safari** 打开你部署好的 PWA HTTPS 地址。
2. 点击底部工具栏的 **分享** 按钮（方框向上箭头）。
3. 向下滑动并点击 **「添加到主屏幕」**，确认名称后点击 **「添加」**。
4. 从桌面图标启动即可获得全屏无地址栏的原生级体验。

---

## 首次连接配置说明

首次打开 PWA 时会弹出连接配置窗口，填入以下两项即可：

1. **Worker 地址**：你部署的 Cloudflare Worker 公网地址（例如 `https://your-worker.workers.dev`）。
2. **Bearer Token / ADMIN_SECRET**：
   - 推荐使用在 Android 课表 App 中创建的独立 AI Token（`sk-tb-...`，可设为仅只读 `READ_ONLY` 更安全）；
   - 也可直接填写 Worker 环境变量中的 `ADMIN_SECRET`。

点击 **「验证并连接」** 后，PWA 会依次调用 `GET /api/v1/health` 与 `GET /api/v1/auth/me` 校验连通性与权限，验证通过后拉取：

- `GET /api/v1/overview`
- `GET /api/v1/courses`
- `GET /api/v1/overrides`

所有凭据与离线课表快照仅存储于当前设备的浏览器 `localStorage` 中，可随时在「设置」页修改、清除缓存或退出清除密钥。
