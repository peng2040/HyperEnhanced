package com.hyper.enhanced.xiaoai.hook

import android.app.Activity
import android.app.Application
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.hyper.enhanced.contract.BridgeRoute
import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.hookkit.FeatureHookPlugin
import com.hyper.enhanced.hookkit.HookRuntimeContext
import com.hyper.enhanced.hookkit.NativePreferenceInjector
import com.hyper.enhanced.hookkit.SafeHookGuard
import com.hyper.enhanced.hookkit.ThreeLayerGate
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.net.HttpURLConnection
import java.net.URI
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * XiaoAi course schedule WebView/cloud-import plugin + custom music source routing plugin.
 * Has zero dependency on `:features:xiaoai:domain` or `:core:root`.
 */
class XiaoAiHookPlugin : FeatureHookPlugin {
    override val pluginId: String = PLUGIN_ID
    override val targetPackages: Set<String> = setOf(PKG_XIAOAI)

    private data class BeanCache(val mtime: Long, val length: Long, val bean: Any)

    private val hookedWebViewMethods = ConcurrentHashMap.newKeySet<String>()
    private val bridgedWebViews = Collections.synchronizedMap(WeakHashMap<WebView, Boolean>())
    private val cloudImportLock = Any()
    private val cloudImportRunning = AtomicBoolean(false)
    private val beanRefreshRunning = AtomicBoolean(false)
    private val lastBeanCheckAtMs = AtomicLong(0L)
    private val cloudImportExecutor by lazy {
        Executors.newSingleThreadExecutor { r ->
            Thread(r, "he-xiaoai-cloud-import").apply {
                isDaemon = true
                priority = Thread.MIN_PRIORITY
            }
        }
    }
    private val pendingFailCounts = ConcurrentHashMap<String, Int>()
    private val consumedPendingSignatures = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var lastXiaoAiWebView: WeakReference<WebView>? = null

    @Volatile
    private var beanCache: BeanCache? = null

    @Volatile
    private var cachedCourseDataField: Field? = null

    @Volatile
    private var cachedGsonInstance: Any? = null

    @Volatile
    private var cachedGsonFromJson: Method? = null

    @Volatile
    private var initAttemptedBeforeMusic: Int = 0

    @Volatile
    private var initSucceededBeforeMusic: Int = 0

    @Volatile
    private var initErrorsBeforeMusic: List<String> = emptyList()

    @Volatile
    private var lastInitCostMs: Long = 0L

    @Volatile
    private var musicCoordinator: XiaoAiMusicSourceHookCoordinator? = null

    private fun getOrCreateMusicCoordinator(context: HookRuntimeContext): XiaoAiMusicSourceHookCoordinator {
        musicCoordinator?.let { return it }
        synchronized(this) {
            musicCoordinator?.let { return it }
            return XiaoAiMusicSourceHookCoordinator(
                module = context.module,
                loadConfig = {
                    context.configStore.getHostConfigSnapshot(
                        PKG_XIAOAI,
                        allowBlockingColdLoad = false
                    )
                },
                isEffectiveEnabled = { cfg, master, sub -> ThreeLayerGate.isEnabled(cfg, master, sub) },
                logInfo = { msg -> logInfo(context.module, msg) },
                logError = { msg, tr -> logError(context.module, msg, tr) },
                onAsyncSummaryUpdated = { musicSummary ->
                    val totalAttempted = initAttemptedBeforeMusic + musicSummary.attempted
                    val totalSucceeded = initSucceededBeforeMusic + musicSummary.succeeded
                    val combinedErrors = initErrorsBeforeMusic + musicSummary.errors
                    val state = resolveHealthState(totalAttempted, totalSucceeded, musicSummary.asyncResolutionPending)
                    val err = combinedErrors.takeIf { it.isNotEmpty() }?.joinToString("；")
                    writeStatus(context, state, err, lastInitCostMs)
                }
            ).also { musicCoordinator = it }
        }
    }

