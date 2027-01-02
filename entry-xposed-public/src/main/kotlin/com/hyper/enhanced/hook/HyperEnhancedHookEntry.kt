package com.hyper.enhanced.hook

import com.hyper.enhanced.calendar.hook.CalendarHookPlugin
import com.hyper.enhanced.hookkit.HookRuntimeContext
import com.hyper.enhanced.hookkit.HostConfigStore
import com.hyper.enhanced.hookkit.HostStatusWriter
import com.hyper.enhanced.intentresolver.hook.IntentResolverHookPlugin
import com.hyper.enhanced.passkey.PasskeyHookPlugin
import com.hyper.enhanced.platform.hookcatalog.PackageHookCatalog
import com.hyper.enhanced.platform.hookcatalog.PackageHookRouter
import com.hyper.enhanced.reminder.hook.DeskClockHookPlugin
import com.hyper.enhanced.superlyric.SuperLyricSystemOnlyPlugin
import com.hyper.enhanced.systemtweaks.SystemTweaksHookPlugins
import com.hyper.enhanced.systemuiicons.SystemUiIconsHookPlugin
import com.hyper.enhanced.xiaoai.hook.XiaoAiHookPlugin
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface

/**
 * First-party-only [PackageHookCatalog] for `publicStable`.
 * Strictly excludes all third-party app hooks and all music player hooks.
 */
object HyperEnhancedHookCatalog {
    fun buildDefault(): PackageHookCatalog {
        val builder = PackageHookCatalog.builder()
            .registerPlugin(CalendarHookPlugin())
            .registerPlugin(XiaoAiHookPlugin())
            .registerPlugin(DeskClockHookPlugin())
            .registerPlugin(IntentResolverHookPlugin())
            .registerPlugin(PasskeyHookPlugin())
            .registerPlugin(SystemUiIconsHookPlugin())
            .registerPlugin(SuperLyricSystemOnlyPlugin())
        for (plugin in SystemTweaksHookPlugins.all()) {
            builder.registerPlugin(plugin)
        }
        return builder.build()
    }
}

/**
 * Thin libxposed entry point matching `META-INF/xposed/java_init.list` for `publicStable`.
 */
class HyperEnhancedHookEntry : XposedModule() {

    private val configStore = HostConfigStore()
    private val statusWriter = HostStatusWriter()
    private val router: PackageHookRouter by lazy {
        PackageHookRouter(HyperEnhancedHookCatalog.buildDefault())
    }

    @Volatile
    private var loadedProcessName: String = ""

    private fun baseContext(): HookRuntimeContext = HookRuntimeContext(
        module = this,
        processName = loadedProcessName,
        configStore = configStore,
        statusWriter = statusWriter
    )

    override fun onModuleLoaded(param: XposedModuleInterface.ModuleLoadedParam) {
        try {
            super.onModuleLoaded(param)
        } catch (_: Throwable) {
        }
        loadedProcessName = param.processName
    }

    override fun onSystemServerStarting(param: XposedModuleInterface.SystemServerStartingParam) {
        router.dispatchSystemServerStarting(baseContext().withSystemServerParam(param))
    }

    override fun onPackageLoaded(param: XposedModuleInterface.PackageLoadedParam) {
        if (!param.isFirstPackage) return
        router.dispatchPackageLoaded(param.packageName, baseContext().withPackageLoadedParam(param))
    }

    override fun onPackageReady(param: XposedModuleInterface.PackageReadyParam) {
        if (!param.isFirstPackage) return
        router.dispatchPackageReady(param.packageName, baseContext().withPackageReadyParam(param))
    }
}
