package com.hyper.enhanced.hookkit

import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface

/**
 * Shared runtime context passed to each [FeatureHookPlugin] by the hook router.
 */
class HookRuntimeContext(
    val module: XposedModule,
    val processName: String,
    val configStore: HostConfigStore = HostConfigStore(),
    val statusWriter: HostStatusWriter = HostStatusWriter(),
    val systemServerParam: XposedModuleInterface.SystemServerStartingParam? = null,
    val packageLoadedParam: XposedModuleInterface.PackageLoadedParam? = null,
    val packageReadyParam: XposedModuleInterface.PackageReadyParam? = null
) {
    fun withSystemServerParam(
        param: XposedModuleInterface.SystemServerStartingParam
    ): HookRuntimeContext = HookRuntimeContext(
        module = module,
        processName = processName,
        configStore = configStore,
        statusWriter = statusWriter,
        systemServerParam = param,
        packageLoadedParam = null,
        packageReadyParam = null
    )

    fun withPackageLoadedParam(
        param: XposedModuleInterface.PackageLoadedParam
    ): HookRuntimeContext = HookRuntimeContext(
        module = module,
        processName = processName,
        configStore = configStore,
        statusWriter = statusWriter,
        systemServerParam = null,
        packageLoadedParam = param,
        packageReadyParam = null
    )

    fun withPackageReadyParam(
        param: XposedModuleInterface.PackageReadyParam
    ): HookRuntimeContext = HookRuntimeContext(
        module = module,
        processName = processName,
        configStore = configStore,
        statusWriter = statusWriter,
        systemServerParam = null,
        packageLoadedParam = null,
        packageReadyParam = param
    )
}

/**
 * Feature-agnostic Xposed hook plugin contract.
 * Domain plugins register into `:platform:hook-catalog` and are invoked via `:entry-xposed`.
 */
interface FeatureHookPlugin {
    val pluginId: String
    val targetPackages: Set<String> get() = emptySet()
    val handlesSystemServer: Boolean get() = false

    fun onSystemServerStarting(context: HookRuntimeContext) {}
    fun onPackageLoaded(context: HookRuntimeContext) {}
    fun onPackageReady(context: HookRuntimeContext) {}
}
