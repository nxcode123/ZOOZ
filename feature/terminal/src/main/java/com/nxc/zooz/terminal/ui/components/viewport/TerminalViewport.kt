package com.nxc.zooz.terminal.ui.components.viewport

import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.nxc.zooz.core.theme.TerminalCursorColor
import com.nxc.zooz.data.nativebridge.TerminalViewportState
import com.nxc.zooz.terminal.ui.components.input.TerminalInputField
import com.nxc.zooz.terminal.ui.components.input.TerminalInputView
import com.nxc.zooz.terminal.ui.components.input.TerminalPos
import com.nxc.zooz.terminal.ui.components.input.TerminalSelectionHelper
import com.nxc.zooz.terminal.ui.components.input.TerminalSelectionToolbar
import com.nxc.zooz.terminal.ui.components.input.terminalGestures
import com.nxc.zooz.terminal.ui.components.renderer.TerminalCanvas
import kotlin.math.max

@Composable
fun TerminalViewport(
    viewportState: TerminalViewportState?,
    fontSizeSp: Float,
    onGridSizeChanged: (cols: Int, rows: Int, widthPx: Float, heightPx: Float) -> Unit,
    onZoomFont: (deltaSp: Float) -> Unit,
    onSendInput: (String) -> Unit = {},
    onSendBackspace: () -> Unit = {},
    onShowSnackbar: (String) -> Unit = {},
    selectionStart: TerminalPos? = null,
    selectionEnd: TerminalPos? = null,
    onSelectionChanged: (TerminalPos?, TerminalPos?) -> Unit = { _, _ -> },
    ctrlActive: Boolean = false,
    altActive: Boolean = false,
    onResetCtrl: () -> Unit = {},
    onResetAlt: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val clipboardManager = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val haptic = LocalHapticFeedback.current

    var scrollOffsetLines by remember { mutableIntStateOf(0) }
    var pendingUrlToOpen by remember { mutableStateOf<String?>(null) }
    var terminalInputView by remember { mutableStateOf<TerminalInputView?>(null) }

    val totalLines = viewportState?.lines?.size ?: 0
    var prevTotalLines by remember { mutableIntStateOf(totalLines) }

    LaunchedEffect(totalLines) {
        val delta = totalLines - prevTotalLines
        if (delta > 0 && scrollOffsetLines > 0) {
            val displayRows = viewportState?.rows ?: 24
            val bottomStart = (totalLines - displayRows).coerceAtLeast(0)
            val maxScroll = max(viewportState?.scrollbackLinesCount ?: 0, bottomStart)
            scrollOffsetLines = (scrollOffsetLines + delta).coerceIn(0, maxScroll)
        }
        prevTotalLines = totalLines
    }

    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    val infiniteTransition = rememberInfiniteTransition(label = "cursor_blink")
    val cursorAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cursor_alpha"
    )

    val textPaint = remember(fontSizeSp) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textSize = with(density) { fontSizeSp.sp.toPx() }
        }
    }

    val bgPaint = remember { Paint() }
    val fontMetrics = textPaint.fontMetrics
    val cellHeightPx = max(10f, fontMetrics.descent - fontMetrics.ascent)
    val cellWidthPx = max(6f, textPaint.measureText("W"))
    val baselineOffset = -fontMetrics.ascent

    val latestViewport by rememberUpdatedState(viewportState)
    val latestCellWidth by rememberUpdatedState(cellWidthPx)
    val latestCellHeight by rememberUpdatedState(cellHeightPx)
    val latestScrollOffset by rememberUpdatedState(scrollOffsetLines)
    val latestIsSelecting by rememberUpdatedState(selectionStart != null)
    val latestSelectionStart by rememberUpdatedState(selectionStart)

    val clearSelection = remember(onSelectionChanged) {
        {
            onSelectionChanged(null, null)
        }
    }

    val hasActiveSelection = selectionStart != null || selectionEnd != null
    BackHandler(enabled = hasActiveSelection) {
        clearSelection()
    }

    Box(
        modifier = modifier
            .background(Color(0xFF07090D))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RectangleShape
            )
            .padding(4.dp)
            .onSizeChanged { size ->
                val usableWidth = size.width.toFloat()
                val usableHeight = size.height.toFloat()
                val cols = max(20, (usableWidth / cellWidthPx).toInt())
                val rows = max(8, (usableHeight / cellHeightPx).toInt())
                onGridSizeChanged(cols, rows, usableWidth, usableHeight)
            }
            .terminalGestures(
                density = density,
                viewportStateProducer = { latestViewport },
                cellWidthProducer = { latestCellWidth },
                cellHeightProducer = { latestCellHeight },
                scrollOffsetProducer = { latestScrollOffset },
                isSelectingProducer = { latestIsSelecting },
                onStartSelection = { cell ->
                    onSelectionChanged(cell, cell)
                },
                onClearSelection = clearSelection,
                onUpdateSelectionEnd = { end ->
                    onSelectionChanged(latestSelectionStart ?: end, end)
                },
                onDetectUrl = { row, col -> TerminalUrlHelper.detectUrlAt(latestViewport, row, col) },
                onOpenUrl = { url -> pendingUrlToOpen = url },
                onRequestFocusAndKeyboard = {
                    focusRequester.requestFocus()
                    terminalInputView?.showSoftInput()
                    keyboardController?.show()
                },
                onZoomFont = onZoomFont,
                onScrollLines = { delta ->
                    val vp = latestViewport
                    if (vp != null) {
                        val tLines = vp.lines.size
                        val dRows = vp.rows
                        val bStart = (tLines - dRows).coerceAtLeast(0)
                        val mScroll = max(vp.scrollbackLinesCount, bStart)
                        scrollOffsetLines = (scrollOffsetLines + delta).coerceIn(0, mScroll)
                    }
                },
                haptic = haptic
            )
    ) {
        TerminalInputField(
            focusRequester = focusRequester,
            onSendInput = { input ->
                scrollOffsetLines = 0
                onSendInput(input)
            },
            onSendBackspace = {
                scrollOffsetLines = 0
                onSendBackspace()
            },
            ctrlActive = ctrlActive,
            altActive = altActive,
            onResetCtrl = onResetCtrl,
            onResetAlt = onResetAlt,
            onViewCreated = { view ->
                terminalInputView = view
            }
        )

        TerminalCanvas(
            viewportState = viewportState,
            scrollOffsetLines = scrollOffsetLines,
            selectionStart = selectionStart,
            selectionEnd = selectionEnd,
            cellWidthPx = cellWidthPx,
            cellHeightPx = cellHeightPx,
            baselineOffset = baselineOffset,
            textPaint = textPaint,
            bgPaint = bgPaint,
            cursorAlpha = cursorAlpha
        )

        TerminalSelectionToolbar(
            visible = selectionStart != null && selectionEnd != null,
            onCopy = {
                val text = TerminalSelectionHelper.extractTextFromSelection(viewportState, selectionStart, selectionEnd)
                if (text.isNotEmpty()) {
                    clipboardManager.setText(AnnotatedString(text))
                    onShowSnackbar("Teks berhasil disalin ke clipboard.")
                }
                clearSelection()
            },
            onPaste = {
                val clipText = clipboardManager.getText()?.text
                if (!clipText.isNullOrEmpty()) {
                    scrollOffsetLines = 0
                    onSendInput(clipText)
                }
                clearSelection()
            },
            onSelectAll = {
                val rows = viewportState?.rows ?: 24
                val cols = viewportState?.cols ?: 80
                val tLines = viewportState?.lines?.size ?: 0
                val bStart = (tLines - rows).coerceAtLeast(0)
                val mScroll = max(viewportState?.scrollbackLinesCount ?: 0, bStart)
                val cScroll = scrollOffsetLines.coerceIn(0, mScroll)
                val sLine = (bStart - cScroll).coerceAtLeast(0)
                val eLine = (sLine + rows - 1).coerceAtMost((tLines - 1).coerceAtLeast(0))
                onSelectionChanged(TerminalPos(sLine, 0), TerminalPos(eLine, cols - 1))
            },
            onClose = clearSelection,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(10f)
        )

        AnimatedVisibility(
            visible = scrollOffsetLines > 0,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            FloatingActionButton(
                onClick = { scrollOffsetLines = 0 },
                containerColor = TerminalCursorColor,
                contentColor = Color(0xFF002926),
                shape = CircleShape,
                elevation = FloatingActionButtonDefaults.elevation(4.dp),
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Kembali ke Bawah",
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        val viewport = viewportState
        if (viewport != null) {
            val totalLines = viewport.lines.size
            val displayRows = viewport.rows
            val bottomStart = (totalLines - displayRows).coerceAtLeast(0)
            val maxScroll = max(viewport.scrollbackLinesCount, bottomStart)

            if (maxScroll > 0) {
                AnimatedVisibility(
                    visible = scrollOffsetLines > 0,
                    enter = fadeIn(animationSpec = tween(200)),
                    exit = fadeOut(animationSpec = tween(300)),
                    modifier = Modifier.align(Alignment.CenterEnd)
                ) {
                    val thumbHeightFraction = (displayRows.toFloat() / (displayRows + maxScroll)).coerceIn(0.15f, 1f)

                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(20.dp)
                            .padding(vertical = 6.dp, horizontal = 4.dp)
                            .pointerInput(maxScroll) {
                                var hasDragged = false
                                var downY = 0f
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        hasDragged = false
                                        downY = offset.y
                                    },
                                    onDrag = { change, dragAmount ->
                                        hasDragged = true
                                        change.consume()
                                        val trackHeight = size.height.toFloat()
                                        if (trackHeight > 0f) {
                                            val deltaLines = -(dragAmount.y / trackHeight * maxScroll).toInt()
                                            scrollOffsetLines = (scrollOffsetLines + deltaLines).coerceIn(0, maxScroll)
                                        }
                                    },
                                    onDragEnd = {
                                        if (!hasDragged) {
                                            val trackHeight = size.height.toFloat()
                                            if (trackHeight > 0f) {
                                                val tapRatio = (downY / trackHeight).coerceIn(0f, 1f)
                                                val targetScroll = ((1f - tapRatio) * maxScroll).toInt()
                                                scrollOffsetLines = targetScroll.coerceIn(0, maxScroll)
                                            }
                                        }
                                    },
                                    onDragCancel = {
                                        hasDragged = false
                                    }
                                )
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val trackH = size.height
                            val thumbH = max(30f, trackH * thumbHeightFraction)
                            val availableSpace = trackH - thumbH
                            val progress = if (maxScroll > 0) (scrollOffsetLines.toFloat() / maxScroll) else 0f
                            val thumbY = (1f - progress) * availableSpace

                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.05f),
                                topLeft = Offset(4f, 0f),
                                size = Size(size.width - 8f, trackH),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
                            )

                            drawRoundRect(
                                color = Color(0xFF00E5FF).copy(alpha = 0.85f),
                                topLeft = Offset(4f, thumbY),
                                size = Size(size.width - 8f, thumbH),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
                            )
                        }
                    }
                }
            }
        }

        TerminalUrlDialog(
            url = pendingUrlToOpen,
            onDismiss = { pendingUrlToOpen = null },
            onShowSnackbar = onShowSnackbar
        )
    }
}
