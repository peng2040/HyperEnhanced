package com.hyper.enhanced.reminder.hook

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
import com.hyper.enhanced.hookkit.SafeHookGuard
import com.hyper.enhanced.hookkit.ThreeLayerGate
import io.github.libxposed.api.XposedModule
import org.json.JSONObject
import java.lang.ref.WeakReference

/**
 * Xiaomi DeskClock settings preference injection + managed alarm banner plugin.
 * Preserves managed alarm external IDs 910401 (morning) and 910402 (noon).
 *
 * Non-blocking guarantees:
 * - Config reads in hot callbacks use lock-free `HostConfigStore.getHostConfigSnapshot(..., allowBlockingColdLoad = false)`.
 * - Status writes go through async debounced `HostStatusWriter` with `initCostMs`/`slowCalls`/`circuitBroken`.
 * - Every intercept callback is protected by `SafeHookGuard.guardCall` (reentrancy + slow-call + circuit-breaker Fail-Open).
 */
class DeskClockHookPlugin : FeatureHookPlugin {
    override val pluginId: String = PLUGIN_ID
    override val targetPackages: Set<String> = setOf(PKG_DESKCLOCK)

    override fun onPackageReady(context: HookRuntimeContext) {
        val param = context.packageReadyParam ?: return
        if (!param.isFirstPackage || param.packageName != PKG_DESKCLOCK) return

        val initStartNs = System.nanoTime()
        SafeHookGuard.bindUnitStatus(
            unitId = UNIT_ID,
            packageName = PKG_DESKCLOCK,
            statusWriter = context.statusWriter,
            deviceProtected = false,
            degradedState = HookHealthState.PARTIAL
        )

        val classLoader = param.classLoader
        val config = context.configStore.preloadHostConfig(PKG_DESKCLOCK)
        val injectControlEnabled = ThreeLayerGate.isEnabled(
            config,
            KEY_MASTER,
            KEY_INJECT_ALARM_CONTROL
        )
        val showManagedHintEnabled = ThreeLayerGate.isEnabled(
            config,
            KEY_MASTER,
            KEY_SHOW_MANAGED_HINT
        )
        if (!injectControlEnabled && !showManagedHintEnabled) {
            logInfo(context.module, "DeskClock hooks disabled by config, skipping registration")
            val initCostMs = ((System.nanoTime() - initStartNs) / 1_000_000L).coerceAtLeast(0L)
            SafeHookGuard.recordInitCost(UNIT_ID, initCostMs)
            writeStatus(context, HookHealthState.OK, error = null, initCostMs = initCostMs)
            return
        }

        logInfo(context.module, "Installing HyperEnhanced hooks in $PKG_DESKCLOCK")
        var attempted = 0
        var hookedCount = 0
        var lastErr: String? = null
        if (injectControlEnabled) {
            val targetActivities = listOf(
                DESKCLOCK_SETTINGS_ACTIVITY,
                DESKCLOCK_ALARM_SETTINGS_ACTIVITY
            )
            for (actName in targetActivities) {
                attempted++
                runCatching {
                    val actClass = classLoader.loadClass(actName)
                    val onCreateMethod = actClass.getDeclaredMethod("onCreate", Bundle::class.java)
                    context.module.hook(onCreateMethod).intercept { chain ->
                        SafeHookGuard.guardCall(
                            unitId = UNIT_ID,
                            tag = TAG,
                            actionName = "DeskClockSettings.onCreate",
                            bypass = { chain.proceed() }
                        ) {
                            val result = chain.proceed()
                            val activity = chain.thisObject as? Activity
                            if (activity != null) {
                                val actRef = WeakReference(activity)
                                Handler(Looper.getMainLooper()).postDelayed({
                                    val act = actRef.get() ?: return@postDelayed
                                    if (act.isFinishing || act.isDestroyed) return@postDelayed
                                    SafeHookGuard.guardRun(
                                        unitId = UNIT_ID,
                                        tag = TAG,
                                        actionName = "DeskClockSettings.injectPrefs",
                                        onError = { t ->
                                            logError(
                                                context.module,
                                                "DeskClock settings injection failed ($actName): ${t.message}",
                                                t
                                            )
                                        }
                                    ) {
                                        injectIntoDeskClockSettingsActivity(context, classLoader, act)
                                    }
                                }, INJECT_DELAY_MS)
                            }
                            result
                        }
                    }
                    hookedCount++
                    logInfo(context.module, "Hooked $actName.onCreate")
                }.onFailure { t ->
                    lastErr = t.message ?: t.javaClass.simpleName
                    logError(context.module, "Failed to hook $actName.onCreate: ${t.message}", t)
                }
            }
        }
        if (showManagedHintEnabled) {
            attempted++
            val installedManaged = DeskClockManagedAlarmHook.install(
                module = context.module,
                classLoader = classLoader,
                isFeatureEnabled = {
                    val latest = context.configStore.getHostConfigSnapshot(
                        PKG_DESKCLOCK,
                        allowBlockingColdLoad = false
                    )
                    ThreeLayerGate.isEnabled(latest, KEY_MASTER, KEY_SHOW_MANAGED_HINT)
                },
                onOpenAlarmControl = { ctx ->
                    NativePreferenceInjector.launchBridgeActivity(ctx, BridgeRoute.MODE_CLASS_ALARM_CONTROL)
                },
                logInfo = { msg -> logInfo(context.module, msg) },
                logError = { msg, t -> logError(context.module, msg, t) }
            )
            if (installedManaged) {
                hookedCount++
            } else if (lastErr == null) {
                lastErr = "DeskClock managed alarm hook failed"
            }
        }

        val initCostMs = ((System.nanoTime() - initStartNs) / 1_000_000L).coerceAtLeast(0L)
        SafeHookGuard.recordInitCost(UNIT_ID, initCostMs)

        val state = when {
            attempted == 0 -> HookHealthState.OK
            hookedCount == 0 -> HookHealthState.FAILED
            hookedCount < attempted -> HookHealthState.PARTIAL
            else -> HookHealthState.OK
        }
        val err = if (state != HookHealthState.OK) lastErr ?: "No DeskClock hooks installed" else null
        writeStatus(context, state, err, initCostMs = initCostMs)
    }

