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
    onResetAlt: () -> Unit = {},
    onViewCreated: ((TerminalInputView) -> Unit)? = null
) {
    AndroidView(
        factory = { context ->
            TerminalInputView(context).apply {
                this.ctrlActive = ctrlActive
                this.altActive = altActive
                this.onResetCtrl = onResetCtrl
                this.onResetAlt = onResetAlt
                this.onSendInput = { text ->
                    processAndSend(text, this.ctrlActive, this.altActive, this.onResetCtrl, this.onResetAlt, onSendInput)
                }
                this.onSendBackspace = onSendBackspace
                onViewCreated?.invoke(this)
            }
        },
        update = { view ->
            view.ctrlActive = ctrlActive
            view.altActive = altActive
            view.onResetCtrl = onResetCtrl
            view.onResetAlt = onResetAlt
            view.onSendInput = { text ->
                processAndSend(text, ctrlActive, altActive, onResetCtrl, onResetAlt, onSendInput)
            }
            view.onSendBackspace = onSendBackspace
            onViewCreated?.invoke(view)
        },
        modifier = Modifier
            .size(1.dp)
            .focusRequester(focusRequester)
    )
}

class TerminalInputView(context: Context) : View(context) {
    var onSendInput: ((String) -> Unit)? = null
    var onSendBackspace: (() -> Unit)? = null
    var ctrlActive: Boolean = false
    var altActive: Boolean = false
    var onResetCtrl: () -> Unit = {}
    var onResetAlt: () -> Unit = {}

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        isClickable = true
    }

    override fun onCheckIsTextEditor(): Boolean = true

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: android.graphics.Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        if (gainFocus) {
            showSoftInput()
        }
    }

    fun showSoftInput() {
        requestFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
    }

    override fun performClick(): Boolean {
        super.performClick()
        showSoftInput()
        return true
    }

    fun handleKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return false
        val keyCode = event.keyCode

        val isModifier = when (keyCode) {
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT,
            KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT,
            KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT,
            KeyEvent.KEYCODE_META_LEFT, KeyEvent.KEYCODE_META_RIGHT -> true
            else -> false
        }
        if (isModifier) return false

        val isSystem = when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE,
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_POWER -> true
            else -> false
        }
        if (isSystem) return false

        val effectiveCtrl = ctrlActive || event.isCtrlPressed
        val effectiveAlt = altActive || event.isAltPressed

        val specialSeq = when (keyCode) {
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> "\r"
            KeyEvent.KEYCODE_DEL -> "\u007f"
            KeyEvent.KEYCODE_FORWARD_DEL -> "\u001b[3~"
            KeyEvent.KEYCODE_TAB -> if (event.isShiftPressed) "\u001b[Z" else "\t"
            KeyEvent.KEYCODE_ESCAPE -> "\u001b"
            KeyEvent.KEYCODE_DPAD_UP -> "\u001b[A"
            KeyEvent.KEYCODE_DPAD_DOWN -> "\u001b[B"
            KeyEvent.KEYCODE_DPAD_RIGHT -> "\u001b[C"
            KeyEvent.KEYCODE_DPAD_LEFT -> "\u001b[D"
            KeyEvent.KEYCODE_MOVE_HOME -> "\u001b[H"
            KeyEvent.KEYCODE_MOVE_END -> "\u001b[F"
            KeyEvent.KEYCODE_PAGE_UP -> "\u001b[5~"
            KeyEvent.KEYCODE_PAGE_DOWN -> "\u001b[6~"
            else -> null
        }

        if (specialSeq != null) {
            processAndSend(specialSeq, effectiveCtrl, effectiveAlt, onResetCtrl, onResetAlt, { text -> onSendInput?.invoke(text) })
            return true
        }

        if (effectiveCtrl) {
            val unicode = event.getUnicodeChar(event.metaState)
            val ch = if (unicode > 0) unicode.toChar() else if (keyCode in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z) (keyCode - KeyEvent.KEYCODE_A + 'a'.code).toChar() else '\u0000'
            if (ch in 'a'..'z' || ch in 'A'..'Z') {
                val ctrlCode = (ch.uppercaseChar() - 'A' + 1).toChar().toString()
                processAndSend(ctrlCode, true, effectiveAlt, onResetCtrl, onResetAlt, { text -> onSendInput?.invoke(text) })
                return true
            }
        }

        val unicodeChar = event.getUnicodeChar(event.metaState)
        if (unicodeChar > 0) {
            val str = Character.toChars(unicodeChar).concatToString()
            processAndSend(str, false, effectiveAlt, onResetCtrl, onResetAlt, { text -> onSendInput?.invoke(text) })
            return true
        }

        return false
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (handleKeyEvent(event)) return true
        return super.onKeyDown(keyCode, event)
    }

    @Suppress("DEPRECATION")
    override fun onKeyMultiple(keyCode: Int, repeatCount: Int, event: KeyEvent): Boolean {
        val characters = event.characters
        if (!characters.isNullOrEmpty()) {
            processAndSend(characters, ctrlActive, altActive, onResetCtrl, onResetAlt, { text -> onSendInput?.invoke(text) })
            return true
        }
        return super.onKeyMultiple(keyCode, repeatCount, event)
    }

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN or
                EditorInfo.IME_FLAG_NO_EXTRACT_UI or
                EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or
                EditorInfo.IME_ACTION_NONE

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
                    if (handleKeyEvent(event)) {
                        return true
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

