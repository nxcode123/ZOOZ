package com.nxc.zooz.core.logging

import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue

enum class LogLevel {
    DEBUG, INFO, WARN, ERROR
}

data class LogEntry(
    val timestamp: Long,
    val level: LogLevel,
    val tag: String,
    val message: String,
    val throwable: Throwable? = null
)

object ZoozLogger {
    private const val MAX_ENTRIES = 500
    private val buffer = ConcurrentLinkedQueue<LogEntry>()
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    fun log(level: LogLevel, tag: String, message: String, throwable: Throwable? = null) {
        val entry = LogEntry(
            timestamp = System.currentTimeMillis(),
            level = level,
            tag = tag,
            message = message,
            throwable = throwable
        )
        buffer.add(entry)
        while (buffer.size > MAX_ENTRIES) {
            buffer.poll()
        }

        val formattedMsg = if (throwable != null) "$message\n${Log.getStackTraceString(throwable)}" else message
        when (level) {
            LogLevel.DEBUG -> Log.d(tag, formattedMsg)
            LogLevel.INFO -> Log.i(tag, formattedMsg)
            LogLevel.WARN -> Log.w(tag, formattedMsg)
            LogLevel.ERROR -> Log.e(tag, formattedMsg)
        }
    }

    fun d(tag: String, message: String, throwable: Throwable? = null) = log(LogLevel.DEBUG, tag, message, throwable)
    fun i(tag: String, message: String, throwable: Throwable? = null) = log(LogLevel.INFO, tag, message, throwable)
    fun w(tag: String, message: String, throwable: Throwable? = null) = log(LogLevel.WARN, tag, message, throwable)
    fun e(tag: String, message: String, throwable: Throwable? = null) = log(LogLevel.ERROR, tag, message, throwable)

    fun exportFormattedLogs(): String {
        val entries = buffer.toList()
        return if (entries.isEmpty()) {
            "[No diagnostic logs recorded]"
        } else {
            entries.joinToString("\n") { entry ->
                val timeStr = dateFormat.format(Date(entry.timestamp))
                val throwableStr = entry.throwable?.let { "\n" + Log.getStackTraceString(it) } ?: ""
                "[$timeStr] [${entry.level.name}] [${entry.tag}]: ${entry.message}$throwableStr"
            }
        }
    }

    fun getLogs(): List<LogEntry> = buffer.toList()

    fun clear() {
        buffer.clear()
    }
}
