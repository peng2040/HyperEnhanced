package com.hyper.enhanced.logging

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Thread-safe bounded ring buffer suitable for diagnostics and debug log viewers.
 */
class RingLogBuffer(
    val capacity: Int = DEFAULT_CAPACITY,
    private val redactOnStore: Boolean = true
) : LogSink {

    init {
        require(capacity > 0) { "RingLogBuffer capacity must be > 0, got $capacity" }
    }

    private val lock = Any()
    private val buffer = arrayOfNulls<LogEntry>(capacity)
    private var head = 0
    private var count = 0

    override fun emit(entry: LogEntry) {
        val stored = if (redactOnStore) {
            entry.copy(
                message = LogRedactor.redact(entry.message),
                throwableSummary = entry.throwableSummary?.let(LogRedactor::redact)
            )
        } else {
            entry
        }
        synchronized(lock) {
            val writeIndex = (head + count) % capacity
            if (count == capacity) {
                buffer[head] = stored
                head = (head + 1) % capacity
            } else {
                buffer[writeIndex] = stored
                count++
            }
        }
    }

    /**
     * Returns entries ordered from oldest to newest.
     */
    fun snapshot(): List<LogEntry> = synchronized(lock) {
        if (count == 0) return emptyList()
        val out = ArrayList<LogEntry>(count)
        for (i in 0 until count) {
            val entry = buffer[(head + i) % capacity]
            if (entry != null) out.add(entry)
        }
        out
    }

    fun size(): Int = synchronized(lock) { count }

    fun clear() {
        synchronized(lock) {
            buffer.fill(null)
            head = 0
            count = 0
        }
    }

    fun formatLines(): List<String> = snapshot().map { entry ->
        val ts = TIME_FMT.format(Instant.ofEpochMilli(entry.timestampMs))
        val suffix = entry.throwableSummary?.takeIf { it.isNotBlank() }?.let { " | $it" }.orEmpty()
        "$ts ${entry.level.shortTag}/${entry.tag}: ${entry.message}$suffix"
    }

    companion object {
        const val DEFAULT_CAPACITY = 500
        private val TIME_FMT = DateTimeFormatter.ISO_OFFSET_DATE_TIME.withZone(ZoneOffset.UTC)
    }
}
