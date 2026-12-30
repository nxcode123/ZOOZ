package com.nxc.zooz.terminal.ui.screens

import android.view.WindowManager
import com.nxc.zooz.core.common.findActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nxc.zooz.terminal.domain.model.SessionStatus
import com.nxc.zooz.terminal.ui.components.status.RootfsMissingBanner
import com.nxc.zooz.terminal.ui.components.bars.TerminalBottomBar
import com.nxc.zooz.terminal.ui.components.input.TerminalExtraKeysBar
import com.nxc.zooz.terminal.ui.components.input.TerminalPos
import com.nxc.zooz.terminal.ui.components.bars.TerminalSearchBar
import com.nxc.zooz.terminal.ui.components.bars.TerminalTopBar
import com.nxc.zooz.terminal.ui.components.viewport.TerminalViewport
import com.nxc.zooz.terminal.ui.dialogs.TerminalConfirmDialog
import com.nxc.zooz.terminal.ui.sheets.SessionManagerSheet
import com.nxc.zooz.terminal.ui.sheets.TerminalDiagnosticsSheet
import com.nxc.zooz.terminal.ui.sheets.TerminalQuickSettingsSheet
import kotlin.math.min

@Composable
fun TerminalRoute(
    viewModel: TerminalViewModel,
    onBack: () -> Unit,
    onOpenWizard: () -> Unit,
    onOpenSettings: (containerId: String) -> Unit,
    onOpenEditor: () -> Unit = {},
    onOpenBrowser: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    TerminalScreen(
        viewModel = viewModel,
        onBack = onBack,
        onOpenWizard = onOpenWizard,
        onOpenSettings = onOpenSettings,
        onOpenEditor = onOpenEditor,
        onOpenBrowser = onOpenBrowser,
        modifier = modifier
    )
}

