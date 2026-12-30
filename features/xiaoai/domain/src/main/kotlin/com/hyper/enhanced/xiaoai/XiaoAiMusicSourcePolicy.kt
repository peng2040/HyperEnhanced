package com.hyper.enhanced.xiaoai

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.provider.MediaStore

data class LocalMusicAppCandidate(
    val packageName: String,
    val label: String,
    val versionCode: Int,
    val versionName: String,
    val autoDetected: Boolean,
    val isSystemApp: Boolean
)

object XiaoAiMusicSourcePolicy {

    const val SMART_PACKAGE = "smart"
    const val PKG_XIAOAI = XiaoAiFeatureManifest.PKG_XIAOAI
    const val PKG_SELF = "com.hyper.enhanced"
    const val PKG_SELF_PUBLIC = "io.github.peng2040.hyperenhanced"
    val PKG_SELF_PACKAGES: Set<String> = setOf(PKG_SELF, PKG_SELF_PUBLIC)

    val OFFICIAL_MUSIC_PACKAGES: Set<String> = setOf(
        "com.miui.player",
        "com.tencent.qqmusic",
        "com.netease.cloudmusic",
        "com.kugou.android",
        "cn.kuwo.player"
    )

    val EXCLUDED_SYSTEM_PACKAGES: Set<String> = setOf(
        PKG_XIAOAI,
        PKG_SELF,
        PKG_SELF_PUBLIC,
        "com.android.musicfx",
        "com.miui.audioeffect",
        "com.android.soundrecorder",
        "com.miui.soundrecorder",
        "com.android.systemui",
        "com.android.bluetooth",
        "com.android.telecom",
        "com.android.phone",
        "com.android.settings",
        "com.android.providers.media",
        "com.google.android.providers.media.module",
        "com.miui.video",
        "com.miui.gallery",
        "com.android.fileexplorer"
    )

    fun isCustomMusicPackage(pkg: String?): Boolean {
        if (pkg.isNullOrBlank()) return false
        return pkg != SMART_PACKAGE && pkg !in OFFICIAL_MUSIC_PACKAGES
    }

    fun resolveEffectivePackages(
        autoDetectedPackages: Collection<String>,
        includePackages: Collection<String>,
        excludePackages: Collection<String>,
        installedPackages: Set<String>
    ): List<String> {
        val excluded = excludePackages.filter { it.isNotBlank() }.toSet()
        val result = LinkedHashSet<String>()

        fun isEligible(pkg: String): Boolean {
            if (pkg.isBlank()) return false
            if (pkg == SMART_PACKAGE) return false
            if (pkg == PKG_XIAOAI || pkg in PKG_SELF_PACKAGES) return false
            if (pkg in OFFICIAL_MUSIC_PACKAGES) return false
            if (pkg in excluded) return false
            return pkg in installedPackages
        }

        for (pkg in includePackages) {
            if (isEligible(pkg)) result.add(pkg)
        }
        for (pkg in autoDetectedPackages) {
            if (isEligible(pkg)) result.add(pkg)
        }
        return result.toList()
    }
}

object XiaoAiMusicSourceScanner {

    private const val ACTION_MEDIA3_SESSION_SERVICE = "androidx.media3.session.MediaSessionService"
    private const val ACTION_MEDIA_BROWSER_SERVICE = "android.media.browse.MediaBrowserService"
    private val PKG_FLAGS = PackageManager.PackageInfoFlags.of(0L)
    private val RESOLVE_FLAGS = PackageManager.ResolveInfoFlags.of(0L)

    private data class RawAppInfo(
        val packageName: String,
        val label: String,
        val versionCode: Int,
        val versionName: String,
        val isPureSystemApp: Boolean,
        val category: Int
    )

    fun scanLaunchableApps(context: Context): List<LocalMusicAppCandidate> {
        val pm = context.packageManager
        val rawMap = queryLaunchableApps(pm)
        val autoDetected = queryAutoDetectedMusicPackages(pm, rawMap.values)
        return rawMap.values
            .filter { raw ->
                raw.packageName !in XiaoAiMusicSourcePolicy.OFFICIAL_MUSIC_PACKAGES &&
                    raw.packageName != XiaoAiMusicSourcePolicy.PKG_XIAOAI &&
                    raw.packageName !in XiaoAiMusicSourcePolicy.PKG_SELF_PACKAGES
            }
            .map { raw ->
                LocalMusicAppCandidate(
                    packageName = raw.packageName,
                    label = raw.label,
                    versionCode = raw.versionCode,
                    versionName = raw.versionName,
                    autoDetected = raw.packageName in autoDetected,
                    isSystemApp = raw.isPureSystemApp
                )
            }
            .sortedWith(
                compareByDescending<LocalMusicAppCandidate> { it.autoDetected }
                    .thenBy { it.label.lowercase() }
                    .thenBy { it.packageName }
            )
    }

    fun scanEffectiveCustomMusicApps(
        context: Context,
        includePackages: Set<String>,
        excludePackages: Set<String>
    ): List<LocalMusicAppCandidate> {
        val pm = context.packageManager
        val rawMap = queryLaunchableApps(pm)
        val autoDetected = queryAutoDetectedMusicPackages(pm, rawMap.values)
        val effectivePkgs = XiaoAiMusicSourcePolicy.resolveEffectivePackages(
            autoDetectedPackages = autoDetected,
            includePackages = includePackages,
            excludePackages = excludePackages,
            installedPackages = rawMap.keys
        )
        return effectivePkgs.mapNotNull { pkg ->
            val raw = rawMap[pkg] ?: buildFallbackRawAppInfo(pm, pkg) ?: return@mapNotNull null
            LocalMusicAppCandidate(
                packageName = raw.packageName,
                label = raw.label,
                versionCode = raw.versionCode,
                versionName = raw.versionName,
                autoDetected = raw.packageName in autoDetected,
                isSystemApp = raw.isPureSystemApp
            )
        }.sortedWith(
            compareByDescending<LocalMusicAppCandidate> { it.autoDetected }
                .thenBy { it.label.lowercase() }
                .thenBy { it.packageName }
        )
    }

