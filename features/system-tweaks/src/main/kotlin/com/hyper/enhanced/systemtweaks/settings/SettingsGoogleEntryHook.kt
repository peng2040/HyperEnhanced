/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Adapted from Hyper Helper (https://github.com/HowieHChen/XiaomiHelper)
 *   dev.lackluster.mihelper.hook.rules.settings.HeaderList
 * Copyright (C) HowieHChen
 * References HyperCeiler (https://github.com/ReChronoRain/HyperCeiler)
 *   com.sevtinge.hyperceiler.module.hook.systemsettings.HyperCeilerSettings
 * Copyright (C) 2023-2024 HyperCeiler Contributions
 * Modified for HyperEnhanced integration (2026-12-25):
 *   - Ported to native libxposed 102 API without KavaRef or RemotePreferences.
 *   - Strict three-layer gating with zero-side-effect disabling and isolated status file.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 */
package com.hyper.enhanced.systemtweaks.settings

import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.hookkit.HostConfigStore
import com.hyper.enhanced.hookkit.HostStatusWriter
import com.hyper.enhanced.hookkit.SafeHookGuard
import com.hyper.enhanced.systemtweaks.SettingsGoogleHookPlugin
import com.hyper.enhanced.systemtweaks.common.SnapshotConfigBinder
import com.hyper.enhanced.systemtweaks.common.SystemTweaksJsonParser

import android.util.Log
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import org.json.JSONObject
import java.io.File
import java.lang.reflect.Method

internal data class SettingsGoogleConfig(
    val globalEnabled: Boolean = true,
    val masterEnabled: Boolean = true,
    val showGoogleEntry: Boolean = false
) {
    val isEffective: Boolean
        get() = globalEnabled && masterEnabled && showGoogleEntry

    companion object {
        fun fromJsonObject(json: JSONObject): SettingsGoogleConfig = SettingsGoogleConfig(
            globalEnabled = json.optBoolean("globalEnabled", true),
            masterEnabled = json.optBoolean("settingsMasterEnabled", true),
            showGoogleEntry = json.optBoolean("settingsShowGoogleEntry", false)
        )

        fun parseFromJson(raw: String?): SettingsGoogleConfig {
            val values = SystemTweaksJsonParser.parseBooleans(raw)
            if (values.isEmpty()) return SettingsGoogleConfig()
            return SettingsGoogleConfig(
                globalEnabled = values["globalEnabled"] ?: true,
                masterEnabled = values["settingsMasterEnabled"] ?: true,
                showGoogleEntry = values["settingsShowGoogleEntry"] ?: false
            )
        }
    }
}

internal class SettingsGoogleEntryHook(
    private val module: XposedModule,
    private val configStore: HostConfigStore = HostConfigStore(),
    private val statusWriter: HostStatusWriter = HostStatusWriter()
) {

    private val configBinder = SnapshotConfigBinder(
        defaultValue = SettingsGoogleConfig(),
        mapper = SettingsGoogleConfig::fromJsonObject
    )

    @Volatile
    private var cachedIsGlobalBuild: Boolean? = null

    fun onPackageReady(param: XposedModuleInterface.PackageReadyParam) {
        if (!param.isFirstPackage || param.packageName != PKG_SETTINGS) return

        val unitId = SettingsGoogleHookPlugin.UNIT_ID
        SafeHookGuard.bindUnitStatus(
            unitId = unitId,
            packageName = PKG_SETTINGS,
            statusWriter = statusWriter,
            deviceProtected = true
        )

        val appInfo = param.applicationInfo
        val dataDir = appInfo.deviceProtectedDataDir ?: appInfo.dataDir ?: ""
        val statusPath = if (dataDir.isNotBlank()) {
            "$dataDir/files/$STATUS_FILENAME"
        } else {
            DE_STATUS_PATH
        }

        val config = configBinder.preloadHost(configStore, PKG_SETTINGS, includeDeviceProtected = true)
        if (!config.isEffective) {
            writeStatus(statusPath, ok = true)
            return
        }

        val classLoader = param.classLoader
        if (isGlobalBuild(classLoader)) {
            module.log(Log.INFO, TAG, "Global build detected; skipping Google settings header injection")
            writeStatus(statusPath, ok = true)
            return
        }

        val miuiSettingsClass = runCatching {
            classLoader.loadClass("com.android.settings.MiuiSettings")
        }.getOrNull()
        if (miuiSettingsClass == null) {
            val err = "Missing class com.android.settings.MiuiSettings"
            module.log(Log.ERROR, TAG, err)
            writeStatus(statusPath, ok = false, error = err)
            return
        }

        val updateHeaderListMethod = miuiSettingsClass.declaredMethods.firstOrNull { m ->
            m.name == "updateHeaderList" &&
                m.parameterTypes.size == 1 &&
                List::class.java.isAssignableFrom(m.parameterTypes[0])
        }
        if (updateHeaderListMethod == null) {
            val err = "Missing method MiuiSettings#updateHeaderList(List)"
            module.log(Log.ERROR, TAG, err)
            writeStatus(statusPath, ok = false, error = err)
            return
        }

        val addGoogleHeadersMethod = findAddGoogleSettingsHeaders(miuiSettingsClass)
        if (addGoogleHeadersMethod == null) {
            val err = "Missing method AddGoogleSettingsHeaders(List)"
            module.log(Log.ERROR, TAG, err)
            writeStatus(statusPath, ok = false, error = err)
            return
        }
        addGoogleHeadersMethod.isAccessible = true

        runCatching {
            val builder = module.hook(updateHeaderListMethod)
            if (module.apiVersion >= 102) {
                builder.setId("settings:show_google_entry")
            }
            builder.intercept { chain ->
                val result = chain.proceed()
                SafeHookGuard.guardCall(
                    unitId = unitId,
                    tag = TAG,
                    actionName = "MiuiSettings.updateHeaderList",
                    statusWriter = statusWriter,
                    packageName = PKG_SETTINGS,
                    deviceProtected = true,
                    bypass = { result },
                    block = {
                        // Hot path: lock-free snapshot + reference-identity cache + cached IS_GLOBAL_BUILD flag.
                        if (!configBinder.snapshotHost(configStore, PKG_SETTINGS, includeDeviceProtected = true).isEffective ||
                            isGlobalBuild(classLoader)
                        ) {
                            return@guardCall result
                        }
                        val headerList = chain.getArg(0) as? MutableList<*> ?: return@guardCall result
                        val target = chain.thisObject ?: return@guardCall result
                        runCatching {
                            addGoogleHeadersMethod.invoke(target, headerList)
                        }.onFailure { t ->
                            module.log(Log.ERROR, TAG, "AddGoogleSettingsHeaders invocation failed", t)
                        }
                        result
                    }
                )
            }
            module.log(Log.INFO, TAG, "Hooked MiuiSettings#updateHeaderList for Google settings entry")
            writeStatus(statusPath, ok = true)
        }.onFailure { t ->
            val err = t.message ?: t.javaClass.simpleName
            module.log(Log.ERROR, TAG, "Failed to hook MiuiSettings#updateHeaderList: $err", t)
            writeStatus(statusPath, ok = false, error = err)
        }
    }

    private fun findAddGoogleSettingsHeaders(startClass: Class<*>): Method? {
        var current: Class<*>? = startClass.superclass
        while (current != null && current != Any::class.java) {
            val hit = current.declaredMethods.firstOrNull { m ->
                m.name == "AddGoogleSettingsHeaders" &&
                    m.parameterTypes.size == 1 &&
                    List::class.java.isAssignableFrom(m.parameterTypes[0])
            }
            if (hit != null) return hit
            current = current.superclass
        }
        return startClass.declaredMethods.firstOrNull { m ->
            m.name == "AddGoogleSettingsHeaders" &&
                m.parameterTypes.size == 1 &&
                List::class.java.isAssignableFrom(m.parameterTypes[0])
        }
    }

    private fun isGlobalBuild(classLoader: ClassLoader): Boolean {
        cachedIsGlobalBuild?.let { return it }
        val resolved = runCatching {
            val buildClass = classLoader.loadClass("miui.os.Build")
            val field = buildClass.getField("IS_GLOBAL_BUILD")
            field.getBoolean(null)
        }.getOrDefault(false)
        cachedIsGlobalBuild = resolved
        return resolved
    }

    private fun writeStatus(path: String, ok: Boolean, error: String? = null) {
        val state = if (ok) HookHealthState.OK else HookHealthState.FAILED
        val cleanError = error?.replace('\n', ' ')?.replace('\r', ' ')?.trim()?.takeIf { it.isNotEmpty() }
        val unitId = SettingsGoogleHookPlugin.UNIT_ID
        val payload = JSONObject()
            .put("unitId", unitId)
            .put("ok", ok)
            .put("partial", false)
            .put("state", state.name)
            .put("ts", System.currentTimeMillis())
            .apply {
                if (cleanError != null) put("error", cleanError)
            }
            .toString()
        statusWriter.writeStatusFile(File(path), payload)
        statusWriter.writeUnitStatus(
            packageName = PKG_SETTINGS,
            unitId = unitId,
            state = state,
            error = cleanError,
            deviceProtected = true
        )
    }

    companion object {
        private const val TAG = "HyperEnhancedSettings"
        const val PKG_SETTINGS = "com.android.settings"
        const val CONFIG_FILENAME = "hyper_enhanced_hook_config.json"
        const val STATUS_FILENAME = "hyper_enhanced_settings_status.json"
        const val DE_CONFIG_PATH = "/data/user_de/0/com.android.settings/files/$CONFIG_FILENAME"
        const val CE_CONFIG_PATH = "/data/data/com.android.settings/files/$CONFIG_FILENAME"
        const val DE_STATUS_PATH = "/data/user_de/0/com.android.settings/files/$STATUS_FILENAME"
    }
}
