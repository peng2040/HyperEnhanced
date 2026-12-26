package com.hyper.enhanced.hook

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.hyper.enhanced.fanqie.FanqieConstants
import com.hyper.enhanced.fanqie.FanqieHookCoordinator
import com.hyper.enhanced.passkey.PasskeyConstants
import com.hyper.enhanced.passkey.PasskeyHookCoordinator
import com.hyper.enhanced.superlyric.SuperLyricHookCoordinator
import com.hyper.enhanced.superlyric.SuperLyricRegistry
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.lang.ref.WeakReference
import java.lang.reflect.Proxy
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections
import java.util.IdentityHashMap
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class HyperEnhancedHookEntry : XposedModule() {

    private data class BeanCache(val mtime: Long, val length: Long, val bean: Any)
    private data class HostConfigCacheEntry(
        val exists: Boolean,
        val mtime: Long,
        val length: Long,
        val json: JSONObject
    )

    private val hostConfigCache = ConcurrentHashMap<String, HostConfigCacheEntry>()

    private val hookedWebViewMethods = ConcurrentHashMap.newKeySet<String>()
    private val bridgedWebViews = Collections.synchronizedMap(WeakHashMap<WebView, Boolean>())
    private val cloudImportLock = Any()
    private val cloudImportRunning = AtomicBoolean(false)
    private val cloudImportExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "he-xiaoai-cloud-import").apply { isDaemon = true }
    }
    private val pendingFailCounts = ConcurrentHashMap<String, Int>()
    private val consumedPendingSignatures = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var lastXiaoAiWebView: WeakReference<WebView>? = null

    @Volatile
    private var beanCache: BeanCache? = null

    @Volatile
    private var loadedProcessName: String = ""

    private val passkeyCoordinator by lazy { PasskeyHookCoordinator(this) }
    private val settingsGoogleHook by lazy { SettingsGoogleEntryHook(this) }
    private val securityCenterNetworkAssistantHook by lazy { SecurityCenterNetworkAssistantHook(this) }
    private val contactsBusinessHallAdBlockHook by lazy { ContactsBusinessHallAdBlockHook(this) }
    private val mediaVolumeStepsHook by lazy { MediaVolumeStepsHook(this) }
    private val superLyricCoordinator by lazy { SuperLyricHookCoordinator(this) }
    private val fanqieCoordinator by lazy { FanqieHookCoordinator(this) }
    private val xiaoAiMusicCoordinator by lazy {
        XiaoAiMusicSourceHookCoordinator(
            module = this,
            loadConfig = { loadHostConfig(PKG_XIAOAI) },
            isEffectiveEnabled = { cfg, master, sub -> isEffectiveEnabled(cfg, master, sub) },
            logInfo = { msg -> logInfo(msg) },
            logError = { msg, tr -> logError(msg, tr) }
        )
    }

    override fun onModuleLoaded(param: XposedModuleInterface.ModuleLoadedParam) {
        runCatching {
            super.onModuleLoaded(param)
        }
        loadedProcessName = param.processName
    }

    override fun onSystemServerStarting(param: XposedModuleInterface.SystemServerStartingParam) {
        passkeyCoordinator.onSystemServerStarting(param)
        superLyricCoordinator.onSystemServerStarting(param)
        mediaVolumeStepsHook.onSystemServerStarting(param)
    }

    override fun onPackageReady(param: XposedModuleInterface.PackageReadyParam) {
        if (SuperLyricRegistry.isSupportedMusicPackage(param.packageName)) {
            superLyricCoordinator.onPackageReady(param, loadedProcessName)
            return
        }
        if (!param.isFirstPackage) return
        when (param.packageName) {
            PKG_XIAOAI -> installXiaoAiHooks(param)
            PKG_CALENDAR -> installCalendarHooks(param.classLoader)
            PKG_DESKCLOCK -> installDeskClockHooks(param.classLoader)
            PasskeyConstants.PKG_SETTINGS -> {
                passkeyCoordinator.onPackageReady(param, loadedProcessName)
                settingsGoogleHook.onPackageReady(param)
            }
            PasskeyConstants.PKG_SECURITY_CENTER -> {
                passkeyCoordinator.onPackageReady(param, loadedProcessName)
                securityCenterNetworkAssistantHook.onPackageReady(param, loadedProcessName)
            }
            PasskeyConstants.PKG_XIAOMI_SCANNER -> passkeyCoordinator.onPackageReady(param, loadedProcessName)
            ContactsBusinessHallAdBlockHook.PKG_CONTACTS ->
                contactsBusinessHallAdBlockHook.onPackageReady(param, loadedProcessName)
            MediaVolumeStepsHook.PKG_SYSTEMUI -> mediaVolumeStepsHook.onPackageReady(param, loadedProcessName)
            FanqieConstants.PKG_FANQIE -> fanqieCoordinator.onPackageReady(param, loadedProcessName)
        }
    }

    // region Xiaomi DeskClock Settings Hooks

    private fun installDeskClockHooks(classLoader: ClassLoader) {
        val config = loadHostConfig(PKG_DESKCLOCK)
        val injectControlEnabled = isEffectiveEnabled(
            config,
            "deskClockMasterEnabled",
            "deskClockInjectAlarmControl"
        )
        val showManagedHintEnabled = isEffectiveEnabled(
            config,
            "deskClockMasterEnabled",
            "deskClockShowManagedAlarmHint"
        )
        if (!injectControlEnabled && !showManagedHintEnabled) {
            logInfo("DeskClock hooks disabled by config, skipping registration")
            writeHookStatus(PKG_DESKCLOCK, ok = true)
            return
        }
        logInfo("Installing HyperEnhanced hooks in $PKG_DESKCLOCK")
        var hookedCount = 0
        var lastErr: String? = null
        if (injectControlEnabled) {
            val targetActivities = listOf(
                DESKCLOCK_SETTINGS_ACTIVITY,
                DESKCLOCK_ALARM_SETTINGS_ACTIVITY
            )
            for (actName in targetActivities) {
                runCatching {
                    val actClass = classLoader.loadClass(actName)
                    val onCreateMethod = actClass.getDeclaredMethod("onCreate", android.os.Bundle::class.java)
                    hook(onCreateMethod).intercept { chain ->
                        val result = chain.proceed()
                        val activity = chain.thisObject as? Activity
                        if (activity != null) {
                            val actRef = WeakReference(activity)
                            Handler(Looper.getMainLooper()).postDelayed({
                                val act = actRef.get() ?: return@postDelayed
                                if (act.isFinishing || act.isDestroyed) return@postDelayed
                                runCatching {
                                    injectIntoDeskClockSettingsActivity(classLoader, act)
                                }.onFailure { t ->
                                    logError("DeskClock settings injection failed ($actName): ${t.message}", t)
                                }
                            }, 350L)
                        }
                        result
                    }
                    hookedCount++
                    logInfo("Hooked $actName.onCreate")
                }.onFailure { t ->
                    lastErr = t.message ?: t.javaClass.simpleName
                    logError("Failed to hook $actName.onCreate: ${t.message}", t)
                }
            }
        }
        if (showManagedHintEnabled) {
            val installedManaged = DeskClockManagedAlarmHook.install(
                module = this,
                classLoader = classLoader,
                isFeatureEnabled = {
                    val latest = loadHostConfig(PKG_DESKCLOCK)
                    isEffectiveEnabled(
                        latest,
                        "deskClockMasterEnabled",
                        "deskClockShowManagedAlarmHint"
                    )
                },
                onOpenAlarmControl = { ctx ->
                    launchBridgeActivity(ctx, BRIDGE_MODE_CLASS_ALARM_CONTROL)
                },
                logInfo = ::logInfo,
                logError = { msg, t -> logError(msg, t) }
            )
            if (installedManaged) {
                hookedCount++
            } else if (lastErr == null) {
                lastErr = "DeskClock managed alarm hook failed"
            }
        }
        writeHookStatus(
            PKG_DESKCLOCK,
            ok = hookedCount > 0,
            error = if (hookedCount == 0) lastErr ?: "No DeskClock hooks installed" else null
        )
    }

    private fun injectIntoDeskClockSettingsActivity(classLoader: ClassLoader, activity: Activity) {
        val config = loadHostConfig(PKG_DESKCLOCK)
        if (!isEffectiveEnabled(config, "deskClockMasterEnabled", "deskClockInjectAlarmControl")) return
        injectNativePreferenceCategory(
            classLoader = classLoader,
            activity = activity,
            categoryKey = "he_deskclock_category",
            categoryTitle = "HyperEnhanced 增强",
            items = listOf(
                NativePrefItem(
                    key = "he_deskclock_class_alarm",
                    title = "课表闹钟与上课倒计时",
                    summary = "一键管理或关闭早课/午休起床闹钟与全课程实时倒计时",
                    bridgeMode = BRIDGE_MODE_CLASS_ALARM_CONTROL,
                    order = 1
                )
            )
        )
    }

    private data class NativePrefItem(
        val key: String,
        val title: String,
        val summary: String,
        val bridgeMode: String,
        val order: Int
    )

    // endregion

    // region Xiaomi Calendar Settings Hooks

    private fun installCalendarHooks(classLoader: ClassLoader) {
        val config = loadHostConfig(PKG_CALENDAR)
        val anyEnabled = isEffectiveEnabled(config, "calendarMasterEnabled", "calendarInjectIcsImport") ||
            isEffectiveEnabled(config, "calendarMasterEnabled", "calendarInjectPresets") ||
            isEffectiveEnabled(config, "calendarMasterEnabled", "calendarInjectExport")
        if (!anyEnabled) {
            logInfo("Calendar hooks disabled by config, skipping registration")
            writeHookStatus(PKG_CALENDAR, ok = true)
            return
        }
        logInfo("Installing HyperEnhanced hooks in $PKG_CALENDAR")
        runCatching {
            val actClass = classLoader.loadClass(CALENDAR_SETTINGS_ACTIVITY)
            val onCreateMethod = actClass.getDeclaredMethod("onCreate", android.os.Bundle::class.java)
            hook(onCreateMethod).intercept { chain ->
                val result = chain.proceed()
                val activity = chain.thisObject as? Activity
                if (activity != null) {
                    val actRef = WeakReference(activity)
                    Handler(Looper.getMainLooper()).postDelayed({
                        val act = actRef.get() ?: return@postDelayed
                        if (act.isFinishing || act.isDestroyed) return@postDelayed
                        runCatching {
                            injectIntoCalendarSettingsActivity(classLoader, act)
                        }.onFailure { t ->
                            logError("Calendar settings injection failed: ${t.message}", t)
                        }
                    }, 350L)
                }
                result
            }
            writeHookStatus(PKG_CALENDAR, ok = true)
            logInfo("Hooked $CALENDAR_SETTINGS_ACTIVITY.onCreate")
        }.onFailure { t ->
            writeHookStatus(PKG_CALENDAR, ok = false, error = t.message ?: t.javaClass.simpleName)
            logError("Failed to hook $CALENDAR_SETTINGS_ACTIVITY.onCreate: ${t.message}", t)
        }
    }

    private fun injectIntoCalendarSettingsActivity(classLoader: ClassLoader, activity: Activity) {
        val config = loadHostConfig(PKG_CALENDAR)
        val injectImport = isEffectiveEnabled(config, "calendarMasterEnabled", "calendarInjectIcsImport")
        val injectPresets = isEffectiveEnabled(config, "calendarMasterEnabled", "calendarInjectPresets")
        val injectExport = isEffectiveEnabled(config, "calendarMasterEnabled", "calendarInjectExport")
        val items = buildList {
            if (injectImport) {
                add(
                    NativePrefItem(
                        key = "he_calendar_import_ics",
                        title = ".ics 文件导入",
                        summary = "选择本地 .ics 文件并导入为独立合订集",
                        bridgeMode = BRIDGE_MODE_CALENDAR_IMPORT,
                        order = 1
                    )
                )
            }
            if (injectPresets) {
                add(
                    NativePrefItem(
                        key = "he_calendar_presets",
                        title = "预设与合订集管理",
                        summary = "课程表、历史上的今天、节假日、农历与在线订阅导入或整组删除",
                        bridgeMode = BRIDGE_MODE_CALENDAR_PRESETS,
                        order = 2
                    )
                )
            }
            if (injectExport) {
                add(
                    NativePrefItem(
                        key = "he_calendar_export_ics",
                        title = "导出日历为 .ics",
                        summary = "将任意日历或合订集导出为标准 .ics 文件",
                        bridgeMode = BRIDGE_MODE_CALENDAR_EXPORT,
                        order = 3
                    )
                )
            }
        }
        if (items.isEmpty()) return
        injectNativePreferenceCategory(
            classLoader = classLoader,
            activity = activity,
            categoryKey = "he_calendar_category",
            categoryTitle = "HyperEnhanced 增强",
            items = items
        )
    }

    private fun injectNativePreferenceCategory(
        classLoader: ClassLoader,
        activity: Activity,
        categoryKey: String,
        categoryTitle: String,
        items: List<NativePrefItem>
    ) {
        val prefClass = classLoader.loadClass("androidx.preference.Preference")
        val prefGroupClass = classLoader.loadClass("androidx.preference.PreferenceGroup")
        val prefScreenClass = classLoader.loadClass("androidx.preference.PreferenceScreen")
        val prefCategoryClass = runCatching {
            classLoader.loadClass("miuix.preference.PreferenceCategory")
        }.getOrElse {
            classLoader.loadClass("androidx.preference.PreferenceCategory")
        }
        val itemPrefClass = runCatching {
            classLoader.loadClass("miuix.preference.TextPreference")
        }.getOrElse {
            prefClass
        }

        val screen = findPreferenceScreenInActivity(activity, prefScreenClass) ?: return

        // Resolve PreferenceGroup methods: prefer standard names first, then R8-proof signature/invariant probing
        val findPrefMethod = prefGroupClass.declaredMethods.firstOrNull { m ->
            m.name == "findPreference" &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0] == CharSequence::class.java &&
                m.returnType == prefClass
        } ?: prefGroupClass.declaredMethods.firstOrNull { m ->
            m.parameterTypes.size == 1 &&
                m.parameterTypes[0] == CharSequence::class.java &&
                m.returnType == prefClass
        }
        if (findPrefMethod != null) {
            findPrefMethod.isAccessible = true
            if (findPrefMethod.invoke(screen, categoryKey) != null) return
        }

        val prefContext = findContextOnPreference(screen, prefClass) ?: activity
        val probeCat = instantiatePreference(prefCategoryClass, prefContext) ?: return
        val probeItem = instantiatePreference(itemPrefClass, prefContext) ?: return

        val listFieldOnGroup = prefGroupClass.declaredFields.firstOrNull { f ->
            List::class.java.isAssignableFrom(f.type)
        }?.apply { isAccessible = true }

        val publicPrefBoolMethods = prefGroupClass.declaredMethods.filter { m ->
            java.lang.reflect.Modifier.isPublic(m.modifiers) &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0] == prefClass &&
                m.returnType == Boolean::class.javaPrimitiveType
        }
        var addPrefMethod: java.lang.reflect.Method? = publicPrefBoolMethods.firstOrNull { it.name == "addPreference" }
        if (addPrefMethod == null) {
            val baseCatClass = classLoader.loadClass("androidx.preference.PreferenceCategory")
            for (m in publicPrefBoolMethods) {
                m.isAccessible = true
                val testCat = instantiatePreference(baseCatClass, prefContext) ?: probeCat
                val testPref = instantiatePreference(prefClass, prefContext) ?: probeItem
                val before = (listFieldOnGroup?.get(testCat) as? List<*>)?.size ?: -1
                val res = runCatching { m.invoke(testCat, testPref) as? Boolean ?: false }
                val after = (listFieldOnGroup?.get(testCat) as? List<*>)?.size ?: -1
                val added = if (listFieldOnGroup != null) after > before else res.getOrNull() == true
                if (added) {
                    addPrefMethod = m
                    break
                }
            }
        }
        if (addPrefMethod == null) return
        addPrefMethod.isAccessible = true

        // Resolve Preference.setKey(String): prefer exact name, else verify round-trip through findPreference
        val setKeyMethod = prefClass.declaredMethods.firstOrNull { m ->
            m.name == "setKey" &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0] == String::class.java &&
                m.returnType == Void.TYPE
        }?.apply { isAccessible = true } ?: run {
            val baseCatClass = classLoader.loadClass("androidx.preference.PreferenceCategory")
            val candidates = prefClass.declaredMethods.filter { m ->
                java.lang.reflect.Modifier.isPublic(m.modifiers) &&
                    m.parameterTypes.size == 1 &&
                    m.parameterTypes[0] == String::class.java &&
                    m.returnType == Void.TYPE &&
                    m.name != "setDependency" &&
                    m.name != "setFragment"
            }
            var found: java.lang.reflect.Method? = null
            if (findPrefMethod != null) {
                for (m in candidates) {
                    m.isAccessible = true
                    val testCat = instantiatePreference(baseCatClass, prefContext) ?: continue
                    val p = instantiatePreference(prefClass, prefContext) ?: continue
                    val probeKey = "__he_key_probe__"
                    runCatching { m.invoke(p, probeKey) }
                    runCatching { addPrefMethod.invoke(testCat, p) }
                    val hit = runCatching { findPrefMethod.invoke(testCat, probeKey) }.getOrNull()
                    if (hit === p) {
                        found = m
                        break
                    }
                }
            }
            if (found == null) {
                val keyField = prefClass.declaredFields.firstOrNull { it.name == "mKey" }
                    ?.apply { isAccessible = true }
                if (keyField != null) {
                    found = candidates.firstOrNull { m ->
                        m.isAccessible = true
                        val p = instantiatePreference(prefClass, prefContext) ?: return@firstOrNull false
                        runCatching { m.invoke(p, "__he_key_probe__") }
                        runCatching { keyField.get(p) == "__he_key_probe__" }.getOrDefault(false)
                    }
                }
            }
            found
        }

        val charSeqFields = prefClass.declaredFields.filter { it.type == CharSequence::class.java }
            .onEach { it.isAccessible = true }
        val charSeqSetters = prefClass.declaredMethods.filter { m ->
            m.parameterTypes.size == 1 && m.parameterTypes[0] == CharSequence::class.java && m.returnType == Void.TYPE
        }.onEach { it.isAccessible = true }

        var setTitleMethod: java.lang.reflect.Method? = charSeqSetters.firstOrNull { it.name == "setTitle" }
        var setSummaryMethod: java.lang.reflect.Method? = charSeqSetters.firstOrNull { it.name == "setSummary" }
        if ((setTitleMethod == null || setSummaryMethod == null) && charSeqFields.size >= 2) {
            val titleField = charSeqFields[0]
            val summaryField = charSeqFields[1]
            for (setter in charSeqSetters) {
                val p = instantiatePreference(prefClass, prefContext) ?: continue
                runCatching { setter.invoke(p, "__he_probe__") }
                if (setTitleMethod == null && titleField.get(p) == "__he_probe__") setTitleMethod = setter
                if (setSummaryMethod == null && summaryField.get(p) == "__he_probe__") setSummaryMethod = setter
            }
        }
        if (setTitleMethod == null) setTitleMethod = charSeqSetters.lastOrNull()
        if (setSummaryMethod == null) setSummaryMethod = charSeqSetters.firstOrNull()

        val setOrderMethod = prefClass.declaredMethods.firstOrNull { m ->
            m.name == "setOrder" &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0] == Int::class.javaPrimitiveType &&
                m.returnType == Void.TYPE
        }?.apply { isAccessible = true } ?: run {
            val orderField = prefClass.declaredFields.firstOrNull { f ->
                if (f.type != Int::class.javaPrimitiveType) return@firstOrNull false
                f.isAccessible = true
                runCatching { f.getInt(probeItem) == Int.MAX_VALUE }.getOrDefault(false)
            }
            if (orderField != null) {
                prefClass.declaredMethods.firstOrNull { m ->
                    if (m.parameterTypes.size != 1 || m.parameterTypes[0] != Int::class.javaPrimitiveType || m.returnType != Void.TYPE) {
                        return@firstOrNull false
                    }
                    m.isAccessible = true
                    val p = instantiatePreference(prefClass, prefContext) ?: return@firstOrNull false
                    runCatching { m.invoke(p, 7) }
                    runCatching { orderField.getInt(p) == 7 }.getOrDefault(false)
                }
            } else null
        }

        var onClickInterface: Class<*>? = null
        var setOnClickMethod: java.lang.reflect.Method? = prefClass.declaredMethods.firstOrNull { m ->
            m.name == "setOnPreferenceClickListener" &&
                m.parameterTypes.size == 1 &&
                m.returnType == Void.TYPE &&
                m.parameterTypes[0].isInterface
        }?.apply {
            isAccessible = true
            onClickInterface = parameterTypes[0]
        }
        if (setOnClickMethod == null) {
            for (m in prefClass.declaredMethods) {
                if (m.parameterTypes.size == 1 && m.returnType == Void.TYPE && m.parameterTypes[0].isInterface) {
                    val iface = m.parameterTypes[0]
                    val ifaceMethods = iface.declaredMethods
                    if (ifaceMethods.size == 1 &&
                        ifaceMethods[0].parameterTypes.size == 1 &&
                        ifaceMethods[0].parameterTypes[0] == prefClass &&
                        ifaceMethods[0].returnType == Boolean::class.javaPrimitiveType
                    ) {
                        onClickInterface = iface
                        setOnClickMethod = m.apply { isAccessible = true }
                        break
                    }
                }
            }
        }

        val category = instantiatePreference(prefCategoryClass, prefContext)
            ?: instantiatePreference(classLoader.loadClass("androidx.preference.PreferenceCategory"), prefContext)
            ?: return
        setKeyMethod?.invoke(category, categoryKey)
        setTitleMethod?.invoke(category, categoryTitle)
        setOrderMethod?.invoke(category, -100)
        addPrefMethod.invoke(screen, category)

        for (item in items) {
            val pref = instantiatePreference(itemPrefClass, prefContext)
                ?: instantiatePreference(prefClass, prefContext)
                ?: continue
            setKeyMethod?.invoke(pref, item.key)
            setTitleMethod?.invoke(pref, item.title)
            setSummaryMethod?.invoke(pref, item.summary)
            setOrderMethod?.invoke(pref, item.order)
            if (onClickInterface != null && setOnClickMethod != null) {
                val clickMethodName = onClickInterface.declaredMethods[0].name
                val listener = Proxy.newProxyInstance(
                    classLoader,
                    arrayOf(onClickInterface)
                ) { proxy, method, args ->
                    when (method.name) {
                        "toString" -> "HyperEnhancedClickProxy(${item.key})"
                        "hashCode" -> System.identityHashCode(proxy)
                        "equals" -> proxy === args?.firstOrNull()
                        clickMethodName -> {
                            launchBridgeActivity(activity, item.bridgeMode)
                            true
                        }
                        else -> false
                    }
                }
                setOnClickMethod.invoke(pref, listener)
            }
            addPrefMethod.invoke(category, pref)
        }
        logInfo("Injected HyperEnhanced preferences into ${activity.javaClass.name} successfully!")
    }

    private fun instantiatePreference(clazz: Class<*>, ctx: Context): Any? {
        runCatching {
            return clazz.getConstructor(Context::class.java).newInstance(ctx)
        }
        runCatching {
            val attrSetClass = android.util.AttributeSet::class.java
            return clazz.getConstructor(Context::class.java, attrSetClass).newInstance(ctx, null)
        }
        return null
    }

    private fun findContextOnPreference(pref: Any, prefClass: Class<*>): Context? {
        for (m in prefClass.declaredMethods) {
            if (m.parameterTypes.isEmpty() && m.returnType == Context::class.java) {
                m.isAccessible = true
                val ctx = runCatching { m.invoke(pref) as? Context }.getOrNull()
                if (ctx != null) return ctx
            }
        }
        return null
    }

    private fun findPreferenceScreenInActivity(
        activity: Activity,
        prefScreenClass: Class<*>
    ): Any? {
        val visited = IdentityHashMap<Any, Boolean>()
        val queue = ArrayDeque<Pair<Any, Int>>()
        queue.add(activity to 0)
        var scanned = 0

        while (queue.isNotEmpty() && scanned < 900) {
            val (obj, depth) = queue.removeFirst()
            if (visited.put(obj, true) != null) continue
            scanned++
            if (prefScreenClass.isInstance(obj)) return obj
            if (depth >= 9) continue

            if (obj is Collection<*>) {
                for (el in obj) {
                    if (el != null) {
                        if (prefScreenClass.isInstance(el)) return el
                        queue.add(el to (depth + 1))
                    }
                }
                continue
            }
            if (obj is Map<*, *>) {
                for (el in obj.values) {
                    if (el != null) {
                        if (prefScreenClass.isInstance(el)) return el
                        queue.add(el to (depth + 1))
                    }
                }
                continue
            }

            var cls: Class<*>? = obj.javaClass
            while (cls != null && cls != Any::class.java) {
                val cName = cls.name
                if (cName.startsWith("java.") || cName.startsWith("android.app.") || cName.startsWith("android.content.") || cName.startsWith("android.os.")) {
                    break
                }
                for (f in cls.declaredFields) {
                    if (java.lang.reflect.Modifier.isStatic(f.modifiers)) continue
                    if (f.type.isPrimitive || f.type == String::class.java) continue
                    val tName = f.type.name
                    if (tName.startsWith("android.view.") || tName.startsWith("android.widget.") || tName.startsWith("android.graphics.") || tName.startsWith("android.os.") || tName.startsWith("android.content.")) continue
                    f.isAccessible = true
                    val v = runCatching { f.get(obj) }.getOrNull() ?: continue
                    if (prefScreenClass.isInstance(v)) return v
                    val vName = v.javaClass.name
                    if (vName.startsWith("android.view.") || vName.startsWith("android.widget.") || vName.startsWith("android.graphics.") || vName.startsWith("android.content.") || vName.startsWith("android.os.") || vName.startsWith("java.lang.")) continue
                    queue.add(v to (depth + 1))
                }
                cls = cls.superclass
            }
        }
        return null
    }

    // endregion

    // region XiaoAi Course Schedule Hooks

    private fun installXiaoAiHooks(param: XposedModuleInterface.PackageReadyParam) {
        val processName = runCatching { android.app.Application.getProcessName() }.getOrNull()
        if (!processName.isNullOrBlank() && processName != PKG_XIAOAI) {
            logInfo("Skipping XiaoAi hooks in secondary process: $processName")
            return
        }
        val classLoader = param.classLoader
        val config = loadHostConfig(PKG_XIAOAI)
        val reviveAcademic = isEffectiveEnabled(config, "xiaoAiMasterEnabled", "xiaoAiReviveAcademicImport")
        val takeoverReminder = isEffectiveEnabled(config, "xiaoAiMasterEnabled", "xiaoAiTakeoverCourseReminder")
        val hideMusicAds = isEffectiveEnabled(config, "xiaoAiMasterEnabled", "xiaoAiHideMusicAds")
        val customMusicSources = isEffectiveEnabled(config, "xiaoAiMasterEnabled", "xiaoAiCustomMusicSources")
        if (!reviveAcademic && !takeoverReminder && !hideMusicAds && !customMusicSources) {
            logInfo("XiaoAi hooks disabled by config, skipping registration")
            writeHookStatus(PKG_XIAOAI, ok = true)
            return
        }
        logInfo(
            "Installing HyperEnhanced hooks in $PKG_XIAOAI " +
                "(reviveAcademic=$reviveAcademic, takeoverReminder=$takeoverReminder, " +
                "hideMusicAds=$hideMusicAds, customMusicSources=$customMusicSources)"
        )
        var attempted = 0
        var succeeded = 0
        val errors = ArrayList<String>()

        if (reviveAcademic) {
            installXiaoAiResumeReloadHook()
            attempted++
            val (courseOk, courseErr) = installCourseBeanHooks(classLoader)
            if (courseOk) {
                succeeded++
            } else {
                errors.add("CourseBean 注入失败：${courseErr ?: "未知原因"}")
            }
        }
        if (reviveAcademic || takeoverReminder) {
            attempted++
            val (webViewOk, webViewErr) = installXiaoAiWebViewHooks()
            if (webViewOk) {
                succeeded++
            } else {
                errors.add("WebView 注入失败：${webViewErr ?: "未知原因"}")
            }
        }
        if (hideMusicAds || customMusicSources) {
            val musicSummary = xiaoAiMusicCoordinator.install(param, config)
            attempted += musicSummary.attempted
            succeeded += musicSummary.succeeded
            errors.addAll(musicSummary.errors)
        }

        val ok = attempted == 0 || succeeded > 0
        val partial = succeeded in 1 until attempted
        val err = errors.takeIf { it.isNotEmpty() }?.joinToString("；")
        writeHookStatus(PKG_XIAOAI, ok = ok, partial = partial, error = err)
    }

    private fun installXiaoAiResumeReloadHook() {
        runCatching {
            val onResumeMethod = Activity::class.java.getDeclaredMethod("onResume")
            hook(onResumeMethod).intercept { chain ->
                val res = chain.proceed()
                val act = chain.thisObject as? Activity
                if (act != null && act.javaClass.name.contains("AiWebActivity")) {
                    if (!isEffectiveEnabled(loadHostConfig(PKG_XIAOAI), "xiaoAiMasterEnabled", "xiaoAiReviveAcademicImport")) {
                        return@intercept res
                    }
                    val pendingFile = File(XIAOAI_PENDING_CLOUD_IMPORT_PATH)
                    val wvRef = lastXiaoAiWebView
                    val actRef = WeakReference(act)
                    if (pendingFile.exists() && wvRef?.get() != null) {
                        Handler(Looper.getMainLooper()).postDelayed({
                            runCatching {
                                val a = actRef.get() ?: return@postDelayed
                                val wv = wvRef.get() ?: return@postDelayed
                                if (a.isFinishing || a.isDestroyed || !wv.isAttachedToWindow) return@postDelayed
                                if (File(XIAOAI_PENDING_CLOUD_IMPORT_PATH).exists()) {
                                    logInfo("Pending cloud import detected on AiWebActivity resume; reloading WebView")
                                    wv.reload()
                                }
                            }
                        }, 250L)
                    }
                }
                res
            }
        }.onFailure { t ->
            logError("Failed to hook AiWebActivity onResume: ${t.message}", t)
        }
    }

    private fun installCourseBeanHooks(classLoader: ClassLoader): Pair<Boolean, String?> {
        return runCatching {
            val beanClass = classLoader.loadClass("com.miui.voiceassist.data.entities.CourseBeanEntity")
            val getDataMethod = beanClass.getDeclaredMethod("getData")
            val getCodeMethod = beanClass.getDeclaredMethod("getCode")

            hook(getCodeMethod).intercept { chain ->
                if (!isEffectiveEnabled(loadHostConfig(PKG_XIAOAI), "xiaoAiMasterEnabled", "xiaoAiReviveAcademicImport")) {
                    return@intercept chain.proceed()
                }
                val injected = loadInjectedBean(classLoader, beanClass)
                if (injected != null) 0 else chain.proceed()
            }

            hook(getDataMethod).intercept { chain ->
                if (!isEffectiveEnabled(loadHostConfig(PKG_XIAOAI), "xiaoAiMasterEnabled", "xiaoAiReviveAcademicImport")) {
                    return@intercept chain.proceed()
                }
                val injected = loadInjectedBean(classLoader, beanClass)
                if (injected != null) {
                    val dataField = runCatching {
                        beanClass.getDeclaredField("data").apply { isAccessible = true }.get(injected)
                    }.getOrNull()
                    if (dataField != null) {
                        return@intercept dataField
                    }
                }
                chain.proceed()
            }
            logInfo("Hooked CourseBeanEntity successfully")
            true to null
        }.getOrElse { t ->
            logError("Failed to hook CourseBeanEntity: ${t.message}", t)
            false to (t.message ?: t.javaClass.simpleName)
        }
    }

    private fun installXiaoAiWebViewHooks(): Pair<Boolean, String?> {
        hookWebViewClientClass(WebViewClient::class.java)
        return runCatching {
            val setClientMethod = WebView::class.java.getDeclaredMethod(
                "setWebViewClient",
                WebViewClient::class.java
            )
            hook(setClientMethod).intercept { chain ->
                val webView = chain.thisObject as? WebView
                val client = chain.getArg(0) as? WebViewClient
                if (webView != null) {
                    val cfg = loadHostConfig(PKG_XIAOAI)
                    val anyEnabled = isEffectiveEnabled(cfg, "xiaoAiMasterEnabled", "xiaoAiReviveAcademicImport") ||
                        isEffectiveEnabled(cfg, "xiaoAiMasterEnabled", "xiaoAiTakeoverCourseReminder")
                    if (anyEnabled) {
                        ensureXiaoAiJsBridge(webView)
                    }
                }
                if (client != null) {
                    hookWebViewClientClass(client.javaClass)
                }
                chain.proceed()
            }
            logInfo("Hooked WebView.setWebViewClient successfully")
            true to null
        }.getOrElse { t ->
            logError("Failed to hook WebView.setWebViewClient: ${t.message}", t)
            false to (t.message ?: t.javaClass.simpleName)
        }
    }

    private fun ensureXiaoAiJsBridge(webView: WebView) {
        synchronized(bridgedWebViews) {
            if (bridgedWebViews.containsKey(webView)) return
            runCatching {
                webView.addJavascriptInterface(XiaoAiJsBridge(WeakReference(webView)), "HyperEnhancedBridge")
                bridgedWebViews[webView] = true
                logInfo("Registered HyperEnhancedBridge JavascriptInterface on WebView#${System.identityHashCode(webView)}")
            }.onFailure { t ->
                logError("Failed to register JavascriptInterface: ${t.message}", t)
            }
        }
    }

    private fun isTrustedXiaoAiScheduleUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.lowercase()
        return lower.contains("ai-schedule") ||
            runCatching {
                val host = Uri.parse(url).host?.lowercase().orEmpty()
                host.endsWith(".mi.com") || host.endsWith(".xiaomi.com")
            }.getOrDefault(false)
    }

    private inner class XiaoAiJsBridge(private val webViewRef: WeakReference<WebView>) {
        @JavascriptInterface
        fun openIcsImport() {
            Handler(Looper.getMainLooper()).post {
                val wv = webViewRef.get() ?: return@post
                if (!isTrustedXiaoAiScheduleUrl(wv.url)) return@post
                if (!isEffectiveEnabled(loadHostConfig(PKG_XIAOAI), "xiaoAiMasterEnabled", "xiaoAiReviveAcademicImport")) {
                    return@post
                }
                launchBridgeActivity(wv.context, BRIDGE_MODE_XIAOAI_IMPORT)
            }
        }

        @JavascriptInterface
        fun openCourseAlarmControl() {
            Handler(Looper.getMainLooper()).post {
                val wv = webViewRef.get() ?: return@post
                if (!isTrustedXiaoAiScheduleUrl(wv.url)) return@post
                if (!isEffectiveEnabled(loadHostConfig(PKG_XIAOAI), "xiaoAiMasterEnabled", "xiaoAiTakeoverCourseReminder")) {
                    return@post
                }
                launchBridgeActivity(wv.context, BRIDGE_MODE_CLASS_ALARM_CONTROL)
            }
        }
    }

    private fun hookWebViewClientClass(clientClass: Class<*>) {
        findShouldInterceptRequest(clientClass)?.let { targetMethod ->
            val key = "${targetMethod.declaringClass.name}#${targetMethod.name}"
            if (hookedWebViewMethods.add(key)) {
                runCatching {
                    hook(targetMethod).intercept { chain ->
                        val webView = chain.getArg(0) as? WebView
                        val request = chain.getArg(1) as? WebResourceRequest
                        if (request != null) {
                            val urlStr = request.url?.toString().orEmpty()
                            if (webView != null && (urlStr.contains("ai-schedule") || urlStr.contains("course-multi") || urlStr.contains("p__settings__index"))) {
                                lastXiaoAiWebView = WeakReference(webView)
                                if (urlStr.contains("p__settings__index")) {
                                    scheduleAcademicImportPatch(webView)
                                }
                            }
                            runCatching {
                                maybeTriggerCloudImport(request)
                            }.onFailure { t ->
                                logError("Cloud import check failed: ${t.message}", t)
                            }
                        }
                        chain.proceed()
                    }
                    logInfo("Hooked $key")
                }.onFailure { t ->
                    hookedWebViewMethods.remove(key)
                    logError("Failed to hook $key: ${t.message}", t)
                }
            }
        }

        findOnPageFinished(clientClass)?.let { pageFinishedMethod ->
            val key = "${pageFinishedMethod.declaringClass.name}#${pageFinishedMethod.name}"
            if (hookedWebViewMethods.add(key)) {
                runCatching {
                    hook(pageFinishedMethod).intercept { chain ->
                        val res = chain.proceed()
                        val webView = chain.getArg(0) as? WebView
                        val url = chain.getArg(1) as? String
                        if (webView != null && url != null && url.contains("ai-schedule")) {
                            lastXiaoAiWebView = WeakReference(webView)
                            scheduleAcademicImportPatch(webView)
                        }
                        res
                    }
                    logInfo("Hooked $key")
                }.onFailure { t ->
                    hookedWebViewMethods.remove(key)
                    logError("Failed to hook $key: ${t.message}", t)
                }
            }
        }
    }

    private fun scheduleAcademicImportPatch(webView: WebView) {
        val config = loadHostConfig(PKG_XIAOAI)
        val reviveAcademic = isEffectiveEnabled(config, "xiaoAiMasterEnabled", "xiaoAiReviveAcademicImport")
        val takeoverReminder = isEffectiveEnabled(config, "xiaoAiMasterEnabled", "xiaoAiTakeoverCourseReminder")
        if (!reviveAcademic && !takeoverReminder) return
        val script = buildXiaoAiSettingsPatchJs(
            reviveAcademic = reviveAcademic,
            takeoverReminder = takeoverReminder
        )
        val wvRef = WeakReference(webView)
        Handler(Looper.getMainLooper()).postDelayed({
            val wv = wvRef.get() ?: return@postDelayed
            if (!wv.isAttachedToWindow) return@postDelayed
            runCatching {
                ensureXiaoAiJsBridge(wv)
                wv.evaluateJavascript(script, null)
            }
        }, 300L)
    }

    private fun findOnPageFinished(startClass: Class<*>): java.lang.reflect.Method? {
        var current: Class<*>? = startClass
        while (current != null && current != Any::class.java) {
            val found = runCatching {
                current.getDeclaredMethod(
                    "onPageFinished",
                    WebView::class.java,
                    String::class.java
                )
            }.getOrNull()
            if (found != null) return found
            current = current.superclass
        }
        return null
    }

    private fun findShouldInterceptRequest(startClass: Class<*>): java.lang.reflect.Method? {
        var current: Class<*>? = startClass
        while (current != null && current != Any::class.java) {
            val found = runCatching {
                current.getDeclaredMethod(
                    "shouldInterceptRequest",
                    WebView::class.java,
                    WebResourceRequest::class.java
                )
            }.getOrNull()
            if (found != null) return found
            current = current.superclass
        }
        return null
    }

    private fun maybeTriggerCloudImport(request: WebResourceRequest) {
        if (request.method.equals("OPTIONS", ignoreCase = true)) return
        if (!isEffectiveEnabled(loadHostConfig(PKG_XIAOAI), "xiaoAiMasterEnabled", "xiaoAiReviveAcademicImport")) return
        val uri = request.url ?: return
        if (!uri.scheme.equals("https", ignoreCase = true) || !isTrustedXiaoAiScheduleUrl(uri.toString())) return
        val path = uri.path.orEmpty()
        if (!path.contains("/course-multi-auth/") && !path.contains("/course-multi/")) return

        val pendingFile = File(XIAOAI_PENDING_CLOUD_IMPORT_PATH)
        if (!pendingFile.exists() || !pendingFile.canRead()) return

        val sig = "${pendingFile.lastModified()}:${pendingFile.length()}"
        if (sig in consumedPendingSignatures) return
        if ((pendingFailCounts[sig] ?: 0) >= 3) return

        val headersSnapshot = request.requestHeaders.orEmpty().toMap()
        val hasAuth = headersSnapshot.any { it.key.equals("Authorization", ignoreCase = true) && it.value.isNotBlank() }
        val cookieHeader = runCatching {
            CookieManager.getInstance().getCookie(uri.toString())
        }.getOrNull()?.takeIf { it.isNotBlank() }
        if (!hasAuth && cookieHeader == null) return

        if (!cloudImportRunning.compareAndSet(false, true)) return
        cloudImportExecutor.execute {
            try {
                synchronized(cloudImportLock) {
                    if (!pendingFile.exists() || !pendingFile.canRead()) return@synchronized
                    val curSig = "${pendingFile.lastModified()}:${pendingFile.length()}"
                    if (curSig in consumedPendingSignatures) return@synchronized
                    if ((pendingFailCounts[curSig] ?: 0) >= 3) return@synchronized
                    logInfo("Detected XiaoAi course API ($path), starting cloud multi-table import")
                    val ok = performCloudMultiTableImport(uri, headersSnapshot, cookieHeader, pendingFile, curSig)
                    if (ok) {
                        consumedPendingSignatures.add(curSig)
                        pendingFailCounts.remove(curSig)
                        Handler(Looper.getMainLooper()).post {
                            val wv = lastXiaoAiWebView?.get()
                            if (wv != null && wv.isAttachedToWindow) {
                                runCatching { wv.reload() }
                            }
                        }
                    } else {
                        val fails = (pendingFailCounts[curSig] ?: 0) + 1
                        pendingFailCounts[curSig] = fails
                        if (fails >= 3) {
                            logError("Cloud import reached max retries ($fails) for sig=$curSig, halting retries", IllegalStateException("max retries"))
                        }
                    }
                }
            } catch (t: Throwable) {
                val fails = (pendingFailCounts[sig] ?: 0) + 1
                pendingFailCounts[sig] = fails
                logError("Async cloud import crashed: ${t.message}", t)
            } finally {
                cloudImportRunning.set(false)
            }
        }
    }

    private fun performCloudMultiTableImport(
        uri: Uri,
        requestHeaders: Map<String, String>,
        cookieHeader: String?,
        pendingFile: File,
        pendingSig: String
    ): Boolean {
        val report = StringBuilder()
        report.appendLine("triggerUri=$uri sig=$pendingSig")
        val scheme = uri.scheme ?: "https"
        val host = uri.host ?: return false
        val path = uri.path.orEmpty()
        val apiSegment = if (path.contains("/course-multi-auth/")) "/course-multi-auth" else "/course-multi"
        val prefix = "$scheme://$host$apiSegment"
        val authHeader = requestHeaders.entries
            .firstOrNull { it.key.equals("Authorization", ignoreCase = true) }
            ?.value
            ?.takeIf { it.isNotBlank() }

        report.appendLine("prefix=$prefix hasAuth=${authHeader != null} hasCookie=${cookieHeader != null}")

        val rawJson = runCatching { pendingFile.readText(Charsets.UTF_8) }.getOrElse { t ->
            report.appendLine("ERROR: failed to read pending json: ${t.message}")
            writeResultLog(report.toString())
            return false
        }
        val root = runCatching { JSONObject(rawJson) }.getOrElse { t ->
            report.appendLine("ERROR: corrupt pending json: ${t.message}")
            writeResultLog(report.toString())
            consumedPendingSignatures.add(pendingSig)
            runCatching { pendingFile.delete() }
            return false
        }
        val dataObj = root.optJSONObject("data") ?: run {
            report.appendLine("ERROR: missing data object in pending json")
            writeResultLog(report.toString())
            consumedPendingSignatures.add(pendingSig)
            runCatching { pendingFile.delete() }
            return false
        }
        val tableName = dataObj.optString("name", "导入课程表").ifBlank { "导入课程表" }
        val targetExistingTable = root.optBoolean("targetExistingTable", false)
        val coursesArray = dataObj.optJSONArray("courses") ?: JSONArray()
        if (coursesArray.length() == 0) {
            report.appendLine("ERROR: refusing to import empty course list")
            writeResultLog(report.toString())
            consumedPendingSignatures.add(pendingSig)
            return false
        }
        val settingObj = dataObj.optJSONObject("setting") ?: JSONObject()

        // Step 0: Query existing tables strictly (abort on failure)
        val step0 = executeGetRequest(
            urlString = "$prefix/tables?sourceName=$SOURCE_NAME",
            authHeader = authHeader,
            cookieHeader = cookieHeader,
            origin = "$scheme://$host"
        )
        report.appendLine("step0 GET /tables code=${step0.first} body=${step0.second.take(400)}")
        val step0Json = runCatching { JSONObject(step0.second) }.getOrNull()
        if (step0.first != 200 || step0Json?.optInt("code", -1) != 0) {
            writeResultLog(report.toString())
            return false
        }
        val existingNames = mutableSetOf<String>()
        val existingByName = mutableMapOf<String, Long>()
        val oldCurrentCtId = runCatching {
            val tablesArr = step0Json.optJSONArray("data") ?: return@runCatching null
            var activeId: Long? = null
            for (i in 0 until tablesArr.length()) {
                val tbl = tablesArr.optJSONObject(i) ?: continue
                val tName = tbl.optString("name")
                val tId = tbl.optLong("id", -1L)
                if (tName.isNotBlank()) {
                    existingNames += tName
                    if (tId > 0L) existingByName[tName] = tId
                }
                if (activeId == null && tbl.optInt("current", 0) == 1 && tId > 0L) {
                    activeId = tId
                }
            }
            activeId
        }.getOrNull()

        var targetCtId: Long = -1L
        var createdNewTable = false
        var resolvedTableName = tableName
        val staleCourseIdsToDelete = mutableListOf<String>()
        val matchedExistingId = existingByName[tableName]

        // Reuse matching existing table ONLY after probing succeeds with valid JSON
        if (matchedExistingId != null && matchedExistingId > 0L) {
            val probeExisting = executeGetRequest(
                urlString = "$prefix/table?ctId=$matchedExistingId&sourceName=$SOURCE_NAME",
                authHeader = authHeader,
                cookieHeader = cookieHeader,
                origin = "$scheme://$host"
            )
            val probeJson = runCatching { JSONObject(probeExisting.second) }.getOrNull()
            if (probeExisting.first != 200 || probeJson?.optInt("code", -1) != 0) {
                report.appendLine("ERROR: probe existing table failed code=${probeExisting.first}, aborting to protect user data")
                writeResultLog(report.toString())
                return false
            }
            val existingCourses = probeJson.optJSONObject("data")?.optJSONArray("courses")
            val existingCourseCount = existingCourses?.length() ?: 0
            report.appendLine("matchedExisting ctId=$matchedExistingId existingCourses=$existingCourseCount targetExisting=$targetExistingTable")
            if (targetExistingTable || existingCourseCount == 0) {
                targetCtId = matchedExistingId
                if (existingCourseCount > 0 && existingCourses != null) {
                    for (i in 0 until existingCourses.length()) {
                        val cid = existingCourses.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() } ?: continue
                        staleCourseIdsToDelete += cid
                    }
                }
            }
        }

        if (targetCtId <= 0L) {
            resolvedTableName = generateUniqueTableName(tableName, existingNames)
            report.appendLine("oldCurrentCtId=$oldCurrentCtId uniqueTableName=$resolvedTableName existingCount=${existingNames.size}")

            // Step 1: Create a new independent table (unique name avoids code=116 repeat request)
            val createBody = JSONObject()
                .put("name", resolvedTableName)
                .put("current", 0)
                .put("sourceName", SOURCE_NAME)
            val step1 = executeJsonRequest(
                urlString = "$prefix/table",
                method = "POST",
                bodyJson = createBody.toString(),
                authHeader = authHeader,
                cookieHeader = cookieHeader,
                origin = "$scheme://$host"
            )
            report.appendLine("step1 POST /table code=${step1.first} body=${step1.second.take(300)}")
            val step1Json = runCatching { JSONObject(step1.second) }.getOrNull()
            val newCtId = step1Json?.optLong("data", -1L) ?: -1L
            val step1Ok = step1.first == 200 && step1Json?.optInt("code", -1) == 0 && newCtId > 0L

            if (!step1Ok) {
                writeResultLog(report.toString())
                return false
            }
            targetCtId = newCtId
            createdNewTable = true
        }

        // Step 2: Switch to target table FIRST (matches official umi.js import order before courseInfos/PUT table!)
        if (oldCurrentCtId != null && oldCurrentCtId > 0L && oldCurrentCtId != targetCtId) {
            val switchBody = JSONObject()
                .put("toCtId", targetCtId)
                .put("fromCtId", oldCurrentCtId)
                .put("sourceName", SOURCE_NAME)
            val step2Switch = executeJsonRequest(
                urlString = "$prefix/table_switch",
                method = "POST",
                bodyJson = switchBody.toString(),
                authHeader = authHeader,
                cookieHeader = cookieHeader,
                origin = "$scheme://$host"
            )
            report.appendLine("step2 POST /table_switch code=${step2Switch.first} body=${step2Switch.second.take(300)}")
            val s2Json = runCatching { JSONObject(step2Switch.second) }.getOrNull()
            if (step2Switch.first != 200 || s2Json?.optInt("code", -1) != 0) {
                if (createdNewTable) {
                    rollbackEmptyTable(prefix, targetCtId, oldCurrentCtId, authHeader, cookieHeader, "$scheme://$host")
                }
                writeResultLog(report.toString())
                return false
            }
        } else if (oldCurrentCtId == null) {
            val currentBody = JSONObject()
                .put("ctId", targetCtId)
                .put("sourceName", SOURCE_NAME)
            val step2Current = executeJsonRequest(
                urlString = "$prefix/table_current",
                method = "POST",
                bodyJson = currentBody.toString(),
                authHeader = authHeader,
                cookieHeader = cookieHeader,
                origin = "$scheme://$host"
            )
            report.appendLine("step2 POST /table_current code=${step2Current.first} body=${step2Current.second.take(300)}")
            val s2Json = runCatching { JSONObject(step2Current.second) }.getOrNull()
            if (step2Current.first != 200 || s2Json?.optInt("code", -1) != 0) {
                writeResultLog(report.toString())
                return false
            }
        } else {
            report.appendLine("step2 table already active ctId=$targetCtId")
        }

        // Step 3: Batch upload NEW courses FIRST before deleting old courses (prevents data loss if upload fails)
        val uploadCourses = JSONArray()
        for (i in 0 until coursesArray.length()) {
            val c = coursesArray.optJSONObject(i) ?: continue
            val item = JSONObject()
                .put("name", c.optString("name"))
                .put("position", c.optString("position"))
                .put("teacher", c.optString("teacher"))
                .put("day", c.optInt("day", 1))
                .put("sections", c.optString("sections"))
                .put("weeks", c.optString("weeks"))
                .put("style", c.optString("style"))
            uploadCourses.put(item)
        }
        val batchBody = JSONObject()
            .put("ctId", targetCtId)
            .put("courses", uploadCourses)
            .put("sourceName", SOURCE_NAME)
        val step3Courses = executeJsonRequest(
            urlString = "$prefix/courseInfos",
            method = "POST",
            bodyJson = batchBody.toString(),
            authHeader = authHeader,
            cookieHeader = cookieHeader,
            origin = "$scheme://$host"
        )
        report.appendLine("step3 POST /courseInfos code=${step3Courses.first} count=${uploadCourses.length()} body=${step3Courses.second.take(300)}")
        val step3Json = runCatching { JSONObject(step3Courses.second) }.getOrNull()
        val step3Ok = step3Courses.first == 200 && step3Json?.optInt("code", -1) == 0

        if (!step3Ok) {
            if (createdNewTable) {
                rollbackEmptyTable(prefix, targetCtId, oldCurrentCtId, authHeader, cookieHeader, "$scheme://$host")
            }
            writeResultLog(report.toString())
            return false
        }

        // Step 3b: Only after new courses succeeded, delete previous courses from overwritten existing table
        if (staleCourseIdsToDelete.isNotEmpty()) {
            var deleted = 0
            for (cid in staleCourseIdsToDelete) {
                val delBody = JSONObject()
                    .put("ctId", targetCtId)
                    .put("id", cid)
                    .put("sourceName", SOURCE_NAME)
                val delRes = executeJsonRequest(
                    urlString = "$prefix/courseInfo",
                    method = "DELETE",
                    bodyJson = delBody.toString(),
                    authHeader = authHeader,
                    cookieHeader = cookieHeader,
                    origin = "$scheme://$host"
                )
                if (delRes.first == 200) deleted++
            }
            report.appendLine("step3b deleted stale courses after upload: deleted=$deleted/${staleCourseIdsToDelete.size}")
        }

        // Step 4a: Query target table setting id (required by PUT /table)
        val step4a = executeGetRequest(
            urlString = "$prefix/table?ctId=$targetCtId&sourceName=$SOURCE_NAME",
            authHeader = authHeader,
            cookieHeader = cookieHeader,
            origin = "$scheme://$host"
        )
        val settingId = runCatching {
            val d = JSONObject(step4a.second).optJSONObject("data")
            val s = d?.optJSONObject("setting")
            s?.optLong("id", 1L)?.takeIf { it > 0L } ?: 1L
        }.getOrDefault(1L)
        report.appendLine("step4a GET /table settingId=$settingId code=${step4a.first}")

        // Step 4b: Update semester start, total weeks, segment counts, and section times
        val startSemesterStr = settingObj.optString("startSemester")
        val startSemesterNum = startSemesterStr.toLongOrNull() ?: 0L
        val hasWeekend = (0 until coursesArray.length()).any { idx ->
            (coursesArray.optJSONObject(idx)?.optInt("day", 1) ?: 1) > 5
        }
        val sectionsArr = JSONArray()
        runCatching {
            val rawSections = JSONArray(settingObj.optString("sectionTimes", "[]"))
            for (i in 0 until rawSections.length()) {
                val sec = rawSections.optJSONObject(i) ?: continue
                sectionsArr.put(
                    JSONObject()
                        .put("i", sec.optInt("i", i + 1))
                        .put("s", sec.optString("s"))
                        .put("e", sec.optString("e"))
                )
            }
        }
        val totalSections = sectionsArr.length()
        val (morningNum, afternoonNum, nightNum) = if (totalSections == 0) {
            Triple(5, 5, 5)
        } else {
            var m = 0
            var a = 0
            var n = 0
            for (i in 0 until totalSections) {
                val sMin = parseHhMmToMinutes(sectionsArr.optJSONObject(i)?.optString("s").orEmpty()) ?: continue
                when {
                    sMin < 12 * 60 + 30 -> m++
                    sMin < 19 * 60 -> a++
                    else -> n++
                }
            }
            Triple(m, a, n)
        }
        report.appendLine("segments=$morningNum/$afternoonNum/$nightNum totalSections=$totalSections isWeekend=${if (hasWeekend) 1 else 0}")
        val extendJson = JSONObject()
            .put("startSemester", startSemesterNum)
            .put("degree", "本科/专科")
            .put("showNotInWeek", true)
            .put("bgSetting", JSONObject().put("name", "default").put("opacity", 1))
        val nestedSetting = JSONObject()
            .put("id", settingId)
            .put("presentWeek", settingObj.optInt("presentWeek", 1))
            .put("totalWeek", settingObj.optInt("totalWeek", 20))
            .put("isWeekend", if (hasWeekend) 1 else 0)
            .put("morningNum", morningNum)
            .put("afternoonNum", afternoonNum)
            .put("nightNum", nightNum)
            .put("speak", 1)
            .put("weekStart", settingObj.optInt("weekStart", 1))
            .put("extend", extendJson.toString())
            .put("startSemester", startSemesterStr)
            .put("school", "{}")
            .put("sections", sectionsArr.toString())
        val updateBody = JSONObject()
            .put("ctId", targetCtId)
            .put("name", resolvedTableName)
            .put("setting", nestedSetting)
            .put("sourceName", SOURCE_NAME)
        val step4b = executeJsonRequest(
            urlString = "$prefix/table",
            method = "PUT",
            bodyJson = updateBody.toString(),
            authHeader = authHeader,
            cookieHeader = cookieHeader,
            origin = "$scheme://$host"
        )
        report.appendLine("step4b PUT /table code=${step4b.first} body=${step4b.second.take(300)}")
        val step4bJson = runCatching { JSONObject(step4b.second) }.getOrNull()
        val step4bOk = step4b.first == 200 && step4bJson?.optInt("code", -1) == 0

        // Step 5: Readback verification from cloud server
        val step5Verify = executeGetRequest(
            urlString = "$prefix/table?ctId=$targetCtId&sourceName=$SOURCE_NAME",
            authHeader = authHeader,
            cookieHeader = cookieHeader,
            origin = "$scheme://$host"
        )
        runCatching {
            val vData = JSONObject(step5Verify.second).optJSONObject("data")
            val vCourses = vData?.optJSONArray("courses")?.length() ?: -1
            val vSetting = vData?.optJSONObject("setting")
            report.appendLine(
                "step5 VERIFY GET /table code=${step5Verify.first} name=${vData?.optString("name")} " +
                    "courses=$vCourses seg=${vSetting?.optInt("morningNum")}/${vSetting?.optInt("afternoonNum")}/${vSetting?.optInt("nightNum")} " +
                    "totalWeek=${vSetting?.optInt("totalWeek")} startSemester=${vSetting?.optString("startSemester")}"
            )
            report.appendLine("step5 sectionTimes=${vSetting?.optString("sectionTimes")}")
        }.onFailure {
            report.appendLine("step5 VERIFY parse error: ${it.message}")
        }

        if (!step4bOk) {
            report.appendLine("PARTIAL_FAILURE: courses uploaded but PUT /table setting update failed")
            writeResultLog(report.toString())
            return false
        }

        // Cleanup pending & local fallback so both fullscreen page and widget read real cloud data
        val pendingDeleted = runCatching { pendingFile.delete() }.getOrDefault(false)
        runCatching { File(XIAOAI_INJECTED_COURSE_PATH).delete() }
        beanCache = null
        report.appendLine("SUCCESS: cloud table ready ctId=$targetCtId name=$resolvedTableName pendingDeleted=$pendingDeleted")
        writeResultLog(report.toString())
        logInfo("Cloud multi-table import completed! ctId=$targetCtId name=$resolvedTableName")
        return true
    }

    private fun rollbackEmptyTable(
        prefix: String,
        newCtId: Long,
        restoreCtId: Long?,
        authHeader: String?,
        cookieHeader: String?,
        origin: String
    ) {
        runCatching {
            if (restoreCtId != null && restoreCtId > 0L && restoreCtId != newCtId) {
                val backBody = JSONObject()
                    .put("toCtId", restoreCtId)
                    .put("fromCtId", newCtId)
                    .put("sourceName", SOURCE_NAME)
                executeJsonRequest("$prefix/table_switch", "POST", backBody.toString(), authHeader, cookieHeader, origin)
            }
            val delBody = JSONObject()
                .put("ctId", newCtId)
                .put("sourceName", SOURCE_NAME)
            executeJsonRequest("$prefix/table", "DELETE", delBody.toString(), authHeader, cookieHeader, origin)
        }
    }

    private fun executeGetRequest(
        urlString: String,
        authHeader: String?,
        cookieHeader: String?,
        origin: String
    ): Pair<Int, String> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 10000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Origin", origin)
                if (!authHeader.isNullOrBlank()) {
                    setRequestProperty("Authorization", authHeader)
                }
                if (!cookieHeader.isNullOrBlank()) {
                    setRequestProperty("Cookie", cookieHeader)
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            code to text
        } catch (t: Throwable) {
            -1 to (t.message ?: t.javaClass.simpleName)
        } finally {
            conn?.disconnect()
        }
    }

    private fun executeJsonRequest(
        urlString: String,
        method: String,
        bodyJson: String,
        authHeader: String?,
        cookieHeader: String?,
        origin: String
    ): Pair<Int, String> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 8000
                readTimeout = 10000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Origin", origin)
                if (!authHeader.isNullOrBlank()) {
                    setRequestProperty("Authorization", authHeader)
                }
                if (!cookieHeader.isNullOrBlank()) {
                    setRequestProperty("Cookie", cookieHeader)
                }
            }
            conn.outputStream.use { out ->
                out.write(bodyJson.toByteArray(Charsets.UTF_8))
                out.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            code to text
        } catch (t: Throwable) {
            -1 to (t.message ?: t.javaClass.simpleName)
        } finally {
            conn?.disconnect()
        }
    }

    private fun generateUniqueTableName(baseName: String, existingNames: Set<String>): String {
        if (baseName !in existingNames) return baseName
        var suffix = 2
        while (suffix < 100) {
            val candidate = "$baseName ($suffix)"
            if (candidate !in existingNames) return candidate
            suffix++
        }
        return "$baseName (${System.currentTimeMillis() % 10000})"
    }

    private fun parseHhMmToMinutes(hhmm: String): Int? {
        val parts = hhmm.split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    private fun writeResultLog(content: String) {
        runCatching {
            File(XIAOAI_CLOUD_IMPORT_RESULT_PATH).writeText(content, Charsets.UTF_8)
        }
    }

    private fun loadInjectedBean(classLoader: ClassLoader, beanClass: Class<*>): Any? {
        val file = File(XIAOAI_INJECTED_COURSE_PATH)
        if (!file.exists() || !file.canRead()) return null
        val mtime = file.lastModified()
        val length = file.length()
        val current = beanCache
        if (current != null && current.mtime == mtime && current.length == length) {
            return current.bean
        }
        return runCatching {
            val rawJson = file.readText(Charsets.UTF_8)
            val gsonClass = classLoader.loadClass("com.google.gson.Gson")
            val gson = gsonClass.getDeclaredConstructor().newInstance()
            val fromJson = gsonClass.getMethod("fromJson", String::class.java, Class::class.java)
            val parsed = fromJson.invoke(gson, rawJson, beanClass)
            if (parsed != null) {
                beanCache = BeanCache(mtime, length, parsed)
            }
            parsed
        }.onFailure { t ->
            logError("Failed to deserialize injected course bean: ${t.message}", t)
        }.getOrNull()
    }

    private fun logInfo(msg: String) {
        runCatching {
            Log.i(TAG, msg)
            log(Log.INFO, TAG, msg)
        }
    }

    private fun logError(msg: String, t: Throwable? = null) {
        runCatching {
            if (t != null) {
                Log.e(TAG, msg, t)
                log(Log.ERROR, TAG, msg, t)
            } else {
                Log.e(TAG, msg)
                log(Log.ERROR, TAG, msg)
            }
        }
    }

    private fun launchBridgeActivity(context: Context, mode: String) {
        runCatching {
            val intent = Intent().apply {
                component = ComponentName(MODULE_PACKAGE, BRIDGE_ACTIVITY_CLASS)
                putExtra(EXTRA_BRIDGE_MODE, mode)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure { t ->
            logError("Failed to launch bridge activity ($mode): ${t.message}", t)
        }
    }

    private fun isEffectiveEnabled(config: JSONObject, masterKey: String, subKey: String): Boolean {
        return config.optBoolean("globalEnabled", true) &&
            config.optBoolean(masterKey, true) &&
            config.optBoolean(subKey, true)
    }

    private fun writeHookStatus(
        packageName: String,
        ok: Boolean,
        partial: Boolean = false,
        error: String? = null
    ) {
        runCatching {
            val file = File("/data/data/$packageName/files/$HOOK_STATUS_FILENAME")
            val parent = file.parentFile
            parent?.mkdirs()
            val payload = if (error.isNullOrBlank()) {
                """{"ok":$ok,"partial":$partial,"ts":${System.currentTimeMillis()}}"""
            } else {
                val escaped = error.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", " ")
                """{"ok":$ok,"partial":$partial,"ts":${System.currentTimeMillis()},"error":"$escaped"}"""
            }
            val tmp = File(parent, "${file.name}.${android.os.Process.myPid()}.tmp")
            tmp.writeText(payload, Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(payload, Charsets.UTF_8)
                runCatching { tmp.delete() }
            }
        }
    }

    private fun loadHostConfig(packageName: String): JSONObject {
        val file = File("/data/data/$packageName/files/$HOOK_CONFIG_FILENAME")
        val exists = file.exists() && file.canRead()
        val mtime = if (exists) file.lastModified() else -1L
        val length = if (exists) file.length() else -1L
        val cached = hostConfigCache[packageName]
        if (cached != null && cached.exists == exists && cached.mtime == mtime && cached.length == length) {
            return cached.json
        }
        val parsed = if (exists) {
            runCatching { JSONObject(file.readText(Charsets.UTF_8)) }.getOrDefault(JSONObject())
        } else {
            JSONObject()
        }
        hostConfigCache[packageName] = HostConfigCacheEntry(exists, mtime, length, parsed)
        return parsed
    }

    companion object {
        private const val TAG = "HyperEnhancedHook"
        private const val MODULE_PACKAGE = "com.hyper.enhanced"
        private const val BRIDGE_ACTIVITY_CLASS = "com.hyper.enhanced.IcsImportActivity"
        private const val EXTRA_BRIDGE_MODE = "he_bridge_mode"
        private const val BRIDGE_MODE_CALENDAR_IMPORT = "calendar_import"
        private const val BRIDGE_MODE_CALENDAR_PRESETS = "calendar_presets"
        private const val BRIDGE_MODE_CALENDAR_EXPORT = "calendar_export"
        private const val BRIDGE_MODE_XIAOAI_IMPORT = "xiaoai_import"
        private const val BRIDGE_MODE_CLASS_ALARM_CONTROL = "class_alarm_control"
        private const val HOOK_CONFIG_FILENAME = "hyper_enhanced_hook_config.json"
        private const val HOOK_STATUS_FILENAME = "hyper_enhanced_hook_status.json"
        private const val CALENDAR_SETTINGS_ACTIVITY =
            "com.android.calendar.settings.CalendarActionbarSettingsActivity"
        private const val DESKCLOCK_SETTINGS_ACTIVITY =
            "com.android.deskclock.settings.SettingsActivity"
        private const val DESKCLOCK_ALARM_SETTINGS_ACTIVITY =
            "com.android.deskclock.settings.AlarmSettingsActivity"
        private const val PKG_XIAOAI = "com.miui.voiceassist"
        private const val PKG_CALENDAR = "com.android.calendar"
        private const val PKG_DESKCLOCK = "com.android.deskclock"
        private const val SOURCE_NAME = "course-app-miui"
        private const val XIAOAI_INJECTED_COURSE_PATH =
            "/data/data/com.miui.voiceassist/files/hyper_enhanced_course_bean.json"
        private const val XIAOAI_PENDING_CLOUD_IMPORT_PATH =
            "/data/data/com.miui.voiceassist/files/hyper_enhanced_pending_cloud_import.json"
        private const val XIAOAI_CLOUD_IMPORT_RESULT_PATH =
            "/data/data/com.miui.voiceassist/files/hyper_enhanced_cloud_import_result.txt"

        private fun buildXiaoAiSettingsPatchJs(
            reviveAcademic: Boolean,
            takeoverReminder: Boolean
        ): String = """
            (function() {
              window.__heCfg = {
                reviveAcademic: $reviveAcademic,
                takeoverReminder: $takeoverReminder
              };
              window.__hePatchXiaoAiSettings = function() {
                if (window.__heCfg.reviveAcademic) {
                  var btn = document.getElementById('ai-class-shedule-fe-setting-button-jiaoyu');
                  if (btn && btn.dataset.heBound !== '1') {
                    btn.dataset.heBound = '1';
                    var row = btn.closest('[tabindex]') || (btn.parentElement && btn.parentElement.parentElement);
                    if (row) {
                      var walker = document.createTreeWalker(row, NodeFilter.SHOW_TEXT, null, false);
                      var node;
                      while ((node = walker.nextNode())) {
                        if (node.nodeValue && node.nodeValue.indexOf('暂停维护') !== -1) {
                          node.nodeValue = '已由 HyperEnhanced 接管：支持 .ics 课表导入';
                        }
                      }
                    }
                    btn.addEventListener('click', function(e) {
                      if (!window.__heCfg || !window.__heCfg.reviveAcademic) return;
                      e.preventDefault();
                      e.stopImmediatePropagation();
                      if (window.HyperEnhancedBridge && typeof window.HyperEnhancedBridge.openIcsImport === 'function') {
                        window.HyperEnhancedBridge.openIcsImport();
                      }
                    }, true);
                  }
                }
                if (window.__heCfg.takeoverReminder) {
                  var reminderRow = document.querySelector('[tabindex="20"]');
                  if (!reminderRow || (reminderRow.textContent || '').indexOf('课程提醒') === -1) {
                    reminderRow = null;
                    if (location.href.indexOf('setting') !== -1 || document.getElementById('ai-class-shedule-fe-setting-button-jiaoyu')) {
                      var allNodes = document.querySelectorAll('div, span, p');
                      for (var i = 0; i < allNodes.length; i++) {
                        var el = allNodes[i];
                        if (el.childElementCount === 0 && (el.textContent || '').trim() === '课程提醒') {
                          var candidate = el.closest('[tabindex]') || (el.parentElement && el.parentElement.parentElement) || el.parentElement;
                          if (candidate && (candidate.textContent || '').indexOf('提醒') !== -1) {
                            reminderRow = candidate;
                            break;
                          }
                        }
                      }
                    }
                  }
                  if (reminderRow && reminderRow.dataset.heReminderBound !== '1') {
                    reminderRow.dataset.heReminderBound = '1';
                    var rWalker = document.createTreeWalker(reminderRow, NodeFilter.SHOW_TEXT, null, false);
                    var rNode;
                    while ((rNode = rWalker.nextNode())) {
                      if (rNode.nodeValue && rNode.nodeValue.indexOf('课前提醒') !== -1) {
                        rNode.nodeValue = '已由 HyperEnhanced 接管：智能起床闹钟与上课倒计时';
                      }
                    }
                    reminderRow.addEventListener('click', function(e) {
                      if (!window.__heCfg || !window.__heCfg.takeoverReminder) return;
                      e.preventDefault();
                      e.stopImmediatePropagation();
                      if (window.HyperEnhancedBridge && typeof window.HyperEnhancedBridge.openCourseAlarmControl === 'function') {
                        window.HyperEnhancedBridge.openCourseAlarmControl();
                      }
                    }, true);
                  }
                }
              };
              window.__hePatchXiaoAiSettings();
              if (!window.__heSettingsObsInstalled) {
                window.__heSettingsObsInstalled = true;
                var timer = null;
                var obs = new MutationObserver(function() {
                  if (timer) return;
                  timer = setTimeout(function() {
                    timer = null;
                    if (typeof window.__hePatchXiaoAiSettings === 'function') window.__hePatchXiaoAiSettings();
                  }, 120);
                });
                var root = document.documentElement || document.body;
                if (root) obs.observe(root, { childList: true, subtree: true });
              }
            })();
        """.trimIndent()
    }
}
