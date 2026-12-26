/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Adapted from HyperCeiler (https://github.com/ReChronoRain/HyperCeiler)
 *   com.sevtinge.hyperceiler.libhook.rules.contacts.BusinessHallAdBlock
 * Copyright (C) 2023-2026 HyperCeiler Contributors
 * Modified for HyperEnhanced integration (2026-12-26):
 *   - Ported to native libxposed 102 API with zero DexKit dependency.
 *   - Strict three-layer gating with zero-side-effect disabling and live toggle checks.
 *   - Added hierarchy lookup and instance guards for Layer 3 popup/dialog onCreate hooks.
 *   - Added thread-safe caching for Layer 2 typeList field and Layer 4 resource IDs.
 *   - Added per-layer health status reporting to hyper_enhanced_hook_status.json.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 */
package com.hyper.enhanced.hook

import android.app.Activity
import android.os.Bundle
import android.os.Process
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
    val blockBusinessHallAds: Boolean = true
) {
    val isEffective: Boolean
        get() = globalEnabled && masterEnabled && blockBusinessHallAds

    companion object {
        private val BOOL_FIELD_REGEX = Regex(""""([^"]+)"\s*:\s*(true|false)""")

        fun parseFromJson(raw: String?): ContactsBusinessHallConfig {
            if (raw.isNullOrBlank()) return ContactsBusinessHallConfig()
            val trimmed = raw.trim()
            if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return ContactsBusinessHallConfig()
            val values = HashMap<String, Boolean>()
            for (match in BOOL_FIELD_REGEX.findAll(trimmed)) {
                values[match.groupValues[1]] = match.groupValues[2].toBooleanStrict()
            }
            return ContactsBusinessHallConfig(
                globalEnabled = values["globalEnabled"] ?: true,
                masterEnabled = values["contactsMasterEnabled"] ?: true,
                blockBusinessHallAds = values["contactsBlockBusinessHallAds"] ?: true
            )
        }
    }
}

internal class ContactsBusinessHallAdBlockHook(private val module: XposedModule) {

    private data class CachedConfig(
        val path: String,
        val exists: Boolean,
        val mtime: Long,
        val length: Long,
        val config: ContactsBusinessHallConfig
    )

    private data class Layer4Resources(
        val adText: String?,
        val tvId: Int,
        val dotId: Int
    )

    private val configCache = ConcurrentHashMap<String, CachedConfig>()
    private val typeListFieldCache = ConcurrentHashMap<Class<*>, Field>()

    @Volatile
    private var layer4Resources: Layer4Resources? = null
    private val layer4Lock = Any()

    fun onPackageReady(
        param: XposedModuleInterface.PackageReadyParam,
        processName: String = ""
    ) {
        if (!param.isFirstPackage || param.packageName != PKG_CONTACTS) return

        val isPrimaryProcess = processName.isBlank() || processName == PKG_CONTACTS
        if (!isPrimaryProcess) {
            return
        }

        val appInfo = param.applicationInfo
        val dataDir = appInfo.deviceProtectedDataDir ?: appInfo.dataDir ?: ""
        val statusPath = if (dataDir.isNotBlank()) {
            "$dataDir/files/$STATUS_FILENAME"
        } else {
            DE_STATUS_PATH
        }

        val config = loadConfig(dataDir)
        if (!config.isEffective) {
            module.log(Log.INFO, TAG, "Contacts BusinessHall ad block disabled by config, skipping registration")
            writeStatus(statusPath, ok = true)
            return
        }

        val classLoader = param.classLoader
        val missingLayers = ArrayList<String>()
        var hitCount = 0

        if (hookAdGetters(classLoader, dataDir)) {
            hitCount++
        } else {
            missingLayers.add("Layer1(推荐数据)")
        }

        if (hookProductActivityData(classLoader, dataDir)) {
            hitCount++
        } else {
            missingLayers.add("Layer1.5(商品活动)")
        }

        if (hookContainerAdapter(classLoader, dataDir)) {
            hitCount++
        } else {
            missingLayers.add("Layer2(首页容器)")
        }

        if (hookRecommendPopup(classLoader, dataDir)) {
            hitCount++
        } else {
            missingLayers.add("Layer3(推荐弹窗)")
        }

        if (hookSimTabText(classLoader, dataDir)) {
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
        writeStatus(statusPath, ok = ok, partial = partial, error = statusError)
    }

    // ===== Layer 1 =====

    private fun hookAdGetters(classLoader: ClassLoader, dataDir: String): Boolean {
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
                        if (loadConfig(dataDir).isEffective) {
                            null
                        } else {
                            chain.proceed()
                        }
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

    private fun hookProductActivityData(classLoader: ClassLoader, dataDir: String): Boolean {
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
                if (loadConfig(dataDir).isEffective) {
                    null
                } else {
                    chain.proceed()
                }
            }
            module.log(Log.INFO, TAG, "Layer1.5: hooked CommonProduct.getActivityData")
            true
        }.getOrElse { t ->
            module.log(Log.WARN, TAG, "Layer1.5 error: ${t.message}", t)
            false
        }
    }

