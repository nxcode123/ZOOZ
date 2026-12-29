package com.nxc.zooz.editor.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun EditorMoreAction(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    onRunInTerminal: () -> Unit,
    onOpenTerminal: (() -> Unit)? = null,
    onOpenBrowser: (() -> Unit)? = null,
    onFindReplace: () -> Unit,
    onOpenEditorSettings: (() -> Unit)? = null,
    isEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        offset = DpOffset(0.dp, 6.dp),
        shape = RoundedCornerShape(12.dp),
        containerColor = Color(0xFF141A24),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)),
        modifier = modifier.widthIn(min = 200.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            EditorMenuItemRow(
                icon = Icons.Rounded.PlayArrow,
                label = "Run in Terminal",
                color = Color(0xFF10B981),
                enabled = isEnabled,
                onClick = {
                    onDismissRequest()
                    onRunInTerminal()
                }
            )
            if (onOpenTerminal != null) {
                EditorMenuItemRow(
                    icon = Icons.Rounded.Terminal,
                    label = "Buka Terminal",
                    color = Color(0xFF2DD4BF),
                    enabled = true,
                    onClick = {
                        onDismissRequest()
                        onOpenTerminal()
                    }
                )
            }
            if (onOpenBrowser != null) {
                EditorMenuItemRow(
                    icon = Icons.Rounded.Language,
                    label = "Browser View",
                    color = Color(0xFF818CF8),
                    enabled = true,
                    onClick = {
                        onDismissRequest()
                        onOpenBrowser()
                    }
                )
            }
            EditorMenuItemRow(
                icon = Icons.Rounded.FindReplace,
                label = "Find & Replace",
                color = Color(0xFF22D3EE),
                enabled = isEnabled,
                onClick = {
                    onDismissRequest()
                    onFindReplace()
                }
            )
            HorizontalDivider(
                color = Color.White.copy(alpha = 0.08f),
                modifier = Modifier.padding(vertical = 4.dp)
            )
            EditorMenuItemRow(
                icon = Icons.Rounded.Tune,
                label = "Pengaturan Editor",
                color = Color(0xFFCBD5E1),
                enabled = true,
                textColor = Color(0xFFCBD5E1),
                onClick = {
                    onDismissRequest()
                    onOpenEditorSettings?.invoke()
                }
            )
        }
    }
}

@Composable
private fun EditorMenuItemRow(
    icon: ImageVector,
    label: String,
    color: Color,
    enabled: Boolean = true,
    textColor: Color = Color(0xFFE2E8F0),
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = {
            Row(
                verticalAlignment = Alignment.CenterVertically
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
                    color = textColor
                )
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
