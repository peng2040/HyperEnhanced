package com.hyper.enhanced.coolapk

import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.hookkit.HostConfigStore
import com.hyper.enhanced.hookkit.HostStatusWriter
import com.hyper.enhanced.hookkit.SafeHookGuard
import com.hyper.enhanced.logging.HyperLog
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import io.github.yylsping.coolapkpurifier.CoolapkPurifierBridge
import java.io.File

/**
 * Thin HyperEnhanced coordinator bridging three-layer gating and exclusive status
 * reporting into the ported `yylsping/coolapk-purifier` core engine.
 */
class CoolApkHookCoordinator(
    private val module: XposedModule,
    private val configStore: HostConfigStore = HostConfigStore(),
    private val statusWriter: HostStatusWriter = HostStatusWriter(),
    private val bridgeInstaller: BridgeInstaller = DefaultBridgeInstaller
) {
    fun interface BridgeInstaller {
        fun install(
            module: XposedModule,
            primaryLoader: ClassLoader,
            moduleInfo: android.content.pm.ApplicationInfo?,
            moduleVersionCode: Long,
            authoritativeConfigJson: ByteArray,
            statusCallback: CoolapkPurifierBridge.StatusCallback
        ): Boolean
    }

    fun onPackageReady(param: XposedModuleInterface.PackageReadyParam, processName: String) {
        val packageName = param.packageName
        if (packageName != CoolApkConstants.PKG_COOLAPK || !param.isFirstPackage) return
        if (processName.isNotBlank() && processName != CoolApkConstants.PKG_COOLAPK) return

        // FIRST LINE: lock-free snapshot config read and three-layer gate check.
        val dataDir = param.applicationInfo.dataDir
        val rawJson = if (!dataDir.isNullOrBlank()) {
            configStore.getFileSnapshot(File(dataDir, "files/${CoolApkConstants.CONFIG_FILE_NAME}"))
        } else {
            configStore.getHostConfigSnapshot(packageName)
        }
        val config = CoolApkConfigParser.parseJson(rawJson)

        // Zero-side-effect exit when all effective switches are off:
        // no hooks, no DexKit native load, no background workers.
        if (!config.hasAnyActiveFeature) {
            writeStatus(dataDir, HookHealthState.OK, error = null)
            HyperLog.i(TAG, "CoolApk purifier disabled by three-layer gate; skipped with zero hooks")
            return
        }

        SafeHookGuard.bindUnitStatus(
            unitId = CoolApkConstants.UNIT_ID,
            packageName = CoolApkConstants.PKG_COOLAPK,
            statusWriter = statusWriter
        )
        SafeHookGuard.measureInit(
            unitId = CoolApkConstants.UNIT_ID,
            tag = TAG,
            actionName = "installCoolApkPurifier",
            statusWriter = statusWriter,
            packageName = CoolApkConstants.PKG_COOLAPK,
            onError = { tr ->
                val msg = tr.message?.takeIf { it.isNotBlank() } ?: tr.javaClass.simpleName
                writeStatus(dataDir, HookHealthState.FAILED, msg)
            }
        ) {
            val moduleInfo = runCatching { module.getModuleApplicationInfo() }.getOrNull()
            val moduleVersionCode = runCatching {
                moduleInfo?.sourceDir
                    ?.let { File(it).lastModified() }
                    ?.takeIf { it > 0L }
                    ?: 1L
            }.getOrDefault(1L)
            val authoritativeBytes = CoolApkConfigParser.toUpstreamPurifierJsonBytes(config)

            val installed = bridgeInstaller.install(
                module = module,
                primaryLoader = param.classLoader,
                moduleInfo = moduleInfo,
                moduleVersionCode = moduleVersionCode,
                authoritativeConfigJson = authoritativeBytes,
                statusCallback = CoolapkPurifierBridge.StatusCallback { ok, partial, error ->
                    val state = when {
                        !ok -> HookHealthState.FAILED
                        partial -> HookHealthState.PARTIAL
                        else -> HookHealthState.OK
                    }
                    writeStatus(dataDir, state, error)
                }
            )
            if (!installed) {
                writeStatus(dataDir, HookHealthState.FAILED, "酷安净化桥接初始化失败")
            }
        }
    }

    internal fun writeStatus(
        dataDir: String?,
        state: HookHealthState,
        error: String?
    ) {
        val cleanError = error?.takeIf { it.isNotBlank() }
        val metrics = SafeHookGuard.getUnitMetrics(CoolApkConstants.UNIT_ID)
        val written = statusWriter.writeUnitStatus(
            packageName = CoolApkConstants.PKG_COOLAPK,
            unitId = CoolApkConstants.UNIT_ID,
            state = state,
            error = cleanError,
            initCostMs = metrics?.initCostMs,
            slowCalls = metrics?.slowCalls,
            circuitBroken = metrics?.circuitBroken
        )
        if (written == null && !dataDir.isNullOrBlank()) {
            val unitTarget = File(
                dataDir,
                "files/hyper_enhanced_status_${CoolApkConstants.UNIT_ID}.json"
            )
            val payload = org.json.JSONObject().apply {
                put("unitId", CoolApkConstants.UNIT_ID)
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

    private object DefaultBridgeInstaller : BridgeInstaller {
        override fun install(
            module: XposedModule,
            primaryLoader: ClassLoader,
            moduleInfo: android.content.pm.ApplicationInfo?,
            moduleVersionCode: Long,
            authoritativeConfigJson: ByteArray,
            statusCallback: CoolapkPurifierBridge.StatusCallback
        ): Boolean = CoolapkPurifierBridge.install(
            module,
            primaryLoader,
            moduleInfo,
            moduleVersionCode,
            authoritativeConfigJson,
            statusCallback
        )
    }

    private companion object {
        const val TAG = "CoolApkHookCoordinator"
    }
}
