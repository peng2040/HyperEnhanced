package com.hyper.enhanced.ui.shell.shell

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.hyper.enhanced.data.api.LocalAppIconProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Injected app-icon loader decoupling `:ui:shell` from `PackageManager`.
 * Defaults to null (`:app-ui` renders clean vector fallback icons).
 */
val LocalShellAppIconProvider = staticCompositionLocalOf<LocalAppIconProvider?> { null }

private const val IMAGE_BITMAP_CACHE_MAX = 256

private object ShellImageBitmapCache {
    @Volatile
    private var cachedProviderIdentity: Int = 0
    private val cache = LruCache<String, ImageBitmap>(IMAGE_BITMAP_CACHE_MAX)

    fun syncProvider(provider: LocalAppIconProvider) {
        val id = System.identityHashCode(provider)
        if (id != cachedProviderIdentity) {
            synchronized(this) {
                if (id != cachedProviderIdentity) {
                    cache.evictAll()
                    cachedProviderIdentity = id
                }
            }
        }
    }

    fun get(provider: LocalAppIconProvider, packageName: String): ImageBitmap? {
        syncProvider(provider)
        return cache.get(packageName)
    }

    fun put(provider: LocalAppIconProvider, packageName: String, bitmap: ImageBitmap) {
        syncProvider(provider)
        cache.put(packageName, bitmap)
    }
}

private fun Any?.toImageBitmapOrNull(): ImageBitmap? = when (this) {
    is ImageBitmap -> this
    is Bitmap -> this.asImageBitmap()
    else -> null
}

@Composable
internal fun rememberShellAppIconBitmap(packageName: String): ImageBitmap? {
    val provider = LocalShellAppIconProvider.current ?: return null
    val preloaded = remember(provider, packageName) {
        ShellImageBitmapCache.get(provider, packageName)
            ?: provider.peekCachedAppIconBitmap(packageName).toImageBitmapOrNull()?.also {
                ShellImageBitmapCache.put(provider, packageName, it)
            }
    }
    if (preloaded != null) return preloaded
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = provider, key2 = packageName) {
        value = withContext(Dispatchers.IO) {
            provider.loadAppIconBitmap(packageName).toImageBitmapOrNull()?.also {
                ShellImageBitmapCache.put(provider, packageName, it)
            }
        }
    }
    return bitmap
}
