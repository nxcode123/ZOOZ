package com.nxc.zooz.core.update

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

const val GITHUB_REPO_URL = "https://github.com/nxcode123/ZOOZProject"

data class AppUpdateInfo(
    val remoteVersion: String,
    val changelog: String,
    val htmlUrl: String,
    val downloadUrl: String = "",
    val fileName: String = "",
    val fileSize: Long = 0L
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
        } catch (_: Exception) {
            "0.0.0"
        }
    }

    fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean {
        val remoteClean = remoteVersion.trim().trimStart('v', 'V')
        val currentClean = currentVersion.trim().trimStart('v', 'V')

        val remoteParts = remoteClean.split('.').map { part ->
            Regex("\\d+").find(part)?.value?.toIntOrNull() ?: 0
        }
        val currentParts = currentClean.split('.').map { part ->
            Regex("\\d+").find(part)?.value?.toIntOrNull() ?: 0
        }

        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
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
            val responseText = try {
                connection.requestMethod = "GET"
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                connection.setRequestProperty("User-Agent", "ZOOZ-App")
                connection.connectTimeout = 10000
                connection.readTimeout = 10000

                val responseCode = connection.responseCode
                if (responseCode != HttpURLConnection.HTTP_OK) {
                    return@withContext AppUpdateResult.Error(IOException("HTTP error code $responseCode"))
                }

                connection.inputStream.bufferedReader().use { it.readText() }
            } finally {
                connection.disconnect()
            }

            val json = JSONObject(responseText)
            val rawTagName = json.optString("tag_name", "")
            val remoteVersion = rawTagName.trimStart('v', 'V')
            val body = json.optString("body", "")
            val htmlUrl = json.optString("html_url", GITHUB_REPO_URL)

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

            val currentVersion = getCurrentVersion(context)

            if (isNewerVersion(remoteVersion = remoteVersion, currentVersion = currentVersion)) {
                val updateInfo = AppUpdateInfo(
                    remoteVersion = remoteVersion,
                    changelog = body.ifBlank { "Tidak ada catatan perubahan." },
                    htmlUrl = htmlUrl.ifBlank { GITHUB_REPO_URL },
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
}

