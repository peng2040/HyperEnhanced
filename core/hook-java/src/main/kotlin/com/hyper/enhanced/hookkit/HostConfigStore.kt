package com.hyper.enhanced.hookkit

import com.hyper.enhanced.contract.HookConfigKeys
import com.hyper.enhanced.logging.HyperLog
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Runtime diagnostics counters for [HostConfigStore].
 */
data class HostConfigStoreStats(
    val snapshotHits: Long,
    val statChecks: Long,
    val diskReads: Long,
    val asyncRefreshScheduled: Long,
    val parseFailures: Long
)

/**
 * Lock-free in-memory snapshot configuration store for CE / DE / System JSON configs.
 *
 * Hot-path reads ([getHostConfigSnapshot], [getSystemConfigSnapshot], [loadHostConfig],
 * [loadSystemConfig], [loadFile]) read directly from an [AtomicReference] immutable snapshot map
 * with zero disk I/O inside [minRefreshIntervalMs]. Once the throttle window elapses, a
 * deduplicated low-priority daemon background task checks `exists + mtime + length` and only
 * re-reads/parses JSON when the underlying file changed.
 *
 * Low-frequency callers that require immediate fresh state can use [refreshHostConfig],
 * [refreshSystemConfig], [refreshFile], or [refreshHostConfigAsync].
 */
