package com.nxc.zooz.terminal.ui.components.viewport

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import com.nxc.zooz.data.nativebridge.TerminalViewportState

object TerminalUrlHelper {
    fun detectUrlAt(vp: TerminalViewportState?, targetRow: Int, targetCol: Int): String? {
        if (vp == null || targetRow !in vp.lines.indices) return null
        val cols = vp.cols.coerceAtLeast(1)

        fun rowString(r: Int): String {
            val cells = vp.lines[r].cells
            return buildString(cols) {
                for (i in 0 until cols) {
                    val ch = if (i < cells.size) cells[i].c else ' '
                    append(if (ch == '\u0000') ' ' else ch)
                }
            }
        }

        var startRow = targetRow
        while (startRow > 0 && targetRow - startRow < 3) {
            val prev = rowString(startRow - 1)
            if (prev.length == cols && prev.last() != ' ') startRow-- else break
        }
        var endRow = targetRow
        while (endRow < vp.lines.lastIndex && endRow - targetRow < 3) {
            val curr = rowString(endRow)
            if (curr.length == cols && curr.last() != ' ') endRow++ else break
        }

        val combined = StringBuilder()
        var targetGlobalOffset = -1
        for (r in startRow..endRow) {
            if (r == targetRow) {
                targetGlobalOffset = combined.length + targetCol
            }
            combined.append(rowString(r).trimEnd())
        }

        if (targetGlobalOffset < 0) return null
        val urlRegex = Regex("""https?://[^\s<>"'`\]]+""")
        val match = urlRegex.findAll(combined.toString())
            .firstOrNull { targetGlobalOffset in it.range }
            ?: return null

        return match.value.trimEnd('.', ',', ';', ':')
    }

    fun openUrlInBrowser(context: Context, url: String, onFailure: () -> Unit) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            onFailure()
        }
    }
}

@Composable
fun TerminalUrlDialog(
    url: String?,
    onDismiss: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    if (url == null) return

    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Buka Tautan?") },
        text = {
            Text(
                text = url,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace
                )
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    TerminalUrlHelper.openUrlInBrowser(
                        context = context,
                        url = url,
                        onFailure = { onShowSnackbar("Tidak dapat membuka tautan di browser.") }
                    )
                }
            ) {
                Text("Buka")
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = {
                        clipboardManager.setText(AnnotatedString(url))
                        onDismiss()
                        onShowSnackbar("Tautan disalin ke clipboard.")
                    }
                ) {
                    Text("Salin")
                }
                TextButton(onClick = onDismiss) {
                    Text("Batal")
                }
            }
        }
    )
}
