package com.nxc.zooz.terminal.ui.screens

import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nxc.zooz.container.model.ProotConfig
import com.nxc.zooz.container.model.RootfsState
import com.nxc.zooz.container.repository.ConfigRepository
import com.nxc.zooz.container.repository.RootfsRepository
import com.nxc.zooz.core.coroutine.DispatcherProvider
import com.nxc.zooz.core.result.AppResult
import com.nxc.zooz.data.nativebridge.NativeEvents
import com.nxc.zooz.data.nativebridge.NativeSessionEvent
import com.nxc.zooz.data.nativebridge.RowState
import com.nxc.zooz.data.nativebridge.TerminalViewportState
import com.nxc.zooz.terminal.domain.usecase.FormatTerminalEnvironmentUseCase
import com.nxc.zooz.terminal.domain.usecase.ManageTerminalSessionUseCase
import com.nxc.zooz.terminal.domain.usecase.ProcessTerminalOutputUseCase
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class TerminalViewModel(
    private val containerId: String,
    private val initialWorkDir: String? = null,
    private val manageSession: ManageTerminalSessionUseCase,
    private val rootfsRepository: RootfsRepository,
    private val configRepository: ConfigRepository,
    private val dispatchers: DispatcherProvider,
    private val formatEnvironmentUseCase: FormatTerminalEnvironmentUseCase = FormatTerminalEnvironmentUseCase(),
    private val processOutputUseCase: ProcessTerminalOutputUseCase = ProcessTerminalOutputUseCase(),
    context: Context? = null
) : ViewModel() {

    private val prefs = context?.getSharedPreferences("zooz_terminal_prefs", Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(
        TerminalUiState(
            showExtraKeys = prefs?.getBoolean("show_extra_keys", true) ?: true
        )
    )
    val uiState: StateFlow<TerminalUiState> = _uiState.asStateFlow()

    private val _effects = Channel<TerminalUiEffect>(Channel.BUFFERED)
    val effects: Flow<TerminalUiEffect> = _effects.receiveAsFlow()

    private val viewportStates = ConcurrentHashMap<String, TerminalViewportState>()
    private val sessionHistoryBuffers = ConcurrentHashMap<String, MutableList<RowState>>()
    private val lastViewportMap = ConcurrentHashMap<String, TerminalViewportState>()

    private fun processViewport(sessionId: String, incoming: TerminalViewportState): TerminalViewportState {
        if (incoming.scrollbackLinesCount > 0 && incoming.lines.size > incoming.rows) {
            lastViewportMap[sessionId] = incoming
            return incoming
        }

        val history = sessionHistoryBuffers.getOrPut(sessionId) { mutableListOf() }
        val prev = lastViewportMap[sessionId]

        if (prev != null && prev.rows == incoming.rows && prev.cols == incoming.cols) {
            val prevLines = prev.lines
            val incLines = incoming.lines
            val rows = incoming.rows

            var scrollCount = 0
            for (k in 1..rows) {
                var matches = true
                for (r in k until rows) {
                    if (prevLines[r] != incLines[r - k]) {
                        matches = false
                        break
                    }
                }
                if (matches) {
                    scrollCount = k
                    break
                }
            }

            if (scrollCount > 0) {
                for (i in 0 until scrollCount) {
                    if (i < prevLines.size) {
                        history.add(prevLines[i])
                        if (history.size > 3000) {
                            history.removeAt(0)
                        }
                    }
                }
            }
        }

        lastViewportMap[sessionId] = incoming

        val combinedLines = history.toList() + incoming.lines
        return incoming.copy(
            lines = combinedLines,
            scrollbackLinesCount = history.size
        )
    }

    private var lastCols: Int = 80
    private var lastRows: Int = 24

    private var currentRootfsState: RootfsState = RootfsState.NotInstalled
    private var currentProotConfig: ProotConfig = ProotConfig()

    init {
        viewModelScope.launch(dispatchers.io) {
            NativeEvents.events.collect { event ->
                when (event) {
                    is NativeSessionEvent.ViewportUpdated -> {
                        val processed = processViewport(event.sessionId, event.viewportState)
                        viewportStates[event.sessionId] = processed
                        if (event.sessionId == _uiState.value.activeSessionId) {
                            _uiState.update { it.copy(activeViewportState = processed, isDataTransferring = true) }
                            viewModelScope.launch {
                                delay(1000)
                                _uiState.update { it.copy(isDataTransferring = false) }
                            }
                        }
                    }
                    is NativeSessionEvent.SessionClosed -> {
                        viewportStates.remove(event.sessionId)
                        sessionHistoryBuffers.remove(event.sessionId)
                        lastViewportMap.remove(event.sessionId)
                        val msg = "[ERROR] Sesi ${event.sessionId.take(8)} ditutup oleh sistem/native."
                        appendErrorLog(msg)
                        manageSession.closeSession(event.sessionId, force = true)
                    }
                    is NativeSessionEvent.DiagnosticLog -> {
                        val logLine = processOutputUseCase.formatDiagnosticPrefix(event.level, event.tag, event.message)
                        appendErrorLog(logLine)
                    }
                }
            }
        }

        viewModelScope.launch(dispatchers.io) {
            val container = rootfsRepository.getContainer(containerId)
            val isReady = container != null && File(container.rootfsPath).exists()
            if (!isReady) {
                _uiState.update { it.copy(rootfsMissing = true) }
                appendErrorLog("[WARN] Rootfs untuk kontainer $containerId belum terpasang.")
            } else {
                currentRootfsState = RootfsState.Ready(
                    distroName = container.name,
                    arch = container.architecture,
                    rootfsPath = container.rootfsPath,
                    sizeBytes = 0L
                )
                _uiState.update {
                    it.copy(
                        rootfsMissing = false,
                        environmentText = formatEnvironmentUseCase(currentRootfsState, currentProotConfig)
                    )
                }

                val containerSessions = manageSession.sessions.value.filter { it.containerId == containerId }
                if (containerSessions.isEmpty() && !_uiState.value.isCreatingSession) {
                    createNewSession(workDir = initialWorkDir)
                } else if (containerSessions.isNotEmpty()) {
                    if (initialWorkDir != null) {
                        createNewSession(workDir = initialWorkDir)
                    } else {
                        val currentActive = manageSession.activeSessionId.value
                        val targetId = containerSessions.firstOrNull { it.sessionId == currentActive }?.sessionId
                            ?: containerSessions.first().sessionId
                        manageSession.selectSession(targetId)
                        manageSession.resizeSession(targetId, lastCols, lastRows, 0, 0)
                    }
                }
            }
        }

        viewModelScope.launch {
            configRepository.prootConfig.collect { prootConfig ->
                currentProotConfig = prootConfig
                val envText = formatEnvironmentUseCase(currentRootfsState, currentProotConfig)
                _uiState.update { state ->
                    state.copy(environmentText = envText)
                }
            }
        }

        viewModelScope.launch(dispatchers.io) {
            while (isActive) {
                val activePids = manageSession.getActiveSessionPids()
                val ramLabel = com.nxc.zooz.core.system.MemoryMonitor.getTotalUsedRamLabel(activePids)
                _uiState.update { it.copy(ramUsageText = ramLabel) }
                delay(2500L)
            }
        }

        viewModelScope.launch {
            combine(
                manageSession.sessions,
                manageSession.activeSessionId
            ) { allSessions, activeId ->
                allSessions to activeId
            }.collect { (allSessions, activeId) ->
                val sessionList = allSessions.filter { it.containerId == containerId }
                val resolvedActiveId = activeId?.takeIf { id -> sessionList.any { it.sessionId == id } }
                    ?: sessionList.firstOrNull()?.sessionId
                val activeSession = sessionList.find { it.sessionId == resolvedActiveId }
                val activeViewport = if (activeSession != null) {
                    val parsed = TerminalViewportState.parseFromAnsi(
                        rawText = activeSession.outputText,
                        cols = lastCols,
                        rows = lastRows
                    )
                    if (resolvedActiveId != null) {
                        viewportStates[resolvedActiveId] = parsed
                    }
                    parsed
                } else {
                    resolvedActiveId?.let { viewportStates[it] }
                }

                _uiState.update { state ->
                    state.copy(
                        sessions = sessionList,
                        activeSessionId = resolvedActiveId,
                        activeViewportState = activeViewport
                    )
                }
            }
        }
    }

    private fun appendErrorLog(logLine: String) {
        _uiState.update { state ->
            val updated = state.errorLogs + logLine
            state.copy(errorLogs = updated)
        }
    }

    fun clearErrorLogs() {
        _uiState.update { it.copy(errorLogs = emptyList()) }
    }

    fun setDiagnosticsSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isDiagnosticsSheetOpen = open) }
    }

    fun createNewSession(title: String? = null, workDir: String? = null) {
        if (_uiState.value.isCreatingSession) return
        _uiState.update { it.copy(isCreatingSession = true) }

        val sessionTitle = title ?: workDir?.let { File(it).name.ifEmpty { null } }

        viewModelScope.launch(dispatchers.io) {
            when (val res = manageSession.createSession(
                containerId = containerId,
                title = sessionTitle,
                cols = lastCols,
                rows = lastRows
            )) {
                is AppResult.Success -> {
                    val sId = res.data.sessionId
                    val initialViewport = TerminalViewportState.parseFromAnsi(
                        rawText = res.data.outputText,
                        cols = lastCols,
                        rows = lastRows
                    )
                    viewportStates[sId] = initialViewport

                    _uiState.update {
                        it.copy(
                            isCreatingSession = false,
                            activeSessionId = sId,
                            activeViewportState = initialViewport
                        )
                    }

                    if (!workDir.isNullOrBlank()) {
                        delay(350L)
                        val escapedPath = workDir.replace("'", "'\\''")
                        manageSession.sendInput(sId, "cd '$escapedPath'\n")
                    }
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(isCreatingSession = false) }
                    appendErrorLog("[ERROR] Gagal membuat sesi: ${res.message}")
                    _effects.send(TerminalUiEffect.ShowSnackbar(res.message))
                }
                is AppResult.Progress -> Unit
            }
        }
    }

    fun selectSession(sessionId: String) {
        manageSession.selectSession(sessionId)
    }

    fun closeActiveSession() {
        val activeId = _uiState.value.activeSessionId ?: return
        requestCloseSession(activeId)
    }

    fun requestCloseSession(sessionId: String) {
        val title = _uiState.value.sessions.find { it.sessionId == sessionId }?.title ?: sessionId
        _uiState.update { it.copy(confirmDialogState = TerminalConfirmDialogState.CloseSession(sessionId, title)) }
    }

    fun closeSession(sessionId: String) {
        requestCloseSession(sessionId)
    }

    private fun executeCloseSession(sessionId: String) {
        viewModelScope.launch(dispatchers.io) {
            manageSession.closeSession(sessionId, force = false)
        }
    }

    fun sendInput(text: String) {
        val activeId = _uiState.value.activeSessionId ?: return
        viewModelScope.launch(dispatchers.io) {
            manageSession.sendInput(activeId, text)
        }
    }

    fun sendRawBytes(bytes: ByteArray) {
        val activeId = _uiState.value.activeSessionId ?: return
        viewModelScope.launch(dispatchers.io) {
            manageSession.sendRawBytes(activeId, bytes)
        }
    }

    fun resizeTerminal(cols: Int, rows: Int, xpixel: Int = 0, ypixel: Int = 0) {
        lastCols = cols
        lastRows = rows
        val activeId = _uiState.value.activeSessionId ?: return
        viewModelScope.launch(dispatchers.io) {
            manageSession.resizeSession(activeId, cols, rows, xpixel, ypixel)
        }
    }

    fun onGridSizeChanged(cols: Int, rows: Int, widthPx: Float, heightPx: Float) {
        resizeTerminal(cols, rows, widthPx.toInt(), heightPx.toInt())
    }

    fun adjustFontSize(delta: Float) {
        _uiState.update { it.copy(fontSizeSp = (it.fontSizeSp + delta).coerceIn(8f, 24f)) }
    }

    fun sendLiteral(text: String) {
        sendInput(text)
    }

    fun sendBackspace() {
        sendInput("\u007f")
    }

    fun showSnackbar(message: String) {
        viewModelScope.launch {
            _effects.send(TerminalUiEffect.ShowSnackbar(message))
        }
    }

    fun toggleCtrl() {
        _uiState.update { it.copy(ctrlActive = !it.ctrlActive) }
    }

    fun resetCtrl() {
        _uiState.update { it.copy(ctrlActive = false) }
    }

    fun toggleAlt() {
        _uiState.update { it.copy(altActive = !it.altActive) }
    }

    fun resetAlt() {
        _uiState.update { it.copy(altActive = false) }
    }

    fun sendEscape() {
        sendInput("\u001b")
    }

    fun sendTab() {
        sendInput("\t")
    }

    fun sendArrowUp() {
        sendInput("\u001b[A")
    }

    fun sendArrowDown() {
        sendInput("\u001b[B")
    }

    fun sendArrowRight() {
        sendInput("\u001b[C")
    }

    fun sendArrowLeft() {
        sendInput("\u001b[D")
    }

    fun pasteFromClipboard(clipboardManager: androidx.compose.ui.platform.ClipboardManager) {
        val text = clipboardManager.getText()?.text
        if (!text.isNullOrEmpty()) {
            sendInput(text)
        }
    }

    fun requestConfirmBack() {
        _uiState.update { it.copy(confirmDialogState = TerminalConfirmDialogState.ConfirmBack) }
    }

    fun clearActiveOutput() {
        val activeId = _uiState.value.activeSessionId ?: return
        manageSession.clearOutput(activeId)
        _uiState.update { it.copy(activeViewportState = null) }
    }

    fun copyActiveOutputToClipboard() {
        val viewport = _uiState.value.activeViewportState
        viewModelScope.launch {
            val formattedText = processOutputUseCase.formatViewportToText(viewport)
            if (formattedText == null) {
                _effects.send(TerminalUiEffect.ShowSnackbar("Output terminal kosong."))
            } else {
                _effects.send(TerminalUiEffect.CopyToClipboard(formattedText))
            }
        }
    }

    fun copyActiveOutput() {
        copyActiveOutputToClipboard()
    }

    fun exportActiveLogs() {
        val viewport = _uiState.value.activeViewportState
        viewModelScope.launch {
            val logs = processOutputUseCase.formatViewportToExportLogs(viewport)
            if (logs == null) {
                _effects.send(TerminalUiEffect.ShowSnackbar("Tidak ada log untuk diekspor."))
            } else {
                _effects.send(TerminalUiEffect.ExportLogs(logs))
                _effects.send(TerminalUiEffect.ShowSnackbar("Log sesi berhasil diekspor."))
            }
        }
    }

    fun openWizard() {
        viewModelScope.launch {
            _effects.send(TerminalUiEffect.NavigateToWizard)
        }
    }

    fun toggleMoreAction(expanded: Boolean) {
        _uiState.update { it.copy(isMoreActionExpanded = expanded) }
    }

    fun toggleSearch() {
        _uiState.update { it.copy(isSearchActive = !it.isSearchActive, searchQuery = "") }
    }

    fun updateSearchQuery(query: String) {
        val viewport = _uiState.value.activeViewportState
        val matches = processOutputUseCase.countSearchMatches(viewport, query)
        _uiState.update {
            it.copy(
                searchQuery = query,
                searchTotalMatches = matches,
                searchMatchIndex = 0
            )
        }
    }

    fun nextSearchMatch() {
        val total = _uiState.value.searchTotalMatches
        if (total > 0) {
            _uiState.update { it.copy(searchMatchIndex = (it.searchMatchIndex + 1) % total) }
        }
    }

    fun prevSearchMatch() {
        val total = _uiState.value.searchTotalMatches
        if (total > 0) {
            _uiState.update { it.copy(searchMatchIndex = (it.searchMatchIndex - 1 + total) % total) }
        }
    }

    fun toggleExtraKeys() {
        val newValue = !_uiState.value.showExtraKeys
        prefs?.edit()?.putBoolean("show_extra_keys", newValue)?.apply()
        _uiState.update { state ->
            state.copy(
                showExtraKeys = newValue,
                ctrlActive = if (!newValue) false else state.ctrlActive,
                altActive = if (!newValue) false else state.altActive
            )
        }
    }

    fun toggleKeepScreenOn() {
        _uiState.update { it.copy(keepScreenOn = !it.keepScreenOn) }
    }

    fun setSessionManagerSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isSessionManagerSheetOpen = open) }
    }

    fun setQuickSettingsSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isQuickSettingsSheetOpen = open) }
    }

    fun requestResetSession() {
        _uiState.update { it.copy(confirmDialogState = TerminalConfirmDialogState.ResetTerminal) }
    }

    fun dismissConfirmDialog() {
        _uiState.update { it.copy(confirmDialogState = null) }
    }

    fun confirmDialogAction() {
        when (val state = _uiState.value.confirmDialogState) {
            is TerminalConfirmDialogState.CloseSession -> {
                executeCloseSession(state.sessionId)
                dismissConfirmDialog()
            }
            is TerminalConfirmDialogState.ResetTerminal -> {
                clearActiveOutput()
                dismissConfirmDialog()
            }
            is TerminalConfirmDialogState.ConfirmBack -> {
                dismissConfirmDialog()
                viewModelScope.launch {
                    delay(120)
                    _effects.send(TerminalUiEffect.NavigateBack)
                }
            }
            is TerminalConfirmDialogState.Custom -> {
                state.onConfirm()
                dismissConfirmDialog()
            }
            null -> {
                dismissConfirmDialog()
            }
        }
    }

    companion object {
        fun factory(
            containerId: String,
            initialWorkDir: String? = null,
            manageSession: ManageTerminalSessionUseCase,
            rootfsRepository: RootfsRepository,
            configRepository: ConfigRepository,
            dispatchers: DispatcherProvider,
            context: Context? = null
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return TerminalViewModel(
                    containerId = containerId,
                    initialWorkDir = initialWorkDir,
                    manageSession = manageSession,
                    rootfsRepository = rootfsRepository,
                    configRepository = configRepository,
                    dispatchers = dispatchers,
                    context = context
                ) as T
            }
        }
    }
}
