package com.hyper.enhanced.xiaoai.hook

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject

internal data class MusicPlayRequest(
    val song: String = "",
    val artist: String = "",
    val album: String = "",
    val rawQuery: String = "",
    val requestedPackage: String = ""
) {
    fun hasSearchIntent(): Boolean =
        song.isNotBlank() || artist.isNotBlank() || album.isNotBlank() || rawQuery.isNotBlank()
}

internal data class LocalMusicAppCandidate(
    val packageName: String,
    val label: String,
    val versionCode: Int,
    val versionName: String,
    val autoDetected: Boolean,
    val isSystemApp: Boolean
)

/**
 * Pure music source policy copy scoped to `:features:xiaoai:hook` so the Xposed hook module
 * has zero dependency on `:features:xiaoai:domain` or `:core:root`.
 */
internal object XiaoAiMusicSourcePolicy {

    const val SMART_PACKAGE = "smart"
    const val PKG_XIAOAI = "com.miui.voiceassist"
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

/**
 * Minimal pure JSON parser/builder for XiaoAi music play instructions using `org.json`.
 */
internal object XiaoAiMusicQueryExtractor {

    private val OFFICIAL_CP_ALIASES: Set<String> = setOf(
        "miui",
        "xiaomi",
        "xiaomi_music",
        "qqlite",
        "xiaowei",
        "qq",
        "qq_music",
        "qqmusic",
        "wangyiyun",
        "netease",
        "netease_music",
        "kugou",
        "kugou_music",
        "kuwo",
        "kuwo_music"
    )

    private val NEUTRAL_CP_VALUES: Set<String> = setOf(
        "smart",
        "intelligent_select",
        "auto",
        "default",
        "none",
        "null"
    )

    private val GENERIC_PLAY_PHRASES: Set<String> = setOf(
        "放首歌",
        "放一首歌",
        "放点歌",
        "放点音乐",
        "播放音乐",
        "放音乐",
        "听歌",
        "听音乐",
        "听首歌",
        "随便放首歌",
        "随便放点歌",
        "随便放点音乐",
        "随便听听",
        "随便放一首歌",
        "来首歌",
        "来一首歌",
        "来点音乐",
        "继续播放",
        "播放歌曲",
        "play music",
        "play some music",
        "play a song"
    )

    private val OFFICIAL_CP_PACKAGE_MAP: Map<String, String> = mapOf(
        "miui" to "com.miui.player",
        "xiaomi" to "com.miui.player",
        "xiaomi_music" to "com.miui.player",
        "qqlite" to "com.tencent.qqmusic",
        "xiaowei" to "com.tencent.qqmusic",
        "qq" to "com.tencent.qqmusic",
        "qq_music" to "com.tencent.qqmusic",
        "qqmusic" to "com.tencent.qqmusic",
        "wangyiyun" to "com.netease.cloudmusic",
        "netease" to "com.netease.cloudmusic",
        "netease_music" to "com.netease.cloudmusic",
        "kugou" to "com.kugou.android",
        "kugou_music" to "com.kugou.android",
        "kuwo" to "cn.kuwo.player",
        "kuwo_music" to "cn.kuwo.player"
    )

    fun resolveSongListRequestedPackage(fullName: String, rawAppOrCp: String?): String {
        val raw = cleanSegment(rawAppOrCp.orEmpty())
        if (raw.isEmpty()) return ""
        val mapped = OFFICIAL_CP_PACKAGE_MAP[raw.lowercase()]
        return when (fullName) {
            "AudioPlayer.PlayLocalMusic" -> when {
                mapped != null -> mapped
                raw.contains('.') -> raw
                else -> ""
            }
            "AudioPlayer.PlayFavorites" -> mapped ?: raw
            else -> mapped ?: raw
        }
    }

    fun isExplicitOtherCpSpecified(
        specifiedCp: String?,
        defaultCustomPkg: String?,
        defaultCustomLabel: String? = null
    ): Boolean {
        val raw = cleanSegment(specifiedCp.orEmpty())
        if (raw.isEmpty()) return false
        val lower = raw.lowercase()
        if (lower in NEUTRAL_CP_VALUES) return false
        if (!defaultCustomPkg.isNullOrBlank() && raw.equals(defaultCustomPkg.trim(), ignoreCase = true)) {
            return false
        }
        if (!defaultCustomLabel.isNullOrBlank() && raw.equals(defaultCustomLabel.trim(), ignoreCase = true)) {
            return false
        }
        if (lower in OFFICIAL_CP_ALIASES) return true
        if (raw in XiaoAiMusicSourcePolicy.OFFICIAL_MUSIC_PACKAGES) return true
        if (raw.contains('.')) return true
        return false
    }