    private fun injectIntoDeskClockSettingsActivity(
        context: HookRuntimeContext,
        classLoader: ClassLoader,
        activity: Activity
    ) {
        val latest = context.configStore.getHostConfigSnapshot(
            PKG_DESKCLOCK,
            allowBlockingColdLoad = false
        )
        val items = buildDeskClockPrefItems(latest)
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
        error: String?,
        initCostMs: Long
    ) {
        val metrics = SafeHookGuard.getUnitMetrics(UNIT_ID)
        context.statusWriter.writeUnitStatus(
            packageName = PKG_DESKCLOCK,
            unitId = UNIT_ID,
            state = state,
            error = error,
            initCostMs = initCostMs,
            slowCalls = metrics?.slowCalls ?: 0L,
            circuitBroken = metrics?.circuitBroken ?: false
        )
        context.statusWriter.writeLegacyStatus(
            packageName = PKG_DESKCLOCK,
            ok = state != HookHealthState.FAILED,
            partial = state == HookHealthState.PARTIAL,
            error = error,
            initCostMs = initCostMs,
            slowCalls = metrics?.slowCalls ?: 0L,
            circuitBroken = metrics?.circuitBroken ?: false
        )
    }

    private fun logInfo(module: XposedModule, msg: String) {
        runCatching {
            Log.i(TAG, msg)
            module.log(Log.INFO, TAG, msg)
        }
    }

    private fun logError(module: XposedModule, msg: String, t: Throwable? = null) {
        runCatching {
            if (t != null) {
                Log.e(TAG, msg, t)
                module.log(Log.ERROR, TAG, msg, t)
            } else {
                Log.e(TAG, msg)
                module.log(Log.ERROR, TAG, msg)
            }
        }
    }

    companion object {
        const val PLUGIN_ID = "reminder-deskclock"
        const val UNIT_ID = "deskclock_alarm"
        const val PKG_DESKCLOCK = "com.android.deskclock"

        private const val TAG = "HyperEnhancedDeskClock"
        private const val DESKCLOCK_SETTINGS_ACTIVITY =
            "com.android.deskclock.settings.SettingsActivity"
        private const val DESKCLOCK_ALARM_SETTINGS_ACTIVITY =
            "com.android.deskclock.settings.AlarmSettingsActivity"
        private const val CATEGORY_KEY = "he_deskclock_category"
        private const val CATEGORY_TITLE = "HyperEnhanced 增强"
        private const val INJECT_DELAY_MS = 350L

        internal const val KEY_MASTER = "deskClockMasterEnabled"
        internal const val KEY_INJECT_ALARM_CONTROL = "deskClockInjectAlarmControl"
        internal const val KEY_SHOW_MANAGED_HINT = "deskClockShowManagedAlarmHint"

        internal fun buildDeskClockPrefItems(config: JSONObject): List<NativePrefItem> {
            if (!ThreeLayerGate.isEnabled(config, KEY_MASTER, KEY_INJECT_ALARM_CONTROL)) {
                return emptyList()
            }
            return listOf(
                NativePrefItem(
                    key = "he_deskclock_class_alarm",
                    title = "课表闹钟与上课倒计时",
                    summary = "一键管理或关闭早课/午休起床闹钟与全课程实时倒计时",
                    bridgeMode = BridgeRoute.MODE_CLASS_ALARM_CONTROL,
                    order = 1
                )
            )
        }
    }
}
