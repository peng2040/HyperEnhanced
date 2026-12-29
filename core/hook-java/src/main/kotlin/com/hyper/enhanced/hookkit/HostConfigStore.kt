package com.hyper.enhanced.hookkit

import com.hyper.enhanced.contract.HookConfigKeys
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe CE / DE / System JSON configuration reader with `exists + mtime + length` caching.
 * Replaces duplicated per-host config loaders across hook coordinators.
 */
class HostConfigStore(
    private val systemConfigPath: String = HookConfigKeys.SYSTEM_HOOK_CONFIG_PATH,
    private val cePathProvider: (String) -> String = HookConfigKeys::hostCeConfigPath,
    private val dePathProvider: (String) -> String = HookConfigKeys::hostDeConfigPath
) {
    private data class CacheEntry(
        val exists: Boolean,
        val mtime: Long,
        val length: Long,
        val json: JSONObject
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    fun loadHostConfig(
        packageName: String,
        includeDeviceProtected: Boolean = false
    ): JSONObject {
        val cePath = cePathProvider(packageName)
        val ceFile = File(cePath)
        if (ceFile.exists() && ceFile.canRead()) {
            return loadFile(ceFile)
        }
        if (includeDeviceProtected) {
            val deFile = File(dePathProvider(packageName))
            if (deFile.exists() && deFile.canRead()) {
                return loadFile(deFile)
            }
        }
        // Cache negative lookup on CE path as well so missing config files don't re-allocate JSONObject repeatedly.
        return loadFile(ceFile)
    }

    fun loadSystemConfig(): JSONObject = loadFile(File(systemConfigPath))

    fun loadFile(file: File): JSONObject {
        val key = file.path
        val exists = file.exists() && file.canRead()
        val mtime = if (exists) file.lastModified() else -1L
        val length = if (exists) file.length() else -1L
        val cached = cache[key]
        if (cached != null &&
            cached.exists == exists &&
            cached.mtime == mtime &&
            cached.length == length
        ) {
            return cached.json
        }
        val parsed = if (exists) {
            runCatching { JSONObject(file.readText(Charsets.UTF_8)) }.getOrDefault(JSONObject())
        } else {
            JSONObject()
        }
        cache[key] = CacheEntry(exists, mtime, length, parsed)
        return parsed
    }

    fun invalidate(packageName: String? = null) {
        if (packageName == null) {
            cache.clear()
            return
        }
        cache.remove(cePathProvider(packageName))
        cache.remove(dePathProvider(packageName))
    }

    fun invalidateSystemConfig() {
        cache.remove(systemConfigPath)
    }
}