    fun ensurePlayInstructionInSearchResponse(
        responseJson: String?,
        defaultCustomPkg: String,
        fallbackRequest: MusicPlayRequest?
    ): String? {
        if (!XiaoAiMusicSourcePolicy.isCustomMusicPackage(defaultCustomPkg)) return responseJson
        if (fallbackRequest == null || !fallbackRequest.hasSearchIntent()) return responseJson

        val root = if (!responseJson.isNullOrBlank()) {
            runCatching { JSONObject(responseJson) }.getOrNull() ?: JSONObject()
        } else {
            JSONObject()
        }
        val existing = root.optJSONObject("playInstruction")
        if (existing != null && existing.length() > 0) {
            return responseJson
        }
        if (!root.has("mediaType")) {
            root.put("mediaType", "music")
        }
        val query = buildSearchQuery(fallbackRequest)
        val songName = fallbackRequest.song.ifBlank { query }
        val playInstruction = JSONObject()
            .put("version", "1.0")
            .put("action", "play_list")
            .put("mediaType", "music")
            .put("packageName", defaultCustomPkg)
            .put("playIndex", 0)
            .put("query", query)
            .put(
                "items",
                JSONArray().put(
                    JSONObject()
                        .put("song_id", "he_local_0")
                        .put("audio_name", songName)
                        .put("artist_name", fallbackRequest.artist)
                        .put("album_name", fallbackRequest.album)
                )
            )
        root.put("playInstruction", playInstruction)
        return root.toString()
    }

    fun buildSearchQuery(request: MusicPlayRequest): String {
        val song = cleanSegment(request.song)
        val artist = cleanSegment(request.artist)
        val album = cleanSegment(request.album)
        val raw = cleanSegment(request.rawQuery)

        return when {
            song.isNotEmpty() && artist.isNotEmpty() -> {
                if (song.contains(artist, ignoreCase = true)) song else "$artist $song"
            }
            song.isNotEmpty() -> song
            artist.isNotEmpty() -> artist
            album.isNotEmpty() -> album
            raw.lowercase() in GENERIC_PLAY_PHRASES -> ""
            else -> raw
        }
    }

    fun parseMusicPlayInstructionJson(instructionJson: String): MusicPlayRequest? {
        if (instructionJson.isBlank()) return null
        return runCatching {
            val root = JSONObject(instructionJson)
            val mediaType = root.optString("mediaType", "")
            if (!mediaType.equals("music", ignoreCase = true)) return null

            val pkg = root.optString("packageName", "").trim()
            val rawQuery = root.optString("query", "").trim()
            val items = root.optJSONArray("items")
            if (items == null || items.length() == 0) {
                return MusicPlayRequest(rawQuery = rawQuery, requestedPackage = pkg)
            }
            val requestedIndex = root.optInt("playIndex", 0)
            val index = if (requestedIndex in 0 until items.length()) requestedIndex else 0
            val item = items.optJSONObject(index) ?: items.optJSONObject(0)
                ?: return MusicPlayRequest(rawQuery = rawQuery, requestedPackage = pkg)
            val song = firstNonBlank(
                item.optString("audio_name", ""),
                item.optString("song", ""),
                item.optString("origin_song", "")
            )
            val artist = firstNonBlank(
                item.optString("artist_name", ""),
                item.optString("artist", "")
            )
            val album = firstNonBlank(
                item.optString("album_name", ""),
                item.optString("album", "")
            )
            MusicPlayRequest(
                song = song,
                artist = artist,
                album = album,
                rawQuery = rawQuery,
                requestedPackage = pkg
            )
        }.getOrNull()
    }

    fun parseMusicPlayHelperDataJson(
        playDataJson: String?,
        requestedPkg: String = ""
    ): MusicPlayRequest {
        val safePkg = requestedPkg.trim()
        if (playDataJson.isNullOrBlank()) {
            return MusicPlayRequest(requestedPackage = safePkg)
        }
        return runCatching {
            val arr = JSONArray(playDataJson)
            if (arr.length() == 0) {
                return MusicPlayRequest(requestedPackage = safePkg)
            }
            val item = arr.optJSONObject(0)
                ?: return MusicPlayRequest(requestedPackage = safePkg)
            val song = firstNonBlank(
                item.optString("origin_song", ""),
                item.optString("song", "")
            )
            val artist = firstNonBlank(item.optString("artist", ""))
            val album = firstNonBlank(item.optString("album_name", ""))
            MusicPlayRequest(
                song = song,
                artist = artist,
                album = album,
                requestedPackage = safePkg
            )
        }.getOrElse {
            MusicPlayRequest(requestedPackage = safePkg)
        }
    }

    fun shouldRedirectToCustomApp(
        requestedPkg: String?,
        defaultCustomPkg: String?,
        isRequestedPkgInstalled: Boolean,
        explicitCpSpecified: Boolean = false
    ): Boolean {
        if (!XiaoAiMusicSourcePolicy.isCustomMusicPackage(defaultCustomPkg)) return false
        val req = requestedPkg?.trim().orEmpty()
        if (req == defaultCustomPkg) return true
        if (req.isEmpty() || req == XiaoAiMusicSourcePolicy.SMART_PACKAGE) return true
        if (!isRequestedPkgInstalled) return true
        if (req in XiaoAiMusicSourcePolicy.OFFICIAL_MUSIC_PACKAGES && !explicitCpSpecified) return true
        return false
    }

