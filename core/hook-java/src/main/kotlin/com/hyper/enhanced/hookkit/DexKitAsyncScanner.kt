package com.hyper.enhanced.hookkit

import com.hyper.enhanced.logging.HyperLog
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Future
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.pow

/**
 * Bounded async DexKit scan timeout and exponential failure backoff configuration.
 */
data class DexKitScanConfig(
    val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    val initialBackoffMs: Long = DEFAULT_INITIAL_BACKOFF_MS,
    val maxBackoffMs: Long = DEFAULT_MAX_BACKOFF_MS,
    val backoffMultiplier: Double = DEFAULT_BACKOFF_MULTIPLIER
) {
    fun computeBackoffDelayMs(consecutiveFailures: Int): Long {
        if (consecutiveFailures <= 0 || initialBackoffMs <= 0L) return 0L
        val exponent = (consecutiveFailures - 1).coerceIn(0, 20)
        val mult = backoffMultiplier.coerceAtLeast(1.0)
        val scaled = initialBackoffMs.toDouble() * mult.pow(exponent.toDouble())
        val cappedMax = maxBackoffMs.coerceAtLeast(initialBackoffMs)
        return scaled.toLong().coerceIn(initialBackoffMs, cappedMax)
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS: Long = 8_000L
        const val DEFAULT_INITIAL_BACKOFF_MS: Long = 30_000L
        const val DEFAULT_MAX_BACKOFF_MS: Long = 30L * 60_000L
        const val DEFAULT_BACKOFF_MULTIPLIER: Double = 2.0
    }
}

/**
 * Backoff snapshot for a specific `pkg:versionName-versionCode` DexKit bucket.
 */
data class DexKitBackoffState(
    val bucketKey: String,
    val consecutiveFailures: Int,
    val nextAllowedAtMs: Long,
    val lastError: String? = null
)

/**
 * Cooperative cancellation token passed into async DexKit scan lambdas.
 * Listeners registered via [onCancel] can close a live `DexKitBridge` immediately on timeout.
 */
class DexKitCancellationToken {
    private val cancelled = AtomicBoolean(false)
    private val lock = Any()
    private var listeners: MutableList<() -> Unit>? = null

    val isCancelled: Boolean
        get() = cancelled.get()

    fun onCancel(listener: () -> Unit) {
        var runNow = false
        synchronized(lock) {
            if (cancelled.get()) {
                runNow = true
            } else {
                val list = listeners ?: ArrayList<() -> Unit>(2).also { listeners = it }
                list.add(listener)
            }
        }
        if (runNow) {
            runCatching { listener() }
        }
    }

    fun cancel(): Boolean {
        if (!cancelled.compareAndSet(false, true)) return false
        val toRun = synchronized(lock) {
            val copy = listeners
            listeners = null
            copy
        }
        if (toRun != null) {
            for (listener in toRun) {
                runCatching { listener() }
            }
        }
        return true
    }
}

/**
 * Handle returned immediately when an async DexKit scan is scheduled.
 */
class DexKitScanHandle internal constructor(
    val bucketKey: String,
    private val token: DexKitCancellationToken,
    private val cancelAction: () -> Unit
) {
    val isCancelled: Boolean get() = token.isCancelled

    fun cancel() {
        cancelAction()
    }
}

/**
 * Result of a cache-first or async bounded DexKit scan.
 */
sealed class DexKitScanOutcome<out T> {
    abstract val bucketKey: String

    data class CacheHit<T>(
        override val bucketKey: String,
        val value: T,
        val elapsedMs: Long
    ) : DexKitScanOutcome<T>()

    data class Scanned<T>(
        override val bucketKey: String,
        val value: T,
        val elapsedMs: Long
    ) : DexKitScanOutcome<T>()

    data class Scheduled<T>(
        override val bucketKey: String,
        val handle: DexKitScanHandle
    ) : DexKitScanOutcome<T>()

    data class InFlight<T>(
        override val bucketKey: String
    ) : DexKitScanOutcome<T>()

    data class BackedOff<T>(
        override val bucketKey: String,
        val retryAfterMs: Long,
        val consecutiveFailures: Int,
        val lastError: String?
    ) : DexKitScanOutcome<T>()

    data class TimedOut<T>(
        override val bucketKey: String,
        val timeoutMs: Long,
        val consecutiveFailures: Int,
        val nextRetryDelayMs: Long
    ) : DexKitScanOutcome<T>()

