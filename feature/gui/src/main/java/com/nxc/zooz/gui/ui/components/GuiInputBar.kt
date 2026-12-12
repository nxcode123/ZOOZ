package com.nxc.zooz.gui.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.nxc.zooz.gui.domain.model.GuiKeySpec

@Composable
fun GuiInputBar(
    onKeySelected: (GuiKeySpec, Boolean, Boolean, Boolean) -> Unit,
    isTrackpadMode: Boolean = true,
    onTrackpadModeChanged: (Boolean) -> Unit = {},
    onRightClick: () -> Unit = {},
    onTextEntered: (String) -> Unit = {},
    focusRequester: FocusRequester = remember { FocusRequester() },
    modifier: Modifier = Modifier
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    var ctrlState by remember { mutableStateOf(false) }
    var altState by remember { mutableStateOf(false) }
    var shiftState by remember { mutableStateOf(false) }
    var showFunctionRow by remember { mutableStateOf(false) }
    var showTextInputDialog by remember { mutableStateOf(false) }
    var typedText by remember { mutableStateOf("") }
    var inputBuffer by remember { mutableStateOf(TextFieldValue("")) }

    BasicTextField(
        value = inputBuffer,
        onValueChange = { newValue ->
            val oldText = inputBuffer.text
            val newText = newValue.text
            if (newText.length > oldText.length) {
                val added = newText.substring(oldText.length)
                onTextEntered(added)
            } else if (newText.length < oldText.length) {
                onKeySelected(GuiKeySpec.BACKSPACE, false, false, false)
            }
            inputBuffer = newValue
        },
        modifier = Modifier
            .size(1.dp)
            .alpha(0.01f)
            .focusRequester(focusRequester),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.None, autoCorrectEnabled = false)
    )

    if (showTextInputDialog) {
        AlertDialog(
            onDismissRequest = { showTextInputDialog = false },
            title = { Text("Kirim Teks ke Desktop") },
            text = {
                OutlinedTextField(
                    value = typedText,
                    onValueChange = { typedText = it },
                    label = { Text("Ketik Teks...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (typedText.isNotEmpty()) {
                        onTextEntered(typedText)
                        typedText = ""
                    }
                    showTextInputDialog = false
                }) {
                    Text("Kirim")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTextInputDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 4.dp
    ) {
        Column(modifier = Modifier.padding(6.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = isTrackpadMode,
                    onClick = { onTrackpadModeChanged(!isTrackpadMode) },
                    label = { Text("Trackpad") }
                )
                OutlinedButton(
                    onClick = onRightClick,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Text("Klik Kanan")
                }
                IconButton(onClick = { showTextInputDialog = true }) {
                    Icon(imageVector = Icons.Rounded.Edit, contentDescription = "Ketik Teks")
                }

                VerticalDivider(modifier = Modifier.height(24.dp))

                FilterChip(
                    selected = ctrlState,
                    onClick = { ctrlState = !ctrlState },
                    label = { Text("Ctrl") }
                )
                FilterChip(
                    selected = altState,
                    onClick = { altState = !altState },
                    label = { Text("Alt") }
                )
                FilterChip(
                    selected = shiftState,
                    onClick = { shiftState = !shiftState },
                    label = { Text("Shift") }
                )

                VerticalDivider(modifier = Modifier.height(24.dp))

                val mainKeys = listOf(
                    GuiKeySpec.ESC, GuiKeySpec.TAB, GuiKeySpec.UP, GuiKeySpec.DOWN,
                    GuiKeySpec.LEFT, GuiKeySpec.RIGHT, GuiKeySpec.BACKSPACE, GuiKeySpec.ENTER
                )

                mainKeys.forEach { key ->
                    OutlinedButton(
                        onClick = {
                            onKeySelected(key, ctrlState, altState, shiftState)
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Text(key.label)
                    }
                }

                IconButton(onClick = { showFunctionRow = !showFunctionRow }) {
                    Icon(imageVector = Icons.Rounded.Keyboard, contentDescription = "Toggle F-Keys")
                }
            }

            if (showFunctionRow) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val fKeys = listOf(
                        GuiKeySpec.F1, GuiKeySpec.F2, GuiKeySpec.F3, GuiKeySpec.F4,
                        GuiKeySpec.F5, GuiKeySpec.F6, GuiKeySpec.F7, GuiKeySpec.F8,
                        GuiKeySpec.F9, GuiKeySpec.F10, GuiKeySpec.F11, GuiKeySpec.F12
                    )
                    fKeys.forEach { key ->
                        OutlinedButton(
                            onClick = { onKeySelected(key, ctrlState, altState, shiftState) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text(key.label)
                        }
                    }
                }
            }
        }
    }
}
