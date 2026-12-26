package com.nxc.zooz.terminal.ui.screens

import com.nxc.zooz.data.nativebridge.TerminalViewportState
import com.nxc.zooz.terminal.domain.model.TerminalSessionState

sealed interface TerminalConfirmDialogState {
    data class CloseSession(val sessionId: String, val sessionTitle: String) : TerminalConfirmDialogState
    data object ResetTerminal : TerminalConfirmDialogState
    data object ConfirmBack : TerminalConfirmDialogState
    data class Custom(val title: String, val message: String, val onConfirm: () -> Unit) : TerminalConfirmDialogState
}

data class TerminalUiState(
    val sessions: List<TerminalSessionState> = emptyList(),
    val activeSessionId: String? = null,
    val activeViewportState: TerminalViewportState? = null,
    val commandInput: String = "",
    val commandHistory: List<String> = emptyList(),
    val historyIndex: Int = -1,
    val fontSizeSp: Float = 13f,
    val ctrlActive: Boolean = false,
    val altActive: Boolean = false,
    val isCreatingSession: Boolean = false,
    val rootfsMissing: Boolean = false,
    val environmentText: String = "Ubuntu/24/proot/2026",
    val isMoreActionExpanded: Boolean = false,
    val isSearchActive: Boolean = false,
    val searchQuery: String = "",
    val searchMatchIndex: Int = 0,
    val searchTotalMatches: Int = 0,
    val showExtraKeys: Boolean = true,
    val isCommandBarVisible: Boolean = true,
    val isSessionManagerSheetOpen: Boolean = false,
    val isQuickSettingsSheetOpen: Boolean = false,
    val isDiagnosticsSheetOpen: Boolean = false,
    val errorLogs: List<String> = emptyList(),
    val confirmDialogState: TerminalConfirmDialogState? = null,
    val keepScreenOn: Boolean = true,
    val colorSchemeId: String = "default",
    val isDataTransferring: Boolean = false,
    val ramUsageText: String = "-- MB"
) {
    val isExtraKeysVisible: Boolean
        get() = showExtraKeys

    val activeSession: TerminalSessionState?
        get() = sessions.find { it.sessionId == activeSessionId }
}

sealed interface TerminalUiEffect {
    data class ShowSnackbar(val message: String) : TerminalUiEffect
    data class CopyToClipboard(val text: String) : TerminalUiEffect
    data object NavigateToWizard : TerminalUiEffect
    data object NavigateBack : TerminalUiEffect
    data class ExportLogs(val text: String) : TerminalUiEffect
}
