package com.hyper.enhanced.bilibili

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.hookkit.DexKitAsyncScanner
import com.hyper.enhanced.hookkit.DexKitScanConfig
import com.hyper.enhanced.hookkit.DexKitScanOutcome
import com.hyper.enhanced.hookkit.HostConfigStore
import com.hyper.enhanced.hookkit.HostStatusWriter
import com.hyper.enhanced.hookkit.SafeHookGuard
import com.hyper.enhanced.logging.HyperLog
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import java.io.File
import java.lang.reflect.Method
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Non-blocking, Fail-Open Hook coordinator for Bilibili (`tv.danmaku.bili`).
 *
 * Lifecycle invariants:
 * 1. First-line three-layer gate: if disabled, writes `OK` to `unitId = "bilibili_purifier"`
 *    and exits immediately with zero hooks and zero DexKit loads.
 * 2. Installs a single temporary `Application.attach(Context)` bootstrap hook, which retires
 *    immediately once `Context` is observed.
 * 3. Runs target resolution off the main thread via [DexKitAsyncScanner] (bounded 12s timeout +
 *    cooperative cancellation + per-bucket exponential failure backoff).
 * 4. Every hook callback runs inside [SafeHookGuard.guardCall] with re-entrancy protection,
 *    slow-call telemetry, automatic circuit breaking, and Fail-Open preservation of native content.
 */
