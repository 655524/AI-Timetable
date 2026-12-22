package com.sakana.timetable.server

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.sakana.timetable.MainActivity
import com.sakana.timetable.R
import java.util.concurrent.atomic.AtomicInteger

object AiNotificationHelper {
    const val CHANNEL_SERVER = "sakana_ai_server"
    const val CHANNEL_AI_EVENTS = "sakana_ai_events"
    private val nextEventNotifId = AtomicInteger(2000)

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val serverChannel = NotificationChannel(
                CHANNEL_SERVER,
                "AI 接入服务状态",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "保持内嵌 MCP / REST 课表服务在后台稳定运行"
                setShowBadge(false)
            }
            val eventChannel = NotificationChannel(
                CHANNEL_AI_EVENTS,
                "AI 课表变更提醒",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "当 Muse 或其他 AI 助手新增、调整或提交课表修改建议时提醒"
            }
            nm.createNotificationChannel(serverChannel)
            nm.createNotificationChannel(eventChannel)
        }
    }

    fun notifyAiChange(
        context: Context,
        clientName: String,
        summary: String,
        isPendingApproval: Boolean,
    ) {
        ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (isPendingApproval) {
            "$clientName 提交了课表修改建议"
        } else {
            "$clientName 已更新课表"
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_AI_EVENTS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(summary))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(nextEventNotifId.incrementAndGet(), notification)
        }
    }
}
