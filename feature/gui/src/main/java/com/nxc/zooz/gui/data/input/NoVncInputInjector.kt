package com.nxc.zooz.gui.data.input

import android.webkit.WebView
import com.nxc.zooz.gui.domain.model.GuiKeySpec

class NoVncInputInjector(private val webViewProvider: () -> WebView?) {
    fun sendKey(key: GuiKeySpec, ctrl: Boolean, alt: Boolean, shift: Boolean) {
        val webView = webViewProvider() ?: return
        val code = key.keyCode
        val script = "javascript:({" +
            "var ev = new KeyboardEvent('keydown', {keyCode: $code, which: $code, ctrlKey: $ctrl, altKey: $alt, shiftKey: $shift});" +
            "document.dispatchEvent(ev);" +
            "var ev2 = new KeyboardEvent('keyup', {keyCode: $code, which: $code, ctrlKey: $ctrl, altKey: $alt, shiftKey: $shift});" +
            "document.dispatchEvent(ev2);" +
            "});"
        webView.evaluateJavascript(script, null)
    }

    fun sendClick(rightClick: Boolean = false) {
        val webView = webViewProvider() ?: return
        val button = if (rightClick) 2 else 0
        val script = "javascript:({" +
            "var canvas = document.querySelector('#noVNC_container canvas') || document.querySelector('canvas');" +
            "if (canvas) {" +
            "  var rect = canvas.getBoundingClientRect();" +
            "  var nx = (window._zoozNormX !== undefined && window._zoozNormX >= 0) ? window._zoozNormX : 0.5;" +
            "  var ny = (window._zoozNormY !== undefined && window._zoozNormY >= 0) ? window._zoozNormY : 0.5;" +
            "  var clientX = rect.left + nx * rect.width;" +
            "  var clientY = rect.top + ny * rect.height;" +
            "  var evDown = new MouseEvent('mousedown', {view: window, detail: 1, clientX: clientX, clientY: clientY, button: $button, buttons: ${if (rightClick) 2 else 1}, bubbles: true, cancelable: true});" +
            "  canvas.dispatchEvent(evDown);" +
            "  var evUp = new MouseEvent('mouseup', {view: window, detail: 1, clientX: clientX, clientY: clientY, button: $button, buttons: 0, bubbles: true, cancelable: true});" +
            "  canvas.dispatchEvent(evUp);" +
            "}" +
            "});"
        webView.evaluateJavascript(script, null)
    }
}
