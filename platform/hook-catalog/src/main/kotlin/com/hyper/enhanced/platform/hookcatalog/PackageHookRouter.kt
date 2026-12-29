package com.hyper.enhanced.platform.hookcatalog

import com.hyper.enhanced.hookkit.FeatureHookPlugin
import com.hyper.enhanced.hookkit.HookRuntimeContext
import com.hyper.enhanced.hookkit.SafeHookGuard

/**
 * 单个插件分发结果。
 */
data class PluginDispatchResult(
    val pluginId: String,
    val succeeded: Boolean,
    val error: Throwable? = null
)

/**
 * 统一 Hook 路由器：按 `onSystemServerStarting` / `onPackageReady` 分发给已注册插件，
 * 并在每个插件外围套用 [SafeHookGuard] 做异常隔离，防止单一插件拖垮同宿主其他插件。
 */
class PackageHookRouter(
    private val catalog: PackageHookCatalog
) {
    fun dispatchSystemServerStarting(context: HookRuntimeContext): List<PluginDispatchResult> {
        return dispatchPlugins(
            plugins = catalog.systemServerPlugins,
            phase = "onSystemServerStarting"
        ) { plugin ->
            plugin.onSystemServerStarting(context)
        }
    }

    fun dispatchPackageReady(
        packageName: String,
        context: HookRuntimeContext
    ): List<PluginDispatchResult> {
        return dispatchPlugins(
            plugins = catalog.pluginsForPackage(packageName),
            phase = "onPackageReady($packageName)"
        ) { plugin ->
            plugin.onPackageReady(context)
        }
    }

    internal fun dispatchPlugins(
        plugins: List<FeatureHookPlugin>,
        phase: String,
        invoker: (FeatureHookPlugin) -> Unit
    ): List<PluginDispatchResult> {
        if (plugins.isEmpty()) return emptyList()
        val results = ArrayList<PluginDispatchResult>(plugins.size)
        for (plugin in plugins) {
            var caught: Throwable? = null
            val ok = SafeHookGuard.runSafely(
                tag = TAG,
                actionName = "${plugin.pluginId}:$phase",
                onError = { caught = it }
            ) {
                invoker(plugin)
            }
            results.add(
                PluginDispatchResult(
                    pluginId = plugin.pluginId,
                    succeeded = ok,
                    error = caught
                )
            )
        }
        return results
    }

    companion object {
        private const val TAG = "PackageHookRouter"
    }
}
