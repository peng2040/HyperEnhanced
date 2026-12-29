package com.hyper.enhanced.fanqie

import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.hookkit.DexKitAsyncScanner
import com.hyper.enhanced.hookkit.DexKitScanOutcome
import com.hyper.enhanced.hookkit.HostConfigStore
import com.hyper.enhanced.hookkit.HostStatusWriter
import com.hyper.enhanced.hookkit.SafeHookGuard
import dev.operit.fanqiehook.ApkVersion
import dev.operit.fanqiehook.ClassResolver
import dev.operit.fanqiehook.HookManager
import dev.operit.fanqiehook.ModuleLog
import dev.operit.fanqiehook.hooks.AdHooks
import dev.operit.fanqiehook.hooks.AntiDetectHooks
import dev.operit.fanqiehook.hooks.VipHooks
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import java.io.File
import java.util.concurrent.atomic.AtomicLong

class FanqieHookCoordinator(
    private val module: XposedModule,
    private val configStore: HostConfigStore = HostConfigStore(),
    private val statusWriter: HostStatusWriter = HostStatusWriter(),
    private val dexKitScanner: DexKitAsyncScanner = DexKitAsyncScanner()
) {

    @Volatile
    private var hookManager: HookManager? = null

    private val generation = AtomicLong(0L)

    fun onPackageReady(param: XposedModuleInterface.PackageReadyParam, processName: String) {
        val packageName = param.packageName
        if (packageName != FanqieConstants.PKG_FANQIE || !param.isFirstPackage) return
        if (processName.isNotBlank() && processName != FanqieConstants.PKG_FANQIE) return

        val dataDir = param.applicationInfo.dataDir
        val config = if (!dataDir.isNullOrBlank()) {
            val hostJson = configStore.getFileSnapshot(File(dataDir, "files/${FanqieConstants.CONFIG_FILE_NAME}"))
            FanqieConfigParser.parseJson(hostJson)
        } else {
            FanqieConfigParser.parseJson(configStore.getHostConfigSnapshot(packageName))
        }
        if (!config.hasAnyActiveFeature) {
            writeStatus(dataDir, HookHealthState.OK, error = "")
            return
        }

        SafeHookGuard.bindUnitStatus(
            unitId = FanqieHookPlugin.UNIT_ID,
            packageName = FanqieConstants.PKG_FANQIE,
            statusWriter = statusWriter
        )

        val currentGen = generation.incrementAndGet()
        val log = ModuleLog(module).apply {
            statusFile = runCatching { File(dataDir, "cache/${FanqieConstants.LOG_FILE_NAME}") }.getOrNull()
        }
        val moduleApkPath = runCatching { module.getModuleApplicationInfo()?.sourceDir }.getOrNull()
        val resolver = ClassResolver(
            classLoader = param.classLoader,
            log = log,
            apkPath = param.applicationInfo.sourceDir,
            moduleApkPath = moduleApkPath,
            hostDataDir = dataDir
        )
        val manager = HookManager(module, log).also { hookManager = it }
        val adHooks = if (config.effectiveBlockAds || config.effectivePurifyUi) {
            AdHooks(manager, resolver, log)
        } else {
            null
        }

        // Phase 1 (main thread): lightweight reflection-only hooks with zero DexKit / APK ZIP I/O.
        val fastResult = SafeHookGuard.measureInit(
            unitId = FanqieHookPlugin.UNIT_ID,
            tag = "FanqieHook",
            actionName = "installReflectionHooks",
            statusWriter = statusWriter,
            packageName = FanqieConstants.PKG_FANQIE
        ) {
            adHooks?.installReflectionHooks(
                enableAds = config.effectiveBlockAds,
                enableUiPurify = config.effectivePurifyUi
            )
            if (config.effectiveUnlockLocalVip) {
                VipHooks(manager, resolver).installAll()
            }
            if (config.effectiveAntiDetect) {
                AntiDetectHooks(manager, resolver, log).installAll()
            }
        }
        fastResult.onSuccess {
            if (manager.installedIdList().isNotEmpty()) {
                writeStatus(dataDir, HookHealthState.OK, error = "")
            }
        }.onFailure { t ->
            val msg = t.message ?: t.javaClass.simpleName
            log.error("fanqie fast hook install failed: $msg", t)
            writeStatus(dataDir, HookHealthState.FAILED, msg)
        }

        // Phase 2 (bounded background daemon): APK manifest version read + DexKit bridge & obfuscated targets.
        val bucketKey = "fanqie:${param.packageName}:${param.applicationInfo.sourceDir.hashCode()}"
        dexKitScanner.resolveOrScanAsync(
            bucketKey = bucketKey,
            scanAction = { token ->
                token.onCancel { resolver.closeBridge() }
                try {
                    if (token.isCancelled || generation.get() != currentGen) {
                        return@resolveOrScanAsync Triple(0, emptyList<String>(), true)
                    }
                    val versionCode = runCatching {
                        ApkVersion.readVersionCode(param.applicationInfo.sourceDir) ?: -1L
                    }.getOrDefault(-1L)
                    if (versionCode in FanqieConstants.AUDITED_VERSION_CODES) {
                        log.info("fanqie host versionCode=$versionCode is audited")
                    } else {
                        log.warn("fanqie host versionCode=$versionCode is unverified; installing best-effort")
                    }
                    if (token.isCancelled || generation.get() != currentGen) {
                        return@resolveOrScanAsync Triple(0, emptyList<String>(), true)
                    }

                    adHooks?.installDexKitHooks(
                        enableAds = config.effectiveBlockAds,
                        enableUiPurify = config.effectivePurifyUi
                    )
                    Triple(manager.installedIdList().size, manager.unexpectedSkips, false)
                } finally {
                    resolver.closeBridge()
                }
            },
            onAsyncComplete = { outcome ->
                if (generation.get() != currentGen) return@resolveOrScanAsync
                when (outcome) {
                    is DexKitScanOutcome.Scanned -> {
                        val (installedCount, unexpectedSkips, aborted) = outcome.value
                        if (aborted) return@resolveOrScanAsync
                        val summary = manager.summary()
                        if (unexpectedSkips.isEmpty()) {
                            log.info("install summary: $summary")
                        } else {
                            log.warn("install summary: $summary")
                        }
                        val state = when {
                            installedCount == 0 -> HookHealthState.FAILED
                            unexpectedSkips.isNotEmpty() -> HookHealthState.PARTIAL
                            else -> HookHealthState.OK
                        }
                        val error = when (state) {
                            HookHealthState.FAILED -> "未安装任何番茄 Hook"
                            HookHealthState.PARTIAL -> "部分未命中：${unexpectedSkips.take(4).joinToString(", ")}"
                            else -> ""
                        }
                        writeStatus(dataDir, state, error)
                    }
                    is DexKitScanOutcome.TimedOut -> {
                        val fallbackState = if (manager.installedIdList().isNotEmpty()) {
                            HookHealthState.PARTIAL
                        } else {
                            HookHealthState.FAILED
                        }
                        writeStatus(dataDir, fallbackState, "DexKit 扫描超时(${outcome.timeoutMs}ms)")
                    }
                    is DexKitScanOutcome.Failed -> {
                        val msg = outcome.error.message ?: outcome.error.javaClass.simpleName
                        log.error("fanqie async dexkit hook failed: $msg", outcome.error)
                        val fallbackState = if (manager.installedIdList().isNotEmpty()) {
                            HookHealthState.PARTIAL
                        } else {
                            HookHealthState.FAILED
                        }
                        writeStatus(dataDir, fallbackState, msg)
                    }
                    else -> Unit
                }
            }
        )
    }

    fun onHotReloading() {
        generation.incrementAndGet()
        hookManager?.unhookAll()
        hookManager = null
    }

    private fun writeStatus(
        dataDir: String?,
        state: HookHealthState,
        error: String
    ) {
        val cleanError = error.takeIf { it.isNotBlank() }
        val metrics = SafeHookGuard.getUnitMetrics(FanqieHookPlugin.UNIT_ID)
        statusWriter.writeUnitStatus(
            packageName = FanqieConstants.PKG_FANQIE,
            unitId = FanqieHookPlugin.UNIT_ID,
            state = state,
            error = cleanError,
            initCostMs = metrics?.initCostMs,
            slowCalls = metrics?.slowCalls,
            circuitBroken = metrics?.circuitBroken
        )
        if (!dataDir.isNullOrBlank()) {
            val target = File(dataDir, "files/${FanqieConstants.STATUS_FILE_NAME}")
            val ok = state != HookHealthState.FAILED
            val partial = state == HookHealthState.PARTIAL
            val payload = org.json.JSONObject()
                .put("ok", ok)
                .put("partial", partial)
                .put("state", state.name)
                .put("error", error)
                .put("ts", System.currentTimeMillis())
                .toString()
            statusWriter.writeStatusFile(target, payload)
        } else {
            statusWriter.writeLegacyStatus(
                packageName = FanqieConstants.PKG_FANQIE,
                ok = state != HookHealthState.FAILED,
                partial = state == HookHealthState.PARTIAL,
                error = cleanError,
                initCostMs = metrics?.initCostMs,
                slowCalls = metrics?.slowCalls,
                circuitBroken = metrics?.circuitBroken
            )
        }
    }
}
