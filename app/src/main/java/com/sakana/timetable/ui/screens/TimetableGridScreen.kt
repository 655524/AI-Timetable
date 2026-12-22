package com.sakana.timetable.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.sakana.timetable.data.local.CourseEntity
import com.sakana.timetable.data.local.SemesterEntity
import com.sakana.timetable.data.local.TimeSlotEntity
import com.sakana.timetable.domain.ResolvedCourseItem
import com.sakana.timetable.domain.ResolvedItemKind
import com.sakana.timetable.domain.ScheduleResolver
import com.sakana.timetable.domain.WeekParser
import com.sakana.timetable.ui.MainUiState
import com.sakana.timetable.ui.components.AnimatedCounterText
import com.sakana.timetable.ui.components.CourseDetailSheet
import com.sakana.timetable.ui.components.CourseEditorSheet
import com.sakana.timetable.ui.components.LiquidGlassCircleButton
import com.sakana.timetable.ui.components.LiquidGlassPillButton
import com.sakana.timetable.ui.components.LiquidGlassSurface
import com.sakana.timetable.ui.components.rememberSpringPressScale
import com.sakana.timetable.ui.theme.KoiCoral
import com.sakana.timetable.ui.theme.MistSeaTeal
import com.sakana.timetable.ui.theme.TimetableTheme
import com.sakana.timetable.ui.theme.parseHexColor
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TimetableGridScreen(
    state: MainUiState,
    backdrop: Backdrop?,
    onJumpToAiHub: () -> Unit,
    onSaveCourse: (Long, String, String, String, Int, Int, Int, String, String, String) -> Unit,
    onDeleteCourse: (Long, String) -> Unit,
    onCancelCourseForWeek: (CourseEntity, Int, String) -> Unit,
    onRescheduleCourseForWeek: (CourseEntity, Int, Int, Int, Int, Int, String, String) -> Unit,
    onAddExtraClass: (String, String, String, Int, Int, Int, Int, String) -> Unit,
    onDeleteOverride: (Long) -> Unit,
) {
    val colors = TimetableTheme.colors
    val semester = state.activeSemester ?: return
    val totalWeeks = semester.totalWeeks.coerceAtLeast(1)
    val scope = rememberCoroutineScope()

    val pagerState = rememberPagerState(
        initialPage = (state.currentWeek - 1).coerceIn(0, totalWeeks - 1),
        pageCount = { totalWeeks }
    )
    val viewingWeek = pagerState.currentPage + 1

    // Auto-sync when switching active semester
    LaunchedEffect(semester.id) {
        val target = (state.currentWeek - 1).coerceIn(0, totalWeeks - 1)
        pagerState.scrollToPage(target)
    }

    var showWeekPicker by remember { mutableStateOf(false) }
    var selectedItem by remember { mutableStateOf<ResolvedCourseItem?>(null) }
    var editorRequest by remember { mutableStateOf<CourseEditorRequest?>(null) }

    val dayCount = if (state.prefs.showWeekend) 7 else 5
    val slots = state.timeSlots.ifEmpty {
        (1..12).map { TimeSlotEntity(it, "", "") }
    }
    val rowHeight = 62.dp
    val timeAxisWidth = 42.dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        // Top Floating Liquid Glass Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LiquidGlassSurface(
                    backdrop = backdrop,
                    shape = CircleShape,
                    blurRadius = 5.dp,
                    strongTint = true,
                    elevation = 8.dp,
                    onClick = { showWeekPicker = true },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AnimatedCounterText(
                                    count = viewingWeek,
                                    prefix = "第 ",
                                    suffix = " 周",
                                    style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold),
                                    color = colors.labelPrimary,
                                )
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "选择周次",
                                    tint = colors.labelSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = semester.name + if (viewingWeek == state.currentWeek) " · 本周" else "",
                                fontSize = 11.sp,
                                color = if (viewingWeek == state.currentWeek) MistSeaTeal else colors.labelSecondary,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }

                if (viewingWeek != state.currentWeek) {
                    Spacer(Modifier.width(8.dp))
                    LiquidGlassPillButton(
                        backdrop = backdrop,
                        text = "回本周",
                        icon = Icons.Rounded.Today,
                        accentColor = KoiCoral,
                        onClick = {
                            scope.launch {
                                pagerState.animateScrollToPage((state.currentWeek - 1).coerceIn(0, totalWeeks - 1))
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 8.dp),
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Live AI status badge button
                LiquidGlassSurface(
                    backdrop = backdrop,
                    shape = CircleShape,
                    blurRadius = 4.dp,
                    shimmerBorder = state.serverState.isRunning,
                    elevation = 8.dp,
                    onClick = onJumpToAiHub,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (state.serverState.isRunning) KoiCoral else colors.labelTertiary)
                        )
                        Spacer(Modifier.width(5.dp))
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = "AI 联动",
                            tint = if (state.serverState.isRunning) MistSeaTeal else colors.labelSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = if (state.serverState.isRunning) "AI在线" else "AI",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (state.serverState.isRunning) colors.labelPrimary else colors.labelSecondary,
                        )
                    }
                }

                LiquidGlassCircleButton(
                    backdrop = backdrop,
                    icon = Icons.Rounded.Add,
                    contentDescription = "添加课程",
                    iconTint = MistSeaTeal,
                    size = 40.dp,
                    onClick = {
                        editorRequest = CourseEditorRequest(
                            course = null,
                            dayOfWeek = LocalDate.now().dayOfWeek.value.coerceIn(1, dayCount),
                            startSection = 1,
                            week = viewingWeek,
                        )
                    },
                )
            }
        }

        // Swipeable Week Pages
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f),
        ) { pageIdx ->
            val pageWeek = pageIdx + 1
            val weekItems = remember(pageWeek, state.courses, state.overrides, state.prefs.showNonCurrentWeekCourses) {
                ScheduleResolver.resolveWeek(
                    weekNumber = pageWeek,
                    courses = state.courses,
                    overrides = state.overrides,
                    includeNonCurrentWeek = state.prefs.showNonCurrentWeekCourses,
                )
            }

            WeekGridPage(
                semester = semester,
                weekNumber = pageWeek,
                dayCount = dayCount,
                timeSlots = slots,
                items = weekItems,
                rowHeight = rowHeight,
                timeAxisWidth = timeAxisWidth,
                onCourseClick = { selectedItem = it },
                onEmptySlotClick = { day, sec ->
                    editorRequest = CourseEditorRequest(
                        course = null,
                        dayOfWeek = day,
                        startSection = sec,
                        week = pageWeek,
                    )
                },
            )
        }
    }

    // Quick Week Picker Sheet
    if (showWeekPicker) {
        ModalBottomSheet(
            onDismissRequest = { showWeekPicker = false },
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
                Text("切换教学周次", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.labelPrimary)
                Spacer(Modifier.height(4.dp))
                Text(
                    "当前为第 ${state.currentWeek} 周 · ${semester.name}",
                    fontSize = 12.sp,
                    color = colors.labelSecondary,
                )
                Spacer(Modifier.height(14.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    (1..totalWeeks).forEach { w ->
                        val isViewing = w == viewingWeek
                        val isCurrent = w == state.currentWeek
                        Box(
                            modifier = Modifier
                                .size(width = 58.dp, height = 40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    when {
                                        isViewing -> MistSeaTeal
                                        isCurrent -> KoiCoral.copy(alpha = 0.16f)
                                        else -> colors.divider
                                    }
                                )
                                .clickable {
                                    showWeekPicker = false
                                    scope.launch { pagerState.animateScrollToPage(w - 1) }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (isCurrent) "${w}周·今" else "第${w}周",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = when {
                                    isViewing -> Color.White
                                    isCurrent -> KoiCoral
                                    else -> colors.labelPrimary
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    // Course Detail Sheet
    selectedItem?.let { item ->
        CourseDetailSheet(
            item = item,
            viewingWeek = viewingWeek,
            totalWeeks = totalWeeks,
            timeSlots = slots,
            onDismiss = { selectedItem = null },
            onEditCourse = { course ->
                editorRequest = CourseEditorRequest(course = course, dayOfWeek = course.dayOfWeek, startSection = course.startSection, week = viewingWeek)
            },
            onDeleteCourse = { onDeleteCourse(it.id, it.name) },
            onCancelThisWeek = onCancelCourseForWeek,
            onRescheduleThisWeek = onRescheduleCourseForWeek,
            onDeleteOverride = onDeleteOverride,
        )
    }

    // Course Editor Sheet
    editorRequest?.let { req ->
        CourseEditorSheet(
            editingCourse = req.course,
            initialDayOfWeek = req.dayOfWeek,
            initialStartSection = req.startSection,
            initialWeek = req.week,
            totalWeeks = totalWeeks,
            maxSection = slots.maxOfOrNull { it.section } ?: 12,
            onDismiss = { editorRequest = null },
            onSaveRegular = onSaveCourse,
            onSaveExtra = onAddExtraClass,
        )
    }
}

private data class CourseEditorRequest(
    val course: CourseEntity?,
    val dayOfWeek: Int,
    val startSection: Int,
    val week: Int,
)

@Composable
private fun WeekGridPage(
    semester: SemesterEntity,
    weekNumber: Int,
    dayCount: Int,
    timeSlots: List<TimeSlotEntity>,
    items: List<ResolvedCourseItem>,
    rowHeight: Dp,
    timeAxisWidth: Dp,
    onCourseClick: (ResolvedCourseItem) -> Unit,
    onEmptySlotClick: (dayOfWeek: Int, section: Int) -> Unit,
) {
    val colors = TimetableTheme.colors
    val today = remember { LocalDate.now() }
    val dateFmt = remember { DateTimeFormatter.ofPattern("M/d") }
    val monthLabel = remember(semester, weekNumber) {
        val mon = ScheduleResolver.dateForWeekAndDay(semester, weekNumber, 1)
        "${mon.monthValue}月"
    }
    val nowFraction = remember(timeSlots) { ScheduleResolver.currentTimeSectionFraction(timeSlots) }
    val totalGridHeight = rowHeight * timeSlots.size

    Column(modifier = Modifier.fillMaxSize()) {
        // Weekday Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.width(timeAxisWidth),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = monthLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.labelSecondary,
                )
            }
            for (d in 1..dayCount) {
                val cellDate = ScheduleResolver.dateForWeekAndDay(semester, weekNumber, d)
                val isToday = cellDate == today
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 2.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isToday) KoiCoral.copy(alpha = if (colors.isDark) 0.24f else 0.14f)
                            else Color.Transparent
                        )
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = WeekParser.dayOfWeekShort(d).removePrefix("周"),
                        fontSize = 12.sp,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (isToday) KoiCoral else colors.labelPrimary,
                    )
                    Text(
                        text = cellDate.format(dateFmt),
                        fontSize = 10.sp,
                        color = if (isToday) KoiCoral else colors.labelTertiary,
                    )
                }
            }
        }

        // Scrollable Grid Body
        Box(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 8.dp, end = 8.dp, bottom = 104.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(totalGridHeight)
            ) {
                // Left Section & Time Axis
                Column(modifier = Modifier.width(timeAxisWidth)) {
                    timeSlots.forEach { slot ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(rowHeight),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = slot.section.toString(),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.labelPrimary,
                            )
                            if (slot.startTime.isNotBlank()) {
                                Text(
                                    text = slot.startTime,
                                    fontSize = 9.sp,
                                    color = colors.labelTertiary,
                                )
                            }
                            if (slot.endTime.isNotBlank()) {
                                Text(
                                    text = slot.endTime,
                                    fontSize = 9.sp,
                                    color = colors.labelTertiary.copy(alpha = 0.78f),
                                )
                            }
                        }
                    }
                }

                // Right Course Matrix
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .height(totalGridHeight)
                ) {
                    val colWidth = maxWidth / dayCount

                    // Grid background lines & tap-to-add cells
                    Column(modifier = Modifier.fillMaxSize()) {
                        timeSlots.forEach { slot ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(rowHeight)
                            ) {
                                for (d in 1..dayCount) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .border(0.35.dp, colors.gridLine)
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                            ) { onEmptySlotClick(d, slot.section) }
                                    )
                                }
                            }
                        }
                    }

                    // Course Glass Tiles
                    val sectionIndexMap = remember(timeSlots) {
                        timeSlots.mapIndexed { idx, slot -> slot.section to idx }.toMap()
                    }
                    items.filter { it.dayOfWeek <= dayCount }.forEach { item ->
                        val startIdx = sectionIndexMap[item.startSection] ?: (item.startSection - 1).coerceAtLeast(0)
                        val endIdx = sectionIndexMap[item.endSection] ?: (item.endSection - 1).coerceAtLeast(startIdx)
                        val span = (endIdx - startIdx + 1).coerceAtLeast(1)
                        val xOffset = colWidth * (item.dayOfWeek - 1)
                        val yOffset = rowHeight * startIdx
                        val tileHeight = rowHeight * span

                        CourseGlassTile(
                            item = item,
                            modifier = Modifier
                                .offset(x = xOffset, y = yOffset)
                                .width(colWidth)
                                .height(tileHeight)
                                .padding(horizontal = 2.dp, vertical = 2.dp),
                            onClick = { onCourseClick(item) },
                        )
                    }

                    // Real-time current-time glowing indicator line (on Today's column)
                    if (nowFraction != null) {
                        val todayColIdx = (1..dayCount).firstOrNull {
                            ScheduleResolver.dateForWeekAndDay(semester, weekNumber, it) == today
                        }?.minus(1)
                        if (todayColIdx != null) {
                            val lineY = rowHeight * nowFraction.coerceIn(0f, timeSlots.size.toFloat())
                            Row(
                                modifier = Modifier
                                    .offset(x = colWidth * todayColIdx - 3.dp, y = lineY - 3.dp)
                                    .width(colWidth + 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(KoiCoral)
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(1.8.dp)
                                        .background(KoiCoral)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CourseGlassTile(
    item: ResolvedCourseItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = TimetableTheme.colors
    val accent = parseHexColor(item.colorHex)
    val isGhost = item.kind == ResolvedItemKind.NON_CURRENT_WEEK
    val interactionSource = remember { MutableInteractionSource() }
    val scale by rememberSpringPressScale(interactionSource, pressedScale = 0.94f)

    val tileShape = RoundedCornerShape(11.dp)
    val bgBrush = if (isGhost) {
        Brush.verticalGradient(
            listOf(
                colors.divider.copy(alpha = 0.45f),
                colors.divider.copy(alpha = 0.30f),
            )
        )
    } else if (colors.isDark) {
        Brush.verticalGradient(
            listOf(
                accent.copy(alpha = 0.38f),
                accent.copy(alpha = 0.24f),
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                accent.copy(alpha = 0.20f),
                accent.copy(alpha = 0.13f),
            )
        )
    }

    val titleColor = if (isGhost) {
        colors.labelTertiary
    } else if (colors.isDark) {
        Color.White.copy(alpha = 0.96f)
    } else {
        accent.copy(alpha = 1f)
    }

    Box(
        modifier = modifier
            .alpha(if (isGhost) 0.56f else 1f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(tileShape)
            .background(bgBrush)
            .border(
                width = 0.75.dp,
                color = if (isGhost) colors.divider else accent.copy(alpha = if (colors.isDark) 0.55f else 0.38f),
                shape = tileShape,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
    ) {
        // Left signature color stripe
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .width(3.dp)
                .background(if (isGhost) colors.labelTertiary else accent)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 6.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                if (item.badgeText != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (isGhost) colors.labelTertiary.copy(alpha = 0.25f)
                                else KoiCoral.copy(alpha = 0.88f)
                            )
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = item.badgeText,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isGhost) colors.labelSecondary else Color.White,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                }
                Text(
                    text = item.name,
                    fontSize = 11.sp,
                    lineHeight = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (item.location.isNotBlank()) {
                Text(
                    text = "@${item.location}",
                    fontSize = 9.5.sp,
                    lineHeight = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isGhost) colors.labelTertiary else colors.labelPrimary.copy(alpha = if (colors.isDark) 0.82f else 0.76f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
