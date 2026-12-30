package com.hyper.enhanced.intentresolver.hook

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IntentResolverRuleEngineTest {

    @Test
    fun trackingUrlCleanerStripsTrackingAndPreservesBusinessParamsAndFragment() {
        val raw = "https://www.bilibili.com/video/BV1xx411c7mD?p=2&vd_source=abc&spm_id_from=333.999&utm_source=share#t=42"
        assertEquals(
            "https://www.bilibili.com/video/BV1xx411c7mD?p=2#t=42",
            TrackingUrlCleaner.cleanUrl(raw)
        )

        val allTracking = "https://example.com/item?utm_medium=cpc&fbclid=123&gclid=456#top"
        assertEquals("https://example.com/item#top", TrackingUrlCleaner.cleanUrl(allTracking))

        val nonHttp = "taobao://item.taobao.com/item.htm?id=1&spm=xyz"
        assertEquals(nonHttp, TrackingUrlCleaner.cleanUrl(nonHttp))
    }

    @Test
    fun policyEvaluatorEnforcesAllFiveStatesAndProtectedSystemSchemeLock() {
        val lockedConfig = IntentResolverHookConfig.fromJsonObject(
            JSONObject()
                .put("globalEnabled", true)
                .put("intentResolverMasterEnabled", true)
                .put("intentResolverAllowProtectedSchemes", false)
                .put(
                    "intentResolverSchemeRules",
                    JSONArray()
                        .put(JSONObject().put("scheme", "tel").put("action", "block_external"))
                        .put(JSONObject().put("scheme", "taobao").put("action", "block_external"))
                        .put(JSONObject().put("scheme", "market").put("action", "force_chooser"))
                        .put(
                            JSONObject()
                                .put("scheme", "https")
                                .put("action", "pin_target")
                                .put("pinnedTargetPackage", "org.mozilla.firefox")
                        )
                        .put(
                            JSONObject()
                                .put("scheme", "bilibili")
                                .put("action", "by_caller")
                                .put("blockedCallers", JSONArray(listOf("com.bad.caller")))
                                .put("allowedCallers", JSONArray(listOf("com.good.caller")))
                        )
                )
        )

        // Protected scheme stays filtered out when unlocked=false
        assertEquals(
            SchemeDecision.PassThrough,
            IntentResolverPolicyEvaluator.evaluateScheme("com.other.app", IntentResolverPolicyEvaluator.ACTION_VIEW, "tel", null, lockedConfig)
        )

        // BLOCK_EXTERNAL
        assertEquals(
            SchemeDecision.Block,
            IntentResolverPolicyEvaluator.evaluateScheme("com.other.app", IntentResolverPolicyEvaluator.ACTION_VIEW, "taobao", "com.taobao.taobao", lockedConfig)
        )

        // Same-package internal navigation never blocked
        assertEquals(
            SchemeDecision.PassThrough,
            IntentResolverPolicyEvaluator.evaluateScheme("com.taobao.taobao", IntentResolverPolicyEvaluator.ACTION_VIEW, "taobao", "com.taobao.taobao", lockedConfig)
        )

        // FORCE_CHOOSER
        assertEquals(
            SchemeDecision.ForceChooser,
            IntentResolverPolicyEvaluator.evaluateScheme("com.other.app", IntentResolverPolicyEvaluator.ACTION_VIEW, "market", "com.xiaomi.market", lockedConfig)
        )

        // PIN_TARGET
        assertEquals(
            SchemeDecision.PinTarget("org.mozilla.firefox"),
            IntentResolverPolicyEvaluator.evaluateScheme("com.other.app", IntentResolverPolicyEvaluator.ACTION_VIEW, "https", null, lockedConfig)
        )

        // BY_CALLER: allowedCaller passes, others blocked
        assertEquals(
            SchemeDecision.PassThrough,
            IntentResolverPolicyEvaluator.evaluateScheme("com.good.caller", IntentResolverPolicyEvaluator.ACTION_VIEW, "bilibili", "tv.danmaku.bili", lockedConfig)
        )
        assertEquals(
            SchemeDecision.Block,
            IntentResolverPolicyEvaluator.evaluateScheme("com.bad.caller", IntentResolverPolicyEvaluator.ACTION_VIEW, "bilibili", "tv.danmaku.bili", lockedConfig)
        )
        assertEquals(
            SchemeDecision.Block,
            IntentResolverPolicyEvaluator.evaluateScheme("com.unknown.caller", IntentResolverPolicyEvaluator.ACTION_VIEW, "bilibili", "tv.danmaku.bili", lockedConfig)
        )

        // Unlocked protected scheme takes effect
        val unlocked = lockedConfig.copy(
            allowProtectedSystemSchemes = true,
            schemeRules = lockedConfig.schemeRules + ("tel" to SchemeRuleSpec("tel", SchemeRuleActionWire.BLOCK_EXTERNAL))
        )
        assertEquals(
            SchemeDecision.Block,
            IntentResolverPolicyEvaluator.evaluateScheme("com.other.app", IntentResolverPolicyEvaluator.ACTION_VIEW, "tel", null, unlocked)
        )
    }

    @Test
    fun hookConfigAndResolvedFilterRespectThreeLayerGate() {
        val disabled = IntentResolverHookConfig(
            globalEnabled = false,
            masterEnabled = true,
            hiddenSharePackages = setOf("com.miui.mishare.connectivity"),
            hiddenOpenPackages = setOf("com.xiaomi.market")
        )
        assertFalse(disabled.isSystemEffective)
        assertFalse(IntentResolverPolicyEvaluator.shouldFilterResolvedTarget(IntentResolverPolicyEvaluator.ACTION_SEND, "com.miui.mishare.connectivity", disabled))

        val enabled = disabled.copy(globalEnabled = true)
        assertTrue(enabled.isSystemEffective)
        assertTrue(IntentResolverPolicyEvaluator.shouldFilterResolvedTarget(IntentResolverPolicyEvaluator.ACTION_SEND, "com.miui.mishare.connectivity", enabled))
        assertTrue(IntentResolverPolicyEvaluator.shouldFilterResolvedTarget(IntentResolverPolicyEvaluator.ACTION_VIEW, "com.xiaomi.market", enabled))
        assertFalse(IntentResolverPolicyEvaluator.shouldFilterResolvedTarget(IntentResolverPolicyEvaluator.ACTION_VIEW, "com.miui.mishare.connectivity", enabled))
    }

    @Test
    fun uiHookConfigAndUiLogicSupportPinnedOrderAndDebugFormatting() {
        val cfgOff = IntentResolverHookConfig.fromJsonObject(
            JSONObject()
                .put("globalEnabled", true)
                .put("intentResolverMasterEnabled", true)
        )
        assertFalse(cfgOff.isUiEffective)
        assertFalse(cfgOff.isSystemEffective)

        val cfgUi = IntentResolverHookConfig.fromJsonObject(
            JSONObject()
                .put("globalEnabled", true)
                .put("intentResolverMasterEnabled", true)
                .put("intentResolverUiHideMiShare", true)
                .put("intentResolverUiPinnedPackages", JSONArray(listOf("com.z", "com.a", "com.z", " ")))
        )
        assertTrue(cfgUi.isUiEffective)
        assertFalse(cfgUi.isSystemEffective)
        assertEquals(listOf("com.z", "com.a"), cfgUi.uiPinnedPackages)

        assertEquals(null, IntentResolverUiLogic.compareByPinnedPackages("com.x", "com.y", cfgUi.uiPinnedPackages))
        assertEquals(-1, IntentResolverUiLogic.compareByPinnedPackages("com.z", "com.a", cfgUi.uiPinnedPackages))
        assertEquals(1, IntentResolverUiLogic.compareByPinnedPackages("com.x", "com.a", cfgUi.uiPinnedPackages))

        val items = listOf("com.m1" to "M1", "com.a" to "A1", "com.m2" to "M2", "com.z" to "Z1", "com.a" to "A2")
        val reordered = IntentResolverUiLogic.reorderByPinnedPackages(items, cfgUi.uiPinnedPackages) { it.first }
        assertEquals(
            listOf("com.z" to "Z1", "com.a" to "A1", "com.a" to "A2", "com.m1" to "M1", "com.m2" to "M2"),
            reordered
        )

        assertEquals(
            "微信\ncom.tencent.mm/.ui.tools.ShareImgUI",
            IntentResolverUiLogic.formatTargetDebugLabel(
                "微信",
                "com.tencent.mm",
                "com.tencent.mm.ui.tools.ShareImgUI"
            )
        )
        val banner = IntentResolverUiLogic.formatIntentDebugSummary(
            action = "android.intent.action.VIEW",
            scheme = "https",
            dataUri = "https://example.com/a",
            mimeType = null,
            callerPackage = "com.caller.app",
            flags = 0x10000000
        )
        assertTrue(banner.contains("Action: android.intent.action.VIEW"))
        assertTrue(banner.contains("Data: [https] https://example.com/a"))
        assertTrue(banner.contains("Caller: com.caller.app"))
        assertTrue(banner.contains("0x10000000"))
    }
}
