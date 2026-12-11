package com.nxc.zooz.terminal.domain.repository

import com.nxc.zooz.core.result.AppResult
import com.nxc.zooz.terminal.domain.model.TerminalSessionState
import kotlinx.coroutines.flow.StateFlow

interface TerminalSessionRepository {
    val sessions: StateFlow<List<TerminalSessionState>>
    val activeSessionId: StateFlow<String?>

    suspend fun createSession(
        containerId: String,
        title: String? = null,
        cols: Int = 80,
        rows: Int = 24
    ): AppResult<TerminalSessionState>

    fun selectSession(sessionId: String)

    suspend fun sendInput(
        sessionId: String,
        input: String
    ): AppResult<Unit>

    suspend fun sendRawBytes(
        sessionId: String,
        bytes: ByteArray
    ): AppResult<Unit>

    suspend fun resizeSession(
        sessionId: String,
        cols: Int,
        rows: Int,
        xpixel: Int = 0,
        ypixel: Int = 0
    ): AppResult<Unit>

    suspend fun closeSession(
        sessionId: String,
        force: Boolean = false
    ): AppResult<Unit>

    suspend fun closeAllSessions(force: Boolean = true): AppResult<Unit>

    fun clearSessionOutput(sessionId: String)

    fun getActiveSessionPids(): List<Int>
}
