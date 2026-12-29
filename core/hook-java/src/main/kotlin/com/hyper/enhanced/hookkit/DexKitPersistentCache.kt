/*
 * Adapted from HyperPasskey (https://github.com/Howard20181/HyperPasskey)
 * Copyright (C) Howard20181
 * Generalized for HyperEnhanced hookkit foundation (2026-12-29)
 *
 * Licensed under the GNU General Public License v3.0 (GPL-3.0).
 */
package com.hyper.enhanced.hookkit

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.hyper.enhanced.logging.HyperLog
import org.json.JSONArray
import org.luckypray.dexkit.DexKitCacheBridge
import org.luckypray.dexkit.annotations.DexKitExperimentalApi
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Pure JVM helper for `pkg:versionName-versionCode` DexKit cache bucketing and safe filenames.
 */
object DexKitCacheBucket {
    private val UNSAFE_CHARS = Regex("[^A-Za-z0-9._-]")

    fun versionTag(versionName: String, versionCode: Long): String {
        val name = versionName.trim().ifEmpty { "0" }
        return "$name-$versionCode"
    }

    fun bucketId(packageName: String, version: String): String {
        val pkg = packageName.trim().ifEmpty { "unknown_pkg" }
        val ver = version.trim().ifEmpty { "0" }
        return "$pkg:$ver"
    }

    fun bucketId(packageName: String, versionName: String, versionCode: Long): String =
        bucketId(packageName, versionTag(versionName, versionCode))

    fun keyPrefix(packageName: String, version: String): String =
        "${bucketId(packageName, version)}/"

    fun keyPrefix(packageName: String, versionName: String, versionCode: Long): String =
        "${bucketId(packageName, versionName, versionCode)}/"

    fun scopeKey(packageName: String, version: String, rawKey: String): String =
        keyPrefix(packageName, version) + rawKey

    fun scopeKey(packageName: String, versionName: String, versionCode: Long, rawKey: String): String =
        keyPrefix(packageName, versionName, versionCode) + rawKey

    fun unscopeKey(bucketPrefix: String, storedKey: String): String? =
        if (storedKey.startsWith(bucketPrefix)) storedKey.removePrefix(bucketPrefix) else null

    fun dbFileName(packageName: String, version: String, namespace: String = "dexkit"): String {
        val safeNs = sanitize(namespace)
        val safePkg = sanitize(packageName)
        val safeVer = sanitize(version)
        return "${safeNs}_${safePkg}_${safeVer}.db"
    }

    fun dbFileName(
        packageName: String,
        versionName: String,
        versionCode: Long,
        namespace: String = "dexkit"
    ): String = dbFileName(packageName, versionTag(versionName, versionCode), namespace)

    private fun sanitize(value: String): String =
        UNSAFE_CHARS.replace(value.trim().ifEmpty { "0" }, "_").replace("..", "_")
}

/**
 * Feature-agnostic SQLite-backed persistent cache for DexKit, partitioned by `pkg:version` bucket.
 */
