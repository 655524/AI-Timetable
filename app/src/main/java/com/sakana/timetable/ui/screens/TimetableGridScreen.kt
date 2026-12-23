package com.sakana.timetable.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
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
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sakana.timetable.data.local.SemesterEntity
import com.sakana.timetable.data.local.TimeSlotEntity
import com.sakana.timetable.domain.ResolvedCourseItem
import com.sakana.timetable.domain.ResolvedItemKind
import com.sakana.timetable.domain.ScheduleResolver
import com.sakana.timetable.domain.WeekParser
import com.sakana.timetable.ui.MainUiState
import com.sakana.timetable.ui.components.AnchorBoundsPx
import com.sakana.timetable.ui.components.AnimatedCounterText
import com.sakana.timetable.ui.components.LiquidGlassCircleButton
import com.sakana.timetable.ui.components.LocalStableStatusBarTop
import com.sakana.timetable.ui.components.MorphIconMotion
import com.sakana.timetable.ui.components.SquircleShape
import com.sakana.timetable.ui.components.morphTriggerVisibility
import com.sakana.timetable.ui.components.rememberApplePressScaleState
import com.sakana.timetable.ui.components.toAnchorBoundsPx
import com.sakana.timetable.ui.theme.TimetableTheme
import com.sakana.timetable.ui.theme.parseHexColor
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun TimetableGridScreen(
    state: MainUiState,
    viewingWeek: Int,
    onViewingWeekChange: (Int) -> Unit,
    onOpenWeekPicker: (AnchorBoundsPx?) -> Unit,
    onJumpToAiHub: () -> Unit,
    onOpenAddCourse: (dayOfWeek: Int, section: Int, week: Int, anchor: AnchorBoundsPx?) -> Unit,
    onOpenCourseDetail: (ResolvedCourseItem, AnchorBoundsPx?) -> Unit,
    onOpenSettings: (AnchorBoundsPx?) -> Unit,
    isAddExpanded: Boolean,
    isSettingsExpanded: Boolean,
) {
    val colors = TimetableTheme.colors
    val semester = state.activeSemester ?: return
    val totalWeeks = semester.totalWeeks.coerceAtLeast(1)

    val pagerState = rememberPagerState(
        initialPage = (viewingWeek - 1).coerceIn(0, totalWeeks - 1),
        pageCount = { totalWeeks }
    )
    val latestViewingWeek by rememberUpdatedState(viewingWeek)
    val latestOnViewingWeekChange by rememberUpdatedState(onViewingWeekChange)
    var programmaticTargetPage by remember { mutableStateOf<Int?>(null) }

    // Sync manual user swipes -> viewingWeek only after the pager settles (prevents mid-animation
    // intermediate pages from cancelling "回本周" / WeekPicker jumps and stopping one week early).
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settled ->
                if (programmaticTargetPage == null) {
                    val pageWeek = settled + 1
                    if (pageWeek != latestViewingWeek) {
                        latestOnViewingWeekChange(pageWeek)
                    }
                }
            }
    }
    LaunchedEffect(viewingWeek, semester.id) {
        val target = (viewingWeek - 1).coerceIn(0, totalWeeks - 1)
        if (pagerState.currentPage != target || pagerState.settledPage != target) {
            programmaticTargetPage = target
            try {
                pagerState.animateScrollToPage(target)
            } finally {
                if (programmaticTargetPage == target) {
                    programmaticTargetPage = null
                }
            }
        }
    }

    val liveStatusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val stableStatusBarTop = LocalStableStatusBarTop.current
    val statusBarTop = if (stableStatusBarTop > 0.dp) stableStatusBarTop else liveStatusBarTop

    val primarySurface by animateColorAsState(
        targetValue = if (colors.isDark) Color(0xFF000000) else Color(0xFFFFFFFF),
        animationSpec = tween(280),
        label = "grid_primary_surface"
    )
    val gridBg by animateColorAsState(
        targetValue = if (colors.isDark) Color(0xFF070709) else Color(0xFFF7F7FA),
        animationSpec = tween(280),
        label = "grid_canvas_bg"
    )

    val dayCount = if (state.prefs.showWeekend) 7 else 5
    val slots = state.timeSlots.ifEmpty { (1..12).map { TimeSlotEntity(it, "", "") } }
    val rowHeight = 62.dp
    val timeAxisWidth = 42.dp

    var weekTitleCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var addBtnCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var settingsBtnCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(gridBg)
    ) {
        // Exact AndroidReader HomeScreen-style clean Apple top header block
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(primarySurface)
                .padding(top = statusBarTop)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Column(
                        modifier = Modifier
                            .onGloballyPositioned { weekTitleCoords = it }
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onOpenWeekPicker(weekTitleCoords.toAnchorBoundsPx()) }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AnimatedCounterText(
                                count = viewingWeek,
                                prefix = "第 ",
                                suffix = " 周",
                                style = TextStyle(
                                    fontSize = 31.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.7).sp,
                                ),
                                color = colors.labelPrimary,
                            )
                            Icon(
                                Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "切换周次",
                                tint = colors.labelSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Text(
                            text = semester.name + if (viewingWeek == state.currentWeek) " · 本周" else "",
                            color = if (viewingWeek == state.currentWeek) colors.accentBlue else colors.labelSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (viewingWeek != state.currentWeek) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.accentCoralSoftBg)
                                .clickable {
                                    onViewingWeekChange(state.currentWeek)
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("回本周", color = colors.accentCoral, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Top-right Apple Liquid Glass Circular Action Buttons (exact AndroidReader style!)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    val aiActive = state.serverState.isRunning || (state.prefs.cloudSyncEnabled && state.prefs.cloudBaseUrl.isNotBlank())
                    Box(contentAlignment = Alignment.TopEnd) {
                        LiquidGlassCircleButton(
                            backdrop = null,
                            icon = Icons.Rounded.AutoAwesome,
                            contentDescription = "AI 接入状态",
                            iconTint = if (aiActive) colors.accentBlue else colors.labelPrimary,
                            size = 38.dp,
                            iconSize = 18.dp,
                            onClick = onJumpToAiHub,
                        )
                        if (aiActive) {
                            Box(
                                modifier = Modifier
                                    .offset(x = (-1).dp, y = 1.dp)
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(colors.accentCoral)
                                    .border(1.5.dp, primarySurface, CircleShape)
                            )
                        }
                    }

                    LiquidGlassCircleButton(
                        backdrop = null,
                        icon = Icons.Rounded.Add,
                        contentDescription = "添加课程",
                        iconTint = colors.accentBlue,
                        size = 38.dp,
                        iconSize = 20.dp,
                        onClick = {
                            onOpenAddCourse(
                                LocalDate.now().dayOfWeek.value.coerceIn(1, dayCount),
                                1,
                                viewingWeek,
                                addBtnCoords.toAnchorBoundsPx(),
                            )
                        },
                        modifier = Modifier
                            .onGloballyPositioned { addBtnCoords = it }
                            .morphTriggerVisibility(expanded = isAddExpanded, iconMotion = MorphIconMotion.OrbPulse),
                    )

                    LiquidGlassCircleButton(
                        backdrop = null,
                        icon = Icons.Rounded.Settings,
                        contentDescription = "应用设置",
                        size = 38.dp,
                        iconSize = 19.dp,
                        onClick = { onOpenSettings(settingsBtnCoords.toAnchorBoundsPx()) },
                        modifier = Modifier
                            .onGloballyPositioned { settingsBtnCoords = it }
                            .morphTriggerVisibility(expanded = isSettingsExpanded, iconMotion = MorphIconMotion.GearSpin),
                    )
                }
            }
            HorizontalDivider(color = colors.divider.copy(alpha = 0.65f), thickness = 0.5.dp)
        }

        // Swipeable Weekly Timetable Pages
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
                today = state.nowDate,
                nowTime = state.nowTime,
                rowHeight = rowHeight,
                timeAxisWidth = timeAxisWidth,
                headerSurface = primarySurface,
                onCourseClick = onOpenCourseDetail,
                onEmptySlotClick = { day, sec, anchor -> onOpenAddCourse(day, sec, pageWeek, anchor) },
            )
        }
    }
}

