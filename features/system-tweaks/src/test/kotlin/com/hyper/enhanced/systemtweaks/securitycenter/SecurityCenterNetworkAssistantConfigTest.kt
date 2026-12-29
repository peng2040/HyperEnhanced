package com.hyper.enhanced.systemtweaks.securitycenter

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityCenterNetworkAssistantConfigTest {

    @Test
    fun defaultsToEnabledWhenConfigMissingOrMalformed() {
        assertTrue(SecurityCenterNetworkAssistantConfig.parseFromJson(null).isEffective)
        assertTrue(SecurityCenterNetworkAssistantConfig.parseFromJson("").isEffective)
        assertTrue(SecurityCenterNetworkAssistantConfig.parseFromJson("{}").isEffective)
        assertTrue(SecurityCenterNetworkAssistantConfig.parseFromJson("not-json").isEffective)
    }

    @Test
    fun respectsThreeLayerGating() {
        assertTrue(
            SecurityCenterNetworkAssistantConfig.parseFromJson(
                """{"globalEnabled":true,"securityCenterMasterEnabled":true,"securityCenterRestoreNetworkAssistant":true}"""
            ).isEffective
        )
        assertFalse(
            SecurityCenterNetworkAssistantConfig.parseFromJson(
                """{"globalEnabled":false,"securityCenterMasterEnabled":true,"securityCenterRestoreNetworkAssistant":true}"""
            ).isEffective
        )
        assertFalse(
            SecurityCenterNetworkAssistantConfig.parseFromJson(
                """{"globalEnabled":true,"securityCenterMasterEnabled":false,"securityCenterRestoreNetworkAssistant":true}"""
            ).isEffective
        )
        assertFalse(
            SecurityCenterNetworkAssistantConfig.parseFromJson(
                """{"globalEnabled":true,"securityCenterMasterEnabled":true,"securityCenterRestoreNetworkAssistant":false}"""
            ).isEffective
        )
    }
}
