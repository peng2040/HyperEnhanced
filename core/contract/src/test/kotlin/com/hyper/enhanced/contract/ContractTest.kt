package com.hyper.enhanced.contract

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContractTest {

    @Test
    fun bridgeRouteConstantsAndValidationMatchContract() {
        assertEquals("com.hyper.enhanced", BridgeRoute.MODULE_PACKAGE)
        assertEquals("com.hyper.enhanced.IcsImportActivity", BridgeRoute.ACTIVITY_CLASS)
        assertEquals("he_bridge_mode", BridgeRoute.EXTRA_MODE)
        assertTrue(BridgeRoute.isSupportedMode(BridgeRoute.MODE_CALENDAR_IMPORT))
        assertTrue(BridgeRoute.isSupportedMode(BridgeRoute.MODE_CALENDAR_PRESETS))
        assertTrue(BridgeRoute.isSupportedMode(BridgeRoute.MODE_CALENDAR_EXPORT))
        assertTrue(BridgeRoute.isSupportedMode(BridgeRoute.MODE_XIAOAI_IMPORT))
        assertTrue(BridgeRoute.isSupportedMode(BridgeRoute.MODE_CLASS_ALARM_CONTROL))
        assertFalse(BridgeRoute.isSupportedMode("unknown_mode"))
        assertFalse(BridgeRoute.isSupportedMode(null))
    }

    @Test
    fun rootPolicyDescriptorAndManifestPreserveFields() {
        val probe = HealthProbeSpec(
            healthKey = "sample:main",
            unitId = "sample_main",
            ceStatusPath = HookConfigKeys.hostCeStatusPath("com.example.host", "sample_main"),
            optional = false
        )
        val policy = RootPolicyDescriptor(
            callerId = "feature_sample",
            allowedHostPackages = setOf("com.example.host"),
            deConfigHostPackages = emptySet(),
            forceStoppablePackages = setOf("com.example.host"),
            allowedSystemProps = setOf("ro.mi.os.version.name"),
            allowedFileSlots = listOf(
                RootFileSlotSpec(
                    slotId = "sample_slot",
                    targetPackage = "com.example.host",
                    path = "/data/data/com.example.host/files/slot.json",
                    allowWrite = true
                )
            ),
            allowedBroadcasts = listOf(
                RootBroadcastSpec(
                    broadcastId = "sample_refresh",
                    action = "com.example.ACTION_REFRESH",
                    targetPackage = "com.example.host"
                )
            ),
            allowedContentRules = listOf(
                ContentProviderRuleSpec(
                    ruleId = "sample_provider",
                    authority = "com.example.provider",
                    path = "items",
                    uri = "content://com.example.provider/items",
                    allowQuery = true,
                    allowedColumns = setOf("_id", "name"),
                    managedExternalIds = setOf(1001)
                )
            ),
            healthProbes = listOf(probe),
            allowedExternalIds = setOf(1001)
        )
        val manifest = FeatureManifest(
            id = "sample",
            displayName = "Sample",
            relatedGroupIds = setOf(RelatedGroupId.SCHEDULE),
            hostScopes = listOf(HostScopeSpec("com.example.host", "Host")),
            rootPolicy = policy
        )

        assertEquals("feature_sample", manifest.rootPolicy?.callerId)
        assertEquals(setOf(1001), manifest.rootPolicy?.allowedExternalIds)
        assertEquals(
            "/data/data/com.example.host/files/hyper_enhanced_status_sample_main.json",
            probe.ceStatusPath
        )
        assertEquals(
            "/data/data/com.example.host/files/hyper_enhanced_status_a_b_c.json",
            HookConfigKeys.hostCeStatusPath("com.example.host", "a/b..c")
        )
    }

    @Test
    fun hookHealthStateAndUnitReportContract() {
        assertEquals(
            listOf(
                HookHealthState.OK,
                HookHealthState.PARTIAL,
                HookHealthState.FAILED,
                HookHealthState.UNKNOWN
            ),
            HookHealthState.entries
        )
        val report = UnitHealthReport(
            unitId = "unit_a",
            healthKey = "host:unit_a",
            packageName = "com.example.host",
            state = HookHealthState.PARTIAL,
            timestampMs = 1234L,
            error = "degraded"
        )
        assertEquals(HookHealthState.PARTIAL, report.state)
        assertEquals("degraded", report.error)
    }
}
