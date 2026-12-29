package com.hyper.enhanced.systemtweaks.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsGoogleConfigTest {

    @Test
    fun defaultDisabledToAvoidDuplicateInjectionWithHyperHelper() {
        assertFalse(SettingsGoogleConfig.parseFromJson(null).isEffective)
        assertFalse(SettingsGoogleConfig.parseFromJson("").isEffective)
        assertFalse(SettingsGoogleConfig.parseFromJson("{}").isEffective)
    }

    @Test
    fun respectsThreeLayerGating() {
        assertTrue(
            SettingsGoogleConfig.parseFromJson(
                """{"globalEnabled":true,"settingsMasterEnabled":true,"settingsShowGoogleEntry":true}"""
            ).isEffective
        )
        assertFalse(
            SettingsGoogleConfig.parseFromJson(
                """{"globalEnabled":false,"settingsMasterEnabled":true,"settingsShowGoogleEntry":true}"""
            ).isEffective
        )
        assertFalse(
            SettingsGoogleConfig.parseFromJson(
                """{"globalEnabled":true,"settingsMasterEnabled":false,"settingsShowGoogleEntry":true}"""
            ).isEffective
        )
        assertFalse(
            SettingsGoogleConfig.parseFromJson(
                """{"globalEnabled":true,"settingsMasterEnabled":true,"settingsShowGoogleEntry":false}"""
            ).isEffective
        )
    }
}
