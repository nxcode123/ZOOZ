package com.nxc.zooz.core.result

sealed interface AppResult<out T> {
    data class Success<out T>(
        val data: T
    ) : AppResult<T>

    data class Error(
        val message: String,
        val cause: Throwable? = null,
        val recoverable: Boolean = true
    ) : AppResult<Nothing>

    data class Progress(
        val message: String,
        val fraction: Float? = null
    ) : AppResult<Nothing>
}
