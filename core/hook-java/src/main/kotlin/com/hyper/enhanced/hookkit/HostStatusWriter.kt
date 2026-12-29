package com.hyper.enhanced.hookkit

import android.os.Process
import com.hyper.enhanced.contract.HookConfigKeys
import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.logging.HyperLog
import org.json.JSONObject
import java.io.File
import java.util.TreeMap
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.ThreadFactory
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Optional diagnostic metrics attached to per-unit Hook status JSON files.
 * All fields are optional and backward-compatible with legacy status parsers.
 */
data class HookStatusDiagnostics(
    val initCostMs: Long? = null,
    val slowCalls: Long? = null,
    val circuitBroken: Boolean? = null
)

/**
 * Runtime write statistics for [HostStatusWriter].
 */
data class HostStatusWriterStats(
    val diskWrites: Long,
    val dedupSkipped: Long,
    val coalesced: Long,
    val failedWrites: Long
)

/**
 * Asynchronous, debounced, deduplicating atomic per-unit Hook status file writer.
 *
 * Red lines:
 * - Every Hook unit MUST write its own exclusive status file via same-directory `.tmp` + `renameTo`.
 * - Disk I/O is dispatched onto a single low-priority daemon thread so host UI threads and
 *   `system_server` Binder threads are never blocked by filesystem writes.
 * - Consecutive semantically identical statuses (ignoring `ts`) are deduplicated, and rapid burst
 *   updates to the same file are coalesced within [debounceWindowMs] (latest payload wins).
 */
