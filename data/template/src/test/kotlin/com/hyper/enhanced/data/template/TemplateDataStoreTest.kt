package com.hyper.enhanced.data.template

import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.api.TemplateDebugScenario
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateDataStoreTest {

    @Test
    fun allFivePresets_populateExpectedStateAndDiagnostics() = runBlocking {
        var now = 1_700_000_000_000L
        val store = TemplateDataStore(TemplateDebugScenario.ALL_ACTIVE) { now++ }

        assertEquals(TemplateDebugScenario.ALL_ACTIVE, store.activeScenario.value)
        assertTrue(store.preferences.value.globalEnabled)
        assertTrue(store.status.value.hyperOsRustRuntimeActive)
        assertTrue(store.diagnostics.value.missingScopes.isEmpty())
        assertTrue(store.probe().online)

        store.applyScenario(TemplateDebugScenario.PARTIAL_FAILURE)
        assertEquals(TemplateDebugScenario.PARTIAL_FAILURE, store.activeScenario.value)
        assertFalse(store.status.value.hyperOsRustRuntimeActive)
        assertTrue(store.diagnostics.value.missingScopes.contains(HostCatalogRegistry.PKG_XIAOMI_SCANNER))
        val secRow = store.diagnostics.value.hostRows.first { it.packageName == HostCatalogRegistry.PKG_SECURITY_CENTER }
        assertEquals(HookHealthState.FAILED, secRow.state)
        assertTrue(secRow.errors.size >= 2)

        store.applyScenario(TemplateDebugScenario.GLOBAL_DISABLED)
        assertFalse(store.preferences.value.globalEnabled)
        assertNull(store.schedulePreview.value)
        assertTrue(store.collections.value.isEmpty())

        store.applyScenario(TemplateDebugScenario.MUSIC_FULL_LOAD)
        assertEquals(14, store.status.value.installedSuperLyricMusicVersions.size)
        assertEquals(14, store.scanLaunchableApps().size)
        assertEquals(4, store.probe().apiVersion)

        store.applyScenario(TemplateDebugScenario.SCHEDULE_AND_ALARMS)
        assertNotNull(store.schedulePreview.value)
        assertNotNull(store.alarmSummary.value)
        assertEquals(3, store.collections.value.size)
    }

    @Test
    fun faultInjectionScopeToggleRustRuntimeAndReset_workReactively() {
        val store = TemplateDataStore(TemplateDebugScenario.ALL_ACTIVE) { 1_700_000_000_000L }

        store.injectHostError(HostCatalogRegistry.PKG_CALENDAR, "Test boom")
        val calFailed = store.diagnostics.value.hostRows.first { it.packageName == HostCatalogRegistry.PKG_CALENDAR }
        assertEquals(HookHealthState.FAILED, calFailed.state)
        assertEquals(listOf("Test boom"), calFailed.errors)

        store.clearHostError(HostCatalogRegistry.PKG_CALENDAR)
        val calOk = store.diagnostics.value.hostRows.first { it.packageName == HostCatalogRegistry.PKG_CALENDAR }
        assertEquals(HookHealthState.OK, calOk.state)
        assertTrue(calOk.errors.isEmpty())

        store.toggleLsposedScope(HostCatalogRegistry.PKG_CONTACTS, enabled = false)
        assertTrue(store.diagnostics.value.missingScopes.contains(HostCatalogRegistry.PKG_CONTACTS))
        store.toggleLsposedScope(HostCatalogRegistry.PKG_CONTACTS, enabled = true)
        assertFalse(store.diagnostics.value.missingScopes.contains(HostCatalogRegistry.PKG_CONTACTS))

        store.toggleRustRuntime(active = false)
        assertFalse(store.status.value.hyperOsRustRuntimeActive)
        assertFalse(store.diagnostics.value.rustRuntimeActive)

        store.appendMockLog("WARN", "CustomTag", "bearer secret_token_12345")
        assertTrue(store.diagnostics.value.logEntries.any { it.tag == "CustomTag" })
        assertFalse(store.diagnostics.value.redactedReportText.contains("secret_token_12345"))

        store.resetAll()
        assertEquals(TemplateDebugScenario.ALL_ACTIVE, store.activeScenario.value)
        assertTrue(store.status.value.hyperOsRustRuntimeActive)
        assertTrue(store.diagnostics.value.missingScopes.isEmpty())
    }

    @Test
    fun developerDiagnosticsZygiskCircuitResetAndClearLogsWithAudit_workCleanly() {
        val store = TemplateDataStore(TemplateDebugScenario.PARTIAL_FAILURE) { 1_700_000_000_000L }
        assertEquals("VERSION_MISMATCH", store.diagnostics.value.zygiskStatus.state.name)
        val secRow = store.diagnostics.value.hostRows.first { it.packageName == HostCatalogRegistry.PKG_SECURITY_CENTER }
        assertTrue(secRow.circuitBroken)
        assertTrue((secRow.slowCalls ?: 0) > 0)
        assertTrue(store.diagnostics.value.redactedBundleJson.contains("\"schemaVersion\": 1"))
        assertTrue(store.diagnostics.value.redactedBundleMarkdown.contains("# HyperEnhanced 模板诊断报告"))
        assertTrue(store.diagnostics.value.hostRows.any { it.packageName == HostCatalogRegistry.PKG_COOLAPK })
        assertTrue(store.diagnostics.value.hostRows.any { it.packageName == HostCatalogRegistry.PKG_BILIBILI })
        val sysUiRow = store.diagnostics.value.hostRows.first { it.packageName == HostCatalogRegistry.PKG_SYSTEMUI }
        assertTrue(sysUiRow.units.any { it.unitId == "systemui_icons" })

        store.resetUnitCircuitBreaker("securitycenter_network_assistant")
        val secAfter = store.diagnostics.value.hostRows.first { it.packageName == HostCatalogRegistry.PKG_SECURITY_CENTER }
        assertFalse(secAfter.circuitBroken)

        store.clearLogsWithAudit(source = "debug_drawer", reason = "token=secret123")
        assertEquals(1, store.diagnostics.value.logEntries.size)
        val first = store.diagnostics.value.logEntries.single()
        assertEquals("DebugAction", first.tag)
        assertTrue(first.message.contains("日志缓冲已清空"))
        assertFalse(first.message.contains("secret123"))
        assertTrue(first.message.contains("<REDACTED>"))
    }
}
