package com.nxc.zooz.editor.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.WrapText
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nxc.zooz.editor.storage.EditorSettingsStore
import com.nxc.zooz.editor.model.*
import com.nxc.zooz.editor.ui.components.ExplorerSidebar
import com.nxc.zooz.editor.ui.components.ZoozCodeEditor
import com.nxc.zooz.editor.ui.dialogs.*
import com.nxc.zooz.editor.ui.dialogs.UnsavedChangesExitDialog
import com.nxc.zooz.editor.ui.sheets.OpenTabsSheet
import com.nxc.zooz.editor.ui.sheets.EditorCustomizationSheet
import com.nxc.zooz.editor.theme.EditorThemeModel
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    viewModel: EditorViewModel,
    onBack: () -> Unit,
    onOpenTerminalHere: (linuxPath: String) -> Unit,
    onRunInTerminal: (containerId: String, command: String) -> Unit,
    onOpenTerminal: () -> Unit = {},
    onOpenBrowser: () -> Unit = {},
    onOpenEditorSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current

    val editorSettings by EditorSettingsStore.getInstance(context).settingsState.collectAsStateWithLifecycle()
    val currentTheme = remember(editorSettings.themeId) {
        EditorThemeModel.find(context, editorSettings.themeId)
    }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var newFileName by remember { mutableStateOf("") }
    var newFolderName by remember { mutableStateOf("") }
    var showExitDialog by remember { mutableStateOf(false) }
    var showGoToLineDialog by remember { mutableStateOf(false) }
    var currentLine by remember { mutableStateOf(1) }
    var currentCol by remember { mutableStateOf(1) }

    val handleExitRequest: () -> Unit = {
        keyboardController?.hide()
        focusManager.clearFocus()
        val hasUnsavedChanges = uiState.tabs.any { it.isDirty }
        if (!hasUnsavedChanges) {
            onBack()
        } else {
            showExitDialog = true
        }
    }

    // Dialog states for context menu actions
    var contextMenuNode by remember { mutableStateOf<EditorFileNode?>(null) }
    var showContextMenu by remember { mutableStateOf(false) }

    var showRenameDialog by remember { mutableStateOf(false) }
    var renameInput by remember { mutableStateOf("") }

    var showDeleteDialog by remember { mutableStateOf(false) }

    var showPropertiesDialog by remember { mutableStateOf(false) }
    var propertiesInfo by remember { mutableStateOf<FilePropertiesInfo?>(null) }

    var showTabsSheet by remember { mutableStateOf(false) }
    var showCustomizationSheet by remember { mutableStateOf(false) }

    var showFindBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var matchCase by remember { mutableStateOf(false) }
    var searchMatches by remember { mutableStateOf<List<SearchMatch>>(emptyList()) }
    var currentMatchIndex by remember { mutableStateOf(0) }

    val handleCursorOrTextChange: (Int, Int, String, Int) -> Unit = { line, col, _, _ ->
        currentLine = line + 1
        currentCol = col + 1
    }

    LaunchedEffect(searchQuery, matchCase, uiState.activeTab?.bufferId) {
        val bufferId = uiState.activeTab?.bufferId ?: -1L
        if (searchQuery.isBlank() || bufferId < 0) {
            searchMatches = emptyList()
            currentMatchIndex = 0
        } else {
            delay(150)
            val matches = withContext(Dispatchers.Default) {
                com.nxc.zooz.editor.bridge.RustEditorBridge.search(bufferId, searchQuery, matchCase)
            }
            searchMatches = matches
            currentMatchIndex = 0
        }
    }

    // Keep Screen On
    val localView = LocalView.current
    DisposableEffect(localView, editorSettings.keepScreenOn) {
        localView.keepScreenOn = editorSettings.keepScreenOn
        onDispose {
            localView.keepScreenOn = false
        }
    }

    // Auto-Save ON_PAUSE observer
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, editorSettings.autoSaveMode) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                if (editorSettings.autoSaveMode == AutoSaveMode.ON_TAB_OR_PAUSE) {
                    viewModel.saveActiveFile(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Refresh file list when showHiddenFiles changes
    LaunchedEffect(editorSettings.showHiddenFiles) {
        viewModel.refreshCurrentDirectory(context)
    }

    // Collect effects from ViewModel
    LaunchedEffect(viewModel) {
        viewModel.effects.collectLatest { effect ->
            when (effect) {
                is EditorUiEffect.ShowSnackbar -> {
                    snackbarHostState.showSnackbar(effect.message)
                }
                is EditorUiEffect.RunInTerminal -> {
                    onRunInTerminal(effect.containerId, effect.command)
                }
            }
        }
    }

    // Media mount/unmount listener for USB OTG
    DisposableEffect(context) {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_MEDIA_MOUNTED)
            addAction(Intent.ACTION_MEDIA_UNMOUNTED)
            addAction(Intent.ACTION_MEDIA_EJECT)
            addDataScheme("file")
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                viewModel.refreshOtgVolumes(c)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        viewModel.refreshOtgVolumes(context)
        onDispose {
            context.unregisterReceiver(receiver)
        }
    }

    val safLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (e: Exception) {
                e.printStackTrace()
            }
            viewModel.setSafTreeUri(context, uri)
        }
    }

    BackHandler {
        handleExitRequest()
    }

    if (uiState.pendingBinaryFileNode != null) {
        BinaryFileDialog(
            node = uiState.pendingBinaryFileNode,
            onDismiss = { viewModel.dismissBinaryPrompt() },
            onForceOpen = { viewModel.forceOpenPendingBinary(context) }
        )
    }

    if (showGoToLineDialog) {
        GoToLineDialog(
            initialLine = currentLine,
            onDismiss = { showGoToLineDialog = false },
            onGoToLine = { targetLine ->
                showGoToLineDialog = false
            }
        )
    }

    if (showExitDialog) {
        UnsavedChangesExitDialog(
            onDismiss = { showExitDialog = false },
            onDiscardAndExit = {
                showExitDialog = false
                onBack()
            },
            onSaveAndExit = {
                showExitDialog = false
                viewModel.saveAllDirtyTabs(context) {
                    onBack()
                }
            }
        )
    }

    if (showCreateDialog) {
        CreateFileDialog(
            fileName = newFileName,
            onValueChange = { newFileName = it },
            onDismiss = {
                newFileName = ""
                showCreateDialog = false
            },
            onCreate = {
                if (newFileName.isNotBlank()) {
                    viewModel.createNewFile(context, newFileName)
                    newFileName = ""
                    showCreateDialog = false
                }
            }
        )
    }

    if (showCreateFolderDialog) {
        CreateFolderDialog(
            folderName = newFolderName,
            onValueChange = { newFolderName = it },
            onDismiss = {
                newFolderName = ""
                showCreateFolderDialog = false
            },
            onCreate = {
                if (newFolderName.isNotBlank()) {
                    viewModel.createFolder(newFolderName, context = context)
                    newFolderName = ""
                    showCreateFolderDialog = false
                }
            }
        )
    }

    if (showRenameDialog && contextMenuNode != null) {
        RenameDialog(
            node = contextMenuNode,
            renameInput = renameInput,
            onValueChange = { renameInput = it },
            onDismiss = { showRenameDialog = false },
            onSave = {
                if (renameInput.isNotBlank() && contextMenuNode != null) {
                    viewModel.renameNode(contextMenuNode!!, renameInput, context)
                    showRenameDialog = false
                }
            }
        )
    }

    if (showDeleteDialog && contextMenuNode != null) {
        DeleteDialog(
            node = contextMenuNode,
            onDismiss = { showDeleteDialog = false },
            onDelete = {
                contextMenuNode?.let { viewModel.deleteNode(it, context) }
                showDeleteDialog = false
            }
        )
    }

    if (showPropertiesDialog && propertiesInfo != null) {
        PropertiesDialog(
            info = propertiesInfo,
            isContainerRoot = uiState.rootMode == ExplorerRootMode.CONTAINER,
            onToggleExecutable = {
                contextMenuNode?.let { node ->
                    viewModel.toggleExecutable(node)
                    propertiesInfo = viewModel.buildProperties(node)
                }
            },
            onDismiss = { showPropertiesDialog = false }
        )
    }

    if (showTabsSheet) {
        OpenTabsSheet(
            tabs = uiState.tabs,
            activeTabPath = uiState.activeTabPath,
            onSelectTab = { filePath ->
                viewModel.selectTab(filePath, context)
            },
            onCloseTab = { filePath ->
                viewModel.closeTab(filePath)
            },
            onCloseTabs = { tabIds ->
                viewModel.closeTabs(tabIds)
            },
            onCloseOthers = { keepPath ->
                viewModel.closeOtherTabs(keepPath)
            },
            onCloseAll = {
                viewModel.closeAllTabs()
            },
            onMoveTab = { from, to ->
                viewModel.moveTab(from, to)
            },
            onDismiss = {
                showTabsSheet = false
            }
        )
    }

    if (showCustomizationSheet) {
        EditorCustomizationSheet(
            onDismiss = { showCustomizationSheet = false },
            viewModel = viewModel
        )
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = drawerState.isOpen,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = Color(0xFF0B0E14),
                modifier = Modifier.width(300.dp)
            ) {
                ExplorerSidebar(
                    containerName = uiState.containerName,
                    activeContainerId = uiState.containerId,
                    containers = uiState.containers,
                    onSelectContainer = { id -> viewModel.switchContainer(id, context) },
                    currentDirPath = uiState.currentDirPath,
                    rootfsPath = uiState.rootfsPath,
                    rootMode = uiState.rootMode,
                    files = uiState.files,
                    clipboard = uiState.clipboard,
                    otgVolumes = uiState.otgVolumes,
                    selectedOtgRoot = uiState.selectedOtgRoot,
                    isUsingSafOtg = uiState.isUsingSafOtg,
                    onSwitchRoot = { mode -> viewModel.switchExplorerRoot(mode, context) },
                    onRefreshOtg = { viewModel.refreshOtgVolumes(context) },
                    onOpenSafTree = { safLauncher.launch(null) },
                    onNavigateUp = { viewModel.navigateUp(context) },
                    onCreateFile = { showCreateDialog = true },
                    onCreateFolder = { showCreateFolderDialog = true },
                    onPaste = { viewModel.pasteInto(uiState.currentDirPath, context) },
                    onClearClipboard = { viewModel.clearClipboard() },
                    onNodeClick = { node ->
                        if (node.isDirectory) {
                            if (node.isSaf && node.documentUriString != null) {
                                viewModel.navigateToSafDir(context, Uri.parse(node.documentUriString))
                            } else {
                                viewModel.navigateToDir(context, File(node.absolutePath))
                            }
                        } else {
                            viewModel.openFile(context, node)
                            scope.launch { drawerState.close() }
                        }
                    },
                    onNodeLongPress = { node ->
                        contextMenuNode = node
                        showContextMenu = true
                    },
                    contextMenuNode = contextMenuNode,
                    showContextMenu = showContextMenu,
                    onDismissContextMenu = { showContextMenu = false },
                    onOpenTerminalHere = { node ->
                        if (node.isSaf || node.absolutePath.startsWith("content://")) {
                            scope.launch {
                                snackbarHostState.showSnackbar("Terminal tidak didukung pada folder SAF")
                            }
                        } else {
                            val targetDir = if (node.isDirectory) node.absolutePath else File(node.absolutePath).parentFile?.absolutePath ?: uiState.currentDirPath
                            val linuxPath = viewModel.toLinuxPath(targetDir)
                            showContextMenu = false
                            scope.launch {
                                drawerState.close()
                                onOpenTerminalHere(linuxPath)
                            }
                        }
                    },
                    onCopy = { node -> viewModel.copyToClipboard(node) },
                    onCut = { node -> viewModel.cutToClipboard(node) },
                    onRename = { node ->
                        contextMenuNode = node
                        renameInput = node.name
                        showRenameDialog = true
                    },
                    onCopyPath = { node ->
                        val linuxPath = viewModel.toLinuxPath(node.absolutePath)
                        clipboardManager.setText(AnnotatedString(linuxPath))
                        Toast.makeText(context, "Disalin: $linuxPath", Toast.LENGTH_SHORT).show()
                    },
                    onProperties = { node ->
                        contextMenuNode = node
                        propertiesInfo = viewModel.buildProperties(node)
                        showPropertiesDialog = true
                    },
                    onDelete = { node ->
                        contextMenuNode = node
                        showDeleteDialog = true
                    }
                )
            }
        }
    ) {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            containerColor = Color(0xFF282A36),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color(0xFF161B22),
                        titleContentColor = Color(0xFFE6EDF3),
                        navigationIconContentColor = Color(0xFFE6EDF3),
                        actionIconContentColor = Color(0xFFE6EDF3)
                    ),
                    navigationIcon = {
                        IconButton(onClick = handleExitRequest) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
                        }
                    },
                    title = {
                        Column {
                            val activeTab = uiState.activeTab
                            Text(
                                text = (activeTab?.fileName ?: "ZOOZ Editor") + if (activeTab?.isDirty == true) " *" else "",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = uiState.containerName.ifBlank { "Container" },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF8B949E),
                                maxLines = 1
                            )
                        }
                    },
                    actions = {
                        if (uiState.tabs.isNotEmpty()) {
                            val countText = if (uiState.tabs.size > 99) "99+" else uiState.tabs.size.toString()
                            IconButton(onClick = { showTabsSheet = true }) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .border(
                                            width = 1.5.dp,
                                            color = Color(0xFF8B949E),
                                            shape = RoundedCornerShape(6.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = countText,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = if (countText.length > 2) 9.sp else 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFE6EDF3)
                                        )
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = "Explorer")
                        }
                        IconButton(
                            onClick = { viewModel.saveActiveFile(context) },
                            enabled = uiState.activeTab?.isDirty == true
                        ) {
                            Icon(
                                Icons.Rounded.Save,
                                contentDescription = "Simpan",
                                tint = if (uiState.activeTab?.isDirty == true) Color(0xFF00E5CC) else Color(0xFF8B949E)
                            )
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .consumeWindowInsets(padding)
            ) {
                if (showFindBar) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = Color(0xFF21262D),
                        tonalElevation = 4.dp
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text("Find...", color = Color(0xFF8B949E)) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = Color(0xFF00E5CC),
                                        unfocusedBorderColor = Color(0xFF30363D),
                                        focusedTextColor = Color(0xFFE6EDF3),
                                        unfocusedTextColor = Color(0xFFE6EDF3),
                                        focusedContainerColor = Color(0xFF161B22),
                                        unfocusedContainerColor = Color(0xFF161B22)
                                    )
                                )
                                Text(
                                    text = if (searchMatches.isEmpty()) "0/0" else "${currentMatchIndex + 1}/${searchMatches.size}",
                                    color = Color(0xFF8B949E),
                                    fontSize = 12.sp
                                )
                                IconButton(onClick = { matchCase = !matchCase }) {
                                    Icon(
                                        Icons.Rounded.TextFields,
                                        contentDescription = "Match Case",
                                        tint = if (matchCase) Color(0xFF00E5CC) else Color(0xFF8B949E)
                                    )
                                }
                                IconButton(onClick = {
                                    if (searchMatches.isNotEmpty()) {
                                        currentMatchIndex = (currentMatchIndex + 1) % searchMatches.size
                                    }
                                }) {
                                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Next Match", tint = Color(0xFFE6EDF3))
                                }
                                IconButton(onClick = { showFindBar = false }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color(0xFF8B949E))
                                }
                            }
                        }
                    }
                }

                val activeTab = uiState.activeTab
                if (activeTab != null) {
                    ZoozCodeEditor(
                        bufferId = activeTab.bufferId,
                        tabPath = activeTab.filePath,
                        documentRevision = activeTab.documentRevision,
                        settings = editorSettings,
                        theme = currentTheme,
                        pluginManager = viewModel.documentManager.pluginManager,
                        onDocumentEdited = {
                            viewModel.markActiveTabDirty(activeTab.filePath, context)
                        },
                        onSaveShortcut = {
                            viewModel.saveActiveFile(context)
                        },
                        onFindShortcut = {
                            showFindBar = true
                        },
                        onCursorOrTextChange = handleCursorOrTextChange,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Pilih file dari Explorer untuk mulai mengedit",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF8B949E)
                        )
                    }
                }


                // Slim Status Bar at the bottom
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val showUtf8 = this.maxWidth >= 400.dp
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(Color.White.copy(alpha = 0.09f))
                        )
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = Color(0xFF141A24),
                            tonalElevation = 0.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .imePadding()
                                    .navigationBarsPadding()
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .height(22.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color(0xFF21262D))
                                            .clickable(onClick = { showGoToLineDialog = true })
                                            .padding(horizontal = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Ln $currentLine, Col $currentCol",
                                            color = Color(0xFF8B949E),
                                            fontSize = 10.sp,
                                            maxLines = 1
                                        )
                                    }

                                    val ext = uiState.activeTab?.fileName?.substringAfterLast('.', "")?.uppercase()?.ifBlank { "TXT" } ?: "TXT"
                                    Text(
                                        text = ext,
                                        color = Color(0xFF8B949E),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )

                                    if (showUtf8) {
                                        Text(
                                            text = "UTF-8",
                                            color = Color(0xFF8B949E),
                                            fontSize = 10.sp,
                                            maxLines = 1
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.weight(1f))

                                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        val isTabActive = uiState.activeTab != null
                                        StatusBarIconButton(
                                            icon = Icons.Rounded.PlayArrow,
                                            contentDescription = "Run in Terminal",
                                            accent = Color(0xFF10B981),
                                            enabled = isTabActive,
                                            onClick = { viewModel.runActiveFileInTerminal(context) }
                                        )
                                        StatusBarIconButton(
                                            icon = Icons.Rounded.Terminal,
                                            contentDescription = "Buka Terminal",
                                            accent = Color(0xFF2DD4BF),
                                            enabled = true,
                                            onClick = { onOpenTerminal() }
                                        )
                                        StatusBarIconButton(
                                            icon = Icons.Rounded.Language,
                                            contentDescription = "Browser View",
                                            accent = Color(0xFF818CF8),
                                            enabled = true,
                                            onClick = { onOpenBrowser() }
                                        )
                                        StatusBarIconButton(
                                            icon = Icons.Rounded.FindReplace,
                                            contentDescription = "Find & Replace",
                                            accent = Color(0xFF22D3EE),
                                            enabled = isTabActive,
                                            onClick = {
                                                val bufferId = uiState.activeTab?.bufferId ?: -1L
                                                if (bufferId >= 0) {
                                                    showFindBar = true
                                                }
                                            }
                                        )
                                        StatusBarIconButton(
                                            icon = Icons.Rounded.Tune,
                                            contentDescription = "Pengaturan Editor",
                                            accent = Color(0xFFCBD5E1),
                                            enabled = true,
                                            onClick = { onOpenEditorSettings() }
                                        )
                                        StatusBarIconButton(
                                            icon = Icons.Outlined.Palette,
                                            contentDescription = "Kustomisasi Editor",
                                            accent = Color(0xFF22D3EE),
                                            enabled = true,
                                            onClick = { showCustomizationSheet = true }
                                        )
                                        Box(
                                            modifier = Modifier
                                                .height(22.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(if (editorSettings.wordWrap) Color(0xFF238636) else Color(0xFF21262D))
                                                .clickable(onClick = {
                                                    EditorSettingsStore.getInstance(context).update { it.copy(wordWrap = !it.wordWrap) }
                                                })
                                                .padding(horizontal = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "WRAP",
                                                color = if (editorSettings.wordWrap) Color.White else Color(0xFF8B949E),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBarIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    accent: Color,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(accent.copy(alpha = if (enabled) 0.10f else 0.05f))
            .border(1.dp, accent.copy(alpha = if (enabled) 0.25f else 0.10f), RoundedCornerShape(4.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) accent else accent.copy(alpha = 0.4f),
            modifier = Modifier.size(13.dp)
        )
    }
}

