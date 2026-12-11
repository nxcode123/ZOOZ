package com.nxc.zooz.terminal.data.session

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.nxc.zooz.data.nativebridge.NativeEvents
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ZoozSessionService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        acquireWakeLock()
        NativeEvents.onDiagnosticLog("INFO", "Service", "ZoozSessionService created (WakeLock acquired)")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return when (intent?.action) {
            ACTION_STOP -> {
                NativeEvents.onDiagnosticLog("INFO", "Service", "ZoozSessionService stop requested")
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                START_NOT_STICKY
            }
            ACTION_UPDATE -> {
                val count = intent.getIntExtra(EXTRA_ACTIVE_SESSIONS, 1).coerceAtLeast(1)
                updateNotification(count)
                START_STICKY
            }
            else -> {
                NativeEvents.onDiagnosticLog("INFO", "Service", "ZoozSessionService started foreground notification")
                val notification = buildNotification(activeSessions = 1)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                        } else 0
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                START_STICKY
            }
        }
    }

    override fun onDestroy() {
        releaseWakeLock()
        NativeEvents.onDiagnosticLog("INFO", "Service", "ZoozSessionService destroyed")
        super.onDestroy()
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireWakeLock() {
        if (wakeLock == null) {
            val pm = getSystemService(POWER_SERVICE) as? PowerManager
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ZOOZ:SessionWakeLock")?.apply {
                acquire()
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
        wakeLock = null
    }

    private fun buildNotification(activeSessions: Int): Notification {
        val stopIntent = Intent(this, ZoozSessionService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            101,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = "ZOOZ Terminal Service"
        val text = "Aktif ($activeSessions sesi) • Mencegah Linux dibunuh oleh sistem"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Hentikan", stopPendingIntent)
            .build()
    }

    @SuppressLint("MissingPermission")
    private fun updateNotification(activeSessions: Int) {
        serviceScope.launch {
            val notification = buildNotification(activeSessions)
            runCatching {
                NotificationManagerCompat.from(this@ZoozSessionService).notify(NOTIFICATION_ID, notification)
            }
        }
    }

    companion object {
        const val CHANNEL_ID = "zooz_session_channel"
        const val NOTIFICATION_ID = 2001
        const val ACTION_START = "com.nxc.zooz.action.START_SESSION_SERVICE"
        const val ACTION_STOP = "com.nxc.zooz.action.STOP_SESSION_SERVICE"
        const val ACTION_UPDATE = "com.nxc.zooz.action.UPDATE_SESSION_SERVICE"
        const val EXTRA_ACTIVE_SESSIONS = "extra_active_sessions"
    }
}
