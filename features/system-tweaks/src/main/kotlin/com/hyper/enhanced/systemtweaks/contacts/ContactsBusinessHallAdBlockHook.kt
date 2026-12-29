/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Adapted from HyperCeiler (https://github.com/ReChronoRain/HyperCeiler)
 *   com.sevtinge.hyperceiler.libhook.rules.contacts.BusinessHallAdBlock
 *   com.sevtinge.hyperceiler.libhook.rules.contacts.DisableNetworkAssistantOfflineInfoManager
 * Copyright (C) 2023-2026 HyperCeiler Contributors
 * Modified for HyperEnhanced integration (2026-12-26):
 *   - Ported to native libxposed 102 API with zero DexKit dependency.
 *   - Strict three-layer gating with zero-side-effect disabling and live toggle checks.
 *   - Added OffLineData$BaseData constructor + isOffline()/getIsOffline() bypass to hide
 *     the red offline notice banner and restore normal package/balance data display.
 *   - Added R8-proof dynamic resolution for HyperOS 4 (MIUIContactsT 18.30.00.60+):
 *     * Layer 2 hooks RecyclerView#setAdapter and fingerprints ContainerAdapter by field types,
 *       resolving getItemCount via RecyclerView$Adapter's unique abstract zero-arg int method.
 *     * Layer 3 hooks Fragment#onCreate to catch obfuscated RecommendDialogFragment by
 *       tag/arguments and invokes DialogFragment's private (boolean, boolean, boolean) dismissInternal.
 *     * Layer 4 hooks all public non-static void 0/ArrayList methods on SimContainerView
 *       (covering obfuscated refresh methods like O0()) with text-matching fallback.
 *   - Added thread-safe caching for field/method lookups and Layer 4 resource IDs.
 *   - Added per-layer health status reporting to hyper_enhanced_hook_status.json.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 */
package com.hyper.enhanced.systemtweaks.contacts

import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.hookkit.HostConfigStore
import com.hyper.enhanced.hookkit.HostStatusWriter
import com.hyper.enhanced.hookkit.SafeHookGuard
import com.hyper.enhanced.systemtweaks.ContactsBusinessHallHookPlugin
import com.hyper.enhanced.systemtweaks.common.SnapshotConfigBinder
import com.hyper.enhanced.systemtweaks.common.SystemTweaksJsonParser

import android.app.Activity
import android.content.DialogInterface
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import org.json.JSONObject
import java.io.File
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.ArrayList
import java.util.concurrent.ConcurrentHashMap

internal data class ContactsBusinessHallConfig(
    val globalEnabled: Boolean = true,
    val masterEnabled: Boolean = true,
    val blockBusinessHallAds: Boolean = true,
    val disableOfflineConfig: Boolean = true
) {
    val isAdBlockEffective: Boolean
        get() = globalEnabled && masterEnabled && blockBusinessHallAds

    val isOfflineBypassEffective: Boolean
        get() = globalEnabled && masterEnabled && disableOfflineConfig

    val isEffective: Boolean
        get() = isAdBlockEffective

    companion object {
        fun fromJsonObject(json: JSONObject): ContactsBusinessHallConfig = ContactsBusinessHallConfig(
            globalEnabled = json.optBoolean("globalEnabled", true),
            masterEnabled = json.optBoolean("contactsMasterEnabled", true),
            blockBusinessHallAds = json.optBoolean("contactsBlockBusinessHallAds", true),
            disableOfflineConfig = json.optBoolean("contactsDisableOfflineConfig", true)
        )

        fun parseFromJson(raw: String?): ContactsBusinessHallConfig {
            val values = SystemTweaksJsonParser.parseBooleans(raw)
            if (values.isEmpty()) return ContactsBusinessHallConfig()
            return ContactsBusinessHallConfig(
                globalEnabled = values["globalEnabled"] ?: true,
                masterEnabled = values["contactsMasterEnabled"] ?: true,
                blockBusinessHallAds = values["contactsBlockBusinessHallAds"] ?: true,
                disableOfflineConfig = values["contactsDisableOfflineConfig"] ?: true
            )
        }
    }
}

internal class ContactsBusinessHallAdBlockHook(
    private val module: XposedModule,
    private val configStore: HostConfigStore = HostConfigStore(),
    private val statusWriter: HostStatusWriter = HostStatusWriter()
) {

    private data class Layer4Resources(
        val adText: String?,
        val tvId: Int,
        val dotId: Int
    )

    private val configBinder = SnapshotConfigBinder(
        defaultValue = ContactsBusinessHallConfig(),
        mapper = ContactsBusinessHallConfig::fromJsonObject
    )
    private val typeListFieldCache = ConcurrentHashMap<Class<*>, Field>()
    private val adapterFingerprintCache = ConcurrentHashMap<Class<*>, Boolean>()
    private val hookedAdapterClasses = ConcurrentHashMap.newKeySet<Class<*>>()
    private val dismissInternalCache = ConcurrentHashMap<Class<*>, Method>()
    private val fragmentTagMethodCache = ConcurrentHashMap<Class<*>, Method>()
    private val fragmentArgsMethodCache = ConcurrentHashMap<Class<*>, Method>()

    @Volatile
    private var layer4Resources: Layer4Resources? = null
    private val layer4Lock = Any()

    private fun currentConfig(): ContactsBusinessHallConfig =
        configBinder.snapshotHost(configStore, PKG_CONTACTS, includeDeviceProtected = true)

    fun onPackageReady(
        param: XposedModuleInterface.PackageReadyParam,
        processName: String = ""
    ) {
        if (!param.isFirstPackage || param.packageName != PKG_CONTACTS) return

        val isPrimaryProcess = processName.isBlank() || processName == PKG_CONTACTS
        if (!isPrimaryProcess) {
            return
        }

        SafeHookGuard.bindUnitStatus(
            unitId = ContactsBusinessHallHookPlugin.UNIT_AD_BLOCK,
            packageName = PKG_CONTACTS,
            statusWriter = statusWriter,
            deviceProtected = true
        )
        SafeHookGuard.bindUnitStatus(
            unitId = ContactsBusinessHallHookPlugin.UNIT_OFFLINE_BYPASS,
            packageName = PKG_CONTACTS,
            statusWriter = statusWriter,
            deviceProtected = true
        )

        val appInfo = param.applicationInfo
        val dataDir = appInfo.deviceProtectedDataDir ?: appInfo.dataDir ?: ""
        val adStatusPath = if (dataDir.isNotBlank()) {
            "$dataDir/files/$STATUS_FILENAME"
        } else {
            DE_STATUS_PATH
        }
        val offlineStatusPath = if (dataDir.isNotBlank()) {
            "$dataDir/files/$OFFLINE_STATUS_FILENAME"
        } else {
            DE_OFFLINE_STATUS_PATH
        }

        val config = configBinder.preloadHost(configStore, PKG_CONTACTS, includeDeviceProtected = true)
        val classLoader = param.classLoader

        if (!config.isAdBlockEffective) {
            module.log(Log.INFO, TAG, "Contacts BusinessHall ad block disabled by config, skipping registration")
            writeStatus(adStatusPath, ok = true)
        } else {
            val missingLayers = ArrayList<String>()
            var hitCount = 0

            if (hookAdGetters(classLoader)) {
                hitCount++
            } else {
                missingLayers.add("Layer1(推荐数据)")
            }

            if (hookProductActivityData(classLoader)) {
                hitCount++
            } else {
                missingLayers.add("Layer1.5(商品活动)")
            }

            if (hookContainerAdapter(classLoader)) {
                hitCount++
            } else {
                missingLayers.add("Layer2(首页容器)")
            }

            if (hookRecommendPopup(classLoader)) {
                hitCount++
            } else {
                missingLayers.add("Layer3(推荐弹窗)")
            }

            if (hookSimTabText(classLoader)) {
                hitCount++
            } else {
                missingLayers.add("Layer4(SIM标签)")
            }

            val totalLayers = 5
            val ok = hitCount > 0
            val partial = hitCount in 1 until totalLayers
            val statusError = when {
                !ok -> "营业厅目标类未命中（全部 5 层失败）"
                partial -> "未命中：${missingLayers.joinToString("、")}"
                else -> null
            }

            module.log(
                if (ok) Log.INFO else Log.ERROR,
                TAG,
                "Contacts BusinessHall ad block installed ($hitCount/$totalLayers layers, missing=$missingLayers)"
            )
            writeStatus(adStatusPath, ok = ok, partial = partial, error = statusError)
        }

        if (!config.isOfflineBypassEffective) {
            module.log(Log.INFO, TAG, "Contacts offline config bypass disabled by config, skipping registration")
            writeStatus(offlineStatusPath, ok = true)
        } else {
            hookOfflineInfoManager(classLoader, offlineStatusPath)
        }
    }

    // ===== Offline Info Bypass =====

    private fun hookOfflineInfoManager(
        classLoader: ClassLoader,
        statusPath: String
    ) {
        var ctorHooked = false
        var isOfflineHooked = false
        var lastError: String? = null

        runCatching {
            val baseDataClass = findClassIfExists(classLoader, CLS_OFFLINE_BASE_DATA)
                ?: findClassIfExists(classLoader, CLS_OFFLINE_BASE_DATA.replace('$', '.'))
            if (baseDataClass == null) {
                lastError = "Missing class $CLS_OFFLINE_BASE_DATA"
                module.log(Log.ERROR, TAG, lastError!!)
                return@runCatching
            }

            val isOfflineField = runCatching {
                baseDataClass.getDeclaredField("isOffline").apply { isAccessible = true }
            }.getOrNull()

            for (ctor in baseDataClass.declaredConstructors) {
                runCatching {
                    val builder = module.hook(ctor)
                    if (module.apiVersion >= 102) {
                        builder.setId("contacts_offline:ctor_${ctor.parameterTypes.size}")
                    }
                    builder.intercept { chain ->
                        val result = chain.proceed()
                        SafeHookGuard.guardCall(
                            unitId = ContactsBusinessHallHookPlugin.UNIT_OFFLINE_BYPASS,
                            tag = TAG,
                            actionName = "contacts_offline:ctor",
                            statusWriter = statusWriter,
                            packageName = PKG_CONTACTS,
                            deviceProtected = true,
                            bypass = { result },
                            block = {
                                if (isOfflineField != null && currentConfig().isOfflineBypassEffective) {
                                    val instance = chain.thisObject
                                    if (instance != null) {
                                        runCatching { isOfflineField.setBoolean(instance, false) }.getOrNull()
                                    }
                                }
                                result
                            }
                        )
                    }
                    ctorHooked = true
                }.onFailure { t ->
                    module.log(Log.WARN, TAG, "Offline bypass ctor hook failed: ${t.message}")
                }
            }

            isOfflineHooked = hookZeroArgBooleanReturnFalse(
                targetClass = baseDataClass,
                methodName = "isOffline",
                hookId = "contacts_offline:isOffline"
            )
            hookZeroArgBooleanReturnFalse(
                targetClass = baseDataClass,
                methodName = "getIsOffline",
                hookId = "contacts_offline:getIsOffline"
            )
        }.onFailure { t ->
            lastError = t.message ?: t.javaClass.simpleName
            module.log(Log.ERROR, TAG, "Offline bypass error: $lastError", t)
        }

        val ok = isOfflineHooked || ctorHooked
        val partial = ok && !isOfflineHooked
        val statusError = when {
            !ok -> lastError ?: "OffLineData\$BaseData 未命中"
            partial -> "isOffline() 未命中（仅构造器生效）"
            else -> null
        }
        module.log(
            if (ok) Log.INFO else Log.ERROR,
            TAG,
            "Contacts offline bypass installed (ctor=$ctorHooked, isOffline=$isOfflineHooked)"
        )
        writeStatus(statusPath, ok = ok, partial = partial, error = statusError)
    }

    private fun hookZeroArgBooleanReturnFalse(
        targetClass: Class<*>,
        methodName: String,
        hookId: String
    ): Boolean {
        val method = targetClass.declaredMethods.firstOrNull { m ->
            m.name == methodName &&
                m.parameterTypes.isEmpty() &&
                (m.returnType == Boolean::class.javaPrimitiveType ||
                    m.returnType == Boolean::class.javaObjectType)
        } ?: return false
        return runCatching {
            val builder = module.hook(method)
            if (module.apiVersion >= 102) {
                builder.setId(hookId)
            }
            builder.intercept { chain ->
                SafeHookGuard.guardCall(
                    unitId = ContactsBusinessHallHookPlugin.UNIT_OFFLINE_BYPASS,
                    tag = TAG,
                    actionName = hookId,
                    statusWriter = statusWriter,
                    packageName = PKG_CONTACTS,
                    deviceProtected = true,
                    bypass = { chain.proceed() },
                    block = {
                        if (currentConfig().isOfflineBypassEffective) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }
                )
            }
            true
        }.getOrElse { t ->
            module.log(Log.WARN, TAG, "Offline bypass hook ${targetClass.name}#$methodName failed: ${t.message}")
            false
        }
    }

    // ===== Layer 1 =====

    private fun hookAdGetters(classLoader: ClassLoader): Boolean {
        return runCatching {
            val dataClass = findClassIfExists(classLoader, CLS_RECOMMEND_DATA)
                ?: findClassIfExists(classLoader, CLS_RECOMMEND_DATA.replace('$', '.'))
            if (dataClass == null) {
                module.log(Log.INFO, TAG, "RecommendResponse.Data not found, skip Layer1")
                return false
            }

            var hooked = 0
            for (getterName in AD_GETTER_METHODS) {
                runCatching {
                    val getter = dataClass.getDeclaredMethod(getterName)
                    val builder = module.hook(getter)
                    if (module.apiVersion >= 102) {
                        builder.setId("contacts_bh:l1_$getterName")
                    }
                    builder.intercept { chain ->
                        SafeHookGuard.guardCall(
                            unitId = ContactsBusinessHallHookPlugin.UNIT_AD_BLOCK,
                            tag = TAG,
                            actionName = "contacts_bh:l1_$getterName",
                            statusWriter = statusWriter,
                            packageName = PKG_CONTACTS,
                            deviceProtected = true,
                            bypass = { chain.proceed() },
                            block = {
                                if (currentConfig().isEffective) {
                                    null
                                } else {
                                    chain.proceed()
                                }
                            }
                        )
                    }
                    hooked++
                }.onFailure { t ->
                    module.log(Log.WARN, TAG, "Layer1 hook getter failed ($getterName): ${t.message}")
                }
            }
            module.log(Log.INFO, TAG, "Layer1: hooked $hooked/${AD_GETTER_METHODS.size} getters")
            hooked > 0
        }.getOrElse { t ->
            module.log(Log.ERROR, TAG, "Layer1 error: ${t.message}", t)
            false
        }
    }

    // ===== Layer 1.5 =====

    private fun hookProductActivityData(classLoader: ClassLoader): Boolean {
        return runCatching {
            val clazz = findClassIfExists(classLoader, CLS_COMMON_PRODUCT)
            if (clazz == null) {
                module.log(Log.INFO, TAG, "CommonProduct not found, skip Layer1.5")
                return false
            }
            val getter = clazz.getDeclaredMethod("getActivityData")
            val builder = module.hook(getter)
            if (module.apiVersion >= 102) {
                builder.setId("contacts_bh:l1_5_getActivityData")
            }
            builder.intercept { chain ->
                SafeHookGuard.guardCall(
                    unitId = ContactsBusinessHallHookPlugin.UNIT_AD_BLOCK,
                    tag = TAG,
                    actionName = "contacts_bh:l1_5_getActivityData",
                    statusWriter = statusWriter,
                    packageName = PKG_CONTACTS,
                    deviceProtected = true,
                    bypass = { chain.proceed() },
                    block = {
                        if (currentConfig().isEffective) {
                            null
                        } else {
                            chain.proceed()
                        }
                    }
                )
            }
            module.log(Log.INFO, TAG, "Layer1.5: hooked CommonProduct.getActivityData")
            true
        }.getOrElse { t ->
            module.log(Log.WARN, TAG, "Layer1.5 error: ${t.message}", t)
            false
        }
    }

    // ===== Layer 2 =====

    private fun hookContainerAdapter(classLoader: ClassLoader): Boolean {
        return runCatching {
            val commonProductClass = findClassIfExists(classLoader, CLS_COMMON_PRODUCT)
            val adapterClazz = findClassIfExists(classLoader, CLS_CONTAINER_ADAPTER)
            if (adapterClazz != null) {
                val installed = installContainerAdapterHooks(adapterClazz, commonProductClass)
                if (installed) {
                    hookedAdapterClasses.add(adapterClazz)
                    return true
                }
            }

            // R8 fallback: hook RecyclerView#setAdapter and fingerprint obfuscated ContainerAdapter
            val rvClass = findClassIfExists(classLoader, CLS_RECYCLER_VIEW)
            val baseAdapterClass = findClassIfExists(classLoader, CLS_RECYCLER_VIEW_ADAPTER)
            if (rvClass == null || baseAdapterClass == null || commonProductClass == null) {
                module.log(Log.INFO, TAG, "RecyclerView or CommonProduct not found, skip Layer2")
                return false
            }
            val contactNoCardClass = findClassIfExists(classLoader, CLS_CONTACT_NO_CARD)
            val packageDataListenerClass = findClassIfExists(classLoader, CLS_PACKAGE_DATA_LISTENER)
            if (contactNoCardClass == null && packageDataListenerClass == null) {
                module.log(Log.INFO, TAG, "No fingerprint marker classes for ContainerAdapter, skip Layer2")
                return false
            }

            val setAdapterMethod = rvClass.getDeclaredMethod("setAdapter", baseAdapterClass)
            val builder = module.hook(setAdapterMethod)
            if (module.apiVersion >= 102) {
                builder.setId("contacts_bh:l2_rv_setAdapter")
            }
            builder.intercept { chain ->
                SafeHookGuard.guardCall(
                    unitId = ContactsBusinessHallHookPlugin.UNIT_AD_BLOCK,
                    tag = TAG,
                    actionName = "contacts_bh:l2_rv_setAdapter",
                    statusWriter = statusWriter,
                    packageName = PKG_CONTACTS,
                    deviceProtected = true,
                    bypass = { chain.proceed() },
                    block = {
                        if (currentConfig().isEffective) {
                            val adapter = chain.getArg(0)
                            if (adapter != null) {
                                val candidateClass = adapter.javaClass
                                val matched = adapterFingerprintCache.getOrPut(candidateClass) {
                                    isBusinessHallContainerAdapter(
                                        adapterClass = candidateClass,
                                        baseAdapterClass = baseAdapterClass,
                                        commonProductClass = commonProductClass,
                                        contactNoCardClass = contactNoCardClass,
                                        packageDataListenerClass = packageDataListenerClass
                                    )
                                }
                                if (matched && hookedAdapterClasses.add(candidateClass)) {
                                    module.log(Log.INFO, TAG, "Layer2: dynamically matched ContainerAdapter=${candidateClass.name}")
                                    val ok = installContainerAdapterHooks(candidateClass, commonProductClass)
                                    if (!ok) {
                                        hookedAdapterClasses.remove(candidateClass)
                                    }
                                }
                            }
                        }
                        chain.proceed()
                    }
                )
            }
            module.log(Log.INFO, TAG, "Layer2: installed RecyclerView#setAdapter guard for obfuscated ContainerAdapter")
            true
        }.getOrElse { t ->
            module.log(Log.ERROR, TAG, "Layer2 error: ${t.message}", t)
            false
        }
    }

    private fun installContainerAdapterHooks(
        adapterClazz: Class<*>,
        commonProductClass: Class<*>?
    ): Boolean {
        // Part A: 阻止充话费(viewType=4)和更多服务(viewType=6)的数据填充
        var blockedCount = 0
        if (commonProductClass != null) {
            for (m in adapterClazz.declaredMethods) {
                val params = m.parameterTypes
                if (m.returnType == Void.TYPE && params.isNotEmpty() && params[0] == commonProductClass) {
                    runCatching {
                        val builder = module.hook(m)
                        if (module.apiVersion >= 102) {
                            builder.setId("contacts_bh:l2a_${adapterClazz.name}_${m.name}_${params.size}")
                        }
                        builder.intercept { chain ->
                            SafeHookGuard.guardCall(
                                unitId = ContactsBusinessHallHookPlugin.UNIT_AD_BLOCK,
                                tag = TAG,
                                actionName = "contacts_bh:l2a_${m.name}",
                                statusWriter = statusWriter,
                                packageName = PKG_CONTACTS,
                                deviceProtected = true,
                                bypass = { chain.proceed() },
                                block = {
                                    if (currentConfig().isEffective) {
                                        null
                                    } else {
                                        chain.proceed()
                                    }
                                }
                            )
                        }
                        blockedCount++
                    }.onFailure { t ->
                        module.log(Log.WARN, TAG, "Layer2A hook failed (${adapterClazz.name}#${m.name}): ${t.message}")
                    }
                }
            }
        }
        module.log(Log.INFO, TAG, "Layer2A (${adapterClazz.name}): blocked $blockedCount data setters")

        // Part B: getItemCount 过滤 viewType（兜底）
        var itemCountHooked = false
        val itemCountMethod = findRecyclerViewAdapterItemCountMethod(adapterClazz)
            ?: findMethodByNames(adapterClazz, "getItemCount", "o", "r")
        if (itemCountMethod != null) {
            runCatching {
                val builder = module.hook(itemCountMethod)
                if (module.apiVersion >= 102) {
                    builder.setId("contacts_bh:l2b_${adapterClazz.name}_${itemCountMethod.name}")
                }
                builder.intercept { chain ->
                    val result = chain.proceed()
                    SafeHookGuard.guardCall(
                        unitId = ContactsBusinessHallHookPlugin.UNIT_AD_BLOCK,
                        tag = TAG,
                        actionName = "contacts_bh:l2b_getItemCount",
                        statusWriter = statusWriter,
                        packageName = PKG_CONTACTS,
                        deviceProtected = true,
                        bypass = { result },
                        block = {
                            if (!currentConfig().isEffective) {
                                return@guardCall result
                            }
                            val target = chain.thisObject ?: return@guardCall result
                            val typeList = findTypeList(target) ?: return@guardCall result
                            if (typeList.isEmpty()) return@guardCall result

                            if (!filterBlockedViewTypes(typeList)) {
                                return@guardCall result
                            }
                            typeList.size
                        }
                    )
                }
                itemCountHooked = true
                module.log(Log.INFO, TAG, "Layer2B (${adapterClazz.name}): hooked ${itemCountMethod.name}")
            }.onFailure { t ->
                module.log(Log.WARN, TAG, "Layer2B error (${adapterClazz.name}): ${t.message}", t)
            }
        } else {
            module.log(Log.WARN, TAG, "Layer2B (${adapterClazz.name}): getItemCount not resolved")
        }

        return blockedCount > 0 || itemCountHooked
    }

    @Suppress("UNCHECKED_CAST")
    private fun findTypeList(adapter: Any): ArrayList<Int>? {
        val adapterClass = adapter.javaClass
        val cached = typeListFieldCache[adapterClass]
        if (cached === MISSING_FIELD) {
            return null
        }
        if (cached != null) {
            val value = runCatching { cached.get(adapter) }.getOrNull()
            return if (value is ArrayList<*> && (value.isEmpty() || value[0] is Int)) {
                value as ArrayList<Int>
            } else {
                null
            }
        }

        var current: Class<*>? = adapterClass
        while (current != null && current != Any::class.java) {
            for (field in current.declaredFields) {
                if (field.type == ArrayList::class.java) {
                    field.isAccessible = true
                    val value = runCatching { field.get(adapter) }.getOrNull()
                    if (value is ArrayList<*> && value.isNotEmpty() && value[0] is Int) {
                        typeListFieldCache[adapterClass] = field
                        return value as ArrayList<Int>
                    }
                }
            }
            current = current.superclass
        }
        typeListFieldCache[adapterClass] = MISSING_FIELD
        return null
    }

    // ===== Layer 3 =====

    private fun hookRecommendPopup(classLoader: ClassLoader): Boolean {
        var dialogHooked = false
        var popupHooked = false

        runCatching {
            val dialogClazz = findClassIfExists(classLoader, CLS_RECOMMEND_DIALOG)
            if (dialogClazz != null) {
                val onCreate = findMethodInHierarchy(dialogClazz, "onCreate", Bundle::class.java)
                if (onCreate != null) {
                    val builder = module.hook(onCreate)
                    if (module.apiVersion >= 102) {
                        builder.setId("contacts_bh:l3_dialog_onCreate")
                    }
                    builder.intercept { chain ->
                        val result = chain.proceed()
                        SafeHookGuard.guardCall(
                            unitId = ContactsBusinessHallHookPlugin.UNIT_AD_BLOCK,
                            tag = TAG,
                            actionName = "contacts_bh:l3_dialog_onCreate",
                            statusWriter = statusWriter,
                            packageName = PKG_CONTACTS,
                            deviceProtected = true,
                            bypass = { result },
                            block = {
                                val target = chain.thisObject
                                if (target != null && dialogClazz.isInstance(target) && currentConfig().isEffective) {
                                    dismissDialog(target)
                                }
                                result
                            }
                        )
                    }
                    dialogHooked = true
                    module.log(Log.INFO, TAG, "Layer3: hooked RecommendDialogFragment via ${onCreate.declaringClass.name}#onCreate")
                }
            } else {
                // R8 fallback: hook Fragment#onCreate and match RecommendDialogFragment by DialogFragment + tag/args
                val fragmentClazz = findClassIfExists(classLoader, CLS_FRAGMENT)
                if (fragmentClazz != null) {
                    val onCreate = fragmentClazz.getDeclaredMethod("onCreate", Bundle::class.java)
                    val builder = module.hook(onCreate)
                    if (module.apiVersion >= 102) {
                        builder.setId("contacts_bh:l3_fragment_onCreate")
                    }
                    builder.intercept { chain ->
                        val result = chain.proceed()
                        SafeHookGuard.guardCall(
                            unitId = ContactsBusinessHallHookPlugin.UNIT_AD_BLOCK,
                            tag = TAG,
                            actionName = "contacts_bh:l3_fragment_onCreate",
                            statusWriter = statusWriter,
                            packageName = PKG_CONTACTS,
                            deviceProtected = true,
                            bypass = { result },
                            block = {
                                val target = chain.thisObject
                                if (target is DialogInterface.OnDismissListener && currentConfig().isEffective) {
                                    if (isBusinessHallRecommendDialog(target)) {
                                        module.log(Log.INFO, TAG, "Layer3: dismissing matched RecommendDialog (${target.javaClass.name})")
                                        dismissDialog(target)
                                    }
                                }
                                result
                            }
                        )
                    }
                    dialogHooked = true
                    module.log(Log.INFO, TAG, "Layer3: installed Fragment#onCreate guard for obfuscated RecommendDialogFragment")
                }
            }
        }.onFailure { t ->
            module.log(Log.WARN, TAG, "Layer3 dialog error: ${t.message}", t)
        }

        runCatching {
            val popupClazz = findClassIfExists(classLoader, CLS_RECOMMEND_POPUP)
            if (popupClazz != null) {
                val onCreate = findMethodInHierarchy(popupClazz, "onCreate", Bundle::class.java)
                if (onCreate != null) {
                    val builder = module.hook(onCreate)
                    if (module.apiVersion >= 102) {
                        builder.setId("contacts_bh:l3_popup_onCreate")
                    }
                    builder.intercept { chain ->
                        val result = chain.proceed()
                        SafeHookGuard.guardCall(
                            unitId = ContactsBusinessHallHookPlugin.UNIT_AD_BLOCK,
                            tag = TAG,
                            actionName = "contacts_bh:l3_popup_onCreate",
                            statusWriter = statusWriter,
                            packageName = PKG_CONTACTS,
                            deviceProtected = true,
                            bypass = { result },
                            block = {
                                val target = chain.thisObject
                                if (target != null && popupClazz.isInstance(target) && currentConfig().isEffective) {
                                    if (target is Activity) {
                                        runCatching { target.finish() }.getOrNull()
                                    } else {
                                        invokeNoArgMethodInHierarchy(target, "finish")
                                    }
                                }
                                result
                            }
                        )
                    }
                    popupHooked = true
                    module.log(Log.INFO, TAG, "Layer3: hooked RecommendPopupActivity via ${onCreate.declaringClass.name}#onCreate")
                }
            }
        }.onFailure { t ->
            module.log(Log.WARN, TAG, "Layer3 popup error: ${t.message}", t)
        }

        return dialogHooked || popupHooked
    }

    private fun isBusinessHallRecommendDialog(target: Any): Boolean {
        if (target !is DialogInterface.OnDismissListener) return false
        val tag = invokeZeroArgObjectMethod(target, "getTag", fragmentTagMethodCache) as? String
        if (tag == RECOMMEND_DIALOG_TAG) return true
        val args = invokeZeroArgObjectMethod(target, "getArguments", fragmentArgsMethodCache) as? Bundle
        return args != null && args.containsKey("pictureURL") && args.containsKey("redirectURL")
    }

    private fun dismissDialog(fragment: Any) {
        val targetClass = fragment.javaClass
        val dismissInternal = dismissInternalCache[targetClass]
            ?: findDismissInternalMethod(targetClass)?.also {
                it.isAccessible = true
                dismissInternalCache[targetClass] = it
            }
        if (dismissInternal != null) {
            val invoked = runCatching {
                dismissInternal.invoke(fragment, true, false, false)
                true
            }.getOrDefault(false)
            if (invoked) return
        }
        for (name in DISMISS_FALLBACK_NAMES) {
            if (invokeNoArgMethodInHierarchy(fragment, name)) {
                return
            }
        }
    }

    // ===== Layer 4 =====

    private fun hookSimTabText(classLoader: ClassLoader): Boolean {
        return runCatching {
            val clazz = findClassIfExists(classLoader, CLS_SIM_CONTAINER)
            if (clazz == null) {
                module.log(Log.INFO, TAG, "SimContainerView not found, skip Layer4")
                return false
            }

            var hookedCount = 0
            for (method in clazz.declaredMethods) {
                val mods = method.modifiers
                if (!Modifier.isPublic(mods) || Modifier.isStatic(mods)) continue
                if (method.returnType != Void.TYPE) continue
                val params = method.parameterTypes
                val matchedSignature = params.isEmpty() ||
                    (params.size == 1 && params[0] == ArrayList::class.java)
                if (!matchedSignature) continue

                runCatching {
                    val builder = module.hook(method)
                    if (module.apiVersion >= 102) {
                        builder.setId("contacts_bh:l4_${method.name}_${params.size}")
                    }
                    builder.intercept { chain ->
                        val result = chain.proceed()
                        SafeHookGuard.guardCall(
                            unitId = ContactsBusinessHallHookPlugin.UNIT_AD_BLOCK,
                            tag = TAG,
                            actionName = "contacts_bh:l4_${method.name}",
                            statusWriter = statusWriter,
                            packageName = PKG_CONTACTS,
                            deviceProtected = true,
                            bypass = { result },
                            block = {
                                if (currentConfig().isEffective) {
                                    chain.thisObject?.let { fixSimTabTexts(it) }
                                }
                                result
                            }
                        )
                    }
                    hookedCount++
                }.onFailure { t ->
                    module.log(Log.WARN, TAG, "Layer4 hook failed (${method.name}): ${t.message}")
                }
            }
            module.log(Log.INFO, TAG, "Layer4: hooked $hookedCount methods on SimContainerView")
            hookedCount > 0
        }.getOrElse { t ->
            module.log(Log.ERROR, TAG, "Layer4 error: ${t.message}", t)
            false
        }
    }

    private fun fixSimTabTexts(viewObj: Any) {
        if (viewObj !is ViewGroup) return
        val resources = resolveLayer4Resources(viewObj)
        val adText = resources.adText
        if (adText.isNullOrEmpty()) return
        val fixedById = if (resources.tvId != 0) {
            scanAndFixTabsById(viewObj, adText, resources.tvId, resources.dotId, depth = 0)
        } else {
            false
        }
        if (!fixedById) {
            scanAndFixTabsByText(viewObj, adText, resources.dotId, depth = 0)
        }
    }

    private fun resolveLayer4Resources(view: View): Layer4Resources {
        layer4Resources?.let { return it }
        synchronized(layer4Lock) {
            layer4Resources?.let { return it }
            val ctx = view.context
            val pkg = ctx.packageName
            val res = ctx.resources
            val adStrId = res.getIdentifier("bh_receive_zero_card", "string", pkg)
            val adText = if (adStrId != 0) runCatching { ctx.getString(adStrId) }.getOrNull() else null
            val tvId = res.getIdentifier("textview1", "id", pkg)
            val dotId = res.getIdentifier("iv_red_dot", "id", pkg)
            return Layer4Resources(adText, tvId, dotId).also { layer4Resources = it }
        }
    }

    private fun scanAndFixTabsById(
        root: ViewGroup,
        adText: String,
        tvId: Int,
        dotId: Int,
        depth: Int
    ): Boolean {
        if (depth > MAX_VIEW_DEPTH) return false
        val count = root.childCount
        var matchCount = 0
        for (i in 0 until count) {
            if (root.getChildAt(i).findViewById<View>(tvId) != null) {
                matchCount++
            }
        }

        if (count > 1 && matchCount == count) {
            var fixed = false
            for (i in 0 until count) {
                val child = root.getChildAt(i)
                val tv = child.findViewById<View>(tvId)
                if (tv is TextView) {
                    val text = tv.text
                    if (text != null && text.toString() == adText) {
                        tv.text = "SIM ${i + 1}"
                        if (dotId != 0) {
                            child.findViewById<View>(dotId)?.visibility = View.GONE
                        }
                        fixed = true
                    }
                }
            }
            return fixed
        }

        var fixed = false
        for (i in 0 until count) {
            val child = root.getChildAt(i)
            if (child is ViewGroup) {
                if (scanAndFixTabsById(child, adText, tvId, dotId, depth + 1)) {
                    fixed = true
                }
            }
        }
        return fixed
    }

    private fun scanAndFixTabsByText(root: ViewGroup, adText: String, dotId: Int, depth: Int) {
        if (depth > MAX_VIEW_DEPTH) return
        val count = root.childCount
        var tabsWithText = 0
        for (i in 0 until count) {
            if (containsTextView(root.getChildAt(i), depth = 0)) {
                tabsWithText++
            }
        }

        if (count > 1 && tabsWithText == count) {
            for (i in 0 until count) {
                val tab = root.getChildAt(i)
                if (replaceAdTextInSubtree(tab, adText, "SIM ${i + 1}", depth = 0) && dotId != 0) {
                    tab.findViewById<View>(dotId)?.visibility = View.GONE
                }
            }
            return
        }

        for (i in 0 until count) {
            val child = root.getChildAt(i)
            if (child is ViewGroup) {
                scanAndFixTabsByText(child, adText, dotId, depth + 1)
            }
        }
    }

    private fun containsTextView(view: View, depth: Int): Boolean {
        if (depth > MAX_VIEW_DEPTH) return false
        if (view is TextView) return true
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                if (containsTextView(view.getChildAt(i), depth + 1)) return true
            }
        }
        return false
    }

    private fun replaceAdTextInSubtree(
        view: View,
        adText: String,
        replacement: String,
        depth: Int
    ): Boolean {
        if (depth > MAX_VIEW_DEPTH) return false
        var replaced = false
        if (view is TextView) {
            val text = view.text
            if (text != null && text.toString() == adText) {
                view.text = replacement
                replaced = true
            }
        } else if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                if (replaceAdTextInSubtree(view.getChildAt(i), adText, replacement, depth + 1)) {
                    replaced = true
                }
            }
        }
        return replaced
    }

    // ===== Config & Health Helpers =====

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
        val unitId = if (path.endsWith(OFFLINE_STATUS_FILENAME)) {
            ContactsBusinessHallHookPlugin.UNIT_OFFLINE_BYPASS
        } else {
            ContactsBusinessHallHookPlugin.UNIT_AD_BLOCK
        }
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
            packageName = PKG_CONTACTS,
            unitId = unitId,
            state = state,
            error = cleanError,
            deviceProtected = true
        )
    }

    private class MissingFieldSentinel {
        @Suppress("unused")
        @JvmField
        var unused: Any? = null
    }

    companion object {
        private const val TAG = "HyperEnhancedContacts"
        private const val MAX_VIEW_DEPTH = 16
        private val MISSING_FIELD: Field = MissingFieldSentinel::class.java.getDeclaredField("unused")

        const val PKG_CONTACTS = "com.android.contacts"
        const val CONFIG_FILENAME = "hyper_enhanced_hook_config.json"
        const val STATUS_FILENAME = "hyper_enhanced_hook_status.json"
        const val OFFLINE_STATUS_FILENAME = "hyper_enhanced_contacts_offline_status.json"
        const val DE_CONFIG_PATH = "/data/user_de/0/com.android.contacts/files/$CONFIG_FILENAME"
        const val CE_CONFIG_PATH = "/data/data/com.android.contacts/files/$CONFIG_FILENAME"
        const val DE_STATUS_PATH = "/data/user_de/0/com.android.contacts/files/$STATUS_FILENAME"
        const val DE_OFFLINE_STATUS_PATH = "/data/user_de/0/com.android.contacts/files/$OFFLINE_STATUS_FILENAME"

        private const val CLS_OFFLINE_BASE_DATA = "com.mobile.businesshall.bean.OffLineData\$BaseData"
        private const val CLS_RECOMMEND_DATA = "com.mobile.businesshall.bean.RecommendResponse\$Data"
        private const val CLS_CONTACT_NO_CARD =
            "com.mobile.businesshall.bean.RecommendResponse\$Data\$ContactNoCard"
        private const val CLS_COMMON_PRODUCT = "com.mobile.businesshall.bean.CommonProduct"
        private const val CLS_PACKAGE_DATA_LISTENER =
            "com.mobile.businesshall.widget.PackageDataView\$b"
        private const val CLS_CONTAINER_ADAPTER =
            "com.mobile.businesshall.ui.main.home.homeDecompose.ContainerAdapter"
        private const val CLS_RECYCLER_VIEW = "androidx.recyclerview.widget.RecyclerView"
        private const val CLS_RECYCLER_VIEW_ADAPTER =
            "androidx.recyclerview.widget.RecyclerView\$Adapter"
        private const val CLS_FRAGMENT = "androidx.fragment.app.Fragment"
        private const val CLS_RECOMMEND_DIALOG =
            "com.mobile.businesshall.ui.main.home.RecommendDialogFragment"
        private const val CLS_RECOMMEND_POPUP =
            "com.mobile.businesshall.ui.common.RecommendPopupActivity"
        private const val CLS_SIM_CONTAINER = "com.mobile.businesshall.widget.SimContainerView"

        private const val RECOMMEND_DIALOG_TAG = "RecommendDialog"

        // viewType 常量（ContainerAdapter 内部映射）：
        // 0=套餐用量(保留) 1=无SIM提示(保留) 2=SIM推荐(广告) 3=有卡推荐Banner(广告)
        // 4=充话费(屏蔽) 5=流量(保留) 6=更多服务(屏蔽) 7=无卡推荐(广告) 8=底部按钮(保留)
        // 9=网络失败(保留) 10=头部提示(保留)
        private val BLOCKED_VIEW_TYPES = intArrayOf(2, 3, 4, 6, 7)

        private val AD_GETTER_METHODS = arrayOf(
            "getPopUpWindowRec",
            "getContactRec",
            "getContactDualCard",
            "getContactNoCard",
            "getContactOneCard",
            "getPayResultRec",
            "getContactIndexTrafficQuery",
            "getContactIndexVirtualCard"
        )

        private val DISMISS_FALLBACK_NAMES = arrayOf(
            "dismissAllowingStateLoss", "dismiss", "W1", "V1", "I1"
        )

        internal fun isBlockedType(type: Int): Boolean {
            for (blocked in BLOCKED_VIEW_TYPES) {
                if (type == blocked) return true
            }
            return false
        }

        internal fun filterBlockedViewTypes(typeList: MutableList<Int>): Boolean {
            var removed = false
            for (i in typeList.size - 1 downTo 0) {
                if (isBlockedType(typeList[i])) {
                    typeList.removeAt(i)
                    removed = true
                }
            }
            return removed
        }

        internal fun isBusinessHallContainerAdapter(
            adapterClass: Class<*>,
            baseAdapterClass: Class<*>,
            commonProductClass: Class<*>,
            contactNoCardClass: Class<*>?,
            packageDataListenerClass: Class<*>?
        ): Boolean {
            var hasCommonProduct = false
            var hasSecondMarker = false
            var current: Class<*>? = adapterClass
            while (current != null && current != baseAdapterClass && current != Any::class.java) {
                for (field in current.declaredFields) {
                    val fType = field.type
                    if (fType == commonProductClass) {
                        hasCommonProduct = true
                    } else if ((contactNoCardClass != null && fType == contactNoCardClass) ||
                        (packageDataListenerClass != null && fType == packageDataListenerClass)
                    ) {
                        hasSecondMarker = true
                    }
                    if (hasCommonProduct && hasSecondMarker) return true
                }
                current = current.superclass
            }
            return false
        }

        internal fun findAbstractZeroArgIntMethod(baseClass: Class<*>): Method? {
            val matches = baseClass.declaredMethods.filter { m ->
                Modifier.isAbstract(m.modifiers) &&
                    m.parameterCount == 0 &&
                    m.returnType == Int::class.javaPrimitiveType
            }
            return matches.singleOrNull()
        }

        internal fun findRecyclerViewAdapterItemCountMethod(adapterClazz: Class<*>): Method? {
            var current: Class<*>? = adapterClazz.superclass
            while (current != null && current != Any::class.java) {
                if (current.name == CLS_RECYCLER_VIEW_ADAPTER ||
                    current.name.endsWith("RecyclerView\$Adapter")
                ) {
                    val abstractMethod = findAbstractZeroArgIntMethod(current) ?: break
                    return findMethodInHierarchy(adapterClazz, abstractMethod.name)
                }
                current = current.superclass
            }
            return null
        }

        internal fun findDismissInternalMethod(startClass: Class<*>): Method? {
            var current: Class<*>? = startClass
            while (current != null && current != Any::class.java) {
                for (m in current.declaredMethods) {
                    if (!Modifier.isPrivate(m.modifiers)) continue
                    if (m.returnType != Void.TYPE) continue
                    val params = m.parameterTypes
                    if (params.size == 3 &&
                        params[0] == Boolean::class.javaPrimitiveType &&
                        params[1] == Boolean::class.javaPrimitiveType &&
                        params[2] == Boolean::class.javaPrimitiveType
                    ) {
                        return m
                    }
                }
                current = current.superclass
            }
            return null
        }

        private fun findClassIfExists(classLoader: ClassLoader, name: String): Class<*>? {
            return runCatching { classLoader.loadClass(name) }.getOrNull()
        }

        private fun findMethodByNames(clazz: Class<*>, vararg names: String): Method? {
            for (name in names) {
                val found = runCatching { clazz.getDeclaredMethod(name) }.getOrNull()
                if (found != null) return found
            }
            return null
        }

        private fun findMethodInHierarchy(
            startClass: Class<*>,
            name: String,
            vararg parameterTypes: Class<*>
        ): Method? {
            var current: Class<*>? = startClass
            while (current != null && current != Any::class.java) {
                val found = runCatching {
                    current.getDeclaredMethod(name, *parameterTypes)
                }.getOrNull()
                if (found != null) return found
                current = current.superclass
            }
            return null
        }

        private fun invokeZeroArgObjectMethod(
            target: Any,
            methodName: String,
            cache: ConcurrentHashMap<Class<*>, Method>
        ): Any? {
            val clazz = target.javaClass
            val method = cache[clazz]
                ?: findMethodInHierarchy(clazz, methodName)?.also {
                    it.isAccessible = true
                    cache[clazz] = it
                }
                ?: return null
            return runCatching {
                method.invoke(target)
            }.getOrNull()
        }

        private fun invokeNoArgMethodInHierarchy(target: Any, methodName: String): Boolean {
            val method = findMethodInHierarchy(target.javaClass, methodName) ?: return false
            return runCatching {
                method.isAccessible = true
                method.invoke(target)
                true
            }.getOrDefault(false)
        }
    }
}
