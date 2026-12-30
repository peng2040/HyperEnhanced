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
    data class AsyncCallbackTarget(
        val method: Method,
        val callbackParamIndex: Int,
        val callbackInterface: Class<*>,
        val targetName: String
    )

    data class ResolvedTargets(
        val mossResponseMethods: List<Method> = emptyList(),
        val mossBlockingMethods: List<Method> = emptyList(),
        val mossAsyncTargets: List<AsyncCallbackTarget> = emptyList(),
        val httpResponseMethods: List<Method> = emptyList(),
        val httpResponseArgMethods: List<Pair<Method, Int>> = emptyList(),
        val splashMethods: List<Method> = emptyList(),
        val splashOrderMethods: List<Method> = emptyList(),
        val missingSurfaces: List<String> = emptyList()
    ) {
        val hasMossPipeline: Boolean
            get() = mossResponseMethods.isNotEmpty() ||
                mossBlockingMethods.isNotEmpty() ||
                mossAsyncTargets.isNotEmpty()

        val hasHttpPipeline: Boolean
            get() = httpResponseMethods.isNotEmpty() || httpResponseArgMethods.isNotEmpty()

        val hasSplashPipeline: Boolean
            get() = splashMethods.isNotEmpty() || splashOrderMethods.isNotEmpty()

        val totalMethodCount: Int
            get() = mossResponseMethods.size +
                mossBlockingMethods.size +
                mossAsyncTargets.size +
                httpResponseMethods.size +
                httpResponseArgMethods.size +
                splashMethods.size +
                splashOrderMethods.size
    }

    fun resolve(
        config: BilibiliConfig,
        token: DexKitCancellationToken? = null
    ): ResolvedTargets {
        val mossMethods = LinkedHashSet<Method>()
        val mossBlockingMethods = LinkedHashSet<Method>()
        val mossAsyncTargets = LinkedHashMap<String, AsyncCallbackTarget>()
        val httpMethods = LinkedHashSet<Method>()
        val httpArgMethods = LinkedHashMap<String, Pair<Method, Int>>()
        val splashMethods = LinkedHashSet<Method>()
        val splashOrderMethods = LinkedHashSet<Method>()
        val missing = ArrayList<String>()

        if (token?.isCancelled == true) {
            return ResolvedTargets(missingSurfaces = listOf("cancelled"))
        }

        // 1. Direct stable reflection lookup (fast path, zero DexKit)
        if (config.needsMossGrpcPipeline) {
            resolveDirectMossMethods(mossMethods, mossBlockingMethods, mossAsyncTargets)
            resolveKntrMossTargets(mossAsyncTargets)
        }
        if (config.effectiveRemoveFeedAds || config.effectiveRemoveDynamicSearchAds || config.effectiveRemoveSplashAds) {
            resolveDirectHttpMethods(httpMethods, httpArgMethods)
        }
        if (config.effectiveRemoveSplashAds) {
            resolveDirectSplashMethods(splashMethods, splashOrderMethods)
        }

        val hasMoss = mossMethods.isNotEmpty() || mossBlockingMethods.isNotEmpty() || mossAsyncTargets.isNotEmpty()
        val hasHttp = httpMethods.isNotEmpty() || httpArgMethods.isNotEmpty()
        val hasSplash = splashMethods.isNotEmpty() || splashOrderMethods.isNotEmpty()

        val needDexKitMoss = config.needsMossGrpcPipeline && !hasMoss
        val needDexKitHttp = (config.effectiveRemoveFeedAds || config.effectiveRemoveDynamicSearchAds) && !hasHttp
        val needDexKitSplash = config.effectiveRemoveSplashAds && !hasSplash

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

        val finalHasMoss = mossMethods.isNotEmpty() || mossBlockingMethods.isNotEmpty() || mossAsyncTargets.isNotEmpty()
        val finalHasHttp = httpMethods.isNotEmpty() || httpArgMethods.isNotEmpty()
        val finalHasSplash = splashMethods.isNotEmpty() || splashOrderMethods.isNotEmpty()

        if (config.effectiveRemoveSplashAds && !finalHasSplash && !finalHasHttp && !finalHasMoss) {
            missing.add("splash")
        }
        if (config.effectiveRemoveFeedAds && !finalHasHttp) {
            missing.add("feed")
        }
        if (config.effectiveRemoveDynamicSearchAds && !finalHasMoss && !finalHasHttp) {
            missing.add("dynamic_search")
        }
        if (config.effectiveRemovePlayerDetailAds && !finalHasMoss) {
            missing.add("player_detail")
        }

        return ResolvedTargets(
            mossResponseMethods = mossMethods.toList(),
            mossBlockingMethods = mossBlockingMethods.toList(),
            mossAsyncTargets = mossAsyncTargets.values.toList(),
            httpResponseMethods = httpMethods.toList(),
            httpResponseArgMethods = httpArgMethods.values.toList(),
            splashMethods = splashMethods.toList(),
            splashOrderMethods = splashOrderMethods.toList(),
            missingSurfaces = missing
        )
    }

    private fun resolveDirectMossMethods(
        responseOut: MutableSet<Method>,
        blockingOut: MutableSet<Method>,
        asyncOut: MutableMap<String, AsyncCallbackTarget>
    ) {
        // Legacy wrapper fallback (7.x / 8.x)
        val legacyCandidates = listOf(
            "com.bilibili.lib.moss.internal.MossResponseHandlerWrapper",
            "com.bilibili.lib.moss.api.MossResponseHandler"
        )
        for (className in legacyCandidates) {
            val clazz = loadClassOrNull(className) ?: continue
            if (clazz.isInterface) continue
            findSingleObjectOnNext(clazz)?.let(responseOut::add)
        }

        // Bilibili 9.x stable classic Moss service entries
        val serviceCandidates = listOf(
            "com.bilibili.lib.moss.api.MossServiceImp",
            "com.bilibili.lib.moss.api.KMossServiceImp"
        )
        for (className in serviceCandidates) {
            val clazz = loadClassOrNull(className) ?: continue
            for (method in clazz.declaredMethods) {
                if (Modifier.isAbstract(method.modifiers) ||
                    Modifier.isNative(method.modifiers) ||
                    Modifier.isStatic(method.modifiers) ||
                    method.isBridge ||
                    method.isSynthetic
                ) continue
                when (method.name) {
                    "blockingUnaryCall" -> {
                        if (method.returnType != Void.TYPE) {
                            method.isAccessible = true
                            blockingOut.add(method)
                        }
                    }
                    "asyncUnaryCall" -> {
                        val cbIdx = method.parameterTypes.indexOfFirst { p ->
                            p.isInterface && declaresOnNextObject(p)
                        }
                        if (cbIdx >= 0) {
                            method.isAccessible = true
                            val key = encodeMethodRef(method)
                            asyncOut[key] = AsyncCallbackTarget(
                                method = method,
                                callbackParamIndex = cbIdx,
                                callbackInterface = method.parameterTypes[cbIdx],
                                targetName = "${clazz.simpleName}.${method.name}"
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * Locates Kotlin `kntr.base.moss` service methods purely by structure (zero obfuscated names).
     */
    private fun resolveKntrMossTargets(asyncOut: MutableMap<String, AsyncCallbackTarget>) {
        val mossStubCandidates = listOf(
            "com.bapis.bilibili.app.viewunite.v1.KViewMoss",
            "com.bapis.bilibili.main.community.reply.v1.KReplyMoss",
            "com.bapis.bilibili.app.interfaces.v1.KSearchMoss"
        )
        val serviceClasses = LinkedHashSet<Class<*>>()
        for (stubName in mossStubCandidates) {
            val stubClass = loadClassOrNull(stubName) ?: continue
            for (field in stubClass.declaredFields) {
                if (field.type.isPrimitive) continue
                if (field.name == "service" || field.type.name.startsWith("kntr.base.moss.")) {
                    serviceClasses.add(field.type)
                }
            }
        }

        for (serviceClass in serviceClasses) {
            for (method in serviceClass.declaredMethods) {
                if (Modifier.isAbstract(method.modifiers) ||
                    Modifier.isNative(method.modifiers) ||
                    Modifier.isStatic(method.modifiers) ||
                    method.isBridge ||
                    method.isSynthetic
                ) continue
                val cbIdx = method.parameterTypes.indexOfFirst { isKntrMossCallbackInterface(it) }
                if (cbIdx >= 0) {
                    method.isAccessible = true
                    val key = encodeMethodRef(method)
                    asyncOut[key] = AsyncCallbackTarget(
                        method = method,
                        callbackParamIndex = cbIdx,
                        callbackInterface = method.parameterTypes[cbIdx],
                        targetName = "kntr.${serviceClass.simpleName}.${method.name}"
                    )
                }
            }
        }
    }

    private fun resolveDirectHttpMethods(
        returnOut: MutableSet<Method>,
        argOut: MutableMap<String, Pair<Method, Int>>
    ) {
        val biliCallClass = loadClassOrNull("com.bilibili.okretro.call.BiliCall")
        if (biliCallClass != null) {
            for (method in biliCallClass.declaredMethods) {
                if (Modifier.isAbstract(method.modifiers) ||
                    Modifier.isNative(method.modifiers) ||
                    method.isBridge ||
                    method.isSynthetic
                ) continue
                // execute() -> retrofit2.Response
                if (method.name == "execute" && method.parameterCount == 0 && method.returnType != Void.TYPE) {
                    method.isAccessible = true
                    returnOut.add(method)
                }
                // Structural match for response converter: (okhttp3.Response) -> retrofit2.Response
                if (method.parameterCount == 1 &&
                    method.parameterTypes[0].name == "okhttp3.Response" &&
                    method.returnType.name == "retrofit2.Response"
                ) {
                    method.isAccessible = true
                    returnOut.add(method)
                }
            }
        }

        // Fallback: PegasusFeedApi.getFeed
        loadClassOrNull("com.bilibili.pegasus.api.PegasusFeedApi")?.declaredMethods?.firstOrNull { m ->
            m.name == "getFeed" &&
                !Modifier.isAbstract(m.modifiers) &&
                !Modifier.isNative(m.modifiers) &&
                m.returnType != Void.TYPE
        }?.let { m ->
            m.isAccessible = true
            returnOut.add(m)
        }

        // BiliApiCallback.onResponse(Call, Response) & BiliApiDataCallback.onSuccess(GeneralResponse)
        loadClassOrNull("com.bilibili.okretro.BiliApiCallback")?.declaredMethods?.firstOrNull { m ->
            m.name == "onResponse" &&
                !Modifier.isAbstract(m.modifiers) &&
                !Modifier.isNative(m.modifiers) &&
                m.parameterCount == 2 &&
                m.parameterTypes[1].name == "retrofit2.Response"
        }?.let { m ->
            m.isAccessible = true
            argOut[encodeMethodRef(m)] = m to 1
        }
        loadClassOrNull("com.bilibili.okretro.BiliApiDataCallback")?.declaredMethods?.firstOrNull { m ->
            m.name == "onSuccess" &&
                !Modifier.isAbstract(m.modifiers) &&
                !Modifier.isNative(m.modifiers) &&
                m.parameterCount == 1 &&
                m.parameterTypes[0].name == "com.bilibili.okretro.GeneralResponse"
        }?.let { m ->
            m.isAccessible = true
            argOut[encodeMethodRef(m)] = m to 0
        }
    }

    private fun resolveDirectSplashMethods(
        responseOut: MutableSet<Method>,
        orderOut: MutableSet<Method>
    ) {
        // 9.17.0 local cache & cold/warm start SplashOrder entry
        val splashManager = loadClassOrNull("tv.danmaku.bili.splash.ad.core.SplashManager")
        val splashOrderClass = loadClassOrNull("tv.danmaku.bili.splash.ad.model.SplashOrder")
        if (splashManager != null && splashOrderClass != null) {
            for (method in splashManager.declaredMethods) {
                if (!Modifier.isAbstract(method.modifiers) &&
                    !Modifier.isNative(method.modifiers) &&
                    !method.isBridge &&
                    !method.isSynthetic &&
                    method.returnType == splashOrderClass
                ) {
                    method.isAccessible = true
                    orderOut.add(method)
                }
            }
        }

        val splashClasses = listOf(
            "tv.danmaku.bili.splash.ad.model.SplashListResponse",
            "tv.danmaku.bili.splash.ad.model.SplashShowResponse",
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
                        method.name.contains("Strategy", ignoreCase = true) ||
                        method.name == "getList")
                ) {
                    method.isAccessible = true
                    responseOut.add(method)
                }
            }
        }
    }

    internal fun declaresOnNextObject(iface: Class<*>): Boolean =
        runCatching {
            iface.methods.any { m ->
                m.name == "onNext" && m.parameterCount == 1 && !m.parameterTypes[0].isPrimitive
            }
        }.getOrDefault(false)

    internal fun isKntrMossCallbackInterface(type: Class<*>): Boolean {
        if (!type.isInterface) return false
        return runCatching {
            val methods = type.methods
            val hasOnNext = methods.any { m ->
                m.name == "onNext" && m.parameterCount == 1 && !m.parameterTypes[0].isPrimitive
            }
            val hasOnError = methods.any { m ->
                m.name == "onError" && m.parameterCount == 1 &&
                    (m.parameterTypes[0].name.contains("KMossException") ||
                        Throwable::class.java.isAssignableFrom(m.parameterTypes[0]))
            }
            hasOnNext && hasOnError
        }.getOrDefault(false)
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
        for (returnTypeName in listOf(
            "com.bilibili.pegasus.api.modelv2.PegasusFeedResponse",
            "com.bilibili.pegasus.api.model.PegasusFeedResponse"
        )) {
            if (results.size >= MAX_HTTP_HANDLERS) break
            val methods = runCatching {
                bridge.findMethod {
                    searchPackages("com.bilibili.pegasus")
                    matcher {
                        returnType(returnTypeName)
                    }
                }
            }.getOrNull() ?: continue

            for (data in methods) {
                if (results.size >= MAX_HTTP_HANDLERS) break
                val method = runCatching { data.getMethodInstance(classLoader) }.getOrNull() ?: continue
                if (!Modifier.isAbstract(method.modifiers) && !Modifier.isNative(method.modifiers)) {
                    method.isAccessible = true
                    results.add(method)
                }
            }
        }
        return results
    }

    private fun scanSplashHandlers(bridge: DexKitBridge): List<Method> {
        val results = ArrayList<Method>()
        val methods = runCatching {
            bridge.findMethod {
                searchPackages("tv.danmaku.bili.splash", "tv.danmaku.bili.ui.splash")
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
        const val CACHE_KEY_MOSS = "moss_on_next_v2"
        const val CACHE_KEY_HTTP = "http_feed_v2"
        const val CACHE_KEY_SPLASH = "splash_data_v2"
        const val MAX_MOSS_HANDLERS = 6
        const val MAX_HTTP_HANDLERS = 4
        const val MAX_SPLASH_HANDLERS = 4

        @Volatile
        var dexKitLoaded = false
    }
}
