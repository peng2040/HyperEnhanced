package com.hyper.enhanced.hookkit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeHookGuardTest {

    @Test
    fun isolatesExceptionsAndReturnsFallback() {
        var captured: Throwable? = null
        val ok = SafeHookGuard.runSafely(
            tag = "GuardTest",
            actionName = "explode",
            onError = { captured = it }
        ) {
            throw IllegalStateException("host hook boom")
        }

        assertFalse(ok)
        assertEquals("host hook boom", captured?.message)

        val fallback = SafeHookGuard.callSafely(
            tag = "GuardTest",
            actionName = "compute",
            fallback = 42
        ) {
            throw NoSuchMethodError("missing")
        }
        assertEquals(42, fallback)

        val res = SafeHookGuard.runResult("GuardTest", "success") { "ok" }
        assertTrue(res.isSuccess)
        assertEquals("ok", res.getOrNull())
    }
}
