package com.hyper.enhanced.intentresolver.domain

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import com.hyper.enhanced.logging.HyperLog
import com.hyper.enhanced.platform.rootapi.ScopedPackageResolverPort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ScannedSchemeTarget(
    val packageName: String,
    val appLabel: String,
    val activityName: String,
    val isSystemApp: Boolean
)

data class ScannedSchemeEntry(
    val scheme: String,
    val isProtectedSystem: Boolean,
    val targets: List<ScannedSchemeTarget>
)

data class ScannedFilterableApp(
    val packageName: String,
    val label: String,
    val isSystemApp: Boolean
)

/**
 * Scans all registered URI schemes on the device via read-only `dumpsys package resolvers`
 * (through [ScopedPackageResolverPort]), enriching package labels via modern API 33+
 * [PackageManager] flags and falling back gracefully when Root is unavailable.
 */
class RegisteredSchemeScannerDomain(
    private val context: Context,
    private val resolverPort: ScopedPackageResolverPort,
    private val protectedSchemes: Set<String>
) {
    @Volatile
    private var cachedSchemes: List<ScannedSchemeEntry>? = null

    @Volatile
    private var cachedSchemesAtMs: Long = 0L

    @Volatile
    private var cachedFilterableApps: List<ScannedFilterableApp>? = null

    @Volatile
    private var cachedFilterableAppsAtMs: Long = 0L

    fun invalidateCache() {
        cachedSchemes = null
        cachedSchemesAtMs = 0L
        cachedFilterableApps = null
        cachedFilterableAppsAtMs = 0L
    }

    suspend fun scanRegisteredSchemes(forceRefresh: Boolean = false): List<ScannedSchemeEntry> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existing = cachedSchemes
        if (!forceRefresh && existing != null && (now - cachedSchemesAtMs) in 0L..CACHE_TTL_MS) {
            return@withContext existing
        }
        val pm = context.packageManager
        val appMetaCache = HashMap<String, Pair<String, Boolean>>()

        fun resolveAppMeta(pkg: String): Pair<String, Boolean> {
            return appMetaCache.getOrPut(pkg) {
                val info = runCatching {
                    pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0L))
                }.getOrNull()
                if (info == null) {
                    pkg to false
                } else {
                    val label = runCatching { pm.getApplicationLabel(info).toString() }
                        .getOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?: pkg
                    val isSys = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                        (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                    label to isSys
                }
            }
        }

        val rootParsed = runCatching {
            val res = resolverPort.dumpPackageResolvers()
            if (res.isSuccess && res.stdout.isNotEmpty()) {
                PackageResolversDumpParser.parseSchemes(res.stdout)
            } else {
                emptyMap()
            }
        }.onFailure { err ->
            HyperLog.w(TAG, "Root dumpsys package resolvers failed, falling back: ${err.message}")
        }.getOrDefault(emptyMap())

        val schemeMap = if (rootParsed.isNotEmpty()) {
            rootParsed
        } else {
            fallbackScanCommonSchemes(pm)
        }

        val result = schemeMap.entries
            .map { (scheme, targets) ->
                val enriched = targets.map { target ->
                    val (label, isSys) = resolveAppMeta(target.packageName)
                    ScannedSchemeTarget(
                        packageName = target.packageName,
                        appLabel = label,
                        activityName = target.activityName,
                        isSystemApp = isSys
                    )
                }.sortedWith(compareBy({ it.appLabel.lowercase() }, { it.packageName }))
                ScannedSchemeEntry(
                    scheme = scheme,
                    isProtectedSystem = scheme in protectedSchemes,
                    targets = enriched
                )
            }
            .sortedWith(compareBy<ScannedSchemeEntry> { it.isProtectedSystem }.thenBy { it.scheme })
        cachedSchemes = result
        cachedSchemesAtMs = System.currentTimeMillis()
        result
    }

    suspend fun scanFilterableApps(forceRefresh: Boolean = false): List<ScannedFilterableApp> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existing = cachedFilterableApps
        if (!forceRefresh && existing != null && (now - cachedFilterableAppsAtMs) in 0L..CACHE_TTL_MS) {
            return@withContext existing
        }
        val pm = context.packageManager
        val flags = PackageManager.ResolveInfoFlags.of(0L)
        val intents = listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
            Intent(Intent.ACTION_SEND).setType("*/*"),
            Intent(Intent.ACTION_SEND).setType("text/plain"),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
            Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://example"), "*/*")
        )
        val collected = LinkedHashMap<String, ScannedFilterableApp>()
        for (intent in intents) {
            val matches = runCatching { pm.queryIntentActivities(intent, flags) }.getOrDefault(emptyList())
            for (info in matches) {
                val ai = info.activityInfo?.applicationInfo ?: continue
                val pkg = info.activityInfo.packageName ?: continue
                if (pkg.isBlank() || pkg == context.packageName || collected.containsKey(pkg)) continue
                val label = runCatching { pm.getApplicationLabel(ai).toString() }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: pkg
                val isSys = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                    (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                collected[pkg] = ScannedFilterableApp(
                    packageName = pkg,
                    label = label,
                    isSystemApp = isSys
                )
            }
        }
        val result = collected.values.sortedWith(compareBy({ it.isSystemApp }, { it.label.lowercase() }, { it.packageName }))
        cachedFilterableApps = result
        cachedFilterableAppsAtMs = System.currentTimeMillis()
        result
    }

    private fun fallbackScanCommonSchemes(
        pm: PackageManager
    ): Map<String, List<PackageResolversDumpParser.ParsedSchemeTarget>> {
        val flags = PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
        val map = LinkedHashMap<String, List<PackageResolversDumpParser.ParsedSchemeTarget>>()
        for (scheme in FALLBACK_SCHEMES) {
            val uri = Uri.parse("$scheme://example")
            val matches = runCatching {
                pm.queryIntentActivities(Intent(Intent.ACTION_VIEW, uri), flags)
            }.getOrDefault(emptyList())
            if (matches.isEmpty()) continue
            map[scheme] = matches.mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                val act = info.activityInfo?.name ?: return@mapNotNull null
                PackageResolversDumpParser.ParsedSchemeTarget(pkg, act)
            }.distinct()
        }
        return map
    }

    private companion object {
        const val TAG = "IntentResolver"
        const val CACHE_TTL_MS = 60_000L
        val FALLBACK_SCHEMES = listOf(
            "http", "https", "market", "mimarket", "tel", "mailto",
            "sms", "smsto", "geo", "content", "file", "package",
            "weixin", "alipays", "taobao", "bilibili", "zhihu", "coolmarket"
        )
    }
}
