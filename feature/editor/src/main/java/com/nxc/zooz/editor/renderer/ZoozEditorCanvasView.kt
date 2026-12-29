package com.nxc.zooz.editor.renderer

import android.content.Context
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.OverScroller
import com.nxc.zooz.editor.bridge.RustEditorBridge
import com.nxc.zooz.editor.input.ZoozInputConnection
import com.nxc.zooz.editor.lexer.ViewportLexer
import com.nxc.zooz.editor.model.EditorSettings
import com.nxc.zooz.editor.model.SearchMatch
import com.nxc.zooz.editor.storage.EditorSettingsStore
import com.nxc.zooz.editor.theme.EditorThemeModel
import kotlin.math.roundToInt

data class VisualSubLine(
    val logicalLineIndex: Int,
    val subLineIndex: Int,
    val isFirstSubLine: Boolean,
    val text: String,
    val startUtf16: Int,
    val endUtf16: Int,
    val lineStartBufferOffset: Int = 0
)

class ZoozEditorCanvasView(
    context: Context,
    var bufferId: Long,
    var settings: EditorSettings,
    var theme: EditorThemeModel
) : View(context) {

    fun updateAppearance(newSettings: EditorSettings, newTheme: EditorThemeModel) {
        if (settings == newSettings && theme == newTheme) return

        val fontOrSizeChanged = settings.fontPreset != newSettings.fontPreset ||
                settings.customFontPath != newSettings.customFontPath ||
                settings.fontSizeSp != newSettings.fontSizeSp ||
                settings.wordWrap != newSettings.wordWrap ||
                settings.lineSpacingMultiplier != newSettings.lineSpacingMultiplier

        settings = newSettings
        theme = newTheme
        wordWrap = newSettings.wordWrap

        val newTypeface = EditorSettingsStore.loadTypeface(context, newSettings)
        val newTextSize = (newSettings.fontSizeSp * resources.displayMetrics.scaledDensity).coerceAtLeast(1f)

        textPaint.typeface = newTypeface
        textPaint.textSize = newTextSize
        textPaint.color = newTheme.textNormal.toInt()

        tokenPaint.typeface = newTypeface
        tokenPaint.textSize = newTextSize

        gutterPaint.typeface = newTypeface
        gutterPaint.textSize = newTextSize
        gutterPaint.color = newTheme.gutterText.toInt()

        bgPaint.color = newTheme.bg.toInt()
        activeLineBgPaint.color = newTheme.currentLine.toInt()
        selectionPaint.color = newTheme.selectionBg.toInt()
        lineDividerPaint.color = newTheme.divider.toInt()
        cursorPaint.color = newTheme.keyword.toInt()

        if (fontOrSizeChanged) {
            rebuildVisualLines()
            requestLayout()
        }
        invalidate()
    }

    var tabPath: String = ""
        private set

    var documentRevision: Long = 0L
        private set

    var wordWrap: Boolean = settings.wordWrap
        set(value) {
            if (field != value) {
                field = value
                rebuildVisualLines()
                requestLayout()
                invalidate()
            }
        }

    private var lineCount: Int = 0
    private var cursorLine: Int = 0
    private var cursorCol: Int = 0

    var selectionStartUtf16: Int = 0
        private set
    var selectionEndUtf16: Int = 0
        private set

    val hasSelection: Boolean get() = selectionStartUtf16 != selectionEndUtf16
    val selMinUtf16: Int get() = minOf(selectionStartUtf16, selectionEndUtf16)
    val selMaxUtf16: Int get() = maxOf(selectionStartUtf16, selectionEndUtf16)

    var onCursorOrTextChange: ((cursorLine: Int, cursorCol: Int, currentLineText: String, bufferOffset: Int) -> Unit)? = null
    var onDocumentEdited: (() -> Unit)? = null
    var onSaveShortcut: (() -> Unit)? = null
    var onFindShortcut: (() -> Unit)? = null
    var pluginManager: com.nxc.zooz.editor.plugin.manager.EditorPluginManager? = null

    fun handleTypedChar(char: Char): Boolean {
        val pm = pluginManager ?: return false
        if (!pm.isEnabled("zooz.autopair")) return false

        val pairs = mapOf(
            '(' to ')',
            '[' to ']',
            '{' to '}',
            '"' to '"',
            '\'' to '\''
        )
        val closingChars = setOf(')', ']', '}', '"', '\'')

        val offset = getBufferOffset(cursorLine, cursorCol)
        val hasSel = hasSelection
        val start = if (hasSel) selMinUtf16 else offset
        val end = if (hasSel) selMaxUtf16 else offset

        if (!hasSel && char in closingChars) {
            val nextCharStr = getTextRange(start, start + 1)
            if (nextCharStr.isNotEmpty() && nextCharStr[0] == char) {
                clearSelectionAndSetCursor(start + 1)
                pm.dispatchEvent(com.nxc.zooz.editor.plugin.hooks.EditorHookEvent.Typing(bufferId, char, start))
                return true
            }
        }

        val closeChar = pairs[char]
        if (closeChar != null) {
            val pairStr = "$char$closeChar"
            val success = applyTextEdit(start, end, pairStr)
            if (success) {
                clearSelectionAndSetCursor(start + 1)
                pm.dispatchEvent(com.nxc.zooz.editor.plugin.hooks.EditorHookEvent.Typing(bufferId, char, start))
                return true
            }
        }

        return false
    }

    fun handleEnterKey(): Boolean {
        val pm = pluginManager ?: return false
        if (!pm.isEnabled("zooz.autopair")) return false

        val hasSel = hasSelection
        val start = if (hasSel) selMinUtf16 else getBufferOffset(cursorLine, cursorCol)
        val end = if (hasSel) selMaxUtf16 else start

        val currentLineText = lineCache[cursorLine] ?: try {
            RustEditorBridge.getLines(bufferId, cursorLine, 1).firstOrNull() ?: ""
        } catch (_: Throwable) { "" }

        val indent = currentLineText.takeWhile { it == ' ' || it == '\t' }

        val charBeforeCursor = if (cursorCol > 0 && cursorCol <= currentLineText.length) {
            currentLineText[cursorCol - 1]
        } else {
            null
        }

        val extraIndent = if (charBeforeCursor in listOf('{', '(', '[')) {
            if (indent.startsWith("\t")) {
                "\t"
            } else {
                " ".repeat(settings.tabSize.coerceAtLeast(1))
            }
        } else {
            ""
        }

        val textToInsert = "\n" + indent + extraIndent
        val success = applyTextEdit(start, end, textToInsert)
        if (success) {
            val newCursor = start + textToInsert.length
            clearSelectionAndSetCursor(newCursor)
            rebuildVisualLines()
            if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                invalidate()
            } else {
                postInvalidate()
            }
            pm.dispatchEvent(com.nxc.zooz.editor.plugin.hooks.EditorHookEvent.EnterPressed(bufferId, cursorLine))
            return true
        }
        return false
    }

    private var currentActionMode: android.view.ActionMode? = null

    private val lineCache = mutableMapOf<Int, String>()
    private val lexer = ViewportLexer(context)
    private val searchHighlights = mutableListOf<SearchMatch>()

    private val visualLines = mutableListOf<VisualSubLine>()
    private val DEFAULT_VISUAL_SUB_LINE = VisualSubLine(0, 0, true, "", 0, 0, 0)
    private var totalVisualLines: Int = 0
    private var maxScrollY: Int = 0
    private var maxScrollX: Int = 0
    private var gutterWidth: Float = 100f

    private val overScroller = OverScroller(context)

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        if (bufferId >= 0) {
            lineCount = try {
                RustEditorBridge.getLineCount(bufferId).coerceAtLeast(0)
            } catch (_: Throwable) {
                0
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        rebuildVisualLines()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        try {
            overScroller.forceFinished(true)
        } catch (_: Throwable) {
        }
    }

    private val textPaint = Paint().apply {
        isAntiAlias = true
        textSize = (settings.fontSizeSp * resources.displayMetrics.scaledDensity).coerceAtLeast(1f)
        color = theme.textNormal.toInt()
    }

    private val tokenPaint = Paint().apply {
        isAntiAlias = true
        textSize = (settings.fontSizeSp * resources.displayMetrics.scaledDensity).coerceAtLeast(1f)
    }

    private val gutterPaint = Paint().apply {
        isAntiAlias = true
        textSize = (settings.fontSizeSp * resources.displayMetrics.scaledDensity).coerceAtLeast(1f)
        color = theme.gutterText.toInt()
    }

    private val bgPaint = Paint().apply {
        color = theme.bg.toInt()
    }

    private val activeLineBgPaint = Paint().apply {
        color = theme.currentLine.toInt()
    }

    private val selectionPaint = Paint().apply {
        color = theme.selectionBg.toInt()
    }

    private val lineDividerPaint = Paint().apply {
        color = theme.divider.toInt()
        strokeWidth = 2f
    }

    private val cursorPaint = Paint().apply {
        color = theme.keyword.toInt()
        strokeWidth = 3f
    }

    private val inputConnection = ZoozInputConnection(this, bufferId)

    fun applyTextEdit(startUtf16: Int, endUtf16: Int, newText: String): Boolean {
        if (bufferId < 0) return false
        val success = try {
            RustEditorBridge.applyEdit(bufferId, startUtf16, endUtf16, newText)
        } catch (_: Throwable) {
            false
        }
        if (success) {
            lineCount = try {
                RustEditorBridge.getLineCount(bufferId).coerceAtLeast(0)
            } catch (_: Throwable) { 0 }
            lineCache.clear()
            lexer.invalidate()
            val newCursor = startUtf16 + newText.length
            clearSelectionAndSetCursor(newCursor)
            rebuildVisualLines()
            invalidate()
            notifyCursorOrTextChange()
            onDocumentEdited?.invoke()
        }
        return success
    }

    fun undo() {
        if (bufferId < 0) return
        val res = RustEditorBridge.undo(bufferId)
        if (res.success) {
            lineCount = try { RustEditorBridge.getLineCount(bufferId).coerceAtLeast(0) } catch (_: Throwable) { 0 }
            lineCache.clear()
            lexer.invalidate()
            clearSelectionAndSetCursor(res.newCursorOffset)
            rebuildVisualLines()
            invalidate()
            notifyCursorOrTextChange()
            onDocumentEdited?.invoke()
        }
    }

    fun redo() {
        if (bufferId < 0) return
        val res = RustEditorBridge.redo(bufferId)
        if (res.success) {
            lineCount = try { RustEditorBridge.getLineCount(bufferId).coerceAtLeast(0) } catch (_: Throwable) { 0 }
            lineCache.clear()
            lexer.invalidate()
            clearSelectionAndSetCursor(res.newCursorOffset)
            rebuildVisualLines()
            invalidate()
            notifyCursorOrTextChange()
            onDocumentEdited?.invoke()
        }
    }

    fun setSelection(start: Int, end: Int) {
        selectionStartUtf16 = start
        selectionEndUtf16 = end
        val (l, c) = getLineAndColForBufferOffset(end)
        cursorLine = l
        cursorCol = c
        inputConnection.setCursor(end)
        invalidate()
        notifyCursorOrTextChange()
    }

    fun setSelectionFromInputConnection(start: Int, end: Int) {
        selectionStartUtf16 = start
        selectionEndUtf16 = end
        val (l, c) = getLineAndColForBufferOffset(end)
        cursorLine = l
        cursorCol = c
        invalidate()
        notifyCursorOrTextChange()
    }

    fun clearSelection() {
        val end = selectionEndUtf16
        selectionStartUtf16 = end
        currentActionMode?.finish()
        currentActionMode = null
        invalidate()
        notifyCursorOrTextChange()
    }

    fun clearSelectionAndSetCursor(cursorOffset: Int) {
        selectionStartUtf16 = cursorOffset
        selectionEndUtf16 = cursorOffset
        val (l, c) = getLineAndColForBufferOffset(cursorOffset)
        cursorLine = l
        cursorCol = c
        inputConnection.setCursor(cursorOffset)
        currentActionMode?.finish()
        currentActionMode = null
        invalidate()
        notifyCursorOrTextChange()
    }

    private fun notifyCursorOrTextChange() {
        val currentLineText = lineCache[cursorLine] ?: ""
        val offset = getBufferOffset(cursorLine, cursorCol)
        onCursorOrTextChange?.invoke(cursorLine, cursorCol, currentLineText, offset)
    }

    fun getTextRange(startUtf16: Int, endUtf16: Int): String {
        val start = minOf(startUtf16, endUtf16).coerceAtLeast(0)
        val end = maxOf(startUtf16, endUtf16)
        if (start >= end || bufferId < 0 || lineCount <= 0) return ""

        val (startLine, startCol) = getLineAndColForBufferOffset(start)
        val (endLine, endCol) = getLineAndColForBufferOffset(end)

        val lines = try {
            RustEditorBridge.getLines(bufferId, startLine, endLine - startLine + 1)
        } catch (_: Throwable) {
            return ""
        }

        if (lines.isEmpty()) return ""

        if (startLine == endLine) {
            val line = lines[0]
            return line.substring(startCol.coerceIn(0, line.length), endCol.coerceIn(0, line.length))
        }

        val sb = StringBuilder()
        for (i in lines.indices) {
            val line = lines[i]
            if (i == 0) {
                sb.append(line.substring(startCol.coerceIn(0, line.length))).append("\n")
            } else if (i == lines.size - 1) {
                sb.append(line.substring(0, endCol.coerceIn(0, line.length)))
            } else {
                sb.append(line).append("\n")
            }
        }
        return sb.toString()
    }

    fun getLineAndColForBufferOffset(offset: Int): Pair<Int, Int> {
        if (bufferId < 0 || lineCount <= 0) return Pair(0, 0)
        var remaining = offset.coerceAtLeast(0)
        val rawLines = try {
            RustEditorBridge.getLines(bufferId, 0, lineCount)
        } catch (_: Throwable) {
            emptyList()
        }
        for ((idx, line) in rawLines.withIndex()) {
            val lineLen = line.length
            if (remaining <= lineLen) {
                return Pair(idx, remaining)
            }
            remaining -= (lineLen + 1)
        }
        val lastLineIdx = (rawLines.size - 1).coerceAtLeast(0)
        val lastLineLen = rawLines.getOrNull(lastLineIdx)?.length ?: 0
        return Pair(lastLineIdx, lastLineLen)
    }

    fun copySelectionToClipboard() {
        if (!hasSelection) return
        val selectedText = getTextRange(selMinUtf16, selMaxUtf16)
        if (selectedText.isNotEmpty()) {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            val clip = android.content.ClipData.newPlainText("Zooz Editor Text", selectedText)
            clipboard?.setPrimaryClip(clip)
        }
    }

    fun cutSelectionToClipboard() {
        if (!hasSelection) return
        copySelectionToClipboard()
        val start = selMinUtf16
        val end = selMaxUtf16
        applyTextEdit(start, end, "")
    }

    fun pasteFromClipboard() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
        val textToPaste = clipboard?.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
        if (textToPaste.isEmpty()) return

        val start = if (hasSelection) selMinUtf16 else getBufferOffset(cursorLine, cursorCol)
        val end = if (hasSelection) selMaxUtf16 else start
        applyTextEdit(start, end, textToPaste)
    }

    fun selectAll() {
        if (bufferId < 0 || lineCount <= 0) return
        var totalLen = 0
        val rawLines = try { RustEditorBridge.getLines(bufferId, 0, lineCount) } catch (_: Throwable) { emptyList() }
        for ((idx, line) in rawLines.withIndex()) {
            totalLen += line.length
            if (idx < rawLines.size - 1) totalLen += 1
        }
        setSelection(0, totalLen)
    }

    private val actionModeCallback = object : android.view.ActionMode.Callback {
        override fun onCreateActionMode(mode: android.view.ActionMode, menu: android.view.Menu): Boolean {
            currentActionMode = mode
            menu.add(0, android.view.Menu.FIRST, 0, "Copy")
                .setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS)
            menu.add(0, android.view.Menu.FIRST + 1, 1, "Cut")
                .setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS)
            menu.add(0, android.view.Menu.FIRST + 2, 2, "Paste")
                .setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS)
            menu.add(0, android.view.Menu.FIRST + 3, 3, "Select All")
                .setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS)
            return true
        }

        override fun onPrepareActionMode(mode: android.view.ActionMode, menu: android.view.Menu): Boolean = false

        override fun onActionItemClicked(mode: android.view.ActionMode, item: android.view.MenuItem): Boolean {
            when (item.itemId) {
                android.view.Menu.FIRST -> {
                    copySelectionToClipboard()
                    mode.finish()
                    return true
                }
                android.view.Menu.FIRST + 1 -> {
                    cutSelectionToClipboard()
                    mode.finish()
                    return true
                }
                android.view.Menu.FIRST + 2 -> {
                    pasteFromClipboard()
                    mode.finish()
                    return true
                }
                android.view.Menu.FIRST + 3 -> {
                    selectAll()
                    return true
                }
            }
            return false
        }

        override fun onDestroyActionMode(mode: android.view.ActionMode) {
            currentActionMode = null
        }
    }

    private val gestureListener = object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean {
            overScroller.forceFinished(true)
            return true
        }

        override fun onScroll(
            e1: MotionEvent?,
            e2: MotionEvent,
            distanceX: Float,
            distanceY: Float
        ): Boolean {
            val newX = if (wordWrap) 0 else (scrollX + distanceX.toInt()).coerceIn(0, maxScrollX.coerceAtLeast(0))
            val newY = (scrollY + distanceY.roundToInt()).coerceIn(0, maxScrollY)
            scrollTo(newX, newY)
            checkViewportCacheAndReload()
            invalidate()
            return true
        }

        override fun onFling(
            e1: MotionEvent?,
            e2: MotionEvent,
            velocityX: Float,
            velocityY: Float
        ): Boolean {
            val minX = 0
            val maxX = if (wordWrap) 0 else maxScrollX
            val minY = 0
            val maxY = maxScrollY

            overScroller.fling(
                scrollX,
                scrollY,
                -velocityX.toInt(),
                -velocityY.toInt(),
                minX,
                maxX,
                minY,
                maxY
            )
            postInvalidateOnAnimation()
            return true
        }

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            requestFocus()
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(this@ZoozEditorCanvasView, InputMethodManager.SHOW_IMPLICIT)
            if (hasSelection) {
                clearSelection()
            }
            handleTapAt(e.x, e.y)
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            handleLongPressAt(e.x, e.y)
        }
    }

    private val gestureDetector = GestureDetector(context, gestureListener)

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) {
            parent?.requestDisallowInterceptTouchEvent(true)
        }
        val handled = gestureDetector.onTouchEvent(event)
        if (!handled && event.action == MotionEvent.ACTION_UP) {
            performClick()
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        requestFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
        return true
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_SCROLL) {
            val vScroll = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
            val hScroll = event.getAxisValue(MotionEvent.AXIS_HSCROLL)

            if (vScroll != 0f || hScroll != 0f) {
                val lineHeight = (textPaint.textSize * settings.lineSpacingMultiplier).coerceAtLeast(1f)
                val scrollFactorY = lineHeight * 3f
                val charWidth = try { textPaint.measureText("m") } catch (_: Throwable) { 10f }
                val scrollFactorX = charWidth.coerceAtLeast(10f) * 3f

                val deltaY = (-vScroll * scrollFactorY).roundToInt()
                val deltaX = (-hScroll * scrollFactorX).roundToInt()

                val newY = (scrollY + deltaY).coerceIn(0, maxScrollY.coerceAtLeast(0))
                val newX = if (wordWrap) 0 else (scrollX + deltaX).coerceIn(0, maxScrollX.coerceAtLeast(0))

                if (newX != scrollX || newY != scrollY) {
                    scrollTo(newX, newY)
                    return true
                }
            }
        }
        return super.onGenericMotionEvent(event)
    }

    override fun computeScroll() {
        super.computeScroll()
        if (overScroller.computeScrollOffset()) {
            val clampedX = if (wordWrap) 0 else overScroller.currX.coerceIn(0, maxScrollX.coerceAtLeast(0))
            val clampedY = overScroller.currY.coerceIn(0, maxScrollY)
            scrollTo(clampedX, clampedY)
            postInvalidateOnAnimation()
        }
    }

    override fun scrollTo(x: Int, y: Int) {
        val validMaxX = maxScrollX.coerceAtLeast(0)
        val validMaxY = maxScrollY.coerceAtLeast(0)
        val clampedX = if (wordWrap) 0 else x.coerceIn(0, validMaxX)
        val clampedY = y.coerceIn(0, validMaxY)
        super.scrollTo(clampedX, clampedY)
        checkViewportCacheAndReload()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            val lineHeight = (textPaint.textSize * settings.lineSpacingMultiplier).coerceAtLeast(1f)
            val maxVIdx = (totalVisualLines - 1).coerceAtLeast(0)
            val startVIdx = (scrollY / lineHeight).toInt().coerceIn(0, maxVIdx)
            val visibleCount = Math.ceil((h / lineHeight).toDouble()).toInt() + 2
            val endVIdx = (startVIdx + visibleCount - 1).coerceIn(0, maxVIdx)

            val firstVisibleLogicalLine = visualLines.getOrNull(startVIdx)?.logicalLineIndex ?: 0
            val lastVisibleLogicalLine = visualLines.getOrNull(endVIdx)?.logicalLineIndex ?: firstVisibleLogicalLine

            loadViewportLines(firstVisibleLogicalLine, (lastVisibleLogicalLine - firstVisibleLogicalLine + 20).coerceAtLeast(60))
            rebuildVisualLines()
            scrollTo(scrollX, scrollY.coerceIn(0, maxScrollY))
            invalidate()
        }
    }

    fun loadViewportLines(startLine: Int = 0, requestedCount: Int = -1) {
        if (bufferId < 0) return
        try {
            lineCount = try {
                RustEditorBridge.getLineCount(bufferId).coerceAtLeast(0)
            } catch (_: Throwable) {
                0
            }
            if (lineCount <= 0) return

            val lineHeight = (textPaint.textSize * settings.lineSpacingMultiplier).coerceAtLeast(1f)
            val h = height
            val defaultCount = if (h > 0) Math.max(60, Math.ceil((h / lineHeight).toDouble()).toInt() + 20) else 60
            val count = if (requestedCount > 0) requestedCount else defaultCount

            val safeStart = startLine.coerceIn(0, (lineCount - 1).coerceAtLeast(0))
            val endLine = (safeStart + count - 1).coerceAtMost(lineCount - 1)
            val targetEnd = (endLine + 20).coerceAtMost(lineCount - 1)

            val missingLines = (safeStart..targetEnd).filter { !lineCache.containsKey(it) }
            if (missingLines.isNotEmpty()) {
                val fetchStart = missingLines.first()
                val fetchCount = (missingLines.last() - fetchStart + 1).coerceAtLeast(60)
                val fetchedLines = RustEditorBridge.getLines(bufferId, fetchStart, fetchCount)
                for ((idx, lineText) in fetchedLines.withIndex()) {
                    lineCache[fetchStart + idx] = lineText
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun checkViewportCacheAndReload() {
        if (bufferId < 0 || totalVisualLines <= 0) return
        val lineHeight = (textPaint.textSize * settings.lineSpacingMultiplier).coerceAtLeast(1f)
        val maxVIdx = (totalVisualLines - 1).coerceAtLeast(0)
        val startVIdx = (scrollY / lineHeight).toInt().coerceIn(0, maxVIdx)
        val visibleCount = Math.ceil((height / lineHeight).toDouble()).toInt() + 2
        val endVIdx = (startVIdx + visibleCount - 1).coerceIn(0, maxVIdx)

        val firstVisibleLogicalLine = visualLines.getOrNull(startVIdx)?.logicalLineIndex ?: 0
        val lastVisibleLogicalLine = visualLines.getOrNull(endVIdx)?.logicalLineIndex ?: firstVisibleLogicalLine

        var hasMissing = false
        val targetEnd = (lastVisibleLogicalLine + 20).coerceAtMost(lineCount - 1)
        for (l in firstVisibleLogicalLine..targetEnd) {
            if (!lineCache.containsKey(l)) {
                hasMissing = true
                break
            }
        }
        if (hasMissing) {
            loadViewportLines(firstVisibleLogicalLine, (lastVisibleLogicalLine - firstVisibleLogicalLine + 20).coerceAtLeast(60))
            rebuildVisualLines()
            scrollTo(scrollX, scrollY.coerceIn(0, maxScrollY))
            invalidate()
        }
    }



    fun setDocument(newBufferId: Long, newTabPath: String = "", newRevision: Long = 0L) {
        bindDocument(newBufferId, newTabPath, newRevision)
    }

    fun bindDocument(newBufferId: Long, newTabPath: String = "", newRevision: Long = 0L) {
        try {
            val bufferChanged = (this.bufferId != newBufferId || (newTabPath.isNotEmpty() && this.tabPath != newTabPath))
            this.bufferId = newBufferId
            this.tabPath = newTabPath
            this.documentRevision = newRevision
            inputConnection.bufferId = newBufferId

            if (bufferChanged) {
                lineCache.clear()
                lexer.invalidate()
                searchHighlights.clear()
                inputConnection.setCursor(0)

                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.restartInput(this)

                lineCount = if (newBufferId >= 0) {
                    try {
                        RustEditorBridge.getLineCount(newBufferId).coerceAtLeast(0)
                    } catch (_: Throwable) {
                        0
                    }
                } else {
                    0
                }
                cursorLine = 0
                cursorCol = 0
                selectionStartUtf16 = 0
                selectionEndUtf16 = 0

                scrollTo(0, 0)
            } else {
                if (newBufferId >= 0) {
                    lineCount = try {
                        RustEditorBridge.getLineCount(newBufferId).coerceAtLeast(0)
                    } catch (e: Throwable) {
                        0
                    }
                }
            }

            val lineHeight = (textPaint.textSize * settings.lineSpacingMultiplier).coerceAtLeast(1f)
            val initialCount = if (height > 0) Math.max(60, Math.ceil((height / lineHeight).toDouble()).toInt() + 20) else 60
            loadViewportLines(0, initialCount)

            post {
                rebuildVisualLines()
                requestLayout()
                invalidate()
            }

            val validMaxY = maxScrollY.coerceAtLeast(0)
            val validMaxX = maxScrollX.coerceAtLeast(0)
            scrollTo(
                if (wordWrap) 0 else scrollX.coerceIn(0, validMaxX),
                scrollY.coerceIn(0, validMaxY)
            )
            notifyCursorOrTextChange()
        } catch (_: Throwable) {
        }
    }

    fun rebuildVisualLines() {
        try {
            visualLines.clear()
            val charWidth = try { textPaint.measureText("m") } catch (_: Throwable) { 0f }
            if (width <= 0 || height <= 0 || charWidth <= 0f) {
                totalVisualLines = 0
                maxScrollY = 0
                maxScrollX = 0
                return
            }

            if (bufferId < 0) {
                totalVisualLines = 0
                maxScrollY = 0
                maxScrollX = 0
                return
            }

            val rawCount = if (lineCount > 0) lineCount else try { RustEditorBridge.getLineCount(bufferId) } catch (_: Throwable) {
                0
            }
            val count = rawCount.coerceAtLeast(0)

            val maxDigits = count.coerceAtLeast(1).toString().length.coerceAtLeast(3)
            gutterWidth = gutterPaint.measureText("9".repeat(maxDigits)) + 40f

            val paddingRight = 40f
            val availableTextWidth = (width.toFloat() - gutterWidth - paddingRight).coerceAtLeast(charWidth * 4f)

            val rawLines = if (count > 0) {
                try {
                    val missing = (0 until count).any { !lineCache.containsKey(it) }
                    if (missing) {
                        loadViewportLines(0, Math.max(60, count))
                    }
                    (0 until count).map { lineCache[it] ?: "" }
                } catch (_: Throwable) {
                    emptyList()
                }
            } else {
                emptyList()
            }
            var maxLinePixelWidth = 0f
            var currentLineStartBufferOffset = 0

            if (rawLines.isEmpty()) {
                visualLines.add(DEFAULT_VISUAL_SUB_LINE)
            } else {
                for ((i, lineText) in rawLines.withIndex()) {
                    val lineLen = textPaint.measureText(lineText)
                    if (lineLen > maxLinePixelWidth) {
                        maxLinePixelWidth = lineLen
                    }

                    if (lineText.isEmpty()) {
                        visualLines.add(
                            VisualSubLine(
                                logicalLineIndex = i,
                                subLineIndex = 0,
                                isFirstSubLine = true,
                                text = "",
                                startUtf16 = 0,
                                endUtf16 = 0,
                                lineStartBufferOffset = currentLineStartBufferOffset
                            )
                        )
                        currentLineStartBufferOffset += 1
                        continue
                    }

                    if (wordWrap && availableTextWidth > 0f) {
                        var start = 0
                        val len = lineText.length
                        var subIdx = 0
                        val measured = FloatArray(1)
                        while (start < len) {
                            val rawCharCount = textPaint.breakText(lineText, start, len, true, availableTextWidth, measured)
                            val countNeeded = rawCharCount.coerceAtLeast(1)
                            val end = (start + countNeeded).coerceIn(0, len)
                            if (start >= end) break
                            val subText = lineText.substring(start.coerceIn(0, len), end.coerceIn(0, len))
                            visualLines.add(
                                VisualSubLine(
                                    logicalLineIndex = i,
                                    subLineIndex = subIdx,
                                    isFirstSubLine = (subIdx == 0),
                                    text = subText,
                                    startUtf16 = start,
                                    endUtf16 = end,
                                    lineStartBufferOffset = currentLineStartBufferOffset
                                )
                            )
                            start = end
                            subIdx++
                        }
                    } else {
                        visualLines.add(
                            VisualSubLine(
                                logicalLineIndex = i,
                                subLineIndex = 0,
                                isFirstSubLine = true,
                                text = lineText,
                                startUtf16 = 0,
                                endUtf16 = lineText.length,
                                lineStartBufferOffset = currentLineStartBufferOffset
                            )
                        )
                    }
                    currentLineStartBufferOffset += lineText.length + 1
                }
            }

            totalVisualLines = visualLines.size
            val lineHeight = (textPaint.textSize * settings.lineSpacingMultiplier).coerceAtLeast(1f)
            val topPadding = paddingTop.toFloat()
            val contentHeight = (totalVisualLines * lineHeight) + topPadding + (lineHeight * 2f)
            maxScrollY = (contentHeight - height).toInt().coerceAtLeast(0)
            if (contentHeight <= height) {
                maxScrollY = 0
                scrollTo(scrollX, 0)
            } else {
                scrollTo(scrollX, scrollY.coerceIn(0, maxScrollY))
            }
            maxScrollX = if (wordWrap) 0 else (maxLinePixelWidth + gutterWidth - width + paddingRight).coerceAtLeast(0f).toInt()

        } catch (_: Throwable) {
            totalVisualLines = 0
            maxScrollY = 0
            maxScrollX = 0
        }
    }

    private fun handleTapAt(tapX: Float, tapY: Float) {
        if (bufferId < 0 || totalVisualLines <= 0) return
        val canvasX = tapX + scrollX
        val canvasY = tapY + scrollY
        val lineHeight = (textPaint.textSize * settings.lineSpacingMultiplier).coerceAtLeast(1f)
        val vIdx = (canvasY / lineHeight).toInt().coerceIn(0, (totalVisualLines - 1).coerceAtLeast(0))
        val subLine = visualLines.getOrNull(vIdx) ?: return

        cursorLine = subLine.logicalLineIndex
        val textStartX = gutterWidth + 20f
        val relativeX = (canvasX - textStartX).coerceAtLeast(0f)
        val subCol = getCharOffsetForX(subLine.text, relativeX)
        cursorCol = (subLine.startUtf16 + subCol).coerceAtLeast(0)

        val bufferOffset = getBufferOffset(cursorLine, cursorCol)
        selectionStartUtf16 = bufferOffset
        selectionEndUtf16 = bufferOffset
        inputConnection.setCursor(bufferOffset)
        invalidate()
        notifyCursorOrTextChange()
    }

    private fun handleLongPressAt(tapX: Float, tapY: Float) {
        if (bufferId < 0 || totalVisualLines <= 0) return
        val canvasX = tapX + scrollX
        val canvasY = tapY + scrollY
        val lineHeight = (textPaint.textSize * settings.lineSpacingMultiplier).coerceAtLeast(1f)
        val vIdx = (canvasY / lineHeight).toInt().coerceIn(0, (totalVisualLines - 1).coerceAtLeast(0))
        val subLine = visualLines.getOrNull(vIdx) ?: return

        val textStartX = gutterWidth + 20f
        val relativeX = (canvasX - textStartX).coerceAtLeast(0f)
        val subCol = getCharOffsetForX(subLine.text, relativeX)
        val colInLine = (subLine.startUtf16 + subCol).coerceAtLeast(0)

        val lineText = lineCache[subLine.logicalLineIndex] ?: ""
        if (lineText.isEmpty()) return

        var wordStart = colInLine.coerceIn(0, lineText.length)
        var wordEnd = colInLine.coerceIn(0, lineText.length)

        fun isWordChar(c: Char) = c.isLetterOrDigit() || c == '_'

        if (wordStart < lineText.length && !isWordChar(lineText[wordStart]) && wordStart > 0 && isWordChar(lineText[wordStart - 1])) {
            wordStart--
        }

        if (wordStart < lineText.length && isWordChar(lineText[wordStart])) {
            while (wordStart > 0 && isWordChar(lineText[wordStart - 1])) {
                wordStart--
            }
            while (wordEnd < lineText.length && isWordChar(lineText[wordEnd])) {
                wordEnd++
            }
        } else {
            wordEnd = (wordStart + 1).coerceAtMost(lineText.length)
        }

        val selStart = subLine.lineStartBufferOffset + wordStart
        val selEnd = subLine.lineStartBufferOffset + wordEnd

        setSelection(selStart, selEnd)
        post {
            try {
                startActionMode(actionModeCallback, android.view.ActionMode.TYPE_FLOATING)
            } catch (_: Throwable) {
                startActionMode(actionModeCallback)
            }
        }
    }

    private fun getCharOffsetForX(text: String, x: Float): Int {
        if (text.isEmpty() || x <= 0f) return 0
        var best = 0
        var minDiff = Float.MAX_VALUE
        val len = text.length
        for (i in 0..len) {
            val sub = text.substring(0, i.coerceIn(0, len))
            val w = textPaint.measureText(sub)
            val diff = kotlin.math.abs(w - x)
            if (diff < minDiff) {
                minDiff = diff
                best = i
            }
        }
        return best
    }

    private fun getBufferOffset(logicalLine: Int, col: Int): Int {
        if (bufferId < 0) return 0
        val count = if (lineCount > 0) lineCount else try { RustEditorBridge.getLineCount(bufferId).coerceAtLeast(0) } catch (_: Throwable) { 0 }
        if (count <= 0) return 0
        val limit = logicalLine.coerceIn(0, count - 1)
        val safeCount = (limit + 1).coerceAtLeast(0)
        val safeStart = 0.coerceAtLeast(0)
        val rawLines = if (safeCount > 0) try { RustEditorBridge.getLines(bufferId, safeStart, safeCount) } catch (_: Throwable) { emptyList() } else emptyList()
        var offset = 0
        for (i in 0 until limit) {
            offset += (rawLines.getOrNull(i)?.length ?: 0) + 1
        }
        val currentLineText = rawLines.getOrNull(limit) ?: ""
        offset += col.coerceIn(0, currentLineText.length)
        return offset
    }

    private val langId: String
        get() {
            val ext = tabPath.substringAfterLast('.', "").lowercase()
            return when (ext) {
                "rs" -> "rust"
                "kt", "kts" -> "kotlin"
                "py" -> "python"
                "js" -> "javascript"
                "ts" -> "typescript"
                "c", "h" -> "c"
                "cpp", "hpp", "cc" -> "cpp"
                "json" -> "json"
                "html", "htm" -> "html"
                "css" -> "css"
                "sh", "bash" -> "shell"
                else -> "text"
            }
        }

    private fun getTokenColor(tokenType: Int): Int {
        return when (tokenType) {
            1 -> theme.keyword.toInt()
            2 -> theme.literal.toInt()
            3 -> theme.comment.toInt()
            4 -> theme.literal.toInt()
            5 -> theme.function.toInt()
            6 -> theme.function.toInt()
            7 -> theme.operator.toInt()
            else -> theme.textNormal.toInt()
        }
    }

    override fun onCheckIsTextEditor(): Boolean = true

    override fun onCreateInputConnection(outAttrs: EditorInfo?): InputConnection {
        outAttrs?.inputType = EditorInfo.TYPE_CLASS_TEXT or
                EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE or
                EditorInfo.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        return inputConnection
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (bufferId < 0) return super.onKeyDown(keyCode, event)

        if (event.isCtrlPressed) {
            when (keyCode) {
                KeyEvent.KEYCODE_C -> {
                    copySelectionToClipboard()
                    return true
                }
                KeyEvent.KEYCODE_X -> {
                    cutSelectionToClipboard()
                    return true
                }
                KeyEvent.KEYCODE_V -> {
                    pasteFromClipboard()
                    return true
                }
                KeyEvent.KEYCODE_S -> {
                    onSaveShortcut?.invoke()
                    return true
                }
                KeyEvent.KEYCODE_Z -> {
                    if (event.isShiftPressed) redo() else undo()
                    return true
                }
                KeyEvent.KEYCODE_Y -> {
                    redo()
                    return true
                }
                KeyEvent.KEYCODE_F -> {
                    onFindShortcut?.invoke()
                    return true
                }
                KeyEvent.KEYCODE_A -> {
                    selectAll()
                    return true
                }
                KeyEvent.KEYCODE_MOVE_HOME -> {
                    clearSelectionAndSetCursor(0)
                    return true
                }
                KeyEvent.KEYCODE_MOVE_END -> {
                    val lastLine = (lineCount - 1).coerceAtLeast(0)
                    val lastLineText = getLineText(lastLine)
                    clearSelectionAndSetCursor(getBufferOffset(lastLine, lastLineText.length))
                    return true
                }
            }
        }

        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                moveCursorLeft()
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                moveCursorRight()
                return true
            }
            KeyEvent.KEYCODE_DPAD_UP -> {
                moveCursorUp()
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                moveCursorDown()
                return true
            }
            KeyEvent.KEYCODE_MOVE_HOME -> {
                cursorCol = 0
                clearSelectionAndSetCursor(getBufferOffset(cursorLine, 0))
                return true
            }
            KeyEvent.KEYCODE_MOVE_END -> {
                val lineText = getLineText(cursorLine)
                cursorCol = lineText.length
                clearSelectionAndSetCursor(getBufferOffset(cursorLine, cursorCol))
                return true
            }
            KeyEvent.KEYCODE_PAGE_UP -> {
                moveCursorPageUp()
                return true
            }
            KeyEvent.KEYCODE_PAGE_DOWN -> {
                moveCursorPageDown()
                return true
            }
            KeyEvent.KEYCODE_DEL -> {
                val hasSel = hasSelection
                val start = if (hasSel) selMinUtf16 else (getBufferOffset(cursorLine, cursorCol) - 1).coerceAtLeast(0)
                val end = if (hasSel) selMaxUtf16 else getBufferOffset(cursorLine, cursorCol)
                if (start < end) {
                    applyTextEdit(start, end, "")
                }
                return true
            }
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                val handled = handleEnterKey()
                if (handled) return true
                val hasSel = hasSelection
                val start = if (hasSel) selMinUtf16 else getBufferOffset(cursorLine, cursorCol)
                val end = if (hasSel) selMaxUtf16 else start
                applyTextEdit(start, end, "\n")
                return true
            }
            KeyEvent.KEYCODE_TAB -> {
                val hasSel = hasSelection
                val start = if (hasSel) selMinUtf16 else getBufferOffset(cursorLine, cursorCol)
                val end = if (hasSel) selMaxUtf16 else start

                val lineText = getLineText(cursorLine)
                val prefixWord = getWordBeforeCursor(lineText, cursorCol)
                if (prefixWord.isNotEmpty()) {
                    val snippets = com.nxc.zooz.editor.plugin.vsix.VsixSnippetImporter.loadAllSnippets(context)
                    val matched = snippets.firstOrNull { snip ->
                        snip.prefix.any { it.equals(prefixWord, ignoreCase = false) }
                    }
                    if (matched != null) {
                        val expansion = com.nxc.zooz.editor.plugin.vsix.VsixSnippetImporter.expandSnippet(matched.body)
                        val wordStart = start - prefixWord.length
                        if (wordStart >= 0) {
                            applyTextEdit(wordStart, end, expansion.expandedText)
                            return true
                        }
                    }
                }

                applyTextEdit(start, end, "    ")
                return true
            }
        }

        val unicode = event.unicodeChar
        if (unicode > 0 && unicode != '\n'.code && unicode != '\r'.code && unicode != '\t'.code) {
            val char = unicode.toChar()
            val handled = handleTypedChar(char)
            if (handled) return true

            val charStr = char.toString()
            val hasSel = hasSelection
            val start = if (hasSel) selMinUtf16 else getBufferOffset(cursorLine, cursorCol)
            val end = if (hasSel) selMaxUtf16 else start
            applyTextEdit(start, end, charStr)
            return true
        }

        return super.onKeyDown(keyCode, event)
    }

    private fun moveCursorLeft() {
        val currentOffset = getBufferOffset(cursorLine, cursorCol)
        val newOffset = (currentOffset - 1).coerceAtLeast(0)
        clearSelectionAndSetCursor(newOffset)
    }

    private fun moveCursorRight() {
        val currentOffset = getBufferOffset(cursorLine, cursorCol)
        val newOffset = currentOffset + 1
        clearSelectionAndSetCursor(newOffset)
    }

    private fun moveCursorUp() {
        if (cursorLine > 0) {
            val newLine = cursorLine - 1
            val maxCol = (lineCache[newLine] ?: "").length
            val newCol = cursorCol.coerceIn(0, maxCol)
            clearSelectionAndSetCursor(getBufferOffset(newLine, newCol))
        }
    }

    private fun moveCursorDown() {
        if (cursorLine < lineCount - 1) {
            val newLine = cursorLine + 1
            val maxCol = (lineCache[newLine] ?: "").length
            val newCol = cursorCol.coerceIn(0, maxCol)
            clearSelectionAndSetCursor(getBufferOffset(newLine, newCol))
        }
    }

    private fun moveCursorPageUp() {
        val lineHeight = (textPaint.textSize * settings.lineSpacingMultiplier).coerceAtLeast(1f)
        val pageLines = ((height / lineHeight).toInt()).coerceAtLeast(1)
        val newLine = (cursorLine - pageLines).coerceAtLeast(0)
        val maxCol = (lineCache[newLine] ?: getLineText(newLine)).length
        val newCol = cursorCol.coerceIn(0, maxCol)
        clearSelectionAndSetCursor(getBufferOffset(newLine, newCol))
    }

    private fun moveCursorPageDown() {
        val lineHeight = (textPaint.textSize * settings.lineSpacingMultiplier).coerceAtLeast(1f)
        val pageLines = ((height / lineHeight).toInt()).coerceAtLeast(1)
        val newLine = (cursorLine + pageLines).coerceAtMost((lineCount - 1).coerceAtLeast(0))
        val maxCol = (lineCache[newLine] ?: getLineText(newLine)).length
        val newCol = cursorCol.coerceIn(0, maxCol)
        clearSelectionAndSetCursor(getBufferOffset(newLine, newCol))
    }

    override fun onDraw(canvas: AndroidCanvas) {
        super.onDraw(canvas)
        try {
            val charWidth = try { textPaint.measureText("m") } catch (_: Throwable) { 0f }
            if (width <= 0 || height <= 0 || charWidth <= 0f) return

            val leftEdge = scrollX.toFloat()
            val topEdge = scrollY.toFloat()

            if (bufferId < 0) {
                canvas.drawRect(leftEdge, topEdge, leftEdge + width, topEdge + height, bgPaint)
                return
            }

            if (visualLines.isEmpty()) {
                visualLines.add(DEFAULT_VISUAL_SUB_LINE)
                totalVisualLines = visualLines.size
            }

            val lineHeight = (textPaint.textSize * settings.lineSpacingMultiplier).coerceAtLeast(1f)
            val textStartX = gutterWidth + 20f

            val maxVIdx = (totalVisualLines - 1).coerceAtLeast(0)
            val startVIdx = (scrollY / lineHeight).toInt().coerceIn(0, maxVIdx)
            val visibleCount = ((height / lineHeight).toInt() + 2).coerceAtLeast(1)
            val endVIdx = (startVIdx + visibleCount - 1).coerceIn(startVIdx, maxVIdx)

            // 1. Area Teks Kode (Code Text Area) with clipping
            canvas.save()
            canvas.clipRect(leftEdge + gutterWidth, topEdge, leftEdge + width, topEdge + height)

            // Draw editor background inside clip area
            canvas.drawRect(leftEdge, topEdge, leftEdge + width, topEdge + height, bgPaint)

            // Current line background highlight
            if (settings.highlightCurrentLine) {
                for (vIdx in startVIdx..endVIdx) {
                    val subLine = visualLines.getOrNull(vIdx) ?: continue
                    if (subLine.logicalLineIndex == cursorLine) {
                        val topY = vIdx * lineHeight
                        canvas.drawRect(leftEdge, topY, leftEdge + width, topY + lineHeight, activeLineBgPaint)
                    }
                }
            }

            // Text selection background highlight
            if (hasSelection) {
                val selMin = selMinUtf16
                val selMax = selMaxUtf16

                for (vIdx in startVIdx..endVIdx) {
                    val subLine = visualLines.getOrNull(vIdx) ?: continue
                    val subStart = subLine.lineStartBufferOffset + subLine.startUtf16
                    val subEnd = subLine.lineStartBufferOffset + subLine.endUtf16

                    if (subStart < selMax && subEnd >= selMin) {
                        val localStart = (selMin - subStart).coerceIn(0, subLine.text.length)
                        val localEnd = (selMax - subStart).coerceIn(0, subLine.text.length)
                        if (localStart < localEnd) {
                            val topY = vIdx * lineHeight
                            val prefixText = subLine.text.substring(0, localStart)
                            val selText = subLine.text.substring(localStart, localEnd)
                            val leftX = textStartX + textPaint.measureText(prefixText)
                            val widthX = textPaint.measureText(selText)
                            canvas.drawRect(leftX, topY, leftX + widthX, topY + lineHeight, selectionPaint)
                        }
                    }
                }
            }

            for (vIdx in startVIdx..endVIdx) {
                val subLine = visualLines.getOrNull(vIdx) ?: continue
                val topY = vIdx * lineHeight
                val y = topY + textPaint.textSize * 0.9f
                val currentTextX = textStartX

                // Draw default text
                canvas.drawText(subLine.text, currentTextX, y, textPaint)

                // Draw syntax highlighted token spans
                if (subLine.text.isNotEmpty()) {
                    val safeLineIndex = subLine.logicalLineIndex.coerceAtLeast(0)
                    val safeCount = 1.coerceAtLeast(0)
                    val tokens = try {
                        lexer.tokenizeLines(bufferId, langId, safeLineIndex, safeCount)
                    } catch (_: Throwable) {
                        emptyList()
                    }
                    val lineLen = subLine.text.length
                    for (token in tokens) {
                        if (token.line == subLine.logicalLineIndex) {
                            val sStart = (token.startCol - subLine.startUtf16).coerceIn(0, lineLen)
                            val sEnd = (token.endCol - subLine.startUtf16).coerceIn(0, lineLen)
                            if (sStart < sEnd) {
                                val chunk = subLine.text.substring(sStart, sEnd)
                                val prefix = subLine.text.substring(0, sStart)
                                val chunkX = currentTextX + textPaint.measureText(prefix)
                                tokenPaint.color = getTokenColor(token.tokenType)
                                canvas.drawText(chunk, chunkX, y, tokenPaint)
                            }
                        }
                    }
                }

                // Draw cursor if on this subLine
                if (subLine.logicalLineIndex == cursorLine) {
                    val nextSubLineIsSameLogical = visualLines.getOrNull(vIdx + 1)?.logicalLineIndex == cursorLine
                    if (cursorCol >= subLine.startUtf16 && (cursorCol < subLine.endUtf16 || !nextSubLineIsSameLogical)) {
                        val lineLen = subLine.text.length
                        val cursorSubCol = (cursorCol - subLine.startUtf16).coerceIn(0, lineLen)
                        val prefix = subLine.text.substring(0, cursorSubCol)
                        val cursorX = currentTextX + textPaint.measureText(prefix)
                        canvas.drawLine(cursorX, topY, cursorX, topY + lineHeight, cursorPaint)
                    }
                }
            }
            canvas.restore()

            // 2. Sticky Gutter di Kiri (Sticky Gutter on the left)
            if (settings.showLineNumbers) {
                // Solid background box for gutter
                canvas.drawRect(leftEdge, topEdge, leftEdge + gutterWidth, topEdge + height, bgPaint)

                // Line numbers
                for (vIdx in startVIdx..endVIdx) {
                    val subLine = visualLines.getOrNull(vIdx) ?: continue
                    if (subLine.isFirstSubLine) {
                        val topY = vIdx * lineHeight
                        val y = topY + textPaint.textSize * 0.9f
                        canvas.drawText((subLine.logicalLineIndex + 1).toString(), leftEdge + 20f, y, gutterPaint)
                    }
                }

                // Vertical gutter divider line
                canvas.drawLine(leftEdge + gutterWidth, topEdge, leftEdge + gutterWidth, topEdge + height, lineDividerPaint)
            }
        } catch (_: Throwable) {
            // Guard against any canvas drawing error
        }
    }

    private fun getLineText(lineIndex: Int): String {
        val lines = RustEditorBridge.getLines(bufferId, lineIndex, 1)
        return if (lines.isNotEmpty()) lines[0] else ""
    }

    private fun getWordBeforeCursor(lineText: String, col: Int): String {
        val safeCol = col.coerceIn(0, lineText.length)
        var start = safeCol
        while (start > 0 && (lineText[start - 1].isLetterOrDigit() || lineText[start - 1] == '_')) {
            start--
        }
        return lineText.substring(start, safeCol)
    }
}