    override fun onPackageReady(context: HookRuntimeContext) {
        val param = context.packageReadyParam ?: return
        if (!param.isFirstPackage || param.packageName != PKG_XIAOAI) return

        val processName = runCatching { Application.getProcessName() }.getOrNull()
        if (!processName.isNullOrBlank() && processName != PKG_XIAOAI) {
            logInfo(context.module, "Skipping XiaoAi hooks in secondary process: $processName")
            return
        }

        val initStartNs = System.nanoTime()
        SafeHookGuard.bindUnitStatus(
            unitId = UNIT_ID,
            packageName = PKG_XIAOAI,
            statusWriter = context.statusWriter,
            deviceProtected = false,
            degradedState = HookHealthState.PARTIAL
        )

        val config = context.configStore.preloadHostConfig(PKG_XIAOAI)
        val reviveAcademic = ThreeLayerGate.isEnabled(config, KEY_MASTER, KEY_REVIVE_ACADEMIC)
        val takeoverReminder = ThreeLayerGate.isEnabled(config, KEY_MASTER, KEY_TAKEOVER_REMINDER)
        val hideMusicAds = ThreeLayerGate.isEnabled(config, KEY_MASTER, KEY_HIDE_MUSIC_ADS)
        val customMusicSources = ThreeLayerGate.isEnabled(config, KEY_MASTER, KEY_CUSTOM_MUSIC_SOURCES)
        if (!reviveAcademic && !takeoverReminder && !hideMusicAds && !customMusicSources) {
            logInfo(context.module, "XiaoAi hooks disabled by config, skipping registration")
            val costMs = ((System.nanoTime() - initStartNs) / 1_000_000L).coerceAtLeast(0L)
            lastInitCostMs = costMs
            SafeHookGuard.recordInitCost(UNIT_ID, costMs)
            writeStatus(context, HookHealthState.OK, error = null, initCostMs = costMs)
            return
        }

        logInfo(
            context.module,
            "Installing HyperEnhanced hooks in $PKG_XIAOAI " +
                "(reviveAcademic=$reviveAcademic, takeoverReminder=$takeoverReminder, " +
                "hideMusicAds=$hideMusicAds, customMusicSources=$customMusicSources)"
        )

        var attempted = 0
        var succeeded = 0
        val errors = ArrayList<String>()

        if (reviveAcademic) {
            installXiaoAiResumeReloadHook(context)
            attempted++
            val (courseOk, courseErr) = installCourseBeanHooks(context, param.classLoader)
            if (courseOk) {
                succeeded++
            } else {
                errors.add("CourseBean 注入失败：${courseErr ?: "未知原因"}")
            }
        }
        if (reviveAcademic || takeoverReminder) {
            attempted++
            val (webViewOk, webViewErr) = installXiaoAiWebViewHooks(context)
            if (webViewOk) {
                succeeded++
            } else {
                errors.add("WebView 注入失败：${webViewErr ?: "未知原因"}")
            }
        }

        initAttemptedBeforeMusic = attempted
        initSucceededBeforeMusic = succeeded
        initErrorsBeforeMusic = errors.toList()

        var asyncPending = false
        if (hideMusicAds || customMusicSources) {
            val musicSummary = getOrCreateMusicCoordinator(context).install(param, config)
            attempted += musicSummary.attempted
            succeeded += musicSummary.succeeded
            errors.addAll(musicSummary.errors)
            asyncPending = musicSummary.asyncResolutionPending
        }

        val costMs = ((System.nanoTime() - initStartNs) / 1_000_000L).coerceAtLeast(0L)
        lastInitCostMs = costMs
        SafeHookGuard.recordInitCost(UNIT_ID, costMs)

        val state = resolveHealthState(attempted, succeeded, asyncPending)
        val err = errors.takeIf { it.isNotEmpty() }?.joinToString("；")
        writeStatus(context, state, err, initCostMs = costMs)
    }

