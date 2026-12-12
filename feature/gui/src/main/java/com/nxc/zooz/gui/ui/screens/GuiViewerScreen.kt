package com.nxc.zooz.gui.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nxc.zooz.data.nativebridge.NativeVncBridge
import com.nxc.zooz.gui.data.input.X11KeySymMapper
import com.nxc.zooz.gui.data.server.GuiServerManager
import com.nxc.zooz.gui.data.settings.GuiConfigStore
import com.nxc.zooz.gui.domain.model.GuiDisplayMode
import com.nxc.zooz.gui.domain.model.GuiResolution
import com.nxc.zooz.gui.domain.model.GuiServerState
import com.nxc.zooz.gui.ui.components.GuiInputBar
import com.nxc.zooz.gui.ui.components.GuiQuickSettingsSheet
import com.nxc.zooz.gui.ui.components.NativeVncContent
import com.nxc.zooz.gui.ui.components.VncExternalPanel
import kotlinx.coroutines.delay

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuiViewerScreen(
    serverManager: GuiServerManager,
    containerId: String,
    containerName: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val serverState by serverManager.state.collectAsStateWithLifecycle()
    var showLogsDialog by remember { mutableStateOf(false) }
    var showQuickSettings by remember { mutableStateOf(false) }
    var isTrackpadMode by remember { mutableStateOf(true) }
    var isFullscreen by remember { mutableStateOf(false) }
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    val view = LocalView.current

    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val onRequestKeyboard: () -> Unit = {
        try {
            focusRequester.requestFocus()
            keyboardController?.show()
        } catch (_: Exception) {}
    }

    var nativeBridgeRef by remember { mutableStateOf<NativeVncBridge?>(null) }
    var nativeClientId by remember { mutableLongStateOf(-1L) }

    var viewportWidthPx by remember { mutableIntStateOf(0) }
    var viewportHeightPx by remember { mutableIntStateOf(0) }

    val configStore = remember(context) { GuiConfigStore(context) }
    var guiConfig by remember(containerId) { mutableStateOf(configStore.loadConfig(containerId)) }
    val (targetW, targetH) = remember(viewportWidthPx, viewportHeightPx, guiConfig.resolution) {
        GuiResolution.calculateTargetResolution(viewportWidthPx, viewportHeightPx, guiConfig.resolution)
    }

    LaunchedEffect(targetW, targetH, serverState) {
        if (serverState is GuiServerState.Running && targetW > 0 && targetH > 0) {
            delay(400L)
            serverManager.resizeDisplay(containerId, targetW, targetH)
        }
    }

    BackHandler(enabled = isFullscreen) {
        isFullscreen = false
    }

    BackHandler(enabled = showLogsDialog && !isFullscreen) {
        showLogsDialog = false
    }

    DisposableEffect(isFullscreen) {
        val window = view.context.findActivity()?.window
        if (window != null) {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            if (isFullscreen) {
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
                @Suppress("DEPRECATION")
                window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    window.attributes = window.attributes
                }
            } else {
                @Suppress("DEPRECATION")
                window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            val window = view.context.findActivity()?.window
            if (window != null) {
                val controller = WindowInsetsControllerCompat(window, window.decorView)
                @Suppress("DEPRECATION")
                window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    if (showLogsDialog) {
        val listState = rememberLazyListState()
        var isFirstOpen by remember { mutableStateOf(true) }

        LaunchedEffect(serverState.logs.size) {
            if (serverState.logs.isNotEmpty() && (isFirstOpen || !listState.canScrollForward)) {
                isFirstOpen = false
                listState.animateScrollToItem(serverState.logs.size - 1)
            }
        }

        AlertDialog(
            onDismissRequest = { showLogsDialog = false },
            title = { Text("Log Server GUI (${serverState.desktopEnv.label})") },
            text = {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    itemsIndexed(
                        items = serverState.logs,
                        key = { index, _ -> index }
                    ) { _, log ->
                        Text(
                            text = log,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(onClick = {
                        clipboardManager.setText(AnnotatedString(serverState.logs.joinToString("\n")))
                        Toast.makeText(context, "Log disalin ke clipboard", Toast.LENGTH_SHORT).show()
                    }) {
                        Text("Salin")
                    }
                    TextButton(onClick = { showLogsDialog = false }) {
                        Text("Tutup")
                    }
                }
            }
        )
    }

    if (showQuickSettings) {
        GuiQuickSettingsSheet(
            config = guiConfig,
            onConfigChanged = { newConfig ->
                guiConfig = newConfig
                configStore.saveConfig(newConfig)
            },
            onDismiss = { showQuickSettings = false }
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize().imePadding(),
        topBar = {
            if (!isFullscreen) {
                TopAppBar(
                    title = {
                        Column {
                            Text(text = containerName)
                            Text(
                                text = "${serverState.desktopEnv.label} • ${serverState.statusMessage}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                        }
                    },
                    actions = {
                        IconButton(onClick = { showQuickSettings = true }) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Pengaturan Cepat")
                        }
                        IconButton(onClick = { showLogsDialog = true }) {
                            Icon(Icons.Rounded.BugReport, contentDescription = "Lihat Log")
                        }
                        if (serverState is GuiServerState.Running && serverState.mode == GuiDisplayMode.NATIVE_VNC) {
                            IconButton(onClick = { isFullscreen = true }) {
                                Icon(Icons.Default.Fullscreen, contentDescription = "Fullscreen")
                            }
                        }
                        if (serverState is GuiServerState.Running || serverState is GuiServerState.Starting) {
                            IconButton(onClick = {
                                serverManager.stopServer()
                            }) {
                                Icon(
                                    Icons.Rounded.Stop,
                                    contentDescription = "Hentikan Desktop",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                )
            }
        },
        bottomBar = {
            if (!isFullscreen && serverState is GuiServerState.Running && serverState.mode == GuiDisplayMode.NATIVE_VNC) {
                GuiInputBar(
                    onKeySelected = { key, ctrl, alt, shift ->
                        val client = nativeClientId
                        val bridge = nativeBridgeRef
                        if (client > 0L && bridge != null) {
                            val keysym = X11KeySymMapper.mapKeySpec(key)
                            if (ctrl) bridge.sendKeyEvent(client, 0xFFE3, true)
                            if (alt) bridge.sendKeyEvent(client, 0xFFE9, true)
                            if (shift) bridge.sendKeyEvent(client, 0xFFE1, true)

                            bridge.sendKeyEvent(client, keysym, true)
                            bridge.sendKeyEvent(client, keysym, false)

                            if (shift) bridge.sendKeyEvent(client, 0xFFE1, false)
                            if (alt) bridge.sendKeyEvent(client, 0xFFE9, false)
                            if (ctrl) bridge.sendKeyEvent(client, 0xFFE3, false)
                        }
                    },
                    isTrackpadMode = isTrackpadMode,
                    onTrackpadModeChanged = { isTrackpadMode = it },
                    onRightClick = {
                        val client = nativeClientId
                        val bridge = nativeBridgeRef
                        if (client > 0L && bridge != null) {
                            bridge.sendPointerEvent(client, 0, 0, 4)
                            bridge.sendPointerEvent(client, 0, 0, 0)
                        }
                    },
                    onTextEntered = { text ->
                        val client = nativeClientId
                        val bridge = nativeBridgeRef
                        if (client > 0L && bridge != null) {
                            for (char in text) {
                                val keysym = X11KeySymMapper.mapChar(char)
                                bridge.sendKeyEvent(client, keysym, true)
                                bridge.sendKeyEvent(client, keysym, false)
                            }
                        }
                    },
                    focusRequester = focusRequester
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (isFullscreen) Modifier else Modifier.padding(padding))
                .onSizeChanged { size ->
                    viewportWidthPx = size.width
                    viewportHeightPx = size.height
                }
        ) {
            when (val state = serverState) {
                is GuiServerState.Starting -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = state.statusMsg,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Menunggu server port siap...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                is GuiServerState.Running -> {
                    when (state.mode) {
                        GuiDisplayMode.NATIVE_VNC -> {
                            NativeVncContent(
                                host = "127.0.0.1",
                                port = state.vncPort,
                                password = null,
                                isTrackpadMode = isTrackpadMode,
                                autoShowKeyboardOnTap = guiConfig.autoShowKeyboardOnTap,
                                trackpadSensitivity = guiConfig.trackpadSensitivity,
                                onRequestKeyboard = onRequestKeyboard,
                                onNativeBridgeReady = { bridge, id ->
                                    nativeBridgeRef = bridge
                                    nativeClientId = id
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        GuiDisplayMode.EXTERNAL_VNC -> {
                            VncExternalPanel(
                                vncUrl = "vnc://127.0.0.1:${state.vncPort}",
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
                is GuiServerState.Error -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BugReport,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Gagal Memulai Server GUI",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(onClick = { showLogsDialog = true }) {
                                Icon(Icons.Rounded.BugReport, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Lihat Log")
                            }
                            Button(onClick = {
                                val targetContainerId = state.containerId ?: containerId
                                val initialResStr = if (targetW > 0 && targetH > 0) "${targetW}x${targetH}" else "1280x720"
                                serverManager.startServer(
                                    containerId = targetContainerId,
                                    de = state.desktopEnv,
                                    mode = state.mode,
                                    resolution = initialResStr
                                )
                            }) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Coba Lagi")
                            }
                        }
                    }
                }
                is GuiServerState.Idle -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "Server GUI belum dimulai",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = {
                            val initialResStr = if (targetW > 0 && targetH > 0) "${targetW}x${targetH}" else "1280x720"
                            serverManager.startServer(
                                containerId = containerId,
                                de = state.desktopEnv,
                                mode = state.mode,
                                resolution = initialResStr
                            )
                        }) {
                            Text("Mulai Server")
                        }
                    }
                }
            }

            if (isFullscreen) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .displayCutoutPadding()
                        .padding(16.dp),
                    contentAlignment = Alignment.TopEnd
                ) {
                    IconButton(
                        onClick = { isFullscreen = false },
                        modifier = Modifier
                            .size(40.dp)
                            .background(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                                shape = CircleShape
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Default.FullscreenExit,
                            contentDescription = "Keluar Fullscreen",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
