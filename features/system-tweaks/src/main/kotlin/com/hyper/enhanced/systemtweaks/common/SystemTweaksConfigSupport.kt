/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Thin config parsing and snapshot-binding glue on top of `:core:hook-java`'s
 * lock-free [HostConfigStore].
 */
package com.hyper.enhanced.systemtweaks.common

import com.hyper.enhanced.hookkit.HostConfigStore
import org.json.JSONObject

internal object SystemTweaksJsonParser {
    private val BOOL_FIELD_REGEX = Regex(""""([^"]+)"\s*:\s*(true|false)""")
    private val INT_FIELD_REGEX = Regex(""""([^"]+)"\s*:\s*(-?\d+)""")

    fun parseBooleans(raw: String?): Map<String, Boolean> {
        if (raw.isNullOrBlank()) return emptyMap()
        val trimmed = raw.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return emptyMap()
        val values = HashMap<String, Boolean>()
        for (match in BOOL_FIELD_REGEX.findAll(trimmed)) {
            values[match.groupValues[1]] = match.groupValues[2].toBooleanStrict()
        }
        return values
    }

    fun parseInts(raw: String?): Map<String, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        val trimmed = raw.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return emptyMap()
        val values = HashMap<String, Int>()
        for (match in INT_FIELD_REGEX.findAll(trimmed)) {
            match.groupValues[2].toIntOrNull()?.let { value ->
                values[match.groupValues[1]] = value
            }
        }
        return values
    }
}

/**
 * Caches a parsed immutable config object keyed by [JSONObject] identity from [HostConfigStore].
 *
 * Because [HostConfigStore] preserves the same [JSONObject] instance across unchanged refreshes,
 * hot-path calls perform a single lock-free `AtomicReference` read plus a pointer comparison (`===`)
 * with zero disk I/O, zero JSON lookups, and zero allocations.
 */
internal class SnapshotConfigBinder<T : Any>(
    private val defaultValue: T,
    private val mapper: (JSONObject) -> T
) {
    @Volatile
    private var cachedJson: JSONObject? = null

    @Volatile
    private var cachedValue: T = defaultValue

    fun bind(json: JSONObject): T {
        if (json === cachedJson) {
            return cachedValue
        }
        val mapped = if (json.length() == 0) defaultValue else mapper(json)
        cachedValue = mapped
        cachedJson = json
        return mapped
    }

    fun preloadSystem(configStore: HostConfigStore): T =
        bind(configStore.refreshSystemConfig())

    fun snapshotSystem(configStore: HostConfigStore): T =
        bind(configStore.getSystemConfigSnapshot())

    fun preloadHost(
        configStore: HostConfigStore,
        packageName: String,
        includeDeviceProtected: Boolean = true
    ): T = bind(configStore.refreshHostConfig(packageName, includeDeviceProtected = includeDeviceProtected))

    fun snapshotHost(
        configStore: HostConfigStore,
        packageName: String,
        includeDeviceProtected: Boolean = true
    ): T = bind(configStore.getHostConfigSnapshot(packageName, includeDeviceProtected = includeDeviceProtected))
}
