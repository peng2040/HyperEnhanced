package com.hyper.enhanced.fanqie

import dev.operit.fanqiehook.hooks.AdHooks
import dev.operit.fanqiehook.hooks.AntiDetectHooks
import org.json.JSONObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FanqieConfigAndHooksTest {

    @Test
    fun parseDefaultsToAllEnabledWhenBlankOrInvalid() {
        val blank = FanqieConfigParser.parse(null)
        val invalid = FanqieConfigParser.parse("{not-json")
        for (cfg in listOf(blank, invalid)) {
            assertTrue(cfg.isMasterActive)
            assertTrue(cfg.effectiveBlockAds)
            assertTrue(cfg.effectivePurifyUi)
            assertTrue(cfg.effectiveUnlockLocalVip)
            assertTrue(cfg.effectiveAntiDetect)
            assertTrue(cfg.hasAnyActiveFeature)
        }
    }

    @Test
    fun masterAndGlobalSwitchesGateAllFeatures() {
        val globalOff = FanqieConfigParser.parse("""{"globalEnabled": false}""")
        assertFalse(globalOff.isMasterActive)
        assertFalse(globalOff.hasAnyActiveFeature)

        val masterOff = FanqieConfigParser.parse("""{"globalEnabled": true, "fanqieMasterEnabled": false}""")
        assertFalse(masterOff.isMasterActive)
        assertFalse(masterOff.hasAnyActiveFeature)

        val partial = FanqieConfigParser.parse(
            """
            {
              "globalEnabled": true,
              "fanqieMasterEnabled": true,
              "fanqieBlockAds": true,
              "fanqiePurifyUi": false,
              "fanqieUnlockLocalVip": false,
              "fanqieAntiDetect": true
            }
            """.trimIndent()
        )
        assertTrue(partial.effectiveBlockAds)
        assertFalse(partial.effectivePurifyUi)
        assertFalse(partial.effectiveUnlockLocalVip)
        assertTrue(partial.effectiveAntiDetect)
        assertTrue(partial.hasAnyActiveFeature)
    }

    @Test
    fun parseJsonObjectAvoidsReparsingAndEnforcesGating() {
        assertTrue(FanqieConfigParser.parseJson(null).hasAnyActiveFeature)

        val jsonOff = JSONObject()
            .put(FanqieConstants.KEY_GLOBAL_ENABLED, false)
            .put(FanqieConstants.KEY_BLOCK_ADS, true)
        assertFalse(FanqieConfigParser.parseJson(jsonOff).hasAnyActiveFeature)

        val jsonPartial = JSONObject()
            .put(FanqieConstants.KEY_GLOBAL_ENABLED, true)
            .put(FanqieConstants.KEY_MASTER_ENABLED, true)
            .put(FanqieConstants.KEY_BLOCK_ADS, true)
            .put(FanqieConstants.KEY_PURIFY_UI, false)
            .put(FanqieConstants.KEY_UNLOCK_LOCAL_VIP, false)
            .put(FanqieConstants.KEY_ANTI_DETECT, false)
        val parsed = FanqieConfigParser.parseJson(jsonPartial)
        assertTrue(parsed.effectiveBlockAds)
        assertFalse(parsed.effectivePurifyUi)
        assertFalse(parsed.effectiveUnlockLocalVip)
        assertFalse(parsed.effectiveAntiDetect)
        assertTrue(parsed.hasAnyActiveFeature)
    }

    @Test
    fun antiDetectFiltersSensitivePackagesIncludingHyperEnhanced() {
        assertTrue(AntiDetectHooks.isSensitivePackage("com.hyper.enhanced"))
        assertTrue(AntiDetectHooks.isSensitivePackage("dev.operit.fanqiehook"))
        assertTrue(AntiDetectHooks.isSensitivePackage("org.lsposed.manager"))
        assertTrue(AntiDetectHooks.isSensitivePackage("me.weishu.kernelsu"))
        assertFalse(AntiDetectHooks.isSensitivePackage("com.dragon.read"))
        assertFalse(AntiDetectHooks.isSensitivePackage("com.android.settings"))
        assertFalse(AntiDetectHooks.isSensitivePackage(null))
    }

    @Test
    fun blockedAndPreservedPositionsAreDisjointAndNonEmpty() {
        assertTrue(AdHooks.BLOCKED_POSITIONS.isNotEmpty())
        assertTrue(AdHooks.PRESERVED_POSITIONS.isNotEmpty())
        val overlap = AdHooks.BLOCKED_POSITIONS.intersect(AdHooks.PRESERVED_POSITIONS)
        assertTrue("Unexpected overlap between blocked and preserved positions: $overlap", overlap.isEmpty())
    }
}