@OptIn(DexKitExperimentalApi::class)
class DexKitPersistentCache(
    private val dbFile: File,
    val bucketKey: String = "",
    private val onError: ((String, Throwable) -> Unit)? = null
) : DexKitCacheBridge.Cache {

    private val keyPrefix: String = bucketKey.trim().takeIf { it.isNotEmpty() }?.let { "$it/" }.orEmpty()

    private var db: SQLiteDatabase? = null
    private var dbFailed = false

    private val memoryValues = ConcurrentHashMap<String, String>()
    private val memoryLists = ConcurrentHashMap<String, List<String>>()

    @Synchronized
    private fun database(): SQLiteDatabase? {
        db?.let { if (it.isOpen) return it }
        if (dbFailed) return null

        var opened: SQLiteDatabase? = null
        return try {
            dbFile.parentFile?.mkdirs()
            opened = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
            opened.enableWriteAheadLogging()
            opened.execSQL(
                "CREATE TABLE IF NOT EXISTS $TABLE (" +
                    "key TEXT PRIMARY KEY NOT NULL, " +
                    "value TEXT NOT NULL, " +
                    "is_list INTEGER NOT NULL)"
            )
            db = opened
            opened
        } catch (tr: Throwable) {
            runCatching { opened?.close() }
            dbFailed = true
            logError("persistent cache unavailable, falling back to memory: ${dbFile.name}", tr)
            null
        }
    }

    private fun fullKey(key: String): String = if (keyPrefix.isEmpty()) key else keyPrefix + key

    private fun logError(message: String, tr: Throwable) {
        HyperLog.e(TAG, message, tr)
        runCatching { onError?.invoke(message, tr) }
    }

    fun hasKey(key: String): Boolean {
        val scoped = fullKey(key)
        if (memoryValues.containsKey(scoped) || memoryLists.containsKey(scoped)) {
            return true
        }
        val database = database() ?: return false
        return try {
            database.rawQuery(
                "SELECT 1 FROM $TABLE WHERE key = ? LIMIT 1",
                arrayOf(scoped)
            ).use { cursor -> cursor.moveToFirst() }
        } catch (tr: Throwable) {
            logError("hasKey failed for key=$key", tr)
            false
        }
    }

    fun hasCachedEntries(): Boolean = getAllKeys().isNotEmpty()

    override fun getString(key: String, default: String?): String? {
        val scoped = fullKey(key)
        memoryValues[scoped]?.let { return it }
        val database = database()
        if (database != null) {
            try {
                database.rawQuery(
                    "SELECT value FROM $TABLE WHERE key = ? AND is_list = 0",
                    arrayOf(scoped)
                ).use { cursor ->
                    if (cursor.moveToFirst()) {
                        val value = cursor.getString(0)
                        memoryValues[scoped] = value
                        return value
                    }
                }
            } catch (tr: Throwable) {
                logError("getString failed for key=$key", tr)
            }
        }
        return memoryValues[scoped] ?: default
    }

    override fun putString(key: String, value: String) {
        val scoped = fullKey(key)
        memoryValues[scoped] = value
        val database = database() ?: return
        try {
            val values = ContentValues().apply {
                put("key", scoped)
                put("value", value)
                put("is_list", 0)
            }
            database.insertWithOnConflict(TABLE, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        } catch (tr: Throwable) {
            logError("putString failed for key=$key", tr)
        }
    }

    override fun getStringList(key: String, default: List<String>?): List<String>? {
        val scoped = fullKey(key)
        memoryLists[scoped]?.let { return it }
        val database = database()
        if (database != null) {
            try {
                database.rawQuery(
                    "SELECT value FROM $TABLE WHERE key = ? AND is_list = 1",
                    arrayOf(scoped)
                ).use { cursor ->
                    if (cursor.moveToFirst()) {
                        val array = JSONArray(cursor.getString(0))
                        val result = ArrayList<String>(array.length())
                        for (i in 0 until array.length()) {
                            result.add(array.getString(i))
                        }
                        memoryLists[scoped] = result
                        return result
                    }
                }
            } catch (tr: Throwable) {
                logError("getStringList failed for key=$key", tr)
            }
        }
        return memoryLists[scoped] ?: default
    }

    override fun putStringList(key: String, value: List<String>) {
        val scoped = fullKey(key)
        memoryLists[scoped] = value.toList()
        val database = database() ?: return
        try {
            val array = JSONArray()
            for (item in value) {
                array.put(item)
            }
            val values = ContentValues().apply {
                put("key", scoped)
                put("value", array.toString())
                put("is_list", 1)
            }
            database.insertWithOnConflict(TABLE, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        } catch (tr: Throwable) {
            logError("putStringList failed for key=$key", tr)
        }
    }

    override fun remove(key: String) {
        val scoped = fullKey(key)
        memoryValues.remove(scoped)
        memoryLists.remove(scoped)
        val database = database() ?: return
        try {
            database.delete(TABLE, "key = ?", arrayOf(scoped))
        } catch (tr: Throwable) {
            logError("remove failed for key=$key", tr)
        }
    }

    override fun getAllKeys(): Collection<String> {
        val keys = LinkedHashSet<String>()
        for (k in memoryValues.keys) {
            unscopeIfMatch(k)?.let(keys::add)
        }
        for (k in memoryLists.keys) {
            unscopeIfMatch(k)?.let(keys::add)
        }
        val database = database() ?: return keys
        try {
            val query = if (keyPrefix.isEmpty()) {
                database.rawQuery("SELECT key FROM $TABLE", null)
            } else {
                database.rawQuery(
                    "SELECT key FROM $TABLE WHERE key LIKE ? ESCAPE '\\'",
                    arrayOf("${escapeLikePattern(keyPrefix)}%")
                )
            }
            query.use { cursor ->
                while (cursor.moveToNext()) {
                    unscopeIfMatch(cursor.getString(0))?.let(keys::add)
                }
            }
        } catch (tr: Throwable) {
            logError("getAllKeys failed", tr)
        }
        return keys
    }

    override fun clearAll() {
        if (keyPrefix.isEmpty()) {
            memoryValues.clear()
            memoryLists.clear()
        } else {
            memoryValues.keys.removeIf { it.startsWith(keyPrefix) }
            memoryLists.keys.removeIf { it.startsWith(keyPrefix) }
        }
        val database = database() ?: return
        try {
            if (keyPrefix.isEmpty()) {
                database.delete(TABLE, null, null)
            } else {
                database.delete(TABLE, "key LIKE ? ESCAPE '\\'", arrayOf("${escapeLikePattern(keyPrefix)}%"))
            }
        } catch (tr: Throwable) {
            logError("clearAll failed", tr)
        }
    }

    private fun escapeLikePattern(prefix: String): String =
        prefix.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    private fun unscopeIfMatch(storedKey: String): String? =
        if (keyPrefix.isEmpty()) storedKey else DexKitCacheBucket.unscopeKey(keyPrefix, storedKey)

    @Synchronized
    fun close() {
        runCatching { db?.close() }
        db = null
    }

    companion object {
        private const val TABLE = "dexkit_cache"
        private const val TAG = "DexKitCache"

        fun openForPackage(
            cacheDir: File,
            packageName: String,
            version: String,
            namespace: String = "dexkit",
            onError: ((String, Throwable) -> Unit)? = null
        ): DexKitPersistentCache {
            val dbFile = File(cacheDir, DexKitCacheBucket.dbFileName(packageName, version, namespace))
            return DexKitPersistentCache(
                dbFile = dbFile,
                bucketKey = DexKitCacheBucket.bucketId(packageName, version),
                onError = onError
            )
        }

        fun openForPackage(
            cacheDir: File,
            packageName: String,
            versionName: String,
            versionCode: Long,
            namespace: String = "dexkit",
            onError: ((String, Throwable) -> Unit)? = null
        ): DexKitPersistentCache = openForPackage(
            cacheDir = cacheDir,
            packageName = packageName,
            version = DexKitCacheBucket.versionTag(versionName, versionCode),
            namespace = namespace,
            onError = onError
        )

        fun createAsyncScanner(
            config: DexKitScanConfig = DexKitScanConfig()
        ): DexKitAsyncScanner = DexKitAsyncScanner(config = config)
    }
}
