/*
 * Adapted from HyperPasskey (https://github.com/Howard20181/HyperPasskey)
 * Copyright (C) Howard20181
 * Modified for HyperEnhanced integration (2026-12-23)
 *
 * Licensed under the GNU General Public License v3.0 (GPL-3.0).
 */
package com.hyper.enhanced.passkey

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import io.github.libxposed.api.XposedModule
import org.json.JSONArray
import org.luckypray.dexkit.DexKitCacheBridge
import org.luckypray.dexkit.annotations.DexKitExperimentalApi
import java.io.File
import java.util.concurrent.ConcurrentHashMap

@OptIn(DexKitExperimentalApi::class)
internal class DexKitPersistentCache(
    private val module: XposedModule,
    private val dbFile: File
) : DexKitCacheBridge.Cache {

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
            logError("persistent cache unavailable, falling back to memory: $dbFile", tr)
            null
        }
    }

    private fun logError(message: String, tr: Throwable) {
        module.log(Log.ERROR, "${PasskeyConstants.TAG}Cache", message, tr)
    }

    override fun getString(key: String, default: String?): String? {
        val database = database()
        if (database != null) {
            try {
                database.rawQuery(
                    "SELECT value FROM $TABLE WHERE key = ? AND is_list = 0",
                    arrayOf(key)
                ).use { cursor ->
                    if (cursor.moveToFirst()) return cursor.getString(0)
                }
            } catch (tr: Throwable) {
                logError("getString failed for key=$key", tr)
            }
        }
        return memoryValues[key] ?: default
    }

    override fun putString(key: String, value: String) {
        memoryValues[key] = value
        val database = database() ?: return
        try {
            val values = ContentValues().apply {
                put("key", key)
                put("value", value)
                put("is_list", 0)
            }
            database.insertWithOnConflict(TABLE, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        } catch (tr: Throwable) {
            logError("putString failed for key=$key", tr)
        }
    }

    override fun getStringList(key: String, default: List<String>?): List<String>? {
        val database = database()
        if (database != null) {
            try {
                database.rawQuery(
                    "SELECT value FROM $TABLE WHERE key = ? AND is_list = 1",
                    arrayOf(key)
                ).use { cursor ->
                    if (cursor.moveToFirst()) {
                        val array = JSONArray(cursor.getString(0))
                        val result = ArrayList<String>(array.length())
                        for (i in 0 until array.length()) {
                            result.add(array.getString(i))
                        }
                        return result
                    }
                }
            } catch (tr: Throwable) {
                logError("getStringList failed for key=$key", tr)
            }
        }
        return memoryLists[key] ?: default
    }

    override fun putStringList(key: String, value: List<String>) {
        memoryLists[key] = value.toList()
        val database = database() ?: return
        try {
            val array = JSONArray()
            for (item in value) {
                array.put(item)
            }
            val values = ContentValues().apply {
                put("key", key)
                put("value", array.toString())
                put("is_list", 1)
            }
            database.insertWithOnConflict(TABLE, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        } catch (tr: Throwable) {
            logError("putStringList failed for key=$key", tr)
        }
    }

    override fun remove(key: String) {
        memoryValues.remove(key)
        memoryLists.remove(key)
        val database = database() ?: return
        try {
            database.delete(TABLE, "key = ?", arrayOf(key))
        } catch (tr: Throwable) {
            logError("remove failed for key=$key", tr)
        }
    }

    override fun getAllKeys(): Collection<String> {
        val keys = HashSet<String>()
        keys.addAll(memoryValues.keys)
        keys.addAll(memoryLists.keys)
        val database = database() ?: return keys
        try {
            database.rawQuery("SELECT key FROM $TABLE", null).use { cursor ->
                while (cursor.moveToNext()) {
                    keys.add(cursor.getString(0))
                }
            }
        } catch (tr: Throwable) {
            logError("getAllKeys failed", tr)
        }
        return keys
    }

    override fun clearAll() {
        memoryValues.clear()
        memoryLists.clear()
        val database = database() ?: return
        try {
            database.delete(TABLE, null, null)
        } catch (tr: Throwable) {
            logError("clearAll failed", tr)
        }
    }

    @Synchronized
    fun close() {
        runCatching { db?.close() }
        db = null
    }

    private companion object {
        const val TABLE = "dexkit_cache"
    }
}
