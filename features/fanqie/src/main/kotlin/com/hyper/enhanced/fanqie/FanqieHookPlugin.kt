package com.hyper.enhanced.fanqie

import com.hyper.enhanced.hookkit.FeatureHookPlugin
import com.hyper.enhanced.hookkit.HookRuntimeContext

/**
 * [FeatureHookPlugin] adapter for FanqieHook (`com.dragon.read`).
 */
class FanqieHookPlugin : FeatureHookPlugin {
    override val pluginId: String = PLUGIN_ID
    override val targetPackages: Set<String> = setOf(FanqieConstants.PKG_FANQIE)

    @Volatile
    private var coordinator: FanqieHookCoordinator? = null

    private fun getOrCreateCoordinator(context: HookRuntimeContext): FanqieHookCoordinator {
        coordinator?.let { return it }
        synchronized(this) {
            coordinator?.let { return it }
            return FanqieHookCoordinator(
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
        const val PLUGIN_ID = "fanqie"
        const val UNIT_ID = "fanqie_reader"
    }
}
