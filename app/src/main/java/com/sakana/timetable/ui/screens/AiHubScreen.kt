package com.sakana.timetable.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.sakana.timetable.data.local.AiChangeLogEntity
import com.sakana.timetable.data.local.AiClientEntity
import com.sakana.timetable.data.local.AiClientProvider
import com.sakana.timetable.data.local.AiPermission
import com.sakana.timetable.data.local.ChangeStatus
import com.sakana.timetable.server.NetworkUtils
import com.sakana.timetable.ui.MainUiState
import com.sakana.timetable.ui.components.LiquidGlassSurface
import com.sakana.timetable.ui.theme.KoiCoral
import com.sakana.timetable.ui.theme.MistSeaTeal
import com.sakana.timetable.ui.theme.TimetableTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiHubScreen(
    state: MainUiState,
    backdrop: Backdrop?,
    onToggleServer: (Boolean) -> Unit,
    onUpdatePort: (Int) -> Unit,
    onRefreshAddresses: () -> Unit,
    onSetRequireApprovalAll: (Boolean) -> Unit,
    onSetAutoStart: (Boolean) -> Unit,
    onCreateClient: (name: String, providerType: String, permission: String) -> Unit,
    onToggleClientEnabled: (AiClientEntity) -> Unit,
    onChangeClientPermission: (AiClientEntity, String) -> Unit,
    onRotateClientToken: (Long) -> Unit,
    onDeleteClient: (AiClientEntity) -> Unit,
    onApprovePending: (Long) -> Unit,
    onRejectPending: (Long) -> Unit,
    onRollbackChange: (Long) -> Unit,
    onClearLogs: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val colors = TimetableTheme.colors
    val context = LocalContext.current
    val server = state.serverState

    var showPortDialog by remember { mutableStateOf(false) }
    var showCreateClientSheet by remember { mutableStateOf(false) }
    var configSheetClient by remember { mutableStateOf<AiClientEntity?>(null) }

    fun copyToClipboard(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        onShowMessage("已复制 $label")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header
        Column {
            Text(
                text = "MCP · REST · MUSE SKILL",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = MistSeaTeal,
            )
            Text(
                text = "各家 AI 接入中心",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = colors.labelPrimary,
            )
            Text(
                text = "让 Muse、Claude、ChatGPT、Antigravity、Cursor 等凭独立密钥直接登录并读写课表",
                fontSize = 12.5.sp,
                color = colors.labelSecondary,
            )
        }

        // 1) Server Control Hero Card
        LiquidGlassSurface(
            backdrop = backdrop,
            shape = RoundedCornerShape(26.dp),
            blurRadius = 8.dp,
            strongTint = true,
            shimmerBorder = server.isRunning,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(if (server.isRunning) KoiCoral else colors.labelTertiary)
                        )
                        Spacer(Modifier.width(9.dp))
                        Column {
                            Text(
                                text = if (server.isRunning) "内嵌 AI 课表服务运行中" else "内嵌 AI 服务已停止",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.labelPrimary,
                            )
                            Text(
                                text = if (server.isRunning) {
                                    "端口 ${server.port} · 在线 SSE ${server.activeSseClients} · 累计请求 ${server.totalRequests}"
                                } else {
                                    "开启后局域网 / Tailscale 内的各家 AI 即可直连"
                                },
                                fontSize = 11.5.sp,
                                color = colors.labelSecondary,
                            )
                        }
                    }
                    Switch(
                        checked = server.isRunning,
                        onCheckedChange = onToggleServer,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = MistSeaTeal,
                        )
                    )
                }

                if (server.errorMessage != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(server.errorMessage, fontSize = 12.sp, color = colors.danger)
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = colors.divider)
                Spacer(Modifier.height(12.dp))

                // Detected LAN / Tailscale Addresses
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("可用连接地址", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.labelSecondary)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { showPortDialog = true }) {
                            Text("端口 ${state.prefs.serverPort}", fontSize = 12.sp, color = MistSeaTeal)
                        }
                        IconButton(onClick = onRefreshAddresses, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.Refresh, "刷新 IP", tint = colors.labelSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                server.addresses.forEach { addr ->
                    val url = "${addr.baseUrl(state.prefs.serverPort)}/mcp"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.divider.copy(alpha = 0.55f))
                            .clickable { copyToClipboard("MCP 地址", url) }
                            .padding(horizontal = 11.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(addr.label, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = MistSeaTeal)
                            Text(
                                text = url,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                color = colors.labelPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(Icons.Rounded.ContentCopy, "复制", tint = colors.labelSecondary, modifier = Modifier.size(15.dp))
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("全局修改审批保护", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.labelPrimary)
                        Text("开启后，任何 AI 修改课表前都需在手机上点批准", fontSize = 11.sp, color = colors.labelSecondary)
                    }
                    Switch(
                        checked = state.prefs.requireApprovalForAllAi,
                        onCheckedChange = onSetRequireApprovalAll,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = KoiCoral),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("打开 App 自动启动 AI 服务", fontSize = 13.sp, color = colors.labelPrimary)
                    Switch(
                        checked = state.prefs.serverAutoStart,
                        onCheckedChange = onSetAutoStart,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = MistSeaTeal),
                    )
                }
            }
        }

        // 2) Pending Approvals Queue (when AIs propose edits)
        if (state.pendingLogs.isNotEmpty()) {
            LiquidGlassSurface(
                backdrop = backdrop,
                shape = RoundedCornerShape(24.dp),
                blurRadius = 6.dp,
                shimmerBorder = true,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Security, null, tint = KoiCoral, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "待你审批的 AI 修改 (${state.pendingLogs.size})",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = KoiCoral,
                        )
                    }
                    state.pendingLogs.forEach { log ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(KoiCoral.copy(alpha = if (colors.isDark) 0.16f else 0.09f))
                                .padding(12.dp)
                        ) {
                            Text(
                                text = "${log.clientName} · ${log.protocol}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = KoiCoral,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(log.summary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = colors.labelPrimary)
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onApprovePending(log.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = MistSeaTeal),
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Icon(Icons.Rounded.Check, null, modifier = Modifier.size(15.dp), tint = Color.White)
                                    Spacer(Modifier.width(4.dp))
                                    Text("批准生效", color = Color.White, fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = { onRejectPending(log.id) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Icon(Icons.Rounded.Close, null, modifier = Modifier.size(15.dp), tint = colors.labelSecondary)
                                    Spacer(Modifier.width(4.dp))
                                    Text("拒绝", color = colors.labelSecondary, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3) Authorized AI Clients (Accounts / Tokens)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("已授权 AI 凭据 (${state.aiClients.size})", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.labelPrimary)
            Button(
                onClick = { showCreateClientSheet = true },
                colors = ButtonDefaults.buttonColors(containerColor = MistSeaTeal),
                shape = CircleShape,
            ) {
                Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("添加 AI", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        state.aiClients.forEach { client ->
            AiClientCard(
                backdrop = backdrop,
                client = client,
                onToggleEnabled = { onToggleClientEnabled(client) },
                onCyclePermission = {
                    val nextPerm = when (client.permission) {
                        AiPermission.READ_WRITE -> AiPermission.PROPOSE_ONLY
                        AiPermission.PROPOSE_ONLY -> AiPermission.READ_ONLY
                        else -> AiPermission.READ_WRITE
                    }
                    onChangeClientPermission(client, nextPerm)
                },
                onCopyToken = { copyToClipboard("${client.name} 密钥", client.token) },
                onRotateToken = { onRotateClientToken(client.id) },
                onDelete = { onDeleteClient(client) },
                onOpenConfigGuide = { configSheetClient = client },
            )
        }

        // 4) AI Audit Log & 1-Tap Rollback
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("AI 修改审计与回滚", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.labelPrimary)
            if (state.changeLogs.any { it.status != ChangeStatus.PENDING }) {
                TextButton(onClick = onClearLogs) {
                    Text("清空记录", fontSize = 12.sp, color = colors.labelSecondary)
                }
            }
        }

        val historyLogs = remember(state.changeLogs) {
            state.changeLogs.filter { it.status != ChangeStatus.PENDING }
        }
        if (historyLogs.isEmpty()) {
            LiquidGlassSurface(
                backdrop = backdrop,
                shape = RoundedCornerShape(20.dp),
                elevation = 6.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 22.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("暂无 AI 修改记录，连接 Muse 或其他 AI 后每次改动都会在此留痕", fontSize = 12.sp, color = colors.labelTertiary)
                }
            }
        } else {
            historyLogs.take(20).forEach { log ->
                AuditLogRow(backdrop, log, onRollback = { onRollbackChange(log.id) })
            }
        }
    }

    // Port Edit Dialog
    if (showPortDialog) {
        var portText by remember { mutableStateOf(state.prefs.serverPort.toString()) }
        AlertDialog(
            onDismissRequest = { showPortDialog = false },
            title = { Text("修改服务监听端口") },
            text = {
                OutlinedTextField(
                    value = portText,
                    onValueChange = { portText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("端口号 (1024 - 65535)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        portText.toIntOrNull()?.let { onUpdatePort(it) }
                        showPortDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MistSeaTeal),
                ) { Text("保存", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showPortDialog = false }) { Text("取消") }
            }
        )
    }

    // Add AI Client Sheet
    if (showCreateClientSheet) {
        CreateAiClientSheet(
            onDismiss = { showCreateClientSheet = false },
            onCreate = { name, provider, perm ->
                onCreateClient(name, provider, perm)
                showCreateClientSheet = false
            }
        )
    }

    // One-Tap Integration Kit Sheet (MCP + Muse SKILL.md + OpenAPI/curl)
    configSheetClient?.let { client ->
        IntegrationKitSheet(
            client = client,
            addresses = server.addresses,
            port = state.prefs.serverPort,
            onCopy = { label, text -> copyToClipboard(label, text) },
            onDismiss = { configSheetClient = null },
        )
    }
}

@Composable
private fun AiClientCard(
    backdrop: Backdrop?,
    client: AiClientEntity,
    onToggleEnabled: () -> Unit,
    onCyclePermission: () -> Unit,
    onCopyToken: () -> Unit,
    onRotateToken: () -> Unit,
    onDelete: () -> Unit,
    onOpenConfigGuide: () -> Unit,
) {
    val colors = TimetableTheme.colors
    var showFullToken by remember { mutableStateOf(false) }
    val maskedToken = remember(client.token) {
        if (client.token.length > 14) "${client.token.take(10)}••••••••${client.token.takeLast(4)}" else client.token
    }
    val permColor = when (client.permission) {
        AiPermission.READ_WRITE -> MistSeaTeal
        AiPermission.PROPOSE_ONLY -> KoiCoral
        else -> colors.labelSecondary
    }

    LiquidGlassSurface(
        backdrop = backdrop,
        shape = RoundedCornerShape(22.dp),
        blurRadius = 6.dp,
        elevation = 8.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(client.name, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = colors.labelPrimary)
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MistSeaTeal.copy(alpha = 0.14f))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = AiClientProvider.displayName(client.providerType),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.primaryAccent,
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    val usageInfo = if (client.requestCount > 0) {
                        "已调用 ${client.requestCount} 次" + (client.lastClientIp?.let { " · 最近 IP $it" } ?: "")
                    } else {
                        "尚未连接 · 点击下方「配置指南 / Muse 技能」接入"
                    }
                    Text(usageInfo, fontSize = 11.sp, color = colors.labelSecondary)
                }
                Switch(
                    checked = client.enabled,
                    onCheckedChange = { onToggleEnabled() },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = MistSeaTeal),
                )
            }

            Spacer(Modifier.height(10.dp))

            // Token Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.divider.copy(alpha = 0.55f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Key, null, tint = MistSeaTeal, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (showFullToken) client.token else maskedToken,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colors.labelPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(onClick = { showFullToken = !showFullToken }, modifier = Modifier.size(28.dp)) {
                    Icon(
                        if (showFullToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        null,
                        tint = colors.labelSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(onClick = onCopyToken, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.ContentCopy, "复制密钥", tint = MistSeaTeal, modifier = Modifier.size(15.dp))
                }
            }

            Spacer(Modifier.height(10.dp))

            // Action Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(permColor.copy(alpha = 0.14f))
                        .border(0.75.dp, permColor.copy(alpha = 0.4f), CircleShape)
                        .clickable(onClick = onCyclePermission)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "${AiPermission.displayName(client.permission)} ↻",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = permColor,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onOpenConfigGuide) {
                        Icon(Icons.Rounded.Code, null, tint = MistSeaTeal, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("配置 / Muse技能", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MistSeaTeal)
                    }
                    IconButton(onClick = onRotateToken, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Refresh, "重置密钥", tint = colors.labelSecondary, modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, "删除", tint = colors.danger, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun AuditLogRow(
    backdrop: Backdrop?,
    log: AiChangeLogEntity,
    onRollback: () -> Unit,
) {
    val colors = TimetableTheme.colors
    val timeStr = remember(log.createdAt) {
        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(log.createdAt))
    }
    val statusBadge = when (log.status) {
        ChangeStatus.APPLIED -> "已生效" to colors.success
        ChangeStatus.ROLLED_BACK -> "已回滚" to colors.labelTertiary
        ChangeStatus.REJECTED -> "已拒绝" to colors.danger
        else -> log.status to colors.labelSecondary
    }

    LiquidGlassSurface(
        backdrop = backdrop,
        shape = RoundedCornerShape(18.dp),
        blurRadius = 5.dp,
        elevation = 5.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(log.clientName, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MistSeaTeal)
                    Text("· ${log.protocol}", fontSize = 11.sp, color = colors.labelTertiary)
                    Text("· $timeStr", fontSize = 11.sp, color = colors.labelTertiary)
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(statusBadge.second.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(statusBadge.first, fontSize = 10.sp, color = statusBadge.second, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(log.summary, fontSize = 13.sp, color = colors.labelPrimary)
            }

            if (log.status == ChangeStatus.APPLIED && log.beforeSnapshotJson.isNotBlank()) {
                TextButton(onClick = onRollback) {
                    Icon(Icons.Rounded.Undo, null, tint = KoiCoral, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("回滚", fontSize = 12.sp, color = KoiCoral, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateAiClientSheet(
    onDismiss: () -> Unit,
    onCreate: (name: String, providerType: String, permission: String) -> Unit,
) {
    val colors = TimetableTheme.colors
    var provider by remember { mutableStateOf(AiClientProvider.MUSE) }
    var name by remember { mutableStateOf("我的 Muse 助手") }
    var permission by remember { mutableStateOf(AiPermission.READ_WRITE) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surfaceElevated,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(bottom = 32.dp)
        ) {
            Text("新建 AI 接入凭据", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colors.labelPrimary)
            Spacer(Modifier.height(4.dp))
            Text("为每家 AI 分配独立 Bearer Token，随时可降权或撤销", fontSize = 12.sp, color = colors.labelSecondary)

            Spacer(Modifier.height(14.dp))
            Text("选择 AI 类型", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.labelSecondary)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AiClientProvider.all.forEach { (id, label) ->
                    FilterChip(
                        selected = provider == id,
                        onClick = {
                            provider = id
                            name = label
                        },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MistSeaTeal.copy(alpha = 0.22f),
                            selectedLabelColor = MistSeaTeal,
                        )
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("客户端备注名") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            )

            Spacer(Modifier.height(14.dp))
            Text("权限级别", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.labelSecondary)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    AiPermission.READ_WRITE to "完全读写",
                    AiPermission.PROPOSE_ONLY to "修改需审批",
                    AiPermission.READ_ONLY to "仅只读",
                ).forEach { (permId, label) ->
                    FilterChip(
                        selected = permission == permId,
                        onClick = { permission = permId },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = KoiCoral.copy(alpha = 0.2f),
                            selectedLabelColor = KoiCoral,
                        )
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Button(
                onClick = { onCreate(name, provider, permission) },
                colors = ButtonDefaults.buttonColors(containerColor = MistSeaTeal),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text("生成独立密钥并授权", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IntegrationKitSheet(
    client: AiClientEntity,
    addresses: List<com.sakana.timetable.server.DetectedAddress>,
    port: Int,
    onCopy: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = TimetableTheme.colors
    var selectedAddrIdx by remember { mutableIntStateOf(0) }
    var selectedTab by remember { mutableIntStateOf(0) }
    val baseUrl = addresses.getOrNull(selectedAddrIdx)?.baseUrl(port) ?: "http://127.0.0.1:$port"

    val mcpStreamable = remember(baseUrl, client.token) { NetworkUtils.buildMcpStreamableJson(baseUrl, client) }
    val mcpLegacySse = remember(baseUrl, client.token) { NetworkUtils.buildMcpLegacySseJson(baseUrl, client) }
    val museSkillMd = remember(baseUrl, client.token) { NetworkUtils.buildMuseSkillMarkdown(baseUrl, client) }
    val openApiGuide = remember(baseUrl, client.token) { NetworkUtils.buildOpenApiGuide(baseUrl, client) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surfaceElevated,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = KoiCoral, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("${client.name} · 接入配置", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.labelPrimary)
            }

            Spacer(Modifier.height(10.dp))
            Text("选择网络地址（跨网远程联动推荐使用 Tailscale）", fontSize = 11.5.sp, color = colors.labelSecondary)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                addresses.forEachIndexed { idx, addr ->
                    FilterChip(
                        selected = selectedAddrIdx == idx,
                        onClick = { selectedAddrIdx = idx },
                        label = { Text("${addr.label} (${addr.ip})", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MistSeaTeal.copy(alpha = 0.22f),
                            selectedLabelColor = MistSeaTeal,
                        )
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("MCP 配置", "Muse 技能 (SKILL.md)", "OpenAPI / curl").forEachIndexed { idx, title ->
                    FilterChip(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        label = { Text(title) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = KoiCoral.copy(alpha = 0.22f),
                            selectedLabelColor = KoiCoral,
                        )
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            when (selectedTab) {
                0 -> {
                    CodeSnippetBox(
                        title = "方式 A：MCP Streamable HTTP（推荐 · Muse / Claude / Cursor / Antigravity）",
                        code = mcpStreamable,
                        onCopy = { onCopy("MCP Streamable 配置", mcpStreamable) }
                    )
                    Spacer(Modifier.height(12.dp))
                    CodeSnippetBox(
                        title = "方式 B：MCP Legacy SSE（兼容旧版客户端 / URL 带 Token）",
                        code = mcpLegacySse,
                        onCopy = { onCopy("MCP SSE 配置", mcpLegacySse) }
                    )
                }

                1 -> {
                    CodeSnippetBox(
                        title = "直接喂给 Muse / Agent 的 SKILL.md 联动指南（说一句明天有课就能自动加课）",
                        code = museSkillMd,
                        onCopy = { onCopy("Muse SKILL.md", museSkillMd) }
                    )
                }

                else -> {
                    CodeSnippetBox(
                        title = "ChatGPT Custom GPT Actions / Dify / Coze / curl",
                        code = openApiGuide,
                        onCopy = { onCopy("OpenAPI 接入指南", openApiGuide) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CodeSnippetBox(
    title: String,
    code: String,
    onCopy: () -> Unit,
) {
    val colors = TimetableTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.divider.copy(alpha = 0.55f))
            .border(0.75.dp, colors.divider, RoundedCornerShape(16.dp))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(title, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = MistSeaTeal, modifier = Modifier.weight(1f))
            TextButton(onClick = onCopy) {
                Icon(Icons.Rounded.ContentCopy, null, tint = KoiCoral, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("复制", fontSize = 12.sp, color = KoiCoral, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = code,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.labelPrimary,
        )
    }
}
