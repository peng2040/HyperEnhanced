package com.hyper.enhanced.platform.hookcatalog

import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.hookkit.FeatureHookPlugin
import com.hyper.enhanced.hookkit.HookRuntimeContext
import com.hyper.enhanced.hookkit.HostStatusWriter
import com.hyper.enhanced.hookkit.SafeHookGuard
import com.hyper.enhanced.logging.HyperLog
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicInteger

/**
 * Budget & isolation settings for [PackageHookRouter].
 *
 * Defaults to [enforceHardTimeout] = `false` so `onSystemServerStarting` / `onPackageReady`
 * execute directly on the libxposed callback thread (preserving thread/Looper affinity) while
 * still measuring `initCostMs`, isolating exceptions, and tripping circuit breakers on budget
 * overruns. Callers that explicitly require hard interruption can opt in with
 * `enforceHardTimeout = true`.
 */
data class PluginDispatchConfig(
    val slowInitThresholdMs: Long = DEFAULT_SLOW_INIT_THRESHOLD_MS,
    val initTimeoutMs: Long = DEFAULT_INIT_TIMEOUT_MS,
    val enforceHardTimeout: Boolean = false
) {
    companion object {
        const val DEFAULT_SLOW_INIT_THRESHOLD_MS: Long = 50L
        const val DEFAULT_INIT_TIMEOUT_MS: Long = 2_000L
    }
}

/**
 * 单个插件分发结果。
 */
data class PluginDispatchResult(
    val pluginId: String,
    val succeeded: Boolean,
    val error: Throwable? = null,
    val initCostMs: Long = 0L,
    val timedOut: Boolean = false,
    val slowInit: Boolean = false,
    val circuitBroken: Boolean = false
)

/**
 * 单个插件最近一次初始化诊断记录。
 */
data class PluginInitMetric(
    val pluginId: String,
    val phase: String,
    val packageName: String?,
    val succeeded: Boolean,
    val initCostMs: Long,
    val timedOut: Boolean,
    val slowInit: Boolean,
    val circuitBroken: Boolean,
    val errorMessage: String? = null,
    val timestampMs: Long = 0L
)

/**
 * 统一 Hook 路由器：按 `onSystemServerStarting` / `onPackageReady` 分发给已注册插件，
 * 为每个插件提供初始化耗时统计、异常隔离与超时隔离，并将初始化与熔断指标回传至
 * [SafeHookGuard] 及诊断/状态记录。
 */
