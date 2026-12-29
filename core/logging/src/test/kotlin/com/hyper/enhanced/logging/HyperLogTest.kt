package com.hyper.enhanced.logging

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HyperLogTest {

    @After
    fun tearDown() {
        HyperLog.clearSinks()
        HyperLog.minLevel = LogLevel.INFO
        HyperLog.clockMs = { System.currentTimeMillis() }
    }

    @Test
    fun filtersByMinLevelAndMatchesSuperLyricMapping() {
        assertEquals(LogLevel.INFO, LogLevel.fromSuperLyricIndex(0))
        assertEquals(LogLevel.WARN, LogLevel.fromSuperLyricIndex(1))
        assertEquals(LogLevel.ERROR, LogLevel.fromSuperLyricIndex(2))
        assertEquals(LogLevel.DEBUG, LogLevel.fromSuperLyricIndex(3))
        assertEquals(LogLevel.INFO, LogLevel.fromSuperLyricIndex(99))

        val collected = mutableListOf<LogEntry>()
        HyperLog.clockMs = { 1000L }
        HyperLog.addSink(LogSink { collected.add(it) })
        HyperLog.setSuperLyricLogLevel(1) // WARN

        HyperLog.d("T", "debug")
        HyperLog.i("T", "info")
        HyperLog.w("T", "warn")
        HyperLog.e("T", "error", IllegalStateException("boom"))

        assertEquals(2, collected.size)
        assertEquals(LogLevel.WARN, collected[0].level)
        assertEquals(LogLevel.ERROR, collected[1].level)
        assertEquals("IllegalStateException: boom", collected[1].throwableSummary)
    }

    @Test
    fun isolatesThrowingSinks() {
        val collected = mutableListOf<LogEntry>()
        HyperLog.addSink(LogSink { throw RuntimeException("sink crashed") })
        HyperLog.addSink(LogSink { collected.add(it) })

        HyperLog.i("Safe", "hello")
        assertEquals(1, collected.size)
        assertEquals("hello", collected[0].message)
    }

    @Test
    fun redactsSensitiveFieldsAndPaths() {
        val raw = buildString {
            appendLine("Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.abcdef")
            appendLine("Cookie: sessionid=xyz123456; other_cookie=topsecret99")
            appendLine("""{"serviceToken":"secretTok","name":"ok"}""")
            appendLine("https://example.com/api?token=abc123&page=1")
            appendLine("/data/user/0/com.example.app/files/a.json")
            append("/storage/emulated/999/Download/b.ics")
        }

        val redacted = LogRedactor.redact(raw)

        assertFalse(redacted.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(redacted.contains("xyz123456"))
        assertFalse(redacted.contains("topsecret99"))
        assertFalse(redacted.contains("secretTok"))
        assertFalse(redacted.contains("abc123"))
        assertFalse(redacted.contains("/data/user/0/"))
        assertFalse(redacted.contains("/storage/emulated/999/"))
        assertTrue(redacted.contains("page=1"))
        assertTrue(redacted.contains(""""name":"ok""""))
        assertTrue(redacted.contains("/data/user/<uid>/com.example.app/files/a.json"))
        assertTrue(redacted.contains("/storage/emulated/<uid>/Download/b.ics"))
    }

    @Test
    fun ringBufferOverwritesOldestEntriesInOrder() {
        val ring = RingLogBuffer(capacity = 3)
        for (i in 1..5) {
            ring.emit(LogEntry(i.toLong(), LogLevel.INFO, "Ring", "msg-$i token=secret$i"))
        }

        val snap = ring.snapshot()
        assertEquals(3, snap.size)
        assertEquals(listOf(3L, 4L, 5L), snap.map { it.timestampMs })
        assertTrue(snap.all { !it.message.contains("secret") && it.message.contains("<REDACTED>") })

        val formatted = ring.formatLines()
        assertEquals(3, formatted.size)
        assertTrue(formatted.first().contains("I/Ring: msg-3"))

        ring.clear()
        assertEquals(0, ring.size())
        assertTrue(ring.snapshot().isEmpty())
    }
}
