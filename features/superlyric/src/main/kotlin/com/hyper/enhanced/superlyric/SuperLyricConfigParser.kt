package com.hyper.enhanced.superlyric

import com.hchen.hooktool.ModuleConfig
import org.json.JSONObject

data class SuperLyricRuntimeConfig(
    val globalEnabled: Boolean = true,
    val masterEnabled: Boolean = true,
    val systemServiceEnabled: Boolean = true,
    val disabledApps: Set<String> = emptySet(),
    val logLevel: Int = 0,
    val dexKitCacheVersion: Int = 0
) {
    fun isSystemServiceEffective(): Boolean =
        globalEnabled && masterEnabled && systemServiceEnabled

    fun isMusicAppEffective(packageName: String): Boolean =
        globalEnabled && masterEnabled && packageName !in disabledApps
}

object SuperLyricConfigParser {

    fun parse(jsonText: String?): SuperLyricRuntimeConfig {
        if (jsonText.isNullOrBlank()) return SuperLyricRuntimeConfig()
        val json = runCatching { JSONObject(jsonText) }.getOrNull() ?: return SuperLyricRuntimeConfig()
        return parse(json)
    }

    fun parse(json: JSONObject): SuperLyricRuntimeConfig {
        val disabled = LinkedHashSet<String>()
        val arr = json.optJSONArray(SuperLyricConstants.KEY_DISABLED_APPS)
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val pkg = arr.optString(i).trim()
                if (pkg.isNotEmpty()) disabled.add(pkg)
            }
        }
        return SuperLyricRuntimeConfig(
            globalEnabled = json.optBoolean(SuperLyricConstants.KEY_GLOBAL_ENABLED, true),
            masterEnabled = json.optBoolean(SuperLyricConstants.KEY_MASTER_ENABLED, true),
            systemServiceEnabled = json.optBoolean(SuperLyricConstants.KEY_SYSTEM_SERVICE_ENABLED, true),
            disabledApps = disabled,
            logLevel = json.optInt(SuperLyricConstants.KEY_LOG_LEVEL, 0).coerceIn(0, 3),
            dexKitCacheVersion = json.optInt(SuperLyricConstants.KEY_DEXKIT_CACHE_VERSION, 0).coerceAtLeast(0)
        )
    }

    fun toHookToolLogLevel(index: Int): Int = when (index) {
        0 -> ModuleConfig.LOG_I
        1 -> ModuleConfig.LOG_W
        2 -> ModuleConfig.LOG_E
        3 -> ModuleConfig.LOG_D
        else -> ModuleConfig.LOG_I
    }
}