@Composable
private fun WeekGridPage(
    semester: SemesterEntity,
    weekNumber: Int,
    dayCount: Int,
    timeSlots: List<TimeSlotEntity>,
    items: List<ResolvedCourseItem>,
    today: LocalDate,
    nowTime: LocalTime,
    rowHeight: Dp,
    timeAxisWidth: Dp,
    headerSurface: Color,
    onCourseClick: (ResolvedCourseItem, AnchorBoundsPx?) -> Unit,
    onEmptySlotClick: (dayOfWeek: Int, section: Int, anchor: AnchorBoundsPx?) -> Unit,
) {
    val colors = TimetableTheme.colors
    val dateFmt = remember { DateTimeFormatter.ofPattern("M/d") }
    val monthLabel = remember(semester, weekNumber) {
        "${ScheduleResolver.dateForWeekAndDay(semester, weekNumber, 1).monthValue}月"
    }
    val nowFraction = remember(timeSlots, nowTime) { ScheduleResolver.currentTimeSectionFraction(timeSlots, nowTime) }
    val totalGridHeight = rowHeight * timeSlots.size

    Column(modifier = Modifier.fillMaxSize()) {
        // Crisp Apple Weekday Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(headerSurface)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.width(timeAxisWidth), contentAlignment = Alignment.Center) {
                Text(monthLabel, color = colors.labelSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
            for (d in 1..dayCount) {
                val cellDate = ScheduleResolver.dateForWeekAndDay(semester, weekNumber, d)
                val isToday = cellDate == today
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 2.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isToday) colors.accentCoralSoftBg else Color.Transparent)
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = WeekParser.dayOfWeekShort(d).removePrefix("周"),
                        color = if (isToday) colors.accentCoral else colors.labelPrimary,
                        fontSize = 12.sp,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.SemiBold,
                    )
                    Text(
                        text = cellDate.format(dateFmt),
                        color = if (isToday) colors.accentCoral else colors.labelTertiary,
                        fontSize = 10.sp,
                    )
                }
            }
        }
        HorizontalDivider(color = colors.divider.copy(alpha = 0.55f), thickness = 0.5.dp)

        // Scrollable Grid
        Box(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 124.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(totalGridHeight)
            ) {
                // Time Axis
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
                                color = colors.labelPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (slot.startTime.isNotBlank()) {
                                Text(slot.startTime, color = colors.labelTertiary, fontSize = 9.sp)
                            }
                            if (slot.endTime.isNotBlank()) {
                                Text(slot.endTime, color = colors.labelTertiary.copy(alpha = 0.72f), fontSize = 9.sp)
                            }
                        }
                    }
                }

                // Course Matrix
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .height(totalGridHeight)
                ) {
                    val colWidth = maxWidth / dayCount

                    // Clean subtle hairline grid cells
                    Column(modifier = Modifier.fillMaxSize()) {
                        timeSlots.forEach { slot ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(rowHeight)
                            ) {
                                for (d in 1..dayCount) {
                                    var cellCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .onGloballyPositioned { cellCoords = it }
                                            .border(0.35.dp, colors.gridLine)
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                            ) { onEmptySlotClick(d, slot.section, cellCoords.toAnchorBoundsPx()) }
                                    )
                                }
                            }
                        }
                    }

                    val sectionIndexMap = remember(timeSlots) {
                        timeSlots.mapIndexed { idx, slot -> slot.section to idx }.toMap()
                    }
                    items.filter { it.dayOfWeek <= dayCount }.forEach { item ->
                        val startIdx = sectionIndexMap[item.startSection] ?: (item.startSection - 1).coerceAtLeast(0)
                        val endIdx = sectionIndexMap[item.endSection] ?: (item.endSection - 1).coerceAtLeast(startIdx)
                        val span = (endIdx - startIdx + 1).coerceAtLeast(1)

                        AppleCourseTile(
                            item = item,
                            modifier = Modifier
                                .offset(x = colWidth * (item.dayOfWeek - 1), y = rowHeight * startIdx)
                                .width(colWidth)
                                .height(rowHeight * span)
                                .padding(horizontal = 2.dp, vertical = 2.dp),
                            onClick = { anchor -> onCourseClick(item, anchor) },
                        )
                    }

                    // Live current-time Koi Coral hairline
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
                                        .background(colors.accentCoral)
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(1.8.dp)
                                        .background(colors.accentCoral)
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
private fun AppleCourseTile(
    item: ResolvedCourseItem,
    modifier: Modifier = Modifier,
    onClick: (AnchorBoundsPx?) -> Unit,
) {
    val colors = TimetableTheme.colors
    val accent = parseHexColor(item.colorHex)
    val isGhost = item.kind == ResolvedItemKind.NON_CURRENT_WEEK
    val interactionSource = remember { MutableInteractionSource() }
    val scale by rememberApplePressScaleState(interactionSource, pressedScale = 0.94f)
    var tileCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    val shape = remember { SquircleShape(12.dp) }
    val bgBrush = if (isGhost) {
        Brush.verticalGradient(listOf(colors.divider.copy(alpha = 0.50f), colors.divider.copy(alpha = 0.35f)))
    } else if (colors.isDark) {
        Brush.verticalGradient(listOf(accent.copy(alpha = 0.34f), accent.copy(alpha = 0.22f)))
    } else {
        Brush.verticalGradient(listOf(accent.copy(alpha = 0.16f), accent.copy(alpha = 0.10f)))
    }

    val titleColor = when {
        isGhost -> colors.labelTertiary
        colors.isDark -> Color.White.copy(alpha = 0.96f)
        else -> accent
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { tileCoords = it }
            .alpha(if (isGhost) 0.56f else 1f)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(bgBrush)
            .border(
                width = 0.7.dp,
                color = if (isGhost) colors.divider else accent.copy(alpha = if (colors.isDark) 0.50f else 0.32f),
                shape = shape,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) { onClick(tileCoords.toAnchorBoundsPx()) }
    ) {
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
                            .background(if (isGhost) colors.labelTertiary.copy(alpha = 0.22f) else colors.accentCoral)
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
                    color = if (isGhost) colors.labelTertiary else colors.labelPrimary.copy(alpha = 0.78f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
