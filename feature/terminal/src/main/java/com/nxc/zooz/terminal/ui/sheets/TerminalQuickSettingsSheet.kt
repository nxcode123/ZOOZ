package com.nxc.zooz.terminal.ui.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nxc.zooz.core.theme.TerminalCursorColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalQuickSettingsSheet(
    isOpen: Boolean,
    onDismiss: () -> Unit,
    fontSizeSp: Float,
    onAdjustFontSize: (Float) -> Unit,
    keepScreenOn: Boolean,
    onToggleKeepScreenOn: () -> Unit,
    isExtraKeysVisible: Boolean,
    onToggleExtraKeys: () -> Unit,
    onResetSession: () -> Unit
) {
    if (!isOpen) return

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0D121B)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Pengaturan Cepat Terminal",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Ukuran Huruf (Font Size)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${fontSizeSp.toInt()} sp",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onAdjustFontSize(-1f) }) {
                        Icon(Icons.Default.TextDecrease, contentDescription = "Perkecil")
                        Text(" - ")
                    }
                    OutlinedButton(onClick = { onAdjustFontSize(1f) }) {
                        Icon(Icons.Default.TextIncrease, contentDescription = "Perbesar")
                        Text(" + ")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Tombol Ekstra (Extra Keys)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isExtraKeysVisible) "Baris tombol khusus aktif" else "Baris tombol khusus disembunyikan",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = onToggleExtraKeys,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isExtraKeysVisible) TerminalCursorColor else Color(0xFF1E2838),
                        contentColor = if (isExtraKeysVisible) Color(0xFF002926) else TerminalCursorColor
                    )
                ) {
                    Text(if (isExtraKeysVisible) "Aktif" else "Mati")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Tetap Nyalakan Layar",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (keepScreenOn) "Layar tidak akan redup/mati otomatis" else "Mengikuti pengaturan sistem",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = onToggleKeepScreenOn,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (keepScreenOn) TerminalCursorColor else Color(0xFF1E2838),
                        contentColor = if (keepScreenOn) Color(0xFF002926) else TerminalCursorColor
                    )
                ) {
                    Text(if (keepScreenOn) "Aktif" else "Mati")
                }
            }

            Button(
                onClick = {
                    onDismiss()
                    onResetSession()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                Text("Reset Sesi / Mulai Ulang")
            }
        }
    }
}