    private fun resolveHealthState(
        attempted: Int,
        succeeded: Int,
        asyncPending: Boolean
    ): HookHealthState = when {
        attempted == 0 && !asyncPending -> HookHealthState.OK
        succeeded == 0 && !asyncPending -> HookHealthState.FAILED
        asyncPending || succeeded < attempted -> HookHealthState.PARTIAL
        else -> HookHealthState.OK
    }

    private fun installXiaoAiResumeReloadHook(context: HookRuntimeContext) {
        runCatching {
            val onResumeMethod = Activity::class.java.getDeclaredMethod("onResume")
            context.module.hook(onResumeMethod).intercept { chain ->
                SafeHookGuard.guardCall(
                    unitId = UNIT_ID,
                    tag = TAG,
                    actionName = "XiaoAi.Activity.onResume",
                    bypass = { chain.proceed() }
                ) {
                    val res = chain.proceed()
                    val act = chain.thisObject as? Activity
                    if (act != null && act.javaClass.name.contains("AiWebActivity")) {
                        val latest = context.configStore.getHostConfigSnapshot(
                            PKG_XIAOAI,
                            allowBlockingColdLoad = false
                        )
                        if (!ThreeLayerGate.isEnabled(latest, KEY_MASTER, KEY_REVIVE_ACADEMIC)) {
                            return@guardCall res
                        }
                        val wvRef = lastXiaoAiWebView
                        if (wvRef?.get() != null) {
                            val actRef = WeakReference(act)
                            // Move File.exists() disk check off main thread onto daemon executor
                            cloudImportExecutor.execute {
                                val pendingExists = runCatching {
                                    File(XIAOAI_PENDING_CLOUD_IMPORT_PATH).exists()
                                }.getOrDefault(false)
                                if (!pendingExists) return@execute
                                Handler(Looper.getMainLooper()).postDelayed({
                                    runCatching {
                                        val a = actRef.get() ?: return@postDelayed
                                        val wv = wvRef.get() ?: return@postDelayed
                                        if (a.isFinishing || a.isDestroyed || !wv.isAttachedToWindow) return@postDelayed
                                        logInfo(context.module, "Pending cloud import detected on AiWebActivity resume; reloading WebView")
                                        wv.reload()
                                    }
                                }, 250L)
                            }
                        }
                    }
                    res
                }
            }
        }.onFailure { t ->
            logError(context.module, "Failed to hook AiWebActivity onResume: ${t.message}", t)
        }
    }

    private fun installCourseBeanHooks(
        context: HookRuntimeContext,
        classLoader: ClassLoader
    ): Pair<Boolean, String?> {
        return runCatching {
            val beanClass = classLoader.loadClass("com.miui.voiceassist.data.entities.CourseBeanEntity")
            val getDataMethod = beanClass.getDeclaredMethod("getData")
            val getCodeMethod = beanClass.getDeclaredMethod("getCode")
            cachedCourseDataField = runCatching {
                beanClass.getDeclaredField("data").apply { isAccessible = true }
            }.getOrNull()

            // Pre-load injected course bean asynchronously on daemon thread so hot callbacks do zero disk I/O
            scheduleAsyncBeanRefresh(context.module, classLoader, beanClass, force = true)

            context.module.hook(getCodeMethod).intercept { chain ->
                SafeHookGuard.guardCall(
                    unitId = UNIT_ID,
                    tag = TAG,
                    actionName = "XiaoAi.CourseBean.getCode",
                    bypass = { chain.proceed() }
                ) {
                    val latest = context.configStore.getHostConfigSnapshot(
                        PKG_XIAOAI,
                        allowBlockingColdLoad = false
                    )
                    if (!ThreeLayerGate.isEnabled(latest, KEY_MASTER, KEY_REVIVE_ACADEMIC)) {
                        return@guardCall chain.proceed()
                    }
                    scheduleAsyncBeanRefresh(context.module, classLoader, beanClass, force = false)
                    val injected = beanCache?.bean
                    if (injected != null) 0 else chain.proceed()
                }
            }

            context.module.hook(getDataMethod).intercept { chain ->
                SafeHookGuard.guardCall(
                    unitId = UNIT_ID,
                    tag = TAG,
                    actionName = "XiaoAi.CourseBean.getData",
                    bypass = { chain.proceed() }
                ) {
                    val latest = context.configStore.getHostConfigSnapshot(
                        PKG_XIAOAI,
                        allowBlockingColdLoad = false
                    )
                    if (!ThreeLayerGate.isEnabled(latest, KEY_MASTER, KEY_REVIVE_ACADEMIC)) {
                        return@guardCall chain.proceed()
                    }
                    scheduleAsyncBeanRefresh(context.module, classLoader, beanClass, force = false)
                    val injected = beanCache?.bean
                    if (injected != null) {
                        val dataField = runCatching {
                            cachedCourseDataField?.get(injected)
                        }.getOrNull()
                        if (dataField != null) {
                            return@guardCall dataField
                        }
                    }
                    chain.proceed()
                }
            }
            logInfo(context.module, "Hooked CourseBeanEntity successfully")
            true to null
        }.getOrElse { t ->
            logError(context.module, "Failed to hook CourseBeanEntity: ${t.message}", t)
            false to (t.message ?: t.javaClass.simpleName)
        }
    }

