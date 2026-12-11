package com.nxc.zooz.terminal.domain.model

enum class SessionStatus {
    STARTING,
    RUNNING,
    STOPPED,
    EXITED,
    ERROR
}

data class TerminalSessionState(
    val sessionId: String,
    val containerId: String = "",
    val title: String,
    val status: SessionStatus,
    val exitCode: Int? = null,
    val errorMessage: String? = null,
    val createdAtEpochMs: Long,
    val outputText: String = "",
    val cols: Int = 80,
    val rows: Int = 24
)
