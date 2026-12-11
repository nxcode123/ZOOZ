package com.nxc.zooz.core.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nxc.zooz.core.theme.TerminalCanvasBg
import com.nxc.zooz.core.theme.TerminalTextDefault
import com.nxc.zooz.core.theme.ZoozErrorColor
import com.nxc.zooz.core.theme.ZoozSuccessColor
import com.nxc.zooz.core.theme.ZoozWarningColor

/** Colour-codes log lines by their [INFO] / [OK] / [ERROR] / [WARN] prefix. */
private fun lineColor(line: String, defaultColor: Color): Color = when {
    line.startsWith("[OK]", ignoreCase = true)
        || line.startsWith("[SUCCESS]", ignoreCase = true) -> ZoozSuccessColor
    line.startsWith("[ERROR]", ignoreCase = true)
        || line.startsWith("[FAIL]", ignoreCase = true)    -> ZoozErrorColor
    line.startsWith("[WARN]", ignoreCase = true)           -> ZoozWarningColor
    line.startsWith("[INFO]", ignoreCase = true)           -> Color(0xFF67E8F9) // cyan-300
    else                                                    -> defaultColor
}

/**
 * @param expand  When true the viewer fills its parent (use inside a weighted container).
 *                When false it clamps to [maxHeight] (default 260 dp).
 */
@Composable
fun ConsoleLogViewer(
    lines: List<String>,
    modifier: Modifier = Modifier,
    expand: Boolean = false,
    maxHeight: Dp = 260.dp
) {
    val context        = LocalContext.current
    val listState      = rememberLazyListState()
    val clipboardMgr   = LocalClipboardManager.current

    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) listState.animateScrollToItem(lines.lastIndex)
    }

    Column(modifier = modifier) {
        // ── Header bar ───────────────────────────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)
                )
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline,
                    shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)
                )
                .padding(horizontal = 12.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text     = "LOG",
                style    = MaterialTheme.typography.labelSmall,
                color    = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick  = {
                    val joined = lines.joinToString("\n")
                    clipboardMgr.setText(AnnotatedString(joined))
                    Toast.makeText(context, "Log berhasil disalin ke clipboard", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector         = Icons.Default.ContentCopy,
                    contentDescription  = "Salin log",
                    tint                = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier            = Modifier.size(16.dp)
                )
            }
        }

        // ── Log body ─────────────────────────────────────────────────────────
        val bodyModifier = if (expand) {
            Modifier
                .fillMaxSize()
                .background(
                    color = TerminalCanvasBg,
                    shape = RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp)
                )
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline,
                    shape = RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp)
                )
                .padding(10.dp)
        } else {
            Modifier
                .fillMaxWidth()
                .heightIn(min = 100.dp, max = maxHeight)
                .background(
                    color = TerminalCanvasBg,
                    shape = RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp)
                )
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline,
                    shape = RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp)
                )
                .padding(10.dp)
        }

        Box(modifier = bodyModifier) {
            if (lines.isEmpty()) {
                Text(
                    text       = "Menunggu log proses...",
                    color      = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace,
                    fontSize   = 12.sp
                )
            } else {
                SelectionContainer {
                    LazyColumn(state = listState) {
                        items(lines) { line ->
                            Text(
                                text       = line,
                                color      = lineColor(line, TerminalTextDefault),
                                fontFamily = FontFamily.Monospace,
                                fontSize   = 12.sp,
                                lineHeight = 17.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
