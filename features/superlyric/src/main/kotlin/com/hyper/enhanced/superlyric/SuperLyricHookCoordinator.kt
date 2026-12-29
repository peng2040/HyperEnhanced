package com.hyper.enhanced.superlyric

import android.app.Application
import android.content.Context
import android.os.Process
import com.hchen.hooktool.HookToolBridge
import com.hchen.hooktool.ModuleConfig
import com.hchen.hooktool.ModuleData
import com.hchen.hooktool.log.XposedLog
import com.hchen.superlyric.anchors.DexKitRuntime
import com.hchen.superlyric.core.SuperLyricSystemService
import com.hchen.superlyric.provider.base.MusicProvider
import com.hchen.superlyric.utils.LyricCacheStore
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
class SuperLyricHookCoordinator(private val module: XposedModule) {

    @Volatile
    private var processName: String = ""

    @Volatile
    private var lastApplicationContext: Context? = null

    @Volatile
    private var attachHookHandle: XposedInterface.HookHandle? = null

    private val hookToolConfigured = AtomicBoolean(false)
    private val providers = ConcurrentHashMap<String, MusicProvider>()
    private val cacheMigrationExecutor by lazy {
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "he-superlyric-cache").apply { isDaemon = true }
        }
    }

    fun onSystemServerStarting(param: XposedModuleInterface.SystemServerStartingParam) {
        val config = loadConfigFile(SuperLyricConstants.SYSTEM_CONFIG_PATH)
        if (!config.isSystemServiceEffective()) {
            writeStatus(SuperLyricConstants.SYSTEM_STATUS_PATH, ok = true)
            return
        }
        val missingAnchors = findMissingSystemServerAnchors(param.classLoader)
        if (missingAnchors.isNotEmpty()) {
            val err = "Missing AMS anchors: ${missingAnchors.joinToString(", ")}"
            writeStatus(SuperLyricConstants.SYSTEM_STATUS_PATH, ok = false, error = err)
            return
        }
        ensureHookToolReady(config)
        runCatching {
            ModuleData.setClassLoader(param.classLoader)
            SuperLyricSystemService().install(param)
            writeStatus(SuperLyricConstants.SYSTEM_STATUS_PATH, ok = true)
        }.onFailure { t ->
            XposedLog.logE(TAG, "Failed to install SuperLyricSystemService", t)
            writeStatus(
                SuperLyricConstants.SYSTEM_STATUS_PATH,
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
        val config = loadConfigFile(SuperLyricConstants.hostConfigPath(packageName))
        if (!config.isMusicAppEffective(packageName)) {
            if (!isSecondaryProcess || !File(statusPath).exists()) {
                writeStatus(statusPath, ok = true)
            }
            return false
        }

        ensureHookToolReady(config)
        installApplicationAttachHookIfNeeded(param)

        var ok = false
        var error: String? = null
        try {
            ModuleData.setClassLoader(param.classLoader)
            DexKitRuntime.initialize(param, config.dexKitCacheVersion)

            val existing = providers[packageName]
            if (existing != null) {
                existing.handlePackageReady(param)
                ok = true
            } else {
                val created = SuperLyricRegistry.createProvider(packageName)
                if (created != null) {
                    created.handlePackageReady(param)
                    providers[packageName] = created
                    ok = true
                } else {
                    error = "No provider registered for $packageName"
                }
            }
        } catch (t: Throwable) {
            error = t.message ?: t.javaClass.simpleName
            XposedLog.logE(TAG, "SuperLyric provider failed for $packageName", t)
        } finally {
            DexKitRuntime.close()
        }

        if (!isSecondaryProcess || !File(statusPath).exists() || !ok) {
            writeStatus(statusPath, ok = ok, error = error)
        }
        return ok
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
                    val ctx = chain.getArg(0) as? Context
                    if (ctx != null) {
                        onApplicationCreated(ctx)
                    }
                    chain.proceed()
                }
            }.onFailure { t ->
                XposedLog.logW(TAG, "Failed to hook Application.attach() for $pkg", t)
            }
        }
    }

    fun onApplicationCreated(context: Context) {
        if (lastApplicationContext === context) return
        val pkg = context.packageName
        val provider = providers[pkg] ?: return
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
        val level = if (BuildConfig.DEBUG) {
            ModuleConfig.LOG_D
        } else {
            SuperLyricConfigParser.toHookToolLogLevel(config.logLevel)
        }
        ModuleConfig.setLogLevel(level)
        ModuleConfig.setShowHookSuccessLog(BuildConfig.DEBUG || level == ModuleConfig.LOG_D)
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

    private fun loadConfigFile(path: String): SuperLyricRuntimeConfig {
        val file = File(path)
        if (!file.exists() || !file.canRead()) return SuperLyricRuntimeConfig()
        val text = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
        return SuperLyricConfigParser.parse(text)
    }

    private fun writeStatus(path: String, ok: Boolean, error: String? = null) {
        runCatching {
            val file = File(path)
            val parent = file.parentFile
            parent?.mkdirs()
            val payload = if (error.isNullOrBlank()) {
                """{"ok":$ok,"partial":false,"ts":${System.currentTimeMillis()}}"""
            } else {
                val escaped = error
                    .replace("\\", "\\\\")
                    .replace("\"", "\\\"")
                    .replace("\n", " ")
                    .replace("\r", " ")
                """{"ok":$ok,"partial":false,"ts":${System.currentTimeMillis()},"error":"$escaped"}"""
            }
            val tmp = File(parent, "${file.name}.${Process.myPid()}.tmp")
            tmp.writeText(payload, Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(payload, Charsets.UTF_8)
                runCatching { tmp.delete() }
            }
        }
    }

    companion object {
        private const val TAG = "HyperEnhanced-SuperLyric"
    }
}
