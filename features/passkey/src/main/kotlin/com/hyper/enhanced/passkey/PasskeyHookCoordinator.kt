/*
 * Adapted from HyperPasskey (https://github.com/Howard20181/HyperPasskey) v1.6.0-beta1
 * Copyright (C) Howard20181
 * Modified for HyperEnhanced integration (2026-12-23):
 *   - Lazy-loads libdexkit.so only in Settings / SecurityCenter when enabled.
 *   - Per-scope toggle config loaded from host / system config JSON.
 *   - Pure reflection for hidden APIs (zero hiddenapi/stubs dependency).
 *
 * Licensed under the GNU General Public License v3.0 (GPL-3.0).
 */
package com.hyper.enhanced.passkey

import android.content.ComponentName
import com.hyper.enhanced.hookkit.DexKitAsyncScanner
import com.hyper.enhanced.hookkit.DexKitPersistentCache
import com.hyper.enhanced.hookkit.DexKitScanOutcome
import com.hyper.enhanced.hookkit.HostConfigStore
import com.hyper.enhanced.hookkit.HostStatusWriter
import com.hyper.enhanced.hookkit.SafeHookGuard
import android.content.Context
import android.content.pm.PackageManager
import android.credentials.CredentialManager
import android.os.Build
import android.os.CancellationSignal
import android.service.credentials.CallingAppInfo
import android.util.Log
import android.view.View
import android.widget.CompoundButton
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import org.luckypray.dexkit.DexKitCacheBridge
import org.luckypray.dexkit.exceptions.NoResultException
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.matchers.MethodMatcher
import org.luckypray.dexkit.result.ClassData
import java.io.File
import java.lang.reflect.Constructor
import java.lang.reflect.Executable
import java.lang.reflect.Field
import java.lang.reflect.InvocationTargetException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.locks.ReentrantLock

