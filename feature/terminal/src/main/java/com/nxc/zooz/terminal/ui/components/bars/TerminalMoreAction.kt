package com.nxc.zooz.terminal.ui.components.bars

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun TerminalMoreAction(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    onClearOutput: () -> Unit,
    onCopyOutput: () -> Unit,
    onExportLogs: () -> Unit,
    onResetSession: () -> Unit,
    onOpenQuickSettings: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenEditor: () -> Unit = {},
    onOpenBrowser: () -> Unit = {},
    onSelectText: () -> Unit,
    showExtraKeys: Boolean,
    onToggleExtraKeys: () -> Unit,
    modifier: Modifier = Modifier
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        shape = RoundedCornerShape(16.dp),
        containerColor = Color(0xFF21222C),
        modifier = modifier.widthIn(min = 220.dp)
    ) {
        DropdownMenuItem(
            text = { Text("Pilih Teks", color = Color(0xFFF8F8F2)) },
            leadingIcon = { Icon(Icons.Rounded.SelectAll, contentDescription = null, tint = Color(0xFF8BE9FD)) },
            onClick = {
                onDismissRequest()
                onSelectText()
            }
        )

        DropdownMenuItem(
            text = { Text("Salin Output", color = Color(0xFFF8F8F2)) },
            leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = Color(0xFF8BE9FD)) },
            onClick = {
                onDismissRequest()
                onCopyOutput()
            }
        )

        DropdownMenuItem(
            text = { Text("Ekspor / Simpan Log", color = Color(0xFFF8F8F2)) },
            leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null, tint = Color(0xFF8BE9FD)) },
            onClick = {
                onDismissRequest()
                onExportLogs()
            }
        )

        DropdownMenuItem(
            text = { Text("Bersihkan Layar", color = Color(0xFFF8F8F2)) },
            leadingIcon = { Icon(Icons.Rounded.CleaningServices, contentDescription = null, tint = Color(0xFF8BE9FD)) },
            onClick = {
                onDismissRequest()
                onClearOutput()
            }
        )

        DropdownMenuItem(
            text = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Tombol Ekstra (Extra Keys)", color = Color(0xFFF8F8F2))
                    Switch(
                        checked = showExtraKeys,
                        onCheckedChange = null,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            },
            leadingIcon = { Icon(Icons.Rounded.Keyboard, contentDescription = null, tint = Color(0xFF50FA7B)) },
            onClick = {
                onToggleExtraKeys()
            }
        )

        HorizontalDivider(color = Color(0xFF44475A))

        DropdownMenuItem(
            text = { Text("Buka Code Editor", color = Color(0xFFF8F8F2)) },
            leadingIcon = { Icon(Icons.Rounded.Code, contentDescription = null, tint = Color(0xFF50FA7B)) },
            onClick = {
                onDismissRequest()
                onOpenEditor()
            }
        )

        DropdownMenuItem(
            text = { Text("Browser View", color = Color(0xFFF8F8F2)) },
            leadingIcon = { Icon(Icons.Rounded.Language, contentDescription = null, tint = Color(0xFFBD93F9)) },
            onClick = {
                onDismissRequest()
                onOpenBrowser()
            }
        )

        HorizontalDivider(color = Color(0xFF44475A))

        DropdownMenuItem(
            text = { Text("Pengaturan Cepat", color = Color(0xFFF8F8F2)) },
            leadingIcon = { Icon(Icons.Rounded.Tune, contentDescription = null, tint = Color(0xFF00E5CC)) },
            onClick = {
                onDismissRequest()
                onOpenQuickSettings()
            }
        )

        DropdownMenuItem(
            text = { Text("Reset Sesi Terminal", color = Color(0xFFF8F8F2)) },
            leadingIcon = { Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = Color(0xFFFFB86C)) },
            onClick = {
                onDismissRequest()
                onResetSession()
            }
        )

        DropdownMenuItem(
            text = { Text("Pengaturan Kontainer", color = Color(0xFFF8F8F2)) },
            leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null, tint = Color(0xFF6272A4)) },
            onClick = {
                onDismissRequest()
                onOpenSettings()
            }
        )
    }
}
