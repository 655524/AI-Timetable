package com.sakana.timetable.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sakana.timetable.data.local.AiChangeLogEntity
import com.sakana.timetable.data.local.AiClientEntity
import com.sakana.timetable.data.local.AiClientProvider
import com.sakana.timetable.data.local.AiPermission
import com.sakana.timetable.data.local.ChangeStatus
import com.sakana.timetable.ui.MainUiState
import com.sakana.timetable.ui.components.AnchorBoundsPx
import com.sakana.timetable.ui.components.AppleGlassRow
import com.sakana.timetable.ui.components.ApplePrimaryButton
import com.sakana.timetable.ui.components.AppleSecondaryButton
import com.sakana.timetable.ui.components.AppleSectionCard
import com.sakana.timetable.ui.components.AppleSwitchRow
import com.sakana.timetable.ui.components.LiquidGlassCircleButton
import com.sakana.timetable.ui.components.LocalStableStatusBarTop
import com.sakana.timetable.ui.components.MorphIconMotion
import com.sakana.timetable.ui.components.morphTriggerVisibility
import com.sakana.timetable.ui.components.toAnchorBoundsPx
import com.sakana.timetable.ui.theme.TimetableTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AiHubScreen(
    state: MainUiState,
    onToggleServer: (Boolean) -> Unit,
    onOpenCloudSync: (AnchorBoundsPx?) -> Unit,
    onSyncCloudNow: () -> Unit,
    onOpenPortPopover: (AnchorBoundsPx?) -> Unit,
    onRefreshAddresses: () -> Unit,
    onSetRequireApprovalAll: (Boolean) -> Unit,
    onSetAutoStart: (Boolean) -> Unit,
    onOpenCreateClient: (AnchorBoundsPx?) -> Unit,
    onToggleClientEnabled: (AiClientEntity) -> Unit,
    onChangeClientPermission: (AiClientEntity, String) -> Unit,
    onRotateClientToken: (Long) -> Unit,
    onDeleteClient: (AiClientEntity) -> Unit,
    onOpenIntegrationKit: (AiClientEntity, AnchorBoundsPx?) -> Unit,
    onApprovePending: (Long) -> Unit,
    onRejectPending: (Long) -> Unit,
    onRollbackChange: (Long) -> Unit,
    onClearLogs: () -> Unit,
    onOpenSettings: (AnchorBoundsPx?) -> Unit,
    onShowMessage: (String) -> Unit,
    isCreateClientExpanded: Boolean,
    isSettingsExpanded: Boolean,
) {
    val colors = TimetableTheme.colors
    val context = LocalContext.current
    val server = state.serverState

    val liveStatusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val stableStatusBarTop = LocalStableStatusBarTop.current
    val statusBarTop = if (stableStatusBarTop > 0.dp) stableStatusBarTop else liveStatusBarTop

    val pageBg by animateColorAsState(
        targetValue = colors.background,
        animationSpec = tween(280),
        label = "ai_hub_bg"
    )

    var addClientCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var settingsCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var portCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var cloudCardCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    fun copyToClipboard(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        onShowMessage("已复制 $label")
    }

    val historyLogs = remember(state.changeLogs) {
        state.changeLogs.filter { it.status != ChangeStatus.PENDING }.take(20)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBg),
        contentPadding = PaddingValues(
            top = statusBarTop + 10.dp,
            bottom = 128.dp,
            start = 20.dp,
            end = 20.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Exact AndroidReader 34sp Bold Header
        item(key = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("MCP · REST · MUSE SKILL", color = colors.accentBlue, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                    Text(
                        text = "AI 接入",
                        color = colors.labelPrimary,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.8).sp,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    LiquidGlassCircleButton(
                        backdrop = null,
                        icon = Icons.Rounded.Add,
                        contentDescription = "添加 AI 客户端",
                        iconTint = colors.accentBlue,
                        size = 40.dp,
                        iconSize = 21.dp,
                        onClick = { onOpenCreateClient(addClientCoords.toAnchorBoundsPx()) },
                        modifier = Modifier
                            .onGloballyPositioned { addClientCoords = it }
                            .morphTriggerVisibility(expanded = isCreateClientExpanded, iconMotion = MorphIconMotion.OrbPulse),
                    )
                    LiquidGlassCircleButton(
                        backdrop = null,
                        icon = Icons.Rounded.Settings,
                        contentDescription = "应用设置",
                        size = 40.dp,
                        iconSize = 20.dp,
                        onClick = { onOpenSettings(settingsCoords.toAnchorBoundsPx()) },
                        modifier = Modifier
                            .onGloballyPositioned { settingsCoords = it }
                            .morphTriggerVisibility(expanded = isSettingsExpanded, iconMotion = MorphIconMotion.GearSpin),
                    )
                }
            }
        }

        // Cloudflare 24/7 Cloud Sync Hero Card (solves phone VPN conflict & gives Muse permanent public HTTPS!)
        item(key = "cloud_sync_hero") {
            val cloudOn = state.prefs.cloudSyncEnabled && state.prefs.cloudBaseUrl.isNotBlank()
            val cloudState = state.cloudSyncState
            val lastSyncText = remember(state.prefs.cloudLastSyncAt) {
                if (state.prefs.cloudLastSyncAt <= 0L) "尚未同步"
                else SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(state.prefs.cloudLastSyncAt))
            }

            AppleSectionCard(
                cornerRadius = 24.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { cloudCardCoords = it },
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                if (cloudOn) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                                contentDescription = null,
                                tint = if (cloudOn) colors.accentBlue else colors.accentCoral,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (cloudOn) "云端公网同步已连接" else "Cloudflare 云端中转（推荐）",
                                    color = colors.labelPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (cloudOn) {
                                        "版本 #${state.prefs.cloudLastRevision} · 上次同步 $lastSyncText"
                                    } else {
                                        "不抢手机 VPN，给奶蛋 / Muse 24h 公网 HTTPS 直连"
                                    },
                                    color = colors.labelSecondary,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }

                    if (cloudOn) {
                        AppleGlassRow(
                            onClick = { copyToClipboard("云端公网 MCP 地址", "${state.prefs.cloudBaseUrl}/mcp") },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("☁️ 公网 HTTPS MCP 地址（点击复制）", color = colors.accentCoral, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "${state.prefs.cloudBaseUrl}/mcp",
                                        color = colors.labelPrimary,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(Icons.Rounded.ContentCopy, "复制", tint = colors.labelTertiary, modifier = Modifier.size(15.dp))
                            }
                        }
                    }

                    if (cloudState.lastError != null) {
                        Text(cloudState.lastError, color = colors.destructiveRed, fontSize = 11.5.sp)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        ApplePrimaryButton(
                            text = if (cloudOn) "配置云端" else "配置 Cloudflare 云端",
                            containerColor = if (cloudOn) colors.accentBlue else colors.accentCoral,
                            verticalPadding = 11.dp,
                            onClick = { onOpenCloudSync(cloudCardCoords.toAnchorBoundsPx()) },
                            modifier = Modifier.weight(1f),
                        )
                        if (cloudOn) {
                            AppleSecondaryButton(
                                text = if (cloudState.isSyncing) "同步中..." else "立即同步",
                                icon = Icons.Rounded.Sync,
                                textColor = colors.accentBlue,
                                verticalPadding = 11.dp,
                                onClick = { if (!cloudState.isSyncing) onSyncCloudNow() },
                                modifier = Modifier.weight(0.95f),
                            )
                        }
                    }
                }
            }
        }

        // Server Status Hero Card (Local LAN / Tailscale embedded server)
        item(key = "server_hero") {
            AppleSectionCard(cornerRadius = 24.dp, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (server.isRunning) colors.accentCoral else colors.labelTertiary)
                            )
                            Spacer(Modifier.width(9.dp))
                            Column {
                                Text(
                                    text = if (server.isRunning) "内嵌 AI 服务运行中" else "内嵌 AI 服务已停止",
                                    color = colors.labelPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (server.isRunning) "局域网 / Tailscale 内的 AI 可实时改课表" else "开启后即可与 Muse / Claude / ChatGPT 联动",
                                    color = colors.labelSecondary,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                        Switch(
                            checked = server.isRunning,
                            onCheckedChange = onToggleServer,
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = colors.accentBlue),
                        )
                    }

                    // Clean 3-column Apple KPI strip
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        ServerKpiBox(
                            label = "监听端口",
                            value = state.prefs.serverPort.toString(),
                            onClick = { onOpenPortPopover(portCoords.toAnchorBoundsPx()) },
                            modifier = Modifier
                                .weight(1f)
                                .onGloballyPositioned { portCoords = it },
                        )
                        ServerKpiBox(
                            label = "在线 SSE",
                            value = server.activeSseClients.toString(),
                            modifier = Modifier.weight(1f),
                        )
                        ServerKpiBox(
                            label = "累计请求",
                            value = server.totalRequests.toString(),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (server.errorMessage != null) {
                        Text(server.errorMessage, color = colors.destructiveRed, fontSize = 12.sp)
                    }

                    HorizontalDivider(color = colors.divider, thickness = 0.6.dp)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("可用 MCP 地址（点击复制）", color = colors.labelSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onRefreshAddresses)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Icon(Icons.Rounded.Refresh, null, tint = colors.accentBlue, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("刷新 IP", color = colors.accentBlue, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        server.addresses.forEach { addr ->
                            val url = "${addr.baseUrl(state.prefs.serverPort)}/mcp"
                            AppleGlassRow(
                                onClick = { copyToClipboard("MCP 地址", url) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(addr.label, color = colors.accentBlue, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = url,
                                            color = colors.labelPrimary,
                                            fontSize = 12.sp,
                                            fontFamily = FontFamily.Monospace,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Icon(Icons.Rounded.ContentCopy, "复制", tint = colors.labelTertiary, modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }

                    AppleSwitchRow(
                        title = "全局修改审批保护",
                        subtitle = "开启后任何 AI 修改都需手机点批准",
                        checked = state.prefs.requireApprovalForAllAi,
                        onCheckedChange = onSetRequireApprovalAll,
                        accentColor = colors.accentCoral,
                    )
                    AppleSwitchRow(
                        title = "启动 App 自动开启 AI 服务",
                        checked = state.prefs.serverAutoStart,
                        onCheckedChange = onSetAutoStart,
                    )
                }
            }
        }

        // Pending Approvals Section
        if (state.pendingLogs.isNotEmpty()) {
            item(key = "pending_approvals") {
                AppleSectionCard(cornerRadius = 22.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Security, null, tint = colors.accentCoral, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "待审批 AI 修改 (${state.pendingLogs.size})",
                                color = colors.accentCoral,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        state.pendingLogs.forEach { log ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.accentCoralSoftBg)
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("${log.clientName} · ${log.protocol}", color = colors.accentCoral, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(log.summary, color = colors.labelPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ApplePrimaryButton(
                                        text = "批准生效",
                                        icon = Icons.Rounded.Check,
                                        verticalPadding = 9.dp,
                                        onClick = { onApprovePending(log.id) },
                                        modifier = Modifier.weight(1f),
                                    )
                                    AppleSecondaryButton(
                                        text = "拒绝",
                                        icon = Icons.Rounded.Close,
                                        verticalPadding = 9.dp,
                                        onClick = { onRejectPending(log.id) },
                                        modifier = Modifier.weight(0.75f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Authorized AI Clients Header
        item(key = "clients_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("已授权 AI 凭据 (${state.aiClients.size})", color = colors.labelPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "+ 新增 AI",
                    color = colors.accentBlue,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onOpenCreateClient(addClientCoords.toAnchorBoundsPx()) }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }

        items(state.aiClients, key = { "client_${it.id}" }) { client ->
            AppleAiClientCard(
                client = client,
                onToggleEnabled = { onToggleClientEnabled(client) },
                onCyclePermission = {
                    val next = when (client.permission) {
                        AiPermission.READ_WRITE -> AiPermission.PROPOSE_ONLY
                        AiPermission.PROPOSE_ONLY -> AiPermission.READ_ONLY
                        else -> AiPermission.READ_WRITE
                    }
                    onChangeClientPermission(client, next)
                },
                onCopyToken = { copyToClipboard("${client.name} 密钥", client.token) },
                onRotateToken = { onRotateClientToken(client.id) },
                onDelete = { onDeleteClient(client) },
                onOpenConfig = { anchor -> onOpenIntegrationKit(client, anchor) },
            )
        }

        // Audit Log Header
        item(key = "audit_header") {
            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("修改审计与一键回滚", color = colors.labelPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                if (historyLogs.isNotEmpty()) {
                    Text(
                        text = "清空",
                        color = colors.labelSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clickable(onClick = onClearLogs)
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
            }
        }

        if (historyLogs.isEmpty()) {
            item(key = "audit_empty") {
                AppleSectionCard(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 22.dp, horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("暂无修改记录，Muse 或其他 AI 每次改动都会在此留痕并支持回滚", color = colors.labelTertiary, fontSize = 12.5.sp)
                    }
                }
            }
        } else {
            items(historyLogs, key = { "log_${it.id}" }) { log ->
                AppleAuditLogCard(log, onRollback = { onRollbackChange(log.id) })
            }
        }
    }
}

@Composable
private fun ServerKpiBox(
    label: String,
    value: String,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = TimetableTheme.colors
    AppleGlassRow(onClick = onClick, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 9.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value, color = colors.labelPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(label, color = colors.labelSecondary, fontSize = 11.sp)
        }
    }
}

@Composable
private fun AppleAiClientCard(
    client: AiClientEntity,
    onToggleEnabled: () -> Unit,
    onCyclePermission: () -> Unit,
    onCopyToken: () -> Unit,
    onRotateToken: () -> Unit,
    onDelete: () -> Unit,
    onOpenConfig: (AnchorBoundsPx?) -> Unit,
) {
    val colors = TimetableTheme.colors
    var showToken by remember { mutableStateOf(false) }
    var configBtnCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    val masked = remember(client.token) {
        if (client.token.length > 14) "${client.token.take(10)}••••••${client.token.takeLast(4)}" else client.token
    }
    val permColor = when (client.permission) {
        AiPermission.READ_WRITE -> colors.accentBlue
        AiPermission.PROPOSE_ONLY -> colors.accentCoral
        else -> colors.labelSecondary
    }

    AppleSectionCard(cornerRadius = 22.dp, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(client.name, color = colors.labelPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(7.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.accentBlueSoftBg)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(AiClientProvider.displayName(client.providerType), color = colors.accentBlueSoftText, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Text(
                        text = if (client.requestCount > 0) {
                            "已调用 ${client.requestCount} 次" + (client.lastClientIp?.let { " · $it" } ?: "")
                        } else {
                            "点击下方「配置 / Muse 技能」一键接入"
                        },
                        color = colors.labelSecondary,
                        fontSize = 11.5.sp,
                    )
                }
                Switch(
                    checked = client.enabled,
                    onCheckedChange = { onToggleEnabled() },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = colors.accentBlue),
                )
            }

            // Token row
            AppleGlassRow(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 11.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Key, null, tint = colors.accentBlue, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = if (showToken) client.token else masked,
                        color = colors.labelPrimary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        if (showToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = "显隐密钥",
                        tint = colors.labelSecondary,
                        modifier = Modifier
                            .size(22.dp)
                            .clickable { showToken = !showToken }
                            .padding(2.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        Icons.Rounded.ContentCopy,
                        contentDescription = "复制密钥",
                        tint = colors.accentBlue,
                        modifier = Modifier
                            .size(22.dp)
                            .clickable(onClick = onCopyToken)
                            .padding(2.dp),
                    )
                }
            }

            // Footer controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(permColor.copy(alpha = 0.13f))
                        .border(0.7.dp, permColor.copy(alpha = 0.35f), CircleShape)
                        .clickable(onClick = onCyclePermission)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text("${AiPermission.displayName(client.permission)} ↻", color = permColor, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .onGloballyPositioned { configBtnCoords = it }
                            .clip(CircleShape)
                            .background(colors.accentBlueSoftBg)
                            .clickable { onOpenConfig(configBtnCoords.toAnchorBoundsPx()) }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Code, null, tint = colors.accentBlueSoftText, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("配置 / Muse技能", color = colors.accentBlueSoftText, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = "重置密钥",
                        tint = colors.labelSecondary,
                        modifier = Modifier
                            .size(22.dp)
                            .clickable(onClick = onRotateToken)
                            .padding(2.dp),
                    )
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "删除",
                        tint = colors.destructiveRed,
                        modifier = Modifier
                            .size(22.dp)
                            .clickable(onClick = onDelete)
                            .padding(2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AppleAuditLogCard(
    log: AiChangeLogEntity,
    onRollback: () -> Unit,
) {
    val colors = TimetableTheme.colors
    val timeStr = remember(log.createdAt) {
        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(log.createdAt))
    }
    val (statusLabel, statusColor) = when (log.status) {
        ChangeStatus.APPLIED -> "已生效" to colors.successGreen
        ChangeStatus.ROLLED_BACK -> "已回滚" to colors.labelTertiary
        ChangeStatus.REJECTED -> "已拒绝" to colors.destructiveRed
        else -> log.status to colors.labelSecondary
    }

    AppleSectionCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(log.clientName, color = colors.accentBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("${log.protocol} · $timeStr", color = colors.labelTertiary, fontSize = 11.sp)
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(statusColor.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(statusLabel, color = statusColor, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Text(log.summary, color = colors.labelPrimary, fontSize = 13.5.sp)
            }
            if (log.status == ChangeStatus.APPLIED && log.beforeSnapshotJson.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.accentCoralSoftBg)
                        .clickable(onClick = onRollback)
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, null, tint = colors.accentCoral, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("回滚", color = colors.accentCoral, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
