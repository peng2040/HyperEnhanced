package com.hyper.enhanced.data.local

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.provider.MediaStore
import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.api.MusicAppCandidate
import com.hyper.enhanced.data.api.MusicAppScanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * PackageManager-backed implementation of [MusicAppScanner].
 * Uses modern API 33+ PackageManager flags (minSdk = 35, zero deprecated calls).
 */
class AndroidMusicAppScanner(
    private val context: Context
) : MusicAppScanner {

    private data class RawAppInfo(
        val packageName: String,
        val label: String,
        val versionCode: Int,
        val versionName: String,
        val isPureSystemApp: Boolean,
        val category: Int
    )

    @Volatile
    private var cachedApps: List<MusicAppCandidate>? = null

    @Volatile
    private var cachedAppsAtMs: Long = 0L

    fun clearCache() {
        cachedApps = null
        cachedAppsAtMs = 0L
    }

    override suspend fun scanLaunchableApps(): List<MusicAppCandidate> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existing = cachedApps
        if (existing != null && (now - cachedAppsAtMs) in 0L..CACHE_TTL_MS) {
            return@withContext existing
        }
        val pm = context.packageManager
        val rawMap = queryLaunchableApps(pm)
        val autoDetected = queryAutoDetectedMusicPackages(pm, rawMap.values)
        val result = rawMap.values
            .filter { raw ->
                raw.packageName !in HostCatalogRegistry.XIAOAI_OFFICIAL_MUSIC_PACKAGES &&
                    raw.packageName != HostCatalogRegistry.PKG_XIAOAI &&
                    raw.packageName !in HostCatalogRegistry.PKG_SELF_PACKAGES
            }
            .map { raw ->
                MusicAppCandidate(
                    packageName = raw.packageName,
                    label = raw.label,
                    versionCode = raw.versionCode,
                    versionName = raw.versionName,
                    autoDetected = raw.packageName in autoDetected,
                    isSystemApp = raw.isPureSystemApp
                )
            }
            .sortedWith(
                compareByDescending<MusicAppCandidate> { it.autoDetected }
                    .thenBy { it.label.lowercase() }
                    .thenBy { it.packageName }
            )
        cachedApps = result
        cachedAppsAtMs = System.currentTimeMillis()
        result
    }

    private fun queryLaunchableApps(pm: PackageManager): LinkedHashMap<String, RawAppInfo> {
        val map = LinkedHashMap<String, RawAppInfo>()
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveFlags = PackageManager.ResolveInfoFlags.of(0L)
        val pkgFlags = PackageManager.PackageInfoFlags.of(0L)
        val resolved = runCatching { pm.queryIntentActivities(launcherIntent, resolveFlags) }
            .getOrDefault(emptyList())
        for (info in resolved) {
            val ai = info.activityInfo?.applicationInfo ?: continue
            val pkg = info.activityInfo.packageName ?: continue
            if (pkg.isBlank() || map.containsKey(pkg)) continue
            val label = runCatching { info.loadLabel(pm).toString() }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: runCatching { pm.getApplicationLabel(ai).toString() }.getOrNull()
                    ?.takeIf { it.isNotBlank() }
                ?: pkg
            val pkgInfo = runCatching { pm.getPackageInfo(pkg, pkgFlags) }.getOrNull()
            map[pkg] = RawAppInfo(
                packageName = pkg,
                label = label,
                versionCode = extractVersionCode(pkgInfo),
                versionName = pkgInfo?.versionName.orEmpty(),
                isPureSystemApp = isPureSystemApp(ai.flags),
                category = ai.category
            )
        }
        return map
    }

    private fun queryAutoDetectedMusicPackages(
        pm: PackageManager,
        launchableApps: Collection<RawAppInfo>
    ): Set<String> {
        val detected = LinkedHashSet<String>()
        val resolveFlags = PackageManager.ResolveInfoFlags.of(0L)

        fun addServiceMatches(action: String) {
            val services = runCatching { pm.queryIntentServices(Intent(action), resolveFlags) }
                .getOrDefault(emptyList())
            for (info in services) {
                val pkg = info.serviceInfo?.packageName
                if (!pkg.isNullOrBlank()) detected.add(pkg)
            }
        }

        fun addActivityMatches(intent: Intent) {
            val activities = runCatching { pm.queryIntentActivities(intent, resolveFlags) }
                .getOrDefault(emptyList())
            for (info in activities) {
                val pkg = info.activityInfo?.packageName
                if (!pkg.isNullOrBlank()) detected.add(pkg)
            }
        }

        addServiceMatches(ACTION_MEDIA3_SESSION_SERVICE)
        addServiceMatches(ACTION_MEDIA_BROWSER_SERVICE)
        addActivityMatches(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC))
        addActivityMatches(Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH))

        for (raw in launchableApps) {
            if (!raw.isPureSystemApp && raw.category == ApplicationInfo.CATEGORY_AUDIO) {
                detected.add(raw.packageName)
            }
        }

        detected.removeAll(HostCatalogRegistry.XIAOAI_OFFICIAL_MUSIC_PACKAGES)
        detected.removeAll(HostCatalogRegistry.XIAOAI_EXCLUDED_SYSTEM_PACKAGES)
        return detected
    }

    private fun isPureSystemApp(flags: Int): Boolean {
        val isSystem = (flags and ApplicationInfo.FLAG_SYSTEM) != 0
        val isUpdatedSystem = (flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        return isSystem && !isUpdatedSystem
    }

    private fun extractVersionCode(pkgInfo: PackageInfo?): Int {
        if (pkgInfo == null) return 1
        return pkgInfo.longVersionCode.coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
    }

    private companion object {
        const val CACHE_TTL_MS = 60_000L
        const val ACTION_MEDIA3_SESSION_SERVICE = "androidx.media3.session.MediaSessionService"
        const val ACTION_MEDIA_BROWSER_SERVICE = "android.media.browse.MediaBrowserService"
    }
}
