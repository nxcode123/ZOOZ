package com.nxc.zooz.terminal.ui.components.input

import android.content.Context
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
fun TerminalInputField(
    focusRequester: FocusRequester,
    onSendInput: (String) -> Unit,
    onSendBackspace: () -> Unit,
    ctrlActive: Boolean = false,
    altActive: Boolean = false,
    onResetCtrl: () -> Unit = {},
    onResetAlt: () -> Unit = {}
) {
    AndroidView(
        factory = { context ->
            TerminalInputView(context).apply {
                this.onSendInput = { text ->
                    processAndSend(text, ctrlActive, altActive, onResetCtrl, onResetAlt, onSendInput)
                }
                this.onSendBackspace = onSendBackspace
            }
        },
        update = { view ->
            view.onSendInput = { text ->
                processAndSend(text, ctrlActive, altActive, onResetCtrl, onResetAlt, onSendInput)
            }
            view.onSendBackspace = onSendBackspace
        },
        modifier = Modifier
            .size(1.dp)
            .focusRequester(focusRequester)
    )
}

class TerminalInputView(context: Context) : View(context) {
    var onSendInput: ((String) -> Unit)? = null
    var onSendBackspace: (() -> Unit)? = null

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        isClickable = true
    }

    override fun onCheckIsTextEditor(): Boolean = true

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: android.graphics.Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        if (gainFocus) {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    override fun performClick(): Boolean {
        super.performClick()
        requestFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
        return true
    }

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN or EditorInfo.IME_ACTION_NONE

        return object : BaseInputConnection(this, false) {
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                if (!text.isNullOrEmpty()) {
                    onSendInput?.invoke(text.toString())
                }
                return true
            }

            override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean {
                if (!text.isNullOrEmpty()) {
                    onSendInput?.invoke(text.toString())
                }
                return true
            }

            override fun finishComposingText(): Boolean {
                return true
            }

            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
                repeat(beforeLength) {
                    onSendBackspace?.invoke()
                }
                return true
            }

            override fun sendKeyEvent(event: KeyEvent): Boolean {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    when (event.keyCode) {
                        KeyEvent.KEYCODE_DEL -> {
                            onSendBackspace?.invoke()
                            return true
                        }
                        KeyEvent.KEYCODE_ENTER -> {
                            onSendInput?.invoke("\n")
                            return true
                        }
                        KeyEvent.KEYCODE_TAB -> {
                            onSendInput?.invoke("\t")
                            return true
                        }
                        KeyEvent.KEYCODE_ESCAPE -> {
                            onSendInput?.invoke("\u001b")
                            return true
                        }
                        KeyEvent.KEYCODE_DPAD_UP -> {
                            onSendInput?.invoke("\u001b[A")
                            return true
                        }
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            onSendInput?.invoke("\u001b[B")
                            return true
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            onSendInput?.invoke("\u001b[C")
                            return true
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                            onSendInput?.invoke("\u001b[D")
                            return true
                        }
                        else -> {
                            val unicodeChar = event.unicodeChar
                            if (unicodeChar != 0) {
                                val str = Character.toChars(unicodeChar).concatToString()
                                onSendInput?.invoke(str)
                                return true
                            }
                        }
                    }
                }
                return super.sendKeyEvent(event)
            }
        }
    }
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