    private fun firstNonBlank(vararg values: String): String {
        for (value in values) {
            val trimmed = value.trim()
            if (trimmed.isNotEmpty() && !trimmed.equals("null", ignoreCase = true)) {
                return trimmed
            }
        }
        return ""
    }

    private fun cleanSegment(input: String): String {
        var s = input.trim()
        while (s.length >= 2) {
            val first = s.first()
            val last = s.last()
            val paired = (first == '"' && last == '"') ||
                (first == '\'' && last == '\'') ||
                (first == '“' && last == '”') ||
                (first == '《' && last == '》')
            if (paired) {
                s = s.substring(1, s.length - 1).trim()
            } else {
                break
            }
        }
        return s
    }
}

/**
 * Host-side scanner using modern API 33+ PackageManager flags (zero deprecated APIs).
 */
internal object XiaoAiMusicSourceScanner {

    private const val ACTION_MEDIA3_SESSION_SERVICE = "androidx.media3.session.MediaSessionService"
    private const val ACTION_MEDIA_BROWSER_SERVICE = "android.media.browse.MediaBrowserService"

    private data class RawAppInfo(
        val packageName: String,
        val label: String,
        val versionCode: Int,
        val versionName: String,
        val isPureSystemApp: Boolean,
        val category: Int
    )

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
        val raw = buildFallbackRawAppInfo(context.packageManager, packageName) ?: return null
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
        val pkgFlags = PackageManager.PackageInfoFlags.of(0L)
        val resFlags = PackageManager.ResolveInfoFlags.of(0L)
        val ai = runCatching { pm.getPackageInfo(packageName, pkgFlags) }.getOrNull()?.applicationInfo
            ?: return false
        val hasMedia3 = runCatching {
            pm.queryIntentServices(Intent(ACTION_MEDIA3_SESSION_SERVICE).setPackage(packageName), resFlags)
                .isNotEmpty()
        }.getOrDefault(false)
        if (hasMedia3) return true
        val hasMediaBrowser = runCatching {
            pm.queryIntentServices(Intent(ACTION_MEDIA_BROWSER_SERVICE).setPackage(packageName), resFlags)
                .isNotEmpty()
        }.getOrDefault(false)
        if (hasMediaBrowser) return true
        val hasAppMusic = runCatching {
            pm.queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC).setPackage(packageName),
                resFlags
            ).isNotEmpty()
        }.getOrDefault(false)
        if (hasAppMusic) return true
        val hasPlayFromSearch = runCatching {
            pm.queryIntentActivities(
                Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).setPackage(packageName),
                resFlags
            ).isNotEmpty()
        }.getOrDefault(false)
        if (hasPlayFromSearch) return true
        return !isPureSystemApp(ai.flags) && ai.category == ApplicationInfo.CATEGORY_AUDIO
    }

    private fun queryLaunchableApps(pm: PackageManager): LinkedHashMap<String, RawAppInfo> {
        val map = LinkedHashMap<String, RawAppInfo>()
        val resFlags = PackageManager.ResolveInfoFlags.of(0L)
        val pkgFlags = PackageManager.PackageInfoFlags.of(0L)
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching { pm.queryIntentActivities(launcherIntent, resFlags) }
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
            val vCode = extractVersionCode(pkgInfo)
            val vName = pkgInfo?.versionName.orEmpty()
            map[pkg] = RawAppInfo(
                packageName = pkg,
                label = label,
                versionCode = vCode,
                versionName = vName,
                isPureSystemApp = isPureSystemApp(ai.flags),
                category = ai.category
            )
        }
        return map
    }

    private fun buildFallbackRawAppInfo(pm: PackageManager, pkg: String): RawAppInfo? {
        val pkgInfo = runCatching { pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0L)) }
            .getOrNull() ?: return null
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
        val resFlags = PackageManager.ResolveInfoFlags.of(0L)

        fun addServiceMatches(action: String) {
            val services = runCatching { pm.queryIntentServices(Intent(action), resFlags) }
                .getOrDefault(emptyList())
            for (info in services) {
                val pkg = info.serviceInfo?.packageName
                if (!pkg.isNullOrBlank()) detected.add(pkg)
            }
        }

        fun addActivityMatches(intent: Intent) {
            val activities = runCatching { pm.queryIntentActivities(intent, resFlags) }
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

        detected.removeAll(XiaoAiMusicSourcePolicy.OFFICIAL_MUSIC_PACKAGES)
        detected.removeAll(XiaoAiMusicSourcePolicy.EXCLUDED_SYSTEM_PACKAGES)
        return detected
    }

    private fun isPureSystemApp(flags: Int): Boolean {
        val isSystem = (flags and ApplicationInfo.FLAG_SYSTEM) != 0
        val isUpdatedSystem = (flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        return isSystem && !isUpdatedSystem
    }

    private fun extractVersionCode(pkgInfo: android.content.pm.PackageInfo?): Int {
        if (pkgInfo == null) return 1
        return pkgInfo.longVersionCode.coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
    }
}