    // ===== Layer 2 =====

    private fun hookContainerAdapter(classLoader: ClassLoader, dataDir: String): Boolean {
        return runCatching {
            val adapterClazz = findClassIfExists(classLoader, CLS_CONTAINER_ADAPTER)
            if (adapterClazz == null) {
                module.log(Log.INFO, TAG, "ContainerAdapter not found, skip Layer2")
                return false
            }
            val commonProductClass = findClassIfExists(classLoader, CLS_COMMON_PRODUCT)

            // Part A: 阻止充话费(viewType=4)和更多服务(viewType=6)的数据填充
            var blockedCount = 0
            if (commonProductClass != null) {
                for (m in adapterClazz.declaredMethods) {
                    val params = m.parameterTypes
                    if (m.returnType == Void.TYPE && params.isNotEmpty() && params[0] == commonProductClass) {
                        runCatching {
                            val builder = module.hook(m)
                            if (module.apiVersion >= 102) {
                                builder.setId("contacts_bh:l2a_${m.name}_${params.size}")
                            }
                            builder.intercept { chain ->
                                if (loadConfig(dataDir).isEffective) {
                                    null
                                } else {
                                    chain.proceed()
                                }
                            }
                            blockedCount++
                        }.onFailure { t ->
                            module.log(Log.WARN, TAG, "Layer2A hook failed (${m.name}): ${t.message}")
                        }
                    }
                }
            }
            module.log(Log.INFO, TAG, "Layer2A: blocked $blockedCount data setters")

            // Part B: getItemCount 过滤 viewType（兜底）
            var itemCountHooked = false
            val itemCountMethod = findMethodByNames(adapterClazz, "getItemCount", "r")
                ?: findFirstPublicIntMethod(adapterClazz)
            if (itemCountMethod != null) {
                runCatching {
                    val builder = module.hook(itemCountMethod)
                    if (module.apiVersion >= 102) {
                        builder.setId("contacts_bh:l2b_${itemCountMethod.name}")
                    }
                    builder.intercept { chain ->
                        val result = chain.proceed()
                        if (!loadConfig(dataDir).isEffective) {
                            return@intercept result
                        }
                        val target = chain.thisObject ?: return@intercept result
                        val typeList = findTypeList(target) ?: return@intercept result
                        if (typeList.isEmpty()) return@intercept result

                        var needsFilter = false
                        for (type in typeList) {
                            if (isBlockedType(type)) {
                                needsFilter = true
                                break
                            }
                        }
                        if (!needsFilter) return@intercept result

                        typeList.removeIf { isBlockedType(it) }
                        typeList.size
                    }
                    itemCountHooked = true
                    module.log(Log.INFO, TAG, "Layer2B: hooked ${itemCountMethod.name}")
                }.onFailure { t ->
                    module.log(Log.WARN, TAG, "Layer2B error: ${t.message}", t)
                }
            }

            blockedCount > 0 || itemCountHooked
        }.getOrElse { t ->
            module.log(Log.ERROR, TAG, "Layer2 error: ${t.message}", t)
            false
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun findTypeList(adapter: Any): ArrayList<Int>? {
        val adapterClass = adapter.javaClass
        typeListFieldCache[adapterClass]?.let { cached ->
            val value = runCatching { cached.get(adapter) }.getOrNull()
            if (value is ArrayList<*>) {
                if (value.isEmpty() || value[0] is Int) {
                    return value as ArrayList<Int>
                }
            }
        }

        for (name in arrayOf("r", "f19765r")) {
            val field = findFieldInHierarchy(adapterClass, name) ?: continue
            val value = runCatching { field.get(adapter) }.getOrNull()
            if (value is ArrayList<*> && value.isNotEmpty() && value[0] is Int) {
                typeListFieldCache[adapterClass] = field
                return value as ArrayList<Int>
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
        return null
    }

    // ===== Layer 3 =====

    private fun hookRecommendPopup(classLoader: ClassLoader, dataDir: String): Boolean {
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
                        val target = chain.thisObject
                        if (target != null && dialogClazz.isInstance(target) && loadConfig(dataDir).isEffective) {
                            dismissDialog(target)
                        }
                        result
                    }
                    dialogHooked = true
                    module.log(Log.INFO, TAG, "Layer3: hooked RecommendDialogFragment via ${onCreate.declaringClass.name}#onCreate")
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
                        val target = chain.thisObject
                        if (target != null && popupClazz.isInstance(target) && loadConfig(dataDir).isEffective) {
                            if (target is Activity) {
                                runCatching { target.finish() }
                            } else {
                                invokeNoArgMethodInHierarchy(target, "finish")
                            }
                        }
                        result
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

    private fun dismissDialog(fragment: Any) {
        for (name in arrayOf("dismiss", "I1", "dismissAllowingStateLoss")) {
            if (invokeNoArgMethodInHierarchy(fragment, name)) {
                return
            }
        }
    }

    // ===== Layer 4 =====

    private fun hookSimTabText(classLoader: ClassLoader, dataDir: String): Boolean {
        return runCatching {
            val clazz = findClassIfExists(classLoader, CLS_SIM_CONTAINER)
            if (clazz == null) {
                module.log(Log.INFO, TAG, "SimContainerView not found, skip Layer4")
                return false
            }

            var hookedCount = 0
            for (name in SIM_TAB_METHOD_NAMES) {
                runCatching {
                    val method = clazz.getDeclaredMethod(name)
                    val builder = module.hook(method)
                    if (module.apiVersion >= 102) {
                        builder.setId("contacts_bh:l4_${name}_0")
                    }
                    builder.intercept { chain ->
                        val result = chain.proceed()
                        if (loadConfig(dataDir).isEffective) {
                            chain.thisObject?.let { fixSimTabTexts(it) }
                        }
                        result
                    }
                    hookedCount++
                }
                runCatching {
                    val method = clazz.getDeclaredMethod(name, ArrayList::class.java)
                    val builder = module.hook(method)
                    if (module.apiVersion >= 102) {
                        builder.setId("contacts_bh:l4_${name}_list")
                    }
                    builder.intercept { chain ->
                        val result = chain.proceed()
                        if (loadConfig(dataDir).isEffective) {
                            chain.thisObject?.let { fixSimTabTexts(it) }
                        }
                        result
                    }
                    hookedCount++
                }
            }
            module.log(Log.INFO, TAG, "Layer4: hooked $hookedCount methods")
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
        if (adText.isNullOrEmpty() || resources.tvId == 0) return
        scanAndFixTabs(viewObj, adText, resources.tvId, resources.dotId)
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

    private fun scanAndFixTabs(root: ViewGroup, adText: String, tvId: Int, dotId: Int) {
        val count = root.childCount
        var matchCount = 0
        for (i in 0 until count) {
            if (root.getChildAt(i).findViewById<View>(tvId) != null) {
                matchCount++
            }
        }

        if (count > 1 && matchCount == count) {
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
                    }
                }
            }
            return
        }

        for (i in 0 until count) {
            val child = root.getChildAt(i)
            if (child is ViewGroup) {
                scanAndFixTabs(child, adText, tvId, dotId)
            }
        }
    }

    // ===== Config & Health Helpers =====

    private fun loadConfig(dataDir: String): ContactsBusinessHallConfig {
        val candidates = buildList {
            if (dataDir.isNotBlank()) add("$dataDir/files/$CONFIG_FILENAME")
            add(DE_CONFIG_PATH)
            add(CE_CONFIG_PATH)
        }.distinct()
        val existingFile = candidates.map { File(it) }.firstOrNull { it.exists() && it.canRead() }
            ?: return ContactsBusinessHallConfig()
        val path = existingFile.absolutePath
        val mtime = existingFile.lastModified()
        val length = existingFile.length()
        val cached = configCache[PKG_CONTACTS]
        if (cached != null &&
            cached.path == path &&
            cached.exists &&
            cached.mtime == mtime &&
            cached.length == length
        ) {
            return cached.config
        }
        val parsed = runCatching {
            ContactsBusinessHallConfig.parseFromJson(existingFile.readText(Charsets.UTF_8))
        }.getOrDefault(ContactsBusinessHallConfig())
        configCache[PKG_CONTACTS] = CachedConfig(path, true, mtime, length, parsed)
        return parsed
    }

    private fun writeStatus(
        path: String,
        ok: Boolean,
        partial: Boolean = false,
        error: String? = null
    ) {
        runCatching {
            val file = File(path)
            val parent = file.parentFile
            parent?.mkdirs()
            val payload = JSONObject()
                .put("ok", ok)
                .put("partial", partial)
                .put("ts", System.currentTimeMillis())
                .apply {
                    if (!error.isNullOrBlank()) {
                        put("error", error)
                    }
                }
                .toString()
            val tmp = File(parent, "${file.name}.${Process.myPid()}.tmp")
            tmp.writeText(payload, Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(payload, Charsets.UTF_8)
                runCatching { tmp.delete() }
            }
        }
    }

    companion object {
        private const val TAG = "HyperEnhancedContacts"

        const val PKG_CONTACTS = "com.android.contacts"
        const val CONFIG_FILENAME = "hyper_enhanced_hook_config.json"
        const val STATUS_FILENAME = "hyper_enhanced_hook_status.json"
        const val DE_CONFIG_PATH = "/data/user_de/0/com.android.contacts/files/$CONFIG_FILENAME"
        const val CE_CONFIG_PATH = "/data/data/com.android.contacts/files/$CONFIG_FILENAME"
        const val DE_STATUS_PATH = "/data/user_de/0/com.android.contacts/files/$STATUS_FILENAME"

        private const val CLS_RECOMMEND_DATA = "com.mobile.businesshall.bean.RecommendResponse\$Data"
        private const val CLS_COMMON_PRODUCT = "com.mobile.businesshall.bean.CommonProduct"
        private const val CLS_CONTAINER_ADAPTER =
            "com.mobile.businesshall.ui.main.home.homeDecompose.ContainerAdapter"
        private const val CLS_RECOMMEND_DIALOG =
            "com.mobile.businesshall.ui.main.home.RecommendDialogFragment"
        private const val CLS_RECOMMEND_POPUP =
            "com.mobile.businesshall.ui.common.RecommendPopupActivity"
        private const val CLS_SIM_CONTAINER = "com.mobile.businesshall.widget.SimContainerView"

        // viewType 常量（ContainerAdapter 内部映射）：
        // 0=套餐用量(保留) 1=无SIM提示(保留) 2=SIM推荐(广告) 3=有卡推荐Banner(广告)
        // 4=充话费(屏蔽) 5=流量(保留) 6=更多服务(屏蔽) 7=无卡推荐(广告) 8=底部按钮(保留)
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

        private val SIM_TAB_METHOD_NAMES = arrayOf(
            "setItems", "setSimInfoList", "d", "f", "a", "b", "c"
        )

        private fun isBlockedType(type: Int): Boolean {
            for (blocked in BLOCKED_VIEW_TYPES) {
                if (type == blocked) return true
            }
            return false
        }

        private fun findClassIfExists(classLoader: ClassLoader, name: String): Class<*>? {
            return runCatching { classLoader.loadClass(name) }.getOrNull()
        }

        private fun findMethodByNames(clazz: Class<*>, vararg names: String): Method? {
            for (name in names) {
                runCatching { return clazz.getDeclaredMethod(name) }
            }
            return null
        }

        private fun findFirstPublicIntMethod(clazz: Class<*>): Method? {
            for (m in clazz.declaredMethods) {
                val mods = m.modifiers
                if (m.parameterCount == 0 &&
                    m.returnType == Int::class.javaPrimitiveType &&
                    Modifier.isPublic(mods) &&
                    !Modifier.isStatic(mods)
                ) {
                    return m
                }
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
                runCatching {
                    return current.getDeclaredMethod(name, *parameterTypes)
                }
                current = current.superclass
            }
            return null
        }

        private fun findFieldInHierarchy(startClass: Class<*>, name: String): Field? {
            var current: Class<*>? = startClass
            while (current != null && current != Any::class.java) {
                runCatching {
                    return current.getDeclaredField(name).apply { isAccessible = true }
                }
                current = current.superclass
            }
            return null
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
