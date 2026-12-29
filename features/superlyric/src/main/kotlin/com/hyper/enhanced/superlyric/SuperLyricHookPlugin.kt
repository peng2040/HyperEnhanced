package com.hyper.enhanced.superlyric

import com.hyper.enhanced.hookkit.FeatureHookPlugin
import com.hyper.enhanced.hookkit.HookRuntimeContext

/**
 * [FeatureHookPlugin] adapter for SuperLyric covering `system_server` and all 14 supported music apps.
 * Encapsulates all 7 upstream submodules internally without exposing them as `api`.
 */
class SuperLyricHookPlugin : FeatureHookPlugin {
    override val pluginId: String = PLUGIN_ID
    override val handlesSystemServer: Boolean = true
    override val targetPackages: Set<String> = SuperLyricRegistry.supportedPackages()

    @Volatile
    private var coordinator: SuperLyricHookCoordinator? = null

    private fun getOrCreateCoordinator(context: HookRuntimeContext): SuperLyricHookCoordinator {
        coordinator?.let { return it }
        synchronized(this) {
            coordinator?.let { return it }
            return SuperLyricHookCoordinator(
                module = context.module,
                configStore = context.configStore,
                statusWriter = context.statusWriter
            ).also { coordinator = it }
        }
    }

    override fun onSystemServerStarting(context: HookRuntimeContext) {
        val param = context.systemServerParam ?: return
        getOrCreateCoordinator(context).onSystemServerStarting(param)
    }

    override fun onPackageReady(context: HookRuntimeContext) {
        val param = context.packageReadyParam ?: return
        getOrCreateCoordinator(context).onPackageReady(param, context.processName)
    }

    companion object {
        const val PLUGIN_ID = "superlyric"
    }
}
