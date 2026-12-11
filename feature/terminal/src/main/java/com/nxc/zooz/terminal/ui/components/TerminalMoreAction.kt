package com.nxc.zooz.terminal.ui.components

import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun TerminalMoreAction(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    onClearOutput: () -> Unit,
    onCopyOutput: () -> Unit,
    onExportLogs: () -> Unit,
    onToggleExtraKeys: () -> Unit,
    isExtraKeysVisible: Boolean,
    onToggleKeepScreenOn: () -> Unit,
    keepScreenOn: Boolean,
    onResetSession: () -> Unit,
    onOpenQuickSettings: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenEditor: () -> Unit = {},
    onOpenBrowser: () -> Unit = {},
    onSelectText: () -> Unit,
    modifier: Modifier = Modifier
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.widthIn(min = 220.dp)
    ) {
        DropdownMenuItem(
            text = { Text("Pilih Teks") },
            leadingIcon = { Icon(Icons.Rounded.SelectAll, contentDescription = null) },
            onClick = {
                onDismissRequest()
                onSelectText()
            }
        )

        DropdownMenuItem(
            text = { Text("Salin Output") },
            leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
            onClick = {
                onDismissRequest()
                onCopyOutput()
            }
        )

        DropdownMenuItem(
            text = { Text("Ekspor / Simpan Log") },
            leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
            onClick = {
                onDismissRequest()
                onExportLogs()
            }
        )

        DropdownMenuItem(
            text = { Text("Bersihkan Layar") },
            leadingIcon = { Icon(Icons.Rounded.CleaningServices, contentDescription = null) },
            onClick = {
                onDismissRequest()
                onClearOutput()
            }
        )

        HorizontalDivider()

        DropdownMenuItem(
            text = { Text("Buka Code Editor") },
            leadingIcon = { Icon(Icons.Rounded.Code, contentDescription = null) },
            onClick = {
                onDismissRequest()
                onOpenEditor()
            }
        )

        DropdownMenuItem(
            text = { Text("Browser View") },
            leadingIcon = { Icon(Icons.Rounded.Language, contentDescription = null) },
            onClick = {
                onDismissRequest()
                onOpenBrowser()
            }
        )

        HorizontalDivider()

        DropdownMenuItem(
            text = { Text(if (isExtraKeysVisible) "Sembunyikan Tombol Ekstra" else "Tampilkan Tombol Ekstra") },
            leadingIcon = { Icon(Icons.Rounded.Keyboard, contentDescription = null) },
            trailingIcon = {
                if (isExtraKeysVisible) {
                    Icon(Icons.Rounded.Check, contentDescription = null)
                }
            },
            onClick = {
                onDismissRequest()
                onToggleExtraKeys()
            }
        )

        DropdownMenuItem(
            text = { Text(if (keepScreenOn) "Layar Tetap Nyala (Aktif)" else "Layar Tetap Nyala (Mati)") },
            leadingIcon = { Icon(Icons.Rounded.LightMode, contentDescription = null) },
            trailingIcon = {
                if (keepScreenOn) {
                    Icon(Icons.Rounded.Check, contentDescription = null)
                }
            },
            onClick = {
                onDismissRequest()
                onToggleKeepScreenOn()
            }
        )

        HorizontalDivider()

        DropdownMenuItem(
            text = { Text("Pengaturan Cepat") },
            leadingIcon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
            onClick = {
                onDismissRequest()
                onOpenQuickSettings()
            }
        )

        DropdownMenuItem(
            text = { Text("Reset Sesi Terminal") },
            leadingIcon = { Icon(Icons.Rounded.RestartAlt, contentDescription = null) },
            onClick = {
                onDismissRequest()
                onResetSession()
            }
        )

        DropdownMenuItem(
            text = { Text("Pengaturan Kontainer") },
            leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
            onClick = {
                onDismissRequest()
                onOpenSettings()
            }
        )
    }
}