class HostStatusWriter(
    private val pidProvider: () -> Int = { runCatching { Process.myPid() }.getOrDefault(0) },
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val ceStatusPathProvider: (String, String?) -> String = HookConfigKeys::hostCeStatusPath,
    private val deStatusPathProvider: (String, String?) -> String = HookConfigKeys::hostDeStatusPath,
    private val debounceWindowMs: Long = DEFAULT_DEBOUNCE_WINDOW_MS,
    private val sameStateThrottleMs: Long = DEFAULT_SAME_STATE_THROTTLE_MS,
    private val asyncEnabled: Boolean = true,
    private val writerExecutor: ScheduledExecutorService? = null
) {
    private data class PendingWrite(
        val targetFile: File,
        val payload: String,
        val fingerprint: String,
        val enqueuedAtMs: Long
    )

    private data class CommittedWrite(
        val fingerprint: String,
        val committedAtMs: Long
    )

    private val stateLock = ReentrantLock()
    private val idleCondition = stateLock.newCondition()
    private val pendingByPath = HashMap<String, PendingWrite>()
    private val scheduledFutures = HashMap<String, ScheduledFuture<*>>()
    private val lastCommittedByPath = HashMap<String, CommittedWrite>()
    private var pendingJobCount = 0
    private var activeWriteCount = 0

    private val diskWrites = AtomicLong(0L)
    private val dedupSkipped = AtomicLong(0L)
    private val coalesced = AtomicLong(0L)
    private val failedWrites = AtomicLong(0L)

    /**
     * Writes an exclusive status file for a single Hook unit asynchronously with debounce & dedup.
     */
    fun writeUnitStatus(
        packageName: String,
        unitId: String,
        state: HookHealthState,
        error: String? = null,
        deviceProtected: Boolean = false,
        extraFields: Map<String, Any?> = emptyMap(),
        initCostMs: Long? = null,
        slowCalls: Long? = null,
        circuitBroken: Boolean? = null,
        forceWrite: Boolean = false
    ): File? {
        require(unitId.isNotBlank()) { "unitId must not be blank for exclusive status file" }
        val targetPath = if (deviceProtected) {
            deStatusPathProvider(packageName, unitId)
        } else {
            ceStatusPathProvider(packageName, unitId)
        }
        val sanitizedError = error?.let(::sanitizeErrorMessage)?.takeIf { it.isNotEmpty() }
        val payload = JSONObject().apply {
            put("unitId", unitId)
            put("ok", state == HookHealthState.OK || state == HookHealthState.PARTIAL)
            put("partial", state == HookHealthState.PARTIAL)
            put("state", state.name)
            put("ts", clockMs())
            if (sanitizedError != null) {
                put("error", sanitizedError)
            }
            for ((k, v) in extraFields) {
                if (v != null) put(k, v)
            }
            if (initCostMs != null && initCostMs >= 0L) {
                put(FIELD_INIT_COST_MS, initCostMs)
            }
            if (slowCalls != null && slowCalls >= 0L) {
                put(FIELD_SLOW_CALLS, slowCalls)
            }
            if (circuitBroken != null) {
                put(FIELD_CIRCUIT_BROKEN, circuitBroken)
            }
        }
        val fingerprint = buildUnitFingerprint(
            unitId = unitId,
            state = state,
            sanitizedError = sanitizedError,
            extraFields = extraFields,
            initCostMs = initCostMs,
            slowCalls = slowCalls,
            circuitBroken = circuitBroken
        )
        return enqueueStatusWrite(
            targetFile = File(targetPath),
            payload = payload.toString(),
            fingerprint = fingerprint,
            forceWrite = forceWrite
        )
    }

    /**
     * Convenience overload accepting [HookStatusDiagnostics].
     */
    fun writeUnitStatus(
        packageName: String,
        unitId: String,
        state: HookHealthState,
        diagnostics: HookStatusDiagnostics,
        error: String? = null,
        deviceProtected: Boolean = false,
        extraFields: Map<String, Any?> = emptyMap(),
        forceWrite: Boolean = false
    ): File? = writeUnitStatus(
        packageName = packageName,
        unitId = unitId,
        state = state,
        error = error,
        deviceProtected = deviceProtected,
        extraFields = extraFields,
        initCostMs = diagnostics.initCostMs,
        slowCalls = diagnostics.slowCalls,
        circuitBroken = diagnostics.circuitBroken,
        forceWrite = forceWrite
    )

    /**
     * Legacy compatibility overload writing to `hyper_enhanced_hook_status.json`
     * for single-unit hosts probed via the legacy path.
     */
    fun writeLegacyStatus(
        packageName: String,
        ok: Boolean,
        partial: Boolean = false,
        error: String? = null,
        deviceProtected: Boolean = false,
        initCostMs: Long? = null,
        slowCalls: Long? = null,
        circuitBroken: Boolean? = null,
        forceWrite: Boolean = false
    ): File? {
        val targetPath = if (deviceProtected) {
            deStatusPathProvider(packageName, null)
        } else {
            ceStatusPathProvider(packageName, null)
        }
        val state = when {
            !ok -> HookHealthState.FAILED
            partial -> HookHealthState.PARTIAL
            else -> HookHealthState.OK
        }
        val sanitizedError = error?.let(::sanitizeErrorMessage)?.takeIf { it.isNotEmpty() }
        val payload = JSONObject().apply {
            put("ok", ok)
            put("partial", partial)
            put("state", state.name)
            put("ts", clockMs())
            if (sanitizedError != null) {
                put("error", sanitizedError)
            }
            if (initCostMs != null && initCostMs >= 0L) {
                put(FIELD_INIT_COST_MS, initCostMs)
            }
            if (slowCalls != null && slowCalls >= 0L) {
                put(FIELD_SLOW_CALLS, slowCalls)
            }
            if (circuitBroken != null) {
                put(FIELD_CIRCUIT_BROKEN, circuitBroken)
            }
        }
        val fingerprint = "legacy|ok=$ok|partial=$partial|state=${state.name}|err=$sanitizedError|" +
            "init=$initCostMs|slow=$slowCalls|cb=$circuitBroken"
        return enqueueStatusWrite(
            targetFile = File(targetPath),
            payload = payload.toString(),
            fingerprint = fingerprint,
            forceWrite = forceWrite
        )
    }

    /**
     * Asynchronously writes [payload] to [targetFile] using same-directory unique temp file +
     * `renameTo`, applying deduplication and debounce coalescing.
     */
    fun writeStatusFile(targetFile: File, payload: String): File? {
        return enqueueStatusWrite(
            targetFile = targetFile,
            payload = payload,
            fingerprint = normalizeRawPayloadFingerprint(payload),
            forceWrite = false
        )
    }

    /**
     * Synchronous atomic write helper for explicit off-hot-path callers or diagnostics.
     */
    fun writeStatusFileSync(targetFile: File, payload: String): File? {
        val result = performAtomicWrite(targetFile, payload)
        if (result != null) {
            val fingerprint = normalizeRawPayloadFingerprint(payload)
            stateLock.withLock {
                lastCommittedByPath[targetFile.path] = CommittedWrite(fingerprint, clockMs())
            }
        }
        return result
    }

    /**
     * Immediately drains all pending/debounced writes onto the worker thread and blocks until
     * every queued atomic write completes (or [timeoutMs] expires).
     * Intended for deterministic unit testing and graceful shutdown.
     */
    fun flush(timeoutMs: Long = 2_000L): Boolean {
        if (!asyncEnabled) return true
        val executor = writerExecutor ?: SHARED_WRITER_EXECUTOR
        val immediatePaths = ArrayList<String>()
        stateLock.withLock {
            for ((path, future) in scheduledFutures.entries.toList()) {
                if (future.cancel(false)) {
                    scheduledFutures.remove(path)
                    pendingJobCount = (pendingJobCount - 1).coerceAtLeast(0)
                    if (pendingByPath.containsKey(path)) {
                        immediatePaths.add(path)
                    }
                }
            }
            for (path in immediatePaths) {
                val scheduled = runCatching {
                    pendingJobCount++
                    val f = executor.schedule(Runnable { drainPath(path) }, 0L, TimeUnit.MILLISECONDS)
                    scheduledFutures[path] = f
                    true
                }.getOrDefault(false)
                if (!scheduled) {
                    pendingJobCount = (pendingJobCount - 1).coerceAtLeast(0)
                    pendingByPath.remove(path)
                }
            }
            if (pendingByPath.isEmpty() && pendingJobCount == 0 && activeWriteCount == 0) {
                return true
            }
        }
        return awaitIdle(timeoutMs)
    }

    /**
     * Waits without cancelling debounce timers until all pending and active writes finish.
     */
    fun awaitIdle(timeoutMs: Long = 2_000L): Boolean {
        var remainingNs = TimeUnit.MILLISECONDS.toNanos(timeoutMs.coerceAtLeast(0L))
        stateLock.withLock {
            while (pendingByPath.isNotEmpty() || pendingJobCount > 0 || activeWriteCount > 0) {
                if (remainingNs <= 0L) return false
                try {
                    remainingNs = idleCondition.awaitNanos(remainingNs)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return false
                }
            }
            return true
        }
    }

    /**
     * Clears deduplication history so the next status update is guaranteed to hit disk.
     */
    fun resetDedupState() {
        stateLock.withLock {
            lastCommittedByPath.clear()
        }
    }

    fun stats(): HostStatusWriterStats = HostStatusWriterStats(
        diskWrites = diskWrites.get(),
        dedupSkipped = dedupSkipped.get(),
        coalesced = coalesced.get(),
        failedWrites = failedWrites.get()
    )

    // -------------------------------------------------------------------------
    // Internals
    // -------------------------------------------------------------------------

    private fun enqueueStatusWrite(
        targetFile: File,
        payload: String,
        fingerprint: String,
        forceWrite: Boolean
    ): File? {
        val now = clockMs()
        val path = targetFile.path

        if (!asyncEnabled) {
            val shouldSkip = stateLock.withLock {
                !forceWrite && isSameAsCommitted(path, fingerprint, now)
            }
            if (shouldSkip) {
                dedupSkipped.incrementAndGet()
                return targetFile
            }
            val written = performAtomicWrite(targetFile, payload)
            if (written != null) {
                stateLock.withLock {
                    lastCommittedByPath[path] = CommittedWrite(fingerprint, now)
                }
            }
            return written
        }

        val executor = writerExecutor ?: SHARED_WRITER_EXECUTOR
        stateLock.withLock {
            val existingPending = pendingByPath[path]
            if (existingPending != null) {
                if (!forceWrite && existingPending.fingerprint == fingerprint) {
                    dedupSkipped.incrementAndGet()
                    return targetFile
                }
                coalesced.incrementAndGet()
            } else if (!forceWrite && isSameAsCommitted(path, fingerprint, now)) {
                dedupSkipped.incrementAndGet()
                return targetFile
            }

            pendingByPath[path] = PendingWrite(
                targetFile = targetFile,
                payload = payload,
                fingerprint = fingerprint,
                enqueuedAtMs = now
            )

            if (!scheduledFutures.containsKey(path)) {
                val delayMs = if (forceWrite) 0L else debounceWindowMs.coerceAtLeast(0L)
                val scheduled = runCatching {
                    pendingJobCount++
                    val future = executor.schedule(Runnable { drainPath(path) }, delayMs, TimeUnit.MILLISECONDS)
                    scheduledFutures[path] = future
                    true
                }.onFailure { tr ->
                    pendingJobCount = (pendingJobCount - 1).coerceAtLeast(0)
                    pendingByPath.remove(path)
                    failedWrites.incrementAndGet()
                    HyperLog.w(TAG, "Failed to schedule status write for ${targetFile.name}: ${tr.message}", tr)
                }.getOrDefault(false)
                if (!scheduled) return null
            }
        }
        return targetFile
    }

    private fun drainPath(path: String) {
        val task: PendingWrite? = stateLock.withLock {
            scheduledFutures.remove(path)
            pendingJobCount = (pendingJobCount - 1).coerceAtLeast(0)
            val removed = pendingByPath.remove(path)
            if (removed != null) {
                activeWriteCount++
            }
            removed
        }
        if (task == null) {
            notifyIfIdle()
            return
        }
        try {
            val written = performAtomicWrite(task.targetFile, task.payload)
            if (written != null) {
                val committedAt = clockMs()
                stateLock.withLock {
                    lastCommittedByPath[path] = CommittedWrite(task.fingerprint, committedAt)
                }
            }
        } finally {
            stateLock.withLock {
                activeWriteCount = (activeWriteCount - 1).coerceAtLeast(0)
                if (pendingByPath.isEmpty() && pendingJobCount == 0 && activeWriteCount == 0) {
                    idleCondition.signalAll()
                }
            }
        }
    }

    private fun notifyIfIdle() {
        stateLock.withLock {
            if (pendingByPath.isEmpty() && pendingJobCount == 0 && activeWriteCount == 0) {
                idleCondition.signalAll()
            }
        }
    }

    private fun isSameAsCommitted(path: String, fingerprint: String, nowMs: Long): Boolean {
        val committed = lastCommittedByPath[path] ?: return false
        if (committed.fingerprint != fingerprint) return false
        val throttle = sameStateThrottleMs
        return throttle <= 0L || (nowMs - committed.committedAtMs) < throttle
    }

    private fun performAtomicWrite(targetFile: File, payload: String): File? {
        val parent = targetFile.parentFile
        val tmpFile = File(
            parent,
            "${targetFile.name}.${pidProvider()}.${TEMP_SEQ.incrementAndGet()}.tmp"
        )
        return runCatching {
            parent?.mkdirs()
            tmpFile.writeText(payload, Charsets.UTF_8)
            if (!tmpFile.renameTo(targetFile)) {
                targetFile.writeText(payload, Charsets.UTF_8)
                runCatching { tmpFile.delete() }
            }
            diskWrites.incrementAndGet()
            targetFile
        }.onFailure { tr ->
            runCatching { tmpFile.delete() }
            failedWrites.incrementAndGet()
            HyperLog.w(TAG, "Failed to write status file ${targetFile.name}: ${tr.message}", tr)
        }.getOrNull()
    }

    private fun buildUnitFingerprint(
        unitId: String,
        state: HookHealthState,
        sanitizedError: String?,
        extraFields: Map<String, Any?>,
        initCostMs: Long?,
        slowCalls: Long?,
        circuitBroken: Boolean?
    ): String {
        val sb = StringBuilder(128)
        sb.append("unit=").append(unitId)
            .append("|state=").append(state.name)
            .append("|err=").append(sanitizedError ?: "")
            .append("|init=").append(initCostMs ?: "")
            .append("|slow=").append(slowCalls ?: "")
            .append("|cb=").append(circuitBroken ?: "")
        if (extraFields.isNotEmpty()) {
            val sorted = TreeMap<String, Any?>()
            for ((k, v) in extraFields) {
                if (v != null && k != "ts") sorted[k] = v
            }
            for ((k, v) in sorted) {
                sb.append('|').append(k).append('=').append(v)
            }
        }
        return sb.toString()
    }

    private fun normalizeRawPayloadFingerprint(payload: String): String =
        TS_FIELD_REGEX.replace(payload, "\"ts\":0")

    private fun sanitizeErrorMessage(error: String): String =
        error.replace('\n', ' ').replace('\r', ' ').trim()

    companion object {
        private const val TAG = "HostStatusWriter"
        const val FIELD_INIT_COST_MS = "initCostMs"
        const val FIELD_SLOW_CALLS = "slowCalls"
        const val FIELD_CIRCUIT_BROKEN = "circuitBroken"

        const val DEFAULT_DEBOUNCE_WINDOW_MS: Long = 100L
        const val DEFAULT_SAME_STATE_THROTTLE_MS: Long = 60_000L

        private val TEMP_SEQ = AtomicLong(0L)
        private val THREAD_SEQ = AtomicInteger(0)
        private val TS_FIELD_REGEX = Regex(""""ts"\s*:\s*-?\d+""")

        private val SHARED_WRITER_EXECUTOR: ScheduledExecutorService by lazy {
            ScheduledThreadPoolExecutor(
                1,
                ThreadFactory { runnable ->
                    Thread(runnable, "HyperEnhanced-StatusWriter-${THREAD_SEQ.incrementAndGet()}").apply {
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