class PackageHookRouter(
    private val catalog: PackageHookCatalog,
    private val config: PluginDispatchConfig = PluginDispatchConfig(),
    private val nanoClock: () -> Long = { System.nanoTime() },
    private val wallClockMs: () -> Long = { System.currentTimeMillis() },
    private val initExecutor: ExecutorService? = null,
    private val onPluginDispatched: ((PluginInitMetric) -> Unit)? = null
) {
    private val latestMetrics = ConcurrentHashMap<String, PluginInitMetric>()

    fun dispatchSystemServerStarting(context: HookRuntimeContext): List<PluginDispatchResult> {
        return dispatchPlugins(
            plugins = catalog.systemServerPlugins,
            phase = "onSystemServerStarting",
            packageName = "system",
            statusWriter = context.statusWriter
        ) { plugin ->
            plugin.onSystemServerStarting(context)
        }
    }

    fun dispatchPackageLoaded(
        packageName: String,
        context: HookRuntimeContext
    ): List<PluginDispatchResult> {
        return dispatchPlugins(
            plugins = catalog.pluginsForPackage(packageName),
            phase = "onPackageLoaded($packageName)",
            packageName = packageName,
            statusWriter = context.statusWriter
        ) { plugin ->
            plugin.onPackageLoaded(context)
        }
    }

    fun dispatchPackageReady(
        packageName: String,
        context: HookRuntimeContext
    ): List<PluginDispatchResult> {
        return dispatchPlugins(
            plugins = catalog.pluginsForPackage(packageName),
            phase = "onPackageReady($packageName)",
            packageName = packageName,
            statusWriter = context.statusWriter
        ) { plugin ->
            plugin.onPackageReady(context)
        }
    }

    fun getPluginMetric(pluginId: String): PluginInitMetric? = latestMetrics[pluginId]

    fun getAllPluginMetrics(): Map<String, PluginInitMetric> = LinkedHashMap(latestMetrics)

    internal fun dispatchPlugins(
        plugins: List<FeatureHookPlugin>,
        phase: String,
        invoker: (FeatureHookPlugin) -> Unit
    ): List<PluginDispatchResult> = dispatchPlugins(
        plugins = plugins,
        phase = phase,
        packageName = null,
        statusWriter = null,
        invoker = invoker
    )

    internal fun dispatchPlugins(
        plugins: List<FeatureHookPlugin>,
        phase: String,
        packageName: String?,
        statusWriter: HostStatusWriter?,
        invoker: (FeatureHookPlugin) -> Unit
    ): List<PluginDispatchResult> {
        if (plugins.isEmpty()) return emptyList()
        val results = ArrayList<PluginDispatchResult>(plugins.size)
        val profile = packageName?.let { catalog.profileForPackage(it) }
        val deviceProtected = profile?.unitStatusSpecs?.any { it.deviceProtected } == true

        for (plugin in plugins) {
            val result = dispatchSinglePlugin(
                plugin = plugin,
                phase = phase,
                packageName = packageName,
                deviceProtected = deviceProtected,
                statusWriter = statusWriter,
                invoker = invoker
            )
            results.add(result)
        }
        return results
    }

    private fun dispatchSinglePlugin(
        plugin: FeatureHookPlugin,
        phase: String,
        packageName: String?,
        deviceProtected: Boolean,
        statusWriter: HostStatusWriter?,
        invoker: (FeatureHookPlugin) -> Unit
    ): PluginDispatchResult {
        val pluginId = plugin.pluginId

        // Skip already circuit-broken plugin Fail-Open so a faulty plugin cannot stall future loads.
        if (SafeHookGuard.isCircuitBroken(pluginId)) {
            val existing = SafeHookGuard.getUnitMetrics(pluginId)
            val metric = PluginInitMetric(
                pluginId = pluginId,
                phase = phase,
                packageName = packageName,
                succeeded = false,
                initCostMs = existing?.initCostMs ?: 0L,
                timedOut = false,
                slowInit = false,
                circuitBroken = true,
                errorMessage = existing?.circuitBreakReason ?: "Circuit breaker open",
                timestampMs = wallClockMs()
            )
            recordMetric(metric)
            HyperLog.w(TAG, "Skipping circuit-broken plugin $pluginId in $phase")
            return PluginDispatchResult(
                pluginId = pluginId,
                succeeded = false,
                error = null,
                initCostMs = metric.initCostMs,
                timedOut = false,
                slowInit = false,
                circuitBroken = true
            )
        }

        val startNs = nanoClock()
        var succeeded = false
        var caught: Throwable? = null
        var timedOut = false

        val hardTimeout = config.enforceHardTimeout && config.initTimeoutMs > 0L
        if (hardTimeout) {
            val executor = initExecutor ?: SHARED_INIT_EXECUTOR
            val future = runCatching {
                executor.submit(Runnable {
                    invoker(plugin)
                })
            }.onFailure { tr ->
                caught = tr
            }.getOrNull()

            if (future != null) {
                try {
                    future.get(config.initTimeoutMs, TimeUnit.MILLISECONDS)
                    succeeded = true
                } catch (te: TimeoutException) {
                    timedOut = true
                    caught = te
                    future.cancel(true)
                } catch (ee: ExecutionException) {
                    caught = ee.cause ?: ee
                } catch (tr: Throwable) {
                    caught = tr
                }
            }
        } else {
            succeeded = SafeHookGuard.runSafely(
                tag = TAG,
                actionName = "$pluginId:$phase",
                onError = { caught = it }
            ) {
                invoker(plugin)
            }
        }

        val initCostMs = ((nanoClock() - startNs) / 1_000_000L).coerceAtLeast(0L)
        if (!timedOut && config.initTimeoutMs > 0L && initCostMs >= config.initTimeoutMs) {
            timedOut = true
        }
        val slowInit = config.slowInitThresholdMs > 0L && initCostMs >= config.slowInitThresholdMs

        SafeHookGuard.recordInitCost(pluginId, initCostMs)

        if (timedOut) {
            val reason = "Plugin $pluginId init timed out in $phase (${initCostMs}ms >= ${config.initTimeoutMs}ms)"
            HyperLog.e(TAG, reason, caught)
            val newlyTripped = SafeHookGuard.tripCircuitBreaker(
                unitId = pluginId,
                reason = reason,
                tag = TAG,
                statusWriter = statusWriter,
                packageName = packageName,
                deviceProtected = deviceProtected,
                degradedState = HookHealthState.FAILED
            )
            if (!newlyTripped) {
                writeFallbackFailureStatus(
                    statusWriter = statusWriter,
                    packageName = packageName,
                    unitId = pluginId,
                    deviceProtected = deviceProtected,
                    error = reason,
                    initCostMs = initCostMs,
                    circuitBroken = true
                )
            }
        } else if (!succeeded) {
            val err = caught
            val errMsg = err?.let { "${it.javaClass.simpleName}: ${it.message.orEmpty()}".trim() }
                ?: "Plugin init failed"
            if (hardTimeout) {
                HyperLog.e(TAG, "$pluginId:$phase failed: $errMsg", err)
            }
            writeFallbackFailureStatus(
                statusWriter = statusWriter,
                packageName = packageName,
                unitId = pluginId,
                deviceProtected = deviceProtected,
                error = errMsg,
                initCostMs = initCostMs,
                circuitBroken = SafeHookGuard.isCircuitBroken(pluginId)
            )
        } else if (slowInit) {
            HyperLog.w(
                TAG,
                "Slow plugin init [$pluginId/$phase]: ${initCostMs}ms (budget=${config.slowInitThresholdMs}ms)"
            )
        }

        val isBroken = SafeHookGuard.isCircuitBroken(pluginId)
        val metric = PluginInitMetric(
            pluginId = pluginId,
            phase = phase,
            packageName = packageName,
            succeeded = succeeded && !timedOut,
            initCostMs = initCostMs,
            timedOut = timedOut,
            slowInit = slowInit,
            circuitBroken = isBroken,
            errorMessage = caught?.let { it.message ?: it.javaClass.simpleName },
            timestampMs = wallClockMs()
        )
        recordMetric(metric)

        return PluginDispatchResult(
            pluginId = pluginId,
            succeeded = succeeded && !timedOut,
            error = caught,
            initCostMs = initCostMs,
            timedOut = timedOut,
            slowInit = slowInit,
            circuitBroken = isBroken
        )
    }

    private fun writeFallbackFailureStatus(
        statusWriter: HostStatusWriter?,
        packageName: String?,
        unitId: String,
        deviceProtected: Boolean,
        error: String,
        initCostMs: Long,
        circuitBroken: Boolean
    ) {
        if (statusWriter == null || packageName.isNullOrBlank()) return
        if (packageName == "system" || packageName == "android") return
        val unitMetrics = SafeHookGuard.getUnitMetrics(unitId)
        runCatching {
            statusWriter.writeUnitStatus(
                packageName = packageName,
                unitId = unitId,
                state = HookHealthState.FAILED,
                error = error,
                deviceProtected = deviceProtected,
                initCostMs = initCostMs,
                slowCalls = unitMetrics?.slowCalls ?: 0L,
                circuitBroken = circuitBroken,
                forceWrite = true
            )
        }
    }

    private fun recordMetric(metric: PluginInitMetric) {
        latestMetrics[metric.pluginId] = metric
        runCatching { onPluginDispatched?.invoke(metric) }
    }

    companion object {
        private const val TAG = "PackageHookRouter"
        private val THREAD_SEQ = AtomicInteger(0)

        private val SHARED_INIT_EXECUTOR: ExecutorService by lazy {
            ThreadPoolExecutor(
                4,
                4,
                30L,
                TimeUnit.SECONDS,
                LinkedBlockingQueue(),
                ThreadFactory { runnable ->
                    Thread(runnable, "HyperEnhanced-PluginInit-${THREAD_SEQ.incrementAndGet()}").apply {
                        isDaemon = true
                        priority = (Thread.NORM_PRIORITY - 1).coerceAtLeast(Thread.MIN_PRIORITY)
                    }
                }
            ).apply {
                allowCoreThreadTimeOut(true)
            }
        }
    }
}
