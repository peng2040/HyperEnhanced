/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Adapted from HyperCeiler (https://github.com/ReChronoRain/HyperCeiler)
 *   com.sevtinge.hyperceiler.libhook.rules.securitycenter.DisableNetworkAssistantOfflineInfoManager
 * Copyright (C) 2023-2026 HyperCeiler Contributors
 * Modified for HyperEnhanced integration (2026-12-25):
 *   - Ported to native libxposed 102 API with zero DexKit dependency.
 *   - Added coverage for OffLineData$BaseData#getIsOffline() and SimUserInfo#isOffline()
 *     for HyperOS 4 MIUISecurityCenter (13.8.1+), covering main and .remote processes.
 *   - Strict three-layer gating with zero-side-effect disabling and isolated status file.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 */
package com.hyper.enhanced.systemtweaks.securitycenter

import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.hookkit.HostStatusWriter

import android.util.Log
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import org.json.JSONObject
import java.io.File
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap

internal data class SecurityCenterNetworkAssistantConfig(
    val globalEnabled: Boolean = true,
    val masterEnabled: Boolean = true,
    val restoreNetworkAssistant: Boolean = true
) {
    val isEffective: Boolean
        get() = globalEnabled && masterEnabled && restoreNetworkAssistant

    companion object {
        private val BOOL_FIELD_REGEX = Regex(""""([^"]+)"\s*:\s*(true|false)""")

        fun parseFromJson(raw: String?): SecurityCenterNetworkAssistantConfig {
            if (raw.isNullOrBlank()) return SecurityCenterNetworkAssistantConfig()
            val trimmed = raw.trim()
            if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return SecurityCenterNetworkAssistantConfig()
            val values = HashMap<String, Boolean>()
            for (match in BOOL_FIELD_REGEX.findAll(trimmed)) {
                values[match.groupValues[1]] = match.groupValues[2].toBooleanStrict()
            }
            return SecurityCenterNetworkAssistantConfig(
                globalEnabled = values["globalEnabled"] ?: true,
                masterEnabled = values["securityCenterMasterEnabled"] ?: true,
                restoreNetworkAssistant = values["securityCenterRestoreNetworkAssistant"] ?: true
            )
        }
    }
}

internal class SecurityCenterNetworkAssistantHook(
    private val module: XposedModule,
    private val statusWriter: HostStatusWriter = HostStatusWriter()
) {

    private data class CachedConfig(
        val path: String,
        val exists: Boolean,
        val mtime: Long,
        val length: Long,
        val config: SecurityCenterNetworkAssistantConfig
    )

    private val configCache = ConcurrentHashMap<String, CachedConfig>()

    fun onPackageReady(
        param: XposedModuleInterface.PackageReadyParam,
        processName: String = ""
    ) {
        if (!param.isFirstPackage || param.packageName != PKG_SECURITY_CENTER) return

        val isPrimaryOrRemoteProcess = processName.isBlank() ||
            processName == PKG_SECURITY_CENTER ||
            processName == "$PKG_SECURITY_CENTER.remote"

        val appInfo = param.applicationInfo
        val dataDir = appInfo.deviceProtectedDataDir ?: appInfo.dataDir ?: ""
        val statusPath = if (dataDir.isNotBlank()) {
            "$dataDir/files/$STATUS_FILENAME"
        } else {
            DE_STATUS_PATH
        }

        val config = loadConfig(dataDir)
        if (!config.isEffective) {
            if (isPrimaryOrRemoteProcess) {
                writeStatus(statusPath, ok = true)
            }
            return
        }

        val classLoader = param.classLoader
        var baseDataIsOfflineHooked = false
        var simUserInfoIsOfflineHooked = false
        var lastError: String? = null

        // 1. Hook OffLineData$BaseData (constructors, isOffline(), getIsOffline())
        runCatching {
            val baseDataClass = classLoader.loadClass(CLASS_OFFLINE_BASE_DATA)
            val isOfflineField: Field? = runCatching {
                baseDataClass.getDeclaredField("isOffline").apply { isAccessible = true }
            }.getOrNull()

            for (ctor in baseDataClass.declaredConstructors) {
                runCatching {
                    val builder = module.hook(ctor)
                    if (module.apiVersion >= 102) {
                        builder.setId("sec_traffic:base_data_ctor:${ctor.parameterTypes.size}")
                    }
                    builder.intercept { chain ->
                        val result = chain.proceed()
                        if (isOfflineField != null && loadConfig(dataDir).isEffective) {
                            val instance = chain.thisObject
                            if (instance != null) {
                                runCatching { isOfflineField.setBoolean(instance, false) }
                            }
                        }
                        result
                    }
                }.onFailure { t ->
                    module.log(Log.WARN, TAG, "Hook BaseData ctor failed: ${t.message}")
                }
            }

            baseDataIsOfflineHooked = hookZeroArgBooleanReturnFalse(
                targetClass = baseDataClass,
                methodName = "isOffline",
                hookId = "sec_traffic:base_data_is_offline",
                dataDir = dataDir
            )
            hookZeroArgBooleanReturnFalse(
                targetClass = baseDataClass,
                methodName = "getIsOffline",
                hookId = "sec_traffic:base_data_get_is_offline",
                dataDir = dataDir
            )
        }.onFailure { t ->
            lastError = t.message ?: t.javaClass.simpleName
            module.log(Log.ERROR, TAG, "Failed to hook $CLASS_OFFLINE_BASE_DATA: $lastError", t)
        }

        // 2. Hook SimUserInfo#isOffline()
        runCatching {
            val simUserInfoClass = classLoader.loadClass(CLASS_SIM_USER_INFO)
            simUserInfoIsOfflineHooked = hookZeroArgBooleanReturnFalse(
                targetClass = simUserInfoClass,
                methodName = "isOffline",
                hookId = "sec_traffic:sim_user_info_is_offline",
                dataDir = dataDir
            )
        }.onFailure { t ->
            if (lastError == null) {
                lastError = t.message ?: t.javaClass.simpleName
            }
            module.log(Log.ERROR, TAG, "Failed to hook $CLASS_SIM_USER_INFO: ${t.message}", t)
        }

        val ok = baseDataIsOfflineHooked || simUserInfoIsOfflineHooked
        val partial = ok && (!baseDataIsOfflineHooked || !simUserInfoIsOfflineHooked)
        val statusError = when {
            !ok -> lastError ?: "Missing OffLineData\$BaseData#isOffline and SimUserInfo#isOffline"
            !baseDataIsOfflineHooked -> "OffLineData\$BaseData#isOffline 未命中"
            !simUserInfoIsOfflineHooked -> "SimUserInfo#isOffline 未命中"
            else -> null
        }

        module.log(
            if (ok) Log.INFO else Log.ERROR,
            TAG,
            "NetworkAssistant offline bypass installed (process=$processName, baseData=$baseDataIsOfflineHooked, simUserInfo=$simUserInfoIsOfflineHooked)"
        )
        if (isPrimaryOrRemoteProcess) {
            writeStatus(statusPath, ok = ok, partial = partial, error = statusError)
        }
    }

    private fun hookZeroArgBooleanReturnFalse(
        targetClass: Class<*>,
        methodName: String,
        hookId: String,
        dataDir: String
    ): Boolean {
        val method: Method = targetClass.declaredMethods.firstOrNull { m ->
            m.name == methodName &&
                m.parameterTypes.isEmpty() &&
                (m.returnType == Boolean::class.javaPrimitiveType || m.returnType == Boolean::class.javaObjectType)
        } ?: return false
        return runCatching {
            val builder = module.hook(method)
            if (module.apiVersion >= 102) {
                builder.setId(hookId)
            }
            builder.intercept { chain ->
                if (loadConfig(dataDir).isEffective) {
                    false
                } else {
                    chain.proceed()
                }
            }
            true
        }.getOrElse { t ->
            module.log(Log.ERROR, TAG, "Hook ${targetClass.name}#$methodName failed: ${t.message}", t)
            false
        }
    }

    private fun loadConfig(dataDir: String): SecurityCenterNetworkAssistantConfig {
        val candidates = buildList {
            if (dataDir.isNotBlank()) add("$dataDir/files/$CONFIG_FILENAME")
            add(DE_CONFIG_PATH)
            add(CE_CONFIG_PATH)
        }.distinct()
        val existingFile = candidates.map { File(it) }.firstOrNull { it.exists() && it.canRead() }
            ?: return SecurityCenterNetworkAssistantConfig()
        val path = existingFile.absolutePath
        val mtime = existingFile.lastModified()
        val length = existingFile.length()
        val cached = configCache[PKG_SECURITY_CENTER]
        if (cached != null &&
            cached.path == path &&
            cached.exists &&
            cached.mtime == mtime &&
            cached.length == length
        ) {
            return cached.config
        }
        val parsed = runCatching {
            SecurityCenterNetworkAssistantConfig.parseFromJson(existingFile.readText(Charsets.UTF_8))
        }.getOrDefault(SecurityCenterNetworkAssistantConfig())
        configCache[PKG_SECURITY_CENTER] = CachedConfig(path, true, mtime, length, parsed)
        return parsed
    }

    private fun writeStatus(
        path: String,
        ok: Boolean,
        partial: Boolean = false,
        error: String? = null
    ) {
        val state = when {
            !ok -> HookHealthState.FAILED
            partial -> HookHealthState.PARTIAL
            else -> HookHealthState.OK
        }
        val cleanError = error?.replace('\n', ' ')?.replace('\r', ' ')?.trim()?.takeIf { it.isNotEmpty() }
        val payload = JSONObject()
            .put("ok", ok)
            .put("partial", partial)
            .put("state", state.name)
            .put("ts", System.currentTimeMillis())
            .apply {
                if (cleanError != null) put("error", cleanError)
            }
            .toString()
        statusWriter.writeStatusFile(File(path), payload)
        statusWriter.writeUnitStatus(PKG_SECURITY_CENTER, "securitycenter_network_assistant", state, cleanError, deviceProtected = true)
    }

    companion object {
        private const val TAG = "HyperEnhancedSecTraffic"
        private const val CLASS_OFFLINE_BASE_DATA = "com.miui.networkassistant.ui.bean.OffLineData\$BaseData"
        private const val CLASS_SIM_USER_INFO = "com.miui.networkassistant.config.SimUserInfo"
        const val PKG_SECURITY_CENTER = "com.miui.securitycenter"
        const val CONFIG_FILENAME = "hyper_enhanced_hook_config.json"
        const val STATUS_FILENAME = "hyper_enhanced_sec_traffic_status.json"
        const val DE_CONFIG_PATH = "/data/user_de/0/com.miui.securitycenter/files/$CONFIG_FILENAME"
        const val CE_CONFIG_PATH = "/data/data/com.miui.securitycenter/files/$CONFIG_FILENAME"
        const val DE_STATUS_PATH = "/data/user_de/0/com.miui.securitycenter/files/$STATUS_FILENAME"
    }
}
