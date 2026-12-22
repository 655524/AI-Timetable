package com.sakana.timetable.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.School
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.sakana.timetable.data.local.CourseEntity
import com.sakana.timetable.data.local.TimeSlotEntity
import com.sakana.timetable.domain.ResolvedCourseItem
import com.sakana.timetable.domain.ResolvedItemKind
import com.sakana.timetable.domain.WeekParser
import com.sakana.timetable.ui.theme.TimetableTheme
import com.sakana.timetable.ui.theme.parseHexColor

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeekPickerPopover(
    visible: Boolean,
    anchorBounds: AnchorBoundsPx?,
    backdrop: Backdrop?,
    semesterName: String,
    currentWeek: Int,
    viewingWeek: Int,
    totalWeeks: Int,
    onSelectWeek: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = TimetableTheme.colors
    val rows = ((totalWeeks + 4) / 5).coerceIn(2, 6)
    val heightDp = (130 + rows * 48).coerceAtMost(440).dp

    LiquidGlassAnchoredMorphPopover(
        visible = visible,
        anchorBounds = anchorBounds,
        backdrop = backdrop,
        expandedWidth = 328.dp,
        expandedHeight = heightDp,
        expandedCornerRadius = 28.dp,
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
            Column {
                Text("切换教学周次", color = colors.labelPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "$semesterName · 当前第 $currentWeek 周",
                    color = colors.labelSecondary,
                    fontSize = 12.sp,
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                (1..totalWeeks).forEach { w ->
                    val isViewing = w == viewingWeek
                    val isCurrent = w == currentWeek
                    val bg = when {
                        isViewing -> colors.accentBlue
                        isCurrent -> colors.accentCoralSoftBg
                        colors.isDark -> Color.White.copy(alpha = 0.09f)
                        else -> Color.Black.copy(alpha = 0.055f)
                    }
                    val fg = when {
                        isViewing -> Color.White
                        isCurrent -> colors.accentCoral
                        else -> colors.labelPrimary
                    }
                    Box(
                        modifier = Modifier
                            .size(width = 52.dp, height = 38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(bg)
                            .clickable {
                                onSelectWeek(w)
                                onDismiss()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (isCurrent) "${w}·今" else "第${w}周",
                            color = fg,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CourseDetailPopover(
    visible: Boolean,
    item: ResolvedCourseItem?,
    anchorBounds: AnchorBoundsPx?,
    backdrop: Backdrop?,
    viewingWeek: Int,
    totalWeeks: Int,
    timeSlots: List<TimeSlotEntity>,
    onDismiss: () -> Unit,
    onEditCourse: (CourseEntity) -> Unit,
    onDeleteCourse: (CourseEntity) -> Unit,
    onCancelThisWeek: (CourseEntity, Int, String) -> Unit,
    onRescheduleThisWeek: (CourseEntity, Int, Int, Int, Int, Int, String, String) -> Unit,
    onDeleteOverride: (Long) -> Unit,
) {
    val colors = TimetableTheme.colors
    var latchedItem by remember { mutableStateOf(item) }
    if (visible && item != null) latchedItem = item
    val shown = latchedItem

    var actionPanel by remember(shown?.uniqueKey, visible) { mutableIntStateOf(0) } // 0=none, 1=cancel, 2=reschedule
    var cancelReason by remember(shown?.uniqueKey) { mutableStateOf("本周停课") }
    var targetWeek by remember(shown?.uniqueKey, viewingWeek) { mutableIntStateOf(viewingWeek) }
    var targetDay by remember(shown?.uniqueKey) { mutableIntStateOf(shown?.dayOfWeek ?: 1) }
    var targetStart by remember(shown?.uniqueKey) { mutableIntStateOf(shown?.startSection ?: 1) }
    var targetEnd by remember(shown?.uniqueKey) { mutableIntStateOf(shown?.endSection ?: 2) }
    var newLocation by remember(shown?.uniqueKey) { mutableStateOf(shown?.location.orEmpty()) }
    var rescheduleReason by remember(shown?.uniqueKey) { mutableStateOf("临时调课") }

    val glassDivider = if (colors.isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.07f)
    val maxSection = timeSlots.maxOfOrNull { it.section } ?: 12
    val expandedHeight = when (actionPanel) {
        1 -> 495.dp
        2 -> 610.dp
        else -> 405.dp
    }

    LiquidGlassAnchoredMorphPopover(
        visible = visible && shown != null,
        anchorBounds = anchorBounds,
        backdrop = backdrop,
        expandedWidth = 342.dp,
        expandedHeight = expandedHeight,
        expandedCornerRadius = 28.dp,
        preferHorizontalCenter = true,
        triggerStyle = MorphTriggerStyle.RowCard,
        onDismiss = onDismiss,
    ) {
        if (shown != null) {
            val accent = parseHexColor(shown.colorHex)
            val slotMap = remember(timeSlots) { timeSlots.associateBy { it.section } }
            val startClock = slotMap[shown.startSection]?.startTime.orEmpty()
            val endClock = slotMap[shown.endSection]?.endTime.orEmpty()
            val base = shown.baseCourse

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(width = 5.dp, height = 38.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Spacer(Modifier.width(11.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = shown.name,
                                color = colors.labelPrimary,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            if (shown.badgeText != null) {
                                Spacer(Modifier.width(7.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(colors.accentCoralSoftBg)
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(shown.badgeText, color = colors.accentCoral, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        Text(
                            text = "${WeekParser.dayOfWeekShort(shown.dayOfWeek)} · 第${shown.startSection}-${shown.endSection}节" +
                                if (startClock.isNotBlank()) " ($startClock-$endClock)" else "",
                            color = colors.labelSecondary,
                            fontSize = 12.5.sp,
                        )
                    }
                }

                AppleGlassRow(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PopoverInfoLine(Icons.Rounded.CalendarMonth, "周次", shown.weekRuleDisplay)
                        if (shown.location.isNotBlank()) PopoverInfoLine(Icons.Rounded.LocationOn, "教室", shown.location)
                        if (shown.teacher.isNotBlank()) PopoverInfoLine(Icons.Rounded.Person, "教师", shown.teacher)
                        if (shown.overrideReason.isNotBlank()) PopoverInfoLine(Icons.Rounded.EventRepeat, "原因", shown.overrideReason)
                        if (shown.note.isNotBlank()) PopoverInfoLine(Icons.AutoMirrored.Rounded.Notes, "备注", shown.note)
                    }
                }

                if (base != null && shown.kind == ResolvedItemKind.REGULAR) {
                    HorizontalDivider(color = glassDivider, thickness = 0.6.dp)
                    Text("第 $viewingWeek 周临时调整（不影响其他周）", color = colors.labelSecondary, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        AppleSecondaryButton(
                            text = "本周停课",
                            icon = Icons.Rounded.Block,
                            textColor = colors.accentCoral,
                            verticalPadding = 10.dp,
                            onClick = { actionPanel = if (actionPanel == 1) 0 else 1 },
                            modifier = Modifier.weight(1f),
                        )
                        AppleSecondaryButton(
                            text = "临时调课",
                            icon = Icons.Rounded.EventRepeat,
                            textColor = colors.accentBlue,
                            verticalPadding = 10.dp,
                            onClick = { actionPanel = if (actionPanel == 2) 0 else 2 },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (actionPanel == 1) {
                        AppleGlassTextField(
                            value = cancelReason,
                            onValueChange = { cancelReason = it },
                            placeholder = "停课原因（如老师出差、节假日）",
                        )
                        ApplePrimaryButton(
                            text = "确认第 $viewingWeek 周停课",
                            containerColor = colors.accentCoral,
                            verticalPadding = 11.dp,
                            onClick = {
                                onCancelThisWeek(base, viewingWeek, cancelReason)
                                onDismiss()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    if (actionPanel == 2) {
                        StepperPillRow("目标周次", "第 $targetWeek 周",
                            onMinus = { if (targetWeek > 1) targetWeek-- },
                            onPlus = { if (targetWeek < totalWeeks) targetWeek++ },
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            (1..7).forEach { d ->
                                AppleSelectablePill(
                                    text = WeekParser.dayOfWeekShort(d),
                                    selected = targetDay == d,
                                    onClick = { targetDay = d },
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StepperPillRow(
                                "起", "$targetStart 节",
                                onMinus = { if (targetStart > 1) targetStart-- },
                                onPlus = { if (targetStart < maxSection) { targetStart++; if (targetEnd < targetStart) targetEnd = targetStart } },
                                modifier = Modifier.weight(1f),
                            )
                            StepperPillRow(
                                "止", "$targetEnd 节",
                                onMinus = { if (targetEnd > targetStart) targetEnd-- },
                                onPlus = { if (targetEnd < maxSection) targetEnd++ },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        AppleGlassTextField(
                            value = newLocation,
                            onValueChange = { newLocation = it },
                            placeholder = "调课后教室",
                        )
                        AppleGlassTextField(
                            value = rescheduleReason,
                            onValueChange = { rescheduleReason = it },
                            placeholder = "调课原因",
                        )
                        ApplePrimaryButton(
                            text = "确认临时调课",
                            containerColor = colors.accentBlue,
                            verticalPadding = 11.dp,
                            onClick = {
                                onRescheduleThisWeek(base, viewingWeek, targetWeek, targetDay, targetStart, targetEnd, newLocation, rescheduleReason)
                                onDismiss()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                if (shown.overrideId != null) {
                    AppleSecondaryButton(
                        text = "撤销此条${shown.badgeText ?: "临时"}安排",
                        icon = Icons.AutoMirrored.Rounded.Undo,
                        textColor = colors.accentCoral,
                        onClick = {
                            onDeleteOverride(shown.overrideId)
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (base != null) {
                    HorizontalDivider(color = glassDivider, thickness = 0.6.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        ApplePrimaryButton(
                            text = "编辑课程",
                            icon = Icons.Rounded.Edit,
                            verticalPadding = 11.dp,
                            onClick = {
                                onDismiss()
                                onEditCourse(base)
                            },
                            modifier = Modifier.weight(1f),
                        )
                        AppleSecondaryButton(
                            text = "删除",
                            icon = Icons.Rounded.DeleteOutline,
                            textColor = colors.destructiveRed,
                            verticalPadding = 11.dp,
                            onClick = {
                                onDeleteCourse(base)
                                onDismiss()
                            },
                            modifier = Modifier.weight(0.75f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PopoverInfoLine(icon: ImageVector, label: String, value: String) {
    val colors = TimetableTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = colors.accentBlue, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = colors.labelSecondary, fontSize = 12.sp, modifier = Modifier.width(38.dp))
        Text(value, color = colors.labelPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun StepperPillRow(
    label: String,
    valueText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TimetableTheme.colors
    AppleGlassRow(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, color = colors.labelSecondary, fontSize = 12.sp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(if (colors.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f))
                        .clickable(onClick = onMinus),
                    contentAlignment = Alignment.Center,
                ) { Text("−", color = colors.labelPrimary, fontWeight = FontWeight.Bold) }
                Text(valueText, color = colors.labelPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(if (colors.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f))
                        .clickable(onClick = onPlus),
                    contentAlignment = Alignment.Center,
                ) { Text("+", color = colors.labelPrimary, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

data class CourseEditorDraftRequest(
    val editingCourse: CourseEntity? = null,
    val dayOfWeek: Int = 1,
    val startSection: Int = 1,
    val week: Int = 1,
    val temporaryMode: Boolean = false,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CourseEditorPopover(
    visible: Boolean,
    request: CourseEditorDraftRequest?,
    anchorBounds: AnchorBoundsPx?,
    backdrop: Backdrop?,
    totalWeeks: Int,
    maxSection: Int,
    onOpenPortalWebImport: () -> Unit = {},
    onDismiss: () -> Unit,
    onSaveRegular: (Long, String, String, String, Int, Int, Int, String, String, String) -> Unit,
    onSaveExtra: (String, String, String, Int, Int, Int, Int, String) -> Unit,
) {
    val colors = TimetableTheme.colors
    var latchedReq by remember { mutableStateOf(request) }
    if (visible && request != null) latchedReq = request
    val activeReq = latchedReq ?: CourseEditorDraftRequest()
    val editing = activeReq.editingCourse

    var isTempMode by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var teacher by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var dayOfWeek by remember { mutableIntStateOf(1) }
    var startSection by remember { mutableIntStateOf(1) }
    var endSection by remember { mutableIntStateOf(2) }
    var selectedWeeks by remember { mutableStateOf((1..16).toSet()) }
    var extraWeek by remember { mutableIntStateOf(1) }
    var colorHex by remember { mutableStateOf(WeekParser.COURSE_PALETTE.first()) }
    var note by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(visible, request) {
        if (visible && request != null) {
            val c = request.editingCourse
            isTempMode = c == null && request.temporaryMode
            name = c?.name.orEmpty()
            teacher = c?.teacher.orEmpty()
            location = c?.location.orEmpty()
            dayOfWeek = c?.dayOfWeek ?: request.dayOfWeek
            startSection = c?.startSection ?: request.startSection
            endSection = c?.endSection ?: (request.startSection + 1).coerceAtMost(maxSection)
            selectedWeeks = if (c != null) WeekParser.parseCsv(c.weeksCsv).toSet() else (1..totalWeeks.coerceAtMost(16)).toSet()
            extraWeek = request.week.coerceIn(1, totalWeeks)
            colorHex = c?.colorHex ?: WeekParser.COURSE_PALETTE.first()
            note = c?.note.orEmpty()
            errorMsg = null
        }
    }

    LiquidGlassAnchoredMorphPopover(
        visible = visible,
        anchorBounds = anchorBounds,
        backdrop = backdrop,
        expandedWidth = 348.dp,
        expandedHeight = 620.dp,
        expandedCornerRadius = 28.dp,
        preferHorizontalCenter = true,
        triggerStyle = MorphTriggerStyle.CircleGlass,
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            Text(
                text = when {
                    editing != null -> "编辑课程"
                    isTempMode -> "添加单次临时加课"
                    else -> "添加新课程"
                },
                color = colors.labelPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )

            if (editing == null) {
                AppleActionNavRow(
                    icon = Icons.Rounded.School,
                    title = "教务系统登录导课",
                    subtitle = "登录学校教务网页自动识别导入课表",
                    iconTint = colors.accentCoral,
                    onClick = {
                        onDismiss()
                        onOpenPortalWebImport()
                    },
                )
                LiquidGlassSegmentedControl(
                    items = listOf("常规周循环", "单次临时补课"),
                    selectedIndex = if (isTempMode) 1 else 0,
                    onSelect = { isTempMode = it == 1 },
                    cornerRadius = 12.dp,
                    fontSizeSp = 12.5f,
                    accentPill = true,
                )
            }

            AppleGlassTextField(
                value = name,
                onValueChange = { name = it; errorMsg = null },
                label = "课程名称 *",
                placeholder = "例如：模拟电子技术",
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppleGlassTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = "教室地点",
                    placeholder = "思齐楼 209",
                    modifier = Modifier.weight(1f),
                )
                AppleGlassTextField(
                    value = teacher,
                    onValueChange = { teacher = it },
                    label = "任课教师",
                    placeholder = "寇蔷薇",
                    modifier = Modifier.weight(1f),
                )
            }

            Text("星期与节次", color = colors.labelSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                (1..7).forEach { d ->
                    AppleSelectablePill(
                        text = WeekParser.dayOfWeekShort(d),
                        selected = dayOfWeek == d,
                        onClick = { dayOfWeek = d },
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StepperPillRow(
                    "起", "第${startSection}节",
                    onMinus = { if (startSection > 1) startSection-- },
                    onPlus = {
                        if (startSection < maxSection) {
                            startSection++
                            if (endSection < startSection) endSection = startSection
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                StepperPillRow(
                    "止", "第${endSection}节",
                    onMinus = { if (endSection > startSection) endSection-- },
                    onPlus = { if (endSection < maxSection) endSection++ },
                    modifier = Modifier.weight(1f),
                )
            }

            if (isTempMode) {
                StepperPillRow(
                    label = "所在教学周",
                    valueText = "第 $extraWeek 周",
                    onMinus = { if (extraWeek > 1) extraWeek-- },
                    onPlus = { if (extraWeek < totalWeeks) extraWeek++ },
                )
            } else {
                Text(
                    text = "上课周次 · ${WeekParser.formatWeeks(selectedWeeks.toList())}",
                    color = colors.labelSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppleSelectablePill("1-16周", false, { selectedWeeks = (1..totalWeeks.coerceAtMost(16)).toSet() })
                    AppleSelectablePill("全学期", false, { selectedWeeks = (1..totalWeeks).toSet() })
                    AppleSelectablePill("单周", false, { selectedWeeks = (1..totalWeeks.coerceAtMost(16) step 2).toSet() })
                    AppleSelectablePill("双周", false, { selectedWeeks = (2..totalWeeks.coerceAtMost(16) step 2).toSet() })
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    (1..totalWeeks).forEach { w ->
                        val active = w in selectedWeeks
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) colors.accentBlue
                                    else if (colors.isDark) Color.White.copy(alpha = 0.09f)
                                    else Color.Black.copy(alpha = 0.055f)
                                )
                                .clickable {
                                    selectedWeeks = if (active) selectedWeeks - w else selectedWeeks + w
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "$w",
                                color = if (active) Color.White else colors.labelSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                Text("卡片配色", color = colors.labelSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    WeekParser.COURSE_PALETTE.forEach { hex ->
                        val swatch = parseHexColor(hex)
                        val isSel = colorHex.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    width = if (isSel) 2.2.dp else 0.dp,
                                    color = if (isSel) colors.labelPrimary else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .clickable { colorHex = hex },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isSel) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }

            AppleGlassTextField(
                value = note,
                onValueChange = { note = it },
                label = if (isTempMode) "加课原因" else "课程备注",
                placeholder = "实验材料、考试提醒等（可选）",
            )

            if (errorMsg != null) {
                Text(errorMsg!!, color = colors.destructiveRed, fontSize = 12.sp)
            }

            ApplePrimaryButton(
                text = if (editing != null) "保存修改" else if (isTempMode) "添加临时课程" else "添加到课表",
                containerColor = if (isTempMode) colors.accentCoral else colors.accentBlue,
                onClick = {
                    if (name.isBlank()) {
                        errorMsg = "请输入课程名称"
                        return@ApplePrimaryButton
                    }
                    if (isTempMode) {
                        onSaveExtra(name, teacher, location, extraWeek, dayOfWeek, startSection, endSection, note)
                    } else {
                        val weeks = selectedWeeks.sorted().ifEmpty { listOf(1) }
                        onSaveRegular(
                            editing?.id ?: 0L,
                            name,
                            teacher,
                            location,
                            dayOfWeek,
                            startSection,
                            endSection,
                            WeekParser.toCsv(weeks),
                            colorHex,
                            note,
                        )
                    }
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
