package com.sakana.timetable.ui.screens

import android.app.DatePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.sakana.timetable.ai.AiProviderPresets
import com.sakana.timetable.ai.ImportJsonParser
import com.sakana.timetable.data.local.SemesterEntity
import com.sakana.timetable.data.local.TimeSlotEntity
import com.sakana.timetable.data.prefs.ThemeMode
import com.sakana.timetable.domain.WeekParser
import com.sakana.timetable.ui.MainUiState
import com.sakana.timetable.ui.SmartImportUiState
import com.sakana.timetable.ui.components.AiThinkingOrb
import com.sakana.timetable.ui.components.LiquidGlassSurface
import com.sakana.timetable.ui.theme.KoiCoral
import com.sakana.timetable.ui.theme.MistSeaTeal
import com.sakana.timetable.ui.theme.TimetableTheme
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportSettingsScreen(
    state: MainUiState,
    importState: SmartImportUiState,
    backdrop: Backdrop?,
    onPickImage: (android.net.Uri) -> Unit,
    onPickPdf: (android.net.Uri) -> Unit,
    onClearImportSource: () -> Unit,
    onRunInAppAiParse: (preset: String, baseUrl: String, apiKey: String, model: String, rawText: String) -> Unit,
    onParseExternalJson: (String) -> Unit,
    onToggleDraftSelected: (Int) -> Unit,
    onCommitDrafts: (replaceExisting: Boolean, sourceLabel: String) -> Unit,
    onBuildIcsContent: suspend () -> String?,
    onBuildJsonBackup: suspend () -> String,
    onSaveSemester: (id: Long, name: String, startDate: LocalDate, totalWeeks: Int, makeActive: Boolean) -> Unit,
    onSwitchSemester: (Long) -> Unit,
    onDeleteSemester: (Long) -> Unit,
    onSaveTimeSlots: (List<TimeSlotEntity>) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetShowWeekend: (Boolean) -> Unit,
    onSetShowNonCurrentWeek: (Boolean) -> Unit,
    onResetDemo: () -> Unit,
    onClearSemesterCourses: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val colors = TimetableTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Import mode: 0 = In-app AI multimodal, 1 = External AI / JSON paste
    var importTab by remember { mutableIntStateOf(0) }
    var presetId by remember { mutableStateOf(state.prefs.aiProviderPreset) }
    var baseUrl by remember { mutableStateOf(state.prefs.aiBaseUrl) }
    var apiKey by remember { mutableStateOf(state.prefs.aiApiKey) }
    var model by remember { mutableStateOf(state.prefs.aiModel) }
    var showApiKey by remember { mutableStateOf(false) }
    var rawAcademicText by remember { mutableStateOf("") }
    var pastedJson by remember { mutableStateOf("") }
    var showAiConfigFields by remember { mutableStateOf(state.prefs.aiApiKey.isBlank()) }

    LaunchedEffect(state.prefs.aiProviderPreset, state.prefs.aiBaseUrl, state.prefs.aiModel) {
        if (apiKey.isBlank() && state.prefs.aiApiKey.isNotBlank()) {
            apiKey = state.prefs.aiApiKey
        }
    }

    var showSemesterSheet by remember { mutableStateOf(false) }
    var editingSemester by remember { mutableStateOf<SemesterEntity?>(null) }
    var showTimeSlotsSheet by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPickImage(uri)
    }
    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onPickPdf(uri)
    }
    val icsExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/calendar")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ics = onBuildIcsContent()
                if (ics != null) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(ics.toByteArray()) }
                    }.onSuccess { onShowMessage("已导出 .ics 日历文件，可直接导入系统日历") }
                        .onFailure { onShowMessage("导出失败：${it.message}") }
                }
            }
        }
    }
    val jsonExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val backup = onBuildJsonBackup()
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(backup.toByteArray()) }
                }.onSuccess { onShowMessage("已导出完整课表 JSON 备份") }
                    .onFailure { onShowMessage("导出失败：${it.message}") }
            }
        }
    }

    fun copyText(label: String, text: String) {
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
        Column {
            Text("SMART IMPORT & SETTINGS", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = MistSeaTeal)
            Text("智能导入与设置", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = colors.labelPrimary)
        }

        // 1) Dual-Mode Multimodal Smart Import Card
        LiquidGlassSurface(
            backdrop = backdrop,
            shape = RoundedCornerShape(26.dp),
            blurRadius = 8.dp,
            strongTint = true,
            shimmerBorder = importState.isLoading,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = KoiCoral, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("多模态课表智能导入", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = colors.labelPrimary)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "支持截图、PDF、教务文本自动解析建表；也可由外部 AI 看图后粘贴 JSON 或直连 MCP 写入",
                    fontSize = 12.sp,
                    color = colors.labelSecondary,
                )

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = importTab == 0,
                        onClick = { importTab = 0 },
                        label = { Text("App 内 AI 识图/PDF") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MistSeaTeal.copy(alpha = 0.22f),
                            selectedLabelColor = MistSeaTeal,
                        )
                    )
                    FilterChip(
                        selected = importTab == 1,
                        onClick = { importTab = 1 },
                        label = { Text("外部 AI / JSON 粘贴") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = KoiCoral.copy(alpha = 0.22f),
                            selectedLabelColor = KoiCoral,
                        )
                    )
                }

                Spacer(Modifier.height(12.dp))

                if (importTab == 0) {
                    // File pickers
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Rounded.Image, null, tint = MistSeaTeal, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("选课表截图", color = colors.labelPrimary, fontSize = 12.5.sp)
                        }
                        OutlinedButton(
                            onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, null, tint = KoiCoral, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("选课表 PDF", color = colors.labelPrimary, fontSize = 12.5.sp)
                        }
                    }

                    if (importState.sourceSummary.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MistSeaTeal.copy(alpha = 0.14f))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(importState.sourceSummary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MistSeaTeal)
                            TextButton(onClick = onClearImportSource) { Text("清除", fontSize = 11.sp, color = KoiCoral) }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = rawAcademicText,
                        onValueChange = { rawAcademicText = it },
                        label = { Text("或直接粘贴教务系统文本 / 补充说明") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAiConfigFields = !showAiConfigFields }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "识图 AI 模型配置：${AiProviderPresets.byId(presetId).displayName} ($model)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MistSeaTeal,
                        )
                        Text(if (showAiConfigFields) "收起" else "展开配置", fontSize = 11.5.sp, color = colors.labelSecondary)
                    }

                    if (showAiConfigFields) {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            AiProviderPresets.all.forEach { preset ->
                                FilterChip(
                                    selected = presetId == preset.id,
                                    onClick = {
                                        presetId = preset.id
                                        baseUrl = preset.defaultBaseUrl
                                        model = preset.defaultModel
                                    },
                                    label = { Text(preset.displayName, fontSize = 11.sp) },
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = baseUrl,
                            onValueChange = { baseUrl = it },
                            label = { Text("Base URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            label = { Text("API Key（Ollama 本地可留空）") },
                            singleLine = true,
                            visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                TextButton(onClick = { showApiKey = !showApiKey }) {
                                    Text(if (showApiKey) "隐藏" else "显示", fontSize = 11.sp)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = model,
                            onValueChange = { model = it },
                            label = { Text("模型名称（如 gpt-4.1-mini / gemini-2.5-flash / glm-4v-flash）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { onRunInAppAiParse(presetId, baseUrl, apiKey, model, rawAcademicText) },
                        enabled = !importState.isLoading,
                        colors = ButtonDefaults.buttonColors(containerColor = MistSeaTeal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        if (importState.isLoading) {
                            AiThinkingOrb(size = 22.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("AI 正在识别课表结构...", color = Color.White, fontWeight = FontWeight.SemiBold)
                        } else {
                            Text("开始 AI 智能解析", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    // External AI / JSON Bridge
                    Text(
                        "零 Key 玩法：点击下方复制标准提示词，连同你的课表截图/PDF 发给 Muse、ChatGPT、Claude 或 DeepSeek，然后把返回的 JSON 粘贴到下面即可一键建表！",
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = colors.labelSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { copyText("课表解析提示词", ImportJsonParser.STANDARD_IMPORT_PROMPT) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, tint = KoiCoral, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("一键复制标准课表解析提示词", color = KoiCoral, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = pastedJson,
                        onValueChange = { pastedJson = it },
                        label = { Text("粘贴 AI 返回的 JSON 内容") },
                        placeholder = { Text("""{"courses":[{"name":"模拟电子技术","dayOfWeek":1,"startSection":1,"endSection":2,"weekRule":"1-16"}]}""") },
                        minLines = 4,
                        maxLines = 7,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { onParseExternalJson(pastedJson) },
                        colors = ButtonDefaults.buttonColors(containerColor = KoiCoral),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text("解析并预览课程", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }

                if (importState.errorMessage != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(importState.errorMessage, fontSize = 12.sp, color = colors.danger)
                }

                // Interactive Parsed Draft Preview List
                if (importState.parsedDrafts.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = colors.divider)
                    Spacer(Modifier.height(12.dp))
                    val selectedCount = importState.parsedDrafts.count { it.selected }
                    Text(
                        "解析预览（已选 $selectedCount / ${importState.parsedDrafts.size} 门）",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.labelPrimary,
                    )
                    Spacer(Modifier.height(8.dp))
                    importState.parsedDrafts.forEach { draft ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.divider.copy(alpha = 0.45f))
                                .clickable { onToggleDraftSelected(draft.tempId) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                if (draft.selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                null,
                                tint = if (draft.selected) MistSeaTeal else colors.labelTertiary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(draft.name, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = colors.labelPrimary)
                                Text(
                                    "${WeekParser.dayOfWeekShort(draft.dayOfWeek)} 第${draft.startSection}-${draft.endSection}节 · ${draft.weekRuleDisplay}" +
                                        if (draft.location.isNotBlank()) " · ${draft.location}" else "",
                                    fontSize = 11.5.sp,
                                    color = colors.labelSecondary,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { onCommitDrafts(false, if (importTab == 0) "AI 识图导入" else "外部 JSON 导入") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("追加导入", color = MistSeaTeal, fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = { onCommitDrafts(true, if (importTab == 0) "AI 识图导入" else "外部 JSON 导入") },
                            colors = ButtonDefaults.buttonColors(containerColor = KoiCoral),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("覆盖当前学期", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // 2) Export & Backup Card
        LiquidGlassSurface(
            backdrop = backdrop,
            shape = RoundedCornerShape(22.dp),
            elevation = 8.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("日历与备份导出", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.labelPrimary)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            val semName = state.activeSemester?.name ?: "timetable"
                            icsExportLauncher.launch("${semName}.ics")
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Rounded.CalendarMonth, null, tint = MistSeaTeal, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("导出 .ics 日历", fontSize = 12.5.sp, color = colors.labelPrimary)
                    }
                    OutlinedButton(
                        onClick = {
                            val semName = state.activeSemester?.name ?: "timetable"
                            jsonExportLauncher.launch("${semName}_backup.json")
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Rounded.Download, null, tint = KoiCoral, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("导出 JSON 备份", fontSize = 12.5.sp, color = colors.labelPrimary)
                    }
                }
            }
        }

        // 3) Semester & Bell Schedule Card
        LiquidGlassSurface(
            backdrop = backdrop,
            shape = RoundedCornerShape(22.dp),
            elevation = 8.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("学期与作息时间", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.labelPrimary)
                    TextButton(onClick = {
                        editingSemester = null
                        showSemesterSheet = true
                    }) {
                        Icon(Icons.Rounded.Add, null, tint = MistSeaTeal, modifier = Modifier.size(16.dp))
                        Text("新建学期", fontSize = 12.sp, color = MistSeaTeal)
                    }
                }

                state.allSemesters.forEach { sem ->
                    val startDate = LocalDate.ofEpochDay(sem.startDateEpochDay)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (sem.isActive) MistSeaTeal.copy(alpha = if (colors.isDark) 0.24f else 0.13f)
                                else colors.divider.copy(alpha = 0.4f)
                            )
                            .clickable { onSwitchSemester(sem.id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = sem.name + if (sem.isActive) " (当前)" else "",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (sem.isActive) MistSeaTeal else colors.labelPrimary,
                            )
                            Text(
                                text = "第1周周一：$startDate · 共 ${sem.totalWeeks} 周",
                                fontSize = 11.5.sp,
                                color = colors.labelSecondary,
                            )
                        }
                        TextButton(onClick = {
                            editingSemester = sem
                            showSemesterSheet = true
                        }) { Text("编辑", fontSize = 12.sp, color = MistSeaTeal) }
                        if (state.allSemesters.size > 1) {
                            TextButton(onClick = { onDeleteSemester(sem.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, null, tint = colors.danger, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = { showTimeSlotsSheet = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.Schedule, null, tint = MistSeaTeal, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("自定义上课作息时间表（共 ${state.timeSlots.size} 节）", color = colors.labelPrimary)
                }
            }
        }

        // 4) Appearance & Display Settings
        LiquidGlassSurface(
            backdrop = backdrop,
            shape = RoundedCornerShape(22.dp),
            elevation = 8.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("外观与课表显示", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.labelPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        ThemeMode.SYSTEM to "跟随系统",
                        ThemeMode.LIGHT to "浅色玻璃",
                        ThemeMode.DARK to "深色玻璃",
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = state.prefs.themeMode == mode,
                            onClick = { onSetThemeMode(mode) },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MistSeaTeal.copy(alpha = 0.22f),
                                selectedLabelColor = MistSeaTeal,
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("课表显示周六与周日", fontSize = 13.5.sp, color = colors.labelPrimary)
                    Switch(
                        checked = state.prefs.showWeekend,
                        onCheckedChange = onSetShowWeekend,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = MistSeaTeal),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("虚化显示非本周课程", fontSize = 13.5.sp, color = colors.labelPrimary)
                    Switch(
                        checked = state.prefs.showNonCurrentWeekCourses,
                        onCheckedChange = onSetShowNonCurrentWeek,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = MistSeaTeal),
                    )
                }

                HorizontalDivider(color = colors.divider)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onResetDemo,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("恢复示例课表", fontSize = 12.sp, color = colors.labelSecondary) }
                    OutlinedButton(
                        onClick = onClearSemesterCourses,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("清空当前学期", fontSize = 12.sp, color = colors.danger) }
                }
            }
        }
    }

    if (showSemesterSheet) {
        SemesterEditorSheet(
            semester = editingSemester,
            onDismiss = { showSemesterSheet = false },
            onSave = { id, name, startDate, weeks ->
                onSaveSemester(id, name, startDate, weeks, true)
                showSemesterSheet = false
            }
        )
    }

    if (showTimeSlotsSheet) {
        TimeSlotsEditorSheet(
            initialSlots = state.timeSlots,
            onDismiss = { showTimeSlotsSheet = false },
            onSave = { updated ->
                onSaveTimeSlots(updated)
                showTimeSlotsSheet = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SemesterEditorSheet(
    semester: SemesterEntity?,
    onDismiss: () -> Unit,
    onSave: (id: Long, name: String, startDate: LocalDate, totalWeeks: Int) -> Unit,
) {
    val colors = TimetableTheme.colors
    val context = LocalContext.current
    var name by remember { mutableStateOf(semester?.name ?: "2027 春季学期") }
    var startDate by remember {
        mutableStateOf(
            semester?.let { LocalDate.ofEpochDay(it.startDateEpochDay) }
                ?: LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        )
    }
    var totalWeeks by remember { mutableIntStateOf(semester?.totalWeeks ?: 20) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surfaceElevated,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(if (semester == null) "新建学期" else "编辑学期设置", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = colors.labelPrimary)
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("学期名称") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            )
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = {
                    DatePickerDialog(
                        context,
                        { _, y, m, d ->
                            // Snap selected date to Monday of that week for accurate week math
                            startDate = LocalDate.of(y, m + 1, d).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                        },
                        startDate.year,
                        startDate.monthValue - 1,
                        startDate.dayOfMonth,
                    ).show()
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Rounded.CalendarMonth, null, tint = MistSeaTeal, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("第 1 周周一日期：$startDate", color = colors.labelPrimary)
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("学期总周数：", fontSize = 14.sp, color = colors.labelSecondary)
                TextButton(onClick = { if (totalWeeks > 4) totalWeeks-- }) { Text("-") }
                Text("$totalWeeks 周", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.labelPrimary)
                TextButton(onClick = { if (totalWeeks < 30) totalWeeks++ }) { Text("+") }
            }
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = { onSave(semester?.id ?: 0L, name, startDate, totalWeeks) },
                colors = ButtonDefaults.buttonColors(containerColor = MistSeaTeal),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text("保存学期", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeSlotsEditorSheet(
    initialSlots: List<TimeSlotEntity>,
    onDismiss: () -> Unit,
    onSave: (List<TimeSlotEntity>) -> Unit,
) {
    val colors = TimetableTheme.colors
    var slots by remember { mutableStateOf(initialSlots.sortedBy { it.section }) }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("作息节次时间表", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = colors.labelPrimary)
                Row {
                    if (slots.size > 6) {
                        TextButton(onClick = { slots = slots.dropLast(1) }) { Text("- 减少1节", fontSize = 12.sp, color = KoiCoral) }
                    }
                    if (slots.size < 14) {
                        TextButton(onClick = {
                            val nextSec = (slots.maxOfOrNull { it.section } ?: 0) + 1
                            slots = slots + TimeSlotEntity(nextSec, "21:00", "21:45", "EVENING")
                        }) { Text("+ 增加1节", fontSize = 12.sp, color = MistSeaTeal) }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))

            slots.forEachIndexed { idx, slot ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "第${slot.section}节",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MistSeaTeal,
                        modifier = Modifier.width(48.dp),
                    )
                    OutlinedTextField(
                        value = slot.startTime,
                        onValueChange = { v ->
                            slots = slots.toMutableList().also { it[idx] = slot.copy(startTime = v) }
                        },
                        label = { Text("上课") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    )
                    OutlinedTextField(
                        value = slot.endTime,
                        onValueChange = { v ->
                            slots = slots.toMutableList().also { it[idx] = slot.copy(endTime = v) }
                        },
                        label = { Text("下课") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { onSave(slots) },
                colors = ButtonDefaults.buttonColors(containerColor = MistSeaTeal),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text("保存作息时间", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