    data class Failed<T>(
        override val bucketKey: String,
        val error: Throwable,
        val elapsedMs: Long,
        val consecutiveFailures: Int,
        val nextRetryDelayMs: Long
    ) : DexKitScanOutcome<T>()

    data class Cancelled<T>(
        override val bucketKey: String
    ) : DexKitScanOutcome<T>()
}

/**
 * Non-blocking, bounded background executor for DexKit scans.
 *
 * Guarantees:
 * - Never blocks the caller thread (host UI thread or `Application.onCreate`).
 * - Supports a fast-path cache hit before spawning any background work.
 * - Executes scans on an independent low-priority daemon thread.
 * - Enforces a per-scan timeout ceiling via cooperative [DexKitCancellationToken] + thread
 *   interruption, and applies per-bucket exponential backoff on timeout or failure.
 * - Deduplicates concurrent scan requests targeting the same `pkg:version` bucket.
 */
class DexKitAsyncScanner(
    private val config: DexKitScanConfig = DexKitScanConfig(),
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val nanoClock: () -> Long = { System.nanoTime() },
    private val scanExecutor: ExecutorService? = null,
    private val watchdogExecutor: ScheduledExecutorService? = null
) {
    private val backoffByBucket = ConcurrentHashMap<String, DexKitBackoffState>()
    private val inFlightBuckets = ConcurrentHashMap<String, Boolean>()

    private val activeLock = ReentrantLock()
    private val activeIdleCondition = activeLock.newCondition()
    private var activeTaskCount = 0

    /**
     * Checks [fastCacheLookup] first; on miss, verifies failure backoff and schedules [scanAction]
     * asynchronously on a low-priority daemon thread with a [timeoutMs] ceiling.
     *
     * Returns immediately with [DexKitScanOutcome.CacheHit], [DexKitScanOutcome.BackedOff],
     * [DexKitScanOutcome.InFlight], or [DexKitScanOutcome.Scheduled].
     */
    fun <T> resolveOrScanAsync(
        bucketKey: String,
        timeoutMs: Long = config.timeoutMs,
        fastCacheLookup: (() -> T?)? = null,
        scanAction: (DexKitCancellationToken) -> T,
        onAsyncComplete: (DexKitScanOutcome<T>) -> Unit = {}
    ): DexKitScanOutcome<T> {
        val normalizedBucket = bucketKey.trim().ifEmpty { "default" }
        if (fastCacheLookup != null) {
            val startNs = nanoClock()
            val cached = runCatching { fastCacheLookup() }.getOrNull()
            if (cached != null) {
                val elapsed = elapsedMs(startNs)
                return DexKitScanOutcome.CacheHit(normalizedBucket, cached, elapsed)
            }
        }

        val now = clockMs()
        val backoff = backoffByBucket[normalizedBucket]
        if (backoff != null && now < backoff.nextAllowedAtMs) {
            return DexKitScanOutcome.BackedOff(
                bucketKey = normalizedBucket,
                retryAfterMs = (backoff.nextAllowedAtMs - now).coerceAtLeast(0L),
                consecutiveFailures = backoff.consecutiveFailures,
                lastError = backoff.lastError
            )
        }

        if (inFlightBuckets.putIfAbsent(normalizedBucket, true) != null) {
            return DexKitScanOutcome.InFlight(normalizedBucket)
        }

        val token = DexKitCancellationToken()
        val completed = AtomicBoolean(false)
        val workerFutureRef = AtomicReference<Future<*>?>(null)
        val timeoutFutureRef = AtomicReference<ScheduledFuture<*>?>(null)

        fun finalizeOutcome(outcome: DexKitScanOutcome<T>, releaseInFlight: Boolean) {
            if (!completed.compareAndSet(false, true)) return
            timeoutFutureRef.getAndSet(null)?.cancel(false)
            if (releaseInFlight) {
                inFlightBuckets.remove(normalizedBucket)
            }
            runCatching { onAsyncComplete(outcome) }
        }

        val handle = DexKitScanHandle(
            bucketKey = normalizedBucket,
            token = token
        ) {
            token.cancel()
            workerFutureRef.get()?.cancel(true)
            finalizeOutcome(DexKitScanOutcome.Cancelled(normalizedBucket), releaseInFlight = true)
        }

        activeLock.withLock {
            activeTaskCount++
        }

        val effectiveTimeoutMs = timeoutMs.coerceAtLeast(1L)
        val watchdog = watchdogExecutor ?: SHARED_WATCHDOG_EXECUTOR
        val worker = scanExecutor ?: SHARED_SCAN_EXECUTOR

        val scheduledTimeout = runCatching {
            watchdog.schedule(Runnable {
                if (completed.get()) return@Runnable
                token.cancel()
                workerFutureRef.get()?.cancel(true)
                val state = recordFailure(
                    bucketKey = normalizedBucket,
                    errorSummary = "DexKit scan timed out after ${effectiveTimeoutMs}ms"
                )
                val retryDelay = (state.nextAllowedAtMs - clockMs()).coerceAtLeast(0L)
                HyperLog.w(
                    TAG,
                    "DexKit scan timed out for bucket=$normalizedBucket (${effectiveTimeoutMs}ms), " +
                        "failures=${state.consecutiveFailures}, backoff=${retryDelay}ms"
                )
                finalizeOutcome(
                    DexKitScanOutcome.TimedOut(
                        bucketKey = normalizedBucket,
                        timeoutMs = effectiveTimeoutMs,
                        consecutiveFailures = state.consecutiveFailures,
                        nextRetryDelayMs = retryDelay
                    ),
                    releaseInFlight = true
                )
            }, effectiveTimeoutMs, TimeUnit.MILLISECONDS)
        }.getOrNull()
        timeoutFutureRef.set(scheduledTimeout)

        val submittedFuture = runCatching {
            worker.submit(Runnable {
                val startNs = nanoClock()
                try {
                    if (token.isCancelled || completed.get()) {
                        finalizeOutcome(DexKitScanOutcome.Cancelled(normalizedBucket), releaseInFlight = true)
                        return@Runnable
                    }
                    val value = scanAction(token)
                    val elapsed = elapsedMs(startNs)
                    if (token.isCancelled || completed.get()) {
                        return@Runnable
                    }
                    backoffByBucket.remove(normalizedBucket)
                    finalizeOutcome(
                        DexKitScanOutcome.Scanned(
                            bucketKey = normalizedBucket,
                            value = value,
                            elapsedMs = elapsed
                        ),
                        releaseInFlight = true
                    )
                } catch (tr: Throwable) {
                    val elapsed = elapsedMs(startNs)
                    if (token.isCancelled || completed.get()) {
                        return@Runnable
                    }
                    val summary = "${tr.javaClass.simpleName}: ${tr.message.orEmpty()}".trim()
                    val state = recordFailure(normalizedBucket, summary)
                    val retryDelay = (state.nextAllowedAtMs - clockMs()).coerceAtLeast(0L)
                    HyperLog.e(
                        TAG,
                        "DexKit async scan failed for bucket=$normalizedBucket: $summary " +
                            "(failures=${state.consecutiveFailures}, backoff=${retryDelay}ms)",
                        tr
                    )
                    finalizeOutcome(
                        DexKitScanOutcome.Failed(
                            bucketKey = normalizedBucket,
                            error = tr,
                            elapsedMs = elapsed,
                            consecutiveFailures = state.consecutiveFailures,
                            nextRetryDelayMs = retryDelay
                        ),
                        releaseInFlight = true
                    )
                } finally {
                    inFlightBuckets.remove(normalizedBucket)
                    timeoutFutureRef.getAndSet(null)?.cancel(false)
                    activeLock.withLock {
                        activeTaskCount = (activeTaskCount - 1).coerceAtLeast(0)
                        if (activeTaskCount == 0) {
                            activeIdleCondition.signalAll()
                        }
                    }
                }
            })
        }.onFailure { tr ->
            timeoutFutureRef.getAndSet(null)?.cancel(false)
            inFlightBuckets.remove(normalizedBucket)
            activeLock.withLock {
                activeTaskCount = (activeTaskCount - 1).coerceAtLeast(0)
                if (activeTaskCount == 0) {
                    activeIdleCondition.signalAll()
                }
            }
            val state = recordFailure(normalizedBucket, tr.message ?: tr.javaClass.simpleName)
            val retryDelay = (state.nextAllowedAtMs - clockMs()).coerceAtLeast(0L)
            finalizeOutcome(
                DexKitScanOutcome.Failed(
                    bucketKey = normalizedBucket,
                    error = tr,
                    elapsedMs = 0L,
                    consecutiveFailures = state.consecutiveFailures,
                    nextRetryDelayMs = retryDelay
                ),
                releaseInFlight = true
            )
        }.getOrNull()

        if (submittedFuture == null) {
            val backoffNow = backoffByBucket[normalizedBucket]
            return DexKitScanOutcome.Failed(
                bucketKey = normalizedBucket,
                error = IllegalStateException("DexKit async executor rejected scan"),
                elapsedMs = 0L,
                consecutiveFailures = backoffNow?.consecutiveFailures ?: 1,
                nextRetryDelayMs = backoffNow?.let { (it.nextAllowedAtMs - clockMs()).coerceAtLeast(0L) } ?: 0L
            )
        }

        workerFutureRef.set(submittedFuture)
        return DexKitScanOutcome.Scheduled(normalizedBucket, handle)
    }

    /**
     * Submits a bounded async DexKit scan without a synchronous cache probe.
     */
    fun <T> submitAsyncScan(
        bucketKey: String,
        timeoutMs: Long = config.timeoutMs,
        scanAction: (DexKitCancellationToken) -> T,
        onComplete: (DexKitScanOutcome<T>) -> Unit
    ): DexKitScanOutcome<T> = resolveOrScanAsync(
        bucketKey = bucketKey,
        timeoutMs = timeoutMs,
        fastCacheLookup = null,
        scanAction = scanAction,
        onAsyncComplete = onComplete
    )

    fun getBackoffState(bucketKey: String): DexKitBackoffState? =
        backoffByBucket[bucketKey.trim().ifEmpty { "default" }]

    fun isInFlight(bucketKey: String): Boolean =
        inFlightBuckets.containsKey(bucketKey.trim().ifEmpty { "default" })

    fun resetBackoff(bucketKey: String? = null) {
        if (bucketKey == null) {
            backoffByBucket.clear()
        } else {
            backoffByBucket.remove(bucketKey.trim().ifEmpty { "default" })
        }
    }

    /**
     * Waits until all active worker scan tasks have exited. Useful for deterministic unit tests.
     */
    fun awaitAll(timeoutMs: Long = 2_000L): Boolean {
        var remainingNs = TimeUnit.MILLISECONDS.toNanos(timeoutMs.coerceAtLeast(0L))
        activeLock.withLock {
            while (activeTaskCount > 0) {
                if (remainingNs <= 0L) return false
                try {
                    remainingNs = activeIdleCondition.awaitNanos(remainingNs)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return false
                }
            }
            return true
        }
    }

    private fun recordFailure(bucketKey: String, errorSummary: String): DexKitBackoffState {
        return backoffByBucket.compute(bucketKey) { _, prev ->
            val failures = (prev?.consecutiveFailures ?: 0) + 1
            val delayMs = config.computeBackoffDelayMs(failures)
            DexKitBackoffState(
                bucketKey = bucketKey,
                consecutiveFailures = failures,
                nextAllowedAtMs = clockMs() + delayMs,
                lastError = errorSummary
            )
        }!!
    }

    private fun elapsedMs(startNs: Long): Long =
        ((nanoClock() - startNs) / 1_000_000L).coerceAtLeast(0L)

    companion object {
        private const val TAG = "DexKitAsyncScanner"
        private val WORKER_SEQ = AtomicInteger(0)
        private val WATCHDOG_SEQ = AtomicInteger(0)

        private val SHARED_SCAN_EXECUTOR: ExecutorService by lazy {
            ThreadPoolExecutor(
                1,
                1,
                30L,
                TimeUnit.SECONDS,
                LinkedBlockingQueue(),
                ThreadFactory { runnable ->
                    Thread(runnable, "HyperEnhanced-DexKitScan-${WORKER_SEQ.incrementAndGet()}").apply {
                        isDaemon = true
                        priority = Thread.MIN_PRIORITY
                    }
                }
            ).apply {
                allowCoreThreadTimeOut(true)
            }
        }

        private val SHARED_WATCHDOG_EXECUTOR: ScheduledExecutorService by lazy {
            ScheduledThreadPoolExecutor(
                1,
                ThreadFactory { runnable ->
                    Thread(runnable, "HyperEnhanced-DexKitWatchdog-${WATCHDOG_SEQ.incrementAndGet()}").apply {
                        isDaemon = true
                        priority = Thread.MIN_PRIORITY
                    }
                }
            ).apply {
                setKeepAliveTime(30L, TimeUnit.SECONDS)
                allowCoreThreadTimeOut(true)
                removeOnCancelPolicy = true
            }
        }
    }
}
