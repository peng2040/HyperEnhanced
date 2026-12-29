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
import com.hyper.enhanced.hookkit.HostConfigStore
import com.hyper.enhanced.hookkit.HostStatusWriter
import com.hyper.enhanced.hookkit.SafeHookGuard
import com.hyper.enhanced.systemtweaks.SecurityCenterNetworkAssistantHookPlugin
import com.hyper.enhanced.systemtweaks.common.SnapshotConfigBinder
import com.hyper.enhanced.systemtweaks.common.SystemTweaksJsonParser

import android.util.Log
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import org.json.JSONObject
import java.io.File
import java.lang.reflect.Field
import java.lang.reflect.Method

internal data class SecurityCenterNetworkAssistantConfig(
    val globalEnabled: Boolean = true,
    val masterEnabled: Boolean = true,
    val restoreNetworkAssistant: Boolean = true
) {
    val isEffective: Boolean
        get() = globalEnabled && masterEnabled && restoreNetworkAssistant

    companion object {
        fun fromJsonObject(json: JSONObject): SecurityCenterNetworkAssistantConfig =
            SecurityCenterNetworkAssistantConfig(
                globalEnabled = json.optBoolean("globalEnabled", true),
                masterEnabled = json.optBoolean("securityCenterMasterEnabled", true),
                restoreNetworkAssistant = json.optBoolean("securityCenterRestoreNetworkAssistant", true)
            )

        fun parseFromJson(raw: String?): SecurityCenterNetworkAssistantConfig {
            val values = SystemTweaksJsonParser.parseBooleans(raw)
            if (values.isEmpty()) return SecurityCenterNetworkAssistantConfig()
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
    private val configStore: HostConfigStore = HostConfigStore(),
    private val statusWriter: HostStatusWriter = HostStatusWriter()
) {

    private val configBinder = SnapshotConfigBinder(
        defaultValue = SecurityCenterNetworkAssistantConfig(),
        mapper = SecurityCenterNetworkAssistantConfig::fromJsonObject
    )

    fun onPackageReady(
        param: XposedModuleInterface.PackageReadyParam,
        processName: String = ""
    ) {
        if (!param.isFirstPackage || param.packageName != PKG_SECURITY_CENTER) return

        val isPrimaryOrRemoteProcess = processName.isBlank() ||
            processName == PKG_SECURITY_CENTER ||
            processName == "$PKG_SECURITY_CENTER.remote"

        val unitId = SecurityCenterNetworkAssistantHookPlugin.UNIT_ID
        SafeHookGuard.bindUnitStatus(
            unitId = unitId,
            packageName = PKG_SECURITY_CENTER,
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

        val config = configBinder.preloadHost(configStore, PKG_SECURITY_CENTER, includeDeviceProtected = true)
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
                        SafeHookGuard.guardCall(
                            unitId = unitId,
                            tag = TAG,
                            actionName = "OffLineData.BaseData.<init>",
                            statusWriter = statusWriter,
                            packageName = PKG_SECURITY_CENTER,
                            deviceProtected = true,
                            bypass = { result },
                            block = {
                                // Hot path: lock-free snapshot + reference-identity cache.
                                if (isOfflineField != null &&
                                    configBinder.snapshotHost(configStore, PKG_SECURITY_CENTER, includeDeviceProtected = true).isEffective
                                ) {
                                    val instance = chain.thisObject
                                    if (instance != null) {
                                        runCatching { isOfflineField.setBoolean(instance, false) }
                                    }
                                }
                                result
                            }
                        )
                    }
                }.onFailure { t ->
                    module.log(Log.WARN, TAG, "Hook BaseData ctor failed: ${t.message}")
                }
            }

            baseDataIsOfflineHooked = hookZeroArgBooleanReturnFalse(
                targetClass = baseDataClass,
                methodName = "isOffline",
                hookId = "sec_traffic:base_data_is_offline"
            )
            hookZeroArgBooleanReturnFalse(
                targetClass = baseDataClass,
                methodName = "getIsOffline",
                hookId = "sec_traffic:base_data_get_is_offline"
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
                hookId = "sec_traffic:sim_user_info_is_offline"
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
        hookId: String
    ): Boolean {
        val method: Method = targetClass.declaredMethods.firstOrNull { m ->
            m.name == methodName &&
                m.parameterTypes.isEmpty() &&
                (m.returnType == Boolean::class.javaPrimitiveType || m.returnType == Boolean::class.javaObjectType)
        } ?: return false
        val unitId = SecurityCenterNetworkAssistantHookPlugin.UNIT_ID
        return runCatching {
            val builder = module.hook(method)
            if (module.apiVersion >= 102) {
                builder.setId(hookId)
            }
            builder.intercept { chain ->
                SafeHookGuard.guardCall(
                    unitId = unitId,
                    tag = TAG,
                    actionName = hookId,
                    statusWriter = statusWriter,
                    packageName = PKG_SECURITY_CENTER,
                    deviceProtected = true,
                    bypass = { chain.proceed() },
                    block = {
                        // Hot path: lock-free snapshot + reference-identity cache.
                        if (configBinder.snapshotHost(configStore, PKG_SECURITY_CENTER, includeDeviceProtected = true).isEffective) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }
                )
            }
            true
        }.getOrElse { t ->
            module.log(Log.ERROR, TAG, "Hook ${targetClass.name}#$methodName failed: ${t.message}", t)
            false
        }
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
        val unitId = SecurityCenterNetworkAssistantHookPlugin.UNIT_ID
        val payload = JSONObject()
            .put("unitId", unitId)
            .put("ok", ok)
            .put("partial", partial)
            .put("state", state.name)
            .put("ts", System.currentTimeMillis())
            .apply {
                if (cleanError != null) put("error", cleanError)
            }
            .toString()
        statusWriter.writeStatusFile(File(path), payload)
        statusWriter.writeUnitStatus(
            packageName = PKG_SECURITY_CENTER,
            unitId = unitId,
            state = state,
            error = cleanError,
            deviceProtected = true
        )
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
