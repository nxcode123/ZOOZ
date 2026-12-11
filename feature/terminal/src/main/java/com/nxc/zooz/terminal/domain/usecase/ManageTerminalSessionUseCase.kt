package com.nxc.zooz.terminal.domain.usecase

import com.nxc.zooz.core.result.AppResult
import com.nxc.zooz.terminal.domain.model.TerminalSessionState
import com.nxc.zooz.terminal.domain.repository.TerminalSessionRepository
import kotlinx.coroutines.flow.StateFlow

class ManageTerminalSessionUseCase(
    private val repository: TerminalSessionRepository
) {
    val sessions: StateFlow<List<TerminalSessionState>> = repository.sessions
    val activeSessionId: StateFlow<String?> = repository.activeSessionId

    suspend fun createSession(
        containerId: String,
        title: String? = null,
        cols: Int = 80,
        rows: Int = 24
    ): AppResult<TerminalSessionState> {
        return repository.createSession(containerId = containerId, title = title, cols = cols, rows = rows)
    }

    fun selectSession(sessionId: String) {
        repository.selectSession(sessionId)
    }

    suspend fun sendCommand(sessionId: String, command: String): AppResult<Unit> {
        val line = if (command.endsWith("\n")) command else "$command\n"
        return repository.sendInput(sessionId = sessionId, input = line)
    }

    suspend fun sendInput(sessionId: String, input: String): AppResult<Unit> {
        return repository.sendInput(sessionId = sessionId, input = input)
    }

    suspend fun sendRawBytes(sessionId: String, bytes: ByteArray): AppResult<Unit> {
        return repository.sendRawBytes(sessionId = sessionId, bytes = bytes)
    }

    suspend fun resizeSession(sessionId: String, cols: Int, rows: Int, xpixel: Int = 0, ypixel: Int = 0): AppResult<Unit> {
        return repository.resizeSession(sessionId = sessionId, cols = cols, rows = rows, xpixel = xpixel, ypixel = ypixel)
    }

    suspend fun closeSession(sessionId: String, force: Boolean = false): AppResult<Unit> {
        return repository.closeSession(sessionId = sessionId, force = force)
    }

    suspend fun closeAllSessions(force: Boolean = true): AppResult<Unit> {
        return repository.closeAllSessions(force = force)
    }

    fun clearOutput(sessionId: String) {
        repository.clearSessionOutput(sessionId)
    }

    fun getActiveSessionPids(): List<Int> {
        return repository.getActiveSessionPids()
    }
}
