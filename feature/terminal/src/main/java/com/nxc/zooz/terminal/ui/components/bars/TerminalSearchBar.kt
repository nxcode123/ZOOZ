package com.nxc.zooz.terminal.ui.components.bars

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nxc.zooz.core.theme.TerminalCursorColor
import com.nxc.zooz.core.theme.TerminalTextDefault

@Composable
fun TerminalSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    matchIndex: Int,
    totalMatches: Int,
    onNextMatch: () -> Unit,
    onPrevMatch: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF0D121B))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text("Cari teks...", fontSize = 12.sp, color = Color(0xFF64748B)) },
            singleLine = true,
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = TerminalCursorColor
                )
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onNextMatch() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = TerminalCursorColor,
                unfocusedBorderColor = Color(0xFF1E293B),
                focusedContainerColor = Color(0xFF141C29),
                unfocusedContainerColor = Color(0xFF141C29),
                focusedTextColor = TerminalTextDefault,
                unfocusedTextColor = TerminalTextDefault
            ),
            modifier = Modifier.weight(1f)
        )

        if (query.isNotEmpty()) {
            Text(
                text = if (totalMatches > 0) "${matchIndex + 1}/$totalMatches" else "0/0",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        IconButton(onClick = onPrevMatch, enabled = totalMatches > 0) {
            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Sebelumnya")
        }

        IconButton(onClick = onNextMatch, enabled = totalMatches > 0) {
            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Berikutnya")
        }

        IconButton(onClick = onClose) {
            Icon(Icons.Default.Close, contentDescription = "Tutup Pencarian")
        }
    }
}
