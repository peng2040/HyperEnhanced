package com.hyper.enhanced.superlyric

import com.hchen.hooktool.HookToolBridge
import com.hchen.hooktool.ModuleConfig
import com.hchen.hooktool.ModuleData
import com.hchen.hooktool.log.XposedLog
import com.hchen.superlyric.core.SuperLyricSystemService
import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.hookkit.FeatureHookPlugin
import com.hyper.enhanced.hookkit.HookRuntimeContext
import com.hyper.enhanced.hookkit.HostStatusWriter
import com.hyper.enhanced.hookkit.SafeHookGuard
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * First-party-only SuperLyric plugin for `publicStable`.
 * Registers ONLY the `system_server` service (`SuperLyricSystemService`) with
 * zero music player hook dependencies (not even `com.miui.player`).
 */
class SuperLyricSystemOnlyPlugin : FeatureHookPlugin {
    override val pluginId: String = PLUGIN_ID
    override val handlesSystemServer: Boolean = true
    override val targetPackages: Set<String> = emptySet()

    private val hookToolConfigured = AtomicBoolean(false)

    override fun onSystemServerStarting(context: HookRuntimeContext) {
        val param = context.systemServerParam ?: return
        val statusWriter = context.statusWriter
        val json = context.configStore.getSystemConfigSnapshot()
        val globalEnabled = json.optBoolean(KEY_GLOBAL_ENABLED, true)
        val masterEnabled = json.optBoolean(KEY_MASTER_ENABLED, true)
        val serviceEnabled = json.optBoolean(KEY_SYSTEM_SERVICE_ENABLED, true)
        val logLevelIndex = json.optInt(KEY_LOG_LEVEL, 0).coerceIn(0, 3)

        if (!(globalEnabled && masterEnabled && serviceEnabled)) {
            writeStatus(statusWriter, ok = true)
            return
        }

        val missingAnchors = findMissingSystemServerAnchors(param.classLoader)
        if (missingAnchors.isNotEmpty()) {
            writeStatus(
                statusWriter,
                ok = false,
                error = "Missing AMS anchors: ${missingAnchors.joinToString(", ")}"
            )
            return
        }

        ensureHookToolReady(context.module, logLevelIndex)
        SafeHookGuard.bindUnitStatus(
            unitId = UNIT_SYSTEM,
            packageName = PKG_SYSTEM,
            statusWriter = statusWriter
        )
        SafeHookGuard.measureInit(
            unitId = UNIT_SYSTEM,
            tag = TAG,
            actionName = "SuperLyricSystemService.install",
            statusWriter = statusWriter,
            packageName = PKG_SYSTEM
        ) {
            ModuleData.setClassLoader(param.classLoader)
            SuperLyricSystemService().install(param)
        }.onSuccess {
            writeStatus(statusWriter, ok = true)
        }.onFailure { t ->
            XposedLog.logE(TAG, "Failed to install SuperLyricSystemService", t)
            writeStatus(statusWriter, ok = false, error = t.message ?: t.javaClass.simpleName)
        }
    }

    private fun findMissingSystemServerAnchors(classLoader: ClassLoader): List<String> {
        val missing = ArrayList<String>()
        val amsClass = runCatching {
            classLoader.loadClass("com.android.server.am.ActivityManagerService")
        }.getOrNull() ?: return listOf("ActivityManagerService")

        if (amsClass.declaredMethods.none { it.name == "attachApplicationLocked" }) {
            missing.add("attachApplicationLocked")
        }
        if (amsClass.declaredMethods.none {
                it.name == "getCommonServicesLocked" && Map::class.java.isAssignableFrom(it.returnType)
            }
        ) {
            missing.add("getCommonServicesLocked")
        }
        return missing
    }

    private fun ensureHookToolReady(module: XposedModule, logLevelIndex: Int) {
        val level = when (logLevelIndex) {
            1 -> ModuleConfig.LOG_W
            2 -> ModuleConfig.LOG_E
            3 -> ModuleConfig.LOG_D
            else -> ModuleConfig.LOG_I
        }
        ModuleConfig.setLogLevel(level)
        ModuleConfig.setShowHookSuccessLog(level == ModuleConfig.LOG_D)
        if (hookToolConfigured.compareAndSet(false, true)) {
            HookToolBridge.attachModule(module)
            ModuleConfig.setLogTag(TAG)
            ModuleConfig.setLogExpandPaths("com.hchen.superlyric.core")
        }
    }

    private fun writeStatus(
        statusWriter: HostStatusWriter,
        ok: Boolean,
        error: String? = null
    ) {
        val state = if (ok) HookHealthState.OK else HookHealthState.FAILED
        val cleanError = error?.replace('\n', ' ')?.replace('\r', ' ')?.trim()?.takeIf { it.isNotEmpty() }
        val payload = if (cleanError == null) {
            """{"ok":$ok,"partial":false,"state":"${state.name}","ts":${System.currentTimeMillis()}}"""
        } else {
            val escaped = cleanError.replace("\\", "\\\\").replace("\"", "\\\"")
            """{"ok":$ok,"partial":false,"state":"${state.name}","ts":${System.currentTimeMillis()},"error":"$escaped"}"""
        }
        val metrics = SafeHookGuard.getUnitMetrics(UNIT_SYSTEM)
        statusWriter.writeStatusFile(File(SYSTEM_STATUS_PATH), payload)
        statusWriter.writeUnitStatus(
            packageName = PKG_SYSTEM,
            unitId = UNIT_SYSTEM,
            state = state,
            error = cleanError,
            initCostMs = metrics?.initCostMs,
            slowCalls = metrics?.slowCalls,
            circuitBroken = metrics?.circuitBroken
        )
    }

    companion object {
        const val PLUGIN_ID = "superlyric"
        const val UNIT_SYSTEM = "superlyric_system"
        private const val PKG_SYSTEM = "system"
        private const val TAG = "HyperEnhanced-SuperLyric"
        private const val SYSTEM_STATUS_PATH = "/data/system/hyper_enhanced/superlyric_status.json"
        private const val KEY_GLOBAL_ENABLED = "globalEnabled"
        private const val KEY_MASTER_ENABLED = "superLyricMasterEnabled"
        private const val KEY_SYSTEM_SERVICE_ENABLED = "superLyricSystemServiceEnabled"
        private const val KEY_LOG_LEVEL = "superLyricLogLevel"
    }
}
