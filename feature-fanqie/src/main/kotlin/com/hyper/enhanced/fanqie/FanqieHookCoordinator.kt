package com.hyper.enhanced.fanqie

import dev.operit.fanqiehook.ApkVersion
import dev.operit.fanqiehook.ClassResolver
import dev.operit.fanqiehook.HookManager
import dev.operit.fanqiehook.ModuleLog
import dev.operit.fanqiehook.hooks.AdHooks
import dev.operit.fanqiehook.hooks.AntiDetectHooks
import dev.operit.fanqiehook.hooks.VipHooks
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import org.json.JSONObject
import java.io.File

class FanqieHookCoordinator(private val module: XposedModule) {

    @Volatile
    private var hookManager: HookManager? = null

    fun onPackageReady(param: XposedModuleInterface.PackageReadyParam, processName: String) {
        val packageName = param.packageName
        if (packageName != FanqieConstants.PKG_FANQIE || !param.isFirstPackage) return
        if (processName != FanqieConstants.PKG_FANQIE) return

        val dataDir = param.applicationInfo.dataDir
        val config = FanqieConfigParser.loadFromHostDataDir(dataDir)
        if (!config.hasAnyActiveFeature) {
            writeStatusAtomic(dataDir, ok = true, partial = false, error = "")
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
            val ok = installedCount > 0
            val partial = ok && unexpectedSkips.isNotEmpty()
            val error = when {
                !ok -> "未安装任何番茄 Hook"
                partial -> "部分未命中：${unexpectedSkips.take(4).joinToString(", ")}"
                else -> ""
            }
            writeStatusAtomic(dataDir, ok = ok, partial = partial, error = error)
        } catch (t: Throwable) {
            val msg = t.message ?: t.javaClass.simpleName
            log.error("fanqie hook coordinator failed: $msg", t)
            writeStatusAtomic(dataDir, ok = false, partial = false, error = msg)
        } finally {
            resolver.closeBridge()
        }
    }

    fun onHotReloading() {
        hookManager?.unhookAll()
        hookManager = null
    }

    private fun writeStatusAtomic(
        dataDir: String?,
        ok: Boolean,
        partial: Boolean,
        error: String
    ) {
        if (dataDir.isNullOrBlank()) return
        runCatching {
            val target = File(dataDir, "files/${FanqieConstants.STATUS_FILE_NAME}")
            target.parentFile?.mkdirs()
            val payload = JSONObject()
                .put("ok", ok)
                .put("partial", partial)
                .put("error", error)
                .put("ts", System.currentTimeMillis())
                .toString()
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeText(payload, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.writeText(payload, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }
}
