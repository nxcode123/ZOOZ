package com.nxc.zooz.editor.model

import android.net.Uri
import com.nxc.zooz.container.model.ProotContainer
import com.nxc.zooz.core.fs.RemovableStorageVolume
import java.io.File

enum class ExplorerClipboardMode { COPY, CUT }

enum class ExplorerRootMode { CONTAINER, PHONE_STORAGE, USB_OTG }

data class ExplorerClipboard(
    val node: EditorFileNode,
    val mode: ExplorerClipboardMode
)

data class FilePropertiesInfo(
    val name: String,
    val linuxPath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val itemCount: Int?,
    val lastModifiedMs: Long,
    val isReadable: Boolean,
    val isWritable: Boolean,
    val isExecutable: Boolean
)

data class EditorFileNode(
    val name: String,
    val absolutePath: String,
    val isDirectory: Boolean,
    val isSaf: Boolean = false,
    val documentUriString: String? = null
)

data class EditorTab(
    val filePath: String,
    val fileName: String,
    val content: String,
    val initialContent: String = content,
    val isDirty: Boolean = false,
    val isSaf: Boolean = false,
    val documentUriString: String? = null,
    val bufferId: Long = -1L,
    val documentRevision: Long = 0L,
    val lineCount: Int = 0,
    val containerId: String = "",
    val containerRootfsPath: String = ""
)

data class EditorUiState(
    val containerId: String = "",
    val containerName: String = "",
    val containerDistro: String = "",
    val rootfsPath: String = "",
    val phoneStoragePath: String = "",
    val rootMode: ExplorerRootMode = ExplorerRootMode.CONTAINER,
    val currentDirPath: String = "",
    val files: List<EditorFileNode> = emptyList(),
    val tabs: List<EditorTab> = emptyList(),
    val activeTabPath: String? = null,
    val isLoading: Boolean = false,
    val clipboard: ExplorerClipboard? = null,
    val otgVolumes: List<RemovableStorageVolume> = emptyList(),
    val selectedOtgRoot: File? = null,
    val safTreeUri: Uri? = null,
    val isUsingSafOtg: Boolean = false,
    val safHistoryStack: List<Uri> = emptyList(),
    val pendingBinaryFileNode: EditorFileNode? = null,
    val containers: List<ProotContainer> = emptyList()
) {
    val activeTab: EditorTab?
        get() = tabs.firstOrNull { it.filePath == activeTabPath }
}

sealed class EditorUiEffect {
    data class ShowSnackbar(val message: String) : EditorUiEffect()
    data class RunInTerminal(val containerId: String, val command: String) : EditorUiEffect()
}

data class EditorEditResult(
    val success: Boolean,
    val newCursorOffset: Int
)
