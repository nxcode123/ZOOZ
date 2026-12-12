package com.nxc.zooz.gui.ui.components

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.nxc.zooz.core.components.ZoozErrorBanner
import com.nxc.zooz.core.logging.ZoozLogger
import com.nxc.zooz.data.nativebridge.NativeVncBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder

@Composable
fun NativeVncContent(
    modifier: Modifier = Modifier,
    host: String = "127.0.0.1",
    port: Int = 5901,
    password: String? = null,
    isTrackpadMode: Boolean = true,
    autoShowKeyboardOnTap: Boolean = false,
    trackpadSensitivity: Float = 1.2f,
    onRequestKeyboard: () -> Unit = {},
    onNativeBridgeReady: ((NativeVncBridge, Long) -> Unit)? = null
) {
    val nativeBridge = remember { NativeVncBridge() }
    var clientId by remember { mutableLongStateOf(-1L) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    val coroutineScope = rememberCoroutineScope()

    var fbWidth by remember { mutableIntStateOf(1280) }
    var fbHeight by remember { mutableIntStateOf(720) }
    var renderedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var frameVersion by remember { mutableLongStateOf(0L) }

    // Virtual cursor for trackpad mode
    var cursorX by remember { mutableFloatStateOf(640f) }
    var cursorY by remember { mutableFloatStateOf(360f) }

    // Zoom & Pan state
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffsetX by remember { mutableFloatStateOf(0f) }
    var panOffsetY by remember { mutableFloatStateOf(0f) }

    // Connection & retry effect (depending ONLY on host, port, password)
    LaunchedEffect(host, port, password) {
        isLoading = true
        errorMessage = null
        var id = -1L
        if (!nativeBridge.isNativeReady) {
            isLoading = false
            errorMessage = "Native bridge libraries not loaded."
            return@LaunchedEffect
        }
        try {
            withContext(Dispatchers.IO) {
                for (attempt in 1..8) {
                    if (!isActive) break
                    try {
                        val newId = nativeBridge.connect(host, port, password)
                        if (newId > 0L) {
                            delay(100L)
                            val err = nativeBridge.getLastError(newId)
                            if (err == null) {
                                id = newId
                                break
                            } else {
                                nativeBridge.disconnect(newId)
                            }
                        }
                    } catch (e: Throwable) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        errorMessage = e.message ?: "UnsatisfiedLinkError / Connection error"
                    }
                    delay(600L)
                }
            }
        } catch (e: Throwable) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            errorMessage = e.message ?: "UnsatisfiedLinkError / Connection error"
        }
        clientId = id
        if (id > 0L) {
            isLoading = false
            onNativeBridgeReady?.invoke(nativeBridge, id)
        } else {
            isLoading = false
            if (errorMessage == null) {
                errorMessage = "Gagal terhubung ke server VNC di $host:$port"
            }
        }

        try {
            awaitCancellation()
        } finally {
            if (id > 0L) {
                runCatching { nativeBridge.disconnect(id) }
            }
        }
    }

    DisposableEffect(host, port, password) {
        onDispose {
            val currentId = clientId
            if (currentId > 0L) {
                runCatching { nativeBridge.disconnect(currentId) }
            }
            clientId = -1L
        }
    }

    // Framebuffer rendering loop with runtime health & error check
    LaunchedEffect(clientId) {
        if (clientId <= 0L) return@LaunchedEffect
        if (!nativeBridge.isNativeReady) return@LaunchedEffect
        var currentW = 0
        var currentH = 0
        var buffer: ByteBuffer? = null
        var bitmap: Bitmap? = null

        try {
            while (isActive && clientId > 0L) {
                try {
                    // Check runtime error from native backend
                    val backendErr = withContext(Dispatchers.IO) {
                        nativeBridge.getLastError(clientId)
                    }
                    if (backendErr != null) {
                        ZoozLogger.e("NativeVncContent", "VNC backend error: $backendErr")
                        withContext(Dispatchers.Main) {
                            errorMessage = backendErr
                            clientId = -1L
                        }
                        break
                    }

                    val res = withContext(Dispatchers.IO) {
                        nativeBridge.getResolution(clientId)
                    }
                    if (res != null) {
                        val w = res.first
                        val h = res.second
                        if (w > 0 && h > 0) {
                            val requiredCapacity = w * h * 4
                            if (w != currentW || h != currentH || buffer == null || buffer.capacity() < requiredCapacity) {
                                currentW = w
                                currentH = h
                                val newBuffer = ByteBuffer.allocateDirect(requiredCapacity).apply {
                                    order(ByteOrder.nativeOrder())
                                }
                                val newBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                buffer = newBuffer
                                bitmap = newBitmap
                                withContext(Dispatchers.Main) {
                                    fbWidth = w
                                    fbHeight = h
                                    renderedBitmap = newBitmap
                                    if (cursorX > w) cursorX = w / 2f
                                    if (cursorY > h) cursorY = h / 2f
                                    ZoozLogger.i("NativeVncContent", "VNC resolution received: ${w}x${h}, clientId=$clientId")
                                }
                            }

                            val buf = buffer
                            val bmp = bitmap
                            if (buf != null && bmp != null) {
                                val dirty = withContext(Dispatchers.IO) {
                                    if (buf.capacity() >= requiredCapacity) {
                                        nativeBridge.copyFramebufferIfDirty(clientId, buf)
                                    } else {
                                        false
                                    }
                                }
                                if (dirty) {
                                    buf.rewind()
                                    withContext(Dispatchers.Main) {
                                        bmp.copyPixelsFromBuffer(buf)
                                        frameVersion++
                                        ZoozLogger.d("NativeVncContent", "Frame updated: version=$frameVersion, resolution=${currentW}x${currentH}")
                                    }
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    ZoozLogger.e("NativeVncContent", "Exception in VNC frame loop: ${e.message}", e)
                }
                delay(16L) // ~60 FPS
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Text(text = "Menghubungkan ke VNC Engine...", color = Color.White)
            }
        } else if (errorMessage != null) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ZoozErrorBanner(
                    message = errorMessage ?: "Koneksi VNC Gagal",
                    retryLabel = "Coba Lagi",
                    onRetry = {
                        errorMessage = null
                        isLoading = true
                        coroutineScope.launch(Dispatchers.IO) {
                            var id = -1L
                            try {
                                id = nativeBridge.connect(host, port, password)
                            } catch (e: Throwable) {
                                if (e is kotlinx.coroutines.CancellationException) throw e
                                withContext(Dispatchers.Main) {
                                    errorMessage = e.message ?: "Gagal terhubung"
                                }
                            }
                            withContext(Dispatchers.Main) {
                                clientId = id
                                isLoading = false
                                if (id <= 0L) {
                                    errorMessage = errorMessage ?: "Gagal terhubung ke $host:$port"
                                } else {
                                    onNativeBridgeReady?.invoke(nativeBridge, id)
                                }
                            }
                        }
                    }
                )
            }
        } else {
            val bmp = renderedBitmap
            if (bmp != null) {
                val invalidateTrigger = frameVersion
                invalidateTrigger.let { _ -> }
                val configuration = LocalConfiguration.current

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(clientId, isTrackpadMode, fbWidth, fbHeight, zoomScale, autoShowKeyboardOnTap, trackpadSensitivity, configuration) {
                            if (clientId <= 0L) return@pointerInput

                            var isDragging = false
                            var lastTapTime = 0L
                            var touchDownTime: Long
                            var totalMoved = 0f
                            var lastX = 0f
                            var lastY = 0f
                            var initialPinchDist = 0f
                            var baseZoom = zoomScale
                            var lastPanX = panOffsetX
                            var lastPanY = panOffsetY

                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                down.consume()
                                touchDownTime = System.currentTimeMillis()
                                totalMoved = 0f
                                lastX = down.position.x
                                lastY = down.position.y
                                lastPanX = panOffsetX
                                lastPanY = panOffsetY

                                val now = touchDownTime
                                val isSecondTap = (now - lastTapTime) < 400L

                                if (isTrackpadMode) {
                                    if (isSecondTap) {
                                        isDragging = true
                                        nativeBridge.sendPointerEvent(clientId, cursorX.toInt(), cursorY.toInt(), 1)
                                    }
                                }

                                var longPressTriggered = false

                                do {
                                    val event = awaitPointerEvent()
                                    val pressedPointers = event.changes.filter { it.pressed }
                                    if (pressedPointers.isEmpty()) break

                                    val currentCount = pressedPointers.size

                                    if (currentCount == 1) {
                                        val p = pressedPointers[0]
                                        val dx = p.position.x - lastX
                                        val dy = p.position.y - lastY
                                        lastX = p.position.x
                                        lastY = p.position.y
                                        totalMoved += Math.hypot(dx.toDouble(), dy.toDouble()).toFloat()

                                        if (zoomScale > 1.0f) {
                                            // Panning when zoomed in
                                            panOffsetX = lastPanX + (p.position.x - down.position.x)
                                            panOffsetY = lastPanY + (p.position.y - down.position.y)
                                        } else if (isTrackpadMode) {
                                            val sensitivity = trackpadSensitivity
                                            cursorX = (cursorX + dx * sensitivity).coerceIn(0f, fbWidth.toFloat())
                                            cursorY = (cursorY + dy * sensitivity).coerceIn(0f, fbHeight.toFloat())

                                            if (!longPressTriggered && totalMoved < 15f && (System.currentTimeMillis() - touchDownTime > 420L) && !isSecondTap) {
                                                longPressTriggered = true
                                                nativeBridge.sendPointerEvent(clientId, cursorX.toInt(), cursorY.toInt(), 4) // Right click
                                                nativeBridge.sendPointerEvent(clientId, cursorX.toInt(), cursorY.toInt(), 0)
                                            } else {
                                                val mask = if (isDragging || (totalMoved > 8f && isSecondTap)) 1 else 0
                                                nativeBridge.sendPointerEvent(clientId, cursorX.toInt(), cursorY.toInt(), mask)
                                            }
                                        } else {
                                            // Direct Touch mode
                                            val canvasW = size.width
                                            val canvasH = size.height
                                            val scaleX = canvasW / fbWidth.toFloat()
                                            val scaleY = canvasH / fbHeight.toFloat()
                                            val baseScale = minOf(scaleX, scaleY)
                                            val finalScale = baseScale * zoomScale
                                            val imgWidth = fbWidth * finalScale
                                            val imgHeight = fbHeight * finalScale
                                            val offsetX = (canvasW - imgWidth) / 2f + panOffsetX
                                            val offsetY = (canvasH - imgHeight) / 2f + panOffsetY

                                            val fbX = ((p.position.x - offsetX) / finalScale).coerceIn(0f, fbWidth.toFloat())
                                            val fbY = ((p.position.y - offsetY) / finalScale).coerceIn(0f, fbHeight.toFloat())
                                            cursorX = fbX
                                            cursorY = fbY
                                            nativeBridge.sendPointerEvent(clientId, fbX.toInt(), fbY.toInt(), 1)
                                        }
                                        p.consume()
                                    } else {
                                        val p1 = pressedPointers[0]
                                        val p2 = pressedPointers[1]
                                        val currentDist = Math.hypot((p2.position.x - p1.position.x).toDouble(), (p2.position.y - p1.position.y).toDouble()).toFloat()
                                        if (initialPinchDist == 0f) {
                                            initialPinchDist = currentDist
                                            baseZoom = zoomScale
                                            lastPanX = panOffsetX
                                            lastPanY = panOffsetY
                                        } else if (initialPinchDist > 10f) {
                                            zoomScale = (baseZoom * (currentDist / initialPinchDist)).coerceIn(1.0f, 4.0f)
                                        }
                                        p1.consume()
                                        p2.consume()
                                    }
                                } while (event.changes.any { it.pressed })

                                val releaseTime = System.currentTimeMillis()
                                val duration = releaseTime - touchDownTime

                                if (zoomScale <= 1.0f) {
                                    panOffsetX = 0f
                                    panOffsetY = 0f
                                }

                                if (isTrackpadMode) {
                                    if (isDragging) {
                                        nativeBridge.sendPointerEvent(clientId, cursorX.toInt(), cursorY.toInt(), 0)
                                        isDragging = false
                                    } else if (!longPressTriggered) {
                                        if (totalMoved < 12f && duration < 300L) {
                                            nativeBridge.sendPointerEvent(clientId, cursorX.toInt(), cursorY.toInt(), 1)
                                            nativeBridge.sendPointerEvent(clientId, cursorX.toInt(), cursorY.toInt(), 0)
                                            lastTapTime = releaseTime

                                            if (autoShowKeyboardOnTap && configuration.hardKeyboardHidden != Configuration.HARDKEYBOARDHIDDEN_NO) {
                                                onRequestKeyboard()
                                            }
                                        }
                                    }
                                } else {
                                    nativeBridge.sendPointerEvent(clientId, cursorX.toInt(), cursorY.toInt(), 0)
                                    if (totalMoved < 12f && duration < 300L) {
                                        if (autoShowKeyboardOnTap && configuration.hardKeyboardHidden != Configuration.HARDKEYBOARDHIDDEN_NO) {
                                            onRequestKeyboard()
                                        }
                                    }
                                }
                                initialPinchDist = 0f
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        frameVersion.let {}
                        val canvasWidth = size.width
                        val canvasHeight = size.height

                        val scaleX = canvasWidth / fbWidth.toFloat()
                        val scaleY = canvasHeight / fbHeight.toFloat()
                        val baseScale = minOf(scaleX, scaleY)
                        val finalScale = baseScale * zoomScale

                        val imgWidth = fbWidth * finalScale
                        val imgHeight = fbHeight * finalScale

                        val offsetX = (canvasWidth - imgWidth) / 2f + panOffsetX
                        val offsetY = (canvasHeight - imgHeight) / 2f + panOffsetY

                        translate(offsetX, offsetY) {
                            scale(finalScale, finalScale, pivot = Offset.Zero) {
                                drawImage(bmp.asImageBitmap())
                            }
                        }


                    }
                }
            }
        }
    }
}
