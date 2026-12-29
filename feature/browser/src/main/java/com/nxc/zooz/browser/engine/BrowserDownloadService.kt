package com.nxc.zooz.browser.engine

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.nxc.zooz.browser.storage.BrowserDownloadStore
import kotlinx.coroutines.*
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class BrowserDownloadService : Service() {

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(serviceJob + Dispatchers.IO)

    private val activeTasks = ConcurrentHashMap<String, DownloadTask>()

    private data class DownloadTask(
        val downloadId: String,
        val fileName: String,
        val outputFile: File,
        val job: Job
    )

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_DOWNLOAD -> {
                val downloadId = intent.getStringExtra(EXTRA_DOWNLOAD_ID) ?: return START_NOT_STICKY
                val url = intent.getStringExtra(EXTRA_URL) ?: return START_NOT_STICKY
                val fileName = intent.getStringExtra(EXTRA_FILENAME) ?: "download"
                val userAgent = intent.getStringExtra(EXTRA_USER_AGENT)
                val targetDirPath = intent.getStringExtra(EXTRA_TARGET_DIR) ?: return START_NOT_STICKY

                startForegroundServiceNotification(downloadId, fileName, 0, 0, true)

                val targetDir = File(targetDirPath)
                if (!targetDir.exists()) targetDir.mkdirs()
                val outputFile = File(targetDir, fileName)

                val job = serviceScope.launch {
                    runDownload(downloadId, url, fileName, userAgent, outputFile)
                }

                activeTasks[downloadId] = DownloadTask(downloadId, fileName, outputFile, job)
            }
            ACTION_CANCEL_DOWNLOAD -> {
                val downloadId = intent.getStringExtra(EXTRA_DOWNLOAD_ID)
                if (downloadId != null) {
                    cancelDownload(downloadId)
                }
            }
        }

        if (activeTasks.isEmpty()) {
            stopForegroundAndSelf()
        }

        return START_NOT_STICKY
    }

    private fun cancelDownload(downloadId: String) {
        val task = activeTasks.remove(downloadId)
        if (task != null) {
            task.job.cancel()
            runCatching {
                if (task.outputFile.exists()) {
                    task.outputFile.delete()
                }
            }
            BrowserDownloadStore.markFailed(downloadId, "Unduhan dibatalkan oleh pengguna")
        }
        if (activeTasks.isEmpty()) {
            stopForegroundAndSelf()
        } else {
            updateNotificationSummary()
        }
    }

    private suspend fun runDownload(
        downloadId: String,
        urlString: String,
        fileName: String,
        userAgent: String?,
        outputFile: File
    ) {
        var currentUrl = urlString
        val ua = userAgent.takeIf { !it.isNullOrBlank() } ?: ZoozWebViewFactory.getMobileUserAgent(this)
        var connection: java.net.HttpURLConnection? = null
        var redirects = 0

        try {
            while (currentCoroutineContext().isActive) {
                val u = java.net.URL(currentUrl)
                val conn = u.openConnection() as java.net.HttpURLConnection
                connection = conn
                conn.requestMethod = "GET"
                conn.connectTimeout = 15000
                conn.readTimeout = 30000
                conn.instanceFollowRedirects = true

                if (!ua.isNullOrBlank()) {
                    conn.setRequestProperty("User-Agent", ua)
                }
                val cookie = android.webkit.CookieManager.getInstance().getCookie(currentUrl)
                if (!cookie.isNullOrBlank()) {
                    conn.setRequestProperty("Cookie", cookie)
                }

                val status = conn.responseCode
                if (status in 300..399 && redirects < 5) {
                    val location = conn.getHeaderField("Location")
                    if (!location.isNullOrBlank()) {
                        currentUrl = java.net.URL(u, location).toString()
                        redirects++
                        conn.disconnect()
                        connection = null
                        continue
                    }
                }
                if (status !in 200..299) {
                    error("HTTP Error $status: ${conn.responseMessage}")
                }
                break
            }

            val activeConnection = connection ?: error("Gagal menghubungkan")
            val contentLength = activeConnection.contentLengthLong
            val totalBytes = if (contentLength > 0) contentLength else -1L

            var lastNotifyTime = 0L

            fun maybeUpdateNotification(downloaded: Long, total: Long, indeterminate: Boolean) {
                val now = System.currentTimeMillis()
                if (now - lastNotifyTime >= 500) {
                    lastNotifyTime = now
                    updateTaskNotification(downloadId, fileName, downloaded, total, indeterminate)
                }
            }

            var targetFile = outputFile
            activeConnection.inputStream.use { input ->
                val headerBuffer = ByteArray(64)
                var headerReadCount = 0
                while (headerReadCount < headerBuffer.size) {
                    val r = input.read(headerBuffer, headerReadCount, headerBuffer.size - headerReadCount)
                    if (r == -1) break
                    headerReadCount += r
                }
                val actualHeaderBytes = if (headerReadCount < headerBuffer.size) {
                    headerBuffer.copyOf(headerReadCount)
                } else {
                    headerBuffer
                }

                val detectedMeta = BrowserDownloadHandler.detectFileMetaFromBytes(actualHeaderBytes)
                if (detectedMeta != null) {
                    val currentName = targetFile.name
                    if (currentName.endsWith(".bin", ignoreCase = true) || !currentName.contains('.')) {
                        val baseName = currentName.substringBeforeLast('.')
                        val newName = if (baseName.isNotBlank() && !currentName.contains('.')) {
                            "$currentName.${detectedMeta.extension}"
                        } else if (baseName.isNotBlank()) {
                            "$baseName.${detectedMeta.extension}"
                        } else {
                            "download_${System.currentTimeMillis()}.${detectedMeta.extension}"
                        }
                        val parentDir = targetFile.parentFile
                        if (parentDir != null) {
                            targetFile = File(parentDir, newName)
                        }
                    }
                }

                FileOutputStream(targetFile).use { output ->
                    if (actualHeaderBytes.isNotEmpty()) {
                        output.write(actualHeaderBytes)
                    }
                    var totalDownloaded = actualHeaderBytes.size.toLong()
                    BrowserDownloadStore.updateProgress(downloadId, totalDownloaded, totalBytes)
                    maybeUpdateNotification(totalDownloaded, totalBytes, totalBytes <= 0)

                    val buffer = ByteArray(32 * 1024)
                    var bytesRead = 0
                    while (currentCoroutineContext().isActive && input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        totalDownloaded += bytesRead
                        BrowserDownloadStore.updateProgress(downloadId, totalDownloaded, totalBytes)
                        maybeUpdateNotification(totalDownloaded, totalBytes, totalBytes <= 0)
                    }
                }
            }

            if (currentCoroutineContext().isActive) {
                BrowserDownloadStore.markCompleted(downloadId, targetFile.absolutePath)
            } else {
                runCatching { if (targetFile.exists()) targetFile.delete() }
                BrowserDownloadStore.markFailed(downloadId, "Unduhan dibatalkan")
            }
        } catch (_: CancellationException) {
            runCatching { if (outputFile.exists()) outputFile.delete() }
            BrowserDownloadStore.markFailed(downloadId, "Unduhan dibatalkan")
        } catch (e: Throwable) {
            runCatching { if (outputFile.exists()) outputFile.delete() }
            BrowserDownloadStore.markFailed(downloadId, e.message ?: "Gagal mengunduh")
        } finally {
            connection?.disconnect()
            activeTasks.remove(downloadId)
            if (activeTasks.isEmpty()) {
                stopForegroundAndSelf()
            } else {
                updateNotificationSummary()
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Unduhan Browser ZOOZ",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Notifikasi status unduhan di latar belakang"
                setSound(null, null)
                enableVibration(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun startForegroundServiceNotification(
        downloadId: String,
        fileName: String,
        downloaded: Long,
        total: Long,
        indeterminate: Boolean
    ) {
        val notification = buildNotification(downloadId, fileName, downloaded, total, indeterminate)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateTaskNotification(
        downloadId: String,
        fileName: String,
        downloaded: Long,
        total: Long,
        indeterminate: Boolean
    ) {
        val notification = buildNotification(downloadId, fileName, downloaded, total, indeterminate)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, notification)
    }

    private fun updateNotificationSummary() {
        val count = activeTasks.size
        val firstTask = activeTasks.values.firstOrNull() ?: return
        updateTaskNotification(firstTask.downloadId, "${firstTask.fileName} (+$count)", 0, 0, true)
    }

    private fun buildNotification(
        downloadId: String,
        fileName: String,
        downloaded: Long,
        total: Long,
        indeterminate: Boolean
    ): android.app.Notification {
        val cancelIntent = Intent(this, BrowserDownloadService::class.java).apply {
            action = ACTION_CANCEL_DOWNLOAD
            putExtra(EXTRA_DOWNLOAD_ID, downloadId)
        }
        val cancelPendingIntent = PendingIntent.getService(
            this,
            downloadId.hashCode(),
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Mengunduh $fileName")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Batal", cancelPendingIntent)

        if (indeterminate || total <= 0) {
            builder.setProgress(0, 0, true)
            builder.setContentText("${formatBytes(downloaded)} terunduh")
        } else {
            val progress = ((downloaded * 100) / total).toInt()
            builder.setProgress(100, progress, false)
            builder.setContentText("$progress% (${formatBytes(downloaded)} / ${formatBytes(total)})")
        }

        return builder.build()
    }

    private fun stopForegroundAndSelf() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        serviceJob.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "zooz_browser_download_channel"
        const val NOTIFICATION_ID = 1002

        const val ACTION_START_DOWNLOAD = "com.nxc.zooz.browser.action.START_DOWNLOAD"
        const val ACTION_CANCEL_DOWNLOAD = "com.nxc.zooz.browser.action.CANCEL_DOWNLOAD"

        const val EXTRA_DOWNLOAD_ID = "download_id"
        const val EXTRA_URL = "url"
        const val EXTRA_FILENAME = "filename"
        const val EXTRA_USER_AGENT = "user_agent"
        const val EXTRA_TARGET_DIR = "target_dir"

        fun startDownload(
            context: Context,
            downloadId: String,
            url: String,
            fileName: String,
            userAgent: String?,
            targetDir: File
        ) {
            val intent = Intent(context, BrowserDownloadService::class.java).apply {
                action = ACTION_START_DOWNLOAD
                putExtra(EXTRA_DOWNLOAD_ID, downloadId)
                putExtra(EXTRA_URL, url)
                putExtra(EXTRA_FILENAME, fileName)
                putExtra(EXTRA_USER_AGENT, userAgent)
                putExtra(EXTRA_TARGET_DIR, targetDir.absolutePath)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        private fun formatBytes(bytes: Long): String {
            if (bytes <= 0) return "0 B"
            val kb = bytes / 1024.0
            if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
            val mb = kb / 1024.0
            if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
            val gb = mb / 1024.0
            return String.format(Locale.US, "%.1f GB", gb)
        }
    }
}
