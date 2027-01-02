/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * System-side rule points inspired by ReChronoRain/HyperCeiler
 * (AppLinkVerify, BypassForceMiAppStore, BypassWakePathChecker, CleanShareMenu, CleanOpenMenu).
 */
package com.hyper.enhanced.intentresolver.hook

import android.content.Intent
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.BadParcelableException
import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.hookkit.HostConfigStore
import com.hyper.enhanced.hookkit.HostStatusWriter
import com.hyper.enhanced.hookkit.SafeHookGuard
import com.hyper.enhanced.logging.HyperLog
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

internal class IntentResolverSystemHook(
    private val module: XposedModule,
    private val configStore: HostConfigStore = HostConfigStore(),
    private val statusWriter: HostStatusWriter = HostStatusWriter()
) {

    private val inStartActivityHook = object : ThreadLocal<Boolean>() {
        override fun initialValue(): Boolean = false
    }
    private val inQueryActivitiesHook = object : ThreadLocal<Boolean>() {
        override fun initialValue(): Boolean = false
    }

    @Volatile
    private var lastConfig: IntentResolverHookConfig = IntentResolverHookConfig()

    @Volatile
    private var lastConfigReadMs: Long = 0L

    private val configRefreshing = AtomicBoolean(false)

    private fun readConfig(forceRefresh: Boolean = false): IntentResolverHookConfig {
        val now = System.currentTimeMillis()
        if (!forceRefresh && now - lastConfigReadMs < CONFIG_CACHE_MS) {
            return lastConfig
        }
        if (!forceRefresh && !configRefreshing.compareAndSet(false, true)) {
            return lastConfig
        }
        try {
            val parsed = runCatching {
                val json = configStore.getSystemConfigSnapshot()
                IntentResolverHookConfig.fromJsonObject(json)
            }.getOrDefault(IntentResolverHookConfig())
            lastConfig = parsed
            lastConfigReadMs = now
            return parsed
        } finally {
            if (!forceRefresh) {
                configRefreshing.set(false)
            }
        }
    }

    fun onSystemServerStarting(param: XposedModuleInterface.SystemServerStartingParam) {
        SafeHookGuard.bindUnitStatus(
            unitId = UNIT_SYSTEM,
            packageName = "system",
            statusWriter = statusWriter,
            deviceProtected = false
        )
        val initial = readConfig(forceRefresh = true)
        if (!initial.isSystemEffective) {
            writeStatus(ok = true, partial = false, error = null)
            return
        }

        val cl = param.classLoader
        var installedGroups = 0
        val errors = ArrayList<String>()

        // 1. DomainVerificationUtils.isDomainVerificationIntent (App Links bypass)
        if (hookAppLinkVerify(cl)) {
            installedGroups++
        } else {
            errors += "DomainVerificationUtils hook failed"
        }

        // 2. WakePathChecker (MIUI chained launch bypass)
        if (hookWakePathChecker(cl)) {
            installedGroups++
        } else {
            errors += "WakePathChecker hook failed"
        }

        // 3. ComputerEngine.queryIntentActivitiesInternal (Share/Open filter + Pin convergence)
        if (hookQueryIntentActivities(cl)) {
            installedGroups++
        } else {
            errors += "ComputerEngine.queryIntentActivitiesInternal hook failed"
        }

        // 4. ActivityTaskManagerService.startActivity* (Market hijack, tracking clean, 5-state scheme)
        if (hookStartActivity(cl)) {
            installedGroups++
        } else {
            errors += "ActivityTaskManagerService.startActivity hook failed"
        }

        when {
            installedGroups == 0 -> writeStatus(
                ok = false,
                partial = false,
                error = errors.joinToString("; ").ifBlank { "No IntentResolver system hooks installed" }
            )
            errors.isNotEmpty() -> writeStatus(
                ok = true,
                partial = true,
                error = errors.joinToString("; ")
            )
            else -> writeStatus(ok = true, partial = false, error = null)
        }
    }

    private fun hookAppLinkVerify(cl: ClassLoader): Boolean = runCatching {
        val clazz = cl.loadClass("com.android.server.pm.verify.domain.DomainVerificationUtils")
        val methods = clazz.declaredMethods.filter { it.name == "isDomainVerificationIntent" }
        if (methods.isEmpty()) return false
        var count = 0
        for (method in methods) {
            val builder = module.hook(method)
            if (module.apiVersion >= 102) builder.setId("intentresolver:applink_verify")
            builder.intercept { chain ->
                SafeHookGuard.guardCall(
                    unitId = UNIT_SYSTEM,
                    actionName = "applink_verify",
                    bypass = { chain.proceed() }
                ) {
                    val cfg = readConfig()
                    if (cfg.globalEnabled && cfg.masterEnabled && cfg.bypassAppLinkVerify) {
                        false
                    } else {
                        chain.proceed()
                    }
                }
            }
            count++
        }
        count > 0
    }.onFailure {
        HyperLog.w(TAG, "hookAppLinkVerify failed: ${it.message}")
    }.getOrDefault(false)

    private fun hookWakePathChecker(cl: ClassLoader): Boolean = runCatching {
        val clazz = cl.loadClass("com.miui.server.WakePathChecker")
        val methods = clazz.declaredMethods.filter {
            it.name == "isAllowedByWakePathRule" || it.name == "checkAllowStartActivity"
        }
        if (methods.isEmpty()) return false
        var count = 0
        for (method in methods) {
            val builder = module.hook(method)
            if (module.apiVersion >= 102) builder.setId("intentresolver:wakepath")
            builder.intercept { chain ->
                SafeHookGuard.guardCall(
                    unitId = UNIT_SYSTEM,
                    actionName = "wakepath",
                    bypass = { chain.proceed() }
                ) {
                    val cfg = readConfig()
                    if (cfg.globalEnabled && cfg.masterEnabled && cfg.bypassWakePathChecker) {
                        true
                    } else {
                        chain.proceed()
                    }
                }
            }
            count++
        }
        count > 0
    }.onFailure {
        HyperLog.w(TAG, "hookWakePathChecker failed: ${it.message}")
    }.getOrDefault(false)

    @Suppress("UNCHECKED_CAST")
    private fun hookQueryIntentActivities(cl: ClassLoader): Boolean = runCatching {
        val clazz = cl.loadClass("com.android.server.pm.ComputerEngine")
        val methods = clazz.declaredMethods.filter {
            it.name == "queryIntentActivitiesInternal" &&
                it.parameterTypes.isNotEmpty() &&
                it.parameterTypes[0] == Intent::class.java
        }
        if (methods.isEmpty()) return false
        var count = 0
        for (method in methods) {
            val builder = module.hook(method)
            if (module.apiVersion >= 102) builder.setId("intentresolver:query_activities")
            builder.intercept { chain ->
                val rawResult = chain.proceed()
                if (inQueryActivitiesHook.get() == true) return@intercept rawResult
                val cfg = readConfig()
                if (!cfg.isSystemEffective) return@intercept rawResult
                val intent = chain.getArg(0) as? Intent ?: return@intercept rawResult
                val bypass = runCatching { intent.getBooleanExtra(EXTRA_BYPASS_GUARD, false) }.getOrDefault(false)
                if (bypass) return@intercept rawResult
                val list = rawResult as? MutableList<ResolveInfo> ?: return@intercept rawResult
                if (list.isEmpty()) return@intercept rawResult

                inQueryActivitiesHook.set(true)
                try {
                    val action = intent.action
                    val scheme = intent.scheme
                    val filtered = ArrayList<ResolveInfo>(list.size)
                    for (ri in list) {
                        val pkg = ri.activityInfo?.packageName
                        if (IntentResolverPolicyEvaluator.shouldFilterResolvedTarget(action, pkg, cfg)) {
                            continue
                        }
                        filtered.add(ri)
                    }

                    // Apply PIN_TARGET narrowing when scheme matches a pinned rule
                    val decision = if (action == Intent.ACTION_VIEW && !scheme.isNullOrBlank()) {
                        IntentResolverPolicyEvaluator.evaluateScheme(
                            callingPackage = null,
                            action = action,
                            rawScheme = scheme,
                            explicitTargetPackage = null,
                            config = cfg
                        )
                    } else SchemeDecision.PassThrough

                    if (decision is SchemeDecision.PinTarget) {
                        val pinnedMatches = filtered.filter { it.activityInfo?.packageName == decision.targetPackage }
                        if (pinnedMatches.isNotEmpty()) {
                            return@intercept pinnedMatches
                        }
                    }

                    if (filtered.size != list.size) filtered else rawResult
                } catch (t: Throwable) {
                    if (t !is BadParcelableException) {
                        HyperLog.w(TAG, "queryIntentActivities filter error: ${t.message}")
                    }
                    rawResult
                } finally {
                    inQueryActivitiesHook.set(false)
                }
            }
            count++
        }
        count > 0
    }.onFailure {
        HyperLog.w(TAG, "hookQueryIntentActivities failed: ${it.message}")
    }.getOrDefault(false)

    private fun hookStartActivity(cl: ClassLoader): Boolean = runCatching {
        val clazz = cl.loadClass("com.android.server.wm.ActivityTaskManagerService")
        val methods = clazz.declaredMethods.filter {
            it.name == "startActivity" &&
                it.returnType == Int::class.javaPrimitiveType &&
                it.parameterTypes.any { p -> p == Intent::class.java }
        }
        if (methods.isEmpty()) return false
        var count = 0
        for (method in methods) {
            val intentIndex = method.parameterTypes.indexOfFirst { it == Intent::class.java }
            val callingPkgIndex = method.parameterTypes.indexOfFirst { it == String::class.java }
            if (intentIndex < 0) continue

            val builder = module.hook(method)
            if (module.apiVersion >= 102) builder.setId("intentresolver:start_activity")
            builder.intercept { chain ->
                if (inStartActivityHook.get() == true) return@intercept chain.proceed()
                val cfg = readConfig()
                if (!cfg.isSystemEffective) return@intercept chain.proceed()

                val args = chain.args.toMutableList()
                val intent = args.getOrNull(intentIndex) as? Intent ?: return@intercept chain.proceed()
                val bypass = runCatching { intent.getBooleanExtra(EXTRA_BYPASS_GUARD, false) }.getOrDefault(false)
                if (bypass) return@intercept chain.proceed()

                val callingPackage = if (callingPkgIndex >= 0) args.getOrNull(callingPkgIndex) as? String else null
                inStartActivityHook.set(true)
                try {
                    val outcome = processStartActivityIntent(intent, callingPackage, cfg)
                    when (outcome) {
                        is StartOutcome.Block -> {
                            HyperLog.i(TAG, "Blocked scheme launch from=$callingPackage uri=${intent.scheme}")
                            0
                        }
                        is StartOutcome.Replace -> {
                            args[intentIndex] = outcome.intent
                            chain.proceed(args.toTypedArray())
                        }
                        StartOutcome.Unchanged -> chain.proceed()
                    }
                } catch (t: Throwable) {
                    HyperLog.w(TAG, "startActivity intercept error: ${t.message}")
                    chain.proceed()
                } finally {
                    inStartActivityHook.set(false)
                }
            }
            count++
        }
        count > 0
    }.onFailure {
        HyperLog.w(TAG, "hookStartActivity failed: ${it.message}")
    }.getOrDefault(false)

    private sealed interface StartOutcome {
        data object Unchanged : StartOutcome
        data object Block : StartOutcome
        data class Replace(val intent: Intent) : StartOutcome
    }

    private fun processStartActivityIntent(
        original: Intent,
        callingPackage: String?,
        cfg: IntentResolverHookConfig
    ): StartOutcome {
        val action = original.action
        val data = original.data ?: return StartOutcome.Unchanged
        var workingIntent = original
        var workingUri = data
        var modified = false

        // 1. Strip tracking params from http(s) links
        if (cfg.stripTrackingParams && (action == Intent.ACTION_VIEW || action == null)) {
            val raw = workingUri.toString()
            val cleaned = TrackingUrlCleaner.cleanUrl(raw)
            if (cleaned != raw) {
                workingIntent = Intent(workingIntent)
                workingUri = Uri.parse(cleaned)
                val mimeType = workingIntent.type
                if (mimeType != null) workingIntent.setDataAndType(workingUri, mimeType)
                else workingIntent.data = workingUri
                modified = true
            }
        }

        // 2. Bypass forced Mi App Store for market://details or mimarket://details
        var forceMarketChooser = false
        if (cfg.bypassForceMiAppStore && action == Intent.ACTION_VIEW) {
            val scheme = workingUri.scheme?.lowercase()
            val host = workingUri.host?.lowercase()
            if ((scheme == "mimarket" || scheme == "market") && host == "details" &&
                workingUri.getQueryParameter("id") != null
            ) {
                if (scheme == "mimarket") {
                    workingIntent = Intent(workingIntent)
                    workingUri = workingUri.buildUpon().scheme("market").build()
                    val mimeType = workingIntent.type
                    if (mimeType != null) workingIntent.setDataAndType(workingUri, mimeType)
                    else workingIntent.data = workingUri
                } else if (!modified) {
                    workingIntent = Intent(workingIntent)
                }
                workingIntent.setPackage(null)
                workingIntent.removeFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                forceMarketChooser = true
                modified = true
            }
        }

        // 3. Evaluate 5-state scheme policy
        val explicitTarget = workingIntent.component?.packageName ?: workingIntent.`package`
        val decision = IntentResolverPolicyEvaluator.evaluateScheme(
            callingPackage = callingPackage,
            action = action,
            rawScheme = workingUri.scheme,
            explicitTargetPackage = explicitTarget,
            config = cfg
        )

        return when (decision) {
            SchemeDecision.Block -> StartOutcome.Block
            SchemeDecision.ForceChooser -> {
                val chooser = wrapChooser(workingIntent)
                StartOutcome.Replace(chooser)
            }
            is SchemeDecision.PinTarget -> {
                val copy = if (modified) workingIntent else Intent(workingIntent)
                copy.component = null
                copy.setPackage(decision.targetPackage)
                copy.putExtra(EXTRA_BYPASS_GUARD, true)
                StartOutcome.Replace(copy)
            }
            SchemeDecision.PassThrough -> {
                if (forceMarketChooser) {
                    StartOutcome.Replace(wrapChooser(workingIntent))
                } else if (modified) {
                    StartOutcome.Replace(workingIntent)
                } else {
                    StartOutcome.Unchanged
                }
            }
        }
    }

    private fun wrapChooser(target: Intent): Intent {
        target.putExtra(EXTRA_BYPASS_GUARD, true)
        return Intent.createChooser(target, null).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(EXTRA_BYPASS_GUARD, true)
        }
    }

    private fun writeStatus(ok: Boolean, partial: Boolean, error: String?) {
        val state = when {
            !ok -> HookHealthState.FAILED
            partial -> HookHealthState.PARTIAL
            else -> HookHealthState.OK
        }
        try {
            val payload = JSONObject().apply {
                put("unitId", UNIT_SYSTEM)
                put("ok", ok)
                put("partial", partial)
                put("state", state.name)
                put("ts", System.currentTimeMillis())
                if (!error.isNullOrBlank()) {
                    put("error", error)
                }
            }
            statusWriter.writeStatusFile(File(SYSTEM_STATUS_PATH), payload.toString())
        } catch (_: Throwable) {
        }
    }

    companion object {
        const val TAG = "IntentResolver"
        const val UNIT_SYSTEM = "intentresolver_system"
        const val SYSTEM_STATUS_PATH = "/data/system/hyper_enhanced/intentresolver_status.json"
        private const val EXTRA_BYPASS_GUARD = "hyper_enhanced_ir_guard"
        private const val CONFIG_CACHE_MS = 1_500L
    }
}
