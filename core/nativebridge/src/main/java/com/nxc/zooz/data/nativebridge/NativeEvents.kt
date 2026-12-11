package com.nxc.zooz.data.nativebridge

import androidx.annotation.Keep
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

interface NativeEventListener {
    fun onViewportUpdated(sessionId: String, viewportJson: String)
    fun onSessionClosed(sessionId: String, exitCode: Int)
    fun onDiagnosticLog(level: String, tag: String, message: String)
}

@Keep
object NativeEvents : NativeEventListener {

    private val _events = MutableSharedFlow<NativeSessionEvent>(extraBufferCapacity = 512)
    val events: SharedFlow<NativeSessionEvent> = _events.asSharedFlow()

    @Keep
    override fun onViewportUpdated(sessionId: String, viewportJson: String) {
        val viewportState = try {
            TerminalViewportState.fromJson(viewportJson)
        } catch (e: Exception) {
            TerminalViewportState()
        }
        _events.tryEmit(NativeSessionEvent.ViewportUpdated(sessionId, viewportState))
    }

    @Keep
    override fun onSessionClosed(sessionId: String, exitCode: Int) {
        _events.tryEmit(NativeSessionEvent.SessionClosed(sessionId, exitCode))
    }

    @Keep
    override fun onDiagnosticLog(level: String, tag: String, message: String) {
        _events.tryEmit(NativeSessionEvent.DiagnosticLog(level, tag, message))
    }
}