class PasskeyHookCoordinator(
    private val module: XposedModule,
    private val configStore: HostConfigStore = HostConfigStore(),
    private val statusWriter: HostStatusWriter = HostStatusWriter(),
    private val dexKitScanner: DexKitAsyncScanner = DexKitAsyncScanner()
) {

    private val unsafe by lazy { UnsafeFieldHelper(module) }
    private val dexKitLoaded = AtomicBoolean(false)
    private val versionCache = ConcurrentHashMap<String, String>()
    private val oemComponentCache = AtomicReference<CachedOemComponent?>(null)

    private data class CachedOemComponent(
        val component: ComponentName,
        val usable: Boolean,
        val cachedAtMs: Long
    )

    private fun hookE(executable: Executable): XposedInterface.HookBuilder {
        val builder = module.hook(executable)
        if (module.apiVersion >= 102) {
            builder.setId("passkey:${executable.toGenericString()}")
        }
        return builder
    }

    private fun ensureDexKitLoaded(): Boolean {
        if (dexKitLoaded.get()) return true
        return try {
            System.loadLibrary("dexkit")
            dexKitLoaded.set(true)
            true
        } catch (tr: Throwable) {
            module.log(Log.ERROR, PasskeyConstants.TAG, "Failed to load libdexkit.so", tr)
            false
        }
    }

    fun onSystemServerStarting(param: XposedModuleInterface.SystemServerStartingParam) {
        val cfg = PasskeyHookConfig.parseFromJsonObject(configStore.getSystemConfigSnapshot())
        if (!cfg.enableSystemServer) {
            module.log(Log.INFO, PasskeyConstants.TAG, "system_server passkey hook disabled by config")
            writeStatus(PasskeyConstants.SYSTEM_STATUS_PATH, ok = true)
            return
        }
        SafeHookGuard.bindUnitStatus(
            unitId = PasskeyHookPlugin.UNIT_SYSTEM,
            packageName = PasskeyConstants.PKG_SYSTEM,
            statusWriter = statusWriter
        )
        val result = SafeHookGuard.measureInit(
            unitId = PasskeyHookPlugin.UNIT_SYSTEM,
            tag = PasskeyConstants.TAG,
            actionName = "hookSystemServer",
            statusWriter = statusWriter,
            packageName = PasskeyConstants.PKG_SYSTEM
        ) {
            hookSystemServer(param.classLoader)
        }
        val (hookedCount, lastErr) = result.getOrElse { tr -> 0 to (tr.message ?: tr.javaClass.simpleName) }
        val expected = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) 2 else 1
        writeStatus(
            path = PasskeyConstants.SYSTEM_STATUS_PATH,
            ok = hookedCount > 0,
            partial = hookedCount in 1 until expected,
            error = when {
                hookedCount == 0 -> lastErr ?: "No system_server passkey hooks installed"
                hookedCount < expected -> lastErr ?: "部分 system_server Hook 未命中"
                else -> null
            }
        )
    }

    private fun hookSystemServer(classLoader: ClassLoader): Pair<Int, String?> {
        var hooked = 0
        var lastErr: String? = null
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                try {
                    hookIntentFactory(classLoader)
                    hooked++
                } catch (e: Exception) {
                    lastErr = e.message ?: e.javaClass.simpleName
                    module.log(Log.ERROR, PasskeyConstants.TAG, "hook IntentFactory failed", e)
                }
            }
            try {
                hookRequestSession(classLoader)
                hooked++
            } catch (e: Exception) {
                lastErr = e.message ?: e.javaClass.simpleName
                module.log(Log.ERROR, PasskeyConstants.TAG, "hook RequestSession failed", e)
            }
        } catch (tr: Throwable) {
            lastErr = tr.message ?: tr.javaClass.simpleName
            module.log(Log.ERROR, PasskeyConstants.TAG, "Error hooking system service", tr)
        }
        return hooked to lastErr
    }

    fun onPackageReady(
        param: XposedModuleInterface.PackageReadyParam,
        processName: String = ""
    ) {
        if (!param.isFirstPackage) return
        val packageName = param.packageName
        if (packageName != PasskeyConstants.PKG_SETTINGS &&
            packageName != PasskeyConstants.PKG_SECURITY_CENTER &&
            packageName != PasskeyConstants.PKG_XIAOMI_SCANNER
        ) {
            return
        }
        if (packageName == PasskeyConstants.PKG_SETTINGS &&
            processName.isNotBlank() &&
            processName != PasskeyConstants.PKG_SETTINGS
        ) {
            return
        }

        val appInfo = param.applicationInfo
        val dataDir = appInfo.deviceProtectedDataDir ?: appInfo.dataDir ?: ""
        val cfg = loadConfigForPackage(packageName, dataDir)
        val classLoader = param.classLoader

        when (packageName) {
            PasskeyConstants.PKG_SETTINGS -> {
                val statusPath = if (dataDir.isNotBlank()) {
                    "$dataDir/files/hyper_enhanced_hook_status.json"
                } else {
                    PasskeyConstants.SETTINGS_DE_STATUS_PATH
                }
                if (!cfg.enableSettings) {
                    module.log(Log.INFO, PasskeyConstants.TAG, "Settings passkey hook disabled by config")
                    writeStatus(statusPath, ok = true)
                    return
                }
                SafeHookGuard.bindUnitStatus(
                    unitId = PasskeyHookPlugin.UNIT_SETTINGS,
                    packageName = PasskeyConstants.PKG_SETTINGS,
                    statusWriter = statusWriter,
                    deviceProtected = true
                )
                val intlHooker = createInternationalBuildHooker(classLoader)
                val initResult = SafeHookGuard.measureInit(
                    unitId = PasskeyHookPlugin.UNIT_SETTINGS,
                    tag = PasskeyConstants.TAG,
                    actionName = "hookSettingsReflectionOnly",
                    statusWriter = statusWriter,
                    packageName = PasskeyConstants.PKG_SETTINGS,
                    deviceProtected = true
                ) {
                    hookSettingsReflectionOnly(classLoader, intlHooker)
                }
                val (reflectionHooked, reflectionErr) = initResult.getOrElse { tr ->
                    0 to (tr.message ?: tr.javaClass.simpleName)
                }
                val expectedTotal = 3 +
                    (if (Build.VERSION.SDK_INT >= 37) 1 else 0) +
                    (if (Build.VERSION.SDK_INT == Build.VERSION_CODES.UPSIDE_DOWN_CAKE) 1 else 0)
                if (reflectionHooked > 0) {
                    writeStatus(
                        path = statusPath,
                        ok = true,
                        partial = reflectionHooked < expectedTotal,
                        error = if (reflectionHooked < expectedTotal) "DexKit 目标后台扫描中" else null
                    )
                }
                scheduleSettingsDexKitScan(
                    packageName = packageName,
                    dataDir = dataDir,
                    statusPath = statusPath,
                    classLoader = classLoader,
                    intlHooker = intlHooker,
                    reflectionHooked = reflectionHooked,
                    reflectionErr = reflectionErr,
                    expectedTotal = expectedTotal
                )
            }

            PasskeyConstants.PKG_SECURITY_CENTER -> {
                val statusPath = if (dataDir.isNotBlank()) {
                    "$dataDir/files/hyper_enhanced_hook_status.json"
                } else {
                    PasskeyConstants.SECURITY_CENTER_DE_STATUS_PATH
                }
                if (!cfg.enableSecurityCenter) {
                    module.log(Log.INFO, PasskeyConstants.TAG, "SecurityCenter passkey hook disabled by config")
                    writeStatus(statusPath, ok = true)
                    return
                }
                SafeHookGuard.bindUnitStatus(
                    unitId = PasskeyHookPlugin.UNIT_SECURITY_CENTER,
                    packageName = PasskeyConstants.PKG_SECURITY_CENTER,
                    statusWriter = statusWriter,
                    deviceProtected = true
                )
                scheduleSecurityCenterDexKitScan(
                    packageName = packageName,
                    dataDir = dataDir,
                    statusPath = statusPath,
                    classLoader = classLoader
                )
            }

            PasskeyConstants.PKG_XIAOMI_SCANNER -> {
                val statusPath = PasskeyConstants.statusPathForPackage(packageName)
                if (!cfg.enableScanner) {
                    module.log(Log.INFO, PasskeyConstants.TAG, "Scanner passkey hook disabled by config")
                    writeStatus(statusPath, ok = true)
                    return
                }
                try {
                    val ok = hookMiFiDoBean(classLoader)
                    writeStatus(statusPath, ok = ok, error = if (!ok) "MiFiDoBean.getAppPackageName missing" else null)
                } catch (e: ClassNotFoundException) {
                    module.log(Log.ERROR, PasskeyConstants.TAG, "hook MiFiDoBean failed", e)
                    writeStatus(statusPath, ok = false, error = e.message ?: e.javaClass.simpleName)
                }
            }
        }
    }

    private fun createInternationalBuildHooker(classLoader: ClassLoader): XposedInterface.Hooker {
        var fIsInternationalBuild: Field? = null
        try {
            val buildClass = classLoader.loadClass("miui.os.Build")
            fIsInternationalBuild = buildClass.getDeclaredField("IS_INTERNATIONAL_BUILD")
        } catch (e: Exception) {
            module.log(Log.ERROR, PasskeyConstants.TAG, "find IS_INTERNATIONAL_BUILD failed", e)
        }
        return IsInternationalBuildHooker(fIsInternationalBuild, unsafe)
    }

    private fun hookSettingsReflectionOnly(
        classLoader: ClassLoader,
        intlHooker: XposedInterface.Hooker
    ): Pair<Int, String?> {
        var hooked = 0
        var lastErr: String? = null
        try {
            if (hookDefaultCombinedPicker(classLoader, intlHooker)) {
                hooked++
            } else {
                lastErr = "DefaultCombinedPicker#setDefaultKey missing"
            }
        } catch (e: Exception) {
            lastErr = e.message ?: e.javaClass.simpleName
            module.log(Log.ERROR, PasskeyConstants.TAG, "hook DefaultCombinedPicker failed", e)
        }
        try {
            if (hookDefaultCombinedPreferenceController(classLoader, intlHooker)) {
                hooked++
            } else {
                lastErr = "DefaultCombinedPreferenceController#getCombinedProviderInfos missing"
            }
        } catch (e: Exception) {
            lastErr = e.message ?: e.javaClass.simpleName
            module.log(Log.ERROR, PasskeyConstants.TAG, "hook DefaultCombinedPreferenceController failed", e)
        }
        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                hookDefaultAppPreferenceController(classLoader, intlHooker)
                hooked++
            } catch (e: Exception) {
                lastErr = e.message ?: e.javaClass.simpleName
                module.log(Log.ERROR, PasskeyConstants.TAG, "hook DefaultAppPreferenceController failed", e)
            }
        }
        return hooked to lastErr
    }

    private fun hookSettingsDexKitOnly(
        classLoader: ClassLoader,
        bridge: DexKitCacheBridge.RecyclableBridge,
        intlHooker: XposedInterface.Hooker
    ): Pair<Int, String?> {
        var hooked = 0
        var lastErr: String? = null
        try {
            if (hookOnCombiPreferenceClickListener(classLoader, bridge, intlHooker)) {
                hooked++
            } else {
                lastErr = "onLeftSideClicked target not matched"
            }
        } catch (e: Exception) {
            lastErr = e.message ?: e.javaClass.simpleName
            module.log(Log.ERROR, PasskeyConstants.TAG, "hook OnCombiPreferenceClickListener failed", e)
        }
        if (Build.VERSION.SDK_INT >= 37) {
            try {
                if (hookCredentialManagerPreferenceController(classLoader, bridge)) {
                    hooked++
                } else {
                    lastErr = "CredentialManagerPreferenceController#onCheckChanged not matched"
                }
            } catch (e: Exception) {
                lastErr = e.message ?: e.javaClass.simpleName
                module.log(Log.ERROR, PasskeyConstants.TAG, "hook CredentialManagerPreferenceController failed", e)
            }
        }
        return hooked to lastErr
    }

    private fun scheduleSettingsDexKitScan(
        packageName: String,
        dataDir: String,
        statusPath: String,
        classLoader: ClassLoader,
        intlHooker: XposedInterface.Hooker,
        reflectionHooked: Int,
        reflectionErr: String?,
        expectedTotal: Int
    ) {
        val bucketKey = "passkey:$packageName"
        dexKitScanner.resolveOrScanAsync(
            bucketKey = bucketKey,
            scanAction = { token ->
                if (token.isCancelled) return@resolveOrScanAsync 0 to "cancelled"
                if (!ensureDexKitLoaded()) {
                    return@resolveOrScanAsync 0 to "Failed to load libdexkit.so"
                }
                val appVersion = resolveAppVersion(packageName)
                val appTag = "$packageName:$appVersion"
                val cache = DexKitPersistentCache.openForPackage(
                    cacheDir = dexKitCacheDir(dataDir),
                    packageName = packageName,
                    version = appVersion,
                    namespace = "passkey",
                    onError = { msg, tr -> module.log(Log.ERROR, "${PasskeyConstants.TAG}Cache", msg, tr) }
                )
                token.onCancel { cache.close() }
                try {
                    DexKitCacheBridge.init(cache)
                    DexKitCacheBridge.create(appTag, classLoader).use { bridge ->
                        token.onCancel { runCatching { bridge.close() } }
                        hookSettingsDexKitOnly(classLoader, bridge, intlHooker)
                    }
                } finally {
                    cache.close()
                }
            },
            onAsyncComplete = { outcome ->
                when (outcome) {
                    is DexKitScanOutcome.Scanned -> {
                        val (dexHooked, dexErr) = outcome.value
                        val totalHooked = reflectionHooked + dexHooked
                        val lastErr = dexErr ?: reflectionErr
                        writeStatus(
                            path = statusPath,
                            ok = totalHooked > 0,
                            partial = totalHooked in 1 until expectedTotal,
                            error = when {
                                totalHooked == 0 -> lastErr ?: "No settings passkey hooks installed"
                                totalHooked < expectedTotal -> lastErr ?: "部分系统设置 Hook 未命中"
                                else -> null
                            }
                        )
                    }
                    is DexKitScanOutcome.TimedOut -> {
                        writeStatus(
                            path = statusPath,
                            ok = reflectionHooked > 0,
                            partial = reflectionHooked > 0,
                            error = "DexKit 扫描超时(${outcome.timeoutMs}ms)"
                        )
                    }
                    is DexKitScanOutcome.Failed -> {
                        module.log(Log.ERROR, PasskeyConstants.TAG, "hookSettings async failed", outcome.error)
                        writeStatus(
                            path = statusPath,
                            ok = reflectionHooked > 0,
                            partial = reflectionHooked > 0,
                            error = outcome.error.message ?: outcome.error.javaClass.simpleName
                        )
                    }
                    else -> Unit
                }
            }
        )
    }

    private fun scheduleSecurityCenterDexKitScan(
        packageName: String,
        dataDir: String,
        statusPath: String,
        classLoader: ClassLoader
    ) {
        val bucketKey = "passkey:$packageName"
        dexKitScanner.resolveOrScanAsync(
            bucketKey = bucketKey,
            scanAction = { token ->
                if (token.isCancelled) return@resolveOrScanAsync 0 to "cancelled"
                if (!ensureDexKitLoaded()) {
                    return@resolveOrScanAsync 0 to "Failed to load libdexkit.so"
                }
                val appVersion = resolveAppVersion(packageName)
                val appTag = "$packageName:$appVersion"
                val cache = DexKitPersistentCache.openForPackage(
                    cacheDir = dexKitCacheDir(dataDir),
                    packageName = packageName,
                    version = appVersion,
                    namespace = "passkey",
                    onError = { msg, tr -> module.log(Log.ERROR, "${PasskeyConstants.TAG}Cache", msg, tr) }
                )
                token.onCancel { cache.close() }
                try {
                    DexKitCacheBridge.init(cache)
                    DexKitCacheBridge.create(appTag, classLoader).use { bridge ->
                        token.onCancel { runCatching { bridge.close() } }
                        hookSecurityCenter(classLoader, bridge)
                    }
                } finally {
                    cache.close()
                }
            },
            onAsyncComplete = { outcome ->
                val expected = 2
                when (outcome) {
                    is DexKitScanOutcome.Scanned -> {
                        val (hooked, lastErr) = outcome.value
                        writeStatus(
                            path = statusPath,
                            ok = hooked > 0,
                            partial = hooked in 1 until expected,
                            error = when {
                                hooked == 0 -> lastErr ?: "No securitycenter passkey hooks installed"
                                hooked < expected -> lastErr ?: "部分手机管家 Hook 未命中"
                                else -> null
                            }
                        )
                    }
                    is DexKitScanOutcome.TimedOut -> {
                        writeStatus(
                            path = statusPath,
                            ok = false,
                            error = "DexKit 扫描超时(${outcome.timeoutMs}ms)"
                        )
                    }
                    is DexKitScanOutcome.Failed -> {
                        module.log(Log.ERROR, PasskeyConstants.TAG, "hookSecurityCenter async failed", outcome.error)
                        writeStatus(
                            path = statusPath,
                            ok = false,
                            error = outcome.error.message ?: outcome.error.javaClass.simpleName
                        )
                    }
                    else -> Unit
                }
            }
        )
    }

    private fun hookMiFiDoBean(classLoader: ClassLoader): Boolean {
        val beanClass = classLoader.loadClass("com.xiaomi.scanner.module.code.utils.bean.MiFiDoBean")
        return try {
            val method = beanClass.getDeclaredMethod("getAppPackageName")
            hookE(method).intercept { "" }
            true
        } catch (e: NoSuchMethodException) {
            module.log(Log.ERROR, PasskeyConstants.TAG, "hook MiFiDoBean failed", e)
            false
        }
    }

    private fun hookCredentialManagerPreferenceController(
        classLoader: ClassLoader,
        bridge: DexKitCacheBridge.RecyclableBridge
    ): Boolean {
        val combiPreferenceClass = classLoader.loadClass(
            "com.android.settings.applications.credentials.CredentialManagerPreferenceController\$CombiPreference"
        )
        val onBindViewHolder = combiPreferenceClass.getDeclaredMethod(
            "onBindViewHolder",
            classLoader.loadClass("androidx.preference.PreferenceViewHolder")
        )
        val mChecked = combiPreferenceClass.getDeclaredField("mChecked").apply { isAccessible = true }
        val mOnClickListener = combiPreferenceClass.getDeclaredField("mOnClickListener").apply { isAccessible = true }
        val mSwitch = combiPreferenceClass.getDeclaredField("mSwitch").apply { isAccessible = true }
        val maybeUpdateContentDescription = combiPreferenceClass.getDeclaredMethod("maybeUpdateContentDescription")
        val viewHolder = classLoader.loadClass("androidx.recyclerview.widget.RecyclerView\$ViewHolder")
        val itemViewField = viewHolder.getDeclaredField("itemView").apply { isAccessible = true }
        val rIdClass = classLoader.loadClass("com.android.settingslib.R\$id")
        val switchWidget = rIdClass.getDeclaredField("switchWidget").apply { isAccessible = true }

        val onCheckChangedMatcher = MethodMatcher.create()
            .name("onCheckChanged")
            .paramTypes(combiPreferenceClass, Boolean::class.javaPrimitiveType!!)
            .anyOf(
                MethodMatcher.create().addInvoke(
                    "Lcom/android/settings/applications/credentials/CredentialManagerPreferenceController;->togglePackageNameEnabled(Ljava/lang/String;)Z"
                ),
                MethodMatcher.create().addInvoke(
                    "Lcom/android/settings/applications/credentials/CredentialManagerPreferenceController;->togglePackageNameDisabled(Ljava/lang/String;)V"
                )
            )

        var matched = 0
        bridge.getMethods(
            FindMethod.create()
                .searchPackages("com.android.settings.applications.credentials")
                .matcher(onCheckChangedMatcher)
        ).forEach { methodData ->
            try {
                val onCheckChangedMethod = methodData.getMethodInstance(classLoader)
                hookE(onBindViewHolder).intercept { chain ->
                    val result = chain.proceed()
                    val combiPreference = chain.thisObject ?: return@intercept result
                    if (mSwitch.get(combiPreference) == null) {
                        val itemView = itemViewField.get(chain.getArg(0)) as? View
                        val checkableView = itemView?.findViewById<View>(switchWidget.getInt(null))
                        if (checkableView is CompoundButton) {
                            checkableView.isChecked = mChecked.getBoolean(combiPreference)
                            checkableView.setOnClickListener {
                                try {
                                    val clickListener = mOnClickListener.get(combiPreference) ?: return@setOnClickListener
                                    val isChecked = checkableView.isChecked
                                    val accepted = module.getInvoker(onCheckChangedMethod)
                                        .invoke(clickListener, combiPreference, isChecked) as Boolean
                                    if (!accepted) {
                                        unsafe.setBooleanField(mChecked, combiPreference, false)
                                        checkableView.isChecked = false
                                    }
                                } catch (e: IllegalAccessException) {
                                    module.log(Log.ERROR, PasskeyConstants.TAG, "Failed CombiPreference click", e)
                                } catch (e: InvocationTargetException) {
                                    module.log(Log.ERROR, PasskeyConstants.TAG, "Failed CombiPreference click", e)
                                }
                            }
                            unsafe.setObjectField(mSwitch, combiPreference, checkableView)
                            module.getInvoker(maybeUpdateContentDescription).invoke(combiPreference)
                        }
                    }
                    result
                }
                matched++
            } catch (e: NoSuchMethodException) {
                module.log(Log.ERROR, PasskeyConstants.TAG, "Failed to find onCheckChanged", e)
            }
        }
        return matched > 0
    }

    private fun hookDefaultCombinedPreferenceController(
        classLoader: ClassLoader,
        intlHooker: XposedInterface.Hooker
    ): Boolean {
        val targetClass = classLoader.loadClass(
            "com.android.settings.applications.credentials.DefaultCombinedPreferenceController"
        )
        return try {
            val method = targetClass.getDeclaredMethod(
                "getCombinedProviderInfos",
                CredentialManager::class.java,
                Int::class.javaPrimitiveType
            )
            module.deoptimize(method)
            hookE(method).intercept(intlHooker)
            true
        } catch (_: NoSuchMethodException) {
            false
        }
    }

    private fun hookDefaultAppPreferenceController(
        classLoader: ClassLoader,
        intlHooker: XposedInterface.Hooker
    ) {
        val targetClass = classLoader.loadClass(
            "com.android.settings.applications.defaultapps.DefaultAppPreferenceController"
        )
        val preferenceClass = classLoader.loadClass("androidx.preference.Preference")
        val method = targetClass.getDeclaredMethod("updateState", preferenceClass)
        module.deoptimize(method)
        hookE(method).intercept(intlHooker)
    }

    private fun hookDefaultCombinedPicker(
        classLoader: ClassLoader,
        intlHooker: XposedInterface.Hooker
    ): Boolean {
        val targetClass = classLoader.loadClass(
            "com.android.settings.applications.credentials.DefaultCombinedPicker"
        )
        return try {
            val method = targetClass.getDeclaredMethod("setDefaultKey", String::class.java)
            module.deoptimize(method)
            hookE(method).intercept(intlHooker)
            true
        } catch (_: NoSuchMethodException) {
            false
        }
    }

    private fun hookOnCombiPreferenceClickListener(
        classLoader: ClassLoader,
        bridge: DexKitCacheBridge.RecyclableBridge,
        intlHooker: XposedInterface.Hooker
    ): Boolean {
        val onLeftSideClickedMatcher = MethodMatcher.create()
            .name("onLeftSideClicked")
            .paramCount(0)
            .anyOf(
                MethodMatcher.create().addInvoke(
                    "Lcom/android/settings/applications/credentials/CombinedProviderInfo;->launchSettingsActivityIntent(Landroid/content/Context;Ljava/lang/CharSequence;Ljava/lang/CharSequence;I)Z"
                ),
                MethodMatcher.create().addInvoke(
                    "Lcom/android/settings/applications/credentials/CombinedProviderInfo;->launchSettingsActivityIntent(Landroid/content/Context;Ljava/lang/CharSequence;Ljava/lang/CharSequence;I)V"
                )
            )
        var matched = 0
        bridge.getMethods(
            FindMethod.create()
                .searchPackages("com.android.settings.applications.credentials")
                .matcher(onLeftSideClickedMatcher)
        ).forEach { methodData ->
            try {
                val method = methodData.getMethodInstance(classLoader)
                module.deoptimize(method)
                hookE(method).intercept(intlHooker)
                matched++
            } catch (e: NoSuchMethodException) {
                module.log(Log.ERROR, PasskeyConstants.TAG, "hook onLeftSideClicked failed", e)
            }
        }
        return matched > 0
    }

    private fun deoptimizeMethods(clazz: Class<*>, vararg names: String) {
        val nameSet = names.toSet()
        clazz.declaredMethods.filter { it.name in nameSet }.forEach { module.deoptimize(it) }
    }

    private fun hookRequestSession(classLoader: ClassLoader) {
        val requestSessionClass = classLoader.loadClass("com.android.server.credentials.RequestSession")
        try {
            deoptimizeMethods(
                classLoader.loadClass("com.android.server.credentials.ProviderGetSession"),
                "createNewSession"
            )
            deoptimizeMethods(
                classLoader.loadClass("com.android.server.credentials.ProviderCreateSession"),
                "createNewSession"
            )
        } catch (e: ClassNotFoundException) {
            module.log(
                Log.WARN,
                PasskeyConstants.TAG,
                "ProviderGetSession or ProviderCreateSession not found, skipping deoptimize",
                e
            )
        }

        val fHybridService = requestSessionClass.getDeclaredField("mHybridService")
        val lifetimeClass = classLoader.loadClass("com.android.server.credentials.RequestSession\$SessionLifetime")
        val constructor: Constructor<*> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                requestSessionClass.getDeclaredConstructor(
                    Context::class.java,
                    lifetimeClass,
                    Any::class.java,
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    Any::class.java,
                    Any::class.java,
                    String::class.java,
                    CallingAppInfo::class.java,
                    Set::class.java,
                    CancellationSignal::class.java,
                    Long::class.javaPrimitiveType,
                    Boolean::class.javaPrimitiveType
                )
            } else {
                requestSessionClass.getDeclaredConstructor(
                    Context::class.java,
                    lifetimeClass,
                    Any::class.java,
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    Any::class.java,
                    Any::class.java,
                    String::class.java,
                    CallingAppInfo::class.java,
                    Set::class.java,
                    CancellationSignal::class.java,
                    Long::class.javaPrimitiveType
                )
            }
        hookE(constructor).intercept { chain ->
            chain.proceed()
            val instance = chain.thisObject ?: return@intercept null
            unsafe.setObjectField(
                fHybridService,
                instance,
                "com.google.android.gms/.auth.api.credentials.credman.service.RemoteService"
            )
            null
        }
    }

    private fun hookIntentFactory(classLoader: ClassLoader) {
        val intentFactoryClass = classLoader.loadClass("android.credentials.selection.IntentFactory")
        val builderClass = classLoader.loadClass("android.credentials.selection.IntentCreationResult\$Builder")
        val statusClass = classLoader.loadClass("android.credentials.selection.IntentCreationResult\$OemUiUsageStatus")
        val setPkgMethod = builderClass.getDeclaredMethod("setOemUiPackageName", String::class.java)
            .apply { isAccessible = true }
        val setStatusMethod = builderClass.getDeclaredMethod("setOemUiUsageStatus", statusClass)
            .apply { isAccessible = true }
        val statusSuccess = statusClass.getDeclaredField("SUCCESS").apply { isAccessible = true }.get(null)

        val getOemOverride = if (Build.VERSION.SDK_INT >= 36) {
            intentFactoryClass.getDeclaredMethod(
                "getOemOverrideComponentName",
                Context::class.java,
                builderClass,
                Int::class.javaPrimitiveType
            )
        } else {
            intentFactoryClass.getDeclaredMethod(
                "getOemOverrideComponentName",
                Context::class.java,
                builderClass
            )
        }

        hookE(getOemOverride).intercept { chain ->
            SafeHookGuard.guardCall(
                unitId = PasskeyHookPlugin.UNIT_SYSTEM,
                tag = PasskeyConstants.TAG,
                actionName = "IntentFactory.getOemOverrideComponentName",
                statusWriter = statusWriter,
                packageName = PasskeyConstants.PKG_SYSTEM,
                bypass = { chain.proceed() }
            ) {
                val args = chain.args
                val context = args.getOrNull(0) as? Context
                val builder = args.getOrNull(1)
                if (context != null && builder != null && builderClass.isInstance(builder)) {
                    val resolved = resolveOemCredentialComponent(context)
                    if (resolved != null) {
                        setPkgMethod.invoke(builder, resolved.packageName)
                        setStatusMethod.invoke(builder, statusSuccess)
                        return@guardCall resolved
                    }
                }
                chain.proceed()
            }
        }
    }

    private fun resolveOemCredentialComponent(context: Context): ComponentName? {
        val now = System.currentTimeMillis()
        val cached = oemComponentCache.get()
        if (cached != null && now - cached.cachedAtMs < OEM_COMPONENT_CACHE_TTL_MS) {
            return if (cached.usable) cached.component else null
        }
        val oemComponentString = "com.google.android.gms/.identitycredentials.ui.CredentialChooserActivity"
        val oemComponentName = try {
            ComponentName.unflattenFromString(oemComponentString)
        } catch (e: Exception) {
            module.log(Log.ERROR, PasskeyConstants.TAG, "Failed to resolve OEM component name $oemComponentString", e)
            return null
        } ?: return null
        var usable = false
        try {
            val info = context.packageManager.getActivityInfo(
                oemComponentName,
                PackageManager.ComponentInfoFlags.of(PackageManager.MATCH_SYSTEM_ONLY.toLong())
            )
            var enabled = info.enabled
            val runtimeState = context.packageManager.getComponentEnabledSetting(oemComponentName)
            if (runtimeState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                enabled = true
            } else if (runtimeState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                enabled = false
            }
            usable = enabled && info.exported
        } catch (e: PackageManager.NameNotFoundException) {
            module.log(
                Log.ERROR,
                PasskeyConstants.TAG,
                "Unable to find OEM CredMan UI component: $oemComponentString",
                e
            )
        } catch (e: Exception) {
            module.log(
                Log.ERROR,
                PasskeyConstants.TAG,
                "Failed to query OEM CredMan UI component: $oemComponentString",
                e
            )
        }
        oemComponentCache.set(CachedOemComponent(oemComponentName, usable, now))
        return if (usable) oemComponentName else null
    }

    private fun hookSecurityCenter(
        classLoader: ClassLoader,
        bridge: DexKitCacheBridge.RecyclableBridge
    ): Pair<Int, String?> {
        var hooked = 0
        var lastErr: String? = null
        val classDataList = ArrayList<ClassData>()
        bridge.withBridge { rawBridge ->
            rawBridge.getClassData("Lcom/miui/securitycenter/Application;")?.let { classDataList.add(it) }
            rawBridge.getClassData("Lcom/miui/securitycenter/service/CacheService;")?.let { classDataList.add(it) }
        }
        try {
            val mSetString = bridge.getMethod(
                FindMethod.create()
                    .searchInClass(classDataList)
                    .matcher(
                        MethodMatcher.create()
                            .anyOf(
                                MethodMatcher.create().paramTypes(
                                    Context::class.java,
                                    String::class.java,
                                    Int::class.javaPrimitiveType!!
                                ),
                                MethodMatcher.create().paramTypes(
                                    String::class.java,
                                    Int::class.javaPrimitiveType!!
                                )
                            )
                            .addInvoke("Landroid/content/res/Resources;->getString(I)Ljava/lang/String;")
                            .addInvoke("Landroid/provider/Settings\$Secure;->putString(Landroid/content/ContentResolver;Ljava/lang/String;Ljava/lang/String;)Z")
                    )
            )
            module.deoptimize(mSetString.getMethodInstance(classLoader))
            val mConfigAutofill = bridge.getMethod(
                FindMethod.create()
                    .searchInClass(classDataList)
                    .matcher(
                        MethodMatcher.create()
                            .addEqString("autofill_service")
                            .addInvoke(mSetString.toString())
                    )
            )
            hookE(mConfigAutofill.getMethodInstance(classLoader)).intercept { null }
            hooked++
        } catch (e: NoSuchMethodException) {
            lastErr = e.message ?: e.javaClass.simpleName
            module.log(Log.WARN, PasskeyConstants.TAG, "hook configForAutofillService", e)
        } catch (e: NoResultException) {
            lastErr = e.message ?: e.javaClass.simpleName
            module.log(Log.WARN, PasskeyConstants.TAG, "dexkit search err (autofill)", e)
        }

        try {
            val mSetStringArray = bridge.getMethod(
                FindMethod.create()
                    .searchInClass(classDataList)
                    .matcher(
                        MethodMatcher.create()
                            .anyOf(
                                MethodMatcher.create().paramTypes(
                                    Context::class.java,
                                    String::class.java,
                                    Int::class.javaPrimitiveType!!
                                ),
                                MethodMatcher.create().paramTypes(
                                    String::class.java,
                                    Int::class.javaPrimitiveType!!
                                )
                            )
                            .addInvoke("Landroid/content/res/Resources;->getStringArray(I)[Ljava/lang/String;")
                            .addInvoke("Landroid/provider/Settings\$Secure;->putString(Landroid/content/ContentResolver;Ljava/lang/String;Ljava/lang/String;)Z")
                    )
            )
            module.deoptimize(mSetStringArray.getMethodInstance(classLoader))
            val mSetDefaultCred = bridge.getMethod(
                FindMethod.create()
                    .searchInClass(classDataList)
                    .matcher(
                        MethodMatcher.create()
                            .usingEqStrings("credential_service", "credential_service_primary")
                            .addInvoke(mSetStringArray.toString())
                    )
            )
            hookE(mSetDefaultCred.getMethodInstance(classLoader)).intercept { null }
            hooked++
        } catch (e: NoSuchMethodException) {
            lastErr = e.message ?: e.javaClass.simpleName
            module.log(Log.ERROR, PasskeyConstants.TAG, "hook setDefaultConfigForAutofillAndCredentialManager", e)
        } catch (e: NoResultException) {
            lastErr = e.message ?: e.javaClass.simpleName
            module.log(Log.ERROR, PasskeyConstants.TAG, "dexkit search err (credential)", e)
        }
        return hooked to lastErr
    }

    private fun writeStatus(
        path: String,
        ok: Boolean,
        partial: Boolean = false,
        error: String? = null
    ) {
        val state = PasskeyHookPlugin.toHealthState(ok = ok, partial = partial)
        val cleanError = error?.replace('\n', ' ')?.replace('\r', ' ')?.trim()?.takeIf { it.isNotEmpty() }
        val payload = org.json.JSONObject()
            .put("ok", ok)
            .put("partial", partial)
            .put("state", state.name)
            .put("ts", System.currentTimeMillis())
            .apply {
                if (cleanError != null) put("error", cleanError)
            }
            .toString()
        statusWriter.writeStatusFile(File(path), payload)
        val unitAndPkg = when (path) {
            PasskeyConstants.SYSTEM_STATUS_PATH -> PasskeyConstants.PKG_SYSTEM to PasskeyHookPlugin.UNIT_SYSTEM
            else -> when {
                path.contains(PasskeyConstants.PKG_SETTINGS) ->
                    PasskeyConstants.PKG_SETTINGS to PasskeyHookPlugin.UNIT_SETTINGS
                path.contains(PasskeyConstants.PKG_SECURITY_CENTER) ->
                    PasskeyConstants.PKG_SECURITY_CENTER to PasskeyHookPlugin.UNIT_SECURITY_CENTER
                path.contains(PasskeyConstants.PKG_XIAOMI_SCANNER) ->
                    PasskeyConstants.PKG_XIAOMI_SCANNER to PasskeyHookPlugin.UNIT_SCANNER
                else -> null
            }
        }
        if (unitAndPkg != null) {
            val (pkg, unitId) = unitAndPkg
            val deviceProtected = pkg == PasskeyConstants.PKG_SETTINGS || pkg == PasskeyConstants.PKG_SECURITY_CENTER
            val metrics = SafeHookGuard.getUnitMetrics(unitId)
            statusWriter.writeUnitStatus(
                packageName = pkg,
                unitId = unitId,
                state = state,
                error = cleanError,
                deviceProtected = deviceProtected,
                initCostMs = metrics?.initCostMs,
                slowCalls = metrics?.slowCalls,
                circuitBroken = metrics?.circuitBroken
            )
        }
    }

    private fun resolveAppVersion(packageName: String): String {
        versionCache[packageName]?.let { return it }
        val resolved = try {
            val activityThreadClass = Class.forName("android.app.ActivityThread")
            val currentThread = activityThreadClass.getDeclaredMethod("currentActivityThread").invoke(null)
            val ctx = activityThreadClass.getDeclaredMethod("getSystemContext").invoke(currentThread) as Context
            val info = ctx.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
            "${info.versionName.orEmpty()}-${info.longVersionCode}"
        } catch (_: Throwable) {
            "0"
        }
        versionCache[packageName] = resolved
        return resolved
    }

    private fun dexKitCacheDir(dataDir: String): File {
        return File(File(dataDir, "files"), "hyperenhanced")
    }

    private fun loadConfigForPackage(packageName: String, dataDir: String): PasskeyHookConfig {
        val candidates = ArrayList<String>(3)
        if (packageName == PasskeyConstants.PKG_SETTINGS) {
            if (dataDir.isNotBlank()) {
                candidates.add("$dataDir/files/hyper_enhanced_hook_config.json")
            }
            candidates.add(PasskeyConstants.SETTINGS_DE_CONFIG_PATH)
        } else if (packageName == PasskeyConstants.PKG_SECURITY_CENTER) {
            if (dataDir.isNotBlank()) {
                candidates.add("$dataDir/files/hyper_enhanced_hook_config.json")
            }
            candidates.add(PasskeyConstants.SECURITY_CENTER_DE_CONFIG_PATH)
        }
        candidates.add(PasskeyConstants.configPathForPackage(packageName))
        for (path in candidates) {
            val file = File(path)
            if (file.exists() && file.canRead()) {
                return PasskeyHookConfig.parseFromJsonObject(configStore.getFileSnapshot(file))
            }
        }
        return PasskeyHookConfig()
    }

    private fun readConfig(path: String): PasskeyHookConfig {
        return try {
            PasskeyHookConfig.parseFromJsonObject(configStore.getFileSnapshot(File(path)))
        } catch (_: Throwable) {
            PasskeyHookConfig()
        }
    }

    private class IsInternationalBuildHooker(
        private val fIsInternationalBuild: Field?,
        private val unsafe: UnsafeFieldHelper
    ) : XposedInterface.Hooker {
        private val intlLock = ReentrantLock()
        private val depth = ThreadLocal.withInitial { 0 }
        private val prevValue = ThreadLocal<Boolean>()

        override fun intercept(chain: XposedInterface.Chain): Any? {
            val field = fIsInternationalBuild ?: return chain.proceed()
            val curDepth = depth.get() ?: 0
            if (curDepth > 0) {
                return chain.proceed()
            }
            intlLock.lock()
            try {
                val prev = try {
                    field.getBoolean(null)
                } catch (_: Throwable) {
                    return chain.proceed()
                }
                prevValue.set(prev)
                if (!prev) {
                    unsafe.setStaticBooleanField(field, true)
                }
                depth.set(1)
                return try {
                    SafeHookGuard.guardCall(
                        unitId = "passkey_intl_build",
                        tag = PasskeyConstants.TAG,
                        actionName = "IsInternationalBuildHooker",
                        bypass = { chain.proceed() }
                    ) {
                        chain.proceed()
                    }
                } finally {
                    val saved = prevValue.get()
                    prevValue.remove()
                    depth.remove()
                    if (saved != null && !saved) {
                        unsafe.setStaticBooleanField(field, false)
                    }
                }
            } finally {
                intlLock.unlock()
            }
        }
    }

    companion object {
        private const val OEM_COMPONENT_CACHE_TTL_MS = 30_000L
    }
}
