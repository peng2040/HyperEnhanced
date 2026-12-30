package com.hyper.enhanced.intentresolver.hook

import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.hookkit.FeatureHookPlugin
import com.hyper.enhanced.hookkit.HookRuntimeContext

/**
 * [FeatureHookPlugin] for IntentResolver & Scheme management.
 * Milestone 2 installs the `system_server` rule engine and reserves the
 * `com.android.intentresolver` unit status file for Milestone 3 panel hooks.
 */
class IntentResolverHookPlugin : FeatureHookPlugin {
    override val pluginId: String = PLUGIN_ID
    override val handlesSystemServer: Boolean = true
    override val targetPackages: Set<String> = setOf(PKG_INTENT_RESOLVER)

    @Volatile
    private var systemHook: IntentResolverSystemHook? = null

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

    override fun onSystemServerStarting(context: HookRuntimeContext) {
        val param = context.systemServerParam ?: return
        getOrCreateSystemHook(context).onSystemServerStarting(param)
    }

    override fun onPackageReady(context: HookRuntimeContext) {
        // Milestone 3 will attach HyperOS 4 IntentResolver UI hooks after inspecting device APK.
        runCatching {
            context.statusWriter.writeUnitStatus(
                packageName = PKG_INTENT_RESOLVER,
                unitId = UNIT_UI,
                state = HookHealthState.OK,
                error = null
            )
        }
    }

    companion object {
        const val PLUGIN_ID = "intent-resolver"
        const val PKG_INTENT_RESOLVER = "com.android.intentresolver"
        const val UNIT_SYSTEM = IntentResolverSystemHook.UNIT_SYSTEM
        const val UNIT_UI = "intentresolver_ui"
    }
}
