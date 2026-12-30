package com.hyper.enhanced.data.api

import org.json.JSONArray
import org.json.JSONObject

enum class SchemeRuleAction(val wireValue: String, val label: String) {
    ALLOW("allow", "默认放行"),
    BLOCK_EXTERNAL("block_external", "禁止外部唤起"),
    FORCE_CHOOSER("force_chooser", "强制弹窗询问"),
    PIN_TARGET("pin_target", "指定默认目标"),
    BY_CALLER("by_caller", "按来源应用");

    companion object {
        fun fromWireValue(raw: String?): SchemeRuleAction = when (raw?.trim()?.lowercase()) {
            BLOCK_EXTERNAL.wireValue -> BLOCK_EXTERNAL
            FORCE_CHOOSER.wireValue -> FORCE_CHOOSER
            PIN_TARGET.wireValue -> PIN_TARGET
            BY_CALLER.wireValue -> BY_CALLER
            else -> ALLOW
        }
    }
}

data class SchemeRuleEntry(
    val scheme: String,
    val action: SchemeRuleAction = SchemeRuleAction.ALLOW,
    val pinnedTargetPackage: String = "",
    val blockedCallers: Set<String> = emptySet(),
    val allowedCallers: Set<String> = emptySet()
)

data class IntentResolverPrefs(
    val intentResolverMasterEnabled: Boolean = false,
    val bypassAppLinkVerify: Boolean = false,
    val bypassForceMiAppStore: Boolean = false,
    val stripTrackingParams: Boolean = false,
    val bypassWakePathChecker: Boolean = false,
    val hiddenSharePackages: Set<String> = emptySet(),
    val hiddenOpenPackages: Set<String> = emptySet(),
    val allowProtectedSystemSchemes: Boolean = false,
    val schemeRules: Map<String, SchemeRuleEntry> = emptyMap(),
    // Panel UI enhancement (com.android.intentresolver) — all optional, default off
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
    fun configuredSchemeRuleCount(): Int =
        schemeRules.values.count { it.action != SchemeRuleAction.ALLOW }

    fun hasSystemSideActiveFeatures(): Boolean =
        bypassAppLinkVerify ||
            bypassForceMiAppStore ||
            stripTrackingParams ||
            bypassWakePathChecker ||
            hiddenSharePackages.isNotEmpty() ||
            hiddenOpenPackages.isNotEmpty() ||
            configuredSchemeRuleCount() > 0

    fun hasUiSideActiveFeatures(): Boolean =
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
            uiPinnedPackages.any { it.isNotBlank() }

    fun activeFeatureCount(): Int = listOf(
        bypassAppLinkVerify,
        bypassForceMiAppStore,
        stripTrackingParams,
        bypassWakePathChecker,
        hiddenSharePackages.isNotEmpty(),
        hiddenOpenPackages.isNotEmpty(),
        configuredSchemeRuleCount() > 0,
        uiHideMiShare,
        uiHideDirectShare,
        uiHideResolverRecommend,
        uiHideTapShare,
        uiDisableMiAppStoreIntercept,
        uiUseAospStyle,
        uiExpandAllApps,
        uiDisableAutoLaunchSingle,
        uiShowTargetPackageInfo,
        uiShowIntentDebugBanner,
        uiPinnedPackages.any { it.isNotBlank() }
    ).count { it }

    companion object {
        val PROTECTED_SYSTEM_SCHEMES: Set<String> = linkedSetOf(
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

        fun normalizeScheme(raw: String): String =
            raw.trim().lowercase().removeSuffix("://").removeSuffix(":")

        fun isProtectedScheme(scheme: String): Boolean =
            normalizeScheme(scheme) in PROTECTED_SYSTEM_SCHEMES

        fun rulesToJsonArray(
            rules: Map<String, SchemeRuleEntry>,
            allowProtected: Boolean
        ): JSONArray {
            val arr = JSONArray()
            rules.entries
                .sortedBy { it.key.lowercase() }
                .forEach { (_, rule) ->
                    val normalized = normalizeScheme(rule.scheme)
                    if (normalized.isEmpty()) return@forEach
                    if (rule.action == SchemeRuleAction.ALLOW) return@forEach
                    if (!allowProtected && normalized in PROTECTED_SYSTEM_SCHEMES) return@forEach
                    val obj = JSONObject()
                        .put("scheme", normalized)
                        .put("action", rule.action.wireValue)
                        .put("pinnedTargetPackage", rule.pinnedTargetPackage.trim())
                        .put("blockedCallers", JSONArray(rule.blockedCallers.map { it.trim() }.filter { it.isNotEmpty() }.sorted()))
                        .put("allowedCallers", JSONArray(rule.allowedCallers.map { it.trim() }.filter { it.isNotEmpty() }.sorted()))
                    arr.put(obj)
                }
            return arr
        }

        fun normalizeOrderedList(raw: Iterable<String>): List<String> {
            val out = LinkedHashSet<String>()
            for (item in raw) {
                val trimmed = item.trim()
                if (trimmed.isNotEmpty()) out.add(trimmed)
            }
            return out.toList()
        }

        private fun parseOrderedStringList(arr: JSONArray?): List<String> {
            if (arr == null) return emptyList()
            val out = LinkedHashSet<String>()
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotEmpty()) out.add(item)
            }
            return out.toList()
        }

        private fun parseStringSet(arr: JSONArray?): Set<String> {
            if (arr == null) return emptySet()
            val out = LinkedHashSet<String>()
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotEmpty()) out.add(item)
            }
            return out
        }

        private fun parseRulesArray(arr: JSONArray?): Map<String, SchemeRuleEntry> {
            if (arr == null) return emptyMap()
            val out = LinkedHashMap<String, SchemeRuleEntry>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val scheme = normalizeScheme(obj.optString("scheme"))
                if (scheme.isEmpty()) continue
                val action = SchemeRuleAction.fromWireValue(obj.optString("action"))
                if (action == SchemeRuleAction.ALLOW) continue
                out[scheme] = SchemeRuleEntry(
                    scheme = scheme,
                    action = action,
                    pinnedTargetPackage = obj.optString("pinnedTargetPackage").trim(),
                    blockedCallers = parseStringSet(obj.optJSONArray("blockedCallers")),
                    allowedCallers = parseStringSet(obj.optJSONArray("allowedCallers"))
                )
            }
            return out
        }

        fun toStorageJson(prefs: IntentResolverPrefs): String {
            val rulesArr = JSONArray()
            prefs.schemeRules.entries
                .sortedBy { it.key.lowercase() }
                .forEach { (_, rule) ->
                    val normalized = normalizeScheme(rule.scheme)
                    if (normalized.isEmpty() || rule.action == SchemeRuleAction.ALLOW) return@forEach
                    rulesArr.put(
                        JSONObject()
                            .put("scheme", normalized)
                            .put("action", rule.action.wireValue)
                            .put("pinnedTargetPackage", rule.pinnedTargetPackage.trim())
                            .put("blockedCallers", JSONArray(rule.blockedCallers.map { it.trim() }.filter { it.isNotEmpty() }.sorted()))
                            .put("allowedCallers", JSONArray(rule.allowedCallers.map { it.trim() }.filter { it.isNotEmpty() }.sorted()))
                    )
                }
            return JSONObject()
                .put("masterEnabled", prefs.intentResolverMasterEnabled)
                .put("bypassAppLinkVerify", prefs.bypassAppLinkVerify)
                .put("bypassForceMiAppStore", prefs.bypassForceMiAppStore)
                .put("stripTrackingParams", prefs.stripTrackingParams)
                .put("bypassWakePathChecker", prefs.bypassWakePathChecker)
                .put("hiddenSharePackages", JSONArray(prefs.hiddenSharePackages.map { it.trim() }.filter { it.isNotEmpty() }.sorted()))
                .put("hiddenOpenPackages", JSONArray(prefs.hiddenOpenPackages.map { it.trim() }.filter { it.isNotEmpty() }.sorted()))
                .put("allowProtectedSystemSchemes", prefs.allowProtectedSystemSchemes)
                .put("schemeRules", rulesArr)
                .put("uiHideMiShare", prefs.uiHideMiShare)
                .put("uiHideDirectShare", prefs.uiHideDirectShare)
                .put("uiHideResolverRecommend", prefs.uiHideResolverRecommend)
                .put("uiHideTapShare", prefs.uiHideTapShare)
                .put("uiDisableMiAppStoreIntercept", prefs.uiDisableMiAppStoreIntercept)
                .put("uiUseAospStyle", prefs.uiUseAospStyle)
                .put("uiExpandAllApps", prefs.uiExpandAllApps)
                .put("uiDisableAutoLaunchSingle", prefs.uiDisableAutoLaunchSingle)
                .put("uiShowTargetPackageInfo", prefs.uiShowTargetPackageInfo)
                .put("uiShowIntentDebugBanner", prefs.uiShowIntentDebugBanner)
                .put("uiPinnedPackages", JSONArray(normalizeOrderedList(prefs.uiPinnedPackages)))
                .toString()
        }

        fun fromStorageJson(
            raw: String?,
            legacyMasterEnabled: Boolean = false
        ): IntentResolverPrefs {
            if (raw.isNullOrBlank()) {
                return IntentResolverPrefs(intentResolverMasterEnabled = legacyMasterEnabled)
            }
            return runCatching {
                val obj = JSONObject(raw)
                IntentResolverPrefs(
                    intentResolverMasterEnabled = obj.optBoolean("masterEnabled", legacyMasterEnabled),
                    bypassAppLinkVerify = obj.optBoolean("bypassAppLinkVerify", false),
                    bypassForceMiAppStore = obj.optBoolean("bypassForceMiAppStore", false),
                    stripTrackingParams = obj.optBoolean("stripTrackingParams", false),
                    bypassWakePathChecker = obj.optBoolean("bypassWakePathChecker", false),
                    hiddenSharePackages = parseStringSet(obj.optJSONArray("hiddenSharePackages")),
                    hiddenOpenPackages = parseStringSet(obj.optJSONArray("hiddenOpenPackages")),
                    allowProtectedSystemSchemes = obj.optBoolean("allowProtectedSystemSchemes", false),
                    schemeRules = parseRulesArray(obj.optJSONArray("schemeRules")),
                    uiHideMiShare = obj.optBoolean("uiHideMiShare", false),
                    uiHideDirectShare = obj.optBoolean("uiHideDirectShare", false),
                    uiHideResolverRecommend = obj.optBoolean("uiHideResolverRecommend", false),
                    uiHideTapShare = obj.optBoolean("uiHideTapShare", false),
                    uiDisableMiAppStoreIntercept = obj.optBoolean("uiDisableMiAppStoreIntercept", false),
                    uiUseAospStyle = obj.optBoolean("uiUseAospStyle", false),
                    uiExpandAllApps = obj.optBoolean("uiExpandAllApps", false),
                    uiDisableAutoLaunchSingle = obj.optBoolean("uiDisableAutoLaunchSingle", false),
                    uiShowTargetPackageInfo = obj.optBoolean("uiShowTargetPackageInfo", false),
                    uiShowIntentDebugBanner = obj.optBoolean("uiShowIntentDebugBanner", false),
                    uiPinnedPackages = parseOrderedStringList(obj.optJSONArray("uiPinnedPackages"))
                )
            }.getOrDefault(IntentResolverPrefs(intentResolverMasterEnabled = legacyMasterEnabled))
        }
    }
}

data class RegisteredSchemeTarget(
    val packageName: String,
    val appLabel: String,
    val activityName: String,
    val isSystemApp: Boolean = false
)

data class RegisteredSchemeItem(
    val scheme: String,
    val isProtectedSystem: Boolean,
    val targets: List<RegisteredSchemeTarget>
)

data class FilterableAppItem(
    val packageName: String,
    val label: String,
    val isSystemApp: Boolean = false
)
