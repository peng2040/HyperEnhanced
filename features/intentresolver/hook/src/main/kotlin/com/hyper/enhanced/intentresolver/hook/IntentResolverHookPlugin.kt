package com.hyper.enhanced.intentresolver.hook

import com.hyper.enhanced.hookkit.FeatureHookPlugin
import com.hyper.enhanced.hookkit.HookRuntimeContext

/**
 * [FeatureHookPlugin] for IntentResolver & Scheme management.
 * Installs the `system_server` rule engine and optional `com.android.intentresolver` panel UI hooks.
 */
class IntentResolverHookPlugin : FeatureHookPlugin {
    override val pluginId: String = PLUGIN_ID
    override val handlesSystemServer: Boolean = true
    override val targetPackages: Set<String> = setOf(PKG_INTENT_RESOLVER)

    @Volatile
    private var systemHook: IntentResolverSystemHook? = null

    @Volatile
    private var uiHook: IntentResolverUiHook? = null

    private fun getOrCreateSystemHook(context: HookRuntimeContext): IntentResolverSystemHook {
        systemHook?.let { return it }
        synchronized(this) {
            systemHook?.let { return it }
            return IntentResolverSystemHook(
                module = context.module,
                configStore = context.configStore,
                statusWriter = context.statusWriter
            ).also { systemHook = it }
        }
    }

    private fun getOrCreateUiHook(context: HookRuntimeContext): IntentResolverUiHook {
        uiHook?.let { return it }
        synchronized(this) {
            uiHook?.let { return it }
            return IntentResolverUiHook(
                module = context.module,
                configStore = context.configStore,
                statusWriter = context.statusWriter
            ).also { uiHook = it }
        }
    }

    override fun onSystemServerStarting(context: HookRuntimeContext) {
        val param = context.systemServerParam ?: return
        getOrCreateSystemHook(context).onSystemServerStarting(param)
    }

    override fun onPackageReady(context: HookRuntimeContext) {
        val cl = context.packageReadyParam?.classLoader ?: return
        getOrCreateUiHook(context).onPackageReady(cl)
    }

    companion object {
        const val PLUGIN_ID = "intent-resolver"
        const val PKG_INTENT_RESOLVER = IntentResolverUiHook.PKG_INTENT_RESOLVER
        const val UNIT_SYSTEM = IntentResolverSystemHook.UNIT_SYSTEM
        const val UNIT_UI = IntentResolverUiHook.UNIT_UI
    }
}
