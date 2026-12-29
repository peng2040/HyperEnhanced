package com.hyper.enhanced.bilibili

import com.hyper.enhanced.hookkit.DexKitCancellationToken
import com.hyper.enhanced.hookkit.DexKitPersistentCache
import com.hyper.enhanced.logging.HyperLog
import org.luckypray.dexkit.DexKitBridge
import java.io.File
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * Bounded, version-bucketed target resolver for Bilibili (`tv.danmaku.bili`).
 *
 * Resolution order:
 * 1. Direct stable reflection lookup on well-known protocol entry points (zero DexKit cost).
 * 2. Version-bucketed [DexKitPersistentCache] lookup + live Method verification.
 * 3. Bounded DexKit scan on background worker thread ONLY for missing enabled surfaces,
 *    cooperatively cancellable via [DexKitCancellationToken] with immediate `DexKitBridge.close()`.
 *
 * Fail-Open: unresolved or ambiguous methods are skipped cleanly and recorded in
 * [ResolvedTargets.missingSurfaces] so callers can report honest `PARTIAL` / `FAILED`.
 */
class BilibiliTargetResolver(
    private val classLoader: ClassLoader,
    private val cacheDir: File?,
    private val versionBucket: String
) {
    data class ResolvedTargets(
        val mossResponseMethods: List<Method> = emptyList(),
        val httpResponseMethods: List<Method> = emptyList(),
        val splashMethods: List<Method> = emptyList(),
        val missingSurfaces: List<String> = emptyList()
    ) {
        val totalMethodCount: Int
            get() = mossResponseMethods.size + httpResponseMethods.size + splashMethods.size
    }

    fun resolve(
        config: BilibiliConfig,
        token: DexKitCancellationToken? = null
    ): ResolvedTargets {
        val mossMethods = LinkedHashSet<Method>()
        val httpMethods = LinkedHashSet<Method>()
        val splashMethods = LinkedHashSet<Method>()
        val missing = ArrayList<String>()

        if (token?.isCancelled == true) {
            return ResolvedTargets(missingSurfaces = listOf("cancelled"))
        }

        // 1. Direct stable reflection lookup (fast path, zero DexKit)
        if (config.needsMossGrpcPipeline) {
            resolveDirectMossMethods(mossMethods)
        }
        if (config.effectiveRemoveFeedAds || config.effectiveRemoveDynamicSearchAds) {
            resolveDirectHttpMethods(httpMethods)
        }
        if (config.effectiveRemoveSplashAds) {
            resolveDirectSplashMethods(splashMethods)
        }

        val needDexKitMoss = config.needsMossGrpcPipeline && mossMethods.isEmpty()
        val needDexKitHttp = (config.effectiveRemoveFeedAds || config.effectiveRemoveDynamicSearchAds) &&
            httpMethods.isEmpty()
        val needDexKitSplash = config.effectiveRemoveSplashAds && splashMethods.isEmpty()

        // 2. Version-bucketed persistent cache + bounded DexKit fallback (background thread only)
        if ((needDexKitMoss || needDexKitHttp || needDexKitSplash) && token?.isCancelled != true) {
            resolveFromCacheOrDexKit(
                needMoss = needDexKitMoss,
                needHttp = needDexKitHttp,
                needSplash = needDexKitSplash,
                token = token,
                mossOut = mossMethods,
                httpOut = httpMethods,
                splashOut = splashMethods
            )
        }

        if (config.effectiveRemoveSplashAds && splashMethods.isEmpty() && mossMethods.isEmpty()) {
            missing.add("splash")
        }
        if (config.effectiveRemoveFeedAds && httpMethods.isEmpty()) {
            missing.add("feed")
        }
        if (config.effectiveRemoveDynamicSearchAds && mossMethods.isEmpty() && httpMethods.isEmpty()) {
            missing.add("dynamic_search")
        }
        if (config.effectiveRemovePlayerDetailAds && mossMethods.isEmpty()) {
            missing.add("player_detail")
        }

        return ResolvedTargets(
            mossResponseMethods = mossMethods.toList(),
            httpResponseMethods = httpMethods.toList(),
            splashMethods = splashMethods.toList(),
            missingSurfaces = missing
        )
    }

    private fun resolveDirectMossMethods(out: MutableSet<Method>) {
        val candidates = listOf(
            "com.bilibili.lib.moss.internal.MossResponseHandlerWrapper",
            "com.bilibili.lib.moss.api.MossResponseHandler"
        )
        for (className in candidates) {
            val clazz = loadClassOrNull(className) ?: continue
            if (clazz.isInterface) continue
            findSingleObjectOnNext(clazz)?.let(out::add)
        }
    }

    private fun resolveDirectHttpMethods(out: MutableSet<Method>) {
        val candidates = listOf(
            "com.bilibili.okretro.call.BiliCall" to "execute",
            "com.bilibili.pegasus.api.PegasusFeedApi" to "getFeed"
        )
        for ((className, methodName) in candidates) {
            val clazz = loadClassOrNull(className) ?: continue
            clazz.declaredMethods.firstOrNull { m ->
                m.name == methodName &&
                    !Modifier.isAbstract(m.modifiers) &&
                    !Modifier.isNative(m.modifiers) &&
                    m.returnType != Void.TYPE
            }?.let { m ->
                m.isAccessible = true
                out.add(m)
            }
        }
    }

    private fun resolveDirectSplashMethods(out: MutableSet<Method>) {
        val splashClasses = listOf(
            "tv.danmaku.bili.ui.splash.ad.model.SplashData",
            "tv.danmaku.bili.ui.splash.ad.model.SplashShowData"
        )
        for (className in splashClasses) {
            val clazz = loadClassOrNull(className) ?: continue
            for (method in clazz.declaredMethods) {
                if (!Modifier.isAbstract(method.modifiers) &&
                    !Modifier.isNative(method.modifiers) &&
                    !Modifier.isStatic(method.modifiers) &&
                    method.parameterCount == 0 &&
                    List::class.java.isAssignableFrom(method.returnType) &&
                    (method.name.contains("Splash", ignoreCase = true) ||
                        method.name.contains("Show", ignoreCase = true) ||
                        method.name == "getList")
                ) {
                    method.isAccessible = true
                    out.add(method)
                }
            }
        }
    }

    private fun resolveFromCacheOrDexKit(
        needMoss: Boolean,
        needHttp: Boolean,
        needSplash: Boolean,
        token: DexKitCancellationToken?,
        mossOut: MutableSet<Method>,
        httpOut: MutableSet<Method>,
        splashOut: MutableSet<Method>
    ) {
        val cache = cacheDir?.let {
            runCatching {
                DexKitPersistentCache.openForPackage(
                    cacheDir = it,
                    packageName = BilibiliConstants.PKG_BILIBILI,
                    version = versionBucket,
                    namespace = BilibiliConstants.DEXKIT_CACHE_NAMESPACE
                )
            }.getOrNull()
        }
        token?.onCancel { runCatching { cache?.close() } }

        try {
            var remainingMoss = needMoss
            var remainingHttp = needHttp
            var remainingSplash = needSplash

            // Step A: verify cached targets
            if (cache != null) {
                if (remainingMoss) {
                    val cached = loadMethodsFromCache(cache, CACHE_KEY_MOSS)
                    if (cached.isNotEmpty()) {
                        mossOut.addAll(cached)
                        remainingMoss = false
                    }
                }
                if (remainingHttp) {
                    val cached = loadMethodsFromCache(cache, CACHE_KEY_HTTP)
                    if (cached.isNotEmpty()) {
                        httpOut.addAll(cached)
                        remainingHttp = false
                    }
                }
                if (remainingSplash) {
                    val cached = loadMethodsFromCache(cache, CACHE_KEY_SPLASH)
                    if (cached.isNotEmpty()) {
                        splashOut.addAll(cached)
                        remainingSplash = false
                    }
                }
            }

            if (!remainingMoss && !remainingHttp && !remainingSplash) {
                HyperLog.i(TAG, "Bilibili target cache hit; skipped DexKit scan")
                return
            }

            if (token?.isCancelled == true) return

            // Step B: lazy load DexKit native library & run tightly scoped queries
            if (!ensureDexKitLoaded()) {
                HyperLog.w(TAG, "DexKit unavailable; remaining surfaces will fail-open")
                return
            }

            val bridge = runCatching {
                DexKitBridge.create(classLoader, true)?.apply { setThreadNum(2) }
            }.getOrNull() ?: return
            token?.onCancel { runCatching { bridge.close() } }

            try {
                if (!bridge.isValid || token?.isCancelled == true) return

                if (remainingMoss && token?.isCancelled != true) {
                    val found = scanMossHandlers(bridge)
                    if (found.isNotEmpty()) {
                        mossOut.addAll(found)
                        cache?.putStringList(CACHE_KEY_MOSS, found.map(::encodeMethodRef))
                    }
                }
                if (remainingHttp && token?.isCancelled != true) {
                    val found = scanPegasusFeedHandlers(bridge)
                    if (found.isNotEmpty()) {
                        httpOut.addAll(found)
                        cache?.putStringList(CACHE_KEY_HTTP, found.map(::encodeMethodRef))
                    }
                }
                if (remainingSplash && token?.isCancelled != true) {
                    val found = scanSplashHandlers(bridge)
                    if (found.isNotEmpty()) {
                        splashOut.addAll(found)
                        cache?.putStringList(CACHE_KEY_SPLASH, found.map(::encodeMethodRef))
                    }
                }
            } finally {
                runCatching { bridge.close() }
            }
        } catch (tr: Throwable) {
            HyperLog.w(TAG, "Bilibili DexKit resolution failed safely: ${tr.message}", tr)
        } finally {
            runCatching { cache?.close() }
        }
    }

    private fun scanMossHandlers(bridge: DexKitBridge): List<Method> {
        val results = ArrayList<Method>()
        val classes = runCatching {
            bridge.findClass {
                searchPackages("com.bilibili.lib.moss")
                matcher {
                    interfaces {
                        add("com.bilibili.lib.moss.api.MossResponseHandler")
                    }
                }
            }
        }.getOrNull() ?: return results

        for (data in classes) {
            if (results.size >= MAX_MOSS_HANDLERS) break
            val clazz = runCatching { data.getInstance(classLoader) }.getOrNull() ?: continue
            if (clazz.isInterface || Modifier.isAbstract(clazz.modifiers)) continue
            findSingleObjectOnNext(clazz)?.let(results::add)
        }
        return results
    }

    private fun scanPegasusFeedHandlers(bridge: DexKitBridge): List<Method> {
        val results = ArrayList<Method>()
        val methods = runCatching {
            bridge.findMethod {
                searchPackages("com.bilibili.pegasus")
                matcher {
                    returnType("com.bilibili.pegasus.api.model.PegasusFeedResponse")
                }
            }
        }.getOrNull() ?: return results

        for (data in methods) {
            if (results.size >= MAX_HTTP_HANDLERS) break
            val method = runCatching { data.getMethodInstance(classLoader) }.getOrNull() ?: continue
            if (!Modifier.isAbstract(method.modifiers) && !Modifier.isNative(method.modifiers)) {
                method.isAccessible = true
                results.add(method)
            }
        }
        return results
    }

    private fun scanSplashHandlers(bridge: DexKitBridge): List<Method> {
        val results = ArrayList<Method>()
        val methods = runCatching {
            bridge.findMethod {
                searchPackages("tv.danmaku.bili.ui.splash")
                matcher {
                    usingStrings("splash_list")
                }
            }
        }.getOrNull() ?: return results

        for (data in methods) {
            if (results.size >= MAX_SPLASH_HANDLERS) break
            val method = runCatching { data.getMethodInstance(classLoader) }.getOrNull() ?: continue
            if (!Modifier.isAbstract(method.modifiers) &&
                !Modifier.isNative(method.modifiers) &&
                method.returnType != Void.TYPE
            ) {
                method.isAccessible = true
                results.add(method)
            }
        }
        return results
    }

    private fun findSingleObjectOnNext(clazz: Class<*>): Method? {
        return runCatching {
            clazz.declaredMethods.firstOrNull { m ->
                m.name == "onNext" &&
                    !Modifier.isAbstract(m.modifiers) &&
                    !Modifier.isNative(m.modifiers) &&
                    !m.isBridge &&
                    !m.isSynthetic &&
                    m.parameterCount == 1 &&
                    !m.parameterTypes[0].isPrimitive
            }?.apply { isAccessible = true }
        }.getOrNull()
    }

    private fun loadMethodsFromCache(cache: DexKitPersistentCache, key: String): List<Method> {
        val encoded = cache.getStringList(key, null) ?: return emptyList()
        val resolved = ArrayList<Method>(encoded.size)
        for (entry in encoded) {
            val method = decodeMethodRef(entry)
            if (method == null) {
                cache.remove(key)
                return emptyList()
            }
            resolved.add(method)
        }
        return resolved
    }

    internal fun encodeMethodRef(method: Method): String {
        val params = method.parameterTypes.joinToString(",") { it.name }
        return "${method.declaringClass.name}#${method.name}($params)"
    }

    internal fun decodeMethodRef(encoded: String): Method? {
        val hashIdx = encoded.indexOf('#')
        val openIdx = encoded.indexOf('(', hashIdx + 1)
        val closeIdx = encoded.lastIndexOf(')')
        if (hashIdx <= 0 || openIdx <= hashIdx || closeIdx <= openIdx) return null
        val className = encoded.substring(0, hashIdx)
        val methodName = encoded.substring(hashIdx + 1, openIdx)
        val paramsRaw = encoded.substring(openIdx + 1, closeIdx)
        val owner = loadClassOrNull(className) ?: return null
        val paramTypes = if (paramsRaw.isEmpty()) {
            emptyArray()
        } else {
            paramsRaw.split(',').map { typeName ->
                resolveType(typeName) ?: return null
            }.toTypedArray()
        }
        return runCatching {
            owner.getDeclaredMethod(methodName, *paramTypes).apply { isAccessible = true }
        }.getOrNull()
    }

    private fun resolveType(name: String): Class<*>? = when (name) {
        "boolean" -> Boolean::class.javaPrimitiveType
        "byte" -> Byte::class.javaPrimitiveType
        "char" -> Char::class.javaPrimitiveType
        "short" -> Short::class.javaPrimitiveType
        "int" -> Int::class.javaPrimitiveType
        "long" -> Long::class.javaPrimitiveType
        "float" -> Float::class.javaPrimitiveType
        "double" -> Double::class.javaPrimitiveType
        else -> loadClassOrNull(name)
    }

    private fun loadClassOrNull(name: String): Class<*>? =
        runCatching { Class.forName(name, false, classLoader) }.getOrNull()

    private fun ensureDexKitLoaded(): Boolean {
        if (dexKitLoaded) return true
        return synchronized(BilibiliTargetResolver::class.java) {
            if (dexKitLoaded) return true
            runCatching {
                System.loadLibrary("dexkit")
                dexKitLoaded = true
                true
            }.getOrDefault(false)
        }
    }

    private companion object {
        const val TAG = "BilibiliTargetResolver"
        const val CACHE_KEY_MOSS = "moss_on_next_v1"
        const val CACHE_KEY_HTTP = "http_feed_v1"
        const val CACHE_KEY_SPLASH = "splash_data_v1"
        const val MAX_MOSS_HANDLERS = 6
        const val MAX_HTTP_HANDLERS = 4
        const val MAX_SPLASH_HANDLERS = 4

        @Volatile
        var dexKitLoaded = false
    }
}
