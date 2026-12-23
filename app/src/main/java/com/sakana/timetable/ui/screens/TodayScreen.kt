package com.sakana.timetable.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sakana.timetable.data.local.TimeSlotEntity
import com.sakana.timetable.domain.ResolvedCourseItem
import com.sakana.timetable.domain.ScheduleResolver
import com.sakana.timetable.domain.WeekParser
import com.sakana.timetable.ui.MainUiState
import com.sakana.timetable.ui.components.AnchorBoundsPx
import com.sakana.timetable.ui.components.AnimatedCounterText
import com.sakana.timetable.ui.components.ApplePrimaryButton
import com.sakana.timetable.ui.components.AppleSecondaryButton
import com.sakana.timetable.ui.components.AppleSectionCard
import com.sakana.timetable.ui.components.LiquidGlassCircleButton
import com.sakana.timetable.ui.components.LocalStableStatusBarTop
import com.sakana.timetable.ui.components.MorphIconMotion
import com.sakana.timetable.ui.components.morphTriggerVisibility
import com.sakana.timetable.ui.components.toAnchorBoundsPx
import com.sakana.timetable.ui.theme.TimetableTheme
import com.sakana.timetable.ui.theme.parseHexColor
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun TodayScreen(
    state: MainUiState,
    onJumpToAiHub: () -> Unit,
    onJumpToImport: () -> Unit,
    onOpenQuickTempAdd: (AnchorBoundsPx?) -> Unit,
    onOpenCourseDetail: (ResolvedCourseItem, AnchorBoundsPx?) -> Unit,
    onOpenSettings: (AnchorBoundsPx?) -> Unit,
    isSettingsExpanded: Boolean,
) {
    val colors = TimetableTheme.colors
    val summary = state.todaySummary
    val semester = state.activeSemester
    val slotMap = remember(state.timeSlots) { state.timeSlots.associateBy { it.section } }
    val today = state.nowDate
    val nowTime = state.nowTime
    val dateHeader = remember(today) { today.format(DateTimeFormatter.ofPattern("M月d日")) }

    val liveStatusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val stableStatusBarTop = LocalStableStatusBarTop.current
    val statusBarTop = if (stableStatusBarTop > 0.dp) stableStatusBarTop else liveStatusBarTop

    val pageBg by animateColorAsState(
        targetValue = colors.background,
        animationSpec = tween(280),
        label = "today_page_bg"
    )

    var settingsBtnCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var tempAddCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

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
        // Exact AndroidReader 34sp Bold Apple Header
        item(key = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "$dateHeader · ${WeekParser.dayOfWeekShort(today.dayOfWeek.value)}" +
                            if (semester != null) " · 第${state.currentWeek}周" else "",
                        color = colors.accentBlue,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "今日",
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
                    onClick = { onOpenSettings(settingsBtnCoords.toAnchorBoundsPx()) },
                    modifier = Modifier
                        .onGloballyPositioned { settingsBtnCoords = it }
                        .morphTriggerVisibility(expanded = isSettingsExpanded, iconMotion = MorphIconMotion.GearSpin),
                )
            }
        }

        // Apple Books-style Hero Status Card with Circular Goal/Class Ring
        item(key = "hero") {
            AppleSectionCard(
                cornerRadius = 24.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            when {
                                summary?.ongoingItem != null -> {
                                    val cur = summary.ongoingItem
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(colors.accentCoral)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("正在上课", color = colors.accentCoral, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Text(cur.name, color = colors.labelPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "第${cur.startSection}-${cur.endSection}节" +
                                            if (cur.location.isNotBlank()) " · ${cur.location}" else "",
                                        color = colors.labelSecondary,
                                        fontSize = 13.sp,
                                    )
                                }

                                summary?.nextItem != null -> {
                                    val next = summary.nextItem
                                    val mins = summary.minutesUntilNext ?: 0
                                    val waitStr = if (mins >= 60) "${mins / 60}小时${mins % 60}分后" else "${mins}分钟后"
                                    Text("下一节课 · $waitStr", color = colors.accentBlue, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                    Text(next.name, color = colors.labelPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                    val sTime = slotMap[next.startSection]?.startTime.orEmpty()
                                    val eTime = slotMap[next.endSection]?.endTime.orEmpty()
                                    Text(
                                        text = "第${next.startSection}-${next.endSection}节 ($sTime-$eTime)" +
                                            if (next.location.isNotBlank()) " · ${next.location}" else "",
                                        color = colors.labelSecondary,
                                        fontSize = 13.sp,
                                    )
                                }

                                else -> {
                                    Text(
                                        text = if (summary?.todayItems.isNullOrEmpty()) "今日无排课" else "今日课程已全部结束",
                                        color = colors.labelPrimary,
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = if (state.serverState.isRunning) {
                                            "AI 服务在线，随时可跟 Muse 说一声临时加课"
                                        } else {
                                            "自由安排学习与休息，可在「AI 接入」开启助手联动"
                                        },
                                        color = colors.labelSecondary,
                                        fontSize = 13.sp,
                                        lineHeight = 19.sp,
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.width(12.dp))

                        // Apple Books-style crisp circular ring indicator (accurate finished / total progress)
                        val finishedCount = remember(summary?.todayItems, slotMap, nowTime) {
                            summary?.todayItems?.count { item ->
                                val endStr = slotMap[item.endSection]?.endTime
                                val endT = endStr?.let { ScheduleResolver.parseLocalTime(it) }
                                endT != null && !nowTime.isBefore(endT)
                            } ?: 0
                        }
                        val ringProgress = when {
                            summary?.ongoingProgress != null -> summary.ongoingProgress
                            summary != null && summary.todayItems.isNotEmpty() -> {
                                finishedCount.toFloat() / summary.todayItems.size.toFloat()
                            }
                            else -> 1f
                        }
                        val ringColor = if (summary?.ongoingItem != null) colors.accentCoral else colors.accentBlue
                        Box(modifier = Modifier.size(68.dp), contentAlignment = Alignment.Center) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val stroke = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                                drawArc(
                                    color = colors.ringTrack,
                                    startAngle = -90f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    style = stroke,
                                )
                                if (ringProgress > 0.005f) {
                                    drawArc(
                                        color = ringColor,
                                        startAngle = -90f,
                                        sweepAngle = 360f * ringProgress.coerceIn(0f, 1f),
                                        useCenter = false,
                                        style = stroke,
                                    )
                                }
                            }
                            if (summary?.ongoingMinutesLeft != null) {
                                AnimatedCounterText(
                                    count = summary.ongoingMinutesLeft,
                                    suffix = "分",
                                    style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                    color = colors.labelPrimary,
                                )
                            } else if (summary != null && summary.todayItems.isNotEmpty()) {
                                Text(
                                    text = "$finishedCount/${summary.todayItems.size}",
                                    color = colors.labelPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            } else {
                                Text(
                                    text = "0节",
                                    color = colors.labelPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    // Action Buttons Row (exact AndroidReader HomeScreen style!)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        ApplePrimaryButton(
                            text = "临时加课",
                            icon = Icons.Rounded.Add,
                            containerColor = colors.accentCoral,
                            verticalPadding = 11.dp,
                            onClick = { onOpenQuickTempAdd(tempAddCoords.toAnchorBoundsPx()) },
                            modifier = Modifier
                                .weight(1f)
                                .onGloballyPositioned { tempAddCoords = it },
                        )
                        AppleSecondaryButton(
                            text = "AI 识图",
                            icon = Icons.Rounded.DocumentScanner,
                            verticalPadding = 11.dp,
                            onClick = onJumpToImport,
                            modifier = Modifier.weight(1f),
                        )
                        AppleSecondaryButton(
                            text = if (state.serverState.isRunning) "AI在线" else "AI接入",
                            icon = Icons.Rounded.AutoAwesome,
                            textColor = if (state.serverState.isRunning) colors.accentBlue else colors.labelPrimary,
                            verticalPadding = 11.dp,
                            onClick = onJumpToAiHub,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Today Section
        item(key = "today_title") {
            AgendaSectionTitle("今天", "${summary?.todayItems?.size ?: 0} 节课")
        }

        if (summary == null || summary.todayItems.isEmpty()) {
            item(key = "today_empty") {
                AppleSectionCard(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("今天没有排课安排", color = colors.labelTertiary, fontSize = 13.5.sp)
                    }
                }
            }
        } else {
            items(summary.todayItems, key = { "today_${it.uniqueKey}" }) { item ->
                AgendaRowCard(
                    item = item,
                    slotMap = slotMap,
                    isOngoing = item.uniqueKey == summary.ongoingItem?.uniqueKey,
                    onClick = { anchor -> onOpenCourseDetail(item, anchor) },
                )
            }
        }

        // Tomorrow Section
        item(key = "tomorrow_title") {
            Spacer(Modifier.height(4.dp))
            AgendaSectionTitle("明天预告", "${summary?.tomorrowItems?.size ?: 0} 节课")
        }

        if (summary == null || summary.tomorrowItems.isEmpty()) {
            item(key = "tomorrow_empty") {
                AppleSectionCard(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("明天无课，可自由支配", color = colors.labelTertiary, fontSize = 13.5.sp)
                    }
                }
            }
        } else {
            items(summary.tomorrowItems, key = { "tomorrow_${it.uniqueKey}" }) { item ->
                AgendaRowCard(
                    item = item,
                    slotMap = slotMap,
                    isOngoing = false,
                    onClick = { anchor -> onOpenCourseDetail(item, anchor) },
                )
            }
        }
    }
}

@Composable
private fun AgendaSectionTitle(title: String, trailing: String) {
    val colors = TimetableTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = colors.labelPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text(trailing, color = colors.labelSecondary, fontSize = 13.sp)
    }
}

@Composable
private fun AgendaRowCard(
    item: ResolvedCourseItem,
    slotMap: Map<Int, TimeSlotEntity>,
    isOngoing: Boolean,
    onClick: (AnchorBoundsPx?) -> Unit,
) {
    val colors = TimetableTheme.colors
    val accent = parseHexColor(item.colorHex)
    val startClock = slotMap[item.startSection]?.startTime ?: "第${item.startSection}节"
    val endClock = slotMap[item.endSection]?.endTime ?: "第${item.endSection}节"
    var cardCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    AppleSectionCard(
        cornerRadius = 20.dp,
        onClick = { onClick(cardCoords.toAnchorBoundsPx()) },
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { cardCoords = it },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.width(56.dp), horizontalAlignment = Alignment.End) {
                Text(startClock, color = colors.labelPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(endClock, color = colors.labelTertiary, fontSize = 11.5.sp)
                Text("${item.startSection}-${item.endSection}节", color = colors.accentBlue, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(46.dp)
                    .clip(CircleShape)
                    .background(if (isOngoing) colors.accentCoral else accent)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item.name, color = colors.labelPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    if (isOngoing) {
                        Spacer(Modifier.width(7.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.accentCoralSoftBg)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) { Text("进行中", color = colors.accentCoral, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                    } else if (item.badgeText != null) {
                        Spacer(Modifier.width(7.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.accentCoralSoftBg)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) { Text(item.badgeText, color = colors.accentCoral, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (item.location.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.LocationOn, null, tint = colors.labelSecondary, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(2.dp))
                            Text(item.location, color = colors.labelSecondary, fontSize = 12.5.sp)
                        }
                    }
                    if (item.teacher.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Person, null, tint = colors.labelSecondary, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(2.dp))
                            Text(item.teacher, color = colors.labelSecondary, fontSize = 12.5.sp)
                        }
                    }
                }
            }
        }
    }
}
