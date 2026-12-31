package com.nxc.zooz.terminal.ui.components.bars

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nxc.zooz.feature.terminal.R
import com.nxc.zooz.core.theme.TerminalCursorColor
import com.nxc.zooz.core.theme.TerminalTextDefault

@Composable
fun TerminalCommandBar(
    commandInput: String,
    onCommandInputChange: (String) -> Unit,
    onSubmitCommand: () -> Unit,
    onHistoryUp: () -> Unit = {},
    onHistoryDown: () -> Unit = {},
    onClearInput: () -> Unit = {},
    autoFocus: Boolean = true,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            focusRequester.requestFocus()
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF090E17))
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        IconButton(
            onClick = onHistoryUp,
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = Icons.Default.KeyboardArrowUp,
                contentDescription = "Riwayat Atas",
                tint = Color(0xFF64748B)
            )
        }

        IconButton(
            onClick = onHistoryDown,
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = "Riwayat Bawah",
                tint = Color(0xFF64748B)
            )
        }

        OutlinedTextField(
            value = commandInput,
            onValueChange = onCommandInputChange,
            placeholder = {
                Text(
                    text = stringResource(R.string.terminal_input_hint),
                    fontSize = 12.sp,
                    color = Color(0xFF475569)
                )
            },
            singleLine = true,
            textStyle = TextStyle(
                color = TerminalTextDefault,
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace
            ),
            trailingIcon = {
                if (commandInput.isNotEmpty()) {
                    IconButton(
                        onClick = onClearInput,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = "Hapus Teks",
                            tint = Color(0xFF64748B),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSubmitCommand() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = TerminalCursorColor,
                unfocusedBorderColor = Color(0xFF1E293B),
                focusedContainerColor = Color(0xFF0F172A),
                unfocusedContainerColor = Color(0xFF0F172A)
            ),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
        )

        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(TerminalCursorColor)
                .clickable(onClick = onSubmitCommand),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Send,
                contentDescription = stringResource(R.string.action_send),
                tint = Color(0xFF002926),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
