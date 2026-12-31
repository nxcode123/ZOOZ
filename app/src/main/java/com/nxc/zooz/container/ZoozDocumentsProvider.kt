package com.nxc.zooz.container

import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import android.webkit.MimeTypeMap
import com.nxc.zooz.R
import org.json.JSONArray
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

class ZoozDocumentsProvider : DocumentsProvider() {

    private data class ContainerRoot(
        val id: String,
        val name: String,
        val rootfsDir: File
    )

    override fun onCreate(): Boolean = true

    override fun queryRoots(projection: Array<out String>?): Cursor {
        val result = MatrixCursor(projection ?: DEFAULT_ROOT_PROJECTION)
        val ctx = context ?: return result
        val containers = loadContainerRoots(ctx)

        for (container in containers) {
            if (!container.rootfsDir.exists() || !container.rootfsDir.isDirectory) continue

            val freeBytes = runCatching {
                StatFs(container.rootfsDir.absolutePath).availableBytes
            }.getOrDefault(0L)

            result.newRow().apply {
                add(Root.COLUMN_ROOT_ID, container.id)
                add(Root.COLUMN_DOCUMENT_ID, "${container.id}$DOC_SEP")
                add(Root.COLUMN_TITLE, "ZOOZ • ${container.name}")
                add(Root.COLUMN_SUMMARY, container.rootfsDir.absolutePath)
                add(
                    Root.COLUMN_FLAGS,
                    Root.FLAG_LOCAL_ONLY or
                        Root.FLAG_SUPPORTS_CREATE or
                        Root.FLAG_SUPPORTS_IS_CHILD
                )
                add(Root.COLUMN_ICON, R.mipmap.ic_launcher)
                add(Root.COLUMN_AVAILABLE_BYTES, freeBytes)
            }
        }
        return result
    }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
        val result = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
        val file = resolveFile(documentId)
        includeFile(result, documentId, file)
        return result
    }

    override fun queryChildDocuments(
        parentDocumentId: String,
        projection: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val result = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
        val parentFile = runCatching { resolveFile(parentDocumentId) }.getOrNull() ?: return result
        if (!parentFile.isDirectory) return result

        val children = runCatching {
            parentFile.listFiles()
                ?.filter { file ->
                    val path = file.toPath()
                    val isSymlink = java.nio.file.Files.isSymbolicLink(path)
                    if (isSymlink) {
                        runCatching { file.canonicalFile.exists() }.getOrDefault(false)
                    } else {
                        file.exists() && !file.absolutePath.contains("/proc/") && !file.absolutePath.contains("/sys/")
                    }
                }
                ?.sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))
                .orEmpty()
        }.getOrDefault(emptyList())

        val (containerId, relPath) = splitDocumentId(parentDocumentId)
        for (child in children) {
            val childRel = if (relPath.isEmpty()) child.name else "$relPath/${child.name}"
            runCatching {
                includeFile(result, "$containerId$DOC_SEP$childRel", child)
            }
        }
        return result
    }

    override fun openDocument(
        documentId: String,
        mode: String,
        signal: CancellationSignal?
    ): ParcelFileDescriptor {
        val file = resolveFile(documentId)
        if (!file.isFile && !java.nio.file.Files.isSymbolicLink(file.toPath())) {
            throw FileNotFoundException("Bukan file reguler atau dapat dibuka: $documentId")
        }
        val accessMode = ParcelFileDescriptor.parseMode(mode)
        return ParcelFileDescriptor.open(file, accessMode)
    }

    override fun createDocument(
        parentDocumentId: String,
        mimeType: String,
        displayName: String
    ): String {
        val parent = resolveFile(parentDocumentId)
        if (!parent.isDirectory) {
            throw FileNotFoundException("Parent bukan direktori: $parentDocumentId")
        }

        val safeName = displayName.replace("/", "_").replace("\\", "_").replace("..", "_")
        var newFile = File(parent, safeName)
        var index = 1
        while (newFile.exists()) {
            newFile = File(parent, "${safeName}_$index")
            index++
        }

        val (containerId, _) = splitDocumentId(parentDocumentId)
        val ctx = context ?: throw FileNotFoundException("Context tidak tersedia")
        val container = loadContainerRoots(ctx).firstOrNull { it.id == containerId }
            ?: throw FileNotFoundException("Kontainer tidak ditemukan: $containerId")
        val rootfsCanonical = container.rootfsDir.canonicalFile
        val newFileCanonical = runCatching { newFile.canonicalFile }.getOrElse { newFile }
        if (!newFileCanonical.absolutePath.startsWith(rootfsCanonical.absolutePath + File.separator)) {
            throw SecurityException("Akses path traversal diblokir pada pembuatan file")
        }

        val created = if (mimeType == Document.MIME_TYPE_DIR) {
            newFile.mkdirs()
        } else {
            runCatching { newFile.createNewFile() }.getOrDefault(false)
        }

        if (!created) {
            throw FileNotFoundException("Gagal membuat dokumen: ${newFile.absolutePath}")
        }

        val (_, parentRel) = splitDocumentId(parentDocumentId)
        val childRel = if (parentRel.isEmpty()) newFile.name else "$parentRel/${newFile.name}"
        return "$containerId$DOC_SEP$childRel"
    }

    override fun deleteDocument(documentId: String) {
        val (containerId, relPath) = splitDocumentId(documentId)
        if (relPath.isEmpty()) {
            throw IllegalArgumentException("Tidak boleh menghapus root kontainer $containerId")
        }
        val file = resolveFile(documentId)
        val deleted = if (file.isDirectory) file.deleteRecursively() else file.delete()
        if (!deleted) {
            throw FileNotFoundException("Gagal menghapus: $documentId")
        }
    }

    override fun renameDocument(documentId: String, displayName: String): String {
        val (containerId, relPath) = splitDocumentId(documentId)
        if (relPath.isEmpty()) {
            throw IllegalArgumentException("Tidak boleh mengubah nama root kontainer")
        }
        val source = resolveFile(documentId)
        val parent = source.parentFile ?: throw FileNotFoundException("Parent tidak ditemukan")
        val safeName = displayName.replace("/", "_").replace("\\", "_").replace("..", "_")
        val dest = File(parent, safeName)

        val ctx = context ?: throw FileNotFoundException("Context tidak tersedia")
        val container = loadContainerRoots(ctx).firstOrNull { it.id == containerId }
            ?: throw FileNotFoundException("Kontainer tidak ditemukan: $containerId")
        val rootfsCanonical = container.rootfsDir.canonicalFile
        val destCanonical = runCatching { dest.canonicalFile }.getOrElse { dest }
        if (!destCanonical.absolutePath.startsWith(rootfsCanonical.absolutePath + File.separator)) {
            throw SecurityException("Akses path traversal diblokir pada ubah nama file")
        }

        if (!source.renameTo(dest)) {
            throw IOException("Gagal mengganti nama ke $safeName")
        }

        val parentRel = relPath.substringBeforeLast('/', missingDelimiterValue = "")
        val newRel = if (parentRel.isEmpty()) dest.name else "$parentRel/${dest.name}"
        return "$containerId$DOC_SEP$newRel"
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean {
        val (parentCid, parentRel) = splitDocumentId(parentDocumentId)
        val (docCid, docRel) = splitDocumentId(documentId)
        if (parentCid != docCid) return false
        if (parentRel.isEmpty()) return true
        return docRel == parentRel || docRel.startsWith("$parentRel/")
    }

    override fun getDocumentType(documentId: String): String {
        val file = resolveFile(documentId)
        return mimeTypeForFile(file)
    }

    private fun includeFile(cursor: MatrixCursor, docId: String, file: File) {
        val (_, relPath) = splitDocumentId(docId)
        val isRootDoc = relPath.isEmpty()

        val canWrite = runCatching { file.canWrite() }.getOrDefault(false)
        val parentCanWrite = runCatching { file.parentFile?.canWrite() == true }.getOrDefault(false)

        var flags = 0
        if (file.isDirectory) {
            if (canWrite) flags = flags or Document.FLAG_DIR_SUPPORTS_CREATE
        } else {
            if (canWrite) flags = flags or Document.FLAG_SUPPORTS_WRITE
        }
        if (!isRootDoc && parentCanWrite) {
            flags = flags or Document.FLAG_SUPPORTS_DELETE or Document.FLAG_SUPPORTS_RENAME
        }

        val displayName = if (isRootDoc) {
            val containerId = docId.substringBefore(DOC_SEP)
            context?.let { ctx ->
                loadContainerRoots(ctx).firstOrNull { it.id == containerId }?.name
            } ?: containerId
        } else {
            file.name
        }

        val size = runCatching { if (file.isFile) file.length() else 0L }.getOrDefault(0L)
        val lastModified = runCatching { file.lastModified() }.getOrDefault(0L)

        cursor.newRow().apply {
            add(Document.COLUMN_DOCUMENT_ID, docId)
            add(Document.COLUMN_DISPLAY_NAME, displayName)
            add(Document.COLUMN_SIZE, size)
            add(Document.COLUMN_MIME_TYPE, mimeTypeForFile(file))
            add(Document.COLUMN_LAST_MODIFIED, lastModified)
            add(Document.COLUMN_FLAGS, flags)
        }
    }

    private fun mimeTypeForFile(file: File): String {
        if (file.isDirectory) return Document.MIME_TYPE_DIR
        val ext = file.extension.lowercase()
        if (ext.isEmpty()) return "application/octet-stream"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: if (ext in TEXT_EXTENSIONS) "text/plain" else "application/octet-stream"
    }

    private fun splitDocumentId(documentId: String): Pair<String, String> {
        val idx = documentId.indexOf(DOC_SEP)
        if (idx <= 0) throw FileNotFoundException("DocumentId tidak valid: $documentId")
        val containerId = documentId.substring(0, idx)
        val relPath = documentId.substring(idx + 1).trim('/')
        return containerId to relPath
    }

    private fun resolveFile(documentId: String): File {
        val ctx = context ?: throw FileNotFoundException("Context tidak tersedia")
        val (containerId, relPath) = splitDocumentId(documentId)
        val container = loadContainerRoots(ctx).firstOrNull { it.id == containerId }
            ?: throw FileNotFoundException("Kontainer tidak ditemukan: $containerId")

        val rootfsCanonical = container.rootfsDir.canonicalFile
        val target = if (relPath.isEmpty()) rootfsCanonical else File(rootfsCanonical, relPath)

        val targetCanonical = runCatching { target.canonicalFile }.getOrElse { target }
        val rootPath = rootfsCanonical.absolutePath
        val targetPath = targetCanonical.absolutePath
        if (targetCanonical != rootfsCanonical && !targetPath.startsWith(rootPath + File.separator)) {
            throw SecurityException("Akses path traversal diblokir: $documentId")
        }

        if (!targetCanonical.exists() && !java.nio.file.Files.isSymbolicLink(targetCanonical.toPath())) {
            throw FileNotFoundException("File tidak ditemukan: ${targetCanonical.absolutePath}")
        }
        return targetCanonical
    }

    private fun loadContainerRoots(ctx: Context): List<ContainerRoot> {
        val zoozDir = File(ctx.filesDir, "zooz")
        val metadataFile = File(zoozDir, "containers.json")
        if (!metadataFile.exists()) return emptyList()

        return runCatching {
            val arr = JSONArray(metadataFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        ContainerRoot(
                            id = obj.getString("id"),
                            name = obj.getString("name"),
                            rootfsDir = File(obj.getString("rootfsPath"))
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private companion object {
        const val DOC_SEP = '|'

        val TEXT_EXTENSIONS = setOf(
            "sh", "bash", "zsh", "py", "js", "ts", "kt", "rs", "c", "cpp", "h",
            "json", "toml", "yaml", "yml", "md", "conf", "cfg", "ini", "env", "log"
        )

        val DEFAULT_ROOT_PROJECTION = arrayOf(
            Root.COLUMN_ROOT_ID,
            Root.COLUMN_MIME_TYPES,
            Root.COLUMN_FLAGS,
            Root.COLUMN_ICON,
            Root.COLUMN_TITLE,
            Root.COLUMN_SUMMARY,
            Root.COLUMN_DOCUMENT_ID,
            Root.COLUMN_AVAILABLE_BYTES
        )

        val DEFAULT_DOCUMENT_PROJECTION = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_LAST_MODIFIED,
            Document.COLUMN_FLAGS,
            Document.COLUMN_SIZE
        )
    }
}
