/*
 * Adapted from HyperPasskey (https://github.com/Howard20181/HyperPasskey)
 * Copyright (C) Howard20181
 * Modified for HyperEnhanced integration (2026-12-23)
 *
 * Licensed under the GNU General Public License v3.0 (GPL-3.0).
 */
package com.hyper.enhanced.passkey

import org.json.JSONObject

object PasskeyConstants {
    const val TAG = "HyperEnhancedPasskey"

    const val PKG_SYSTEM = "system"
    const val PKG_SETTINGS = "com.android.settings"
    const val PKG_SECURITY_CENTER = "com.miui.securitycenter"
    const val PKG_XIAOMI_SCANNER = "com.xiaomi.scanner"
    const val PKG_UPSTREAM_STANDALONE = "io.github.howard20181.hyperpasskey"

    const val SYSTEM_CONFIG_PATH = "/data/system/hyper_enhanced/hook_config.json"
    const val SYSTEM_STATUS_PATH = "/data/system/hyper_enhanced/hook_status.json"
    const val SETTINGS_DE_CONFIG_PATH =
        "/data/user_de/0/com.android.settings/files/hyper_enhanced_hook_config.json"
    const val SETTINGS_DE_STATUS_PATH =
        "/data/user_de/0/com.android.settings/files/hyper_enhanced_hook_status.json"
    const val SECURITY_CENTER_DE_CONFIG_PATH =
        "/data/user_de/0/com.miui.securitycenter/files/hyper_enhanced_hook_config.json"
    const val SECURITY_CENTER_DE_STATUS_PATH =
        "/data/user_de/0/com.miui.securitycenter/files/hyper_enhanced_hook_status.json"

    const val KEY_GLOBAL_ENABLED = "globalEnabled"
    const val KEY_PASSKEY_MASTER = "passkeyMasterEnabled"
    const val KEY_SYSTEM_SERVER = "passkeySystemServer"
    const val KEY_SETTINGS = "passkeySettings"
    const val KEY_SECURITY_CENTER = "passkeySecurityCenter"
    const val KEY_SCANNER = "passkeyScanner"

    fun configPathForPackage(packageName: String): String =
        "/data/data/$packageName/files/hyper_enhanced_hook_config.json"

    fun statusPathForPackage(packageName: String): String =
        "/data/data/$packageName/files/hyper_enhanced_hook_status.json"
}

data class PasskeyHookConfig(
    val enableSystemServer: Boolean = true,
    val enableSettings: Boolean = true,
    val enableSecurityCenter: Boolean = true,
    val enableScanner: Boolean = true
) {
    companion object {
        private val BOOL_FIELD_REGEX = Regex(""""([^"]+)"\s*:\s*(true|false)""")

        fun parseFromJsonObject(json: JSONObject?): PasskeyHookConfig {
            if (json == null) return PasskeyHookConfig()
            val globalOk = json.optBoolean(PasskeyConstants.KEY_GLOBAL_ENABLED, true)
            val masterOk = json.optBoolean(PasskeyConstants.KEY_PASSKEY_MASTER, true)
            val groupOk = globalOk && masterOk
            return PasskeyHookConfig(
                enableSystemServer = groupOk && json.optBoolean(PasskeyConstants.KEY_SYSTEM_SERVER, true),
                enableSettings = groupOk && json.optBoolean(PasskeyConstants.KEY_SETTINGS, true),
                enableSecurityCenter = groupOk && json.optBoolean(PasskeyConstants.KEY_SECURITY_CENTER, true),
                enableScanner = groupOk && json.optBoolean(PasskeyConstants.KEY_SCANNER, true)
            )
        }

        fun parseFromJson(raw: String?): PasskeyHookConfig {
            if (raw.isNullOrBlank()) return PasskeyHookConfig()
            val trimmed = raw.trim()
            if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return PasskeyHookConfig()
            val values = HashMap<String, Boolean>()
            for (match in BOOL_FIELD_REGEX.findAll(trimmed)) {
                values[match.groupValues[1]] = match.groupValues[2].toBooleanStrict()
            }
            val globalOk = values[PasskeyConstants.KEY_GLOBAL_ENABLED] ?: true
            val masterOk = values[PasskeyConstants.KEY_PASSKEY_MASTER] ?: true
            val groupOk = globalOk && masterOk
            return PasskeyHookConfig(
                enableSystemServer = groupOk && (values[PasskeyConstants.KEY_SYSTEM_SERVER] ?: true),
                enableSettings = groupOk && (values[PasskeyConstants.KEY_SETTINGS] ?: true),
                enableSecurityCenter = groupOk && (values[PasskeyConstants.KEY_SECURITY_CENTER] ?: true),
                enableScanner = groupOk && (values[PasskeyConstants.KEY_SCANNER] ?: true)
            )
        }
    }
}
