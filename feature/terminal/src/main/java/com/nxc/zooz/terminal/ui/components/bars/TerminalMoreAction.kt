package com.nxc.zooz.terminal.ui.components.bars

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
        offset = DpOffset(0.dp, 6.dp),
        shape = RoundedCornerShape(12.dp),
        containerColor = Color(0xFF141A24),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)),
        modifier = modifier.widthIn(min = 240.dp, max = 270.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            TerminalMenuItemRow(
                icon = Icons.Rounded.SelectAll,
                label = "Pilih Teks",
                color = Color(0xFF22D3EE),
                onClick = {
                    onDismissRequest()
                    onSelectText()
                }
            )

            TerminalMenuItemRow(
                icon = Icons.Rounded.ContentCopy,
                label = "Salin Output",
                color = Color(0xFF22D3EE),
                onClick = {
                    onDismissRequest()
                    onCopyOutput()
                }
            )

            TerminalMenuItemRow(
                icon = Icons.Rounded.Download,
                label = "Ekspor / Simpan Log",
                color = Color(0xFF2DD4BF),
                onClick = {
                    onDismissRequest()
                    onExportLogs()
                }
            )

            TerminalMenuItemRow(
                icon = Icons.Rounded.CleaningServices,
                label = "Bersihkan Layar",
                color = Color(0xFF2DD4BF),
                onClick = {
                    onDismissRequest()
                    onClearOutput()
                }
            )

            TerminalMenuItemRow(
                icon = Icons.Rounded.Keyboard,
                label = "Tombol Ekstra (Extra Keys)",
                color = Color(0xFF10B981),
                trailing = {
                    Switch(
                        checked = showExtraKeys,
                        onCheckedChange = null,
                        modifier = Modifier.scale(0.75f)
                    )
                },
                onClick = {
                    onToggleExtraKeys()
                }
            )

            HorizontalDivider(
                color = Color.White.copy(alpha = 0.08f),
                modifier = Modifier.padding(vertical = 4.dp)
            )

            TerminalMenuItemRow(
                icon = Icons.Rounded.Code,
                label = "Buka Code Editor",
                color = Color(0xFF22D3EE),
                onClick = {
                    onDismissRequest()
                    onOpenEditor()
                }
            )

            TerminalMenuItemRow(
                icon = Icons.Rounded.Language,
                label = "Browser View",
                color = Color(0xFF818CF8),
                onClick = {
                    onDismissRequest()
                    onOpenBrowser()
                }
            )

            HorizontalDivider(
                color = Color.White.copy(alpha = 0.08f),
                modifier = Modifier.padding(vertical = 4.dp)
            )

            TerminalMenuItemRow(
                icon = Icons.Rounded.Tune,
                label = "Pengaturan Cepat",
                color = Color(0xFF2DD4BF),
                onClick = {
                    onDismissRequest()
                    onOpenQuickSettings()
                }
            )

            TerminalMenuItemRow(
                icon = Icons.Rounded.RestartAlt,
                label = "Reset Sesi Terminal",
                color = Color(0xFFF59E0B),
                onClick = {
                    onDismissRequest()
                    onResetSession()
                }
            )

            TerminalMenuItemRow(
                icon = Icons.Rounded.Settings,
                label = "Pengaturan Kontainer",
                color = Color(0xFFCBD5E1),
                textColor = Color(0xFFCBD5E1),
                onClick = {
                    onDismissRequest()
                    onOpenSettings()
                }
            )
        }
    }
}

@Composable
private fun TerminalMenuItemRow(
    icon: ImageVector,
    label: String,
    color: Color,
    enabled: Boolean = true,
    textColor: Color = Color(0xFFE2E8F0),
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .background(color.copy(alpha = 0.14f), RoundedCornerShape(7.dp))
                            .border(1.dp, color.copy(alpha = 0.20f), RoundedCornerShape(7.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = color,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = label,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = textColor,
                        maxLines = 1
                    )
                }
                if (trailing != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    trailing()
                }
            }
        },
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
        modifier = Modifier
            .height(38.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp)),
        onClick = onClick
    )
}