    private fun installXiaoAiWebViewHooks(context: HookRuntimeContext): Pair<Boolean, String?> {
        hookWebViewClientClass(context, WebViewClient::class.java)
        return runCatching {
            val setClientMethod = WebView::class.java.getDeclaredMethod(
                "setWebViewClient",
                WebViewClient::class.java
            )
            context.module.hook(setClientMethod).intercept { chain ->
                SafeHookGuard.guardCall(
                    unitId = UNIT_ID,
                    tag = TAG,
                    actionName = "XiaoAi.WebView.setWebViewClient",
                    bypass = { chain.proceed() }
                ) {
                    val webView = chain.thisObject as? WebView
                    val client = chain.getArg(0) as? WebViewClient
                    if (webView != null) {
                        val cfg = context.configStore.getHostConfigSnapshot(
                            PKG_XIAOAI,
                            allowBlockingColdLoad = false
                        )
                        val anyEnabled = ThreeLayerGate.isEnabled(cfg, KEY_MASTER, KEY_REVIVE_ACADEMIC) ||
                            ThreeLayerGate.isEnabled(cfg, KEY_MASTER, KEY_TAKEOVER_REMINDER)
                        if (anyEnabled) {
                            ensureXiaoAiJsBridge(context, webView)
                        }
                    }
                    if (client != null) {
                        hookWebViewClientClass(context, client.javaClass)
                    }
                    chain.proceed()
                }
            }
            logInfo(context.module, "Hooked WebView.setWebViewClient successfully")
            true to null
        }.getOrElse { t ->
            logError(context.module, "Failed to hook WebView.setWebViewClient: ${t.message}", t)
            false to (t.message ?: t.javaClass.simpleName)
        }
    }

    private fun ensureXiaoAiJsBridge(context: HookRuntimeContext, webView: WebView) {
        synchronized(bridgedWebViews) {
            if (bridgedWebViews.containsKey(webView)) return
            runCatching {
                webView.addJavascriptInterface(
                    XiaoAiJsBridge(context, WeakReference(webView)),
                    JS_BRIDGE_NAME
                )
                bridgedWebViews[webView] = true
                logInfo(
                    context.module,
                    "Registered $JS_BRIDGE_NAME JavascriptInterface on WebView#${System.identityHashCode(webView)}"
                )
            }.onFailure { t ->
                logError(context.module, "Failed to register JavascriptInterface: ${t.message}", t)
            }
        }
    }

