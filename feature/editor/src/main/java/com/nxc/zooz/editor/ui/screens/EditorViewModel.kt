package com.nxc.zooz.editor.ui.screens

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nxc.zooz.container.repository.RootfsRepository
import com.nxc.zooz.core.coroutine.DispatcherProvider
import com.nxc.zooz.core.fs.RemovableStorageVolume
import com.nxc.zooz.core.fs.StorageVolumeHelper
import com.nxc.zooz.editor.storage.EditorSettingsStore
import com.nxc.zooz.editor.model.*
import com.nxc.zooz.editor.manager.EditorDocumentManager
import com.nxc.zooz.editor.storage.EditorFileStorage
import com.nxc.zooz.editor.analysis.DocumentAnalyzer
import com.nxc.zooz.editor.threading.EditorDispatchers
import com.nxc.zooz.editor.bridge.RustEditorBridge
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class EditorViewModel(
    private val requestedContainerId: String?,
    private val initialFilePath: String?,
    private val rootfsRepository: RootfsRepository,
    private val dispatchers: DispatcherProvider,
    private val configRepository: com.nxc.zooz.container.repository.ConfigRepository? = null,
    private val prootCommandBuilder: com.nxc.zooz.core.proot.ProotCommandBuilder? = null,
    private val context: Context? = null
) : ViewModel() {

    val documentManager = EditorDocumentManager()

    fun getRegisteredExtensions(context: Context): List<Triple<com.nxc.zooz.editor.plugin.api.ExtensionManifest, Boolean, Boolean>> {
        documentManager.pluginManager.ensureContext(context)
        return documentManager.pluginManager.getRegisteredExtensions()
    }

    fun rescanExtensions(context: Context): List<Triple<com.nxc.zooz.editor.plugin.api.ExtensionManifest, Boolean, Boolean>> {
        documentManager.pluginManager.rescanExternalExtensions(context)
        return documentManager.pluginManager.getRegisteredExtensions()
    }

    fun setExtensionEnabled(pluginId: String, enabled: Boolean, context: Context) {
        documentManager.pluginManager.ensureContext(context)
        documentManager.pluginManager.setEnabled(pluginId, enabled)
    }

    fun executeExtensionCommand(commandId: String, context: Context) {
        viewModelScope.launch(dispatchers.io) {
            documentManager.pluginManager.ensureContext(context)
            val success = documentManager.pluginManager.executeCommandAsync(commandId)
            if (success) {
                _effects.send(EditorUiEffect.ShowSnackbar("Command executed successfully"))
            }
        }
    }

    private val _uiState = MutableStateFlow(EditorUiState(containerId = requestedContainerId ?: "", isLoading = true))
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val _effects = Channel<EditorUiEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    private var autoSaveJob: Job? = null

    init {
        viewModelScope.launch(dispatchers.io) {
            rootfsRepository.observeContainers().collect { containers ->
                _uiState.update { it.copy(containers = containers) }
            }
        }
        documentManager.pluginManager.activeContainerIdProvider = { _uiState.value.containerId }
        documentManager.pluginManager.rootfsRepositoryProvider = { rootfsRepository }
        documentManager.pluginManager.configRepositoryProvider = { configRepository }
        documentManager.pluginManager.prootCommandBuilderProvider = { prootCommandBuilder }
        loadContainerInfo()
    }

    fun switchContainer(newContainerId: String, ctx: Context) {
        if (newContainerId.isBlank()) return
        viewModelScope.launch(dispatchers.io) {
            val container = rootfsRepository.getContainer(newContainerId)
            val rootfsDir = rootfsRepository.getRootfsDir(newContainerId)
            val rootfsPath = rootfsDir.absolutePath
            if (!rootfsDir.exists()) {
                rootfsDir.mkdirs()
            }
            EditorSettingsStore.getInstance(ctx).setLastActiveContainerId(newContainerId)
            documentManager.pluginManager.activeContainerIdProvider = { newContainerId }

            _uiState.update { state ->
                state.copy(
                    containerId = newContainerId,
                    containerName = container?.name ?: "Container $newContainerId",
                    containerDistro = container?.distroLabel ?: container?.name ?: "",
                    rootfsPath = rootfsPath,
                    rootMode = ExplorerRootMode.CONTAINER,
                    currentDirPath = rootfsPath,
                    isUsingSafOtg = false
                )
            }
            refreshFileList(rootfsDir, ctx)
        }
    }

    private fun loadContainerInfo() {
        viewModelScope.launch(dispatchers.io) {
            val allContainers = rootfsRepository.observeContainers().first()
            val resolvedContainerId = when {
                !requestedContainerId.isNullOrBlank() && requestedContainerId != "default" -> {
                    requestedContainerId
                }
                context != null -> {
                    val lastUsed = EditorSettingsStore.getInstance(context).getLastActiveContainerId()
                    if (!lastUsed.isNullOrBlank() && allContainers.any { it.id == lastUsed }) {
                        lastUsed
                    } else {
                        allContainers.firstOrNull()?.id ?: requestedContainerId ?: "default"
                    }
                }
                else -> {
                    allContainers.firstOrNull()?.id ?: requestedContainerId ?: "default"
                }
            }

            if (context != null && resolvedContainerId.isNotBlank()) {
                EditorSettingsStore.getInstance(context).setLastActiveContainerId(resolvedContainerId)
            }

            val container = rootfsRepository.getContainer(resolvedContainerId)
            val rootfsDir = rootfsRepository.getRootfsDir(resolvedContainerId)
            val rootfsPath = rootfsDir.absolutePath
            val phoneStorageDir = runCatching { android.os.Environment.getExternalStorageDirectory() }.getOrElse { File("/tmp/storage") }
            if (!phoneStorageDir.exists()) phoneStorageDir.mkdirs()
            val phoneStoragePath = phoneStorageDir.absolutePath

            if (!rootfsDir.exists()) {
                rootfsDir.mkdirs()
            }

            val startDir = if (initialFilePath != null) {
                val initFile = File(initialFilePath)
                if (initFile.isDirectory) initFile else initFile.parentFile ?: rootfsDir
            } else {
                rootfsDir
            }

            val initialMode = if (initialFilePath != null && initialFilePath.startsWith(phoneStoragePath)) {
                ExplorerRootMode.PHONE_STORAGE
            } else {
                ExplorerRootMode.CONTAINER
            }

            _uiState.update {
                it.copy(
                    containerId = resolvedContainerId,
                    containerName = container?.name ?: "Container $resolvedContainerId",
                    containerDistro = container?.distroLabel ?: container?.name ?: "",
                    containers = allContainers,
                    rootfsPath = rootfsPath,
                    phoneStoragePath = phoneStoragePath,
                    rootMode = initialMode,
                    currentDirPath = startDir.absolutePath,
                    isLoading = false
                )
            }

            refreshFileList(startDir)

            if (initialFilePath != null) {
                val initFile = File(initialFilePath)
                if (initFile.exists() && initFile.isFile) {
                    openFileLegacy(initFile)
                }
            }
        }
    }

    fun refreshOtgVolumes(context: Context) {
        viewModelScope.launch(dispatchers.io) {
            val volumes = StorageVolumeHelper.detectRemovableVolumes(context)
            _uiState.update { state ->
                val selectedRoot = state.selectedOtgRoot ?: volumes.firstOrNull()?.rootDir
                state.copy(
                    otgVolumes = volumes,
                    selectedOtgRoot = selectedRoot
                )
            }
        }
    }

    fun switchExplorerRoot(mode: ExplorerRootMode, context: Context) {
        viewModelScope.launch(dispatchers.io) {
            val phoneStorageDir = android.os.Environment.getExternalStorageDirectory()
            if (!phoneStorageDir.exists()) phoneStorageDir.mkdirs()
            val phoneStoragePath = phoneStorageDir.absolutePath

            when (mode) {
                ExplorerRootMode.CONTAINER -> {
                    val targetDir = File(_uiState.value.rootfsPath)
                    if (!targetDir.exists()) targetDir.mkdirs()
                    _uiState.update {
                        it.copy(
                            rootMode = mode,
                            currentDirPath = targetDir.absolutePath,
                            isUsingSafOtg = false
                        )
                    }
                    refreshFileList(targetDir, context)
                }
                ExplorerRootMode.PHONE_STORAGE -> {
                    if (!phoneStorageDir.exists()) phoneStorageDir.mkdirs()
                    _uiState.update {
                        it.copy(
                            rootMode = mode,
                            phoneStoragePath = phoneStoragePath,
                            currentDirPath = phoneStorageDir.absolutePath,
                            isUsingSafOtg = false
                        )
                    }
                    refreshFileList(phoneStorageDir, context)
                }
                ExplorerRootMode.USB_OTG -> {
                    refreshOtgVolumes(context)
                    val volumes = _uiState.value.otgVolumes
                    val safUri = _uiState.value.safTreeUri

                    if (volumes.isNotEmpty()) {
                        val firstVol = volumes.first()
                        _uiState.update {
                            it.copy(
                                rootMode = mode,
                                selectedOtgRoot = firstVol.rootDir,
                                currentDirPath = firstVol.rootDir.absolutePath,
                                isUsingSafOtg = false
                            )
                        }
                        refreshFileList(firstVol.rootDir, context)
                    } else if (safUri != null) {
                        _uiState.update {
                            it.copy(
                                rootMode = mode,
                                isUsingSafOtg = true,
                                currentDirPath = safUri.toString()
                            )
                        }
                        refreshSafFileList(context, safUri, safUri)
                    } else {
                        _uiState.update {
                            it.copy(
                                rootMode = mode,
                                isUsingSafOtg = false,
                                files = emptyList()
                            )
                        }
                        _effects.send(EditorUiEffect.ShowSnackbar("Tidak ada volume USB terdeteksi. Silakan gunakan tombol Pilih Folder OTG (SAF)."))
                    }
                }
            }
        }
    }

    fun selectOtgVolume(context: Context, volume: RemovableStorageVolume) {
        viewModelScope.launch(dispatchers.io) {
            _uiState.update {
                it.copy(
                    selectedOtgRoot = volume.rootDir,
                    currentDirPath = volume.rootDir.absolutePath,
                    isUsingSafOtg = false
                )
            }
            refreshFileList(volume.rootDir, context)
        }
    }

    fun setSafTreeUri(context: Context, uri: Uri) {
        viewModelScope.launch(dispatchers.io) {
            _uiState.update {
                it.copy(
                    rootMode = ExplorerRootMode.USB_OTG,
                    safTreeUri = uri,
                    isUsingSafOtg = true,
                    currentDirPath = uri.toString()
                )
            }
            refreshSafFileList(context, uri, uri)
            _effects.send(EditorUiEffect.ShowSnackbar("Folder OTG (SAF) berhasil dipilih"))
        }
    }

    fun navigateToDir(context: Context, dir: File) {
        if (!dir.exists() || !dir.isDirectory) return
        viewModelScope.launch(dispatchers.io) {
            _uiState.update { it.copy(currentDirPath = dir.absolutePath) }
            refreshFileList(dir, context)
        }
    }

    fun navigateToSafDir(context: Context, dirUri: Uri) {
        viewModelScope.launch(dispatchers.io) {
            val state = _uiState.value
            val treeUri = state.safTreeUri ?: return@launch
            val currentUri = Uri.parse(state.currentDirPath)
            val newStack = state.safHistoryStack + currentUri
            _uiState.update { it.copy(safHistoryStack = newStack) }
            refreshSafFileList(context, treeUri, dirUri)
        }
    }

    fun navigateUp(context: Context) {
        val state = _uiState.value
        if (state.rootMode == ExplorerRootMode.USB_OTG && state.isUsingSafOtg) {
            val treeUri = state.safTreeUri ?: return
            val stack = state.safHistoryStack
            if (stack.isNotEmpty()) {
                val prevUri = stack.last()
                val newStack = stack.dropLast(1)
                _uiState.update { it.copy(safHistoryStack = newStack) }
                refreshSafFileList(context, treeUri, prevUri)
            } else {
                refreshSafFileList(context, treeUri, treeUri)
            }
            return
        }

        val currentDir = File(state.currentDirPath)
        val activeRootDir = when (state.rootMode) {
            ExplorerRootMode.PHONE_STORAGE -> File(state.phoneStoragePath)
            ExplorerRootMode.USB_OTG -> state.selectedOtgRoot ?: File(state.phoneStoragePath)
            ExplorerRootMode.CONTAINER -> File(state.rootfsPath)
        }

        if (currentDir.absolutePath == activeRootDir.absolutePath) {
            return
        }

        val parentDir = currentDir.parentFile ?: return
        if (parentDir.absolutePath.startsWith(activeRootDir.absolutePath)) {
            navigateToDir(context, parentDir)
        } else {
            navigateToDir(context, activeRootDir)
        }
    }

    fun refreshCurrentDirectory(context: Context) {
        val state = _uiState.value
        if (state.rootMode == ExplorerRootMode.USB_OTG && state.isUsingSafOtg && state.safTreeUri != null) {
            val currentUri = Uri.parse(state.currentDirPath)
            refreshSafFileList(context, state.safTreeUri, currentUri)
        } else if (state.currentDirPath.isNotBlank()) {
            refreshFileList(File(state.currentDirPath), context)
        }
    }

    private fun refreshFileList(dir: File, context: Context? = null) {
        val showHidden = context?.let { EditorSettingsStore.getInstance(it).getSettings().showHiddenFiles } ?: true
        val list = dir.listFiles()
            ?.filter { showHidden || !it.name.startsWith(".") }
            ?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
            ?.map {
                EditorFileNode(
                    name = it.name,
                    absolutePath = it.absolutePath,
                    isDirectory = it.isDirectory,
                    isSaf = false
                )
            } ?: emptyList()

        _uiState.update { it.copy(files = list) }
    }

    private fun refreshSafFileList(context: Context, treeUri: Uri, currentDocumentUri: Uri) {
        val showHidden = EditorSettingsStore.getInstance(context).getSettings().showHiddenFiles
        val files = mutableListOf<EditorFileNode>()
        try {
            val docId = DocumentsContract.getDocumentId(currentDocumentUri) ?: DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)

            context.contentResolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE
                ),
                null, null, null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)

                while (cursor.moveToNext()) {
                    val documentId = if (idCol != -1) cursor.getString(idCol) else continue
                    val name = if (nameCol != -1) cursor.getString(nameCol) else "Unknown"
                    val mimeType = if (mimeCol != -1) cursor.getString(mimeCol) else ""
                    val isDir = mimeType == DocumentsContract.Document.MIME_TYPE_DIR

                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
                    if (showHidden || !name.startsWith(".")) {
                        files.add(
                            EditorFileNode(
                                name = name,
                                absolutePath = docUri.toString(),
                                isDirectory = isDir,
                                isSaf = true,
                                documentUriString = docUri.toString()
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        val sorted = files.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
        _uiState.update { it.copy(files = sorted, currentDirPath = currentDocumentUri.toString()) }
    }

    fun openFile(context: Context, fileNode: EditorFileNode, forceOpenBinary: Boolean = false) {
        viewModelScope.launch(dispatchers.io) {
            if (fileNode.isDirectory) return@launch

            val pathKey = if (fileNode.isSaf) fileNode.documentUriString ?: fileNode.absolutePath else fileNode.absolutePath
            val fileName = fileNode.name

            val existingTab = _uiState.value.tabs.firstOrNull { it.filePath == pathKey }
            if (existingTab != null) {
                _uiState.update { it.copy(activeTabPath = pathKey) }
                return@launch
            }

            if (!forceOpenBinary && checkIsBinary(context, fileNode)) {
                _uiState.update { it.copy(pendingBinaryFileNode = fileNode) }
                return@launch
            }

            val textContent = try {
                if (fileNode.isSaf && fileNode.documentUriString != null) {
                    val uri = Uri.parse(fileNode.documentUriString)
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                } else {
                    val file = File(fileNode.absolutePath)
                    if (file.length() > 2 * 1024 * 1024 && !forceOpenBinary) {
                        _effects.send(EditorUiEffect.ShowSnackbar("File terlalu besar untuk dibuka (>2MB)"))
                        return@launch
                    }
                    file.readText(Charsets.UTF_8)
                }
            } catch (e: Exception) {
                try {
                    if (fileNode.isSaf && fileNode.documentUriString != null) {
                        val uri = Uri.parse(fileNode.documentUriString)
                        context.contentResolver.openInputStream(uri)?.readBytes()?.let { String(it, Charsets.ISO_8859_1) } ?: ""
                    } else {
                        File(fileNode.absolutePath).readBytes().let { String(it, Charsets.ISO_8859_1) }
                    }
                } catch (ex: Exception) {
                    _effects.send(EditorUiEffect.ShowSnackbar("Gagal membaca file: ${ex.message}"))
                    return@launch
                }
            }

            var bufferId = try {
                EditorFileStorage.openFile(pathKey)
            } catch (t: Throwable) {
                val errorMsg = "Gagal membuka native editor untuk $fileName: ${t.localizedMessage ?: t.message}"
                _effects.send(EditorUiEffect.ShowSnackbar(errorMsg))
                -1L
            }

            if (bufferId < 0) {
                bufferId = try {
                    RustEditorBridge.createEmptyBuffer().also { id ->
                        if (id >= 0 && textContent.isNotEmpty()) {
                            RustEditorBridge.applyEdit(id, 0, 0, textContent)
                        }
                    }
                } catch (t: Throwable) {
                    val errorMsg = "Gagal membuat buffer kosong untuk $fileName: ${t.localizedMessage ?: t.message}"
                    _effects.send(EditorUiEffect.ShowSnackbar(errorMsg))
                    -1L
                }
            }

            if (bufferId < 0) {
                val errorMsg = "Gagal membuat buffer editor untuk $fileName (Native error)"
                _effects.send(EditorUiEffect.ShowSnackbar(errorMsg))
            }

            val lineCount = if (bufferId >= 0) try { RustEditorBridge.getLineCount(bufferId) } catch (_: Throwable) { 0 } else 0
            val newTab = EditorTab(
                filePath = pathKey,
                fileName = fileName,
                content = textContent,
                initialContent = textContent,
                isDirty = false,
                isSaf = fileNode.isSaf,
                documentUriString = fileNode.documentUriString,
                bufferId = bufferId,
                documentRevision = 0L,
                lineCount = lineCount,
                containerId = _uiState.value.containerId,
                containerRootfsPath = _uiState.value.rootfsPath
            )

            _uiState.update {
                it.copy(
                    tabs = it.tabs + newTab,
                    activeTabPath = pathKey,
                    pendingBinaryFileNode = null
                )
            }
        }
    }

    fun dismissBinaryPrompt() {
        _uiState.update { it.copy(pendingBinaryFileNode = null) }
    }

    fun forceOpenPendingBinary(context: Context) {
        val node = _uiState.value.pendingBinaryFileNode ?: return
        openFile(context, node, forceOpenBinary = true)
    }

    private suspend fun checkIsBinary(context: Context, fileNode: EditorFileNode): Boolean = kotlinx.coroutines.withContext(dispatchers.io) {
        try {
            val buffer = ByteArray(4096)
            val bytesRead = if (fileNode.isSaf && fileNode.documentUriString != null) {
                val uri = Uri.parse(fileNode.documentUriString)
                context.contentResolver.openInputStream(uri)?.use { it.read(buffer, 0, 4096) } ?: 0
            } else {
                val file = File(fileNode.absolutePath)
                if (!file.exists() || file.isDirectory) return@withContext false
                java.io.FileInputStream(file).use { it.read(buffer, 0, 4096) }
            }

            if (bytesRead <= 0) return@withContext false

            for (i in 0 until bytesRead) {
                if (buffer[i] == 0.toByte()) return@withContext true
            }

            var controlCount = 0
            for (i in 0 until bytesRead) {
                val b = buffer[i].toInt() and 0xFF
                if (b < 32 && b != 9 && b != 10 && b != 13) {
                    controlCount++
                }
            }
            val ratio = controlCount.toDouble() / bytesRead.toDouble()
            ratio > 0.10
        } catch (_: Exception) {
            false
        }
    }

    private fun openFileLegacy(file: File) {
        viewModelScope.launch(dispatchers.io) {
            if (!file.exists() || file.isDirectory) return@launch
            val textContent = try { file.readText(Charsets.UTF_8) } catch (_: Exception) { "" }
            var bufferId = try { EditorFileStorage.openFile(file.absolutePath) } catch (_: Throwable) { -1L }
            if (bufferId < 0) {
                bufferId = try {
                    RustEditorBridge.createEmptyBuffer().also { id ->
                        if (id >= 0 && textContent.isNotEmpty()) {
                            RustEditorBridge.applyEdit(id, 0, 0, textContent)
                        }
                    }
                } catch (_: Throwable) { -1L }
            }
            val lineCount = if (bufferId >= 0) try { RustEditorBridge.getLineCount(bufferId) } catch (_: Throwable) { 0 } else 0
            val newTab = EditorTab(
                filePath = file.absolutePath,
                fileName = file.name,
                content = textContent,
                initialContent = textContent,
                isDirty = false,
                bufferId = bufferId,
                documentRevision = 0L,
                lineCount = lineCount,
                containerId = _uiState.value.containerId,
                containerRootfsPath = _uiState.value.rootfsPath
            )
            _uiState.update {
                it.copy(
                    tabs = it.tabs + newTab,
                    activeTabPath = file.absolutePath
                )
            }
        }
    }

    fun createNewFile(context: Context, fileName: String) {
        val trimmed = fileName.trim()
        if (trimmed.isBlank()) return

        viewModelScope.launch(dispatchers.io) {
            val state = _uiState.value
            if (state.rootMode == ExplorerRootMode.USB_OTG && state.isUsingSafOtg && state.safTreeUri != null) {
                try {
                    val currentUri = Uri.parse(state.currentDirPath)
                    val docId = DocumentsContract.getDocumentId(currentUri) ?: DocumentsContract.getTreeDocumentId(state.safTreeUri)
                    val targetDirUri = DocumentsContract.buildDocumentUriUsingTree(state.safTreeUri, docId)
                    val newDocUri = DocumentsContract.createDocument(context.contentResolver, targetDirUri, "text/plain", trimmed)
                    if (newDocUri != null) {
                        refreshSafFileList(context, state.safTreeUri, currentUri)
                        val node = EditorFileNode(
                            name = trimmed,
                            absolutePath = newDocUri.toString(),
                            isDirectory = false,
                            isSaf = true,
                            documentUriString = newDocUri.toString()
                        )
                        openFile(context, node)
                        _effects.send(EditorUiEffect.ShowSnackbar("File $trimmed berhasil dibuat"))
                    } else {
                        _effects.send(EditorUiEffect.ShowSnackbar("Gagal membuat file SAF"))
                    }
                } catch (e: Exception) {
                    _effects.send(EditorUiEffect.ShowSnackbar("Gagal membuat file: ${e.message}"))
                }
            } else {
                val currentDir = File(state.currentDirPath)
                val newFile = File(currentDir, trimmed)
                if (newFile.exists()) {
                    _effects.send(EditorUiEffect.ShowSnackbar("File $trimmed sudah ada"))
                    return@launch
                }
                try {
                    newFile.createNewFile()
                    refreshFileList(currentDir, context)
                    val node = EditorFileNode(name = newFile.name, absolutePath = newFile.absolutePath, isDirectory = false)
                    openFile(context, node)
                    _effects.send(EditorUiEffect.ShowSnackbar("File $trimmed berhasil dibuat"))
                } catch (e: Exception) {
                    _effects.send(EditorUiEffect.ShowSnackbar("Gagal membuat file: ${e.message}"))
                }
            }
        }
    }

    fun selectTab(filePath: String, context: Context? = null) {
        if (context != null) {
            val settings = EditorSettingsStore.getInstance(context).getSettings()
            if (settings.autoSaveMode == AutoSaveMode.ON_TAB_OR_PAUSE) {
                val currentActive = _uiState.value.activeTab
                if (currentActive?.isDirty == true) {
                    saveActiveFile(context)
                }
            }
        }
        _uiState.update { state ->
            val targetTab = state.tabs.firstOrNull { it.filePath == filePath }
            if (targetTab != null && targetTab.bufferId >= 0) {
                val updatedLineCount = RustEditorBridge.getLineCount(targetTab.bufferId)
                val updatedTabs = state.tabs.map { tab ->
                    if (tab.filePath == filePath) {
                        tab.copy(lineCount = updatedLineCount)
                    } else {
                        tab
                    }
                }
                state.copy(tabs = updatedTabs, activeTabPath = filePath)
            } else {
                state.copy(activeTabPath = filePath)
            }
        }
    }

    fun closeTab(filePath: String) {
        val tab = _uiState.value.tabs.firstOrNull { it.filePath == filePath }
        if (tab != null && tab.bufferId >= 0) {
            EditorFileStorage.closeBuffer(tab.bufferId)
        }
        _uiState.update { state ->
            val updatedTabs = state.tabs.filterNot { it.filePath == filePath }
            val nextActivePath = if (state.activeTabPath == filePath) {
                updatedTabs.lastOrNull()?.filePath
            } else {
                state.activeTabPath
            }
            state.copy(tabs = updatedTabs, activeTabPath = nextActivePath)
        }
    }

    fun closeTabs(tabIds: Set<String>) {
        val tabsToClose = _uiState.value.tabs.filter { it.filePath in tabIds }
        for (t in tabsToClose) {
            if (t.bufferId >= 0) {
                EditorFileStorage.closeBuffer(t.bufferId)
            }
        }
        _uiState.update { state ->
            val currentTabs = state.tabs
            val activePath = state.activeTabPath
            val activeIndex = currentTabs.indexOfFirst { it.filePath == activePath }

            val updatedTabs = currentTabs.filterNot { it.filePath in tabIds }

            val nextActivePath = if (activePath in tabIds) {
                if (updatedTabs.isEmpty()) {
                    null
                } else {
                    val survivingIndex = currentTabs.indices
                        .filter { it >= activeIndex && currentTabs[it].filePath !in tabIds }
                        .firstOrNull()
                        ?: currentTabs.indices
                            .filter { currentTabs[it].filePath !in tabIds }
                            .lastOrNull()

                    survivingIndex?.let { currentTabs[it].filePath } ?: updatedTabs.lastOrNull()?.filePath
                }
            } else {
                activePath
            }

            state.copy(tabs = updatedTabs, activeTabPath = nextActivePath)
        }
    }

    fun moveTab(fromIndex: Int, toIndex: Int) {
        _uiState.update { state ->
            val tabs = state.tabs.toMutableList()
            if (fromIndex in tabs.indices && toIndex in tabs.indices && fromIndex != toIndex) {
                val item = tabs.removeAt(fromIndex)
                tabs.add(toIndex, item)
                state.copy(tabs = tabs)
            } else {
                state
            }
        }
    }

    fun closeOtherTabs(keepTabFilePath: String) {
        val tabsToClose = _uiState.value.tabs.filter { it.filePath != keepTabFilePath }
        for (t in tabsToClose) {
            if (t.bufferId >= 0) {
                EditorFileStorage.closeBuffer(t.bufferId)
            }
        }
        _uiState.update { state ->
            val keptTab = state.tabs.firstOrNull { it.filePath == keepTabFilePath }
            val updatedTabs = if (keptTab != null) listOf(keptTab) else emptyList()
            state.copy(
                tabs = updatedTabs,
                activeTabPath = keptTab?.filePath
            )
        }
    }

    fun closeAllTabs() {
        val currentTabs = _uiState.value.tabs
        for (t in currentTabs) {
            if (t.bufferId >= 0) {
                EditorFileStorage.closeBuffer(t.bufferId)
            }
        }
        _uiState.update { state ->
            state.copy(
                tabs = emptyList(),
                activeTabPath = null
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        autoSaveJob?.cancel()
        val currentTabs = _uiState.value.tabs
        for (t in currentTabs) {
            if (t.bufferId >= 0) {
                EditorFileStorage.closeBuffer(t.bufferId)
            }
        }
    }

    fun saveAndCloseTab(context: Context, filePath: String) {
        val tab = _uiState.value.tabs.firstOrNull { it.filePath == filePath } ?: return
        viewModelScope.launch(dispatchers.io) {
            runCatching {
                if (tab.isSaf && tab.documentUriString != null) {
                    val uri = Uri.parse(tab.documentUriString)
                    val lineCount = try { RustEditorBridge.getLineCount(tab.bufferId) } catch (_: Throwable) { 0 }
                    val lines = if (lineCount > 0) try { RustEditorBridge.getLines(tab.bufferId, 0, lineCount) } catch (_: Throwable) { emptyList() } else emptyList()
                    val fullText = lines.joinToString("\n")
                    context.contentResolver.openOutputStream(uri, "wt")?.use { stream ->
                        stream.writer(Charsets.UTF_8).write(fullText)
                    } ?: throw Exception("Gagal membuka OutputStream SAF")
                } else {
                    val saved = documentManager.save(tab.bufferId, tab.filePath)
                    if (!saved) {
                        val lineCount = try { RustEditorBridge.getLineCount(tab.bufferId) } catch (_: Throwable) { 0 }
                        val lines = if (lineCount > 0) try { RustEditorBridge.getLines(tab.bufferId, 0, lineCount) } catch (_: Throwable) { emptyList() } else emptyList()
                        val fullText = lines.joinToString("\n")
                        File(tab.filePath).writeText(fullText, Charsets.UTF_8)
                    }
                }
            }.onSuccess {
                closeTab(filePath)
                _effects.send(EditorUiEffect.ShowSnackbar("${tab.fileName} disimpan & ditutup."))
            }.onFailure { ex ->
                _effects.send(EditorUiEffect.ShowSnackbar("Gagal menyimpan: ${ex.message}"))
            }
        }
    }

    fun markActiveTabDirty(filePath: String, context: Context? = null) {
        _uiState.update { state ->
            val updatedTabs = state.tabs.map { tab ->
                if (tab.filePath == filePath) {
                    tab.copy(
                        isDirty = true,
                        documentRevision = tab.documentRevision + 1
                    )
                } else {
                    tab
                }
            }
            state.copy(tabs = updatedTabs)
        }

        if (context != null) {
            val settings = EditorSettingsStore.getInstance(context).getSettings()
            if (settings.autoSaveMode == AutoSaveMode.DELAYED_2S) {
                autoSaveJob?.cancel()
                autoSaveJob = viewModelScope.launch(dispatchers.io) {
                    delay(2000)
                    saveActiveFile(context)
                }
            }
        }
    }

    fun saveActiveFile(context: Context) {
        val activeTab = _uiState.value.activeTab ?: return
        viewModelScope.launch(dispatchers.io) {
            try {
                if (activeTab.isSaf && activeTab.documentUriString != null) {
                    val uri = Uri.parse(activeTab.documentUriString)
                    val lineCount = try { RustEditorBridge.getLineCount(activeTab.bufferId) } catch (_: Throwable) { 0 }
                    val lines = if (lineCount > 0) try { RustEditorBridge.getLines(activeTab.bufferId, 0, lineCount) } catch (_: Throwable) { emptyList() } else emptyList()
                    val fullText = lines.joinToString("\n")
                    context.contentResolver.openOutputStream(uri, "wt")?.use { stream ->
                        stream.writer(Charsets.UTF_8).write(fullText)
                    } ?: throw Exception("Gagal membuka OutputStream SAF")
                } else {
                    val saved = documentManager.save(activeTab.bufferId, activeTab.filePath)
                    if (!saved) {
                        val lineCount = try { RustEditorBridge.getLineCount(activeTab.bufferId) } catch (_: Throwable) { 0 }
                        val lines = if (lineCount > 0) try { RustEditorBridge.getLines(activeTab.bufferId, 0, lineCount) } catch (_: Throwable) { emptyList() } else emptyList()
                        val fullText = lines.joinToString("\n")
                        File(activeTab.filePath).writeText(fullText, Charsets.UTF_8)
                    }
                }

                _uiState.update { state ->
                    val updatedTabs = state.tabs.map { tab ->
                        if (tab.filePath == activeTab.filePath) {
                            tab.copy(isDirty = false)
                        } else {
                            tab
                        }
                    }
                    state.copy(tabs = updatedTabs)
                }
                _effects.send(EditorUiEffect.ShowSnackbar("File ${activeTab.fileName} disimpan"))
            } catch (e: Exception) {
                _effects.send(EditorUiEffect.ShowSnackbar("Gagal menyimpan file: ${e.message}"))
            }
        }
    }

    fun saveAllDirtyTabs(context: Context, onComplete: () -> Unit) {
        viewModelScope.launch(dispatchers.io) {
            val dirtyTabs = _uiState.value.tabs.filter { it.isDirty }
            for (tab in dirtyTabs) {
                try {
                    if (tab.isSaf && tab.documentUriString != null) {
                        val uri = Uri.parse(tab.documentUriString)
                        val lineCount = try { RustEditorBridge.getLineCount(tab.bufferId) } catch (_: Throwable) { 0 }
                        val lines = if (lineCount > 0) try { RustEditorBridge.getLines(tab.bufferId, 0, lineCount) } catch (_: Throwable) { emptyList() } else emptyList()
                        val fullText = lines.joinToString("\n")
                        context.contentResolver.openOutputStream(uri, "wt")?.use { stream ->
                            stream.writer(Charsets.UTF_8).write(fullText)
                        }
                    } else {
                        val saved = documentManager.save(tab.bufferId, tab.filePath)
                        if (!saved) {
                            val lineCount = try { RustEditorBridge.getLineCount(tab.bufferId) } catch (_: Throwable) { 0 }
                            val lines = if (lineCount > 0) try { RustEditorBridge.getLines(tab.bufferId, 0, lineCount) } catch (_: Throwable) { emptyList() } else emptyList()
                            val fullText = lines.joinToString("\n")
                            File(tab.filePath).writeText(fullText, Charsets.UTF_8)
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            _uiState.update { state ->
                val updatedTabs = state.tabs.map { it.copy(isDirty = false) }
                state.copy(tabs = updatedTabs)
            }
            withContext(dispatchers.main) {
                onComplete()
            }
        }
    }

    fun runActiveFileInTerminal(context: Context? = null) {
        val activeTab = _uiState.value.activeTab ?: return
        if (activeTab.isSaf) {
            viewModelScope.launch {
                _effects.send(EditorUiEffect.ShowSnackbar("File SAF tidak dapat langsung dijalankan di terminal. Salin ke penyimpanan internal terlebih dahulu."))
            }
            return
        }
        val containerRelativePath = toLinuxPath(activeTab.filePath)
        val quotedPath = "\"$containerRelativePath\""

        val settings = context?.let { EditorSettingsStore.getInstance(it).getSettings() }
        val extension = activeTab.fileName.substringAfterLast('.', "").lowercase()
        val customTemplate = settings?.customRunCommands?.get(extension) ?: settings?.customRunCommands?.get(".$extension")

        val command = if (!customTemplate.isNullOrBlank()) {
            customTemplate.replace("{file}", quotedPath)
        } else {
            when (extension) {
                "py" -> "python3 $quotedPath"
                "sh", "bash" -> "bash $quotedPath"
                "js" -> "node $quotedPath"
                "ts" -> "npx tsx $quotedPath"
                "rs" -> "rustc $quotedPath && ./${File(containerRelativePath).nameWithoutExtension}"
                else -> "chmod +x $quotedPath && $quotedPath"
            }
        }

        viewModelScope.launch {
            _effects.send(EditorUiEffect.RunInTerminal(containerId = _uiState.value.containerId, command = command))
        }
    }

    fun toLinuxPath(hostPath: String): String {
        val state = _uiState.value
        return if (state.phoneStoragePath.isNotEmpty() && hostPath.startsWith(state.phoneStoragePath)) {
            val rel = hostPath.removePrefix(state.phoneStoragePath).trimStart('/')
            if (rel.isBlank()) "/mnt/sdcard" else "/mnt/sdcard/$rel"
        } else if (state.rootfsPath.isNotEmpty() && hostPath.startsWith(state.rootfsPath)) {
            hostPath.removePrefix(state.rootfsPath).ifEmpty { "/" }
        } else {
            hostPath
        }
    }

    fun openTerminalInDir(dirPath: String) {
        viewModelScope.launch {
            if (dirPath.startsWith("content://")) {
                _effects.send(EditorUiEffect.ShowSnackbar("Terminal tidak didukung pada folder SAF"))
                return@launch
            }
            val linuxDir = toLinuxPath(dirPath).replace("\"", "\\\"")
            _effects.send(EditorUiEffect.RunInTerminal(_uiState.value.containerId, "cd \"$linuxDir\""))
        }
    }

    fun copyToClipboard(node: EditorFileNode) {
        if (node.isSaf) {
            viewModelScope.launch { _effects.send(EditorUiEffect.ShowSnackbar("Copy/Paste tidak didukung untuk file SAF")) }
            return
        }
        _uiState.update { it.copy(clipboard = ExplorerClipboard(node, ExplorerClipboardMode.COPY)) }
        viewModelScope.launch {
            _effects.send(EditorUiEffect.ShowSnackbar("Disalin: ${node.name}"))
        }
    }

    fun cutToClipboard(node: EditorFileNode) {
        if (node.isSaf) {
            viewModelScope.launch { _effects.send(EditorUiEffect.ShowSnackbar("Cut/Paste tidak didukung untuk file SAF")) }
            return
        }
        _uiState.update { it.copy(clipboard = ExplorerClipboard(node, ExplorerClipboardMode.CUT)) }
        viewModelScope.launch {
            _effects.send(EditorUiEffect.ShowSnackbar("Siap dipindah: ${node.name}"))
        }
    }

    fun clearClipboard() {
        _uiState.update { it.copy(clipboard = null) }
    }

    fun pasteInto(targetDirPath: String, context: Context? = null) {
        val clip = _uiState.value.clipboard ?: return
        viewModelScope.launch(dispatchers.io) {
            val source = File(clip.node.absolutePath)
            val targetDir = File(targetDirPath)
            if (!source.exists() || !targetDir.isDirectory) {
                _effects.send(EditorUiEffect.ShowSnackbar("Sumber atau folder tujuan tidak valid."))
                return@launch
            }

            val srcCanonical = source.canonicalPath
            val dstCanonical = targetDir.canonicalPath
            if (source.isDirectory && (dstCanonical == srcCanonical || dstCanonical.startsWith("$srcCanonical/"))) {
                _effects.send(EditorUiEffect.ShowSnackbar("Tidak bisa menempel folder ke dalam dirinya sendiri."))
                return@launch
            }

            val dest = resolveUniqueDest(targetDir, source.name)
            runCatching {
                if (clip.mode == ExplorerClipboardMode.CUT) {
                    val moved = source.renameTo(dest)
                    if (!moved) {
                        copyPreservingSymlinks(source.toPath(), dest.toPath())
                        source.deleteRecursively()
                    }
                    closeOrUpdateMovedTabs(source.absolutePath, dest.absolutePath)
                } else {
                    copyPreservingSymlinks(source.toPath(), dest.toPath())
                }
            }.onSuccess {
                if (clip.mode == ExplorerClipboardMode.CUT) {
                    _uiState.update { it.copy(clipboard = null) }
                }
                loadDirectoryLegacy(File(_uiState.value.currentDirPath), context)
                _effects.send(EditorUiEffect.ShowSnackbar("Berhasil ditempel sebagai ${dest.name}"))
            }.onFailure { ex ->
                _effects.send(EditorUiEffect.ShowSnackbar("Gagal menempel: ${ex.message}"))
            }
        }
    }

    private fun loadDirectoryLegacy(dir: File, context: Context? = null) {
        refreshFileList(dir, context)
    }

    fun renameNode(node: EditorFileNode, newName: String, context: Context? = null) {
        if (node.isSaf) {
            viewModelScope.launch { _effects.send(EditorUiEffect.ShowSnackbar("Rename tidak didukung untuk file SAF")) }
            return
        }
        val safeName = newName.trim().replace("/", "_")
        if (safeName.isEmpty() || safeName == node.name) return
        viewModelScope.launch(dispatchers.io) {
            val source = File(node.absolutePath)
            val parent = source.parentFile ?: return@launch
            val dest = File(parent, safeName)
            if (dest.exists()) {
                _effects.send(EditorUiEffect.ShowSnackbar("Nama \"$safeName\" sudah digunakan."))
                return@launch
            }
            if (source.renameTo(dest)) {
                closeOrUpdateMovedTabs(source.absolutePath, dest.absolutePath)
                refreshFileList(parent, context)
                _effects.send(EditorUiEffect.ShowSnackbar("Nama diubah menjadi $safeName"))
            } else {
                _effects.send(EditorUiEffect.ShowSnackbar("Gagal mengganti nama."))
            }
        }
    }

    fun deleteNode(node: EditorFileNode, context: Context? = null) {
        if (node.isSaf) {
            viewModelScope.launch { _effects.send(EditorUiEffect.ShowSnackbar("Delete tidak didukung untuk file SAF langsung")) }
            return
        }
        viewModelScope.launch(dispatchers.io) {
            val target = File(node.absolutePath)
            val ok = if (target.isDirectory) target.deleteRecursively() else target.delete()
            if (ok) {
                _uiState.update { state ->
                    val removedPrefix = "${target.absolutePath}/"
                    val remainingTabs = state.tabs.filterNot {
                        it.filePath == target.absolutePath || it.filePath.startsWith(removedPrefix)
                    }
                    val nextActive = if (state.activeTabPath in remainingTabs.map { t -> t.filePath }) {
                        state.activeTabPath
                    } else {
                        remainingTabs.lastOrNull()?.filePath
                    }
                    state.copy(tabs = remainingTabs, activeTabPath = nextActive)
                }
                refreshFileList(target.parentFile ?: File(_uiState.value.currentDirPath), context)
                _effects.send(EditorUiEffect.ShowSnackbar("${node.name} dihapus."))
            } else {
                _effects.send(EditorUiEffect.ShowSnackbar("Gagal menghapus ${node.name}."))
            }
        }
    }

    fun createFolder(folderName: String, parentDirPath: String = _uiState.value.currentDirPath, context: Context? = null) {
        val safeName = folderName.trim()
        if (safeName.isEmpty()) return
        viewModelScope.launch(dispatchers.io) {
            val dir = File(parentDirPath, safeName)
            if (dir.mkdirs() || dir.exists()) {
                refreshFileList(File(parentDirPath), context)
                _effects.send(EditorUiEffect.ShowSnackbar("Folder $safeName dibuat."))
            } else {
                _effects.send(EditorUiEffect.ShowSnackbar("Gagal membuat folder."))
            }
        }
    }

    fun buildProperties(node: EditorFileNode): FilePropertiesInfo {
        val file = File(node.absolutePath)
        val isDir = file.isDirectory
        val itemCount = if (isDir) file.listFiles()?.size ?: 0 else null
        val size = if (isDir) {
            file.listFiles()?.sumOf { if (it.isFile) it.length() else 0L } ?: 0L
        } else {
            file.length()
        }
        return FilePropertiesInfo(
            name = file.name,
            linuxPath = toLinuxPath(file.absolutePath),
            isDirectory = isDir,
            sizeBytes = size,
            itemCount = itemCount,
            lastModifiedMs = file.lastModified(),
            isReadable = file.canRead(),
            isWritable = file.canWrite(),
            isExecutable = file.canExecute()
        )
    }

    fun toggleExecutable(node: EditorFileNode) {
        viewModelScope.launch(dispatchers.io) {
            val file = File(node.absolutePath)
            if (file.isFile) {
                val next = !file.canExecute()
                file.setExecutable(next, false)
                _effects.send(
                    EditorUiEffect.ShowSnackbar(
                        if (next) "${node.name} kini executable (+x)" else "Izin eksekusi ${node.name} dicabut"
                    )
                )
            }
        }
    }

    private fun closeOrUpdateMovedTabs(oldPath: String, newPath: String) {
        _uiState.update { state ->
            val updatedTabs = state.tabs.map { tab ->
                when {
                    tab.filePath == oldPath -> tab.copy(
                        filePath = newPath,
                        fileName = File(newPath).name
                    )
                    tab.filePath.startsWith("$oldPath/") -> {
                        val suffix = tab.filePath.removePrefix(oldPath)
                        tab.copy(filePath = "$newPath$suffix")
                    }
                    else -> tab
                }
            }
            val updatedActive = state.activeTabPath?.let { active ->
                when {
                    active == oldPath -> newPath
                    active.startsWith("$oldPath/") -> "$newPath${active.removePrefix(oldPath)}"
                    else -> active
                }
            }
            state.copy(tabs = updatedTabs, activeTabPath = updatedActive)
        }
    }

    private fun resolveUniqueDest(targetDir: File, baseName: String): File {
        var candidate = File(targetDir, baseName)
        if (!candidate.exists()) return candidate
        val dotIdx = baseName.lastIndexOf('.')
        val stem = if (dotIdx > 0) baseName.substring(0, dotIdx) else baseName
        val ext = if (dotIdx > 0) baseName.substring(dotIdx) else ""
        var idx = 1
        while (candidate.exists()) {
            candidate = File(targetDir, "${stem}_copy$idx$ext")
            idx++
        }
        return candidate
    }

    private fun copyPreservingSymlinks(source: java.nio.file.Path, target: java.nio.file.Path) {
        if (!java.nio.file.Files.isDirectory(source, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            if (java.nio.file.Files.isSymbolicLink(source)) {
                java.nio.file.Files.createSymbolicLink(target, java.nio.file.Files.readSymbolicLink(source))
            } else {
                java.nio.file.Files.copy(
                    source,
                    target,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    java.nio.file.LinkOption.NOFOLLOW_LINKS
                )
                target.toFile().setExecutable(source.toFile().canExecute(), false)
            }
            return
        }

        java.nio.file.Files.walkFileTree(
            source,
            object : java.nio.file.SimpleFileVisitor<java.nio.file.Path>() {
                override fun preVisitDirectory(
                    dir: java.nio.file.Path,
                    attrs: java.nio.file.attribute.BasicFileAttributes
                ): java.nio.file.FileVisitResult {
                    java.nio.file.Files.createDirectories(target.resolve(source.relativize(dir)))
                    return java.nio.file.FileVisitResult.CONTINUE
                }

                override fun visitFile(
                    file: java.nio.file.Path,
                    attrs: java.nio.file.attribute.BasicFileAttributes
                ): java.nio.file.FileVisitResult {
                    val dest = target.resolve(source.relativize(file))
                    if (java.nio.file.Files.isSymbolicLink(file)) {
                        java.nio.file.Files.createSymbolicLink(dest, java.nio.file.Files.readSymbolicLink(file))
                    } else {
                        java.nio.file.Files.copy(
                            file,
                            dest,
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                            java.nio.file.LinkOption.NOFOLLOW_LINKS
                        )
                        dest.toFile().setExecutable(file.toFile().canExecute(), false)
                    }
                    return java.nio.file.FileVisitResult.CONTINUE
                }
            }
        )
    }

    fun undo(bufferId: Long) {
        if (bufferId < 0) return
        RustEditorBridge.undo(bufferId)
    }

    fun redo(bufferId: Long) {
        if (bufferId < 0) return
        RustEditorBridge.redo(bufferId)
    }

    fun insertText(bufferId: Long, text: String) {
        if (bufferId < 0) return
        val lineCount = RustEditorBridge.getLineCount(bufferId)
        val fullText = RustEditorBridge.getLines(bufferId, 0, lineCount).joinToString("\n")
        RustEditorBridge.applyEdit(bufferId, fullText.length, fullText.length, text)
    }

    companion object {
        fun factory(
            containerId: String?,
            initialFilePath: String?,
            rootfsRepository: RootfsRepository,
            dispatchers: DispatcherProvider,
            configRepository: com.nxc.zooz.container.repository.ConfigRepository? = null,
            prootCommandBuilder: com.nxc.zooz.core.proot.ProotCommandBuilder? = null,
            context: Context? = null
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return EditorViewModel(
                    requestedContainerId = containerId,
                    initialFilePath = initialFilePath,
                    rootfsRepository = rootfsRepository,
                    dispatchers = dispatchers,
                    configRepository = configRepository,
                    prootCommandBuilder = prootCommandBuilder,
                    context = context
                ) as T
            }
        }
    }
}