class BilibiliHookCoordinator(
    private val module: XposedModule,
    private val configStore: HostConfigStore = HostConfigStore(),
    private val statusWriter: HostStatusWriter = HostStatusWriter(),
    private val dexKitScanner: DexKitAsyncScanner = DexKitAsyncScanner(
        config = DexKitScanConfig(timeoutMs = SCAN_TIMEOUT_MS)
    ),
    private val resolverFactory: (ClassLoader, File?, String) -> BilibiliTargetResolver =
        { cl, cacheDir, bucket -> BilibiliTargetResolver(cl, cacheDir, bucket) }
) {
    private val attachHandled = AtomicBoolean(false)
    private val terminalReported = AtomicBoolean(false)
    private val installedHandles = ArrayList<XposedInterface.HookHandle>()

    @Volatile
    private var attachHandle: XposedInterface.HookHandle? = null

    fun onPackageReady(param: XposedModuleInterface.PackageReadyParam, processName: String) {
        val packageName = param.packageName
        if (packageName != BilibiliConstants.PKG_BILIBILI || !param.isFirstPackage) return
        if (processName.isNotBlank() && processName != BilibiliConstants.PKG_BILIBILI) return

        // FIRST LINE: lock-free snapshot config read and three-layer gate check.
        val dataDir = param.applicationInfo.dataDir
        val rawJson = if (!dataDir.isNullOrBlank()) {
            configStore.getFileSnapshot(File(dataDir, "files/${BilibiliConstants.CONFIG_FILE_NAME}"))
        } else {
            configStore.getHostConfigSnapshot(packageName)
        }
        val config = BilibiliConfigParser.parseJson(rawJson)

        if (!config.hasAnyActiveFeature) {
            writeStatus(dataDir, HookHealthState.OK, error = null)
            HyperLog.i(TAG, "Bilibili purifier disabled by three-layer gate; skipped with zero hooks")
            return
        }

        SafeHookGuard.bindUnitStatus(
            unitId = BilibiliConstants.UNIT_ID,
            packageName = BilibiliConstants.PKG_BILIBILI,
            statusWriter = statusWriter
        )
        SafeHookGuard.measureInit(
            unitId = BilibiliConstants.UNIT_ID,
            tag = TAG,
            actionName = "installBilibiliBootstrap",
            statusWriter = statusWriter,
            packageName = BilibiliConstants.PKG_BILIBILI,
            onError = { tr ->
                val msg = tr.message?.takeIf { it.isNotBlank() } ?: tr.javaClass.simpleName
                reportTerminalStatus(dataDir, HookHealthState.FAILED, msg)
            }
        ) {
            installAttachBootstrap(param.classLoader, dataDir, config)
        }
    }

    private fun installAttachBootstrap(
        primaryLoader: ClassLoader,
        dataDir: String?,
        config: BilibiliConfig
    ) {
        val attachMethod = Application::class.java.getDeclaredMethod("attach", Context::class.java)
        attachHandle = module.hook(attachMethod)
            .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
            .setId(ATTACH_HOOK_ID)
            .intercept { chain ->
                val result = chain.proceed()
                val context = chain.getArg(0) as? Context
                if (context != null && attachHandled.compareAndSet(false, true)) {
                    retireAttachBootstrap()
                    val runtimeLoader = context.classLoader ?: primaryLoader
                    startBoundedAsyncResolve(context, runtimeLoader, dataDir, config)
                }
                result
            }
    }

    private fun retireAttachBootstrap() {
        val handle = attachHandle ?: return
        attachHandle = null
        runCatching { handle.unhook() }
    }

    private fun startBoundedAsyncResolve(
        context: Context,
        classLoader: ClassLoader,
        dataDir: String?,
        config: BilibiliConfig
    ) {
        val mainHandler = Handler(Looper.getMainLooper())
        val versionBucket = readHostVersionBucket(context)
        val cacheDir = runCatching { context.cacheDir }.getOrNull()
        val bucketKey = "${BilibiliConstants.PKG_BILIBILI}:$versionBucket"

        val initialOutcome = dexKitScanner.resolveOrScanAsync(
            bucketKey = bucketKey,
            timeoutMs = SCAN_TIMEOUT_MS,
            scanAction = { token ->
                val resolver = resolverFactory(classLoader, cacheDir, versionBucket)
                resolver.resolve(config, token)
            },
            onAsyncComplete = { outcome ->
                when (outcome) {
                    is DexKitScanOutcome.Scanned -> {
                        mainHandler.post {
                            installResolvedHooks(outcome.value, dataDir, config)
                        }
                    }
                    is DexKitScanOutcome.TimedOut -> {
                        reportTerminalStatus(
                            dataDir,
                            HookHealthState.FAILED,
                            "目标解析超时(${outcome.timeoutMs}ms)，已安全降级保留原生内容"
                        )
                    }
                    is DexKitScanOutcome.Failed -> {
                        val msg = outcome.error.message?.takeIf { it.isNotBlank() }
                            ?: outcome.error.javaClass.simpleName
                        reportTerminalStatus(dataDir, HookHealthState.FAILED, msg)
                    }
                    is DexKitScanOutcome.Cancelled -> {
                        reportTerminalStatus(dataDir, HookHealthState.FAILED, "目标解析已取消")
                    }
                    else -> Unit
                }
            }
        )

        when (initialOutcome) {
            is DexKitScanOutcome.BackedOff -> {
                reportTerminalStatus(
                    dataDir,
                    HookHealthState.FAILED,
                    "目标解析退避中(${initialOutcome.retryAfterMs}ms)，保留原生内容"
                )
            }
            is DexKitScanOutcome.Failed -> {
                val msg = initialOutcome.error.message?.takeIf { it.isNotBlank() }
                    ?: initialOutcome.error.javaClass.simpleName
                reportTerminalStatus(dataDir, HookHealthState.FAILED, msg)
            }
            else -> Unit
        }
    }

    private fun installResolvedHooks(
        targets: BilibiliTargetResolver.ResolvedTargets,
        dataDir: String?,
        config: BilibiliConfig
    ) {
        if (terminalReported.get()) return

        var installedCount = 0
        val failedHooks = ArrayList<String>()

        for (method in targets.mossResponseMethods) {
            if (hookSingleArgResponseConsumer(method, "bili-moss", config)) {
                installedCount++
            } else {
                failedHooks.add(method.declaringClass.simpleName)
            }
        }

        for (method in targets.httpResponseMethods) {
            if (hookResponseReturnValue(method, "bili-http", config)) {
                installedCount++
            } else {
                failedHooks.add(method.declaringClass.simpleName)
            }
        }

        for (method in targets.splashMethods) {
            if (hookResponseReturnValue(method, "bili-splash", config)) {
                installedCount++
            } else {
                failedHooks.add(method.declaringClass.simpleName)
            }
        }

        val allMissing = (targets.missingSurfaces + failedHooks).distinct()
        val state = when {
            installedCount == 0 -> HookHealthState.FAILED
            allMissing.isNotEmpty() -> HookHealthState.PARTIAL
            else -> HookHealthState.OK
        }
        val error = when (state) {
            HookHealthState.FAILED ->
                if (allMissing.isEmpty()) "未命中任何哔哩哔哩广告位目标，已安全保留原生内容"
                else "未命中目标：${allMissing.joinToString(", ")}"
            HookHealthState.PARTIAL -> "部分广告位版本漂移降级：${allMissing.joinToString(", ")}"
            else -> null
        }

        HyperLog.i(
            TAG,
            "Bilibili purifier ready: installed=$installedCount state=$state missing=$allMissing"
        )
        reportTerminalStatus(dataDir, state, error)
    }

    private fun hookSingleArgResponseConsumer(
        method: Method,
        idPrefix: String,
        config: BilibiliConfig
    ): Boolean {
        return SafeHookGuard.runSafely(TAG, "hook:$idPrefix:${method.name}") {
            val handle = module.hook(method)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .setId("$idPrefix-${method.declaringClass.simpleName}-${method.name}")
                .intercept { chain ->
                    SafeHookGuard.guardCall(
                        unitId = BilibiliConstants.UNIT_ID,
                        tag = TAG,
                        actionName = "sanitize:$idPrefix",
                        statusWriter = statusWriter,
                        packageName = BilibiliConstants.PKG_BILIBILI,
                        bypass = { chain.proceed() }
                    ) {
                        val originalArg = chain.getArg(0)
                        val outcome = BilibiliPayloadSanitizer.sanitizePayload(originalArg, config)
                        if (outcome.removedCount > 0 && outcome.payload !== originalArg) {
                            chain.proceed(arrayOf(outcome.payload))
                        } else {
                            chain.proceed()
                        }
                    }
                }
            synchronized(installedHandles) {
                installedHandles.add(handle)
            }
        }
    }

    private fun hookResponseReturnValue(
        method: Method,
        idPrefix: String,
        config: BilibiliConfig
    ): Boolean {
        return SafeHookGuard.runSafely(TAG, "hook:$idPrefix:${method.name}") {
            val handle = module.hook(method)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .setId("$idPrefix-${method.declaringClass.simpleName}-${method.name}")
                .intercept { chain ->
                    val result = chain.proceed() ?: return@intercept null
                    SafeHookGuard.guardCall(
                        unitId = BilibiliConstants.UNIT_ID,
                        tag = TAG,
                        actionName = "sanitizeReturn:$idPrefix",
                        statusWriter = statusWriter,
                        packageName = BilibiliConstants.PKG_BILIBILI,
                        bypass = { result }
                    ) {
                        val outcome = BilibiliPayloadSanitizer.sanitizePayload(result, config)
                        outcome.payload ?: result
                    }
                }
            synchronized(installedHandles) {
                installedHandles.add(handle)
            }
        }
    }

    private fun readHostVersionBucket(context: Context): String {
        return runCatching {
            val info = context.packageManager.getPackageInfo(
                BilibiliConstants.PKG_BILIBILI,
                PackageManager.PackageInfoFlags.of(0L)
            )
            val vName = info.versionName?.ifBlank { "unknown" } ?: "unknown"
            "$vName-${info.longVersionCode}"
        }.getOrDefault("unknown-0")
    }

    private fun reportTerminalStatus(dataDir: String?, state: HookHealthState, error: String?) {
        if (terminalReported.compareAndSet(false, true)) {
            writeStatus(dataDir, state, error)
        }
    }

    internal fun writeStatus(dataDir: String?, state: HookHealthState, error: String?) {
        val cleanError = error?.takeIf { it.isNotBlank() }
        val metrics = SafeHookGuard.getUnitMetrics(BilibiliConstants.UNIT_ID)
        val written = statusWriter.writeUnitStatus(
            packageName = BilibiliConstants.PKG_BILIBILI,
            unitId = BilibiliConstants.UNIT_ID,
            state = state,
            error = cleanError,
            initCostMs = metrics?.initCostMs,
            slowCalls = metrics?.slowCalls,
            circuitBroken = metrics?.circuitBroken
        )
        if (written == null && !dataDir.isNullOrBlank()) {
            val unitTarget = File(
                dataDir,
                "files/hyper_enhanced_status_${BilibiliConstants.UNIT_ID}.json"
            )
            val payload = org.json.JSONObject().apply {
                put("unitId", BilibiliConstants.UNIT_ID)
                put("ok", state != HookHealthState.FAILED)
                put("partial", state == HookHealthState.PARTIAL)
                put("state", state.name)
                put("ts", System.currentTimeMillis())
                if (cleanError != null) put("error", cleanError)
                if (metrics != null) {
                    put(HostStatusWriter.FIELD_INIT_COST_MS, metrics.initCostMs)
                    put(HostStatusWriter.FIELD_SLOW_CALLS, metrics.slowCalls)
                    put(HostStatusWriter.FIELD_CIRCUIT_BROKEN, metrics.circuitBroken)
                }
            }.toString()
            statusWriter.writeStatusFile(unitTarget, payload)
        }
    }

    private companion object {
        const val TAG = "BilibiliHookCoordinator"
        const val ATTACH_HOOK_ID = "bilibili-application-attach"
        const val SCAN_TIMEOUT_MS = 12_000L
    }
}
