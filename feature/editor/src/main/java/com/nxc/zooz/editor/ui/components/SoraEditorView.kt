package com.nxc.zooz.editor.ui.components

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.InputType
import android.util.AttributeSet
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nxc.zooz.editor.data.settings.EditorSettingsStore
import com.nxc.zooz.editor.data.textmate.SoraTextMateManager
import com.nxc.zooz.editor.domain.model.EditorSettings
import com.nxc.zooz.editor.ui.theme.EditorTheme
import io.github.rosemoe.sora.event.ContentChangeEvent
import io.github.rosemoe.sora.event.SelectionChangeEvent
import io.github.rosemoe.sora.widget.CodeEditor

private class ZoozCodeEditor(context: Context) : CodeEditor(context) {

    var printMarginColumn: Int = 0

    init {
        isBlockLineEnabled = false
        runCatching {
            setDividerMargin(6f * resources.displayMetrics.density, 10f * resources.displayMetrics.density)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (printMarginColumn > 0) {
            drawPrintMargin(canvas)
        }
    }

    private fun drawPrintMargin(canvas: Canvas) {
        if (printMarginColumn <= 0) return
        val spaceWidth = textPaint.measureText(" ")
        val textRegionOffset = measureTextRegionOffset()
        val scrollX = offsetX.toFloat()
        val x = textRegionOffset + printMarginColumn * spaceWidth - scrollX
        if (x >= 0f && x <= width.toFloat()) {
            val marginPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = 0x408B949E.toInt()
                strokeWidth = 1f * resources.displayMetrics.density
            }
            canvas.drawLine(x, 0f, x, height.toFloat(), marginPaint)
        }
    }
}

@Composable
fun SoraEditorView(
    filePath: String,
    content: String,
    theme: EditorTheme = EditorTheme.DRACULA,
    settings: EditorSettings? = null,
    onContentChange: (String) -> Unit,
    onCursorChanged: (line: Int, col: Int) -> Unit = { _, _ -> },
    onEditorReady: (CodeEditor) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val store = remember(context) { EditorSettingsStore.getInstance(context) }
    val storedSettings by store.settingsState.collectAsStateWithLifecycle()
    val activeSettings = settings ?: storedSettings

    val latestOnChange by rememberUpdatedState(onContentChange)
    val latestOnCursor by rememberUpdatedState(onCursorChanged)
    var isProgrammaticUpdate by remember { mutableStateOf(false) }

    val activeTheme = remember(activeSettings.themeId, theme) {
        EditorTheme.entries.firstOrNull { it.id == activeSettings.themeId } ?: theme
    }

    val editor = remember {
        SoraTextMateManager.init(context)
        ZoozCodeEditor(context).apply {
            addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
                if ((bottom - top < oldBottom - oldTop) && hasFocus()) {
                    ensureSelectionVisible()
                }
            }
        }
    }

    LaunchedEffect(activeSettings, activeTheme) {
        val tf = EditorSettingsStore.loadTypeface(context, activeSettings)
        editor.typefaceText = tf
        editor.typefaceLineNumber = tf
        editor.setTextSize(activeSettings.fontSizeSp)
        editor.isLineNumberEnabled = activeSettings.showLineNumbers
        editor.isWordwrap = activeSettings.wordWrap
        editor.isHorizontalScrollBarEnabled = true
        editor.isVerticalScrollBarEnabled = true
        editor.tabWidth = activeSettings.tabSize.coerceAtLeast(1)
        editor.printMarginColumn = activeSettings.printMarginColumn

        runCatching {
            editor.isHighlightCurrentLine = activeSettings.highlightCurrentLine
        }

        val whitespaceFlags = if (activeSettings.renderWhitespace) {
            CodeEditor.FLAG_DRAW_WHITESPACE_LEADING or
                    CodeEditor.FLAG_DRAW_WHITESPACE_INNER or
                    CodeEditor.FLAG_DRAW_WHITESPACE_TRAILING
        } else {
            0
        }
        editor.setNonPrintablePaintingFlags(whitespaceFlags)

        editor.isLigatureEnabled = activeSettings.fontLigatures
        editor.isScalable = activeSettings.pinchToZoom

        runCatching {
            editor.props.stickyScroll = activeSettings.stickyScroll
        }

        editor.inputType = if (activeSettings.disableKeyboardSuggestions) {
            InputType.TYPE_CLASS_TEXT or
                    InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                    InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        } else {
            InputType.TYPE_CLASS_TEXT or
                    InputType.TYPE_TEXT_FLAG_MULTI_LINE
        }

        editor.setCursorBlinkPeriod(if (activeSettings.cursorBlinkEnabled) 500 else 0)

        activeTheme.applyTo(editor)
    }

    LaunchedEffect(filePath) {
        val lang = SoraTextMateManager.getLanguageForFile(filePath)
        editor.setEditorLanguage(lang)
        activeTheme.applyTo(editor)

        isProgrammaticUpdate = true
        editor.setText(content)
        isProgrammaticUpdate = false
        latestOnCursor(1, 1)
        onEditorReady(editor)
    }

    DisposableEffect(editor) {
        val contentSub = editor.subscribeEvent(ContentChangeEvent::class.java) { _, _ ->
            if (!isProgrammaticUpdate) {
                latestOnChange(editor.text.toString())
            }
        }
        val cursorSub = editor.subscribeEvent(SelectionChangeEvent::class.java) { event, _ ->
            latestOnCursor(event.left.line + 1, event.left.column + 1)
        }
        onDispose {
            contentSub.unsubscribe()
            cursorSub.unsubscribe()
            editor.release()
        }
    }

    AndroidView(
        factory = { editor },
        modifier = modifier
            .background(Color(activeTheme.bg))
            .padding(start = 6.dp)
    )
}
