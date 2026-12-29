package com.nxc.zooz.browser.engine

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.JavascriptInterface
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import android.webkit.WebView
import android.widget.Toast
import com.nxc.zooz.browser.model.PendingDownload
import com.nxc.zooz.browser.storage.BrowserDownloadStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder

class ZoozBlobDownloadBridge(
    context: Context
) {
    private val context: Context = context.applicationContext

    @JavascriptInterface
    fun processDataUrl(
        dataUrl: String,
        mimeType: String?,
        filename: String?,
        downloadId: String?,
        targetDirPath: String?
    ) {
        if (!targetDirPath.isNullOrEmpty() && !downloadId.isNullOrEmpty()) {
            val targetDir = File(targetDirPath)
            val name = filename?.takeIf { it.isNotBlank() } ?: "download_${System.currentTimeMillis()}"
            val safeName = BrowserDownloadHandler.cleanFilename(name)
            val outputFile = File(targetDir, safeName)
            if (!outputFile.canonicalPath.startsWith(targetDir.canonicalPath + File.separator)) return
            CoroutineScope(Dispatchers.IO).launch {
                BrowserDownloadHandler.saveDataUriToContainer(
                    dataUri = dataUrl,
                    outputFile = outputFile,
                    downloadId = downloadId
                )
            }
        } else {
            BrowserDownloadHandler.saveDataUri(context, dataUrl, mimeType, filename, downloadId)
        }
    }
}

