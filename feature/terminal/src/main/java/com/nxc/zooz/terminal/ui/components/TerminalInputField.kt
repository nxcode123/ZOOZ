package com.nxc.zooz.terminal.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp

@Composable
fun TerminalInputField(
    inputBuffer: TextFieldValue,
    onBufferChange: (TextFieldValue) -> Unit,
    focusRequester: FocusRequester,
    onSendInput: (String) -> Unit,
    onSendBackspace: () -> Unit
) {
    BasicTextField(
        value = inputBuffer,
        onValueChange = onBufferChange,
        keyboardOptions = KeyboardOptions(
            imeAction = ImeAction.Default,
            autoCorrectEnabled = false
        ),
        modifier = Modifier
            .size(1.dp)
            .alpha(0.01f)
            .focusRequester(focusRequester)
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.nativeKeyEvent.action == android.view.KeyEvent.ACTION_DOWN) {
                    when (keyEvent.key) {
                        Key.Backspace -> {
                            onSendBackspace()
                            true
                        }
                        Key.Enter -> {
                            onSendInput("\n")
                            true
                        }
                        Key.Tab -> {
                            onSendInput("\t")
                            true
                        }
                        Key.Escape -> {
                            onSendInput("\u001b")
                            true
                        }
                        Key.DirectionUp -> {
                            onSendInput("\u001b[A")
                            true
                        }
                        Key.DirectionDown -> {
                            onSendInput("\u001b[B")
                            true
                        }
                        Key.DirectionLeft -> {
                            onSendInput("\u001b[D")
                            true
                        }
                        Key.DirectionRight -> {
                            onSendInput("\u001b[C")
                            true
                        }
                        Key.PageUp -> {
                            onSendInput("\u001b[5~")
                            true
                        }
                        Key.PageDown -> {
                            onSendInput("\u001b[6~")
                            true
                        }
                        Key.MoveHome -> {
                            onSendInput("\u001b[H")
                            true
                        }
                        Key.MoveEnd -> {
                            onSendInput("\u001b[F")
                            true
                        }
                        else -> false
                    }
                } else false
            }
    )
}
