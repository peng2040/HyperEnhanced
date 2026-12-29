package com.hyper.enhanced.logging

import java.util.concurrent.CopyOnWriteArrayList

/**
 * Pure JVM leveled logger with pluggable [LogSink] backends.
 * Default state has no sinks attached so calling it before wiring is completely side-effect free.
 */
object HyperLog {
    @Volatile
    var minLevel: LogLevel = LogLevel.INFO

    @Volatile
    var clockMs: () -> Long = { System.currentTimeMillis() }

    private val sinks = CopyOnWriteArrayList<LogSink>()

    fun setSuperLyricLogLevel(index: Int) {
        minLevel = LogLevel.fromSuperLyricIndex(index)
    }

    fun addSink(sink: LogSink) {
        sinks.addIfAbsent(sink)
    }

    fun removeSink(sink: LogSink) {
        sinks.remove(sink)
    }

    fun clearSinks() {
        sinks.clear()
    }

    fun isEnabled(level: LogLevel): Boolean = level.priority >= minLevel.priority

    fun v(tag: String, message: String, throwable: Throwable? = null) {
        log(LogLevel.VERBOSE, tag, message, throwable)
    }

    fun d(tag: String, message: String, throwable: Throwable? = null) {
        log(LogLevel.DEBUG, tag, message, throwable)
    }

    fun i(tag: String, message: String, throwable: Throwable? = null) {
        log(LogLevel.INFO, tag, message, throwable)
    }

    fun w(tag: String, message: String, throwable: Throwable? = null) {
        log(LogLevel.WARN, tag, message, throwable)
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        log(LogLevel.ERROR, tag, message, throwable)
    }

    fun log(level: LogLevel, tag: String, message: String, throwable: Throwable? = null) {
        if (!isEnabled(level) || sinks.isEmpty()) return
        val summary = throwable?.let { "${it.javaClass.simpleName}: ${it.message.orEmpty()}" }
        val entry = LogEntry(
            timestampMs = runCatching { clockMs() }.getOrDefault(0L),
            level = level,
            tag = tag,
            message = message,
            throwableSummary = summary
        )
        for (sink in sinks) {
            runCatching { sink.emit(entry) }
        }
    }
}
