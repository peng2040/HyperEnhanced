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
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.lang.ref.WeakReference
import java.lang.reflect.Proxy
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

class HyperEnhancedHookEntry : XposedModule() {

    private val hookedWebViewClients = ConcurrentHashMap.newKeySet<String>()
    private val bridgedWebViews = ConcurrentHashMap.newKeySet<Int>()
    private val cloudImportLock = Any()

    @Volatile
    private var lastXiaoAiWebView: WeakReference<WebView>? = null

    @Volatile
    private var cachedFileMtime: Long = -1L

    @Volatile
    private var cachedBean: Any? = null

    override fun onModuleLoaded(param: XposedModuleInterface.ModuleLoadedParam) {
        runCatching {
            super.onModuleLoaded(param)
        }
    }

    override fun onPackageReady(param: XposedModuleInterface.PackageReadyParam) {
        if (!param.isFirstPackage) return
        when (param.packageName) {
            PKG_XIAOAI -> installXiaoAiHooks(param.classLoader)
            PKG_CALENDAR -> installCalendarHooks(param.classLoader)
            PKG_DESKCLOCK -> installDeskClockHooks(param.classLoader)
        }
    }

    // region Xiaomi DeskClock Settings Hooks

    private fun installDeskClockHooks(classLoader: ClassLoader) {
        logInfo("Installing HyperEnhanced hooks in $PKG_DESKCLOCK")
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
                        Handler(Looper.getMainLooper()).postDelayed({
                            runCatching {
                                injectIntoDeskClockSettingsActivity(classLoader, activity)
                            }.onFailure { t ->
                                logError("DeskClock settings injection failed ($actName): ${t.message}", t)
                            }
                        }, 350L)
                    }
                    result
                }
                logInfo("Hooked $actName.onCreate")
            }.onFailure { t ->
                logError("Failed to hook $actName.onCreate: ${t.message}", t)
            }
        }
    }

    private fun injectIntoDeskClockSettingsActivity(classLoader: ClassLoader, activity: Activity) {
        val config = loadHostConfig(PKG_DESKCLOCK)
        if (!config.optBoolean("deskClockInjectAlarmControl", true)) return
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
        logInfo("Installing HyperEnhanced hooks in $PKG_CALENDAR")
        runCatching {
            val actClass = classLoader.loadClass(CALENDAR_SETTINGS_ACTIVITY)
            val onCreateMethod = actClass.getDeclaredMethod("onCreate", android.os.Bundle::class.java)
            hook(onCreateMethod).intercept { chain ->
                val result = chain.proceed()
                val activity = chain.thisObject as? Activity
                if (activity != null) {
                    Handler(Looper.getMainLooper()).postDelayed({
                        runCatching {
                            injectIntoCalendarSettingsActivity(classLoader, activity)
                        }.onFailure { t ->
                            logError("Calendar settings injection failed: ${t.message}", t)
                        }
                    }, 350L)
                }
                result
            }
            logInfo("Hooked $CALENDAR_SETTINGS_ACTIVITY.onCreate")
        }.onFailure { t ->
            logError("Failed to hook $CALENDAR_SETTINGS_ACTIVITY.onCreate: ${t.message}", t)
        }
    }

    private fun injectIntoCalendarSettingsActivity(classLoader: ClassLoader, activity: Activity) {
        val config = loadHostConfig(PKG_CALENDAR)
        val injectImport = config.optBoolean("calendarInjectIcsImport", true)
        val injectPresets = config.optBoolean("calendarInjectPresets", true)
        val injectExport = config.optBoolean("calendarInjectExport", true)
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
                if (after > before || res.getOrNull() == true) {
                    addPrefMethod = m
                    break
                }
            }
        }
        if (addPrefMethod == null) return
        addPrefMethod.isAccessible = true

        // Resolve Preference.setKey(String): NEVER match setDependency(String) / setFragment(String)
        val setKeyMethod = prefClass.declaredMethods.firstOrNull { m ->
            m.name == "setKey" &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0] == String::class.java &&
                m.returnType == Void.TYPE
        }?.apply { isAccessible = true } ?: run {
            val keyField = prefClass.declaredFields.firstOrNull { it.name == "mKey" }
                ?: prefClass.declaredFields.firstOrNull { it.type == String::class.java }
            keyField?.isAccessible = true
            prefClass.declaredMethods.firstOrNull { m ->
                if (!java.lang.reflect.Modifier.isPublic(m.modifiers)) return@firstOrNull false
                if (m.parameterTypes.size != 1 || m.parameterTypes[0] != String::class.java || m.returnType != Void.TYPE) {
                    return@firstOrNull false
                }
                if (m.name == "setDependency" || m.name == "setFragment") return@firstOrNull false
                m.isAccessible = true
                val p = instantiatePreference(prefClass, prefContext) ?: return@firstOrNull false
                runCatching { m.invoke(p, "__he_key_probe__") }
                keyField != null && runCatching { keyField.get(p) == "__he_key_probe__" }.getOrDefault(false)
            }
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

        val category = instantiatePreference(prefCategoryClass, prefContext) ?: return
        setKeyMethod?.invoke(category, categoryKey)
        setTitleMethod?.invoke(category, categoryTitle)
        setOrderMethod?.invoke(category, -100)
        addPrefMethod.invoke(screen, category)

        for (item in items) {
            val pref = instantiatePreference(itemPrefClass, prefContext) ?: continue
            setKeyMethod?.invoke(pref, item.key)
            setTitleMethod?.invoke(pref, item.title)
            setSummaryMethod?.invoke(pref, item.summary)
            setOrderMethod?.invoke(pref, item.order)
            if (onClickInterface != null && setOnClickMethod != null) {
                val clickMethodName = onClickInterface.declaredMethods[0].name
                val listener = Proxy.newProxyInstance(
                    classLoader,
                    arrayOf(onClickInterface)
                ) { _, method, _ ->
                    if (method.name == clickMethodName) {
                        launchBridgeActivity(activity, item.bridgeMode)
                        true
                    } else {
                        false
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
        val visited = HashSet<Int>()
        val queue = ArrayDeque<Pair<Any, Int>>()
        queue.add(activity to 0)
        var scanned = 0

        while (queue.isNotEmpty() && scanned < 600) {
            val (obj, depth) = queue.removeFirst()
            val id = System.identityHashCode(obj)
            if (!visited.add(id)) continue
            scanned++
            if (prefScreenClass.isInstance(obj)) return obj
            if (depth >= 6) continue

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

    private fun installXiaoAiHooks(classLoader: ClassLoader) {
        logInfo("Installing HyperEnhanced hooks in $PKG_XIAOAI")
        installCourseBeanHooks(classLoader)
        installXiaoAiWebViewHooks()
        installXiaoAiResumeReloadHook()
    }

    private fun installXiaoAiResumeReloadHook() {
        runCatching {
            val onResumeMethod = Activity::class.java.getDeclaredMethod("onResume")
            hook(onResumeMethod).intercept { chain ->
                val res = chain.proceed()
                val act = chain.thisObject as? Activity
                if (act != null && act.javaClass.name.contains("AiWebActivity")) {
                    val pendingFile = File(XIAOAI_PENDING_CLOUD_IMPORT_PATH)
                    val wv = lastXiaoAiWebView?.get()
                    if (pendingFile.exists() && wv != null) {
                        Handler(Looper.getMainLooper()).postDelayed({
                            runCatching {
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

    private fun installCourseBeanHooks(classLoader: ClassLoader) {
        runCatching {
            val beanClass = classLoader.loadClass("com.miui.voiceassist.data.entities.CourseBeanEntity")
            val getDataMethod = beanClass.getDeclaredMethod("getData")
            val getCodeMethod = beanClass.getDeclaredMethod("getCode")

            hook(getCodeMethod).intercept { chain ->
                val injected = loadInjectedBean(classLoader, beanClass)
                if (injected != null) 0 else chain.proceed()
            }

            hook(getDataMethod).intercept { chain ->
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
        }.onFailure { t ->
            logError("Failed to hook CourseBeanEntity: ${t.message}", t)
        }
    }

    private fun installXiaoAiWebViewHooks() {
        hookWebViewClientClass(WebViewClient::class.java)
        runCatching {
            val setClientMethod = WebView::class.java.getDeclaredMethod(
                "setWebViewClient",
                WebViewClient::class.java
            )
            hook(setClientMethod).intercept { chain ->
                val webView = chain.thisObject as? WebView
                val client = chain.getArg(0) as? WebViewClient
                if (webView != null) {
                    ensureXiaoAiJsBridge(webView)
                }
                if (client != null) {
                    hookWebViewClientClass(client.javaClass)
                }
                chain.proceed()
            }
            logInfo("Hooked WebView.setWebViewClient successfully")
        }.onFailure { t ->
            logError("Failed to hook WebView.setWebViewClient: ${t.message}", t)
        }
    }

    private fun ensureXiaoAiJsBridge(webView: WebView) {
        val id = System.identityHashCode(webView)
        if (!bridgedWebViews.add(id)) return
        runCatching {
            webView.addJavascriptInterface(XiaoAiJsBridge(WeakReference(webView)), "HyperEnhancedBridge")
            logInfo("Registered HyperEnhancedBridge JavascriptInterface on WebView#$id")
        }.onFailure { t ->
            logError("Failed to register JavascriptInterface: ${t.message}", t)
        }
    }

    private inner class XiaoAiJsBridge(private val webViewRef: WeakReference<WebView>) {
        @JavascriptInterface
        fun openIcsImport() {
            Handler(Looper.getMainLooper()).post {
                val ctx = webViewRef.get()?.context ?: return@post
                launchBridgeActivity(ctx, BRIDGE_MODE_XIAOAI_IMPORT)
            }
        }

        @JavascriptInterface
        fun openCourseAlarmControl() {
            Handler(Looper.getMainLooper()).post {
                val ctx = webViewRef.get()?.context ?: return@post
                launchBridgeActivity(ctx, BRIDGE_MODE_CLASS_ALARM_CONTROL)
            }
        }
    }

    private fun hookWebViewClientClass(clientClass: Class<*>) {
        val className = clientClass.name
        if (!hookedWebViewClients.add(className)) return
        findShouldInterceptRequest(clientClass)?.let { targetMethod ->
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
                logInfo("Hooked $className.shouldInterceptRequest")
            }.onFailure { t ->
                logError("Failed to hook $className.shouldInterceptRequest: ${t.message}", t)
            }
        }

        findOnPageFinished(clientClass)?.let { pageFinishedMethod ->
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
                logInfo("Hooked $className.onPageFinished")
            }.onFailure { t ->
                logError("Failed to hook $className.onPageFinished: ${t.message}", t)
            }
        }
    }

    private fun scheduleAcademicImportPatch(webView: WebView) {
        val config = loadHostConfig(PKG_XIAOAI)
        val reviveAcademic = config.optBoolean("xiaoAiReviveAcademicImport", true)
        val takeoverReminder = config.optBoolean("xiaoAiTakeoverCourseReminder", true)
        if (!reviveAcademic && !takeoverReminder) return
        val script = buildXiaoAiSettingsPatchJs(
            reviveAcademic = reviveAcademic,
            takeoverReminder = takeoverReminder
        )
        Handler(Looper.getMainLooper()).postDelayed({
            runCatching {
                ensureXiaoAiJsBridge(webView)
                webView.evaluateJavascript(script, null)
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
        val uri = request.url ?: return
        val path = uri.path.orEmpty()
        if (!path.contains("/course-multi-auth/") && !path.contains("/course-multi/")) return

        val pendingFile = File(XIAOAI_PENDING_CLOUD_IMPORT_PATH)
        if (!pendingFile.exists() || !pendingFile.canRead()) return

        synchronized(cloudImportLock) {
            if (!pendingFile.exists() || !pendingFile.canRead()) return
            logInfo("Detected XiaoAi course API ($path), starting cloud multi-table import")
            performCloudMultiTableImport(uri, request.requestHeaders.orEmpty(), pendingFile)
        }
    }

    private fun performCloudMultiTableImport(
        uri: Uri,
        requestHeaders: Map<String, String>,
        pendingFile: File
    ) {
        val report = StringBuilder()
        report.appendLine("triggerUri=$uri")
        val scheme = uri.scheme ?: "https"
        val host = uri.host ?: return
        val path = uri.path.orEmpty()
        val apiSegment = if (path.contains("/course-multi-auth/")) "/course-multi-auth" else "/course-multi"
        val prefix = "$scheme://$host$apiSegment"
        val authHeader = requestHeaders.entries
            .firstOrNull { it.key.equals("Authorization", ignoreCase = true) }
            ?.value
            ?.takeIf { it.isNotBlank() }
        val cookieHeader = runCatching {
            CookieManager.getInstance().getCookie(uri.toString())
        }.getOrNull()?.takeIf { it.isNotBlank() }

        report.appendLine("prefix=$prefix hasAuth=${authHeader != null} hasCookie=${cookieHeader != null}")

        val rawJson = pendingFile.readText(Charsets.UTF_8)
        val root = JSONObject(rawJson)
        val dataObj = root.optJSONObject("data") ?: run {
            report.appendLine("ERROR: missing data object in pending json")
            writeResultLog(report.toString())
            return
        }
        val tableName = dataObj.optString("name", "导入课程表").ifBlank { "导入课程表" }
        val targetExistingTable = root.optBoolean("targetExistingTable", false)
        val coursesArray = dataObj.optJSONArray("courses") ?: JSONArray()
        val settingObj = dataObj.optJSONObject("setting") ?: JSONObject()

        // Step 0: Query existing tables to discover active ctId and check if target table already exists
        val step0 = executeGetRequest(
            urlString = "$prefix/tables?sourceName=$SOURCE_NAME",
            authHeader = authHeader,
            cookieHeader = cookieHeader,
            origin = "$scheme://$host"
        )
        report.appendLine("step0 GET /tables code=${step0.first} body=${step0.second.take(400)}")
        val existingNames = mutableSetOf<String>()
        val existingByName = mutableMapOf<String, Long>()
        val oldCurrentCtId = runCatching {
            val tablesArr = JSONObject(step0.second).optJSONArray("data") ?: return@runCatching null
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
        var resolvedTableName = tableName
        val matchedExistingId = existingByName[tableName]

        // Reuse matching existing table if explicitly requested OR if it currently has 0 courses
        if (matchedExistingId != null && matchedExistingId > 0L) {
            val probeExisting = executeGetRequest(
                urlString = "$prefix/table?ctId=$matchedExistingId&sourceName=$SOURCE_NAME",
                authHeader = authHeader,
                cookieHeader = cookieHeader,
                origin = "$scheme://$host"
            )
            val existingCourses = runCatching {
                JSONObject(probeExisting.second).optJSONObject("data")?.optJSONArray("courses")
            }.getOrNull()
            val existingCourseCount = existingCourses?.length() ?: 0
            report.appendLine("matchedExisting ctId=$matchedExistingId existingCourses=$existingCourseCount targetExisting=$targetExistingTable")
            if (targetExistingTable || existingCourseCount == 0) {
                targetCtId = matchedExistingId
                if (existingCourseCount > 0 && existingCourses != null) {
                    var deleted = 0
                    for (i in 0 until existingCourses.length()) {
                        val cid = existingCourses.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() } ?: continue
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
                    report.appendLine("cleared stale courses in existing table: deleted=$deleted/$existingCourseCount")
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
                return
            }
            targetCtId = newCtId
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
        } else {
            report.appendLine("step2 table already active ctId=$targetCtId")
        }

        // Step 3: Batch upload courses into the active target table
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
            writeResultLog(report.toString())
            return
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

        // Step 4b: Update semester start, total weeks, segment counts (morning/afternoon+noon/night), and section times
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
                val sMin = parseHhMmToMinutes(sectionsArr.optJSONObject(i)?.optString("s").orEmpty())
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

        // Cleanup pending & local fallback so both fullscreen page and widget read real cloud data
        runCatching { pendingFile.delete() }
        runCatching { File(XIAOAI_INJECTED_COURSE_PATH).delete() }
        cachedBean = null
        cachedFileMtime = -1L
        report.appendLine("SUCCESS: cloud table ready ctId=$targetCtId name=$resolvedTableName")
        writeResultLog(report.toString())
        logInfo("Cloud multi-table import completed! ctId=$targetCtId name=$resolvedTableName")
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

    private fun parseHhMmToMinutes(hhmm: String): Int {
        val parts = hhmm.split(":")
        if (parts.size != 2) return 0
        val h = parts[0].toIntOrNull() ?: 0
        val m = parts[1].toIntOrNull() ?: 0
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
        if (mtime == cachedFileMtime && cachedBean != null) {
            return cachedBean
        }
        return runCatching {
            val rawJson = file.readText(Charsets.UTF_8)
            val gsonClass = classLoader.loadClass("com.google.gson.Gson")
            val gson = gsonClass.getDeclaredConstructor().newInstance()
            val fromJson = gsonClass.getMethod("fromJson", String::class.java, Class::class.java)
            val parsed = fromJson.invoke(gson, rawJson, beanClass)
            if (parsed != null) {
                cachedFileMtime = mtime
                cachedBean = parsed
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

    private fun logError(msg: String, t: Throwable) {
        runCatching {
            Log.e(TAG, msg, t)
            log(Log.ERROR, TAG, msg, t)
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

    private fun loadHostConfig(packageName: String): JSONObject {
        val file = File("/data/data/$packageName/files/$HOOK_CONFIG_FILENAME")
        if (!file.exists() || !file.canRead()) return JSONObject()
        return runCatching {
            JSONObject(file.readText(Charsets.UTF_8))
        }.getOrDefault(JSONObject())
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
                var obs = new MutationObserver(function() {
                  if (typeof window.__hePatchXiaoAiSettings === 'function') window.__hePatchXiaoAiSettings();
                });
                var root = document.documentElement || document.body;
                if (root) obs.observe(root, { childList: true, subtree: true });
              }
            })();
        """.trimIndent()
    }
}
