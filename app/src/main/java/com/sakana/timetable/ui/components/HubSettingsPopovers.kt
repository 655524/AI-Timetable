package com.sakana.timetable.ui.components

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.sakana.timetable.data.local.AiClientEntity
import com.sakana.timetable.data.local.AiClientProvider
import com.sakana.timetable.data.local.AiPermission
import com.sakana.timetable.data.local.SemesterEntity
import com.sakana.timetable.data.local.TimeSlotEntity
import com.sakana.timetable.data.prefs.ThemeMode
import com.sakana.timetable.server.DetectedAddress
import com.sakana.timetable.server.NetworkUtils
import com.sakana.timetable.ui.MainUiState
import com.sakana.timetable.ui.theme.TimetableTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * Exact AndroidReader HomeSettingsSheet sibling:
 * Blooms directly out of the top-right gear LiquidGlassCircleButton from any screen!
 */
@Composable
fun TimetableSettingsPopover(
    visible: Boolean,
    anchorBounds: AnchorBoundsPx?,
    backdrop: Backdrop?,
    state: MainUiState,
    onDismiss: () -> Unit,
    onChangeTheme: (ThemeMode) -> Unit,
    onSetShowWeekend: (Boolean) -> Unit,
    onSetShowNonCurrentWeek: (Boolean) -> Unit,
    onOpenSemesterEditor: (SemesterEntity?, AnchorBoundsPx?) -> Unit,
    onSwitchSemester: (Long) -> Unit,
    onDeleteSemester: (Long) -> Unit,
    onOpenTimeSlotsEditor: (AnchorBoundsPx?) -> Unit,
    onOpenOnboardingGuide: () -> Unit,
    onExportIcs: () -> Unit,
    onExportJson: () -> Unit,
    onResetDemo: () -> Unit,
    onClearSemester: () -> Unit,
) {
    val colors = TimetableTheme.colors
    val glassDivider = if (colors.isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.07f)
    var slotRowCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var newSemCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    val themeLabels = remember { listOf("跟随系统", "浅色", "深色") }
    val themeIndex = when (state.prefs.themeMode) {
        ThemeMode.SYSTEM -> 0
        ThemeMode.LIGHT -> 1
        ThemeMode.DARK -> 2
    }

    LiquidGlassAnchoredMorphPopover(
        visible = visible,
        anchorBounds = anchorBounds,
        backdrop = backdrop,
        expandedWidth = 336.dp,
        expandedHeight = 640.dp,
        expandedCornerRadius = 28.dp,
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("偏好与外观", color = colors.labelPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)

            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("应用外观", color = colors.labelSecondary, fontSize = 12.5.sp)
                LiquidGlassSegmentedControl(
                    items = themeLabels,
                    selectedIndex = themeIndex,
                    onSelect = { idx ->
                        onChangeTheme(
                            when (idx) {
                                1 -> ThemeMode.LIGHT
                                2 -> ThemeMode.DARK
                                else -> ThemeMode.SYSTEM
                            }
                        )
                    },
                    cornerRadius = 12.dp,
                    fontSizeSp = 12f,
                    accentPill = true,
                )
            }

            HorizontalDivider(color = glassDivider, thickness = 0.6.dp)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("课表显示", color = colors.labelSecondary, fontSize = 12.5.sp)
                AppleSwitchRow(
                    title = "显示周六与周日",
                    checked = state.prefs.showWeekend,
                    onCheckedChange = onSetShowWeekend,
                )
                AppleSwitchRow(
                    title = "虚化显示非本周课程",
                    subtitle = "清晰区分当前周与其他周次排课",
                    checked = state.prefs.showNonCurrentWeekCourses,
                    onCheckedChange = onSetShowNonCurrentWeek,
                )
            }

            HorizontalDivider(color = glassDivider, thickness = 0.6.dp)

            // Semesters & Bell Schedule
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("学期与作息时间", color = colors.labelSecondary, fontSize = 12.5.sp)
                    Text(
                        text = "+ 新建学期",
                        color = colors.accentBlue,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .onGloballyPositioned { newSemCoords = it }
                            .clickable { onOpenSemesterEditor(null, newSemCoords.toAnchorBoundsPx()) }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }

                state.allSemesters.forEach { sem ->
                    var editBtnCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
                    val startDate = LocalDate.ofEpochDay(sem.startDateEpochDay)
                    AppleGlassRow(
                        onClick = { onSwitchSemester(sem.id) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sem.name + if (sem.isActive) " · 当前" else "",
                                    color = if (sem.isActive) colors.accentBlue else colors.labelPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "第1周周一 $startDate · ${sem.totalWeeks}周",
                                    color = colors.labelSecondary,
                                    fontSize = 11.sp,
                                )
                            }
                            Text(
                                text = "编辑",
                                color = colors.accentBlue,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .onGloballyPositioned { editBtnCoords = it }
                                    .clickable { onOpenSemesterEditor(sem, editBtnCoords.toAnchorBoundsPx()) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                            if (state.allSemesters.size > 1) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "删除学期",
                                    tint = colors.destructiveRed,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable { onDeleteSemester(sem.id) },
                                )
                            }
                        }
                    }
                }

                AppleActionNavRow(
                    icon = Icons.Rounded.Schedule,
                    title = "自定义上下课作息时间",
                    subtitle = "当前共 ${state.timeSlots.size} 节",
                    onClick = { onOpenTimeSlotsEditor(slotRowCoords.toAnchorBoundsPx()) },
                    modifier = Modifier.onGloballyPositioned { slotRowCoords = it },
                )

                AppleActionNavRow(
                    icon = Icons.Rounded.AutoStories,
                    title = "新手使用教程",
                    subtitle = "3 步快速掌握导课、AI 联动与桌面小组件",
                    iconTint = colors.accentCoral,
                    onClick = {
                        onDismiss()
                        onOpenOnboardingGuide()
                    },
                )
            }

            HorizontalDivider(color = glassDivider, thickness = 0.6.dp)

            // Export & Maintenance
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ApplePrimaryButton(
                    text = "导出 .ics 日历",
                    icon = Icons.Rounded.CalendarMonth,
                    verticalPadding = 11.dp,
                    onClick = { onDismiss(); onExportIcs() },
                    modifier = Modifier.weight(1f),
                )
                AppleSecondaryButton(
                    text = "JSON 备份",
                    icon = Icons.Rounded.Download,
                    verticalPadding = 11.dp,
                    onClick = { onDismiss(); onExportJson() },
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                AppleSecondaryButton(
                    text = "恢复示例课表",
                    icon = Icons.Rounded.Refresh,
                    verticalPadding = 10.dp,
                    onClick = { onResetDemo(); onDismiss() },
                    modifier = Modifier.weight(1f),
                )
                AppleSecondaryButton(
                    text = "清空当前学期",
                    icon = Icons.Rounded.DeleteOutline,
                    textColor = colors.destructiveRed,
                    verticalPadding = 10.dp,
                    onClick = { onClearSemester(); onDismiss() },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun CreateAiClientPopover(
    visible: Boolean,
    anchorBounds: AnchorBoundsPx?,
    backdrop: Backdrop?,
    onCreate: (name: String, providerType: String, permission: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = TimetableTheme.colors
    var provider by remember(visible) { mutableStateOf(AiClientProvider.MUSE) }
    var name by remember(visible) { mutableStateOf("Muse AI 助手") }
    var permIndex by remember(visible) { mutableIntStateOf(0) } // 0=RW, 1=PROPOSE, 2=RO

    LiquidGlassAnchoredMorphPopover(
        visible = visible,
        anchorBounds = anchorBounds,
        backdrop = backdrop,
        expandedWidth = 340.dp,
        expandedHeight = 365.dp,
        expandedCornerRadius = 28.dp,
        triggerStyle = MorphTriggerStyle.CircleGlass,
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column {
                Text("新建 AI 接入凭据", color = colors.labelPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text("为各家 AI 分配独立 Bearer Token，随时可降权或撤销", color = colors.labelSecondary, fontSize = 12.sp)
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("AI 助手类型", color = colors.labelSecondary, fontSize = 12.sp)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AiClientProvider.all.forEach { (id, label) ->
                        AppleSelectablePill(
                            text = label,
                            selected = provider == id,
                            onClick = {
                                provider = id
                                name = label
                            },
                        )
                    }
                }
            }

            AppleGlassTextField(
                value = name,
                onValueChange = { name = it },
                label = "客户端备注名",
                placeholder = "例如：我的 Muse 助手",
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("访问权限", color = colors.labelSecondary, fontSize = 12.sp)
                LiquidGlassSegmentedControl(
                    items = listOf("完全读写", "修改需审批", "仅只读"),
                    selectedIndex = permIndex,
                    onSelect = { permIndex = it },
                    cornerRadius = 12.dp,
                    fontSizeSp = 12f,
                    accentPill = true,
                )
            }

            ApplePrimaryButton(
                text = "生成独立密钥并授权",
                onClick = {
                    val perm = when (permIndex) {
                        0 -> AiPermission.READ_WRITE
                        1 -> AiPermission.PROPOSE_ONLY
                        else -> AiPermission.READ_ONLY
                    }
                    onCreate(name, provider, perm)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun IntegrationKitPopover(
    visible: Boolean,
    client: AiClientEntity?,
    anchorBounds: AnchorBoundsPx?,
    backdrop: Backdrop?,
    addresses: List<DetectedAddress>,
    cloudBaseUrl: String?,
    port: Int,
    onCopy: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = TimetableTheme.colors
    var latchedClient by remember { mutableStateOf(client) }
    if (visible && client != null) latchedClient = client
    val shown = latchedClient

    val effectiveAddresses = remember(addresses, cloudBaseUrl) {
        val list = mutableListOf<DetectedAddress>()
        val cleanCloud = cloudBaseUrl?.trim()?.trimEnd('/')
        if (!cleanCloud.isNullOrBlank()) {
            list.add(
                DetectedAddress(
                    label = "☁️ 云端公网 HTTPS（推荐给云端 AI）",
                    ip = cleanCloud.removePrefix("https://").removePrefix("http://"),
                    priority = -1,
                    explicitBaseUrl = cleanCloud,
                )
            )
        }
        list.addAll(addresses)
        list
    }

    var selectedAddrIdx by remember(visible, effectiveAddresses.size) { mutableIntStateOf(0) }
    var selectedTab by remember(visible) { mutableIntStateOf(1) } // Default directly to Muse SKILL.md!

    LiquidGlassAnchoredMorphPopover(
        visible = visible && shown != null,
        anchorBounds = anchorBounds,
        backdrop = backdrop,
        expandedWidth = 352.dp,
        expandedHeight = 560.dp,
        expandedCornerRadius = 28.dp,
        preferHorizontalCenter = true,
        triggerStyle = MorphTriggerStyle.RowCard,
        onDismiss = onDismiss,
    ) {
        if (shown != null) {
            val activeAddr = effectiveAddresses.getOrNull(selectedAddrIdx)
            val baseUrl = activeAddr?.baseUrl(port) ?: "http://127.0.0.1:$port"
            val mcpStreamable = remember(baseUrl, shown.token) { NetworkUtils.buildMcpStreamableJson(baseUrl, shown) }
            val mcpLegacySse = remember(baseUrl, shown.token) { NetworkUtils.buildMcpLegacySseJson(baseUrl, shown) }
            val museSkillMd = remember(baseUrl, shown.token) { NetworkUtils.buildMuseSkillMarkdown(baseUrl, shown) }
            val openApiGuide = remember(baseUrl, shown.token) { NetworkUtils.buildOpenApiGuide(baseUrl, shown) }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = colors.accentCoral, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("${shown.name} · 接入配置", color = colors.labelPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (!cloudBaseUrl.isNullOrBlank()) "已启用云端公网 HTTPS，优先选第一项发给任意 AI" else "选择连接网络（直接复制下方「AI 技能」即可引导配对云端）",
                        color = colors.labelSecondary,
                        fontSize = 11.5.sp,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        effectiveAddresses.forEachIndexed { idx, addr ->
                            AppleSelectablePill(
                                text = if (addr.isCloudHttps) addr.label else "${addr.label} (${addr.ip})",
                                selected = selectedAddrIdx == idx,
                                accentColor = if (addr.isCloudHttps) colors.accentCoral else colors.accentBlue,
                                onClick = { selectedAddrIdx = idx },
                            )
                        }
                    }
                }

                LiquidGlassSegmentedControl(
                    items = listOf("MCP 配置", "AI 技能", "OpenAPI"),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                    cornerRadius = 12.dp,
                    fontSizeSp = 12f,
                    accentPill = true,
                )

                when (selectedTab) {
                    0 -> {
                        GlassCodeBlock(
                            title = "MCP Streamable HTTP（推荐 · Muse / Claude / Cursor / Antigravity）",
                            code = mcpStreamable,
                            onCopy = { onCopy("MCP Streamable 配置", mcpStreamable) },
                        )
                        if (activeAddr?.isCloudHttps != true) {
                            GlassCodeBlock(
                                title = "MCP Legacy SSE（局域网兼容旧版客户端）",
                                code = mcpLegacySse,
                                onCopy = { onCopy("MCP SSE 配置", mcpLegacySse) },
                            )
                        }
                    }

                    1 -> {
                        GlassCodeBlock(
                            title = "通用 AI 技能模板（SKILL.md · 发给任意 Agent 自动配对云端并读写课表）",
                            code = museSkillMd,
                            onCopy = { onCopy("AI 技能 SKILL.md", museSkillMd) },
                        )
                    }

                    else -> {
                        GlassCodeBlock(
                            title = "ChatGPT Actions / Dify / Coze / curl",
                            code = openApiGuide,
                            onCopy = { onCopy("OpenAPI 指南", openApiGuide) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CloudSyncPopover(
    visible: Boolean,
    anchorBounds: AnchorBoundsPx?,
    backdrop: Backdrop?,
    initialEnabled: Boolean,
    initialBaseUrl: String,
    initialSecret: String,
    lastRevision: Long,
    onTestConnection: (url: String, secret: String, onResult: (Boolean, String) -> Unit) -> Unit,
    onSaveAndSync: (enabled: Boolean, url: String, secret: String, pushImmediately: Boolean) -> Unit,
    onPushForce: () -> Unit,
    onPullForce: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = TimetableTheme.colors
    var enabled by remember { mutableStateOf(initialEnabled) }
    var baseUrl by remember { mutableStateOf(initialBaseUrl) }
    var secret by remember { mutableStateOf(initialSecret) }
    var showSecret by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var testMessage by remember { mutableStateOf<String?>(null) }
    var testOk by remember { mutableStateOf(false) }

    LaunchedEffect(visible) {
        if (visible) {
            enabled = initialEnabled || initialBaseUrl.isBlank()
            baseUrl = initialBaseUrl
            secret = initialSecret
            testMessage = null
        }
    }

    LiquidGlassAnchoredMorphPopover(
        visible = visible,
        anchorBounds = anchorBounds,
        backdrop = backdrop,
        expandedWidth = 346.dp,
        expandedHeight = 520.dp,
        expandedCornerRadius = 28.dp,
        preferHorizontalCenter = true,
        triggerStyle = MorphTriggerStyle.RowCard,
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CloudDone, null, tint = colors.accentBlue, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(7.dp))
                Column {
                    Text("Cloudflare 云端同步", color = colors.labelPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text("24/7 公网 HTTPS · 不抢手机 VPN · 各家 AI 随时直连", color = colors.labelSecondary, fontSize = 11.5.sp)
                }
            }

            AppleSwitchRow(
                title = "启用云端自动双向同步",
                subtitle = "切回 App 自动拉取 AI 修改，手改课表自动推送",
                checked = enabled,
                onCheckedChange = { enabled = it },
            )

            AppleGlassTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it; testMessage = null },
                label = "Cloudflare Worker 公网地址",
                placeholder = "https://ai-timetable-cloud.xxx.workers.dev",
                monospace = true,
            )

            AppleGlassTextField(
                value = secret,
                onValueChange = { secret = it; testMessage = null },
                label = "同步密钥 (ADMIN_SECRET)",
                placeholder = "与 Cloudflare 环境变量一致的密码",
                monospace = true,
                visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                trailing = {
                    Text(
                        if (showSecret) "隐藏" else "显示",
                        color = colors.accentBlue,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clickable { showSecret = !showSecret },
                    )
                },
            )

            if (testMessage != null) {
                Text(
                    text = testMessage!!,
                    color = if (testOk) colors.successGreen else colors.destructiveRed,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                AppleSecondaryButton(
                    text = if (testing) "测试中..." else "测试连接",
                    textColor = colors.accentBlue,
                    verticalPadding = 11.dp,
                    onClick = {
                        if (testing) return@AppleSecondaryButton
                        testing = true
                        onTestConnection(baseUrl, secret) { ok, msg ->
                            testing = false
                            testOk = ok
                            testMessage = msg
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                ApplePrimaryButton(
                    text = "保存并首次推送",
                    containerColor = colors.accentCoral,
                    verticalPadding = 11.dp,
                    onClick = {
                        onSaveAndSync(enabled, baseUrl, secret, true)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1.25f),
                )
            }

            if (initialEnabled && initialBaseUrl.isNotBlank()) {
                HorizontalDivider(
                    color = if (colors.isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.07f),
                    thickness = 0.6.dp,
                )
                Text("手动同步工具（当前已同步至版本 #$lastRevision）", color = colors.labelSecondary, fontSize = 11.5.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    AppleSecondaryButton(
                        text = "本机覆盖云端",
                        icon = Icons.Rounded.CloudUpload,
                        verticalPadding = 10.dp,
                        onClick = { onPushForce(); onDismiss() },
                        modifier = Modifier.weight(1f),
                    )
                    AppleSecondaryButton(
                        text = "云端覆盖本机",
                        icon = Icons.Rounded.CloudDownload,
                        textColor = colors.accentBlue,
                        verticalPadding = 10.dp,
                        onClick = { onPullForce(); onDismiss() },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassCodeBlock(
    title: String,
    code: String,
    onCopy: () -> Unit,
) {
    val colors = TimetableTheme.colors
    AppleGlassRow(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, color = colors.accentBlue, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.accentCoralSoftBg)
                        .clickable(onClick = onCopy)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, tint = colors.accentCoral, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("复制", color = colors.accentCoral, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            Text(
                text = code,
                color = colors.labelPrimary,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

@Composable
fun ServerPortPopover(
    visible: Boolean,
    currentPort: Int,
    anchorBounds: AnchorBoundsPx?,
    backdrop: Backdrop?,
    onSavePort: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = TimetableTheme.colors
    var portText by remember(visible, currentPort) { mutableStateOf(currentPort.toString()) }

    LiquidGlassAnchoredMorphPopover(
        visible = visible,
        anchorBounds = anchorBounds,
        backdrop = backdrop,
        expandedWidth = 300.dp,
        expandedHeight = 210.dp,
        expandedCornerRadius = 24.dp,
        triggerStyle = MorphTriggerStyle.RowCard,
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("修改监听端口", color = colors.labelPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            AppleGlassTextField(
                value = portText,
                onValueChange = { portText = it.filter(Char::isDigit).take(5) },
                placeholder = "1024 - 65535（默认 8765）",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                monospace = true,
            )
            ApplePrimaryButton(
                text = "保存端口",
                onClick = {
                    portText.toIntOrNull()?.let(onSavePort)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun SemesterEditorPopover(
    visible: Boolean,
    semester: SemesterEntity?,
    anchorBounds: AnchorBoundsPx?,
    backdrop: Backdrop?,
    scrimAlphaBoost: Boolean = false,
    onSave: (id: Long, name: String, startDate: LocalDate, totalWeeks: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = TimetableTheme.colors
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var startDate by remember { mutableStateOf(LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))) }
    var totalWeeks by remember { mutableIntStateOf(20) }

    LaunchedEffect(visible, semester) {
        if (visible) {
            name = semester?.name ?: "2027 春季学期"
            startDate = semester?.let { LocalDate.ofEpochDay(it.startDateEpochDay) }
                ?: LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            totalWeeks = semester?.totalWeeks ?: 20
        }
    }

    LiquidGlassAnchoredMorphPopover(
        visible = visible,
        anchorBounds = anchorBounds,
        backdrop = backdrop,
        expandedWidth = 332.dp,
        expandedHeight = 320.dp,
        expandedCornerRadius = 26.dp,
        preferHorizontalCenter = true,
        scrimAlphaBoost = scrimAlphaBoost,
        triggerStyle = MorphTriggerStyle.RowCard,
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(if (semester == null) "新建学期" else "编辑学期", color = colors.labelPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            AppleGlassTextField(
                value = name,
                onValueChange = { name = it },
                label = "学期名称",
                placeholder = "例如：2026 秋季学期",
            )
            AppleSecondaryButton(
                text = "第 1 周周一：$startDate",
                icon = Icons.Rounded.CalendarMonth,
                onClick = {
                    DatePickerDialog(
                        context,
                        { _, y, m, d ->
                            startDate = LocalDate.of(y, m + 1, d).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                        },
                        startDate.year,
                        startDate.monthValue - 1,
                        startDate.dayOfMonth,
                    ).show()
                },
                modifier = Modifier.fillMaxWidth(),
            )
            StepperPillRow(
                label = "学期总周数",
                valueText = "$totalWeeks 周",
                onMinus = { if (totalWeeks > 4) totalWeeks-- },
                onPlus = { if (totalWeeks < 30) totalWeeks++ },
            )
            ApplePrimaryButton(
                text = "保存学期",
                onClick = {
                    onSave(semester?.id ?: 0L, name, startDate, totalWeeks)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun TimeSlotsEditorPopover(
    visible: Boolean,
    initialSlots: List<TimeSlotEntity>,
    anchorBounds: AnchorBoundsPx?,
    backdrop: Backdrop?,
    scrimAlphaBoost: Boolean = false,
    onSave: (List<TimeSlotEntity>) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = TimetableTheme.colors
    var slots by remember { mutableStateOf(initialSlots.sortedBy { it.section }) }
    LaunchedEffect(visible, initialSlots) {
        if (visible) slots = initialSlots.sortedBy { it.section }
    }

    LiquidGlassAnchoredMorphPopover(
        visible = visible,
        anchorBounds = anchorBounds,
        backdrop = backdrop,
        expandedWidth = 346.dp,
        expandedHeight = 560.dp,
        expandedCornerRadius = 28.dp,
        preferHorizontalCenter = true,
        scrimAlphaBoost = scrimAlphaBoost,
        triggerStyle = MorphTriggerStyle.RowCard,
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("作息时间表", color = colors.labelPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (slots.size > 6) {
                        Text(
                            "− 减1节",
                            color = colors.accentCoral,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { slots = slots.dropLast(1) },
                        )
                    }
                    if (slots.size < 14) {
                        Text(
                            "+ 加1节",
                            color = colors.accentBlue,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable {
                                val next = (slots.maxOfOrNull { it.section } ?: 0) + 1
                                slots = slots + TimeSlotEntity(next, "21:00", "21:45", "EVENING")
                            },
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                slots.forEachIndexed { idx, slot ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "第${slot.section}节",
                            color = colors.accentBlue,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(44.dp),
                        )
                        AppleGlassTextField(
                            value = slot.startTime,
                            onValueChange = { v ->
                                slots = slots.toMutableList().also { it[idx] = slot.copy(startTime = v) }
                            },
                            placeholder = "08:00",
                            monospace = true,
                            modifier = Modifier.weight(1f),
                        )
                        AppleGlassTextField(
                            value = slot.endTime,
                            onValueChange = { v ->
                                slots = slots.toMutableList().also { it[idx] = slot.copy(endTime = v) }
                            },
                            placeholder = "08:45",
                            monospace = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            ApplePrimaryButton(
                text = "保存作息时间",
                onClick = {
                    onSave(slots)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
