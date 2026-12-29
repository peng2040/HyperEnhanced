package com.hyper.enhanced.platform.rootapi

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GatewayBackedRootPortsTest {

    @Test
    fun portResultFormatsOutputTextCleanly() {
        val result = RootPortResult(
            isSuccess = false,
            code = -403,
            stdout = listOf("line1"),
            stderr = listOf("denied"),
            rejectedByPolicy = true
        )
        assertEquals("line1\ndenied", result.outputText)
        assertTrue(result.rejectedByPolicy)
    }

    @Test
    fun unfrozenGatewayRejectsPortCallsWithoutExposingShellOrLibsu() = runBlocking {
        val ports = GatewayBackedRootPorts.forCaller("test_caller")
        val writeRes = ports.writeSystemHookConfig("{}")
        assertFalse(writeRes.isSuccess)
        assertTrue(writeRes.rejectedByPolicy)

        val broadcastRes = ports.sendScopedBroadcast("any_broadcast")
        assertFalse(broadcastRes.isSuccess)
        assertTrue(broadcastRes.rejectedByPolicy)

        val grantRes = ports.grantSelfPermissions(listOf("android.permission.POST_NOTIFICATIONS"))
        assertFalse(grantRes.isSuccess)
        assertTrue(grantRes.rejectedByPolicy)

        assertEquals("com.hyper.enhanced", SelfPermissionPort.DEFAULT_SELF_PACKAGE)
    }

    @Test
    fun scopedDiagnosticsLogPortExposesWhitelistAndFailsClosedWhenUnfrozen() = runBlocking {
        val port: ScopedDiagnosticsLogPort = GatewayBackedRootPorts.forCaller("diag_caller")
        val tags = port.allowedTags()
        assertTrue(tags.contains("RootGateway"))
        assertTrue(tags.contains("DebugAction"))
        assertTrue(tags.contains("CLI"))
        assertTrue(tags.contains("Zygisk"))

        val res = port.readScopedLogcat(tags = setOf("RootGateway"), maxLines = 20, minLevel = "I")
        assertFalse(res.isSuccess)
        assertEquals(-403, res.code)
        assertTrue(res.rejectedByPolicy)
    }
}