    fun loadSingleCustomApp(context: Context, packageName: String): LocalMusicAppCandidate? {
        if (!XiaoAiMusicSourcePolicy.isCustomMusicPackage(packageName)) return null
        val pm = context.packageManager
        val raw = buildFallbackRawAppInfo(pm, packageName) ?: return null
        return LocalMusicAppCandidate(
            packageName = raw.packageName,
            label = raw.label,
            versionCode = raw.versionCode,
            versionName = raw.versionName,
            autoDetected = false,
            isSystemApp = raw.isPureSystemApp
        )
    }

    fun isSinglePackageAutoDetectedMusicApp(context: Context, packageName: String): Boolean {
        if (packageName.isBlank() || packageName == XiaoAiMusicSourcePolicy.SMART_PACKAGE) return false
        if (packageName in XiaoAiMusicSourcePolicy.OFFICIAL_MUSIC_PACKAGES) return false
        if (packageName in XiaoAiMusicSourcePolicy.EXCLUDED_SYSTEM_PACKAGES) return false
        val pm = context.packageManager
        val ai = runCatching { pm.getPackageInfo(packageName, PKG_FLAGS) }.getOrNull()?.applicationInfo ?: return false
        val hasMedia3 = runCatching {
            pm.queryIntentServices(Intent(ACTION_MEDIA3_SESSION_SERVICE).setPackage(packageName), RESOLVE_FLAGS).isNotEmpty()
        }.getOrDefault(false)
        if (hasMedia3) return true
        val hasMediaBrowser = runCatching {
            pm.queryIntentServices(Intent(ACTION_MEDIA_BROWSER_SERVICE).setPackage(packageName), RESOLVE_FLAGS).isNotEmpty()
        }.getOrDefault(false)
        if (hasMediaBrowser) return true
        val hasAppMusic = runCatching {
            pm.queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC).setPackage(packageName),
                RESOLVE_FLAGS
            ).isNotEmpty()
        }.getOrDefault(false)
        if (hasAppMusic) return true
        val hasPlayFromSearch = runCatching {
            pm.queryIntentActivities(
                Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).setPackage(packageName),
                RESOLVE_FLAGS
            ).isNotEmpty()
        }.getOrDefault(false)
        if (hasPlayFromSearch) return true
        return !isPureSystemApp(ai.flags) && ai.category == ApplicationInfo.CATEGORY_AUDIO
    }

    private fun queryLaunchableApps(pm: PackageManager): LinkedHashMap<String, RawAppInfo> {
        val map = LinkedHashMap<String, RawAppInfo>()
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching { pm.queryIntentActivities(launcherIntent, RESOLVE_FLAGS) }.getOrDefault(emptyList())
        for (info in resolved) {
            val ai = info.activityInfo?.applicationInfo ?: continue
            val pkg = info.activityInfo.packageName ?: continue
            if (pkg.isBlank() || map.containsKey(pkg)) continue
            val label = runCatching { info.loadLabel(pm).toString() }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: runCatching { pm.getApplicationLabel(ai).toString() }.getOrNull()
                    ?.takeIf { it.isNotBlank() }
                ?: pkg
            val pkgInfo = runCatching { pm.getPackageInfo(pkg, PKG_FLAGS) }.getOrNull()
            val vCode = extractVersionCode(pkgInfo)
            val vName = pkgInfo?.versionName.orEmpty()
            val isPureSystem = isPureSystemApp(ai.flags)
            map[pkg] = RawAppInfo(
                packageName = pkg,
                label = label,
                versionCode = vCode,
                versionName = vName,
                isPureSystemApp = isPureSystem,
                category = ai.category
            )
        }
        return map
    }

    private fun buildFallbackRawAppInfo(pm: PackageManager, pkg: String): RawAppInfo? {
        val pkgInfo = runCatching { pm.getPackageInfo(pkg, PKG_FLAGS) }.getOrNull() ?: return null
        val ai = pkgInfo.applicationInfo ?: return null
        val label = runCatching { pm.getApplicationLabel(ai).toString() }.getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: pkg
        return RawAppInfo(
            packageName = pkg,
            label = label,
            versionCode = extractVersionCode(pkgInfo),
            versionName = pkgInfo.versionName.orEmpty(),
            isPureSystemApp = isPureSystemApp(ai.flags),
            category = ai.category
        )
    }

    private fun queryAutoDetectedMusicPackages(
        pm: PackageManager,
        launchableApps: Collection<RawAppInfo>
    ): Set<String> {
        val detected = LinkedHashSet<String>()

        fun addServiceMatches(action: String) {
            val services = runCatching { pm.queryIntentServices(Intent(action), RESOLVE_FLAGS) }.getOrDefault(emptyList())
            for (info in services) {
                val pkg = info.serviceInfo?.packageName
                if (!pkg.isNullOrBlank()) detected.add(pkg)
            }
        }

        fun addActivityMatches(intent: Intent) {
            val activities = runCatching { pm.queryIntentActivities(intent, RESOLVE_FLAGS) }.getOrDefault(emptyList())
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

        detected.removeAll(XiaoAiMusicSourcePolicy.OFFICIAL_MUSIC_PACKAGES)
        detected.removeAll(XiaoAiMusicSourcePolicy.EXCLUDED_SYSTEM_PACKAGES)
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
}
