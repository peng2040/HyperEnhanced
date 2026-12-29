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

    @Test
    fun dynamicLogLevelIndexRoundTripsAndHostVerboseExpiresSafely() {
        HyperLog.setLogLevelIndex(2)
        assertEquals(LogLevel.ERROR, HyperLog.minLevel)
        assertEquals(2, HyperLog.currentLogLevelIndex())

        HyperLog.setLogLevelIndex(3)
        assertEquals(LogLevel.DEBUG, HyperLog.minLevel)
        assertEquals(3, HyperLog.currentLogLevelIndex())

        val now = 1_000_000L
        val exp30 = HostVerboseLogPolicy.computeExpiresAtMs(
            enabled = true,
            duration = HostVerboseLogPolicy.DurationOption.THIRTY_MINUTES,
            nowMs = now
        )
        assertEquals(now + 30L * 60L * 1000L, exp30)
        assertTrue(HostVerboseLogPolicy.isActive(true, exp30, nowMs = now + 1000L))
        assertEquals(LogLevel.DEBUG, HostVerboseLogPolicy.effectiveLevel(true, exp30, LogLevel.INFO, now + 1000L))

        val expiredEval = HostVerboseLogPolicy.evaluate(true, exp30, nowMs = exp30)
        assertFalse(expiredEval.active)
        assertTrue(expiredEval.expired)
        assertEquals(0L, expiredEval.remainingMs)
        assertEquals(LogLevel.INFO, HostVerboseLogPolicy.effectiveLevel(true, exp30, LogLevel.INFO, exp30))

        val clamped = HostVerboseLogPolicy.computeExpiresAtMs(true, Long.MAX_VALUE / 2, nowMs = now)
        assertEquals(now + HostVerboseLogPolicy.DURATION_2_HOURS_MS, clamped)
        assertEquals(0L, HostVerboseLogPolicy.computeExpiresAtMs(false, HostVerboseLogPolicy.DURATION_30_MIN_MS, now))
        assertEquals(HostVerboseLogPolicy.DurationOption.TWO_HOURS, HostVerboseLogPolicy.DurationOption.fromKey("2h"))
        assertEquals("已过期", HostVerboseLogPolicy.formatRemaining(0L))
    }

    @Test
    fun redactsAccessKeyUidHashIcsAcademicUrlsPathsAndTruncatesPayloads() {
        val raw = buildString {
            appendLine("""{"access_key":"ak_live_987654","uid":"123456789","session_id":"sess_xyz"}""")
            appendLine("uid=123456789 email=alice@example.edu.cn phone=13800138000")
            appendLine("https://cal.example.edu.cn/export.ics?token=calSecret&term=2026")
            appendLine("webcal://cal.example.com/feed.ics?key=webcalSecret")
            appendLine("https://jwxt.example.edu.cn/xskbcx?xnm=2026&xh=20230001&gnmkdm=N2151")
            appendLine("/data/misc_de/10/apex/foo /storage/12AB-34CD/DCIM/a.jpg")
            append("C:\\Users\\Alice\\Documents\\secret.txt")
        }

        val redacted = LogRedactor.redact(raw)

        assertFalse(redacted.contains("ak_live_987654"))
        assertFalse(redacted.contains("123456789"))
        assertFalse(redacted.contains("sess_xyz"))
        assertFalse(redacted.contains("alice@example.edu.cn"))
        assertFalse(redacted.contains("13800138000"))
        assertFalse(redacted.contains("calSecret"))
        assertFalse(redacted.contains("webcalSecret"))
        assertFalse(redacted.contains("20230001"))
        assertFalse(redacted.contains("N2151"))
        assertFalse(redacted.contains("/data/misc_de/10/"))
        assertFalse(redacted.contains("12AB-34CD"))
        assertFalse(redacted.contains("Alice"))

        val expectedUidMask = LogRedactor.maskHash("123456789", "UID")
        assertTrue(redacted.contains(""""uid":"$expectedUidMask""""))
        assertTrue(redacted.contains("uid=$expectedUidMask"))
        assertTrue(redacted.contains("export.ics?<REDACTED>"))
        assertTrue(redacted.contains("feed.ics?<REDACTED>"))
        assertTrue(redacted.contains("xskbcx?<REDACTED>"))
        assertTrue(redacted.contains("<EMAIL>"))
        assertTrue(redacted.contains("<PHONE>"))
        assertTrue(redacted.contains("/data/misc_de/<uid>/"))
        assertTrue(redacted.contains("/storage/<vol>/"))
        assertTrue(redacted.contains("C:\\Users\\<user>"))

        // Idempotency
        assertEquals(redacted, LogRedactor.redact(redacted))

        // Payload and stacktrace truncation
        val longPayload = "token=secretValue " + "A".repeat(3000)
        val truncated = LogRedactor.redactPayload(longPayload, maxChars = 120)
        assertFalse(truncated.contains("secretValue"))
        assertTrue(truncated.length <= 120)
        assertTrue(truncated.contains("TRUNCATED"))

        val fakeTrace = (1..30).joinToString("\n") { "at com.example.Foo.bar$it(Foo.kt:$it) token=traceSecret$it" }
        val redactedTrace = LogRedactor.redactStackTrace(fakeTrace, maxLines = 5, maxChars = 400)
        assertFalse(redactedTrace.contains("traceSecret"))
        assertTrue(redactedTrace.contains("TRUNCATED"))
    }

    @Test
    fun debugActionAuditAlwaysLogsEvenWhenMinLevelIsErrorAndRedactsParams() {
        val ring = RingLogBuffer(capacity = 10)
        HyperLog.clockMs = { 5000L }
        HyperLog.addSink(ring)
        HyperLog.setLogLevelIndex(2) // ERROR

        val params = DebugActionAudit.formatParams(mapOf("token" to "topSecret123", "pkg" to "com.miui.home"))
        DebugActionAudit.logAction(
            source = DebugActionSource.CLI_HECTL,
            action = "config.sync",
            target = "com.miui.home",
            paramsSummary = params,
            result = "OK",
            exitCode = 0,
            durationMs = 18L
        )
        DebugActionAudit.logDenied(
            source = DebugActionSource.ONLINE_IPC,
            action = "host.restart",
            target = "com.android.systemui",
            reason = "protected_package"
        )

        val entries = ring.snapshot()
        assertEquals(2, entries.size)
        assertEquals(DebugActionAudit.TAG_CLI, entries[0].tag)
        assertEquals(LogLevel.INFO, entries[0].level)
        assertTrue(entries[0].message.contains("src=cli_hectl"))
        assertTrue(entries[0].message.contains("action=config.sync"))
        assertFalse(entries[0].message.contains("topSecret123"))
        assertTrue(entries[0].message.contains("{token=<REDACTED>, pkg=com.miui.home}"))
        assertEquals(LogLevel.WARN, entries[1].level)
        assertEquals(3, DebugActionRecord(DebugActionSource.CLI_HECTL, "a", "t", exitCode = 3).exitCode)
        assertTrue(entries[1].message.contains("DENIED:protected_package"))
    }

    @Test
    fun ringBufferClearAndRecordAuditLeavesRedactedFirstRecord() {
        val ring = RingLogBuffer(capacity = 500)
        ring.emit(LogEntry(1L, LogLevel.INFO, "App", "first"))
        ring.emit(LogEntry(2L, LogLevel.WARN, "App", "second"))
        assertEquals(2, ring.size())

        val audit = ring.clearAndRecordAudit(
            source = "debug_drawer",
            reason = "manual token=secretReason9",
            timestampMs = 9999L
        )

        assertEquals(1, ring.size())
        val first = ring.snapshot().single()
        assertEquals(audit, first)
        assertEquals(DebugActionAudit.TAG_DEBUG_ACTION, first.tag)
        assertEquals(9999L, first.timestampMs)
        assertTrue(first.message.contains("日志缓冲已清空"))
        assertTrue(first.message.contains("cleared=2"))
        assertFalse(first.message.contains("secretReason9"))
        assertTrue(first.message.contains("<REDACTED>"))
    }
}
