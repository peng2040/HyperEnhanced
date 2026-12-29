package com.hyper.enhanced.ui.shell.shell

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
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

@Composable
internal fun rememberShellAppIconBitmap(packageName: String): ImageBitmap? {
    val provider = LocalShellAppIconProvider.current ?: return null
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = provider, key2 = packageName) {
        value = withContext(Dispatchers.IO) {
            when (val raw = provider.loadAppIconBitmap(packageName)) {
                is ImageBitmap -> raw
                is Bitmap -> raw.asImageBitmap()
                else -> null
            }
        }
    }
    return bitmap
}
