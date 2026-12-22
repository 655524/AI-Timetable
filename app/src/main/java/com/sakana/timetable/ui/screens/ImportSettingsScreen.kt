package com.sakana.timetable.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sakana.timetable.ai.AiProviderPresets
import com.sakana.timetable.ai.ImportJsonParser
import com.sakana.timetable.domain.WeekParser
import com.sakana.timetable.ui.MainUiState
import com.sakana.timetable.ui.SmartImportUiState
import com.sakana.timetable.ui.components.AiThinkingOrb
import com.sakana.timetable.ui.components.AnchorBoundsPx
import com.sakana.timetable.ui.components.AppleActionNavRow
import com.sakana.timetable.ui.components.AppleGlassRow
import com.sakana.timetable.ui.components.AppleGlassTextField
import com.sakana.timetable.ui.components.ApplePrimaryButton
import com.sakana.timetable.ui.components.AppleSecondaryButton
import com.sakana.timetable.ui.components.AppleSectionCard
import com.sakana.timetable.ui.components.AppleSelectablePill
import com.sakana.timetable.ui.components.LiquidGlassCircleButton
import com.sakana.timetable.ui.components.LiquidGlassSegmentedControl
import com.sakana.timetable.ui.components.LocalStableStatusBarTop
import com.sakana.timetable.ui.components.MorphIconMotion
import com.sakana.timetable.ui.components.morphTriggerVisibility
import com.sakana.timetable.ui.components.toAnchorBoundsPx
import com.sakana.timetable.ui.theme.TimetableTheme
import java.time.LocalDate

