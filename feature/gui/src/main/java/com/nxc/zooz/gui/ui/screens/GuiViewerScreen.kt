package com.nxc.zooz.gui.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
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
import com.nxc.zooz.gui.ui.components.NativeVncContent
import com.nxc.zooz.gui.ui.components.VncExternalPanel
import kotlinx.coroutines.delay

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun GuiViewerScreen(
    serverManager: GuiServerManager,
    containerId: String,
    containerName: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val serverState by serverManager.state.collectAsStateWithLifecycle()
    var isTrackpadMode by remember { mutableStateOf(true) }
    var showInputBar by remember { mutableStateOf(true) }
    var showMenu by remember { mutableStateOf(false) }
    var showExitDialog by remember { mutableStateOf(false) }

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

    BackHandler(enabled = true) {
        showExitDialog = true
    }

    // Direct immersive fullscreen
    DisposableEffect(Unit) {
        val window = view.context.findActivity()?.window
        if (window != null) {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                window.attributes = window.attributes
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

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { Text("Keluar Viewer Desktop") },
            text = { Text("Pilih tindakan untuk sesi desktop ini:") },
            confirmButton = {
                TextButton(onClick = {
                    showExitDialog = false
                    serverManager.stopServer()
                    onBack()
                }) {
                    Text("Hentikan Server & Keluar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        showExitDialog = false
                        onBack()
                    }) {
                        Text("Keluar Saja")
                    }
                    TextButton(onClick = { showExitDialog = false }) {
                        Text("Batal")
                    }
                }
            }
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // VNC Content filling max size
        Box(
            modifier = Modifier
                .fillMaxSize()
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
                            Text("Coba Lagi")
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
        }

        // Optional bottom input bar overlay
        if (showInputBar && serverState is GuiServerState.Running && (serverState as GuiServerState.Running).mode == GuiDisplayMode.NATIVE_VNC) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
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

        // 1 Floating action pill/icon mini semi-transparan at top right (alpha = 0.35f, size ~32.dp)
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .displayCutoutPadding()
                .padding(8.dp)
        ) {
            Surface(
                modifier = Modifier
                    .size(32.dp)
                    .alpha(0.35f),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                onClick = { showMenu = true }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Menu Viewer",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false }
            ) {
                DropdownMenuItem(
                    text = { Text(if (showInputBar) "Sembunyikan Bar Input" else "Tampilkan Bar Input") },
                    onClick = {
                        showMenu = false
                        showInputBar = !showInputBar
                    },
                    leadingIcon = { Icon(Icons.Default.Keyboard, contentDescription = null) }
                )
                DropdownMenuItem(
                    text = { Text("Tutup Viewer") },
                    onClick = {
                        showMenu = false
                        showExitDialog = true
                    },
                    leadingIcon = { Icon(Icons.Default.Close, contentDescription = null) }
                )
                DropdownMenuItem(
                    text = { Text("Hentikan Server Desktop", color = MaterialTheme.colorScheme.error) },
                    onClick = {
                        showMenu = false
                        serverManager.stopServer()
                        onBack()
                    },
                    leadingIcon = { Icon(Icons.Rounded.Stop, contentDescription = null, tint = MaterialTheme.colorScheme.error) }
                )
            }
        }
    }
}
