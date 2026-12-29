package com.hyper.enhanced.debug

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import com.hyper.enhanced.AppCompositionRoot
import com.hyper.enhanced.BuildConfig

/**
 * Controlled synchronous IPC provider for `hectl` CLI and ADB (`content://com.hyper.enhanced.debug`).
 *
 * Registered ONLY via `app/src/debug/AndroidManifest.xml` and `app/src/privateStable/AndroidManifest.xml`
 * with `android:permission="android.permission.DUMP"`, and completely absent from `publicStable` builds.
 * Defense-in-depth also rejects calls if `BUILD_CHANNEL == "public"`.
 */
class DebugCommandProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val ctx = context?.applicationContext
        if (BuildConfig.BUILD_CHANNEL == "public" || ctx == null) {
            return DebugCommandResponse.error(
                code = DebugCommandResponse.CODE_DENIED,
                message = "DebugCommandProvider unavailable in this build",
                ts = System.currentTimeMillis()
            ).toBundle()
        }

        AppCompositionRoot.init(ctx)
        val extraMap = extractExtras(extras)
        val dispatcher = DebugCommandDispatcher(AppCompositionRoot.createDebugCommandBackend())
        return dispatcher.dispatch(method = method, arg = arg, extras = extraMap).toBundle()
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0

    private fun extractExtras(extras: Bundle?): Map<String, String> {
        if (extras == null || extras.isEmpty) return emptyMap()
        val out = LinkedHashMap<String, String>(extras.size())
        for (key in extras.keySet()) {
            val value = readExtraAsString(extras, key)
            if (value != null) {
                out[key] = value
            }
        }
        return out
    }

    private fun readExtraAsString(bundle: Bundle, key: String): String? {
        if (!bundle.containsKey(key)) return null
        bundle.getString(key)?.let { return it }
        bundle.getCharSequence(key)?.let { return it.toString() }
        // Type-probe without deprecated Bundle.get(String): a mismatch returns the supplied default.
        val boolFalse = bundle.getBoolean(key, false)
        val boolTrue = bundle.getBoolean(key, true)
        if (boolFalse == boolTrue) return boolFalse.toString()
        val intZero = bundle.getInt(key, 0)
        val intOne = bundle.getInt(key, 1)
        if (intZero == intOne) return intZero.toString()
        val longZero = bundle.getLong(key, 0L)
        val longOne = bundle.getLong(key, 1L)
        if (longZero == longOne) return longZero.toString()
        val doubleZero = bundle.getDouble(key, 0.0)
        val doubleOne = bundle.getDouble(key, 1.0)
        if (doubleZero == doubleOne) return doubleZero.toString()
        val strArray = bundle.getStringArray(key)
        if (strArray != null) return strArray.joinToString(",")
        return null
    }

    companion object {
        const val AUTHORITY = "com.hyper.enhanced.debug"
    }
}

private fun DebugCommandResponse.toBundle(): Bundle = Bundle().apply {
    putBoolean("ok", ok)
    putInt("code", code)
    putString("format", format)
    putString("payload", payload)
    putLong("ts", ts)
    if (!ok) {
        putString("error", payload)
    }
}
