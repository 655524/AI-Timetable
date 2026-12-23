package com.sakana.timetable.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import com.sakana.timetable.MainActivity
import com.sakana.timetable.R
import com.sakana.timetable.TimetableApp
import com.sakana.timetable.domain.ResolvedCourseItem
import com.sakana.timetable.domain.ScheduleResolver
import com.sakana.timetable.domain.WeekParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val ACTION_WIDGET_REFRESH = "com.sakana.timetable.widget.ACTION_REFRESH"
private const val ACTION_WIDGET_TIME_TICK = "com.sakana.timetable.widget.ACTION_TIME_TICK"

object TimetableWidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun requestUpdateAll(context: Context, pullCloudFirst: Boolean = false) {
        val appCtx = context.applicationContext
        scope.launch {
            updateAllSuspended(appCtx, pullCloudFirst)
        }
    }

    internal suspend fun updateAllSuspended(context: Context, pullCloudFirst: Boolean) {
        val app = context.applicationContext as? TimetableApp ?: return
        val mgr = AppWidgetManager.getInstance(context)
        val todayIds = mgr.getAppWidgetIds(ComponentName(context, TodayTimetableWidgetProvider::class.java))
        val nextIds = mgr.getAppWidgetIds(ComponentName(context, NextClassWidgetProvider::class.java))
        if (todayIds.isEmpty() && nextIds.isEmpty()) {
            cancelScheduledBoundaryRefresh(context)
            return
        }

        if (pullCloudFirst) {
            runCatching { app.cloudSyncEngine.syncSmart() }
        }

        val repo = app.repository
        repo.ensureInitialized()
        val semester = repo.getActiveSemester()
        val slots = repo.getTimeSlots()
        val courses = repo.getCoursesForActiveSemester()
        val overrides = repo.getOverridesForActiveSemester()
        val today = LocalDate.now()
        val nowTime = LocalTime.now()
        val summary = ScheduleResolver.buildTodaySummary(semester, courses, overrides, slots, today = today, nowTime = nowTime)
        val slotMap = slots.associateBy { it.section }

        if (todayIds.isNotEmpty()) {
            val rv = buildTodayViews(context, summary, slotMap, today, nowTime)
            todayIds.forEach { id -> mgr.updateAppWidget(id, rv) }
        }
        if (nextIds.isNotEmpty()) {
            val rv = buildNextViews(context, summary, slotMap, today)
            nextIds.forEach { id -> mgr.updateAppWidget(id, rv) }
        }
        scheduleNextBoundaryRefresh(context, summary, slotMap, today, nowTime)
    }

    /**
     * Schedules a single lightweight idle-safe AlarmManager broadcast at the next class start/end
     * boundary (or midnight rollover) so widgets gray out finished classes and switch countdowns on time.
     */
    private fun scheduleNextBoundaryRefresh(
        context: Context,
        summary: com.sakana.timetable.domain.TodayStatusSummary,
        slotMap: Map<Int, com.sakana.timetable.data.local.TimeSlotEntity>,
        today: LocalDate,
        nowTime: LocalTime,
    ) {
        val zone = ZoneId.systemDefault()
        val nowMs = System.currentTimeMillis()
        val candidates = mutableListOf<Long>()

        for (item in summary.todayItems) {
            val startT = slotMap[item.startSection]?.startTime?.let { ScheduleResolver.parseLocalTime(it) }
            val endT = slotMap[item.endSection]?.endTime?.let { ScheduleResolver.parseLocalTime(it) }
            if (startT != null && startT.isAfter(nowTime)) {
                candidates.add(LocalDateTime.of(today, startT).plusSeconds(5).atZone(zone).toInstant().toEpochMilli())
            }
            if (endT != null && endT.isAfter(nowTime)) {
                candidates.add(LocalDateTime.of(today, endT).plusSeconds(5).atZone(zone).toInstant().toEpochMilli())
            }
        }
        // Always include tomorrow 00:00:10 rollover so the widget switches date cleanly at midnight
        candidates.add(LocalDateTime.of(today.plusDays(1), LocalTime.of(0, 0, 10)).atZone(zone).toInstant().toEpochMilli())

        val nextTrigger = candidates.filter { it > nowMs + 5_000L }.minOrNull() ?: return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = timeTickPendingIntent(context)
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, nextTrigger, pi)
        }
    }

    internal fun cancelScheduledBoundaryRefresh(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        runCatching { alarmManager.cancel(timeTickPendingIntent(context)) }
    }

    private fun timeTickPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, TodayTimetableWidgetProvider::class.java).apply {
            action = ACTION_WIDGET_TIME_TICK
        }
        return PendingIntent.getBroadcast(
            context,
            103,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildTodayViews(
        context: Context,
        summary: com.sakana.timetable.domain.TodayStatusSummary,
        slotMap: Map<Int, com.sakana.timetable.data.local.TimeSlotEntity>,
        today: LocalDate,
        nowTime: LocalTime,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_today_timetable)
        val dateText = "${today.format(DateTimeFormatter.ofPattern("M月d日"))} ${WeekParser.dayOfWeekShort(today.dayOfWeek.value)} · 第${summary.currentWeek}周"
        views.setTextViewText(R.id.tv_widget_date, dateText)
        views.setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent(context))
        views.setOnClickPendingIntent(
            R.id.btn_widget_refresh,
            refreshPendingIntent(context, TodayTimetableWidgetProvider::class.java, 101)
        )

        val rowIds = listOf(R.id.row_course_1, R.id.row_course_2, R.id.row_course_3, R.id.row_course_4)
        val barIds = listOf(R.id.bar_course_1, R.id.bar_course_2, R.id.bar_course_3, R.id.bar_course_4)
        val nameIds = listOf(R.id.tv_course_name_1, R.id.tv_course_name_2, R.id.tv_course_name_3, R.id.tv_course_name_4)
        val metaIds = listOf(R.id.tv_course_meta_1, R.id.tv_course_meta_2, R.id.tv_course_meta_3, R.id.tv_course_meta_4)
        val secIds = listOf(R.id.tv_course_sec_1, R.id.tv_course_sec_2, R.id.tv_course_sec_3, R.id.tv_course_sec_4)

        val displayEntries: List<Pair<ResolvedCourseItem, Boolean>>
        val showingTomorrow: Boolean
        if (summary.todayItems.isNotEmpty()) {
            val (finishedItems, activeItems) = summary.todayItems.partition { item ->
                isCourseFinished(item, slotMap, nowTime)
            }
            // Ongoing & upcoming classes stay on top; completed classes sink to the bottom grayed out
            displayEntries = activeItems.map { it to false } + finishedItems.map { it to true }
            showingTomorrow = false
            views.setTextViewText(R.id.tv_widget_title, "今日课表")
            when {
                summary.ongoingItem != null -> {
                    views.setTextViewText(R.id.tv_widget_badge, "上课中 · 剩${summary.ongoingMinutesLeft ?: 0}分")
                    views.setInt(R.id.tv_widget_badge, "setBackgroundResource", R.drawable.widget_pill_coral)
                    views.setTextColor(R.id.tv_widget_badge, context.getColor(R.color.widget_accent_coral))
                }

                activeItems.isEmpty() -> {
                    views.setTextViewText(R.id.tv_widget_badge, "今日已上完")
                    views.setInt(R.id.tv_widget_badge, "setBackgroundResource", R.drawable.widget_item_card_finished)
                    views.setTextColor(R.id.tv_widget_badge, context.getColor(R.color.widget_label_finished))
                }

                finishedItems.isNotEmpty() -> {
                    views.setTextViewText(R.id.tv_widget_badge, "剩 ${activeItems.size} 节")
                    views.setInt(R.id.tv_widget_badge, "setBackgroundResource", R.drawable.widget_pill_teal)
                    views.setTextColor(R.id.tv_widget_badge, context.getColor(R.color.widget_accent_teal))
                }

                else -> {
                    views.setTextViewText(R.id.tv_widget_badge, "今日 ${summary.todayItems.size} 节")
                    views.setInt(R.id.tv_widget_badge, "setBackgroundResource", R.drawable.widget_pill_teal)
                    views.setTextColor(R.id.tv_widget_badge, context.getColor(R.color.widget_accent_teal))
                }
            }
        } else if (summary.tomorrowItems.isNotEmpty()) {
            displayEntries = summary.tomorrowItems.map { it to false }
            showingTomorrow = true
            views.setTextViewText(R.id.tv_widget_title, "今日无课 · 明日预告")
            views.setTextViewText(R.id.tv_widget_badge, "明日 ${summary.tomorrowItems.size} 节")
            views.setInt(R.id.tv_widget_badge, "setBackgroundResource", R.drawable.widget_pill_teal)
            views.setTextColor(R.id.tv_widget_badge, context.getColor(R.color.widget_accent_teal))
        } else {
            displayEntries = emptyList()
            showingTomorrow = false
            views.setTextViewText(R.id.tv_widget_title, "今日课表")
            views.setTextViewText(R.id.tv_widget_badge, "空闲")
            views.setInt(R.id.tv_widget_badge, "setBackgroundResource", R.drawable.widget_pill_teal)
            views.setTextColor(R.id.tv_widget_badge, context.getColor(R.color.widget_accent_teal))
        }

        if (displayEntries.isEmpty()) {
            rowIds.forEach { views.setViewVisibility(it, View.GONE) }
            views.setViewVisibility(R.id.layout_empty_state, View.VISIBLE)
            views.setTextViewText(R.id.tv_empty_headline, "今明两天均无排课")
            views.setTextViewText(R.id.tv_empty_sub, "点击打开「课表」查看整周安排")
        } else {
            views.setViewVisibility(R.id.layout_empty_state, View.GONE)
            for (i in 0 until 4) {
                val entry = displayEntries.getOrNull(i)
                if (entry == null) {
                    views.setViewVisibility(rowIds[i], View.GONE)
                } else {
                    val (item, isFinished) = entry
                    views.setViewVisibility(rowIds[i], View.VISIBLE)
                    val isOngoing = !showingTomorrow && !isFinished && item.uniqueKey == summary.ongoingItem?.uniqueKey

                    val rowBg = if (isFinished) R.drawable.widget_item_card_finished else R.drawable.widget_item_card
                    val barColor = when {
                        isFinished -> context.getColor(R.color.widget_bar_finished)
                        isOngoing -> context.getColor(R.color.widget_accent_coral)
                        else -> parseSafeColor(item.colorHex, context.getColor(R.color.widget_accent_teal))
                    }
                    val nameColor = context.getColor(
                        if (isFinished) R.color.widget_label_finished else R.color.widget_label_primary
                    )
                    val metaColor = context.getColor(
                        if (isFinished) R.color.widget_label_finished_sub else R.color.widget_label_secondary
                    )
                    val secColor = context.getColor(
                        when {
                            isFinished -> R.color.widget_label_finished
                            isOngoing -> R.color.widget_accent_coral
                            else -> R.color.widget_accent_teal
                        }
                    )

                    views.setInt(rowIds[i], "setBackgroundResource", rowBg)
                    views.setInt(barIds[i], "setBackgroundColor", barColor)
                    views.setTextColor(nameIds[i], nameColor)
                    views.setTextColor(metaIds[i], metaColor)
                    views.setTextColor(secIds[i], secColor)

                    val titlePrefix = when {
                        isOngoing -> "[上课中] "
                        !isFinished && item.badgeText != null -> "[${item.badgeText}] "
                        else -> ""
                    }
                    views.setTextViewText(nameIds[i], "$titlePrefix${item.name}")
                    val startClock = slotMap[item.startSection]?.startTime.orEmpty()
                    val endClock = slotMap[item.endSection]?.endTime.orEmpty()
                    val clockText = if (startClock.isNotBlank()) "$startClock-$endClock" else "第${item.startSection}-${item.endSection}节"
                    val locText = if (item.location.isNotBlank()) " · ${item.location}" else ""
                    views.setTextViewText(metaIds[i], "$clockText$locText")
                    views.setTextViewText(
                        secIds[i],
                        if (isFinished) "已结束" else "${item.startSection}-${item.endSection}节"
                    )
                }
            }
        }
        return views
    }

    private fun isCourseFinished(
        item: ResolvedCourseItem,
        slotMap: Map<Int, com.sakana.timetable.data.local.TimeSlotEntity>,
        nowTime: LocalTime,
    ): Boolean {
        val endStr = slotMap[item.endSection]?.endTime ?: return false
        val endT = ScheduleResolver.parseLocalTime(endStr) ?: return false
        return !nowTime.isBefore(endT)
    }

    private fun buildNextViews(
        context: Context,
        summary: com.sakana.timetable.domain.TodayStatusSummary,
        slotMap: Map<Int, com.sakana.timetable.data.local.TimeSlotEntity>,
        today: LocalDate,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_next_class)
        views.setTextViewText(
            R.id.tv_next_week,
            "第${summary.currentWeek}周 · ${WeekParser.dayOfWeekShort(today.dayOfWeek.value)}"
        )
        views.setOnClickPendingIntent(R.id.widget_next_root, openAppPendingIntent(context))
        views.setOnClickPendingIntent(
            R.id.btn_next_refresh,
            refreshPendingIntent(context, NextClassWidgetProvider::class.java, 102)
        )

        val ongoing = summary.ongoingItem
        val next = summary.nextItem
        val tomorrowFirst = summary.tomorrowItems.firstOrNull()

        when {
            ongoing != null -> {
                views.setTextViewText(R.id.tv_next_status_pill, "上课中 · 剩${summary.ongoingMinutesLeft ?: 0}分")
                views.setInt(R.id.tv_next_status_pill, "setBackgroundResource", R.drawable.widget_pill_coral)
                views.setTextColor(R.id.tv_next_status_pill, context.getColor(R.color.widget_accent_coral))
                bindNextCourseFields(views, ongoing, slotMap, prefix = "")
            }

            next != null -> {
                val mins = summary.minutesUntilNext ?: 0
                val wait = if (mins >= 60) "${mins / 60}时${mins % 60}分后" else "${mins}分钟后"
                views.setTextViewText(R.id.tv_next_status_pill, "下一节 · $wait")
                views.setInt(R.id.tv_next_status_pill, "setBackgroundResource", R.drawable.widget_pill_teal)
                views.setTextColor(R.id.tv_next_status_pill, context.getColor(R.color.widget_accent_teal))
                bindNextCourseFields(views, next, slotMap, prefix = "")
            }

            tomorrowFirst != null -> {
                views.setTextViewText(R.id.tv_next_status_pill, "明日首节预告")
                views.setInt(R.id.tv_next_status_pill, "setBackgroundResource", R.drawable.widget_pill_teal)
                views.setTextColor(R.id.tv_next_status_pill, context.getColor(R.color.widget_accent_teal))
                bindNextCourseFields(views, tomorrowFirst, slotMap, prefix = "明日 ")
            }

            else -> {
                views.setTextViewText(R.id.tv_next_status_pill, "轻松时刻")
                views.setInt(R.id.tv_next_status_pill, "setBackgroundResource", R.drawable.widget_pill_teal)
                views.setTextColor(R.id.tv_next_status_pill, context.getColor(R.color.widget_accent_teal))
                views.setTextViewText(R.id.tv_next_course_name, if (summary.todayItems.isEmpty()) "今日无排课" else "今日已全部下课")
                views.setTextViewText(R.id.tv_next_time, "今明均无待上课程")
                views.setTextViewText(R.id.tv_next_location, "点击查看整周课表")
            }
        }
        return views
    }

    private fun bindNextCourseFields(
        views: RemoteViews,
        item: ResolvedCourseItem,
        slotMap: Map<Int, com.sakana.timetable.data.local.TimeSlotEntity>,
        prefix: String,
    ) {
        views.setTextViewText(R.id.tv_next_course_name, item.name)
        val sTime = slotMap[item.startSection]?.startTime.orEmpty()
        val eTime = slotMap[item.endSection]?.endTime.orEmpty()
        val timeLine = "${prefix}第${item.startSection}-${item.endSection}节" +
            if (sTime.isNotBlank()) " · $sTime-$eTime" else ""
        views.setTextViewText(R.id.tv_next_time, timeLine)
        views.setTextViewText(
            R.id.tv_next_location,
            if (item.location.isNotBlank()) "@${item.location}" else item.teacher.ifBlank { "未设教室" }
        )
    }

    private fun parseSafeColor(hex: String, fallback: Int): Int =
        runCatching { Color.parseColor(hex.trim()) }.getOrDefault(fallback)

    private fun openAppPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            200,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun refreshPendingIntent(context: Context, cls: Class<*>, reqCode: Int): PendingIntent {
        val intent = Intent(context, cls).apply { action = ACTION_WIDGET_REFRESH }
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

class TodayTimetableWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                TimetableWidgetUpdater.updateAllSuspended(context, pullCloudFirst = false)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        val isManualRefresh = action == ACTION_WIDGET_REFRESH
        val isTimeBoundary = action == ACTION_WIDGET_TIME_TICK ||
            action == Intent.ACTION_DATE_CHANGED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED
        if (isManualRefresh || isTimeBoundary) {
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    TimetableWidgetUpdater.updateAllSuspended(context, pullCloudFirst = isManualRefresh)
                } finally {
                    pending.finish()
                }
            }
        }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        val mgr = AppWidgetManager.getInstance(context)
        val nextIds = mgr.getAppWidgetIds(ComponentName(context, NextClassWidgetProvider::class.java))
        if (nextIds.isEmpty()) {
            TimetableWidgetUpdater.cancelScheduledBoundaryRefresh(context)
        }
    }
}

class NextClassWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                TimetableWidgetUpdater.updateAllSuspended(context, pullCloudFirst = false)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_WIDGET_REFRESH) {
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    TimetableWidgetUpdater.updateAllSuspended(context, pullCloudFirst = true)
                } finally {
                    pending.finish()
                }
            }
        }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        val mgr = AppWidgetManager.getInstance(context)
        val todayIds = mgr.getAppWidgetIds(ComponentName(context, TodayTimetableWidgetProvider::class.java))
        if (todayIds.isEmpty()) {
            TimetableWidgetUpdater.cancelScheduledBoundaryRefresh(context)
        }
    }
}
