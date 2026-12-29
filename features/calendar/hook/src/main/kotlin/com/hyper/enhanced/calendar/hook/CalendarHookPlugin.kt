package com.hyper.enhanced.calendar.hook

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.hyper.enhanced.contract.BridgeRoute
import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.hookkit.FeatureHookPlugin
import com.hyper.enhanced.hookkit.HookRuntimeContext
import com.hyper.enhanced.hookkit.NativePrefItem
import com.hyper.enhanced.hookkit.NativePreferenceInjector
import com.hyper.enhanced.hookkit.ThreeLayerGate
import io.github.libxposed.api.XposedModule
import org.json.JSONObject
import java.lang.ref.WeakReference

/**
 * Xiaomi Calendar settings preference injection plugin.
 * Exclusively owns unit status `calendar_settings` while also writing legacy status for compat.
 */
class CalendarHookPlugin : FeatureHookPlugin {
    override val pluginId: String = PLUGIN_ID
    override val targetPackages: Set<String> = setOf(PKG_CALENDAR)

    override fun onPackageReady(context: HookRuntimeContext) {
        val param = context.packageReadyParam ?: return
        if (!param.isFirstPackage || param.packageName != PKG_CALENDAR) return

        val config = context.configStore.loadHostConfig(PKG_CALENDAR)
        val items = buildCalendarPrefItems(config)
        if (items.isEmpty()) {
            logInfo(context.module, "Calendar hooks disabled by config, skipping registration")
            writeStatus(context, HookHealthState.OK, error = null)
            return
        }

        val classLoader = param.classLoader
        logInfo(context.module, "Installing HyperEnhanced hooks in $PKG_CALENDAR")
        runCatching {
            val actClass = classLoader.loadClass(CALENDAR_SETTINGS_ACTIVITY)
            val onCreateMethod = actClass.getDeclaredMethod("onCreate", Bundle::class.java)
            context.module.hook(onCreateMethod).intercept { chain ->
                val result = chain.proceed()
                val activity = chain.thisObject as? Activity
                if (activity != null) {
                    val actRef = WeakReference(activity)
                    Handler(Looper.getMainLooper()).postDelayed({
                        val act = actRef.get() ?: return@postDelayed
                        if (act.isFinishing || act.isDestroyed) return@postDelayed
                        runCatching {
                            injectIntoCalendarSettingsActivity(context, classLoader, act)
                        }.onFailure { t ->
                            logError(context.module, "Calendar settings injection failed: ${t.message}", t)
                        }
                    }, INJECT_DELAY_MS)
                }
                result
            }
            writeStatus(context, HookHealthState.OK, error = null)
            logInfo(context.module, "Hooked $CALENDAR_SETTINGS_ACTIVITY.onCreate")
        }.onFailure { t ->
            writeStatus(context, HookHealthState.FAILED, error = t.message ?: t.javaClass.simpleName)
            logError(context.module, "Failed to hook $CALENDAR_SETTINGS_ACTIVITY.onCreate: ${t.message}", t)
        }
    }

    private fun injectIntoCalendarSettingsActivity(
        context: HookRuntimeContext,
        classLoader: ClassLoader,
        activity: Activity
    ) {
        val latest = context.configStore.loadHostConfig(PKG_CALENDAR)
        val items = buildCalendarPrefItems(latest)
        if (items.isEmpty()) return
        NativePreferenceInjector.injectNativePreferenceCategory(
            classLoader = classLoader,
            activity = activity,
            categoryKey = CATEGORY_KEY,
            categoryTitle = CATEGORY_TITLE,
            items = items
        )
    }

    private fun writeStatus(
        context: HookRuntimeContext,
        state: HookHealthState,
        error: String?
    ) {
        context.statusWriter.writeUnitStatus(
            packageName = PKG_CALENDAR,
            unitId = UNIT_ID,
            state = state,
            error = error
        )
        context.statusWriter.writeLegacyStatus(
            packageName = PKG_CALENDAR,
            ok = state != HookHealthState.FAILED,
            partial = state == HookHealthState.PARTIAL,
            error = error
        )
    }

    private fun logInfo(module: XposedModule, msg: String) {
        runCatching {
            Log.i(TAG, msg)
            module.log(Log.INFO, TAG, msg)
        }
    }

    private fun logError(module: XposedModule, msg: String, t: Throwable) {
        runCatching {
            Log.e(TAG, msg, t)
            module.log(Log.ERROR, TAG, msg, t)
        }
    }

    companion object {
        const val PLUGIN_ID = "calendar"
        const val UNIT_ID = "calendar_settings"
        const val PKG_CALENDAR = "com.android.calendar"

        private const val TAG = "HyperEnhancedCalendar"
        private const val CALENDAR_SETTINGS_ACTIVITY =
            "com.android.calendar.settings.CalendarActionbarSettingsActivity"
        private const val CATEGORY_KEY = "he_calendar_category"
        private const val CATEGORY_TITLE = "HyperEnhanced 增强"
        private const val INJECT_DELAY_MS = 350L

        internal const val KEY_MASTER = "calendarMasterEnabled"
        internal const val KEY_INJECT_ICS_IMPORT = "calendarInjectIcsImport"
        internal const val KEY_INJECT_PRESETS = "calendarInjectPresets"
        internal const val KEY_INJECT_EXPORT = "calendarInjectExport"

        internal fun buildCalendarPrefItems(config: JSONObject): List<NativePrefItem> = buildList {
            if (ThreeLayerGate.isEnabled(config, KEY_MASTER, KEY_INJECT_ICS_IMPORT)) {
                add(
                    NativePrefItem(
                        key = "he_calendar_import_ics",
                        title = ".ics 文件导入",
                        summary = "选择本地 .ics 文件并导入为独立合订集",
                        bridgeMode = BridgeRoute.MODE_CALENDAR_IMPORT,
                        order = 1
                    )
                )
            }
            if (ThreeLayerGate.isEnabled(config, KEY_MASTER, KEY_INJECT_PRESETS)) {
                add(
                    NativePrefItem(
                        key = "he_calendar_presets",
                        title = "预设与合订集管理",
                        summary = "课程表、历史上的今天、节假日、农历与在线订阅导入或整组删除",
                        bridgeMode = BridgeRoute.MODE_CALENDAR_PRESETS,
                        order = 2
                    )
                )
            }
            if (ThreeLayerGate.isEnabled(config, KEY_MASTER, KEY_INJECT_EXPORT)) {
                add(
                    NativePrefItem(
                        key = "he_calendar_export_ics",
                        title = "导出日历为 .ics",
                        summary = "将任意日历或合订集导出为标准 .ics 文件",
                        bridgeMode = BridgeRoute.MODE_CALENDAR_EXPORT,
                        order = 3
                    )
                )
            }
        }
    }
}
