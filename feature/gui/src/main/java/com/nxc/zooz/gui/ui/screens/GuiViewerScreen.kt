package com.nxc.zooz.gui.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nxc.zooz.gui.data.server.GuiServerManager
import com.nxc.zooz.gui.data.settings.GuiConfigStore
import com.nxc.zooz.gui.domain.model.DesktopOrientation
import com.nxc.zooz.gui.domain.model.GuiResolution
import com.nxc.zooz.gui.domain.model.GuiServerState
import com.nxc.zooz.gui.ui.components.NativeVncContent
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
    val isTrackpadMode = true // Default 100% trackpad mode

    val context = LocalContext.current
    val view = LocalView.current

    var viewportWidthPx by remember { mutableIntStateOf(0) }
    var viewportHeightPx by remember { mutableIntStateOf(0) }

    val configStore = remember(context) { GuiConfigStore(context) }
    val guiConfig by remember(containerId) { mutableStateOf(configStore.loadConfig(containerId)) }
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
        onBack()
    }

    // Apply DesktopOrientation
    DisposableEffect(guiConfig.desktopOrientation) {
        val activity = view.context.findActivity()
        if (activity != null) {
            activity.requestedOrientation = when (guiConfig.desktopOrientation) {
                DesktopOrientation.AUTO -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                DesktopOrientation.PORTRAIT -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                DesktopOrientation.LANDSCAPE -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
        }
        onDispose {
            val activity = view.context.findActivity()
            if (activity != null) {
                activity.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    // Direct immersive fullscreen with FLAG_KEEP_SCREEN_ON
    DisposableEffect(Unit) {
        val window = view.context.findActivity()?.window
        if (window != null) {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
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
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    LaunchedEffect(Unit) {
        delay(180L)
        val window = view.context.findActivity()?.window
        if (window != null) {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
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
                    val animatedProgress by animateFloatAsState(
                        targetValue = if (state.progress < 0.92f) state.progress else 0.95f,
                        animationSpec = tween(durationMillis = 500),
                        label = "BootProgress"
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "Loading...",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = 0.5.sp
                                ),
                                color = Color(0xFFE2E8F0)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Box(
                                modifier = Modifier
                                    .width(190.dp)
                                    .height(4.dp)
                                    .background(Color.White.copy(alpha = 0.10f), RoundedCornerShape(99.dp))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(animatedProgress)
                                        .fillMaxHeight()
                                        .background(Color(0xFF22D3EE), RoundedCornerShape(99.dp))
                                )
                            }
                        }
                    }
                }
                is GuiServerState.Running -> {
                    NativeVncContent(
                        host = "127.0.0.1",
                        port = state.vncPort,
                        password = null,
                        isTrackpadMode = isTrackpadMode,
                        autoShowKeyboardOnTap = false,
                        trackpadSensitivity = guiConfig.trackpadSensitivity,
                        naturalScroll = guiConfig.naturalScroll,
                        desktopProfileMode = guiConfig.desktopProfileMode,
                        gamePointerCapture = guiConfig.gamePointerCapture,
                        onRequestKeyboard = {},
                        onNativeBridgeReady = { _, _ -> },
                        modifier = Modifier.fillMaxSize()
                    )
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
                            color = Color.Gray,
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
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White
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
    }
}
