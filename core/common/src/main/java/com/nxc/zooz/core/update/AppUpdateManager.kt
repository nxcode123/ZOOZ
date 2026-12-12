package com.nxc.zooz.core.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

const val GITHUB_REPO_URL = "https://github.com/nxcode123/ZOOZ"

data class AppUpdateInfo(
    val remoteVersion: String,
    val changelog: String,
    val htmlUrl: String,
    val downloadUrl: String,
    val fileName: String,
    val fileSize: Long
)

sealed interface AppUpdateResult {
    data class UpdateAvailable(
        val updateInfo: AppUpdateInfo,
        val currentVersion: String
    ) : AppUpdateResult

    data class NoUpdateAvailable(
        val currentVersion: String
    ) : AppUpdateResult

    data class Error(
        val exception: Throwable
    ) : AppUpdateResult

    object NotConfigured : AppUpdateResult
}

object AppUpdateManager {

    private const val PREFS_NAME = "zooz_update_prefs"
    private const val KEY_SKIPPED_VERSION = "skipped_version"

    fun getCurrentVersion(context: Context): String {
        return try {
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            packageInfo.versionName ?: "0.0.0"
        } catch (e: Exception) {
            "0.0.0"
        }
    }

    fun isNewerVersion(currentVersion: String, remoteVersion: String): Boolean {
        val currentClean = currentVersion.trimStart('v', 'V').substringBefore('-')
        val remoteClean = remoteVersion.trimStart('v', 'V').substringBefore('-')

        val currentParts = currentClean.split('.').mapNotNull { it.toIntOrNull() }
        val remoteParts = remoteClean.split('.').mapNotNull { it.toIntOrNull() }

        val maxLen = maxOf(currentParts.size, remoteParts.size)
        for (i in 0 until maxLen) {
            val c = currentParts.getOrElse(i) { 0 }
            val r = remoteParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    fun saveSkippedVersion(context: Context, version: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SKIPPED_VERSION, version)
            .apply()
    }

    fun getSkippedVersion(context: Context): String? {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SKIPPED_VERSION, null)
    }

    fun parseGitHubRepoUrl(url: String = GITHUB_REPO_URL): Pair<String, String>? {
        var cleaned = url.trim()
        if (cleaned.startsWith("https://github.com/", ignoreCase = true)) {
            cleaned = cleaned.substring("https://github.com/".length)
        } else if (cleaned.startsWith("http://github.com/", ignoreCase = true)) {
            cleaned = cleaned.substring("http://github.com/".length)
        } else if (cleaned.startsWith("github.com/", ignoreCase = true)) {
            cleaned = cleaned.substring("github.com/".length)
        }

        cleaned = cleaned.trimEnd('/').removeSuffix(".git").trimEnd('/')

        val parts = cleaned.split('/').filter { it.isNotBlank() }
        if (parts.size < 2) return null

        val owner = parts[parts.size - 2]
        val repo = parts[parts.size - 1]

        if (owner.equals("OWNER_GITHUB", ignoreCase = true) ||
            repo.equals("REPO_GITHUB", ignoreCase = true) ||
            owner.isBlank() ||
            repo.isBlank()
        ) {
            return null
        }

        return Pair(owner, repo)
    }

    fun getLatestReleaseApiUrl(url: String = GITHUB_REPO_URL): String? {
        val (owner, repo) = parseGitHubRepoUrl(url) ?: return null
        return "https://api.github.com/repos/$owner/$repo/releases/latest"
    }

    suspend fun checkUpdate(
        context: Context,
        isManualCheck: Boolean = false,
        repoUrl: String = GITHUB_REPO_URL
    ): AppUpdateResult = withContext(Dispatchers.IO) {
        val apiUrl = getLatestReleaseApiUrl(repoUrl)
            ?: return@withContext AppUpdateResult.NotConfigured

        try {
            val url = URL(apiUrl)
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "ZOOZ-App")
            connection.connectTimeout = 10000
            connection.readTimeout = 10000

            val responseCode = connection.responseCode
            if (responseCode != HttpURLConnection.HTTP_OK) {
                return@withContext AppUpdateResult.Error(IOException("HTTP error code $responseCode"))
            }

            val responseText = connection.inputStream.bufferedReader().use { it.readText() }
            connection.disconnect()

            val json = JSONObject(responseText)
            val rawTagName = json.optString("tag_name", "")
            val remoteVersion = rawTagName.trimStart('v', 'V')
            val body = json.optString("body", "")
            val htmlUrl = json.optString("html_url", "")

            val assetsArray = json.optJSONArray("assets")
            var downloadUrl = ""
            var fileName = ""
            var fileSize = 0L

            if (assetsArray != null) {
                for (i in 0 until assetsArray.length()) {
                    val asset = assetsArray.getJSONObject(i)
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        downloadUrl = asset.optString("browser_download_url", "")
                        fileName = name
                        fileSize = asset.optLong("size", 0L)
                        break
                    }
                }
            }

            if (downloadUrl.isBlank()) {
                return@withContext AppUpdateResult.Error(IllegalStateException("No APK asset found in release."))
            }

            val currentVersion = getCurrentVersion(context)

            if (!isManualCheck) {
                val skipped = getSkippedVersion(context)
                if (skipped != null && skipped.equals(remoteVersion, ignoreCase = true)) {
                    return@withContext AppUpdateResult.NoUpdateAvailable(currentVersion)
                }
            }

            if (isNewerVersion(currentVersion, remoteVersion)) {
                val updateInfo = AppUpdateInfo(
                    remoteVersion = remoteVersion,
                    changelog = body.ifBlank { "Tidak ada catatan perubahan." },
                    htmlUrl = htmlUrl,
                    downloadUrl = downloadUrl,
                    fileName = fileName,
                    fileSize = fileSize
                )
                AppUpdateResult.UpdateAvailable(
                    updateInfo = updateInfo,
                    currentVersion = currentVersion
                )
            } else {
                AppUpdateResult.NoUpdateAvailable(currentVersion)
            }
        } catch (e: Exception) {
            AppUpdateResult.Error(e)
        }
    }

    suspend fun downloadApk(
        context: Context,
        url: String,
        onProgress: (Int) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates")
        if (!updatesDir.exists()) {
            updatesDir.mkdirs()
        }
        val apkFile = File(updatesDir, "zooz-update.apk")
        if (apkFile.exists()) {
            apkFile.delete()
        }

        val downloadUrl = URL(url)
        val connection = downloadUrl.openConnection() as HttpURLConnection
        connection.connectTimeout = 15000
        connection.readTimeout = 15000
        connection.setRequestProperty("User-Agent", "ZOOZ-App")
        connection.connect()

        val contentLength = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            connection.contentLengthLong
        } else {
            connection.contentLength.toLong()
        }

        connection.inputStream.use { input ->
            FileOutputStream(apkFile).use { output ->
                val buffer = ByteArray(8192)
                var bytesRead: Int
                var totalRead = 0L
                var lastProgress = -1

                while (input.read(buffer).also { bytesRead = it } != -1) {
                    output.write(buffer, 0, bytesRead)
                    totalRead += bytesRead
                    if (contentLength > 0) {
                        val progress = ((totalRead * 100) / contentLength).toInt().coerceIn(0, 100)
                        if (progress != lastProgress) {
                            lastProgress = progress
                            onProgress(progress)
                        }
                    }
                }
                output.flush()
            }
        }
        connection.disconnect()
        onProgress(100)
        apkFile
    }

    fun installApk(context: Context, apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(settingsIntent)
            return
        }

        val apkUri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )

        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
    }
}
