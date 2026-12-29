package com.hyper.enhanced.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.util.LruCache
import com.hyper.enhanced.data.api.LocalAppIconProvider

/**
 * Caches launcher icons loaded from PackageManager behind the pure :data:api
 * [LocalAppIconProvider] interface.
 */
class AndroidAppIconCache(
    private val context: Context,
    maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val iconSizePx: Int = DEFAULT_ICON_SIZE_PX
) : LocalAppIconProvider {

    private val cache = LruCache<String, Bitmap>(maxEntries.coerceAtLeast(8))

    override fun loadAppIconBitmap(packageName: String): Any? {
        if (packageName.isBlank()) return null
        cache.get(packageName)?.let { return it }
        val drawable = runCatching {
            context.packageManager.getApplicationIcon(packageName)
        }.getOrNull() ?: return null
        val bitmap = drawableToBitmap(drawable, iconSizePx)
        cache.put(packageName, bitmap)
        return bitmap
    }

    override fun clearCache() {
        cache.evictAll()
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        val width = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth.coerceAtMost(sizePx) else sizePx
        val height = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight.coerceAtMost(sizePx) else sizePx
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 64
        const val DEFAULT_ICON_SIZE_PX = 144
    }
}
