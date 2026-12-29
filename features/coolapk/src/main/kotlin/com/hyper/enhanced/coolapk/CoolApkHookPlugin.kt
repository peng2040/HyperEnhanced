package com.hyper.enhanced.coolapk

import com.hyper.enhanced.hookkit.FeatureHookPlugin
import com.hyper.enhanced.hookkit.HookRuntimeContext

/**
 * [FeatureHookPlugin] adapter for CoolApk ad purifier (`com.coolapk.market`).
 *
 * Wraps the ported `yylsping/coolapk-purifier` (MIT) engine behind HyperEnhanced's
 * three-layer gate and exclusive `coolapk_purifier` health status file.
 */
class CoolApkHookPlugin : FeatureHookPlugin {
    override val pluginId: String = CoolApkConstants.PLUGIN_ID
    override val targetPackages: Set<String> = setOf(CoolApkConstants.PKG_COOLAPK)

    @Volatile
    private var coordinator: CoolApkHookCoordinator? = null

    private fun getOrCreateCoordinator(context: HookRuntimeContext): CoolApkHookCoordinator {
        coordinator?.let { return it }
        synchronized(this) {
            coordinator?.let { return it }
            return CoolApkHookCoordinator(
                module = context.module,
                configStore = context.configStore,
                statusWriter = context.statusWriter
            ).also { coordinator = it }
        }
    }

    override fun onPackageReady(context: HookRuntimeContext) {
        val param = context.packageReadyParam ?: return
        getOrCreateCoordinator(context).onPackageReady(param, context.processName)
    }

    companion object {
        const val PLUGIN_ID = CoolApkConstants.PLUGIN_ID
        const val UNIT_ID = CoolApkConstants.UNIT_ID
    }
}
