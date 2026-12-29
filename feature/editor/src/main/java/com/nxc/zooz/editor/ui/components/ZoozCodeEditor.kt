package com.nxc.zooz.editor.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.nxc.zooz.editor.model.EditorSettings
import com.nxc.zooz.editor.plugin.manager.EditorPluginManager
import com.nxc.zooz.editor.renderer.ZoozEditorCanvasView
import com.nxc.zooz.editor.theme.EditorThemeModel

@Composable
fun ZoozCodeEditor(
    bufferId: Long,
    settings: EditorSettings,
    theme: EditorThemeModel,
    modifier: Modifier = Modifier,
    tabPath: String = "",
    documentRevision: Long = 0L,
    pluginManager: EditorPluginManager? = null,
    onDocumentEdited: (() -> Unit)? = null,
    onSaveShortcut: (() -> Unit)? = null,
    onFindShortcut: (() -> Unit)? = null,
    onCursorOrTextChange: ((cursorLine: Int, cursorCol: Int, currentLineText: String, bufferOffset: Int) -> Unit)? = null
) {
    val context = LocalContext.current
    val view = remember(bufferId) {
        ZoozEditorCanvasView(context, bufferId, settings, theme).apply {
            this.pluginManager = pluginManager
            bindDocument(bufferId, tabPath, documentRevision)
            this.onCursorOrTextChange = onCursorOrTextChange
            this.onDocumentEdited = onDocumentEdited
            this.onSaveShortcut = onSaveShortcut
            this.onFindShortcut = onFindShortcut
        }
    }

    LaunchedEffect(bufferId, documentRevision, pluginManager) {
        view.pluginManager = pluginManager
        view.bindDocument(bufferId, tabPath, documentRevision)
        view.onCursorOrTextChange = onCursorOrTextChange
        view.onDocumentEdited = onDocumentEdited
        view.onSaveShortcut = onSaveShortcut
        view.onFindShortcut = onFindShortcut
    }

    key(bufferId) {
        AndroidView(
            factory = { view },
            update = { canvasView ->
                canvasView.pluginManager = pluginManager
                canvasView.updateAppearance(settings, theme)
                canvasView.wordWrap = settings.wordWrap
                canvasView.onCursorOrTextChange = onCursorOrTextChange
                canvasView.onDocumentEdited = onDocumentEdited
                canvasView.onSaveShortcut = onSaveShortcut
                canvasView.onFindShortcut = onFindShortcut
                if (canvasView.bufferId != bufferId || canvasView.documentRevision != documentRevision) {
                    canvasView.bindDocument(bufferId, tabPath, documentRevision)
                }
            },
            modifier = modifier
        )
    }
}
