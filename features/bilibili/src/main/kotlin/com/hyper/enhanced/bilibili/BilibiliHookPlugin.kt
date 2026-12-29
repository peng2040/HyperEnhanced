package com.hyper.enhanced.bilibili

import com.hyper.enhanced.hookkit.FeatureHookPlugin
import com.hyper.enhanced.hookkit.HookRuntimeContext

/**
 * [FeatureHookPlugin] adapter for Bilibili ad purifier (`tv.danmaku.bili`).
 */
class BilibiliHookPlugin : FeatureHookPlugin {
    override val pluginId: String = BilibiliConstants.PLUGIN_ID
    override val targetPackages: Set<String> = setOf(BilibiliConstants.PKG_BILIBILI)

    @Volatile
    private var coordinator: BilibiliHookCoordinator? = null

    private fun getOrCreateCoordinator(context: HookRuntimeContext): BilibiliHookCoordinator {
        coordinator?.let { return it }
        synchronized(this) {
            coordinator?.let { return it }
            return BilibiliHookCoordinator(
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
        const val PLUGIN_ID = BilibiliConstants.PLUGIN_ID
        const val UNIT_ID = BilibiliConstants.UNIT_ID
    }
}
