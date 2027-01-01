package com.nxc.zooz.gui.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.PointerIcon
import android.view.View
import android.view.ViewConfiguration
import android.view.inputmethod.InputMethodManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon as ComposePointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.nxc.zooz.core.components.ZoozErrorBanner
import com.nxc.zooz.core.logging.ZoozLogger
import com.nxc.zooz.data.nativebridge.NativeVncBridge
import com.nxc.zooz.gui.data.input.X11KeySymMapper
import com.nxc.zooz.gui.domain.model.DesktopProfileMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder

private val bitmapLock = Any()

@Suppress("UNUSED_PARAMETER")
@Composable
fun NativeVncContent(
    modifier: Modifier = Modifier,
    host: String = "127.0.0.1",
    port: Int = 5901,
    password: String? = null,
    isTrackpadMode: Boolean = true,
    autoShowKeyboardOnTap: Boolean = false,
    trackpadSensitivity: Float = 1.2f,
    naturalScroll: Boolean = true,
    desktopProfileMode: DesktopProfileMode = DesktopProfileMode.STANDARD,
    gamePointerCapture: Boolean = false,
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
    var vncViewInstance by remember { mutableStateOf<VncDesktopView?>(null) }

    // Zoom & Pan state
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffsetX by remember { mutableFloatStateOf(0f) }
    var panOffsetY by remember { mutableFloatStateOf(0f) }

    val context = LocalContext.current

    // Connection & retry effect
    LaunchedEffect(host, port, password) {
        isLoading = true
        errorMessage = null
        renderedBitmap = null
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

    // Framebuffer rendering loop
    LaunchedEffect(clientId) {
        if (clientId <= 0L) return@LaunchedEffect
        if (!nativeBridge.isNativeReady) return@LaunchedEffect

        withContext(Dispatchers.IO) {
            var currentW = 0
            var currentH = 0
            var buffer: ByteBuffer? = null
            var bitmap: Bitmap? = null
            var patchBitmap: Bitmap? = null
            var patchCanvas: AndroidCanvas? = null
            val outRect = IntArray(4)
            var lastResolutionCheckTime = 0L
            var localLastActivityTime = System.currentTimeMillis()

            try {
                while (isActive && clientId > 0L) {
                    try {
                        val backendErr = nativeBridge.getLastError(clientId)
                        if (backendErr != null) {
                            ZoozLogger.e("NativeVncContent", "VNC backend error: $backendErr")
                            withContext(Dispatchers.Main) {
                                errorMessage = backendErr
                                clientId = -1L
                            }
                            break
                        }

                        val now = System.currentTimeMillis()
                        if (now - lastResolutionCheckTime >= 500L) {
                            lastResolutionCheckTime = now
                            val res = nativeBridge.getResolution(clientId)
                            if (res != null) {
                                val w = res.first
                                val h = res.second
                                if (w > 0 && h > 0 && (w != currentW || h != currentH || bitmap == null)) {
                                    val requiredCapacity = w * h * 4
                                    currentW = w
                                    currentH = h
                                    val newBuffer = ByteBuffer.allocateDirect(requiredCapacity).apply {
                                        order(ByteOrder.nativeOrder())
                                    }
                                    val newBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                    buffer = newBuffer
                                    val oldBmp = bitmap
                                    bitmap = newBitmap
                                    patchCanvas = AndroidCanvas(newBitmap)

                                    synchronized(bitmapLock) {
                                        renderedBitmap = newBitmap
                                    }
                                    withContext(Dispatchers.Main) {
                                        fbWidth = w
                                        fbHeight = h
                                        ZoozLogger.i("NativeVncContent", "VNC resolution received: ${w}x${h}, clientId=$clientId")
                                    }

                                    if (oldBmp != null) {
                                        vncViewInstance?.post {
                                            if (!oldBmp.isRecycled) {
                                                oldBmp.recycle()
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        val buf = buffer
                        val bmp = bitmap
                        val pCanvas = patchCanvas
                        if (buf != null && bmp != null && pCanvas != null && currentW > 0 && currentH > 0) {
                            val requiredCapacity = currentW * currentH * 4
                            val dirty = if (buf.capacity() >= requiredCapacity) {
                                nativeBridge.copyFramebufferIfDirtyWithRect(clientId, buf, outRect)
                            } else {
                                false
                            }

                            if (dirty) {
                                buf.rewind()
                                val rx = outRect[0]
                                val ry = outRect[1]
                                val rw = outRect[2]
                                val rh = outRect[3]

                                var handled = false
                                try {
                                    if (rx == 0 && ry == 0 && rw == currentW && rh == currentH) {
                                        synchronized(bitmapLock) {
                                            bmp.copyPixelsFromBuffer(buf)
                                        }
                                        handled = true
                                    } else if (rw > 0 && rh > 0 && rx >= 0 && ry >= 0 && rx + rw <= currentW && ry + rh <= currentH && buf.capacity() >= rw * rh * 4) {
                                        var pBmp = patchBitmap
                                        if (pBmp == null || pBmp.width != rw || pBmp.height != rh) {
                                            if (pBmp != null && !pBmp.isRecycled) {
                                                pBmp.recycle()
                                            }
                                            pBmp = Bitmap.createBitmap(rw, rh, Bitmap.Config.ARGB_8888)
                                            patchBitmap = pBmp
                                        }
                                        if (pBmp != null) {
                                            buf.rewind()
                                            pBmp.copyPixelsFromBuffer(buf)
                                            synchronized(bitmapLock) {
                                                pCanvas.drawBitmap(pBmp, rx.toFloat(), ry.toFloat(), null)
                                            }
                                            handled = true
                                        }
                                    }
                                } catch (e: Exception) {
                                    handled = false
                                }

                                if (!handled) {
                                    buf.rewind()
                                    try {
                                        if (buf.capacity() >= requiredCapacity) {
                                            val fallbackDirty = nativeBridge.copyFramebufferIfDirty(clientId, buf)
                                            if (fallbackDirty) {
                                                buf.rewind()
                                                synchronized(bitmapLock) {
                                                    bmp.copyPixelsFromBuffer(buf)
                                                }
                                            }
                                        }
                                    } catch (_: Exception) {}
                                }

                                localLastActivityTime = System.currentTimeMillis()
                                vncViewInstance?.postInvalidateOnAnimation()
                            }
                        }
                    } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        ZoozLogger.e("NativeVncContent", "Exception in VNC frame loop: ${e.message}", e)
                    }

                    val idleTime = System.currentTimeMillis() - localLastActivityTime
                    val delayTime = if (desktopProfileMode == DesktopProfileMode.GAME_2D) 16L else if (idleTime < 500L) 16L else 48L
                    delay(delayTime)
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
            } finally {
                val pBmp = patchBitmap
                if (pBmp != null && !pBmp.isRecycled) {
                    runCatching { pBmp.recycle() }
                }
            }
        }
    }

    val nullPointerIcon = remember(context) {
        PointerIcon.getSystemIcon(context, PointerIcon.TYPE_NULL)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        if (errorMessage != null) {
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
                val fadeInAlpha by animateFloatAsState(
                    targetValue = 1f,
                    animationSpec = tween(220),
                    label = "VncFadeIn"
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .graphicsLayer { alpha = fadeInAlpha }
                        .pointerHoverIcon(ComposePointerIcon(nullPointerIcon))
                ) {
                    AndroidView(
                        factory = { ctx ->
                            VncDesktopView(ctx).apply {
                                vncViewInstance = this
                                pointerIcon = nullPointerIcon
                                isFocusable = true
                                isFocusableInTouchMode = true
                                requestFocus()
                            }
                        },
                        update = { vncView ->
                            vncViewInstance = vncView
                            vncView.pointerIcon = nullPointerIcon
                            vncView.setGamePointerCapture(gamePointerCapture)
                            vncView.updateState(
                                clientId = clientId,
                                bridge = nativeBridge,
                                renderedBitmap = bmp,
                                fbWidth = fbWidth,
                                fbHeight = fbHeight,
                                zoomScale = zoomScale,
                                panOffsetX = panOffsetX,
                                panOffsetY = panOffsetY,
                                trackpadSensitivity = trackpadSensitivity,
                                naturalScroll = naturalScroll,
                                onRequestKeyboard = onRequestKeyboard,
                                onZoomChange = { newZoom -> zoomScale = newZoom },
                                onPanChange = { newPanX, newPanY ->
                                    panOffsetX = newPanX
                                    panOffsetY = newPanY
                                }
                            )
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

class VncDesktopView(context: Context) : View(context) {

    @Volatile
    private var clientId: Long = -1L
    @Volatile
    private var bridge: NativeVncBridge? = null
    @Volatile
    private var renderedBitmap: Bitmap? = null
    @Volatile
    private var fbWidth: Int = 1280
    @Volatile
    private var fbHeight: Int = 720

    private var zoomScale: Float = 1f
    private var panOffsetX: Float = 0f
    private var panOffsetY: Float = 0f
    private var trackpadSensitivity: Float = 1.2f
    private var naturalScroll: Boolean = true
    private var onRequestKeyboard: () -> Unit = {}
    private var onZoomChange: (Float) -> Unit = {}
    private var onPanChange: (Float, Float) -> Unit = { _, _ -> }

    private var gamePointerCaptureState: Boolean = false

    fun setGamePointerCapture(capture: Boolean) {
        this.gamePointerCaptureState = capture
        if (!capture && hasPointerCapture()) {
            try { releasePointerCapture() } catch (_: Exception) {}
        } else if (capture && hasFocus() && hasWindowFocus()) {
            try { requestPointerCapture() } catch (_: Exception) {}
        }
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: android.graphics.Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        if (gamePointerCaptureState) {
            if (gainFocus) {
                try { requestPointerCapture() } catch (_: Exception) {}
            } else {
                if (hasPointerCapture()) {
                    try { releasePointerCapture() } catch (_: Exception) {}
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (gamePointerCaptureState) {
            if (hasWindowFocus && hasFocus()) {
                try { requestPointerCapture() } catch (_: Exception) {}
            } else {
                if (hasPointerCapture()) {
                    try { releasePointerCapture() } catch (_: Exception) {}
                }
            }
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        if (hasPointerCapture()) {
            try { releasePointerCapture() } catch (_: Exception) {}
        }
    }

    private val viewConfiguration = ViewConfiguration.get(context)
    private val touchSlop = viewConfiguration.scaledTouchSlop.toFloat()

    // Mouse & Cursor state
    private var currentMouseButtonMask = 0
    private var cursorX = 640f
    private var cursorY = 360f

    // Touchpad Gesture State Machine variables
    private var lastTapTime = 0L
    private var lastTapX = 0f
    private var lastTapY = 0f
    private var isDraggingAfterDoubleTap = false

    private var touchDownTime = 0L
    private var maxPointersInGesture = 1
    private var totalMoved = 0f
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var startTouchX = 0f
    private var startTouchY = 0f

    private var threeFingerFired = false
    private var initialSpan = 0f
    private var initialZoomScaleForPinch = 1f
    private var isPinchZooming = false
    private var initialCentroidX = 0f
    private var initialCentroidY = 0f

    private var verticalScrollAccumulator = 0f
    private var horizontalScrollAccumulator = 0f
    private val scrollStep = 20f

    private val paint = Paint().apply {
        isFilterBitmap = true
    }

    private val nullPointerIcon = PointerIcon.getSystemIcon(context, PointerIcon.TYPE_NULL)

    init {
        pointerIcon = nullPointerIcon
        isFocusable = true
        isFocusableInTouchMode = true
    }

    override fun onResolvePointerIcon(event: MotionEvent, pointerIndex: Int): PointerIcon {
        return nullPointerIcon
    }

    fun updateState(
        clientId: Long,
        bridge: NativeVncBridge,
        renderedBitmap: Bitmap?,
        fbWidth: Int,
        fbHeight: Int,
        zoomScale: Float,
        panOffsetX: Float,
        panOffsetY: Float,
        trackpadSensitivity: Float,
        naturalScroll: Boolean,
        onRequestKeyboard: () -> Unit,
        onZoomChange: (Float) -> Unit,
        onPanChange: (Float, Float) -> Unit
    ) {
        this.clientId = clientId
        this.bridge = bridge
        this.renderedBitmap = renderedBitmap
        this.fbWidth = fbWidth
        this.fbHeight = fbHeight
        this.zoomScale = zoomScale
        this.panOffsetX = panOffsetX
        this.panOffsetY = panOffsetY
        this.trackpadSensitivity = trackpadSensitivity
        this.naturalScroll = naturalScroll
        this.onRequestKeyboard = onRequestKeyboard
        this.onZoomChange = onZoomChange
        this.onPanChange = onPanChange
        invalidate()
    }

    override fun onDraw(canvas: AndroidCanvas) {
        super.onDraw(canvas)
        synchronized(bitmapLock) {
            val bmp = renderedBitmap ?: return
            if (bmp.isRecycled) return
            val canvasWidth = width.toFloat()
            val canvasHeight = height.toFloat()
            if (canvasWidth <= 0f || canvasHeight <= 0f || fbWidth <= 0 || fbHeight <= 0) return

            val scaleX = canvasWidth / fbWidth.toFloat()
            val scaleY = canvasHeight / fbHeight.toFloat()
            val baseScale = minOf(scaleX, scaleY)
            val finalScale = baseScale * zoomScale

            val imgWidth = fbWidth * finalScale
            val imgHeight = fbHeight * finalScale

            val offsetX = (canvasWidth - imgWidth) / 2f + panOffsetX
            val offsetY = (canvasHeight - imgHeight) / 2f + panOffsetY

            canvas.save()
            canvas.translate(offsetX, offsetY)
            canvas.scale(finalScale, finalScale)
            canvas.drawBitmap(bmp, 0f, 0f, paint)
            canvas.restore()
        }
    }

    private fun mapScreenToFb(x: Float, y: Float): Pair<Int, Int> {
        val canvasWidth = width.toFloat()
        val canvasHeight = height.toFloat()
        if (canvasWidth <= 0f || canvasHeight <= 0f || fbWidth <= 0 || fbHeight <= 0) return Pair(0, 0)

        val scaleX = canvasWidth / fbWidth.toFloat()
        val scaleY = canvasHeight / fbHeight.toFloat()
        val baseScale = minOf(scaleX, scaleY)
        val finalScale = baseScale * zoomScale

        val imgWidth = fbWidth * finalScale
        val imgHeight = fbHeight * finalScale

        val offsetX = (canvasWidth - imgWidth) / 2f + panOffsetX
        val offsetY = (canvasHeight - imgHeight) / 2f + panOffsetY

        val fbX = ((x - offsetX) / finalScale).coerceIn(0f, (fbWidth - 1).toFloat()).toInt()
        val fbY = ((y - offsetY) / finalScale).coerceIn(0f, (fbHeight - 1).toFloat()).toInt()
        return Pair(fbX, fbY)
    }

    private fun computeButtonMask(buttonState: Int): Int {
        var mask = 0
        if ((buttonState and MotionEvent.BUTTON_PRIMARY) != 0) mask = mask or 1
        if ((buttonState and MotionEvent.BUTTON_TERTIARY) != 0) mask = mask or 2
        if ((buttonState and MotionEvent.BUTTON_SECONDARY) != 0) mask = mask or 4
        return mask
    }

    private fun isPhysicalMouse(event: MotionEvent): Boolean {
        if (event.isFromSource(InputDevice.SOURCE_MOUSE)) return true
        if (event.pointerCount > 0 && event.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE) return true
        return false
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (isPhysicalMouse(event)) {
            val (fbX, fbY) = mapScreenToFb(event.x, event.y)
            cursorX = fbX.toFloat()
            cursorY = fbY.toFloat()

            when (event.actionMasked) {
                MotionEvent.ACTION_SCROLL -> {
                    val vScroll = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
                    val hScroll = event.getAxisValue(MotionEvent.AXIS_HSCROLL)
                    val b = bridge
                    val cid = clientId
                    if (b != null && cid > 0L) {
                        if (vScroll > 0f) { // WheelUp=8
                            b.sendPointerEvent(cid, fbX, fbY, currentMouseButtonMask or 8)
                            b.sendPointerEvent(cid, fbX, fbY, currentMouseButtonMask)
                        } else if (vScroll < 0f) { // WheelDown=16
                            b.sendPointerEvent(cid, fbX, fbY, currentMouseButtonMask or 16)
                            b.sendPointerEvent(cid, fbX, fbY, currentMouseButtonMask)
                        }
                        if (hScroll < 0f) { // WheelLeft=32
                            b.sendPointerEvent(cid, fbX, fbY, currentMouseButtonMask or 32)
                            b.sendPointerEvent(cid, fbX, fbY, currentMouseButtonMask)
                        } else if (hScroll > 0f) { // WheelRight=64
                            b.sendPointerEvent(cid, fbX, fbY, currentMouseButtonMask or 64)
                            b.sendPointerEvent(cid, fbX, fbY, currentMouseButtonMask)
                        }
                    }
                    return true
                }
                MotionEvent.ACTION_HOVER_MOVE -> {
                    currentMouseButtonMask = computeButtonMask(event.buttonState)
                    val b = bridge
                    val cid = clientId
                    if (b != null && cid > 0L) {
                        b.sendPointerEvent(cid, fbX, fbY, currentMouseButtonMask)
                    }
                    return true
                }
                MotionEvent.ACTION_HOVER_EXIT -> {
                    currentMouseButtonMask = 0
                    val b = bridge
                    val cid = clientId
                    if (b != null && cid > 0L) {
                        b.sendPointerEvent(cid, fbX, fbY, 0)
                    }
                    return true
                }
            }
        }
        return super.onGenericMotionEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isFocused) {
            requestFocus()
        }

        if (isPhysicalMouse(event)) {
            val (fbX, fbY) = mapScreenToFb(event.x, event.y)
            cursorX = fbX.toFloat()
            cursorY = fbY.toFloat()
            val b = bridge
            val cid = clientId

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_BUTTON_PRESS, MotionEvent.ACTION_MOVE -> {
                    var mask = computeButtonMask(event.buttonState)
                    if (event.actionMasked == MotionEvent.ACTION_DOWN && mask == 0) mask = 1
                    currentMouseButtonMask = mask
                    if (b != null && cid > 0L) {
                        b.sendPointerEvent(cid, fbX, fbY, currentMouseButtonMask)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_BUTTON_RELEASE -> {
                    currentMouseButtonMask = computeButtonMask(event.buttonState)
                    if (b != null && cid > 0L) {
                        b.sendPointerEvent(cid, fbX, fbY, currentMouseButtonMask)
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    currentMouseButtonMask = 0
                    if (b != null && cid > 0L) {
                        b.sendPointerEvent(cid, fbX, fbY, 0)
                    }
                }
            }
            return true
        }

        // Finger Touchpad Gesture State Machine
        val b = bridge
        val cid = clientId

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchDownTime = System.currentTimeMillis()
                maxPointersInGesture = 1
                totalMoved = 0f
                lastTouchX = event.x
                lastTouchY = event.y
                startTouchX = lastTouchX
                startTouchY = lastTouchY
                threeFingerFired = false
                initialSpan = 0f
                initialZoomScaleForPinch = zoomScale
                isPinchZooming = false
                initialCentroidX = lastTouchX
                initialCentroidY = lastTouchY
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.pointerCount > maxPointersInGesture) {
                    maxPointersInGesture = event.pointerCount
                }
                if (event.pointerCount == 2) {
                    val p1X = event.getX(0)
                    val p1Y = event.getY(0)
                    val p2X = event.getX(1)
                    val p2Y = event.getY(1)
                    initialSpan = kotlin.math.hypot((p1X - p2X).toDouble(), (p1Y - p2Y).toDouble()).toFloat()
                    initialZoomScaleForPinch = zoomScale
                    lastTouchX = (p1X + p2X) / 2f
                    lastTouchY = (p1Y + p2Y) / 2f
                } else if (event.pointerCount >= 3) {
                    var sumX = 0f
                    var sumY = 0f
                    for (i in 0 until event.pointerCount) {
                        sumX += event.getX(i)
                        sumY += event.getY(i)
                    }
                    initialCentroidX = sumX / event.pointerCount
                    initialCentroidY = sumY / event.pointerCount
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount > maxPointersInGesture) {
                    maxPointersInGesture = event.pointerCount
                }

                val timeSinceLastTap = touchDownTime - lastTapTime
                val isPotentialDoubleTap = timeSinceLastTap < 280L && kotlin.math.hypot(startTouchX - lastTapX, startTouchY - lastTapY) < touchSlop * 2.5f

                if (event.pointerCount == 1) {
                    val dx = event.x - lastTouchX
                    val dy = event.y - lastTouchY
                    lastTouchX = event.x
                    lastTouchY = event.y
                    val dist = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
                    totalMoved += dist

                    if (isPotentialDoubleTap && !isDraggingAfterDoubleTap && totalMoved > touchSlop) {
                        isDraggingAfterDoubleTap = true
                        if (b != null && cid > 0L) {
                            b.sendPointerEvent(cid, cursorX.toInt(), cursorY.toInt(), 1)
                        }
                    }

                    if (isDraggingAfterDoubleTap) {
                        val accel = if (dist > 10f) 1.8f else 1.0f
                        val sensitivity = trackpadSensitivity * accel
                        cursorX = (cursorX + dx * sensitivity).coerceIn(0f, fbWidth.toFloat())
                        cursorY = (cursorY + dy * sensitivity).coerceIn(0f, fbHeight.toFloat())
                        if (b != null && cid > 0L) {
                            b.sendPointerEvent(cid, cursorX.toInt(), cursorY.toInt(), 1)
                        }
                    } else {
                        val accel = when {
                            dist < 2f -> 0.75f
                            dist < 6f -> 1.0f
                            dist < 15f -> 1.5f
                            else -> 1.5f + (dist - 15f) * 0.2f
                        }.coerceAtMost(5.0f)

                        val sensitivity = trackpadSensitivity * accel
                        cursorX = (cursorX + dx * sensitivity).coerceIn(0f, fbWidth.toFloat())
                        cursorY = (cursorY + dy * sensitivity).coerceIn(0f, fbHeight.toFloat())

                        if (b != null && cid > 0L) {
                            b.sendPointerEvent(cid, cursorX.toInt(), cursorY.toInt(), 0)
                        }
                    }
                } else if (event.pointerCount == 2) {
                    val p1X = event.getX(0)
                    val p1Y = event.getY(0)
                    val p2X = event.getX(1)
                    val p2Y = event.getY(1)
                    val currentSpan = kotlin.math.hypot((p1X - p2X).toDouble(), (p1Y - p2Y).toDouble()).toFloat()
                    val currentMidpointX = (p1X + p2X) / 2f
                    val currentMidpointY = (p1Y + p2Y) / 2f

                    if (initialSpan == 0f) {
                        initialSpan = currentSpan
                        initialZoomScaleForPinch = zoomScale
                    }

                    val pinchThreshold = 35f
                    val spanDiff = kotlin.math.abs(currentSpan - initialSpan)
                    if (spanDiff > pinchThreshold || isPinchZooming) {
                        isPinchZooming = true
                        if (initialSpan > 0f) {
                            val newZoom = (initialZoomScaleForPinch * (currentSpan / initialSpan)).coerceIn(1.0f, 4.0f)
                            onZoomChange(newZoom)
                            if (newZoom <= 1.0f) {
                                onPanChange(0f, 0f)
                            }
                        }
                    } else {
                        val avgDx = ((p1X - lastTouchX) + (p2X - lastTouchX)) / 2f
                        val avgDy = ((p1Y - lastTouchY) + (p2Y - lastTouchY)) / 2f
                        val moveDist = kotlin.math.hypot(avgDx.toDouble(), avgDy.toDouble()).toFloat()
                        totalMoved += moveDist

                        if (zoomScale > 1.0f) {
                            val newPanX = (panOffsetX + avgDx).coerceIn(-fbWidth * (zoomScale - 1f), fbWidth * (zoomScale - 1f))
                            val newPanY = (panOffsetY + avgDy).coerceIn(-fbHeight * (zoomScale - 1f), fbHeight * (zoomScale - 1f))
                            onPanChange(newPanX, newPanY)
                        } else {
                            verticalScrollAccumulator += avgDy
                            horizontalScrollAccumulator += avgDx

                            if (kotlin.math.abs(verticalScrollAccumulator) >= scrollStep) {
                                val ticks = (kotlin.math.abs(verticalScrollAccumulator) / scrollStep).toInt()
                                val wheelButton = if (naturalScroll) {
                                    if (verticalScrollAccumulator < 0f) 16 else 8
                                } else {
                                    if (verticalScrollAccumulator < 0f) 8 else 16
                                }
                                if (b != null && cid > 0L) {
                                    repeat(ticks) {
                                        b.sendPointerEvent(cid, cursorX.toInt(), cursorY.toInt(), wheelButton)
                                        b.sendPointerEvent(cid, cursorX.toInt(), cursorY.toInt(), 0)
                                    }
                                }
                                verticalScrollAccumulator %= scrollStep
                            }

                            if (kotlin.math.abs(horizontalScrollAccumulator) >= scrollStep) {
                                val ticks = (kotlin.math.abs(horizontalScrollAccumulator) / scrollStep).toInt()
                                val wheelButton = if (horizontalScrollAccumulator < 0f) 64 else 32
                                if (b != null && cid > 0L) {
                                    repeat(ticks) {
                                        b.sendPointerEvent(cid, cursorX.toInt(), cursorY.toInt(), wheelButton)
                                        b.sendPointerEvent(cid, cursorX.toInt(), cursorY.toInt(), 0)
                                    }
                                }
                                horizontalScrollAccumulator %= scrollStep
                            }
                        }
                    }

                    lastTouchX = currentMidpointX
                    lastTouchY = currentMidpointY
                } else if (event.pointerCount >= 3) {
                    var sumX = 0f
                    var sumY = 0f
                    for (i in 0 until event.pointerCount) {
                        sumX += event.getX(i)
                        sumY += event.getY(i)
                    }
                    val centroidX = sumX / event.pointerCount
                    val centroidY = sumY / event.pointerCount
                    val totalDeltaX = centroidX - initialCentroidX
                    val totalDeltaY = centroidY - initialCentroidY
                    val centroidDist = kotlin.math.hypot(totalDeltaX.toDouble(), totalDeltaY.toDouble()).toFloat()
                    totalMoved += centroidDist

                    val threeFingerThreshold = 40f
                    if (!threeFingerFired && centroidDist > threeFingerThreshold) {
                        threeFingerFired = true
                        if (b != null && cid > 0L) {
                            if (kotlin.math.abs(totalDeltaY) > kotlin.math.abs(totalDeltaX)) {
                                if (totalDeltaY < 0f) {
                                    // Swipe Up: Alt + Tab
                                    sendKeyCombo(b, cid, 0xFFE9, 0xFF09)
                                } else {
                                    // Swipe Down: Ctrl + Alt + d
                                    sendKeyCombo(b, cid, 0xFFE3, 0xFFE9, 0x0064)
                                }
                            } else {
                                if (totalDeltaX > 0f) {
                                    // Swipe Right: Alt + Tab
                                    sendKeyCombo(b, cid, 0xFFE9, 0xFF09)
                                } else {
                                    // Swipe Left: Alt + Shift + Tab
                                    sendKeyCombo(b, cid, 0xFFE9, 0xFFE1, 0xFF09)
                                }
                            }
                        }
                    }
                }
            }
            MotionEvent.ACTION_UP -> {
                val releaseTime = System.currentTimeMillis()
                val duration = releaseTime - touchDownTime

                if (isDraggingAfterDoubleTap) {
                    if (b != null && cid > 0L) {
                        b.sendPointerEvent(cid, cursorX.toInt(), cursorY.toInt(), 0)
                    }
                    isDraggingAfterDoubleTap = false
                    lastTapTime = 0L
                } else {
                    if (maxPointersInGesture == 1) {
                        if (totalMoved < touchSlop && duration < 220L) {
                            val isDoubleTap = (releaseTime - lastTapTime) < 280L && kotlin.math.hypot(startTouchX - lastTapX, startTouchY - lastTapY) < touchSlop * 2.5f
                            if (isDoubleTap) {
                                if (b != null && cid > 0L) {
                                    b.sendPointerEvent(cid, cursorX.toInt(), cursorY.toInt(), 1)
                                    b.sendPointerEvent(cid, cursorX.toInt(), cursorY.toInt(), 0)
                                    b.sendPointerEvent(cid, cursorX.toInt(), cursorY.toInt(), 1)
                                    b.sendPointerEvent(cid, cursorX.toInt(), cursorY.toInt(), 0)
                                }
                                lastTapTime = 0L
                            } else {
                                val isBottomRightCorner = startTouchX >= width * 0.8f && startTouchY >= height * 0.85f
                                val isBottomLeftCorner = startTouchX <= width * 0.2f && startTouchY >= height * 0.85f
                                if (isBottomRightCorner) {
                                    if (b != null && cid > 0L) {
                                        b.sendPointerEvent(cid, cursorX.toInt(), cursorY.toInt(), 4)
                                        b.sendPointerEvent(cid, cursorX.toInt(), cursorY.toInt(), 0)
                                    }
                                } else if (isBottomLeftCorner) {
                                    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                                    val windowInsets = androidx.core.view.ViewCompat.getRootWindowInsets(this)
                                    val isKeyboardVisible = windowInsets?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) == true
                                    if (isKeyboardVisible) {
                                        imm?.hideSoftInputFromWindow(windowToken, 0)
                                    } else {
                                        imm?.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
                                    }
                                    onRequestKeyboard()
                                } else {
                                    if (b != null && cid > 0L) {
                                        b.sendPointerEvent(cid, cursorX.toInt(), cursorY.toInt(), 1)
                                        b.sendPointerEvent(cid, cursorX.toInt(), cursorY.toInt(), 0)
                                    }
                                }
                                lastTapTime = releaseTime
                                lastTapX = startTouchX
                                lastTapY = startTouchY
                            }
                        }
                    } else if (maxPointersInGesture == 2) {
                        if (!isPinchZooming && totalMoved < touchSlop && duration < 250L) {
                            if (b != null && cid > 0L) {
                                b.sendPointerEvent(cid, cursorX.toInt(), cursorY.toInt(), 4)
                                b.sendPointerEvent(cid, cursorX.toInt(), cursorY.toInt(), 0)
                            }
                        }
                    } else {
                        if (!threeFingerFired && totalMoved < touchSlop && duration < 300L) {
                            if (b != null && cid > 0L) {
                                sendKeyCombo(b, cid, 0xFFE9, 0xFFC0)
                            }
                        }
                    }
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                if (isDraggingAfterDoubleTap) {
                    if (b != null && cid > 0L) {
                        b.sendPointerEvent(cid, cursorX.toInt(), cursorY.toInt(), 0)
                    }
                    isDraggingAfterDoubleTap = false
                }
            }
        }
        return true
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (isSystemKey(keyCode)) {
            return super.onKeyDown(keyCode, event)
        }
        if (handleKeyEvent(keyCode, event, isDown = true)) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (isSystemKey(keyCode)) {
            return super.onKeyUp(keyCode, event)
        }
        if (handleKeyEvent(keyCode, event, isDown = false)) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun isSystemKey(keyCode: Int): Boolean {
        return keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
               keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
               keyCode == KeyEvent.KEYCODE_VOLUME_MUTE ||
               keyCode == KeyEvent.KEYCODE_POWER ||
               keyCode == KeyEvent.KEYCODE_BACK
    }

    private fun handleKeyEvent(keyCode: Int, event: KeyEvent, isDown: Boolean): Boolean {
        val b = bridge
        val cid = clientId
        if (b == null || cid <= 0L) return false

        val mappedKeysym = X11KeySymMapper.mapKeyCode(keyCode)
        if (mappedKeysym != 0) {
            b.sendKeyEvent(cid, mappedKeysym, isDown)
            return true
        }

        val metaState = event.metaState
        val isCtrlOrMetaActive = (metaState and (KeyEvent.META_CTRL_ON or KeyEvent.META_META_ON)) != 0

        val unicodeChar = if (isCtrlOrMetaActive) {
            event.getUnicodeChar(metaState and KeyEvent.META_CTRL_MASK.inv() and KeyEvent.META_META_MASK.inv())
        } else {
            event.getUnicodeChar(metaState)
        }

        if (unicodeChar > 0) {
            val keysym = X11KeySymMapper.mapChar(unicodeChar.toChar())
            if (keysym != 0) {
                b.sendKeyEvent(cid, keysym, isDown)
                return true
            }
        }

        return false
    }
}

private fun sendKeyCombo(bridge: NativeVncBridge, clientId: Long, vararg keysyms: Int) {
    keysyms.forEach { bridge.sendKeyEvent(clientId, it, true) }
    keysyms.reversed().forEach { bridge.sendKeyEvent(clientId, it, false) }
}
