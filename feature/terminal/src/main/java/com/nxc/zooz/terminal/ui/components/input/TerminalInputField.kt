package com.nxc.zooz.terminal.ui.components.input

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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp

@Composable
fun TerminalInputField(
    inputBuffer: TextFieldValue,
    onBufferChange: (TextFieldValue) -> Unit,
    focusRequester: FocusRequester,
    onSendInput: (String) -> Unit,
    onSendBackspace: () -> Unit,
    ctrlActive: Boolean = false,
    altActive: Boolean = false,
    onResetCtrl: () -> Unit = {},
    onResetAlt: () -> Unit = {}
) {
    BasicTextField(
        value = inputBuffer,
        onValueChange = { newValue ->
            val text = newValue.text
            when {
                text == " " -> {
                    // Ignore no-op space changes
                }
                text.isEmpty() || text.length < inputBuffer.text.length -> {
                    onSendBackspace()
                }
                else -> {
                    val typed = if (text.startsWith(" ")) text.substring(1) else text
                    if (typed.isNotEmpty()) {
                        processAndSend(typed, ctrlActive, altActive, onResetCtrl, onResetAlt, onSendInput)
                    }
                }
            }
            onBufferChange(TextFieldValue(" ", TextRange(1)))
        },
        keyboardOptions = KeyboardOptions(
            imeAction = ImeAction.Default,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii
        ),
        modifier = Modifier
            .size(1.dp)
            .alpha(0f)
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

private fun processAndSend(
    text: String,
    ctrlActive: Boolean,
    altActive: Boolean,
    onResetCtrl: () -> Unit,
    onResetAlt: () -> Unit,
    onSendInput: (String) -> Unit
) {
    when {
        ctrlActive -> {
            val ch = text.first()
            val converted = if (ch.isLetter()) {
                (ch.uppercaseChar().code - 64).toChar().toString()
            } else {
                text
            }
            onSendInput(converted)
            onResetCtrl()
        }
        altActive -> {
            onSendInput("\u001b$text")
            onResetAlt()
        }
        else -> {
            onSendInput(text)
        }
    }
}
