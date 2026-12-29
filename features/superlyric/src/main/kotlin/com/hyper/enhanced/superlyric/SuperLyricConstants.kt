package com.hyper.enhanced.superlyric

import com.hchen.superlyric.data.SupportedApps

enum class SuperLyricAcquireMode(val label: String) {
    HOOK("Hook 获取"),
    HOOK_WITH_KUGOU_FALLBACK("Hook 获取 + 酷狗兜底"),
    NETWORK("网络获取")
}

data class SuperLyricMusicAppSpec(
    val packageName: String,
    val displayName: String,
    val acquireMode: SuperLyricAcquireMode
)

object SuperLyricConstants {
    const val PKG_STANDALONE = "com.hchen.superlyric"
    const val KEY_GROUP = "feature_superlyric_group"

    const val SYSTEM_CONFIG_PATH = "/data/system/hyper_enhanced/hook_config.json"
    const val SYSTEM_STATUS_PATH = "/data/system/hyper_enhanced/superlyric_status.json"
    const val SYSTEM_HEALTH_KEY = "superlyric:system"

    const val KEY_GLOBAL_ENABLED = "globalEnabled"
    const val KEY_MASTER_ENABLED = "superLyricMasterEnabled"
    const val KEY_SYSTEM_SERVICE_ENABLED = "superLyricSystemServiceEnabled"
    const val KEY_DISABLED_APPS = "superLyricDisabledApps"
    const val KEY_LOG_LEVEL = "superLyricLogLevel"
    const val KEY_DEXKIT_CACHE_VERSION = "superLyricDexKitCacheVersion"

    const val HOOK_CONFIG_FILENAME = "hyper_enhanced_hook_config.json"
    const val HOOK_STATUS_FILENAME = "hyper_enhanced_hook_status.json"
    const val CACHE_FORMAT_FILENAME = "super_lyric_cache_format"

    val SUPPORTED_MUSIC_APPS: List<SuperLyricMusicAppSpec> = listOf(
        SuperLyricMusicAppSpec("com.apple.android.music", "Apple Music", SuperLyricAcquireMode.HOOK),
        SuperLyricMusicAppSpec("cn.wenyu.bodian", "波点音乐", SuperLyricAcquireMode.HOOK_WITH_KUGOU_FALLBACK),
        SuperLyricMusicAppSpec("com.kugou.android", "酷狗音乐", SuperLyricAcquireMode.HOOK),
        SuperLyricMusicAppSpec("com.kugou.android.lite", "酷狗概念版", SuperLyricAcquireMode.HOOK),
        SuperLyricMusicAppSpec("cn.kuwo.player", "酷我音乐", SuperLyricAcquireMode.HOOK_WITH_KUGOU_FALLBACK),
        SuperLyricMusicAppSpec("cn.kuwo.kwmusiccar", "酷我音乐车机版", SuperLyricAcquireMode.HOOK_WITH_KUGOU_FALLBACK),
        SuperLyricMusicAppSpec("cmccwm.mobilemusic", "咪咕音乐", SuperLyricAcquireMode.HOOK_WITH_KUGOU_FALLBACK),
        SuperLyricMusicAppSpec("com.miui.player", "小米音乐", SuperLyricAcquireMode.HOOK),
        SuperLyricMusicAppSpec("com.netease.cloudmusic", "网易云音乐", SuperLyricAcquireMode.NETWORK),
        SuperLyricMusicAppSpec("com.maxmpz.audioplayer", "Poweramp", SuperLyricAcquireMode.HOOK_WITH_KUGOU_FALLBACK),
        SuperLyricMusicAppSpec("com.tencent.qqmusic", "QQ 音乐", SuperLyricAcquireMode.HOOK),
        SuperLyricMusicAppSpec("com.salt.music", "椒盐音乐", SuperLyricAcquireMode.HOOK_WITH_KUGOU_FALLBACK),
        SuperLyricMusicAppSpec("com.luna.music", "汽水音乐", SuperLyricAcquireMode.HOOK_WITH_KUGOU_FALLBACK),
        SuperLyricMusicAppSpec("com.spotify.music", "Spotify", SuperLyricAcquireMode.NETWORK)
    )

    val SUPPORTED_MUSIC_PACKAGES: Set<String> = SupportedApps.PACKAGES

    fun hostConfigPath(packageName: String): String =
        "/data/data/$packageName/files/$HOOK_CONFIG_FILENAME"

    fun hostStatusPath(packageName: String): String =
        "/data/data/$packageName/files/$HOOK_STATUS_FILENAME"
}
