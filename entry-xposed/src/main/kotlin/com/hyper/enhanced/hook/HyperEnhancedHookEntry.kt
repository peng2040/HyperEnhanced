package com.hyper.enhanced.hook

import com.hyper.enhanced.bilibili.BilibiliHookPlugin
import com.hyper.enhanced.calendar.hook.CalendarHookPlugin
import com.hyper.enhanced.coolapk.CoolApkHookPlugin
import com.hyper.enhanced.fanqie.FanqieHookPlugin
import com.hyper.enhanced.hookkit.HookRuntimeContext
import com.hyper.enhanced.hookkit.HostConfigStore
import com.hyper.enhanced.hookkit.HostStatusWriter
import com.hyper.enhanced.intentresolver.hook.IntentResolverHookPlugin
import com.hyper.enhanced.passkey.PasskeyHookPlugin
import com.hyper.enhanced.platform.hookcatalog.PackageHookCatalog
import com.hyper.enhanced.platform.hookcatalog.PackageHookRouter
import com.hyper.enhanced.reminder.hook.DeskClockHookPlugin
import com.hyper.enhanced.superlyric.SuperLyricHookPlugin
import com.hyper.enhanced.systemtweaks.SystemTweaksHookPlugins
import com.hyper.enhanced.systemuiicons.SystemUiIconsHookPlugin
import com.hyper.enhanced.xiaoai.hook.XiaoAiHookPlugin
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface

/**
 * Builds the immutable [PackageHookCatalog] containing all HyperEnhanced Java hook plugins.
 */
object HyperEnhancedHookCatalog {
    fun buildDefault(): PackageHookCatalog {
        val builder = PackageHookCatalog.builder()
            .registerPlugin(CalendarHookPlugin())
            .registerPlugin(XiaoAiHookPlugin())
            .registerPlugin(DeskClockHookPlugin())
            .registerPlugin(IntentResolverHookPlugin())
            .registerPlugin(PasskeyHookPlugin())
            .registerPlugin(FanqieHookPlugin())
            .registerPlugin(CoolApkHookPlugin())
            .registerPlugin(BilibiliHookPlugin())
            .registerPlugin(SystemUiIconsHookPlugin())
            .registerPlugin(SuperLyricHookPlugin())
        for (plugin in SystemTweaksHookPlugins.all()) {
            builder.registerPlugin(plugin)
        }
        return builder.build()
    }
}

/**
 * Thin libxposed entry point matching `META-INF/xposed/java_init.list`.
 * Delegates all lifecycle events to [PackageHookRouter] with per-plugin fault isolation.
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
        runCatching { super.onModuleLoaded(param) }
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
