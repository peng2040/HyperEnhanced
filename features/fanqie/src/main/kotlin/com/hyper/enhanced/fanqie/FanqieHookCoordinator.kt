package com.hyper.enhanced.fanqie

import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.hookkit.HostConfigStore
import com.hyper.enhanced.hookkit.HostStatusWriter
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

class FanqieHookCoordinator(
    private val module: XposedModule,
    private val configStore: HostConfigStore = HostConfigStore(),
    private val statusWriter: HostStatusWriter = HostStatusWriter()
) {

    @Volatile
    private var hookManager: HookManager? = null

    fun onPackageReady(param: XposedModuleInterface.PackageReadyParam, processName: String) {
        val packageName = param.packageName
        if (packageName != FanqieConstants.PKG_FANQIE || !param.isFirstPackage) return
        if (processName.isNotBlank() && processName != FanqieConstants.PKG_FANQIE) return

        val dataDir = param.applicationInfo.dataDir
        val config = if (!dataDir.isNullOrBlank()) {
            val hostJson = configStore.loadFile(File(dataDir, "files/${FanqieConstants.CONFIG_FILE_NAME}"))
            FanqieConfigParser.parse(hostJson.toString())
        } else {
            FanqieConfigParser.parse(configStore.loadHostConfig(packageName).toString())
        }
        if (!config.hasAnyActiveFeature) {
            writeStatus(dataDir, HookHealthState.OK, error = "")
            return
        }

        val log = ModuleLog(module).apply {
            statusFile = runCatching { File(dataDir, "cache/${FanqieConstants.LOG_FILE_NAME}") }.getOrNull()
        }
        val versionCode = runCatching {
            ApkVersion.readVersionCode(param.applicationInfo.sourceDir) ?: -1L
        }.getOrDefault(-1L)
        if (versionCode in FanqieConstants.AUDITED_VERSION_CODES) {
            log.info("fanqie host versionCode=$versionCode is audited")
        } else {
            log.warn("fanqie host versionCode=$versionCode is unverified; installing best-effort")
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

        try {
            if (config.effectiveBlockAds || config.effectivePurifyUi) {
                AdHooks(manager, resolver, log).installAll(
                    enableAds = config.effectiveBlockAds,
                    enableUiPurify = config.effectivePurifyUi
                )
            }
            if (config.effectiveUnlockLocalVip) {
                VipHooks(manager, resolver).installAll()
            }
            if (config.effectiveAntiDetect) {
                AntiDetectHooks(manager, resolver, log).installAll()
            }

            val summary = manager.summary()
            val installedCount = manager.installedIdList().size
            val unexpectedSkips = manager.unexpectedSkips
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
        } catch (t: Throwable) {
            val msg = t.message ?: t.javaClass.simpleName
            log.error("fanqie hook coordinator failed: $msg", t)
            writeStatus(dataDir, HookHealthState.FAILED, msg)
        } finally {
            resolver.closeBridge()
        }
    }

    fun onHotReloading() {
        hookManager?.unhookAll()
        hookManager = null
    }

    private fun writeStatus(
        dataDir: String?,
        state: HookHealthState,
        error: String
    ) {
        val cleanError = error.takeIf { it.isNotBlank() }
        statusWriter.writeUnitStatus(
            packageName = FanqieConstants.PKG_FANQIE,
            unitId = FanqieHookPlugin.UNIT_ID,
            state = state,
            error = cleanError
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
                error = cleanError
            )
        }
    }
}
