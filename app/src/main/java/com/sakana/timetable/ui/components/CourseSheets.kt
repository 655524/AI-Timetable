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
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Undo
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sakana.timetable.data.local.CourseEntity
import com.sakana.timetable.data.local.TimeSlotEntity
import com.sakana.timetable.domain.ResolvedCourseItem
import com.sakana.timetable.domain.ResolvedItemKind
import com.sakana.timetable.domain.WeekParser
import com.sakana.timetable.ui.theme.KoiCoral
import com.sakana.timetable.ui.theme.MistSeaTeal
import com.sakana.timetable.ui.theme.TimetableTheme
import com.sakana.timetable.ui.theme.parseHexColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseDetailSheet(
    item: ResolvedCourseItem,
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
    val accent = parseHexColor(item.colorHex)
    val slotMap = remember(timeSlots) { timeSlots.associateBy { it.section } }
    val startClock = slotMap[item.startSection]?.startTime ?: ""
    val endClock = slotMap[item.endSection]?.endTime ?: ""
    val maxSection = timeSlots.maxOfOrNull { it.section } ?: 12

    var showCancelPanel by remember { mutableStateOf(false) }
    var cancelReason by remember { mutableStateOf("本周停课") }

    var showReschedulePanel by remember { mutableStateOf(false) }
    var targetWeek by remember { mutableIntStateOf(viewingWeek) }
    var targetDay by remember { mutableIntStateOf(item.dayOfWeek) }
    var targetStart by remember { mutableIntStateOf(item.startSection) }
    var targetEnd by remember { mutableIntStateOf(item.endSection) }
    var newLocation by remember { mutableStateOf(item.location) }
    var rescheduleReason by remember { mutableStateOf("临时调课") }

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
            // Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(width = 6.dp, height = 38.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = item.name,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.labelPrimary,
                        )
                        if (item.badgeText != null) {
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(KoiCoral.copy(alpha = 0.16f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = item.badgeText,
                                    color = KoiCoral,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                    Text(
                        text = "${WeekParser.dayOfWeekShort(item.dayOfWeek)} · 第${item.startSection}-${item.endSection}节" +
                            if (startClock.isNotBlank()) " ($startClock - $endClock)" else "",
                        fontSize = 13.sp,
                        color = colors.labelSecondary,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // Info rows
            DetailInfoRow(Icons.Rounded.CalendarMonth, "周次安排", item.weekRuleDisplay)
            if (item.location.isNotBlank()) {
                DetailInfoRow(Icons.Rounded.LocationOn, "上课地点", item.location)
            }
            if (item.teacher.isNotBlank()) {
                DetailInfoRow(Icons.Rounded.Person, "任课教师", item.teacher)
            }
            if (item.overrideReason.isNotBlank()) {
                DetailInfoRow(Icons.Rounded.EventRepeat, "变动原因", item.overrideReason)
            }
            if (item.note.isNotBlank()) {
                DetailInfoRow(Icons.Rounded.Notes, "课程备注", item.note)
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = colors.divider)
            Spacer(Modifier.height(14.dp))

            // Quick single-week override actions for regular courses
            val base = item.baseCourse
            if (base != null && item.kind == ResolvedItemKind.REGULAR) {
                Text(
                    text = "第 $viewingWeek 周临时变动（不影响其他周）",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.labelSecondary,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            showCancelPanel = !showCancelPanel
                            showReschedulePanel = false
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Rounded.Block, null, modifier = Modifier.size(16.dp), tint = KoiCoral)
                        Spacer(Modifier.width(6.dp))
                        Text("本周停课", color = KoiCoral)
                    }
                    OutlinedButton(
                        onClick = {
                            showReschedulePanel = !showReschedulePanel
                            showCancelPanel = false
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Rounded.EventRepeat, null, modifier = Modifier.size(16.dp), tint = MistSeaTeal)
                        Spacer(Modifier.width(6.dp))
                        Text("临时调课", color = MistSeaTeal)
                    }
                }

                if (showCancelPanel) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = cancelReason,
                        onValueChange = { cancelReason = it },
                        label = { Text("停课原因（可选）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            onCancelThisWeek(base, viewingWeek, cancelReason)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = KoiCoral),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("确认第 $viewingWeek 周停课", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }

                if (showReschedulePanel) {
                    Spacer(Modifier.height(12.dp))
                    Text("调至目标周次与星期", fontSize = 12.sp, color = colors.labelSecondary)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            onClick = { if (targetWeek > 1) targetWeek-- },
                            shape = CircleShape,
                        ) { Text("-") }
                        Text("第 $targetWeek 周", fontWeight = FontWeight.Bold, color = colors.labelPrimary)
                        OutlinedButton(
                            onClick = { if (targetWeek < totalWeeks) targetWeek++ },
                            shape = CircleShape,
                        ) { Text("+") }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        (1..7).forEach { d ->
                            FilterChip(
                                selected = targetDay == d,
                                onClick = { targetDay = d },
                                label = { Text(WeekParser.dayOfWeekShort(d)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MistSeaTeal.copy(alpha = 0.2f),
                                    selectedLabelColor = MistSeaTeal,
                                )
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionStepper("开始节", targetStart, 1, maxSection) {
                            targetStart = it
                            if (targetEnd < it) targetEnd = it
                        }
                        SectionStepper("结束节", targetEnd, targetStart, maxSection) {
                            targetEnd = it
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newLocation,
                        onValueChange = { newLocation = it },
                        label = { Text("调课后教室") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = rescheduleReason,
                        onValueChange = { rescheduleReason = it },
                        label = { Text("调课原因") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            onRescheduleThisWeek(
                                base, viewingWeek, targetWeek, targetDay, targetStart, targetEnd, newLocation, rescheduleReason
                            )
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MistSeaTeal),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("确认调课", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            // Override delete action if this item is an override
            if (item.overrideId != null) {
                OutlinedButton(
                    onClick = {
                        onDeleteOverride(item.overrideId)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.Undo, null, modifier = Modifier.size(16.dp), tint = KoiCoral)
                    Spacer(Modifier.width(6.dp))
                    Text("撤销此条${item.badgeText ?: "临时"}安排", color = KoiCoral)
                }
                Spacer(Modifier.height(10.dp))
            }

            // Base course Edit / Delete
            if (base != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            onDismiss()
                            onEditCourse(base)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MistSeaTeal),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(16.dp), tint = Color.White)
                        Spacer(Modifier.width(6.dp))
                        Text("编辑课程", color = Color.White)
                    }
                    OutlinedButton(
                        onClick = {
                            onDeleteCourse(base)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, null, modifier = Modifier.size(16.dp), tint = colors.danger)
                        Spacer(Modifier.width(6.dp))
                        Text("删除课程", color = colors.danger)
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailInfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
) {
    val colors = TimetableTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MistSeaTeal, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, fontSize = 13.sp, color = colors.labelSecondary, modifier = Modifier.width(68.dp))
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.labelPrimary)
    }
}

@Composable
private fun SectionStepper(
    label: String,
    value: Int,
    minVal: Int,
    maxVal: Int,
    onChange: (Int) -> Unit,
) {
    val colors = TimetableTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$label:", fontSize = 12.sp, color = colors.labelSecondary)
        Spacer(Modifier.width(4.dp))
        TextButton(onClick = { if (value > minVal) onChange(value - 1) }) { Text("-") }
        Text("$value", fontWeight = FontWeight.Bold, color = colors.labelPrimary)
        TextButton(onClick = { if (value < maxVal) onChange(value + 1) }) { Text("+") }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CourseEditorSheet(
    editingCourse: CourseEntity?,
    initialDayOfWeek: Int = 1,
    initialStartSection: Int = 1,
    initialWeek: Int = 1,
    isTemporaryModeDefault: Boolean = false,
    totalWeeks: Int = 20,
    maxSection: Int = 12,
    onDismiss: () -> Unit,
    onSaveRegular: (
        courseId: Long,
        name: String,
        teacher: String,
        location: String,
        dayOfWeek: Int,
        startSection: Int,
        endSection: Int,
        weekRule: String,
        colorHex: String,
        note: String,
    ) -> Unit,
    onSaveExtra: (
        name: String,
        teacher: String,
        location: String,
        targetWeek: Int,
        dayOfWeek: Int,
        startSection: Int,
        endSection: Int,
        reason: String,
    ) -> Unit,
) {
    val colors = TimetableTheme.colors
    var isTempExtra by remember { mutableStateOf(editingCourse == null && isTemporaryModeDefault) }
    var name by remember { mutableStateOf(editingCourse?.name ?: "") }
    var teacher by remember { mutableStateOf(editingCourse?.teacher ?: "") }
    var location by remember { mutableStateOf(editingCourse?.location ?: "") }
    var dayOfWeek by remember { mutableIntStateOf(editingCourse?.dayOfWeek ?: initialDayOfWeek) }
    var startSection by remember { mutableIntStateOf(editingCourse?.startSection ?: initialStartSection) }
    var endSection by remember {
        mutableIntStateOf(
            editingCourse?.endSection ?: (initialStartSection + 1).coerceAtMost(maxSection)
        )
    }
    var selectedWeeks by remember {
        mutableStateOf(
            if (editingCourse != null) WeekParser.parseCsv(editingCourse.weeksCsv).toSet()
            else (1..totalWeeks.coerceAtMost(16)).toSet()
        )
    }
    var extraTargetWeek by remember { mutableIntStateOf(initialWeek.coerceIn(1, totalWeeks)) }
    var colorHex by remember { mutableStateOf(editingCourse?.colorHex ?: WeekParser.COURSE_PALETTE.first()) }
    var note by remember { mutableStateOf(editingCourse?.note ?: "") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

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
            Text(
                text = when {
                    editingCourse != null -> "编辑课程"
                    isTempExtra -> "添加单次临时加课 / 补课"
                    else -> "添加新课程"
                },
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = colors.labelPrimary,
            )

            if (editingCourse == null) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isTempExtra,
                        onClick = { isTempExtra = false },
                        label = { Text("常规周循环课程") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MistSeaTeal.copy(alpha = 0.2f),
                            selectedLabelColor = MistSeaTeal,
                        )
                    )
                    FilterChip(
                        selected = isTempExtra,
                        onClick = { isTempExtra = true },
                        label = { Text("单次临时补课/加课") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = KoiCoral.copy(alpha = 0.2f),
                            selectedLabelColor = KoiCoral,
                        )
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; errorMsg = null },
                label = { Text("课程名称 *") },
                placeholder = { Text("例如：模拟电子技术") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("教室 / 地点") },
                    placeholder = { Text("思齐楼 209") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                )
                OutlinedTextField(
                    value = teacher,
                    onValueChange = { teacher = it },
                    label = { Text("任课教师") },
                    placeholder = { Text("寇蔷薇") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                )
            }

            Spacer(Modifier.height(14.dp))
            Text("星期几", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.labelSecondary)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                (1..7).forEach { d ->
                    FilterChip(
                        selected = dayOfWeek == d,
                        onClick = { dayOfWeek = d },
                        label = { Text(WeekParser.dayOfWeekShort(d)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MistSeaTeal.copy(alpha = 0.22f),
                            selectedLabelColor = MistSeaTeal,
                        )
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionStepper("开始节", startSection, 1, maxSection) {
                    startSection = it
                    if (endSection < it) endSection = it
                }
                SectionStepper("结束节", endSection, startSection, maxSection) {
                    endSection = it
                }
            }

            Spacer(Modifier.height(12.dp))
            if (isTempExtra) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("所在周次：", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.labelSecondary)
                    TextButton(onClick = { if (extraTargetWeek > 1) extraTargetWeek-- }) { Text("-") }
                    Text("第 $extraTargetWeek 周", fontWeight = FontWeight.Bold, color = KoiCoral)
                    TextButton(onClick = { if (extraTargetWeek < totalWeeks) extraTargetWeek++ }) { Text("+") }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "上课周次：${WeekParser.formatWeeks(selectedWeeks.toList())}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.labelPrimary,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    QuickWeekChip("1-16全周") { selectedWeeks = (1..totalWeeks.coerceAtMost(16)).toSet() }
                    QuickWeekChip("全学期") { selectedWeeks = (1..totalWeeks).toSet() }
                    QuickWeekChip("单周") { selectedWeeks = (1..totalWeeks.coerceAtMost(16) step 2).toSet() }
                    QuickWeekChip("双周") { selectedWeeks = (2..totalWeeks.coerceAtMost(16) step 2).toSet() }
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    (1..totalWeeks).forEach { w ->
                        val active = w in selectedWeeks
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) MistSeaTeal else colors.divider
                                )
                                .clickable {
                                    selectedWeeks = if (active) selectedWeeks - w else selectedWeeks + w
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "$w",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) Color.White else colors.labelSecondary,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("卡片配色", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.labelSecondary)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    WeekParser.COURSE_PALETTE.forEach { hex ->
                        val swatch = parseHexColor(hex)
                        val isSel = colorHex.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    width = if (isSel) 2.5.dp else 0.dp,
                                    color = if (isSel) colors.labelPrimary else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .clickable { colorHex = hex },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isSel) {
                                Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(if (isTempExtra) "加课原因 / 备注" else "课程备注（可选）") },
                placeholder = { Text("例如：带实验指导书、考试提醒等") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            )

            if (errorMsg != null) {
                Spacer(Modifier.height(8.dp))
                Text(errorMsg!!, color = colors.danger, fontSize = 12.sp)
            }

            Spacer(Modifier.height(18.dp))
            Button(
                onClick = {
                    if (name.isBlank()) {
                        errorMsg = "请输入课程名称"
                        return@Button
                    }
                    if (isTempExtra) {
                        onSaveExtra(name, teacher, location, extraTargetWeek, dayOfWeek, startSection, endSection, note)
                    } else {
                        val weeksList = selectedWeeks.sorted().ifEmpty { listOf(1) }
                        onSaveRegular(
                            editingCourse?.id ?: 0L,
                            name,
                            teacher,
                            location,
                            dayOfWeek,
                            startSection,
                            endSection,
                            WeekParser.toCsv(weeksList),
                            colorHex,
                            note,
                        )
                    }
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = if (isTempExtra) KoiCoral else MistSeaTeal),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(
                    text = if (editingCourse != null) "保存修改" else if (isTempExtra) "添加临时课程" else "添加到课表",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                )
            }
        }
    }
}

@Composable
private fun QuickWeekChip(text: String, onClick: () -> Unit) {
    val colors = TimetableTheme.colors
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(MistSeaTeal.copy(alpha = if (colors.isDark) 0.24f else 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.primaryAccent)
    }
}
