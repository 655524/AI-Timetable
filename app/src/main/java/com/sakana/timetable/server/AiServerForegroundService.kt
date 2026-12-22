package com.sakana.timetable.server

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.sakana.timetable.MainActivity
import com.sakana.timetable.R
import com.sakana.timetable.TimetableApp

class AiServerForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as TimetableApp
        when (intent?.action) {
            ACTION_STOP -> {
                app.serverManager.stopInternal()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            else -> {
                val port = intent?.getIntExtra(EXTRA_PORT, 8765) ?: 8765
                AiNotificationHelper.ensureChannels(this)
                val started = app.serverManager.startInternal(port)
                if (!started) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                val notification = buildNotification(port, app.serverManager.state.value.primaryUrl)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                return START_STICKY
            }
        }
    }

    override fun onDestroy() {
        (application as? TimetableApp)?.serverManager?.stopInternal()
        super.onDestroy()
    }

    private fun buildNotification(port: Int, primaryUrl: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, AiServerForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPi = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, AiNotificationHelper.CHANNEL_SERVER)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("课表 AI 服务运行中 · 端口 $port")
            .setContentText("MCP / REST 已就绪：$primaryUrl/mcp")
            .setContentIntent(openPi)
            .setOngoing(true)
            .addAction(0, "停止服务", stopPi)
            .build()
    }

    companion object {
        const val ACTION_START = "com.sakana.timetable.server.START"
        const val ACTION_STOP = "com.sakana.timetable.server.STOP"
        const val EXTRA_PORT = "extra_port"
        const val NOTIFICATION_ID = 1001
    }
}
