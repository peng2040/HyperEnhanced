package com.hyper.enhanced.intentresolver.hook

import org.json.JSONArray
import org.json.JSONObject

internal enum class SchemeRuleActionWire(val wireValue: String) {
    ALLOW("allow"),
    BLOCK_EXTERNAL("block_external"),
    FORCE_CHOOSER("force_chooser"),
    PIN_TARGET("pin_target"),
    BY_CALLER("by_caller");

    companion object {
        fun fromWire(raw: String?): SchemeRuleActionWire = when (raw?.trim()?.lowercase()) {
            BLOCK_EXTERNAL.wireValue -> BLOCK_EXTERNAL
            FORCE_CHOOSER.wireValue -> FORCE_CHOOSER
            PIN_TARGET.wireValue -> PIN_TARGET
            BY_CALLER.wireValue -> BY_CALLER
            else -> ALLOW
        }
    }
}

internal data class SchemeRuleSpec(
    val scheme: String,
    val action: SchemeRuleActionWire,
    val pinnedTargetPackage: String = "",
    val blockedCallers: Set<String> = emptySet(),
    val allowedCallers: Set<String> = emptySet()
)

internal data class IntentResolverHookConfig(
    val globalEnabled: Boolean = true,
    val masterEnabled: Boolean = false,
    val bypassAppLinkVerify: Boolean = false,
    val bypassForceMiAppStore: Boolean = false,
    val stripTrackingParams: Boolean = false,
    val bypassWakePathChecker: Boolean = false,
    val hiddenSharePackages: Set<String> = emptySet(),
    val hiddenOpenPackages: Set<String> = emptySet(),
    val allowProtectedSystemSchemes: Boolean = false,
    val schemeRules: Map<String, SchemeRuleSpec> = emptyMap(),
    // Panel UI options (com.android.intentresolver)
    val uiHideMiShare: Boolean = false,
    val uiHideDirectShare: Boolean = false,
    val uiHideResolverRecommend: Boolean = false,
    val uiHideTapShare: Boolean = false,
    val uiDisableMiAppStoreIntercept: Boolean = false,
    val uiUseAospStyle: Boolean = false,
    val uiExpandAllApps: Boolean = false,
    val uiDisableAutoLaunchSingle: Boolean = false,
    val uiShowTargetPackageInfo: Boolean = false,
    val uiShowIntentDebugBanner: Boolean = false,
    val uiPinnedPackages: List<String> = emptyList()
) {
    val isSystemEffective: Boolean
        get() = globalEnabled && masterEnabled && (
            bypassAppLinkVerify ||
                bypassForceMiAppStore ||
                stripTrackingParams ||
                bypassWakePathChecker ||
                hiddenSharePackages.isNotEmpty() ||
                hiddenOpenPackages.isNotEmpty() ||
                schemeRules.isNotEmpty()
            )

    val isUiEffective: Boolean
        get() = globalEnabled && masterEnabled && (
            uiHideMiShare ||
                uiHideDirectShare ||
                uiHideResolverRecommend ||
                uiHideTapShare ||
                uiDisableMiAppStoreIntercept ||
                uiUseAospStyle ||
                uiExpandAllApps ||
                uiDisableAutoLaunchSingle ||
                uiShowTargetPackageInfo ||
                uiShowIntentDebugBanner ||
                uiPinnedPackages.isNotEmpty()
            )

    companion object {
        val PROTECTED_SYSTEM_SCHEMES: Set<String> = setOf(
            "content",
            "file",
            "package",
            "tel",
            "mailto",
            "sms",
            "smsto",
            "mms",
            "mmsto",
            "geo",
            "android-app",
            "android.resource",
            "voicemail",
            "sip",
            "settings"
        )

        fun normalizeScheme(raw: String?): String =
            raw.orEmpty().trim().lowercase().removeSuffix("://").removeSuffix(":")

        private fun readStringSet(arr: JSONArray?): Set<String> {
            if (arr == null) return emptySet()
            val out = LinkedHashSet<String>()
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotEmpty()) out.add(item)
            }
            return out
        }

        private fun readOrderedStringList(arr: JSONArray?): List<String> {
            if (arr == null) return emptyList()
            val out = LinkedHashSet<String>()
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotEmpty()) out.add(item)
            }
            return out.toList()
        }

        private fun readSchemeRules(arr: JSONArray?): Map<String, SchemeRuleSpec> {
            if (arr == null) return emptyMap()
            val out = LinkedHashMap<String, SchemeRuleSpec>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val scheme = normalizeScheme(obj.optString("scheme"))
                if (scheme.isEmpty()) continue
                val action = SchemeRuleActionWire.fromWire(obj.optString("action"))
                if (action == SchemeRuleActionWire.ALLOW) continue
                out[scheme] = SchemeRuleSpec(
                    scheme = scheme,
                    action = action,
                    pinnedTargetPackage = obj.optString("pinnedTargetPackage").trim(),
                    blockedCallers = readStringSet(obj.optJSONArray("blockedCallers")),
                    allowedCallers = readStringSet(obj.optJSONArray("allowedCallers"))
                )
            }
            return out
        }

        fun fromJsonObject(json: JSONObject): IntentResolverHookConfig {
            val allowProtected = json.optBoolean("intentResolverAllowProtectedSchemes", false)
            val rawRules = readSchemeRules(json.optJSONArray("intentResolverSchemeRules"))
            val safeRules = if (allowProtected) {
                rawRules
            } else {
                rawRules.filterKeys { it !in PROTECTED_SYSTEM_SCHEMES }
            }
            return IntentResolverHookConfig(
                globalEnabled = json.optBoolean("globalEnabled", true),
                masterEnabled = json.optBoolean("intentResolverMasterEnabled", false),
                bypassAppLinkVerify = json.optBoolean("intentResolverBypassAppLinkVerify", false),
                bypassForceMiAppStore = json.optBoolean("intentResolverBypassForceMiAppStore", false),
                stripTrackingParams = json.optBoolean("intentResolverStripTrackingParams", false),
                bypassWakePathChecker = json.optBoolean("intentResolverBypassWakePath", false),
                hiddenSharePackages = readStringSet(json.optJSONArray("intentResolverHiddenSharePackages")),
                hiddenOpenPackages = readStringSet(json.optJSONArray("intentResolverHiddenOpenPackages")),
                allowProtectedSystemSchemes = allowProtected,
                schemeRules = safeRules,
                uiHideMiShare = json.optBoolean("intentResolverUiHideMiShare", false),
                uiHideDirectShare = json.optBoolean("intentResolverUiHideDirectShare", false),
                uiHideResolverRecommend = json.optBoolean("intentResolverUiHideResolverRecommend", false),
                uiHideTapShare = json.optBoolean("intentResolverUiHideTapShare", false),
                uiDisableMiAppStoreIntercept = json.optBoolean("intentResolverUiDisableMiAppStoreIntercept", false),
                uiUseAospStyle = json.optBoolean("intentResolverUiUseAospStyle", false),
                uiExpandAllApps = json.optBoolean("intentResolverUiExpandAllApps", false),
                uiDisableAutoLaunchSingle = json.optBoolean("intentResolverUiDisableAutoLaunchSingle", false),
                uiShowTargetPackageInfo = json.optBoolean("intentResolverUiShowTargetPackageInfo", false),
                uiShowIntentDebugBanner = json.optBoolean("intentResolverUiShowIntentDebugBanner", false),
                uiPinnedPackages = readOrderedStringList(json.optJSONArray("intentResolverUiPinnedPackages"))
            )
        }
    }
}