class BrowserDownloadHandler(
    private val context: Context,
    private val onPendingDownload: (PendingDownload) -> Unit,
    private val webViewProvider: () -> WebView? = { null }
) : DownloadListener {

    override fun onDownloadStart(
        url: String?,
        userAgent: String?,
        contentDisposition: String?,
        mimetype: String?,
        contentLength: Long
    ) {
        if (url == null) return
        val filename = resolveFileName(url, contentDisposition, mimetype)

        var resolvedMimeType = mimetype
        if (resolvedMimeType.isNullOrBlank() || resolvedMimeType.equals("application/octet-stream", ignoreCase = true)) {
            val ext = filename.substringAfterLast('.', "").lowercase()
            if (ext.isNotBlank()) {
                val mappedMime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                if (!mappedMime.isNullOrBlank()) {
                    resolvedMimeType = mappedMime
                }
            }
        }

        val pending = PendingDownload(
            url = url,
            userAgent = userAgent,
            contentDisposition = contentDisposition,
            mimeType = resolvedMimeType,
            contentLength = contentLength,
            fileName = filename
        )
        onPendingDownload(pending)
    }

    companion object {
        data class FileMeta(val extension: String, val mimeType: String)

        fun parseContentDisposition(contentDisposition: String?): String? {
            if (contentDisposition.isNullOrBlank()) return null
            try {
                // 1. Prioritize RFC 5987 format (filename*=UTF-8''...)
                val utf8Matcher = Regex("""filename\*=([^;]+)""", RegexOption.IGNORE_CASE).find(contentDisposition)
                if (utf8Matcher != null) {
                    var rawValue = utf8Matcher.groupValues[1].trim()
                    if (rawValue.contains("''")) {
                        rawValue = rawValue.substringAfter("''")
                    } else if (rawValue.contains("'")) {
                        val parts = rawValue.split("'")
                        if (parts.size >= 3) {
                            rawValue = parts[2]
                        }
                    }
                    val decoded = Uri.decode(rawValue) ?: URLDecoder.decode(rawValue, "UTF-8")
                    if (!decoded.isBlank()) {
                        return cleanFilename(decoded)
                    }
                }

                // 2. Get filename="..." or filename=...
                val filenameMatcher = Regex("""filename\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s;]+))""", RegexOption.IGNORE_CASE).find(contentDisposition)
                if (filenameMatcher != null) {
                    val group = filenameMatcher.groups[1]?.value
                        ?: filenameMatcher.groups[2]?.value
                        ?: filenameMatcher.groups[3]?.value
                    if (!group.isNullOrBlank()) {
                        val decoded = Uri.decode(group) ?: group
                        return cleanFilename(decoded)
                    }
                }
            } catch (_: Exception) {
                // Ignore parsing errors
            }
            return null
        }

        fun cleanFilename(filename: String): String {
            val base = File(filename).name
            return base.replace(Regex("""[/\\?%*:|"<>]+"""), "_").trim()
        }

        fun resolveFileName(url: String, contentDisposition: String?, mimetype: String?): String {
            val parsedFileName = parseContentDisposition(contentDisposition)
            val guessedFileName = URLUtil.guessFileName(url, contentDisposition, mimetype)

            if (!parsedFileName.isNullOrBlank()) {
                val ext = parsedFileName.substringAfterLast('.', "")
                val hasValidExt = ext.isNotBlank() && ext.length >= 2 && !ext.equals("bin", ignoreCase = true)
                if (hasValidExt) {
                    // Do not overwrite with .bin even if mimetype is application/octet-stream
                    return parsedFileName
                } else if (!guessedFileName.endsWith(".bin", ignoreCase = true)) {
                    return guessedFileName
                } else {
                    return parsedFileName
                }
            }
            return guessedFileName
        }

        fun detectFileMetaFromBytes(bytes: ByteArray): FileMeta? {
            if (bytes.size < 4) return null

            // %PDF -> pdf
            if (bytes[0] == 0x25.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x44.toByte() && bytes[3] == 0x46.toByte()) {
                return FileMeta("pdf", "application/pdf")
            }

            // PK\x03\x04 -> zip
            if (bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() && bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()) {
                return FileMeta("zip", "application/zip")
            }

            // \x1f\x8b -> tar.gz
            if (bytes[0] == 0x1F.toByte() && bytes[1] == 0x8B.toByte()) {
                return FileMeta("tar.gz", "application/gzip")
            }

            // offset 4 'ftyp' -> mp4
            if (bytes.size >= 8 &&
                bytes[4] == 0x66.toByte() && bytes[5] == 0x74.toByte() && bytes[6] == 0x79.toByte() && bytes[7] == 0x70.toByte()) {
                return FileMeta("mp4", "video/mp4")
            }

            // ID3 -> mp3
            if (bytes[0] == 0x49.toByte() && bytes[1] == 0x44.toByte() && bytes[2] == 0x33.toByte()) {
                return FileMeta("mp3", "audio/mpeg")
            }

            // 0xFF 0xFB (MP3 frame sync)
            if (bytes[0] == 0xFF.toByte() && (bytes[1].toInt() and 0xE0 == 0xE0)) {
                val b1 = bytes[1].toInt() and 0xFF
                if (b1 == 0xFB || b1 == 0xF3 || b1 == 0xF2) {
                    return FileMeta("mp3", "audio/mpeg")
                }
            }

            return null
        }

        fun downloadToContainer(
            context: Context,
            url: String,
            fileName: String,
            userAgent: String?,
            targetDir: File,
            downloadId: String
        ) {
            if (url.startsWith("http://") || url.startsWith("https://")) {
                BrowserDownloadService.startDownload(
                    context = context,
                    downloadId = downloadId,
                    url = url,
                    fileName = fileName,
                    userAgent = userAgent,
                    targetDir = targetDir
                )
            } else {
                CoroutineScope(Dispatchers.IO).launch {
                    runCatching {
                        if (!targetDir.exists()) {
                            targetDir.mkdirs()
                        }
                        val outputFile = File(targetDir, fileName)
                        if (url.startsWith("data:")) {
                            saveDataUriToContainer(url, outputFile, downloadId)
                        } else {
                            error("Skema unduhan tidak didukung: $url")
                        }
                    }.onSuccess { finalFile ->
                        BrowserDownloadStore.markCompleted(downloadId, finalFile.absolutePath)
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, "Berhasil mengunduh ${finalFile.name} ke container", Toast.LENGTH_SHORT).show()
                        }
                    }.onFailure { ex ->
                        BrowserDownloadStore.markFailed(downloadId, ex.message ?: "Gagal mengunduh")
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, "Gagal mengunduh ke container: ${ex.message}", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }

        private fun downloadHttpToContainer(
            context: Context,
            urlString: String,
            userAgent: String?,
            outputFile: File,
            downloadId: String
        ): File {
            var currentUrl = urlString
            val ua = userAgent.takeIf { !it.isNullOrBlank() } ?: ZoozWebViewFactory.getMobileUserAgent(context)

            var connection: java.net.HttpURLConnection? = null
            var redirects = 0

            try {
                while (true) {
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
                    val cookie = CookieManager.getInstance().getCookie(currentUrl)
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

                val activeConnection = connection
                val contentLength = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    activeConnection.contentLengthLong
                } else {
                    activeConnection.contentLength.toLong()
                }
                val totalBytes = if (contentLength > 0) contentLength else -1L

                var lastUpdateTime = 0L
                var lastUpdatedBytes = 0L

                fun maybeUpdateProgress(downloaded: Long, isDone: Boolean = false) {
                    val now = System.currentTimeMillis()
                    val timePassed = (now - lastUpdateTime) >= 200
                    val progressPassed = if (totalBytes > 0) {
                        (downloaded * 100 / totalBytes) - (lastUpdatedBytes * 100 / totalBytes) >= 1
                    } else {
                        false
                    }
                    if (isDone || timePassed || progressPassed) {
                        BrowserDownloadStore.updateProgress(downloadId, downloaded, totalBytes)
                        lastUpdateTime = now
                        lastUpdatedBytes = downloaded
                    }
                }

                maybeUpdateProgress(0L, isDone = false)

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

                    val detectedMeta = detectFileMetaFromBytes(actualHeaderBytes)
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
                        maybeUpdateProgress(totalDownloaded, isDone = false)

                        val buffer = ByteArray(32 * 1024)
                        var bytesRead: Int
                        while (input.read(buffer).also { bytesRead = it } != -1) {
                            output.write(buffer, 0, bytesRead)
                            totalDownloaded += bytesRead
                            maybeUpdateProgress(totalDownloaded, isDone = false)
                        }
                        maybeUpdateProgress(totalDownloaded, isDone = true)
                    }
                }
                return targetFile
            } finally {
                connection?.disconnect()
            }
        }

        fun saveDataUriToContainer(
            dataUri: String,
            outputFile: File,
            downloadId: String
        ): File {
            val commaIndex = dataUri.indexOf(',')
            if (commaIndex == -1) error("Format data URI tidak valid")

            val header = dataUri.substring(0, commaIndex)
            val dataString = dataUri.substring(commaIndex + 1)
            val isBase64 = header.contains(";base64")

            val bytes = if (isBase64) {
                Base64.decode(dataString, Base64.DEFAULT)
            } else {
                Uri.decode(dataString).toByteArray(Charsets.UTF_8)
            }

            var finalOutputFile = outputFile
            if (finalOutputFile.name.endsWith(".bin", ignoreCase = true) || !finalOutputFile.name.contains('.')) {
                val detected = detectFileMetaFromBytes(bytes)
                if (detected != null) {
                    val baseName = finalOutputFile.name.substringBeforeLast('.')
                    val newName = if (baseName.isNotBlank() && !finalOutputFile.name.contains('.')) {
                        "${finalOutputFile.name}.${detected.extension}"
                    } else if (baseName.isNotBlank()) {
                        "$baseName.${detected.extension}"
                    } else {
                        "download_${System.currentTimeMillis()}.${detected.extension}"
                    }
                    val parent = finalOutputFile.parentFile
                    if (parent != null) {
                        finalOutputFile = File(parent, newName)
                    }
                }
            }

            val totalBytes = bytes.size.toLong()
            var lastUpdateTime = 0L
            var lastUpdatedBytes = 0L

            fun maybeUpdateProgress(downloaded: Long, isDone: Boolean = false) {
                val now = System.currentTimeMillis()
                val timePassed = (now - lastUpdateTime) >= 200
                val progressPassed = if (totalBytes > 0) {
                    (downloaded * 100 / totalBytes) - (lastUpdatedBytes * 100 / totalBytes) >= 1
                } else {
                    false
                }
                if (isDone || timePassed || progressPassed) {
                    BrowserDownloadStore.updateProgress(downloadId, downloaded, totalBytes)
                    lastUpdateTime = now
                    lastUpdatedBytes = downloaded
                }
            }

            maybeUpdateProgress(0L, isDone = false)

            if (finalOutputFile.parentFile?.exists() == false) {
                finalOutputFile.parentFile?.mkdirs()
            }

            FileOutputStream(finalOutputFile).use { out ->
                var offset = 0
                var bytesWritten = 0L
                val chunkSize = 32 * 1024
                while (offset < bytes.size) {
                    val length = minOf(chunkSize, bytes.size - offset)
                    out.write(bytes, offset, length)
                    offset += length
                    bytesWritten += length
                    maybeUpdateProgress(bytesWritten, isDone = false)
                }
                maybeUpdateProgress(bytesWritten, isDone = true)
            }
            BrowserDownloadStore.markCompleted(downloadId, finalOutputFile.absolutePath)
            return finalOutputFile
        }

        fun downloadViaManager(
            context: Context,
            pendingDownload: PendingDownload
        ) {
            runCatching {
                var mimeType = pendingDownload.mimeType
                val fileName = pendingDownload.fileName
                if (mimeType.isNullOrBlank() || mimeType.equals("application/octet-stream", ignoreCase = true)) {
                    val ext = fileName.substringAfterLast('.', "").lowercase()
                    if (ext.isNotBlank()) {
                        val guessed = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                        if (!guessed.isNullOrBlank()) {
                            mimeType = guessed
                        }
                    }
                }

                val request = DownloadManager.Request(Uri.parse(pendingDownload.url)).apply {
                    setMimeType(mimeType)
                    setTitle(fileName)
                    setDescription("Mengunduh $fileName")
                    setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                    } else {
                        setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
                    }
                }
                val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                dm.enqueue(request)
                BrowserDownloadStore.markCompleted(pendingDownload.id, "Downloads/$fileName")
                Toast.makeText(context, "Mengunduh file ke penyimpanan HP...", Toast.LENGTH_SHORT).show()
            }.onFailure { ex ->
                BrowserDownloadStore.markFailed(pendingDownload.id, ex.message ?: "Gagal mengunduh file")
                Toast.makeText(context, "Gagal mengunduh file: ${ex.message}", Toast.LENGTH_SHORT).show()
            }
        }

        fun saveDataUri(
            context: Context,
            dataUri: String,
            suggestedMimeType: String? = null,
            suggestedFilename: String? = null,
            downloadId: String? = null
        ) {
            CoroutineScope(Dispatchers.IO).launch {
                runCatching {
                    val commaIndex = dataUri.indexOf(',')
                    if (commaIndex == -1) error("Format data URI tidak valid")

                    val header = dataUri.substring(0, commaIndex)
                    val dataString = dataUri.substring(commaIndex + 1)

                    var mimeType = suggestedMimeType?.takeIf { !it.isNullOrBlank() && !it.equals("application/octet-stream", ignoreCase = true) }
                        ?: header.substringAfter("data:").substringBefore(";").takeIf { !it.isNullOrBlank() }
                        ?: "application/octet-stream"

                    val isBase64 = header.contains(";base64")
                    val bytes = if (isBase64) {
                        Base64.decode(dataString, Base64.DEFAULT)
                    } else {
                        Uri.decode(dataString).toByteArray(Charsets.UTF_8)
                    }

                    var ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
                    if (ext.isNullOrBlank() || mimeType.equals("application/octet-stream", ignoreCase = true)) {
                        val detected = detectFileMetaFromBytes(bytes)
                        if (detected != null) {
                            ext = detected.extension
                            mimeType = detected.mimeType
                        }
                    }
                    if (ext.isNullOrBlank()) ext = "bin"

                    val filename = suggestedFilename?.takeIf { it.isNotBlank() && !it.endsWith(".bin") }
                        ?: "download_${System.currentTimeMillis()}.$ext"

                    downloadId?.let { id ->
                        BrowserDownloadStore.updateProgress(id, 0L, bytes.size.toLong())
                    }

                    saveBytesToDownloads(context, filename, mimeType, bytes)

                    downloadId?.let { id ->
                        BrowserDownloadStore.markCompleted(id, "Downloads/$filename")
                    }

                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Berhasil mengunduh $filename", Toast.LENGTH_SHORT).show()
                    }
                }.onFailure { ex ->
                    downloadId?.let { id ->
                        BrowserDownloadStore.markFailed(id, ex.message ?: "Gagal mengunduh file")
                    }
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Gagal mengunduh file: ${ex.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        fun triggerBlobFetch(
            webView: WebView?,
            blobUrl: String,
            mimeType: String?,
            filename: String,
            downloadId: String,
            targetDirPath: String?
        ) {
            val quotedBlobUrl = org.json.JSONObject.quote(blobUrl)
            val quotedMimeType = if (!mimeType.isNullOrBlank()) org.json.JSONObject.quote(mimeType) else "null"
            val quotedFilename = org.json.JSONObject.quote(filename)
            val quotedDownloadId = org.json.JSONObject.quote(downloadId)
            val quotedTargetDir = if (!targetDirPath.isNullOrBlank()) org.json.JSONObject.quote(targetDirPath) else "null"

            val js = """
                (function() {
                    fetch($quotedBlobUrl)
                        .then(r => r.blob())
                        .then(blob => {
                            var reader = new FileReader();
                            reader.onloadend = function() {
                                if (window.ZoozBlobBridge) {
                                    window.ZoozBlobBridge.processDataUrl(
                                        reader.result,
                                        blob.type || $quotedMimeType,
                                        $quotedFilename,
                                        $quotedDownloadId,
                                        $quotedTargetDir
                                    );
                                }
                            };
                            reader.readAsDataURL(blob);
                        })
                        .catch(function(err) {
                            console.error('Blob fetch failed:', err);
                        });
                })();
            """.trimIndent()
            webView?.evaluateJavascript(js, null)
        }

        private fun saveBytesToDownloads(context: Context, filename: String, mimeType: String, bytes: ByteArray) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, filename)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("Gagal membuat file baru di Downloads")

                resolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } else {
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, filename)
                FileOutputStream(file).use { out ->
                    out.write(bytes)
                }
            }
        }
    }
}
