package com.sakana.timetable.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.sakana.timetable.data.local.TimeSlotEntity
import com.sakana.timetable.domain.ResolvedCourseItem
import com.sakana.timetable.domain.WeekParser
import com.sakana.timetable.ui.MainUiState
import com.sakana.timetable.ui.components.AnimatedCounterText
import com.sakana.timetable.ui.components.CourseEditorSheet
import com.sakana.timetable.ui.components.LiquidGlassPillButton
import com.sakana.timetable.ui.components.LiquidGlassSurface
import com.sakana.timetable.ui.theme.KoiCoral
import com.sakana.timetable.ui.theme.MistSeaTeal
import com.sakana.timetable.ui.theme.TimetableTheme
import com.sakana.timetable.ui.theme.parseHexColor
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun TodayScreen(
    state: MainUiState,
    backdrop: Backdrop?,
    onJumpToAiHub: () -> Unit,
    onJumpToImport: () -> Unit,
    onSaveRegularCourse: (Long, String, String, String, Int, Int, Int, String, String, String) -> Unit,
    onAddExtraClass: (String, String, String, Int, Int, Int, Int, String) -> Unit,
) {
    val colors = TimetableTheme.colors
    val summary = state.todaySummary
    val semester = state.activeSemester
    val slotMap = remember(state.timeSlots) { state.timeSlots.associateBy { it.section } }
    val today = remember { LocalDate.now() }
    val dateHeader = remember { today.format(DateTimeFormatter.ofPattern("M月d日")) }
    var showQuickAdd by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Page Title
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Column {
                Text(
                    text = "$dateHeader · ${WeekParser.dayOfWeekShort(today.dayOfWeek.value)}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MistSeaTeal,
                )
                Text(
                    text = "今日日程",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.labelPrimary,
                )
            }
            if (semester != null) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MistSeaTeal.copy(alpha = if (colors.isDark) 0.24f else 0.12f))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "${semester.name} · 第${state.currentWeek}周",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primaryAccent,
                    )
                }
            }
        }

        // Hero Liquid Glass Status Card
        val isHighlighted = summary?.ongoingItem != null || summary?.nextItem != null
        LiquidGlassSurface(
            backdrop = backdrop,
            shape = RoundedCornerShape(26.dp),
            blurRadius = 8.dp,
            strongTint = true,
            shimmerBorder = isHighlighted,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                when {
                    summary?.ongoingItem != null -> {
                        val cur = summary.ongoingItem
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(KoiCoral)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("正在上课", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = KoiCoral)
                            Spacer(Modifier.weight(1f))
                            AnimatedCounterText(
                                count = summary.ongoingMinutesLeft ?: 0,
                                prefix = "距离下课 ",
                                suffix = " 分钟",
                                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                color = colors.labelSecondary,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(cur.name, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.labelPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = buildString {
                                append("第${cur.startSection}-${cur.endSection}节")
                                if (cur.location.isNotBlank()) append(" · ${cur.location}")
                                if (cur.teacher.isNotBlank()) append(" · ${cur.teacher}")
                            },
                            fontSize = 13.sp,
                            color = colors.labelSecondary,
                        )
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { (summary.ongoingProgress ?: 0f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = KoiCoral,
                            trackColor = colors.divider,
                        )
                    }

                    summary?.nextItem != null -> {
                        val next = summary.nextItem
                        val mins = summary.minutesUntilNext ?: 0
                        val timeText = if (mins >= 60) "${mins / 60} 小时 ${mins % 60} 分钟后开始" else "$mins 分钟后开始"
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.WbSunny, null, tint = MistSeaTeal, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("下一节课 · $timeText", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MistSeaTeal)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(next.name, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.labelPrimary)
                        Spacer(Modifier.height(4.dp))
                        val sTime = slotMap[next.startSection]?.startTime.orEmpty()
                        val eTime = slotMap[next.endSection]?.endTime.orEmpty()
                        Text(
                            text = "第${next.startSection}-${next.endSection}节 ($sTime-$eTime)" +
                                if (next.location.isNotBlank()) " · ${next.location}" else "",
                            fontSize = 13.sp,
                            color = colors.labelSecondary,
                        )
                    }

                    else -> {
                        Text(
                            text = if (summary?.todayItems.isNullOrEmpty()) "今天没有排课" else "今日课程已全部结束",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.labelPrimary,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (state.serverState.isRunning) {
                                "AI 课表服务已就绪，随时可以跟 Muse 或其他 AI 说一声临时加课。"
                            } else {
                                "轻轻松松安排自习或休息吧，需要让 AI 改课表时可在「AI 接入」开启服务。"
                            },
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = colors.labelSecondary,
                        )
                    }
                }
            }
        }

        // Quick Actions Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LiquidGlassPillButton(
                backdrop = backdrop,
                text = "临时加课",
                icon = Icons.Rounded.Add,
                accentColor = KoiCoral,
                onClick = { showQuickAdd = true },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 10.dp, horizontal = 10.dp),
            )
            LiquidGlassPillButton(
                backdrop = backdrop,
                text = "AI 识图",
                icon = Icons.Rounded.DocumentScanner,
                accentColor = MistSeaTeal,
                onClick = onJumpToImport,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 10.dp, horizontal = 10.dp),
            )
            LiquidGlassPillButton(
                backdrop = backdrop,
                text = if (state.serverState.isRunning) "AI 已开启" else "AI 接入",
                icon = Icons.Rounded.AutoAwesome,
                accentColor = if (state.serverState.isRunning) MistSeaTeal else null,
                onClick = onJumpToAiHub,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 10.dp, horizontal = 10.dp),
            )
        }

        // Today's Timeline
        SectionHeader("今天", "${summary?.todayItems?.size ?: 0} 节课")
        if (summary == null || summary.todayItems.isEmpty()) {
            EmptyAgendaCard(backdrop, "今天暂无课程安排")
        } else {
            summary.todayItems.forEach { item ->
                AgendaClassCard(backdrop, item, slotMap, isOngoing = item.uniqueKey == summary.ongoingItem?.uniqueKey)
            }
        }

        // Tomorrow's Preview
        Spacer(Modifier.height(4.dp))
        SectionHeader("明天预告", "${summary?.tomorrowItems?.size ?: 0} 节课")
        if (summary == null || summary.tomorrowItems.isEmpty()) {
            EmptyAgendaCard(backdrop, "明天无课，可自由支配")
        } else {
            summary.tomorrowItems.forEach { item ->
                AgendaClassCard(backdrop, item, slotMap, isOngoing = false)
            }
        }
    }

    if (showQuickAdd && semester != null) {
        CourseEditorSheet(
            editingCourse = null,
            initialDayOfWeek = today.dayOfWeek.value,
            initialStartSection = 5,
            initialWeek = state.currentWeek,
            isTemporaryModeDefault = true,
            totalWeeks = semester.totalWeeks,
            maxSection = state.timeSlots.maxOfOrNull { it.section } ?: 12,
            onDismiss = { showQuickAdd = false },
            onSaveRegular = onSaveRegularCourse,
            onSaveExtra = onAddExtraClass,
        )
    }
}

