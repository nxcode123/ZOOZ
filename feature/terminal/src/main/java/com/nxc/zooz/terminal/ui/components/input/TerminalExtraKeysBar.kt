package com.nxc.zooz.terminal.ui.components.input

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nxc.zooz.core.theme.TerminalCursorColor
import com.nxc.zooz.core.theme.TerminalTextDefault

private data class ExtraKeySpec(
    val label: String,
    val displayLabel: String = label,
    val actionKey: String = label
)

private val EXTRA_KEYS = listOf(
    ExtraKeySpec("ESC"),
    ExtraKeySpec("TAB"),
    ExtraKeySpec("CTRL+C", "C^C", "CTRL_C"),
    ExtraKeySpec("CTRL+D", "C^D", "CTRL_D"),
    ExtraKeySpec("CTRL+Z", "C^Z", "CTRL_Z"),
    ExtraKeySpec("CTRL+L", "C^L", "CTRL_L"),
    ExtraKeySpec("↑"),
    ExtraKeySpec("↓"),
    ExtraKeySpec("←"),
    ExtraKeySpec("→"),
    ExtraKeySpec("PGUP", "PgUp"),
    ExtraKeySpec("PGDN", "PgDn"),
    ExtraKeySpec("HOME", "Home"),
    ExtraKeySpec("END", "End"),
    ExtraKeySpec("F1"),
    ExtraKeySpec("F2"),
    ExtraKeySpec("F3"),
    ExtraKeySpec("F4"),
    ExtraKeySpec("F5"),
    ExtraKeySpec("F6"),
    ExtraKeySpec("F7"),
    ExtraKeySpec("F8"),
    ExtraKeySpec("F9"),
    ExtraKeySpec("F10"),
    ExtraKeySpec("F11"),
    ExtraKeySpec("F12")
)

@Composable
fun TerminalExtraKeysBar(
    ctrlActive: Boolean,
    altActive: Boolean,
    onToggleCtrl: () -> Unit,
    onToggleAlt: () -> Unit,
    onKeyClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF090D14))
            .border(width = 1.dp, color = Color(0xFF161F2E)),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        item {
            ToggleKeyButton(
                label = "CTRL",
                isActive = ctrlActive,
                onClick = onToggleCtrl
            )
        }

        item {
            ToggleKeyButton(
                label = "ALT",
                isActive = altActive,
                onClick = onToggleAlt
            )
        }

        items(EXTRA_KEYS, key = { it.label }) { spec ->
            ExtraKeyButton(
                label = spec.displayLabel,
                onClick = { onKeyClick(spec.actionKey) }
            )
        }
    }
}

@Composable
private fun ToggleKeyButton(
    label: String,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val bg = if (isActive) TerminalCursorColor else Color(0xFF141C29)
    val textCol = if (isActive) Color(0xFF002926) else TerminalTextDefault

    Box(
        modifier = Modifier
            .height(30.dp)
            .widthIn(min = 40.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(
                width = 1.dp,
                color = if (isActive) TerminalCursorColor else Color(0xFF222F45),
                shape = RoundedCornerShape(6.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textCol,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ExtraKeyButton(
    label: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(30.dp)
            .widthIn(min = 34.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF111722))
            .border(width = 1.dp, color = Color(0xFF1E2A3D), shape = RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = TerminalTextDefault,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}
