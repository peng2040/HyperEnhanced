package com.hyper.enhanced.superlyric

import android.app.Application
import android.content.Context
import com.hchen.hooktool.HookToolBridge
import com.hchen.hooktool.ModuleConfig
import com.hchen.hooktool.ModuleData
import com.hchen.hooktool.log.XposedLog
import com.hchen.superlyric.anchors.DexKitRuntime
import com.hchen.superlyric.core.SuperLyricSystemService
import com.hchen.superlyric.provider.base.MusicProvider
import com.hchen.superlyric.utils.LyricCacheStore
import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.hookkit.DexKitAsyncScanner
import com.hyper.enhanced.hookkit.DexKitScanOutcome
import com.hyper.enhanced.hookkit.HostConfigStore
import com.hyper.enhanced.hookkit.HostStatusWriter
import com.hyper.enhanced.hookkit.SafeHookGuard
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Thin coordinator bridging HyperEnhanced's single XposedModule entry point with upstream
 * SuperLyric modules while preserving strict three-layer gating and zero-side-effect disabling.
 */
class SuperLyricHookCoordinator(
    private val module: XposedModule,
    private val configStore: HostConfigStore = HostConfigStore(),
    private val statusWriter: HostStatusWriter = HostStatusWriter(),
    private val dexKitScanner: DexKitAsyncScanner = DexKitAsyncScanner()
) {

    @Volatile
    private var processName: String = ""

    @Volatile
    private var lastApplicationContext: Context? = null

    @Volatile
    private var attachHookHandle: XposedInterface.HookHandle? = null

    private val hookToolConfigured = AtomicBoolean(false)
    private val providers = ConcurrentHashMap<String, MusicProvider>()
    private val pendingApplicationContexts = ConcurrentHashMap<String, Context>()
    private val cacheMigrationExecutor by lazy {
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "he-superlyric-cache").apply {
                isDaemon = true
                priority = Thread.MIN_PRIORITY
            }
        }
    }

    fun onSystemServerStarting(param: XposedModuleInterface.SystemServerStartingParam) {
        val config = SuperLyricConfigParser.parse(configStore.getSystemConfigSnapshot())
        if (!config.isSystemServiceEffective()) {
            writeStatus(
                path = SuperLyricConstants.SYSTEM_STATUS_PATH,
                packageName = "system",
                unitId = UNIT_SYSTEM,
                ok = true
            )
            return
        }
        val missingAnchors = findMissingSystemServerAnchors(param.classLoader)
        if (missingAnchors.isNotEmpty()) {
            val err = "Missing AMS anchors: ${missingAnchors.joinToString(", ")}"
            writeStatus(
                path = SuperLyricConstants.SYSTEM_STATUS_PATH,
                packageName = "system",
                unitId = UNIT_SYSTEM,
                ok = false,
                error = err
            )
            return
        }
        ensureHookToolReady(config)
        SafeHookGuard.bindUnitStatus(
            unitId = UNIT_SYSTEM,
            packageName = "system",
            statusWriter = statusWriter
        )
        SafeHookGuard.measureInit(
            unitId = UNIT_SYSTEM,
            tag = TAG,
            actionName = "SuperLyricSystemService.install",
            statusWriter = statusWriter,
            packageName = "system"
        ) {
            ModuleData.setClassLoader(param.classLoader)
            SuperLyricSystemService().install(param)
        }.onSuccess {
            writeStatus(
                path = SuperLyricConstants.SYSTEM_STATUS_PATH,
                packageName = "system",
                unitId = UNIT_SYSTEM,
                ok = true
            )
        }.onFailure { t ->
            XposedLog.logE(TAG, "Failed to install SuperLyricSystemService", t)
            writeStatus(
                path = SuperLyricConstants.SYSTEM_STATUS_PATH,
                packageName = "system",
                unitId = UNIT_SYSTEM,
                ok = false,
                error = t.message ?: t.javaClass.simpleName
            )
        }
    }

    private fun findMissingSystemServerAnchors(classLoader: ClassLoader): List<String> {
        val missing = ArrayList<String>()
        val amsClass = runCatching {
            classLoader.loadClass("com.android.server.am.ActivityManagerService")
        }.getOrNull() ?: return listOf("ActivityManagerService")

        val hasAttachApp = amsClass.declaredMethods.any { it.name == "attachApplicationLocked" }
        if (!hasAttachApp) missing.add("attachApplicationLocked")

        val hasCommonServices = amsClass.declaredMethods.any { m ->
            m.name == "getCommonServicesLocked" && Map::class.java.isAssignableFrom(m.returnType)
        }
        if (!hasCommonServices) missing.add("getCommonServicesLocked")

        return missing
    }

    fun onPackageReady(
        param: XposedModuleInterface.PackageReadyParam,
        loadedProcessName: String
    ): Boolean {
        if (!param.isFirstPackage) return false
        if (loadedProcessName.isNotEmpty()) {
            processName = loadedProcessName
        }
        val packageName = param.packageName
        if (!SuperLyricRegistry.isSupportedMusicPackage(packageName)) return false

        val isSecondaryProcess = processName.isNotEmpty() && processName != packageName
        val statusPath = SuperLyricConstants.hostStatusPath(packageName)
        val config = SuperLyricConfigParser.parse(configStore.getHostConfigSnapshot(packageName))
        if (!config.isMusicAppEffective(packageName)) {
            if (!isSecondaryProcess || !File(statusPath).exists()) {
                writeStatus(
                    path = statusPath,
                    packageName = packageName,
                    unitId = UNIT_HOST,
                    ok = true
                )
            }
            return false
        }

        ensureHookToolReady(config)
        SafeHookGuard.bindUnitStatus(
            unitId = UNIT_HOST,
            packageName = packageName,
            statusWriter = statusWriter
        )
        installApplicationAttachHookIfNeeded(param)

        val bucketKey = "superlyric:$packageName"
        dexKitScanner.resolveOrScanAsync(
            bucketKey = bucketKey,
            scanAction = { token ->
                token.onCancel { DexKitRuntime.close() }
                try {
                    if (token.isCancelled) return@resolveOrScanAsync false to "cancelled"
                    ModuleData.setClassLoader(param.classLoader)
                    DexKitRuntime.initialize(param, config.dexKitCacheVersion)

                    val existing = providers[packageName]
                    val activeProvider = if (existing != null) {
                        existing.handlePackageReady(param)
                        existing
                    } else {
                        val created = SuperLyricRegistry.createProvider(packageName)
                        if (created != null) {
                            created.handlePackageReady(param)
                            providers[packageName] = created
                            created
                        } else {
                            null
                        }
                    }
                    if (activeProvider != null) {
                        pendingApplicationContexts.remove(packageName)?.let { pendingCtx ->
                            onApplicationCreated(pendingCtx)
                        }
                        true to null
                    } else {
                        false to "No provider registered for $packageName"
                    }
                } finally {
                    DexKitRuntime.close()
                }
            },
            onAsyncComplete = { outcome ->
                when (outcome) {
                    is DexKitScanOutcome.Scanned -> {
                        val (ok, err) = outcome.value
                        if (!isSecondaryProcess || !File(statusPath).exists() || !ok) {
                            writeStatus(
                                path = statusPath,
                                packageName = packageName,
                                unitId = UNIT_HOST,
                                ok = ok,
                                error = err
                            )
                        }
                    }
                    is DexKitScanOutcome.TimedOut -> {
                        writeStatus(
                            path = statusPath,
                            packageName = packageName,
                            unitId = UNIT_HOST,
                            ok = false,
                            error = "DexKit 初始化超时(${outcome.timeoutMs}ms)"
                        )
                    }
                    is DexKitScanOutcome.Failed -> {
                        XposedLog.logE(TAG, "SuperLyric provider failed for $packageName", outcome.error)
                        writeStatus(
                            path = statusPath,
                            packageName = packageName,
                            unitId = UNIT_HOST,
                            ok = false,
                            error = outcome.error.message ?: outcome.error.javaClass.simpleName
                        )
                    }
                    else -> Unit
                }
            }
        )
        return true
    }

    private fun installApplicationAttachHookIfNeeded(param: XposedModuleInterface.PackageReadyParam) {
        if (!param.isFirstPackage) return
        val pkg = param.packageName
        if (processName.isNotEmpty() && processName != pkg) return
        if (attachHookHandle != null) return
        synchronized(this) {
            if (attachHookHandle != null) return
            runCatching {
                val attachMethod = Application::class.java.getDeclaredMethod("attach", Context::class.java)
                attachHookHandle = module.hook(attachMethod).intercept { chain ->
                    SafeHookGuard.guardCall(
                        unitId = UNIT_HOST,
                        tag = TAG,
                        actionName = "Application.attach",
                        statusWriter = statusWriter,
                        packageName = pkg,
                        bypass = { chain.proceed() }
                    ) {
                        val ctx = chain.getArg(0) as? Context
                        if (ctx != null) {
                            onApplicationCreated(ctx)
                        }
                        chain.proceed()
                    }
                }
            }.onFailure { t ->
                XposedLog.logW(TAG, "Failed to hook Application.attach() for $pkg", t)
            }
        }
    }

    fun onApplicationCreated(context: Context) {
        if (lastApplicationContext === context) return
        val pkg = context.packageName
        val config = SuperLyricConfigParser.parse(configStore.getHostConfigSnapshot(pkg))
        if (!config.isMusicAppEffective(pkg)) {
            return
        }
        val provider = providers[pkg]
        if (provider == null) {
            pendingApplicationContexts[pkg] = context
            return
        }
        lastApplicationContext = context
        cacheMigrationExecutor.execute { clearLyricCacheOnFormatUpgrade(context) }
        runCatching {
            provider.handleApplicationCreated(context)
        }.onFailure { t ->
            XposedLog.logE(TAG, "SuperLyric handleApplicationCreated failed for $pkg", t)
        }
    }

    private fun clearLyricCacheOnFormatUpgrade(context: Context) {
        runCatching {
            val marker = File(context.filesDir, SuperLyricConstants.CACHE_FORMAT_FILENAME)
            val current = LyricCacheStore.cacheVersion()
            val lastCleared = if (marker.exists()) {
                marker.readText(Charsets.UTF_8).trim().toIntOrNull() ?: 0
            } else {
                0
            }
            if (lastCleared == current) return
            if (!LyricCacheStore.clearOnlineProviderCaches(context)) {
                XposedLog.logE(TAG, "Lyric cache format migration incomplete; retry on next startup")
                return
            }
            marker.parentFile?.mkdirs()
            marker.writeText(current.toString(), Charsets.UTF_8)
            XposedLog.logD(TAG, "Lyric cache cleared on format upgrade: $lastCleared -> $current")
        }.onFailure { t ->
            XposedLog.logE(TAG, "Failed to clear lyric cache on format upgrade", t)
        }
    }

    private fun ensureHookToolReady(config: SuperLyricRuntimeConfig) {
        // Respect configured log level even in debug builds to avoid full-lyric spam via LyricDiag.
        val level = SuperLyricConfigParser.toHookToolLogLevel(config.logLevel)
        ModuleConfig.setLogLevel(level)
        ModuleConfig.setShowHookSuccessLog(level == ModuleConfig.LOG_D)
        if (hookToolConfigured.compareAndSet(false, true)) {
            HookToolBridge.attachModule(module)
            ModuleConfig.setLogTag(TAG)
            ModuleConfig.setLogExpandPaths(
                "com.hchen.superlyric.publisher",
                "com.hchen.superlyric.provider",
                "com.hchen.superlyric.anchors",
                "com.hchen.superlyric.core"
            )
            ModuleConfig.setLogExpandIgnoreClassNames(
                "com.hchen.superlyric.publisher.AbsPublisher"
            )
        }
    }

    private fun writeStatus(
        path: String,
        packageName: String,
        unitId: String,
        ok: Boolean,
        error: String? = null
    ) {
        val state = if (ok) HookHealthState.OK else HookHealthState.FAILED
        val cleanError = error?.replace('\n', ' ')?.replace('\r', ' ')?.trim()?.takeIf { it.isNotEmpty() }
        val payload = if (cleanError == null) {
            """{"ok":$ok,"partial":false,"state":"${state.name}","ts":${System.currentTimeMillis()}}"""
        } else {
            val escaped = cleanError
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
            """{"ok":$ok,"partial":false,"state":"${state.name}","ts":${System.currentTimeMillis()},"error":"$escaped"}"""
        }
        val metrics = SafeHookGuard.getUnitMetrics(unitId)
        statusWriter.writeStatusFile(File(path), payload)
        statusWriter.writeUnitStatus(
            packageName = packageName,
            unitId = unitId,
            state = state,
            error = cleanError,
            initCostMs = metrics?.initCostMs,
            slowCalls = metrics?.slowCalls,
            circuitBroken = metrics?.circuitBroken
        )
    }

    companion object {
        private const val TAG = "HyperEnhanced-SuperLyric"
        const val UNIT_SYSTEM = "superlyric_system"
        const val UNIT_HOST = "superlyric_host"
    }
}