@Composable
fun TerminalScreen(
    viewModel: TerminalViewModel,
    onBack: () -> Unit,
    onOpenWizard: () -> Unit,
    onOpenSettings: (containerId: String) -> Unit,
    onOpenEditor: () -> Unit = {},
    onOpenBrowser: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    val safeBack = remember(keyboardController, focusManager, onBack) {
        {
            keyboardController?.hide()
            focusManager.clearFocus()
            onBack()
        }
    }

    var selectionStart by remember { mutableStateOf<TerminalPos?>(null) }
    var selectionEnd by remember { mutableStateOf<TerminalPos?>(null) }

    val clearSelection = remember {
        {
            selectionStart = null
            selectionEnd = null
        }
    }

    DisposableEffect(Unit) {
        val window = context.findActivity()?.window
        window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {}
    }

    DisposableEffect(uiState.keepScreenOn) {
        val window = context.findActivity()?.window
        if (uiState.keepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is TerminalUiEffect.ShowSnackbar -> {
                    snackbarHostState.showSnackbar(effect.message)
                }
                is TerminalUiEffect.CopyToClipboard -> {
                    clipboardManager.setText(AnnotatedString(effect.text))
                    snackbarHostState.showSnackbar("Disalin ke clipboard.")
                }
                is TerminalUiEffect.NavigateToWizard -> onOpenWizard()
                is TerminalUiEffect.NavigateBack -> safeBack()
                is TerminalUiEffect.ExportLogs -> {
                    val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(android.content.Intent.EXTRA_SUBJECT, "ZOOZ Terminal Log Output")
                        putExtra(android.content.Intent.EXTRA_TEXT, effect.text)
                    }
                    val shareIntent = android.content.Intent.createChooser(sendIntent, "Ekspor Log Terminal")
                    context.startActivity(shareIntent)
                }
            }
        }
    }

    BackHandler {
        if (selectionStart != null || selectionEnd != null) {
            clearSelection()
        } else if (uiState.isSearchActive) {
            viewModel.toggleSearch()
        } else if (uiState.isSessionManagerSheetOpen) {
            viewModel.setSessionManagerSheetOpen(false)
        } else if (uiState.isQuickSettingsSheetOpen) {
            viewModel.setQuickSettingsSheetOpen(false)
        } else if (uiState.isDiagnosticsSheetOpen) {
            viewModel.setDiagnosticsSheetOpen(false)
        } else {
            safeBack()
        }
    }

    TerminalConfirmDialog(
        state = uiState.confirmDialogState,
        onDismiss = { viewModel.dismissConfirmDialog() },
        onConfirm = { viewModel.confirmDialogAction() }
    )

    SessionManagerSheet(
        isOpen = uiState.isSessionManagerSheetOpen,
        onDismiss = { viewModel.setSessionManagerSheetOpen(false) },
        sessions = uiState.sessions,
        activeSessionId = uiState.activeSessionId,
        onSelectSession = { viewModel.selectSession(it) },
        onCloseSession = { viewModel.requestCloseSession(it) },
        onCreateSession = { viewModel.createNewSession() }
    )

    TerminalQuickSettingsSheet(
        isOpen = uiState.isQuickSettingsSheetOpen,
        onDismiss = { viewModel.setQuickSettingsSheetOpen(false) },
        fontSizeSp = uiState.fontSizeSp,
        onAdjustFontSize = { viewModel.adjustFontSize(it) },
        keepScreenOn = uiState.keepScreenOn,
        onToggleKeepScreenOn = { viewModel.toggleKeepScreenOn() },
        isExtraKeysVisible = uiState.isExtraKeysVisible,
        onToggleExtraKeys = { viewModel.toggleExtraKeys() },
        onResetSession = { viewModel.requestResetSession() }
    )

    TerminalDiagnosticsSheet(
        isOpen = uiState.isDiagnosticsSheetOpen,
        onDismiss = { viewModel.setDiagnosticsSheetOpen(false) },
        errorLogs = uiState.errorLogs,
        onClearLogs = { viewModel.clearErrorLogs() }
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = Color(0xFF070B12),
        contentWindowInsets = WindowInsets.statusBars
            .union(WindowInsets.navigationBars)
            .union(WindowInsets.ime),
        topBar = {
            Column {
                TerminalTopBar(
                    activeSession = uiState.activeSession,
                    sessionCount = uiState.sessions.size,
                    isDataTransferring = uiState.isDataTransferring,
                    onBack = { safeBack() },
                    onOpenSessionManager = { viewModel.setSessionManagerSheetOpen(true) },
                    onNewSession = { viewModel.createNewSession() },
                    onToggleSearch = { viewModel.toggleSearch() },
                    isMoreActionExpanded = uiState.isMoreActionExpanded,
                    onToggleMoreAction = { viewModel.toggleMoreAction(it) },
                    onClearOutput = { viewModel.clearActiveOutput() },
                    onCopyOutput = { viewModel.copyActiveOutputToClipboard() },
                    onExportLogs = { viewModel.exportActiveLogs() },
                    onResetSession = { viewModel.requestResetSession() },
                    onOpenQuickSettings = { viewModel.setQuickSettingsSheetOpen(true) },
                    onOpenSettings = {
                        val active = uiState.activeSession
                        if (active != null && active.containerId.isNotBlank()) {
                            onOpenSettings(active.containerId)
                        } else {
                            viewModel.showSnackbar("Sesi tidak memiliki containerId valid.")
                        }
                    },
                    onOpenEditor = onOpenEditor,
                    onOpenBrowser = onOpenBrowser,
                    onSelectText = {
                        val vp = uiState.activeViewportState
                        if (vp != null && vp.lines.isNotEmpty()) {
                            val rows = vp.rows
                            val cols = vp.cols
                            val totalLines = vp.lines.size
                            val bottomStart = (totalLines - rows).coerceAtLeast(0)
                            selectionStart = TerminalPos(bottomStart, 0)
                            selectionEnd = TerminalPos(bottomStart + min(3, rows - 1), min(cols - 1, 20))
                        }
                    },
                    showExtraKeys = uiState.showExtraKeys,
                    onToggleExtraKeys = { viewModel.toggleExtraKeys() }
                )

                AnimatedVisibility(
                    visible = uiState.isSearchActive,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    TerminalSearchBar(
                        query = uiState.searchQuery,
                        onQueryChange = { viewModel.updateSearchQuery(it) },
                        matchIndex = uiState.searchMatchIndex,
                        totalMatches = uiState.searchTotalMatches,
                        onNextMatch = { viewModel.nextSearchMatch() },
                        onPrevMatch = { viewModel.prevSearchMatch() },
                        onClose = { viewModel.toggleSearch() }
                    )
                }
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.ime)
            ) {
                AnimatedVisibility(
                    visible = uiState.showExtraKeys,
                    enter = expandVertically(tween(180)) + fadeIn(tween(150)),
                    exit = shrinkVertically(tween(180)) + fadeOut(tween(150))
                ) {
                    TerminalExtraKeysBar(
                        ctrlActive = uiState.ctrlActive,
                        altActive = uiState.altActive,
                        onToggleCtrl = { viewModel.toggleCtrl() },
                        onToggleAlt = { viewModel.toggleAlt() },
                        onKeyClick = { key ->
                            when (key) {
                                "ESC" -> viewModel.sendEscape()
                                "TAB" -> viewModel.sendTab()
                                "↑" -> viewModel.sendArrowUp()
                                "↓" -> viewModel.sendArrowDown()
                                "←" -> viewModel.sendArrowLeft()
                                "→" -> viewModel.sendArrowRight()
                                "CTRL_C" -> viewModel.sendInput("\u0003")
                                "CTRL_D" -> viewModel.sendInput("\u0004")
                                "CTRL_Z" -> viewModel.sendInput("\u001A")
                                "CTRL_L" -> viewModel.sendInput("\u000C")
                                "PgUp" -> viewModel.sendInput("\u001b[5~")
                                "PgDn" -> viewModel.sendInput("\u001b[6~")
                                "Home" -> viewModel.sendInput("\u001b[H")
                                "End" -> viewModel.sendInput("\u001b[F")
                                else -> viewModel.sendInput(key)
                            }
                        }
                    )
                }

                TerminalBottomBar(
                    statusText = when (uiState.activeSession?.status) {
                        SessionStatus.STARTING -> "Memulai PTY PRoot..."
                        SessionStatus.RUNNING -> "Aktif (PID ${uiState.activeSessionId?.take(8) ?: "-"})"
                        SessionStatus.STOPPED -> "Sesi Dihentikan"
                        SessionStatus.EXITED -> "Proses Keluar (${uiState.activeSession?.exitCode ?: 0})"
                        SessionStatus.ERROR -> "Error Sesi"
                        null -> "Siap"
                    },
                    environmentText = uiState.environmentText,
                    ramUsageText = uiState.ramUsageText,
                    isStarting = uiState.activeSession?.status == SessionStatus.STARTING,
                    isDataTransferring = uiState.isDataTransferring
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (uiState.rootfsMissing) {
                RootfsMissingBanner(
                    onOpenWizard = onOpenWizard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                )
            }

            TerminalViewport(
                viewportState = uiState.activeViewportState,
                fontSizeSp = uiState.fontSizeSp,
                onGridSizeChanged = { cols, rows, wPx, hPx ->
                    viewModel.onGridSizeChanged(cols, rows, wPx, hPx)
                },
                onZoomFont = { deltaSp ->
                    viewModel.adjustFontSize(deltaSp)
                },
                onSendInput = { input ->
                    viewModel.sendInput(input)
                },
                onSendBackspace = { viewModel.sendBackspace() },
                onShowSnackbar = { viewModel.showSnackbar(it) },
                selectionStart = selectionStart,
                selectionEnd = selectionEnd,
                onSelectionChanged = { start, end ->
                    selectionStart = start
                    selectionEnd = end
                },
                ctrlActive = uiState.ctrlActive,
                altActive = uiState.altActive,
                onResetCtrl = { viewModel.resetCtrl() },
                onResetAlt = { viewModel.resetAlt() },
                modifier = Modifier.weight(1f)
            )
        }
    }
}
