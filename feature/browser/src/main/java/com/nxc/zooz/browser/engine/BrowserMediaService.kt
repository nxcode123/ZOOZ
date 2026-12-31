package com.nxc.zooz.browser.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat

class BrowserMediaService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val siteTitle = intent?.getStringExtra(EXTRA_TITLE) ?: "ZOOZ Browser"
        val siteUrl = intent?.getStringExtra(EXTRA_URL) ?: ""

        startForeground(NOTIFICATION_ID, createNotification(siteTitle, siteUrl))
        return START_STICKY
    }

    private fun createNotification(title: String, url: String): Notification {
        val channelId = "zooz_browser_media_channel"
        val notificationManager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            channelId,
            "Pemutaran Media Latar Belakang",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Menjaga audio browser tetap berjalan di latar belakang"
        }
        notificationManager?.createNotificationChannel(channel)

        val openBrowserIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            action = Intent.ACTION_RUN
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_browser", true)
        }
        val pendingOpenIntent = PendingIntent.getActivity(
            this,
            0,
            openBrowserIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, BrowserMediaService::class.java).apply {
            action = ACTION_STOP
        }
        val pendingStopIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("Memutar Media: $title")
            .setContentText(url)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentIntent(pendingOpenIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Hentikan", pendingStopIntent)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        const val ACTION_START = "com.nxc.zooz.browser.action.START_MEDIA_SERVICE"
        const val ACTION_STOP = "com.nxc.zooz.browser.action.STOP_MEDIA_SERVICE"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_URL = "extra_url"
        const val NOTIFICATION_ID = 2025

        fun startService(context: Context, title: String, url: String) {
            val intent = Intent(context, BrowserMediaService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_URL, url)
            }
            context.startForegroundService(intent)
        }

        fun stopService(context: Context) {
            val intent = Intent(context, BrowserMediaService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
