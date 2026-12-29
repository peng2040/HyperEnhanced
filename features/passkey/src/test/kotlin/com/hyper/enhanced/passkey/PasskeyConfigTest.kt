package com.hyper.enhanced.passkey

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PasskeyConfigTest {

    @Test
    fun parseNullOrBlankDefaultsAllEnabled() {
        val fromNull = PasskeyHookConfig.parseFromJson(null)
        val fromBlank = PasskeyHookConfig.parseFromJson("   ")
        assertEquals(PasskeyHookConfig(true, true, true, true), fromNull)
        assertEquals(PasskeyHookConfig(true, true, true, true), fromBlank)
    }

    @Test
    fun parseInvalidJsonFallsBackSafely() {
        val parsed = PasskeyHookConfig.parseFromJson("{not-valid-json")
        assertTrue(parsed.enableSystemServer)
        assertTrue(parsed.enableSettings)
        assertTrue(parsed.enableSecurityCenter)
        assertTrue(parsed.enableScanner)
    }

    @Test
    fun parsePartialFlagsPreservesUnspecifiedDefaults() {
        val raw = """{"passkeySystemServer":false,"passkeyScanner":false}"""
        val parsed = PasskeyHookConfig.parseFromJson(raw)
        assertFalse(parsed.enableSystemServer)
        assertTrue(parsed.enableSettings)
        assertTrue(parsed.enableSecurityCenter)
        assertFalse(parsed.enableScanner)
    }

    @Test
    fun parseAllDisabled() {
        val raw = """
            {
              "passkeySystemServer": false,
              "passkeySettings": false,
              "passkeySecurityCenter": false,
              "passkeyScanner": false
            }
        """.trimIndent()
        val parsed = PasskeyHookConfig.parseFromJson(raw)
        assertEquals(PasskeyHookConfig(false, false, false, false), parsed)
    }

    @Test
    fun configPathHelpersMatchExpectedLocations() {
        assertEquals(
            "/data/system/hyper_enhanced/hook_config.json",
            PasskeyConstants.SYSTEM_CONFIG_PATH
        )
        assertEquals(
            "/data/data/com.android.settings/files/hyper_enhanced_hook_config.json",
            PasskeyConstants.configPathForPackage(PasskeyConstants.PKG_SETTINGS)
        )
        assertEquals(
            "/data/user_de/0/com.miui.securitycenter/files/hyper_enhanced_hook_config.json",
            PasskeyConstants.SECURITY_CENTER_DE_CONFIG_PATH
        )
    }
}