@Composable
fun ImportSettingsScreen(
    state: MainUiState,
    importState: SmartImportUiState,
    prefillRawText: String = "",
    onConsumePrefillText: () -> Unit = {},
    onOpenPortalWebImport: () -> Unit,
    onPickImage: (Uri) -> Unit,
    onPickPdf: (Uri) -> Unit,
    onClearImportSource: () -> Unit,
    onRunInAppAiParse: (preset: String, baseUrl: String, apiKey: String, model: String, rawText: String) -> Unit,
    onParseExternalJson: (String) -> Unit,
    onToggleDraftSelected: (Int) -> Unit,
    onCommitDrafts: (replaceExisting: Boolean, sourceLabel: String) -> Unit,
    onExportIcs: () -> Unit,
    onExportJson: () -> Unit,
    onOpenSemesterEditor: (AnchorBoundsPx?) -> Unit,
    onOpenTimeSlotsEditor: (AnchorBoundsPx?) -> Unit,
    onOpenSettings: (AnchorBoundsPx?) -> Unit,
    onShowMessage: (String) -> Unit,
    isSettingsExpanded: Boolean,
) {
    val colors = TimetableTheme.colors
    val context = LocalContext.current

    val liveStatusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val stableStatusBarTop = LocalStableStatusBarTop.current
    val statusBarTop = if (stableStatusBarTop > 0.dp) stableStatusBarTop else liveStatusBarTop

    val pageBg by animateColorAsState(
        targetValue = colors.background,
        animationSpec = tween(280),
        label = "import_page_bg"
    )

    var importTab by remember { mutableIntStateOf(0) }
    var presetId by remember { mutableStateOf(state.prefs.aiProviderPreset) }
    var baseUrl by remember { mutableStateOf(state.prefs.aiBaseUrl) }
    var apiKey by remember { mutableStateOf(state.prefs.aiApiKey) }
    var model by remember { mutableStateOf(state.prefs.aiModel) }
    var showApiKey by remember { mutableStateOf(false) }
    var showModelConfig by remember { mutableStateOf(state.prefs.aiApiKey.isBlank()) }
    var rawAcademicText by remember { mutableStateOf("") }
    var pastedJson by remember { mutableStateOf("") }

    LaunchedEffect(state.prefs.aiApiKey) {
        if (apiKey.isBlank() && state.prefs.aiApiKey.isNotBlank()) apiKey = state.prefs.aiApiKey
    }
    LaunchedEffect(prefillRawText) {
        if (prefillRawText.isNotBlank()) {
            importTab = 0
            rawAcademicText = prefillRawText
            onConsumePrefillText()
        }
    }

    var settingsCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var semesterRowCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var slotRowCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPickImage(uri)
    }
    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onPickPdf(uri)
    }

    fun copyText(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        onShowMessage("已复制 $label")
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
                    Text("MULTIMODAL IMPORT & TOOLS", color = colors.accentBlue, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                    Text(
                        text = "导入",
                        color = colors.labelPrimary,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.8).sp,
                    )
                }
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

        // School Educational Portal WebView Import Hero Card (1-Tap Login & Auto-Extract!)
        item(key = "portal_hero") {
            AppleSectionCard(cornerRadius = 24.dp, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.School, null, tint = colors.accentBlue, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(9.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("教务系统登录导课（推荐）", color = colors.labelPrimary, fontSize = 16.5.sp, fontWeight = FontWeight.Bold)
                            Text("App 内打开学校教务网址登录，进入课表页点「导入课表」自动提取", color = colors.labelSecondary, fontSize = 12.sp)
                        }
                    }
                    ApplePrimaryButton(
                        text = "打开教务网页登录导课",
                        icon = Icons.Rounded.School,
                        containerColor = colors.accentBlue,
                        onClick = onOpenPortalWebImport,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Apple Liquid Glass Segmented Switch
        item(key = "mode_seg") {
            LiquidGlassSegmentedControl(
                items = listOf("App 内 AI 识图/PDF", "外部 AI / JSON 导入"),
                selectedIndex = importTab,
                onSelect = { importTab = it },
                cornerRadius = 14.dp,
                fontSizeSp = 13f,
                accentPill = true,
            )
        }

        // Main Multimodal Import Card
        item(key = "import_card") {
            AppleSectionCard(cornerRadius = 24.dp, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (importTab == 0) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            AppleSecondaryButton(
                                text = "选课表截图",
                                icon = Icons.Rounded.Image,
                                textColor = colors.accentBlue,
                                onClick = {
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                modifier = Modifier.weight(1f),
                            )
                            AppleSecondaryButton(
                                text = "选课表 PDF",
                                icon = Icons.Rounded.PictureAsPdf,
                                textColor = colors.accentCoral,
                                onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                                modifier = Modifier.weight(1f),
                            )
                        }

                        if (importState.sourceSummary.isNotBlank()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.accentBlueSoftBg)
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(importState.sourceSummary, color = colors.accentBlueSoftText, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "清除",
                                    color = colors.accentCoral,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable(onClick = onClearImportSource),
                                )
                            }
                        }

                        AppleGlassTextField(
                            value = rawAcademicText,
                            onValueChange = { rawAcademicText = it },
                            label = "或粘贴教务系统文本 / 补充说明",
                            placeholder = "粘贴复制的教务课表文本，可与截图/PDF 搭配使用",
                            singleLine = false,
                            minLines = 2,
                            maxLines = 4,
                        )

                        // Collapsible Model Settings
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showModelConfig = !showModelConfig }
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "识图模型 · ${AiProviderPresets.byId(presetId).displayName} ($model)",
                                color = colors.accentBlue,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(if (showModelConfig) "收起" else "配置", color = colors.labelSecondary, fontSize = 12.sp)
                        }

                        if (showModelConfig) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                AiProviderPresets.all.forEach { preset ->
                                    AppleSelectablePill(
                                        text = preset.displayName,
                                        selected = presetId == preset.id,
                                        onClick = {
                                            presetId = preset.id
                                            baseUrl = preset.defaultBaseUrl
                                            model = preset.defaultModel
                                        },
                                    )
                                }
                            }
                            AppleGlassTextField(
                                value = baseUrl,
                                onValueChange = { baseUrl = it },
                                label = "Base URL",
                                placeholder = "https://api.openai.com/v1",
                                monospace = true,
                            )
                            AppleGlassTextField(
                                value = apiKey,
                                onValueChange = { apiKey = it },
                                label = "API Key（Ollama 本地可留空）",
                                placeholder = "sk-...",
                                monospace = true,
                                visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                                trailing = {
                                    Text(
                                        if (showApiKey) "隐藏" else "显示",
                                        color = colors.accentBlue,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.clickable { showApiKey = !showApiKey },
                                    )
                                },
                            )
                            AppleGlassTextField(
                                value = model,
                                onValueChange = { model = it },
                                label = "模型名称",
                                placeholder = "gpt-4.1-mini / gemini-2.5-flash / glm-4v-flash",
                                monospace = true,
                            )
                        }

                        if (importState.isLoading) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.accentBlue.copy(alpha = 0.85f))
                                    .padding(vertical = 13.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AiThinkingOrb(size = 20.dp)
                                Spacer(Modifier.width(10.dp))
                                Text("AI 正在解析课表结构...", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            ApplePrimaryButton(
                                text = "开始 AI 智能解析",
                                onClick = { onRunInAppAiParse(presetId, baseUrl, apiKey, model, rawAcademicText) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else {
                        Text(
                            text = "免填 API Key：复制标准提示词，连同课表截图或 PDF 发给 Muse、ChatGPT、Claude 或 DeepSeek，再把返回的 JSON 粘贴到下方即可预览建表。",
                            color = colors.labelSecondary,
                            fontSize = 12.5.sp,
                            lineHeight = 19.sp,
                        )
                        AppleSecondaryButton(
                            text = "一键复制标准课表解析提示词",
                            icon = Icons.Rounded.ContentCopy,
                            textColor = colors.accentCoral,
                            onClick = { copyText("课表解析提示词", ImportJsonParser.STANDARD_IMPORT_PROMPT) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        AppleGlassTextField(
                            value = pastedJson,
                            onValueChange = { pastedJson = it },
                            label = "粘贴 AI 输出的 JSON",
                            placeholder = """{"courses":[{"name":"模拟电子技术","dayOfWeek":1,"startSection":1,"endSection":2,"weekRule":"1-16"}]}""",
                            singleLine = false,
                            minLines = 4,
                            maxLines = 8,
                            monospace = true,
                        )
                        ApplePrimaryButton(
                            text = "解析并预览课程",
                            containerColor = colors.accentCoral,
                            onClick = { onParseExternalJson(pastedJson) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    if (importState.errorMessage != null) {
                        Text(importState.errorMessage, color = colors.destructiveRed, fontSize = 12.sp)
                    }

                    // Draft Preview List
                    if (importState.parsedDrafts.isNotEmpty()) {
                        HorizontalDivider(color = colors.divider, thickness = 0.6.dp)
                        val selectedCount = importState.parsedDrafts.count { it.selected }
                        Text(
                            text = "识别结果预览（已选 $selectedCount / ${importState.parsedDrafts.size} 门）",
                            color = colors.labelPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            importState.parsedDrafts.forEach { draft ->
                                AppleGlassRow(
                                    onClick = { onToggleDraftSelected(draft.tempId) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 11.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            if (draft.selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                            null,
                                            tint = if (draft.selected) colors.accentBlue else colors.labelTertiary,
                                            modifier = Modifier.size(19.dp),
                                        )
                                        Spacer(Modifier.width(9.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(draft.name, color = colors.labelPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                "${WeekParser.dayOfWeekShort(draft.dayOfWeek)} 第${draft.startSection}-${draft.endSection}节 · ${draft.weekRuleDisplay}" +
                                                    if (draft.location.isNotBlank()) " · ${draft.location}" else "",
                                                color = colors.labelSecondary,
                                                fontSize = 11.5.sp,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            AppleSecondaryButton(
                                text = "追加导入",
                                textColor = colors.accentBlue,
                                onClick = { onCommitDrafts(false, if (importTab == 0) "AI 识图导入" else "外部 JSON 导入") },
                                modifier = Modifier.weight(1f),
                            )
                            ApplePrimaryButton(
                                text = "覆盖当前学期",
                                containerColor = colors.accentCoral,
                                onClick = { onCommitDrafts(true, if (importTab == 0) "AI 识图导入" else "外部 JSON 导入") },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // Quick Tools & Export Card
        item(key = "tools_card") {
            AppleSectionCard(cornerRadius = 22.dp, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text("学期、作息与日历互通", color = colors.labelPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    val sem = state.activeSemester
                    AppleActionNavRow(
                        icon = Icons.Rounded.CalendarMonth,
                        title = sem?.name ?: "当前学期",
                        subtitle = sem?.let { "第1周周一 ${LocalDate.ofEpochDay(it.startDateEpochDay)} · 共 ${it.totalWeeks} 周" },
                        trailingText = "编辑",
                        onClick = { onOpenSemesterEditor(semesterRowCoords.toAnchorBoundsPx()) },
                        modifier = Modifier.onGloballyPositioned { semesterRowCoords = it },
                    )
                    AppleActionNavRow(
                        icon = Icons.Rounded.Schedule,
                        title = "上课作息时间表",
                        subtitle = "自定义每节上课与下课时间",
                        trailingText = "${state.timeSlots.size} 节",
                        onClick = { onOpenTimeSlotsEditor(slotRowCoords.toAnchorBoundsPx()) },
                        modifier = Modifier.onGloballyPositioned { slotRowCoords = it },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        AppleSecondaryButton(
                            text = "导出 .ics 日历",
                            icon = Icons.Rounded.CalendarMonth,
                            textColor = colors.accentBlue,
                            verticalPadding = 11.dp,
                            onClick = onExportIcs,
                            modifier = Modifier.weight(1f),
                        )
                        AppleSecondaryButton(
                            text = "导出 JSON 备份",
                            icon = Icons.Rounded.Download,
                            textColor = colors.accentCoral,
                            verticalPadding = 11.dp,
                            onClick = onExportJson,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}
