package com.nxc.zooz.editor.manager

import android.content.Context
import com.nxc.zooz.editor.bridge.RustEditorBridge
import com.nxc.zooz.editor.model.DocumentState
import com.nxc.zooz.editor.model.TokenSpan
import com.nxc.zooz.editor.plugin.hooks.EditorHookEvent
import com.nxc.zooz.editor.plugin.manager.EditorPluginManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class EditorDocumentUiState(
    val activeTabId: String = "",
    val activeBufferId: Long = -1L,
    val lineCount: Int = 0,
    val revision: Long = 0L,
    val documents: Map<Long, DocumentState> = emptyMap(),
    val errorMessage: String? = null
)

fun detectLanguageId(path: String): String {
    val ext = path.substringAfterLast('.', "").lowercase()
    return when (ext) {
        "json" -> "json"
        "kt", "kts" -> "kotlin"
        "js", "ts", "jsx", "tsx" -> "javascript"
        "py" -> "python"
        "md" -> "markdown"
        "rs" -> "rust"
        "html", "htm" -> "html"
        "css" -> "css"
        "xml" -> "xml"
        "sh", "bash" -> "shell"
        "yaml", "yml" -> "yaml"
        else -> "text"
    }
}

class EditorDocumentManager(
    val context: Context? = null,
    val pluginManager: EditorPluginManager = EditorPluginManager()
) {
    private val _documents = mutableMapOf<Long, DocumentState>()
    private val _activeBufferId = MutableStateFlow<Long>(-1L)
    val activeBufferId: StateFlow<Long> = _activeBufferId.asStateFlow()

    fun getActiveLanguageId(): String? {
        val activeId = _activeBufferId.value
        if (activeId < 0) return null
        return _documents[activeId]?.languageId
    }

    private val _uiState = MutableStateFlow(EditorDocumentUiState())
    val uiState: StateFlow<EditorDocumentUiState> = _uiState.asStateFlow()

    init {
        pluginManager.documentManagerProvider = { this }
        if (context != null) {
            pluginManager.ensureContext(context)
        }
    }

    fun clearErrorMessage() {
        _uiState.update { old -> old.copy(errorMessage = null) }
    }

    fun createBuffer(): Long {
        return try {
            val id = RustEditorBridge.createEmptyBuffer()
            val docState = DocumentState(bufferId = id, path = "", title = "Untitled", revision = 0L, languageId = "text")
            _documents[id] = docState
            _activeBufferId.value = id
            _uiState.update { old ->
                old.copy(
                    activeTabId = "",
                    activeBufferId = id,
                    lineCount = 0,
                    revision = 0L,
                    documents = _documents.toMap(),
                    errorMessage = null
                )
            }
            pluginManager.dispatchEvent(EditorHookEvent.DocumentOpened(id, "", "text"))
            id
        } catch (e: Exception) {
            _uiState.update { old -> old.copy(errorMessage = "Gagal membuat buffer: ${e.message}") }
            -1L
        }
    }

    fun openFile(path: String): Long {
        if (path.isBlank()) {
            _uiState.update { old ->
                old.copy(errorMessage = "Gagal membuka file: Path file tidak boleh kosong")
            }
            return -1L
        }

        val id = try {
            RustEditorBridge.openFile(path)
        } catch (e: Exception) {
            _uiState.update { old ->
                old.copy(errorMessage = "Gagal membuka file $path: ${e.message}")
            }
            -1L
        }

        if (id < 0) {
            _uiState.update { old ->
                old.copy(errorMessage = "Gagal membuka file: $path (Buffer invalid)")
            }
            return -1L
        }

        try {
            val title = path.substringAfterLast('/')
            val lineCount = RustEditorBridge.getLineCount(id)
            val langId = detectLanguageId(path)
            val docState = DocumentState(
                bufferId = id,
                path = path,
                lineCount = lineCount,
                languageId = langId,
                title = title,
                revision = 0L
            )
            _documents[id] = docState
            _activeBufferId.value = id
            _uiState.update { old ->
                old.copy(
                    activeTabId = path,
                    activeBufferId = id,
                    lineCount = lineCount,
                    revision = 0L,
                    documents = _documents.toMap(),
                    errorMessage = null
                )
            }
            pluginManager.dispatchEvent(EditorHookEvent.DocumentOpened(id, path, langId))
        } catch (e: Exception) {
            _uiState.update { old ->
                old.copy(errorMessage = "Gagal memproses file $path: ${e.message}")
            }
        }
        return id
    }

    fun tokenizeLines(bufferId: Long, langId: String, startLine: Int, count: Int): List<TokenSpan> {
        val safeStart = startLine.coerceAtLeast(0)
        val safeCount = count.coerceAtLeast(0)
        if (bufferId < 0 || safeCount <= 0) return emptyList()

        return try {
            RustEditorBridge.tokenizeLines(bufferId, langId, safeStart, safeCount)
        } catch (e: Exception) {
            _uiState.update { old ->
                old.copy(errorMessage = "Gagal memproses tokenisasi teks: ${e.message}")
            }
            emptyList()
        }
    }

    fun switchTab(path: String): Long {
        val docState = _documents.values.firstOrNull { it.path == path } ?: return -1L
        val id = docState.bufferId
        _activeBufferId.value = id
        _uiState.update { old ->
            old.copy(
                activeTabId = path,
                activeBufferId = id,
                lineCount = docState.lineCount,
                revision = docState.revision,
                documents = _documents.toMap()
            )
        }
        pluginManager.dispatchEvent(EditorHookEvent.DocumentOpened(id, docState.path, docState.languageId))
        return id
    }

    fun switchTab(bufferId: Long) {
        val docState = _documents[bufferId] ?: return
        _activeBufferId.value = bufferId
        _uiState.update { old ->
            old.copy(
                activeTabId = docState.path,
                activeBufferId = bufferId,
                lineCount = docState.lineCount,
                revision = docState.revision,
                documents = _documents.toMap()
            )
        }
        pluginManager.dispatchEvent(EditorHookEvent.DocumentOpened(bufferId, docState.path, docState.languageId))
    }

    fun closeBuffer(id: Long) {
        try {
            RustEditorBridge.closeBuffer(id)
        } catch (_: Exception) {
        }
        _documents.remove(id)
        if (_activeBufferId.value == id) {
            val nextId = _documents.keys.firstOrNull() ?: -1L
            _activeBufferId.value = nextId
            val nextDoc = _documents[nextId]
            _uiState.update { old ->
                old.copy(
                    activeTabId = nextDoc?.path ?: "",
                    activeBufferId = nextId,
                    lineCount = nextDoc?.lineCount ?: 0,
                    revision = nextDoc?.revision ?: 0L,
                    documents = _documents.toMap()
                )
            }
            if (nextDoc != null) {
                pluginManager.dispatchEvent(EditorHookEvent.DocumentOpened(nextId, nextDoc.path, nextDoc.languageId))
            }
        } else {
            _uiState.update { old ->
                old.copy(documents = _documents.toMap())
            }
        }
    }

    fun applyEdit(bufferId: Long, startUtf16: Int, endUtf16: Int, newText: String): Boolean {
        val success = try {
            RustEditorBridge.applyEdit(bufferId, startUtf16, endUtf16, newText)
        } catch (e: Exception) {
            _uiState.update { old -> old.copy(errorMessage = "Gagal mengaplikasikan edit: ${e.message}") }
            false
        }
        if (success) {
            val currentDoc = _documents[bufferId]
            if (currentDoc != null) {
                val updatedLineCount = RustEditorBridge.getLineCount(bufferId)
                val updatedDoc = currentDoc.copy(
                    lineCount = updatedLineCount,
                    dirty = true,
                    revision = currentDoc.revision + 1
                )
                _documents[bufferId] = updatedDoc
                if (_activeBufferId.value == bufferId) {
                    _uiState.update { old ->
                        old.copy(
                            lineCount = updatedLineCount,
                            revision = updatedDoc.revision,
                            documents = _documents.toMap()
                        )
                    }
                }
            }
            pluginManager.dispatchEvent(EditorHookEvent.TextEdited(bufferId, startUtf16, endUtf16))
        }
        return success
    }

    fun undo(bufferId: Long) = RustEditorBridge.undo(bufferId)
    fun redo(bufferId: Long) = RustEditorBridge.redo(bufferId)

    fun save(bufferId: Long, path: String): Boolean {
        pluginManager.dispatchEvent(EditorHookEvent.BeforeSave(bufferId, path))
        val success = try {
            RustEditorBridge.saveFile(bufferId, path)
        } catch (e: Exception) {
            _uiState.update { old -> old.copy(errorMessage = "Gagal menyimpan file $path: ${e.message}") }
            false
        }
        if (success) {
            val currentDoc = _documents[bufferId]
            if (currentDoc != null) {
                _documents[bufferId] = currentDoc.copy(dirty = false)
                _uiState.update { old -> old.copy(documents = _documents.toMap()) }
            }
            pluginManager.dispatchEvent(EditorHookEvent.DocumentSaved(bufferId, path))
        }
        return success
    }
}
