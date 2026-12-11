package com.nxc.zooz.editor.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.WrapText
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun EditorMoreAction(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    onRunInTerminal: () -> Unit,
    onOpenTerminal: (() -> Unit)? = null,
    onOpenBrowser: (() -> Unit)? = null,
    onFindReplace: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    wordWrapEnabled: Boolean,
    onToggleWordWrap: () -> Unit,
    onOpenEditorSettings: (() -> Unit)? = null,
    isEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        shape = RoundedCornerShape(16.dp),
        containerColor = Color(0xFF21222C),
        modifier = modifier
    ) {
        DropdownMenuItem(
            text = { Text("Run in Terminal", color = Color(0xFFF8F8F2)) },
            leadingIcon = {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color(0xFF50FA7B))
            },
            enabled = isEnabled,
            onClick = {
                onDismissRequest()
                onRunInTerminal()
            }
        )
        if (onOpenTerminal != null) {
            DropdownMenuItem(
                text = { Text("Buka Terminal", color = Color(0xFFF8F8F2)) },
                leadingIcon = {
                    Icon(Icons.Rounded.Terminal, contentDescription = null, tint = Color(0xFF50FA7B))
                },
                onClick = {
                    onDismissRequest()
                    onOpenTerminal()
                }
            )
        }
        if (onOpenBrowser != null) {
            DropdownMenuItem(
                text = { Text("Browser View", color = Color(0xFFF8F8F2)) },
                leadingIcon = {
                    Icon(Icons.Rounded.Language, contentDescription = null, tint = Color(0xFF8BE9FD))
                },
                onClick = {
                    onDismissRequest()
                    onOpenBrowser()
                }
            )
        }
        DropdownMenuItem(
            text = { Text("Find & Replace", color = Color(0xFFF8F8F2)) },
            leadingIcon = {
                Icon(Icons.Rounded.FindReplace, contentDescription = null, tint = Color(0xFF8BE9FD))
            },
            enabled = isEnabled,
            onClick = {
                onDismissRequest()
                onFindReplace()
            }
        )
        HorizontalDivider(color = Color(0xFF44475A))
        DropdownMenuItem(
            text = { Text("Undo", color = Color(0xFFF8F8F2)) },
            leadingIcon = {
                Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, tint = Color(0xFFBD93F9))
            },
            enabled = isEnabled,
            onClick = {
                onDismissRequest()
                onUndo()
            }
        )
        DropdownMenuItem(
            text = { Text("Redo", color = Color(0xFFF8F8F2)) },
            leadingIcon = {
                Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = null, tint = Color(0xFFBD93F9))
            },
            enabled = isEnabled,
            onClick = {
                onDismissRequest()
                onRedo()
            }
        )
        HorizontalDivider(color = Color(0xFF44475A))
        DropdownMenuItem(
            text = { Text(if (wordWrapEnabled) "Disable Word Wrap" else "Enable Word Wrap", color = Color(0xFFF8F8F2)) },
            leadingIcon = {
                Icon(Icons.AutoMirrored.Rounded.WrapText, contentDescription = null, tint = Color(0xFFFF79C6))
            },
            onClick = {
                onDismissRequest()
                onToggleWordWrap()
            }
        )
        DropdownMenuItem(
            text = { Text("Pengaturan Editor", color = Color(0xFFF8F8F2)) },
            leadingIcon = {
                Icon(Icons.Rounded.Tune, contentDescription = null, tint = Color(0xFF00E5CC))
            },
            onClick = {
                onDismissRequest()
                onOpenEditorSettings?.invoke()
            }
        )
    }
}