    private inner class XiaoAiJsBridge(
        private val context: HookRuntimeContext,
        private val webViewRef: WeakReference<WebView>
    ) {
        @JavascriptInterface
        fun openIcsImport() {
            Handler(Looper.getMainLooper()).post {
                val wv = webViewRef.get() ?: return@post
                if (!isTrustedXiaoAiScheduleUrl(wv.url)) return@post
                val cfg = context.configStore.getHostConfigSnapshot(
                    PKG_XIAOAI,
                    allowBlockingColdLoad = false
                )
                if (!ThreeLayerGate.isEnabled(cfg, KEY_MASTER, KEY_REVIVE_ACADEMIC)) return@post
                NativePreferenceInjector.launchBridgeActivity(wv.context, BridgeRoute.MODE_XIAOAI_IMPORT)
            }
        }

        @JavascriptInterface
        fun openCourseAlarmControl() {
            Handler(Looper.getMainLooper()).post {
                val wv = webViewRef.get() ?: return@post
                if (!isTrustedXiaoAiScheduleUrl(wv.url)) return@post
                val cfg = context.configStore.getHostConfigSnapshot(
                    PKG_XIAOAI,
                    allowBlockingColdLoad = false
                )
                if (!ThreeLayerGate.isEnabled(cfg, KEY_MASTER, KEY_TAKEOVER_REMINDER)) return@post
                NativePreferenceInjector.launchBridgeActivity(wv.context, BridgeRoute.MODE_CLASS_ALARM_CONTROL)
            }
        }
    }

    private fun hookWebViewClientClass(context: HookRuntimeContext, clientClass: Class<*>) {
        findShouldInterceptRequest(clientClass)?.let { targetMethod ->
            val key = "${targetMethod.declaringClass.name}#${targetMethod.name}"
            if (hookedWebViewMethods.add(key)) {
                runCatching {
                    context.module.hook(targetMethod).intercept { chain ->
                        SafeHookGuard.guardCall(
                            unitId = UNIT_ID,
                            tag = TAG,
                            actionName = "XiaoAi.WebView.shouldInterceptRequest",
                            bypass = { chain.proceed() }
                        ) {
                            val webView = chain.getArg(0) as? WebView
                            val request = chain.getArg(1) as? WebResourceRequest
                            if (request != null) {
                                val urlStr = request.url?.toString().orEmpty()
                                if (webView != null && (urlStr.contains("ai-schedule") || urlStr.contains("course-multi") || urlStr.contains("p__settings__index"))) {
                                    lastXiaoAiWebView = WeakReference(webView)
                                    if (urlStr.contains("p__settings__index")) {
                                        scheduleAcademicImportPatch(context, webView)
                                    }
                                }
                                runCatching {
                                    maybeTriggerCloudImport(context, request)
                                }.onFailure { t ->
                                    logError(context.module, "Cloud import check failed: ${t.message}", t)
                                }
                            }
                            chain.proceed()
                        }
                    }
                    logInfo(context.module, "Hooked $key")
                }.onFailure { t ->
                    hookedWebViewMethods.remove(key)
                    logError(context.module, "Failed to hook $key: ${t.message}", t)
                }
            }
        }

        findOnPageFinished(clientClass)?.let { pageFinishedMethod ->
            val key = "${pageFinishedMethod.declaringClass.name}#${pageFinishedMethod.name}"
            if (hookedWebViewMethods.add(key)) {
                runCatching {
                    context.module.hook(pageFinishedMethod).intercept { chain ->
                        SafeHookGuard.guardCall(
                            unitId = UNIT_ID,
                            tag = TAG,
                            actionName = "XiaoAi.WebView.onPageFinished",
                            bypass = { chain.proceed() }
                        ) {
                            val res = chain.proceed()
                            val webView = chain.getArg(0) as? WebView
                            val url = chain.getArg(1) as? String
                            if (webView != null && url != null && url.contains("ai-schedule")) {
                                lastXiaoAiWebView = WeakReference(webView)
                                scheduleAcademicImportPatch(context, webView)
                            }
                            res
                        }
                    }
                    logInfo(context.module, "Hooked $key")
                }.onFailure { t ->
                    hookedWebViewMethods.remove(key)
                    logError(context.module, "Failed to hook $key: ${t.message}", t)
                }
            }
        }
    }