@Composable
private fun SectionHeader(title: String, trailing: String) {
    val colors = TimetableTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.labelPrimary)
        Text(trailing, fontSize = 12.sp, color = colors.labelSecondary)
    }
}

@Composable
private fun EmptyAgendaCard(backdrop: Backdrop?, text: String) {
    val colors = TimetableTheme.colors
    LiquidGlassSurface(
        backdrop = backdrop,
        shape = RoundedCornerShape(20.dp),
        blurRadius = 5.dp,
        elevation = 6.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 22.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text, fontSize = 13.sp, color = colors.labelTertiary)
        }
    }
}

@Composable
private fun AgendaClassCard(
    backdrop: Backdrop?,
    item: ResolvedCourseItem,
    slotMap: Map<Int, TimeSlotEntity>,
    isOngoing: Boolean,
) {
    val colors = TimetableTheme.colors
    val accent = parseHexColor(item.colorHex)
    val startClock = slotMap[item.startSection]?.startTime ?: "第${item.startSection}节"
    val endClock = slotMap[item.endSection]?.endTime ?: "第${item.endSection}节"

    LiquidGlassSurface(
        backdrop = backdrop,
        shape = RoundedCornerShape(20.dp),
        blurRadius = 6.dp,
        strongTint = isOngoing,
        shimmerBorder = isOngoing,
        elevation = 8.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.width(58.dp),
                horizontalAlignment = Alignment.End,
            ) {
                Text(startClock, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.labelPrimary)
                Text(endClock, fontSize = 11.sp, color = colors.labelTertiary)
                Text(
                    "${item.startSection}-${item.endSection}节",
                    fontSize = 10.sp,
                    color = colors.primaryAccent,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.name,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.labelPrimary,
                    )
                    if (item.badgeText != null) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(KoiCoral.copy(alpha = 0.16f))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(item.badgeText, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = KoiCoral)
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (item.location.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.LocationOn, null, tint = colors.labelSecondary, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(2.dp))
                            Text(item.location, fontSize = 12.sp, color = colors.labelSecondary)
                        }
                    }
                    if (item.teacher.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Person, null, tint = colors.labelSecondary, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(2.dp))
                            Text(item.teacher, fontSize = 12.sp, color = colors.labelSecondary)
                        }
                    }
                }
            }
        }
    }
}