class HostConfigStore(
    private val systemConfigPath: String = HookConfigKeys.SYSTEM_HOOK_CONFIG_PATH,
    private val cePathProvider: (String) -> String = HookConfigKeys::hostCeConfigPath,
    private val dePathProvider: (String) -> String = HookConfigKeys::hostDeConfigPath,
    private val minRefreshIntervalMs: Long = DEFAULT_MIN_REFRESH_INTERVAL_MS,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val asyncRefreshEnabled: Boolean = true,
    private val refreshExecutor: ExecutorService? = null
) {
    private data class SnapshotEntry(
        val resolvedPath: String,
        val exists: Boolean,
        val mtime: Long,
        val length: Long,
        val json: JSONObject,
        val lastCheckedAtMs: Long,
        val lastLoadedAtMs: Long
    )

    private val snapshots = AtomicReference<Map<String, SnapshotEntry>>(emptyMap())
    private val refreshInFlight = ConcurrentHashMap<String, Boolean>()

    private val pendingLock = ReentrantLock()
    private val pendingIdleCondition = pendingLock.newCondition()
    private var pendingRefreshCount = 0

    private val snapshotHits = AtomicLong(0L)
    private val statChecks = AtomicLong(0L)
    private val diskReads = AtomicLong(0L)
    private val asyncRefreshScheduled = AtomicLong(0L)
    private val parseFailures = AtomicLong(0L)

    // -------------------------------------------------------------------------
    // Hot-path lock-free snapshot APIs (zero disk I/O when warm)
    // -------------------------------------------------------------------------

    /**
     * Strictly zero-disk-I/O snapshot lookup. Returns `null` if no snapshot has been loaded yet,
     * optionally triggering an asynchronous background preload.
     */
    fun peekHostConfigSnapshot(
        packageName: String,
        includeDeviceProtected: Boolean = false,
        triggerAsyncPreload: Boolean = false
    ): JSONObject? {
        val key = hostKey(packageName, includeDeviceProtected)
        val entry = snapshots.get()[key]
        if (entry != null) {
            snapshotHits.incrementAndGet()
            maybeScheduleBackgroundRefresh(key, entry) {
                resolveHostFile(packageName, includeDeviceProtected)
            }
            return entry.json
        }
        if (triggerAsyncPreload && asyncRefreshEnabled) {
            scheduleBackgroundRefresh(key) {
                resolveHostFile(packageName, includeDeviceProtected)
            }
        }
        return null
    }

    /**
     * Strictly zero-disk-I/O snapshot lookup for `system_server` config.
     */
    fun peekSystemConfigSnapshot(triggerAsyncPreload: Boolean = false): JSONObject? {
        val key = systemKey()
        val entry = snapshots.get()[key]
        if (entry != null) {
            snapshotHits.incrementAndGet()
            maybeScheduleBackgroundRefresh(key, entry) { File(systemConfigPath) }
            return entry.json
        }
        if (triggerAsyncPreload && asyncRefreshEnabled) {
            scheduleBackgroundRefresh(key) { File(systemConfigPath) }
        }
        return null
    }

    /**
     * Hot-path lock-free read of host config snapshot.
     *
     * When warm, performs zero disk I/O on the calling thread and refreshes asynchronously in the
     * background once [minRefreshIntervalMs] elapses. On cold miss, performs a single initial load
     * unless [allowBlockingColdLoad] is `false` (in which case an empty [JSONObject] is returned
     * while a background load is triggered).
     */
    fun getHostConfigSnapshot(
        packageName: String,
        includeDeviceProtected: Boolean = false,
        allowBlockingColdLoad: Boolean = true
    ): JSONObject {
        val key = hostKey(packageName, includeDeviceProtected)
        return getOrRefreshSnapshot(
            key = key,
            allowBlockingColdLoad = allowBlockingColdLoad
        ) {
            resolveHostFile(packageName, includeDeviceProtected)
        }
    }

    /**
     * Hot-path lock-free read of `system_server` config snapshot.
     */
    fun getSystemConfigSnapshot(allowBlockingColdLoad: Boolean = true): JSONObject {
        return getOrRefreshSnapshot(
            key = systemKey(),
            allowBlockingColdLoad = allowBlockingColdLoad
        ) {
            File(systemConfigPath)
        }
    }

    /**
     * Hot-path lock-free read of an arbitrary config file snapshot.
     */
    fun getFileSnapshot(
        file: File,
        allowBlockingColdLoad: Boolean = true
    ): JSONObject {
        return getOrRefreshSnapshot(
            key = fileKey(file.path),
            allowBlockingColdLoad = allowBlockingColdLoad
        ) {
            file
        }
    }

    // -------------------------------------------------------------------------
    // Explicit low-frequency refresh APIs
    // -------------------------------------------------------------------------

    /**
     * Synchronously checks file metadata (`exists + mtime + length`) bypassing the throttle window
     * and reloads JSON if the file changed (or always when [forceReparse] is `true`).
     */
    fun refreshHostConfig(
        packageName: String,
        includeDeviceProtected: Boolean = false,
        forceReparse: Boolean = false
    ): JSONObject {
        val key = hostKey(packageName, includeDeviceProtected)
        return refreshKeySync(
            key = key,
            forceReparse = forceReparse
        ) {
            resolveHostFile(packageName, includeDeviceProtected)
        }
    }

    /**
     * Synchronously refreshes `system_server` config bypassing the throttle window.
     */
    fun refreshSystemConfig(forceReparse: Boolean = false): JSONObject {
        return refreshKeySync(
            key = systemKey(),
            forceReparse = forceReparse
        ) {
            File(systemConfigPath)
        }
    }

    /**
     * Synchronously refreshes a specific config file bypassing the throttle window.
     */
    fun refreshFile(file: File, forceReparse: Boolean = false): JSONObject {
        return refreshKeySync(
            key = fileKey(file.path),
            forceReparse = forceReparse
        ) {
            file
        }
    }

    /**
     * Explicitly triggers an immediate background refresh for a host config without blocking.
     */
    fun refreshHostConfigAsync(
        packageName: String,
        includeDeviceProtected: Boolean = false,
        forceReparse: Boolean = false,
        onUpdated: ((JSONObject) -> Unit)? = null
    ) {
        val key = hostKey(packageName, includeDeviceProtected)
        scheduleBackgroundRefresh(
            key = key,
            forceReparse = forceReparse,
            onUpdated = onUpdated
        ) {
            resolveHostFile(packageName, includeDeviceProtected)
        }
    }

    /**
     * Explicitly triggers an immediate background refresh for `system_server` config.
     */
    fun refreshSystemConfigAsync(
        forceReparse: Boolean = false,
        onUpdated: ((JSONObject) -> Unit)? = null
    ) {
        scheduleBackgroundRefresh(
            key = systemKey(),
            forceReparse = forceReparse,
            onUpdated = onUpdated
        ) {
            File(systemConfigPath)
        }
    }

    /**
     * Cold-start preload helper (performs initial load once to populate the lock-free snapshot).
     */
    fun preloadHostConfig(
        packageName: String,
        includeDeviceProtected: Boolean = false
    ): JSONObject = refreshHostConfig(packageName, includeDeviceProtected, forceReparse = false)

    // -------------------------------------------------------------------------
    // Backward-compatible APIs (delegated to lock-free snapshot path)
    // -------------------------------------------------------------------------

    fun loadHostConfig(
        packageName: String,
        includeDeviceProtected: Boolean = false
    ): JSONObject = getHostConfigSnapshot(packageName, includeDeviceProtected)

    fun loadSystemConfig(): JSONObject = getSystemConfigSnapshot()

    fun loadFile(file: File): JSONObject = getFileSnapshot(file)

    fun invalidate(packageName: String? = null) {
        if (packageName == null) {
            snapshots.set(emptyMap())
            return
        }
        val targets = setOf(
            hostKey(packageName, false),
            hostKey(packageName, true),
            fileKey(cePathProvider(packageName)),
            fileKey(dePathProvider(packageName))
        )
        removeKeys(targets)
    }

    fun invalidateSystemConfig() {
        removeKeys(setOf(systemKey(), fileKey(systemConfigPath)))
    }

    /**
     * Waits until all queued background refresh tasks for this store finish.
     * Intended for deterministic unit testing.
     */
    fun awaitPendingRefreshes(timeoutMs: Long = 2_000L): Boolean {
        var remainingNs = TimeUnit.MILLISECONDS.toNanos(timeoutMs.coerceAtLeast(0L))
        pendingLock.withLock {
            while (pendingRefreshCount > 0) {
                if (remainingNs <= 0L) return false
                try {
                    remainingNs = pendingIdleCondition.awaitNanos(remainingNs)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return false
                }
            }
            return true
        }
    }

    fun stats(): HostConfigStoreStats = HostConfigStoreStats(
        snapshotHits = snapshotHits.get(),
        statChecks = statChecks.get(),
        diskReads = diskReads.get(),
        asyncRefreshScheduled = asyncRefreshScheduled.get(),
        parseFailures = parseFailures.get()
    )

    // -------------------------------------------------------------------------
    // Internals
    // -------------------------------------------------------------------------

    private fun getOrRefreshSnapshot(
        key: String,
        allowBlockingColdLoad: Boolean,
        fileResolver: () -> File
    ): JSONObject {
        val existing = snapshots.get()[key]
        if (existing != null) {
            snapshotHits.incrementAndGet()
            val now = clockMs()
            val interval = minRefreshIntervalMs.coerceAtLeast(0L)
            if (interval == 0L || (now - existing.lastCheckedAtMs) >= interval) {
                if (asyncRefreshEnabled) {
                    scheduleBackgroundRefresh(key, forceReparse = false, onUpdated = null, fileResolver = fileResolver)
                } else {
                    return refreshKeySync(key, forceReparse = false, fileResolver = fileResolver)
                }
            }
            return existing.json
        }
        if (!allowBlockingColdLoad) {
            if (asyncRefreshEnabled) {
                scheduleBackgroundRefresh(key, forceReparse = false, onUpdated = null, fileResolver = fileResolver)
            }
            return EMPTY_JSON
        }
        return refreshKeySync(key, forceReparse = false, fileResolver = fileResolver)
    }

    private fun maybeScheduleBackgroundRefresh(
        key: String,
        entry: SnapshotEntry,
        fileResolver: () -> File
    ) {
        if (!asyncRefreshEnabled) return
        val interval = minRefreshIntervalMs.coerceAtLeast(0L)
        val now = clockMs()
        if (interval == 0L || (now - entry.lastCheckedAtMs) >= interval) {
            scheduleBackgroundRefresh(key, forceReparse = false, onUpdated = null, fileResolver = fileResolver)
        }
    }

    private fun scheduleBackgroundRefresh(
        key: String,
        forceReparse: Boolean = false,
        onUpdated: ((JSONObject) -> Unit)? = null,
        fileResolver: () -> File
    ) {
        if (refreshInFlight.putIfAbsent(key, true) != null) {
            return
        }
        asyncRefreshScheduled.incrementAndGet()
        pendingLock.withLock {
            pendingRefreshCount++
        }
        val executor = refreshExecutor ?: SHARED_REFRESH_EXECUTOR
        val submitted = runCatching {
            executor.execute {
                try {
                    val refreshed = refreshKeySync(key, forceReparse = forceReparse, fileResolver = fileResolver)
                    if (onUpdated != null) {
                        runCatching { onUpdated(refreshed) }
                    }
                } catch (tr: Throwable) {
                    HyperLog.w(TAG, "Async config refresh failed for $key: ${tr.message}", tr)
                } finally {
                    refreshInFlight.remove(key)
                    pendingLock.withLock {
                        pendingRefreshCount = (pendingRefreshCount - 1).coerceAtLeast(0)
                        if (pendingRefreshCount == 0) {
                            pendingIdleCondition.signalAll()
                        }
                    }
                }
            }
            true
        }.getOrDefault(false)

        if (!submitted) {
            refreshInFlight.remove(key)
            pendingLock.withLock {
                pendingRefreshCount = (pendingRefreshCount - 1).coerceAtLeast(0)
                if (pendingRefreshCount == 0) {
                    pendingIdleCondition.signalAll()
                }
            }
        }
    }

    private fun refreshKeySync(
        key: String,
        forceReparse: Boolean,
        fileResolver: () -> File
    ): JSONObject {
        val now = clockMs()
        val file = fileResolver()
        statChecks.incrementAndGet()
        val exists = file.exists() && file.canRead()
        val mtime = if (exists) file.lastModified() else -1L
        val length = if (exists) file.length() else -1L

        val cached = snapshots.get()[key]
        if (!forceReparse &&
            cached != null &&
            cached.resolvedPath == file.path &&
            cached.exists == exists &&
            cached.mtime == mtime &&
            cached.length == length
        ) {
            // File metadata is unchanged; advance lastCheckedAtMs without re-reading or re-parsing.
            if (cached.lastCheckedAtMs != now) {
                putEntry(key, cached.copy(lastCheckedAtMs = now))
            }
            return cached.json
        }

        val parsed = if (exists) {
            diskReads.incrementAndGet()
            runCatching { JSONObject(file.readText(Charsets.UTF_8)) }.getOrElse { tr ->
                parseFailures.incrementAndGet()
                HyperLog.w(TAG, "Failed to parse config ${file.name}: ${tr.message}", tr)
                JSONObject()
            }
        } else {
            JSONObject()
        }

        val entry = SnapshotEntry(
            resolvedPath = file.path,
            exists = exists,
            mtime = mtime,
            length = length,
            json = parsed,
            lastCheckedAtMs = now,
            lastLoadedAtMs = now
        )
        putEntry(key, entry)
        return parsed
    }

    private fun resolveHostFile(packageName: String, includeDeviceProtected: Boolean): File {
        val ceFile = File(cePathProvider(packageName))
        if (ceFile.exists() && ceFile.canRead()) {
            return ceFile
        }
        if (includeDeviceProtected) {
            val deFile = File(dePathProvider(packageName))
            if (deFile.exists() && deFile.canRead()) {
                return deFile
            }
        }
        return ceFile
    }

    private fun putEntry(key: String, entry: SnapshotEntry) {
        while (true) {
            val current = snapshots.get()
            val updated = HashMap<String, SnapshotEntry>(current.size + 1)
            updated.putAll(current)
            updated[key] = entry
            if (snapshots.compareAndSet(current, updated)) {
                return
            }
        }
    }

    private fun removeKeys(keys: Set<String>) {
        while (true) {
            val current = snapshots.get()
            if (current.isEmpty() || keys.none { current.containsKey(it) }) return
            val updated = HashMap<String, SnapshotEntry>(current.size)
            for ((k, v) in current) {
                if (k !in keys) updated[k] = v
            }
            if (snapshots.compareAndSet(current, updated)) {
                return
            }
        }
    }

    private fun hostKey(packageName: String, includeDeviceProtected: Boolean): String =
        "host:$packageName:$includeDeviceProtected"

    private fun systemKey(): String = "sys:$systemConfigPath"

    private fun fileKey(path: String): String = "file:$path"

    companion object {
        private const val TAG = "HostConfigStore"
        const val DEFAULT_MIN_REFRESH_INTERVAL_MS: Long = 5_000L

        private val EMPTY_JSON = JSONObject()
        private val THREAD_SEQ = AtomicInteger(0)

        private val SHARED_REFRESH_EXECUTOR: ExecutorService by lazy {
            ThreadPoolExecutor(
                1,
                1,
                30L,
                TimeUnit.SECONDS,
                LinkedBlockingQueue(),
                ThreadFactory { runnable ->
                    Thread(runnable, "HyperEnhanced-ConfigRefresh-${THREAD_SEQ.incrementAndGet()}").apply {
                        isDaemon = true
                        priority = Thread.MIN_PRIORITY
                    }
                }
            ).apply {
                allowCoreThreadTimeOut(true)
            }
        }
    }
}