    private fun scheduleAcademicImportPatch(context: HookRuntimeContext, webView: WebView) {
        val config = context.configStore.getHostConfigSnapshot(
            PKG_XIAOAI,
            allowBlockingColdLoad = false
        )
        val reviveAcademic = ThreeLayerGate.isEnabled(config, KEY_MASTER, KEY_REVIVE_ACADEMIC)
        val takeoverReminder = ThreeLayerGate.isEnabled(config, KEY_MASTER, KEY_TAKEOVER_REMINDER)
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
                ensureXiaoAiJsBridge(context, wv)
                wv.evaluateJavascript(script, null)
            }
        }, 300L)
    }

    private fun findOnPageFinished(startClass: Class<*>): Method? {
        var current: Class<*>? = startClass
        while (current != null && current != Any::class.java) {
            val found = runCatching {
                current.getDeclaredMethod("onPageFinished", WebView::class.java, String::class.java)
            }.getOrNull()
            if (found != null) return found
            current = current.superclass
        }
        return null
    }

    private fun findShouldInterceptRequest(startClass: Class<*>): Method? {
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

    private fun maybeTriggerCloudImport(context: HookRuntimeContext, request: WebResourceRequest) {
        if (request.method.equals("OPTIONS", ignoreCase = true)) return
        val latest = context.configStore.getHostConfigSnapshot(
            PKG_XIAOAI,
            allowBlockingColdLoad = false
        )
        if (!ThreeLayerGate.isEnabled(latest, KEY_MASTER, KEY_REVIVE_ACADEMIC)) return
        val uri = request.url ?: return
        if (!uri.scheme.equals("https", ignoreCase = true) || !isTrustedXiaoAiScheduleUrl(uri.toString())) return
        val path = uri.path.orEmpty()
        if (!path.contains("/course-multi-auth/") && !path.contains("/course-multi/")) return

        val headersSnapshot = request.requestHeaders.orEmpty().toMap()
        val hasAuth = headersSnapshot.any { it.key.equals("Authorization", ignoreCase = true) && it.value.isNotBlank() }
        val cookieHeader = runCatching {
            CookieManager.getInstance().getCookie(uri.toString())
        }.getOrNull()?.takeIf { it.isNotBlank() }
        if (!hasAuth && cookieHeader == null) return

        if (!cloudImportRunning.compareAndSet(false, true)) return
        cloudImportExecutor.execute {
            var currentSig = ""
            try {
                synchronized(cloudImportLock) {
                    val pendingFile = File(XIAOAI_PENDING_CLOUD_IMPORT_PATH)
                    if (!pendingFile.exists() || !pendingFile.canRead()) return@synchronized
                    val curSig = "${pendingFile.lastModified()}:${pendingFile.length()}"
                    currentSig = curSig
                    if (curSig in consumedPendingSignatures) return@synchronized
                    if ((pendingFailCounts[curSig] ?: 0) >= 3) return@synchronized
                    logInfo(context.module, "Detected XiaoAi course API ($path), starting cloud multi-table import")
                    val ok = performCloudMultiTableImport(context.module, uri, headersSnapshot, cookieHeader, pendingFile, curSig)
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
                            logError(
                                context.module,
                                "Cloud import reached max retries ($fails) for sig=$curSig, halting retries",
                                IllegalStateException("max retries")
                            )
                        }
                    }
                }
            } catch (t: Throwable) {
                if (currentSig.isNotEmpty()) {
                    val fails = (pendingFailCounts[currentSig] ?: 0) + 1
                    pendingFailCounts[currentSig] = fails
                }
                logError(context.module, "Async cloud import crashed: ${t.message}", t)
            } finally {
                cloudImportRunning.set(false)
            }
        }
    }

    private fun performCloudMultiTableImport(
        module: XposedModule,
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

        var targetCtId = -1L
        var createdNewTable = false
        var resolvedTableName = tableName
        val staleCourseIdsToDelete = mutableListOf<String>()
        val matchedExistingId = existingByName[tableName]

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
            if (step1.first != 200 || step1Json?.optInt("code", -1) != 0 || newCtId <= 0L) {
                writeResultLog(report.toString())
                return false
            }
            targetCtId = newCtId
            createdNewTable = true
        }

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

        val uploadCourses = JSONArray()
        for (i in 0 until coursesArray.length()) {
            val c = coursesArray.optJSONObject(i) ?: continue
            uploadCourses.put(
                JSONObject()
                    .put("name", c.optString("name"))
                    .put("position", c.optString("position"))
                    .put("teacher", c.optString("teacher"))
                    .put("day", c.optInt("day", 1))
                    .put("sections", c.optString("sections"))
                    .put("weeks", c.optString("weeks"))
                    .put("style", c.optString("style"))
            )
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
        if (step3Courses.first != 200 || step3Json?.optInt("code", -1) != 0) {
            if (createdNewTable) {
                rollbackEmptyTable(prefix, targetCtId, oldCurrentCtId, authHeader, cookieHeader, "$scheme://$host")
            }
            writeResultLog(report.toString())
            return false
        }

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

        val pendingDeleted = runCatching { pendingFile.delete() }.getOrDefault(false)
        runCatching { File(XIAOAI_INJECTED_COURSE_PATH).delete() }
        beanCache = null
        report.appendLine("SUCCESS: cloud table ready ctId=$targetCtId name=$resolvedTableName pendingDeleted=$pendingDeleted")
        writeResultLog(report.toString())
        logInfo(module, "Cloud multi-table import completed! ctId=$targetCtId name=$resolvedTableName")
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
            conn = (URI(urlString).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 10000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Origin", origin)
                if (!authHeader.isNullOrBlank()) setRequestProperty("Authorization", authHeader)
                if (!cookieHeader.isNullOrBlank()) setRequestProperty("Cookie", cookieHeader)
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
            conn = (URI(urlString).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 8000
                readTimeout = 10000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Origin", origin)
                if (!authHeader.isNullOrBlank()) setRequestProperty("Authorization", authHeader)
                if (!cookieHeader.isNullOrBlank()) setRequestProperty("Cookie", cookieHeader)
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
        runCatching { File(XIAOAI_CLOUD_IMPORT_RESULT_PATH).writeText(content, Charsets.UTF_8) }
    }

    private fun scheduleAsyncBeanRefresh(
        module: XposedModule,
        classLoader: ClassLoader,
        beanClass: Class<*>,
        force: Boolean
    ) {
        val now = System.currentTimeMillis()
        if (!force && (now - lastBeanCheckAtMs.get()) < BEAN_REFRESH_THROTTLE_MS) {
            return
        }
        if (!beanRefreshRunning.compareAndSet(false, true)) return
        runCatching {
            cloudImportExecutor.execute {
                try {
                    lastBeanCheckAtMs.set(System.currentTimeMillis())
                    loadInjectedBeanOffThread(module, classLoader, beanClass)
                } finally {
                    beanRefreshRunning.set(false)
                }
            }
        }.onFailure {
            beanRefreshRunning.set(false)
        }
    }

    private fun loadInjectedBeanOffThread(
        module: XposedModule,
        classLoader: ClassLoader,
        beanClass: Class<*>
    ): Any? {
        val file = File(XIAOAI_INJECTED_COURSE_PATH)
        if (!file.exists() || !file.canRead()) {
            beanCache = null
            return null
        }
        val mtime = file.lastModified()
        val length = file.length()
        val current = beanCache
        if (current != null && current.mtime == mtime && current.length == length) {
            return current.bean
        }
        return runCatching {
            val rawJson = file.readText(Charsets.UTF_8)
            val gson = cachedGsonInstance ?: classLoader.loadClass("com.google.gson.Gson")
                .getDeclaredConstructor()
                .newInstance()
                .also { cachedGsonInstance = it }
            val fromJson = cachedGsonFromJson ?: gson.javaClass
                .getMethod("fromJson", String::class.java, Class::class.java)
                .also { cachedGsonFromJson = it }
            val parsed = fromJson.invoke(gson, rawJson, beanClass)
            if (parsed != null) beanCache = BeanCache(mtime, length, parsed)
            parsed
        }.onFailure { t ->
            logError(module, "Failed to deserialize injected course bean: ${t.message}", t)
        }.getOrNull()
    }

    private fun writeStatus(
        context: HookRuntimeContext,
        state: HookHealthState,
        error: String?,
        initCostMs: Long = lastInitCostMs
    ) {
        val metrics = SafeHookGuard.getUnitMetrics(UNIT_ID)
        context.statusWriter.writeUnitStatus(
            packageName = PKG_XIAOAI,
            unitId = UNIT_ID,
            state = state,
            error = error,
            initCostMs = initCostMs,
            slowCalls = metrics?.slowCalls ?: 0L,
            circuitBroken = metrics?.circuitBroken ?: false
        )
        context.statusWriter.writeLegacyStatus(
            packageName = PKG_XIAOAI,
            ok = state != HookHealthState.FAILED,
            partial = state == HookHealthState.PARTIAL,
            error = error,
            initCostMs = initCostMs,
            slowCalls = metrics?.slowCalls ?: 0L,
            circuitBroken = metrics?.circuitBroken ?: false
        )
    }

    private fun logInfo(module: XposedModule, msg: String) {
        runCatching {
            Log.i(TAG, msg)
            module.log(Log.INFO, TAG, msg)
        }
    }

    private fun logError(module: XposedModule, msg: String, t: Throwable? = null) {
        runCatching {
            if (t != null) {
                Log.e(TAG, msg, t)
                module.log(Log.ERROR, TAG, msg, t)
            } else {
                Log.e(TAG, msg)
                module.log(Log.ERROR, TAG, msg)
            }
        }
    }

    companion object {
        const val PLUGIN_ID = "xiaoai"
        const val UNIT_ID = "xiaoai_schedule_and_music"
        const val PKG_XIAOAI = "com.miui.voiceassist"

        private const val TAG = "HyperEnhancedXiaoAi"
        private const val JS_BRIDGE_NAME = "HyperEnhancedBridge"
        private const val SOURCE_NAME = "course-app-miui"
        private const val BEAN_REFRESH_THROTTLE_MS = 3_000L
        private const val XIAOAI_INJECTED_COURSE_PATH =
            "/data/data/com.miui.voiceassist/files/hyper_enhanced_course_bean.json"
        private const val XIAOAI_PENDING_CLOUD_IMPORT_PATH =
            "/data/data/com.miui.voiceassist/files/hyper_enhanced_pending_cloud_import.json"
        private const val XIAOAI_CLOUD_IMPORT_RESULT_PATH =
            "/data/data/com.miui.voiceassist/files/hyper_enhanced_cloud_import_result.txt"

        internal const val KEY_MASTER = "xiaoAiMasterEnabled"
        internal const val KEY_REVIVE_ACADEMIC = "xiaoAiReviveAcademicImport"
        internal const val KEY_TAKEOVER_REMINDER = "xiaoAiTakeoverCourseReminder"
        internal const val KEY_HIDE_MUSIC_ADS = "xiaoAiHideMusicAds"
        internal const val KEY_CUSTOM_MUSIC_SOURCES = "xiaoAiCustomMusicSources"

        internal fun isTrustedXiaoAiScheduleUrl(url: String?): Boolean {
            if (url.isNullOrBlank()) return false
            val lower = url.lowercase()
            return lower.contains("ai-schedule") ||
                runCatching {
                    val host = Uri.parse(url).host?.lowercase().orEmpty()
                    host.endsWith(".mi.com") || host.endsWith(".xiaomi.com")
                }.getOrDefault(false)
        }

        internal fun buildXiaoAiSettingsPatchJs(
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
