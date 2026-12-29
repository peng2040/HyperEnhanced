package com.hyper.enhanced.xiaoai.hook

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.media.session.MediaSessionManager
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import org.json.JSONObject
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.query.FindClass
import org.luckypray.dexkit.query.matchers.ClassMatcher
import org.luckypray.dexkit.query.matchers.MethodMatcher
import org.luckypray.dexkit.query.matchers.MethodsMatcher
import java.io.File
import java.lang.reflect.Method
import java.util.ArrayList
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

internal data class HookInstallSummary(
    val attempted: Int,
    val succeeded: Int,
    val errors: List<String>
)

internal class XiaoAiMusicSourceHookCoordinator(
    private val module: XposedModule,
    private val loadConfig: () -> JSONObject,
    private val isEffectiveEnabled: (JSONObject, String, String) -> Boolean,
    private val logInfo: (String) -> Unit,
    private val logError: (String, Throwable?) -> Unit
) {

    private data class CachedSearchContext(
        val request: MusicPlayRequest,
        val explicitCpSpecified: Boolean,
        val timestampMs: Long
    )

    private data class ResolvedMusicClasses(
        val helperClass: Class<*>? = null,
        val searchCompanionClass: Class<*>? = null,
        val autoPlayOpClass: Class<*>? = null,
        val playbackOpClass: Class<*>? = null,
        val setAudioSourceOpClass: Class<*>? = null,
        val songListOpClass: Class<*>? = null,
        val musicUtilClass: Class<*>? = null
    )

    private data class SupportCacheEntry(
        val supported: Boolean,
        val configSignature: Int,
        val timestampMs: Long
    )

    private val protectingDefaultReset = ThreadLocal.withInitial { false }
    private val interceptedAutoPlayOps =
        Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap<Any, Boolean>()))
    private val interceptedAuxPlayOps =
        Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap<Any, Boolean>()))
    private val supportAppCache = ConcurrentHashMap<String, SupportCacheEntry>()
    private val router = XiaoAiUniversalMusicRouter(logInfo = logInfo, logError = logError)

    @Volatile
    private var supportedMusicAppClass: Class<*>? = null

    @Volatile
    private var lastSearchContext: CachedSearchContext? = null

    fun install(
        param: XposedModuleInterface.PackageReadyParam,
        config: JSONObject
    ): HookInstallSummary {
        val hideAds = isEffectiveEnabled(config, KEY_MASTER, KEY_HIDE_ADS)
        val customSources = isEffectiveEnabled(config, KEY_MASTER, KEY_CUSTOM_SOURCES)
        if (!hideAds && !customSources) {
            return HookInstallSummary(attempted = 0, succeeded = 0, errors = emptyList())
        }

        val classLoader = param.classLoader
        router.attachHostClassLoader(classLoader)
        var attempted = 0
        var succeeded = 0
        val errors = ArrayList<String>()

        if (hideAds) {
            attempted++
            val ok = runCatching {
                val fragClass = classLoader.loadClass(MUSIC_SETTING_FRAGMENT_CLASS)
                val method = fragClass.getDeclaredMethod("getUnqualifiedAppList")
                module.hook(method).intercept { chain ->
                    if (!isEffectiveEnabled(loadConfig(), KEY_MASTER, KEY_HIDE_ADS)) {
                        return@intercept chain.proceed()
                    }
                    ArrayList<Any>()
                }
                logInfo("Hooked MusicSettingActivity\$a.getUnqualifiedAppList")
            }.onFailure { t ->
                val msg = "隐藏推广失败：${t.message ?: t.javaClass.simpleName}"
                errors.add(msg)
                logError(msg, t)
            }.isSuccess
            if (ok) succeeded++
        }

        if (customSources) {
            // 1. Extend MusicSettingActivity qualified list with local custom music apps
            attempted++
            val qualifiedOk = runCatching {
                val fragClass = classLoader.loadClass(MUSIC_SETTING_FRAGMENT_CLASS)
                val method = fragClass.getDeclaredMethod("getQualifiedAppList")
                module.hook(method).intercept { chain ->
                    val original = chain.proceed()
                    val liveCfg = loadConfig()
                    if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                        return@intercept original
                    }
                    @Suppress("UNCHECKED_CAST")
                    val list = (original as? MutableList<Any>) ?: return@intercept original
                    val ctx = resolveContextFromFragment(chain.thisObject) ?: resolveApplicationContext()
                        ?: return@intercept original
                    val appClass = ensureSupportedMusicAppClass(classLoader) ?: return@intercept original
                    val includePkgs = readPackageSet(liveCfg, KEY_INCLUDE_PACKAGES)
                    val excludePkgs = readPackageSet(liveCfg, KEY_EXCLUDE_PACKAGES)
                    val existingPkgs = extractExistingPackageNames(list, appClass)
                    val candidates = XiaoAiMusicSourceScanner.scanEffectiveCustomMusicApps(
                        context = ctx,
                        includePackages = includePkgs,
                        excludePackages = excludePkgs
                    )
                    for (candidate in candidates) {
                        if (candidate.packageName in existingPkgs) continue
                        val entity = buildSupportedMusicApp(appClass, ctx, candidate) ?: continue
                        list.add(entity)
                    }
                    list
                }
                logInfo("Hooked MusicSettingActivity\$a.getQualifiedAppList")
            }.onFailure { t ->
                val msg = "扩展播放源列表失败：${t.message ?: t.javaClass.simpleName}"
                errors.add(msg)
                logError(msg, t)
            }.isSuccess
            if (qualifiedOk) succeeded++

            val resolved = resolveMusicClasses(param)
            val helperClass = resolved.helperClass
            val getDefaultPkgMethod = helperClass?.let {
                runCatching { it.getDeclaredMethod("getDefaultMusicPackage").apply { isAccessible = true } }.getOrNull()
            }

            // 2. Hook music source helper class (display echo + anti-reset)
            attempted++
            val helperOk = runCatching {
                val cls = helperClass ?: throw IllegalStateException("未定位到音乐源配置管理类")
                val getDefaultPkg = getDefaultPkgMethod
                    ?: throw IllegalStateException("未定位到 getDefaultMusicPackage")
                val setDefaultPkgMethod = cls.getDeclaredMethod("setDefaultMusicPackage", String::class.java)
                    .apply { isAccessible = true }
                val getDefaultAppMethod = cls.getDeclaredMethod("getDefaultMusicApp")
                    .apply { isAccessible = true }
                val getInstalledItemsMethod = cls.getDeclaredMethod("getInstalledMusicAppItems")
                    .apply { isAccessible = true }

                module.hook(getDefaultAppMethod).intercept { chain ->
                    val liveCfg = loadConfig()
                    if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                        return@intercept chain.proceed()
                    }
                    val defaultPkg = runCatching { getDefaultPkg.invoke(null) as? String }.getOrNull()
                    if (!isCustomPackageAllowed(liveCfg, defaultPkg)) {
                        return@intercept chain.proceed()
                    }
                    val ctx = resolveApplicationContext() ?: return@intercept chain.proceed()
                    val appClass = ensureSupportedMusicAppClass(classLoader) ?: return@intercept chain.proceed()
                    val candidate = XiaoAiMusicSourceScanner.loadSingleCustomApp(ctx, defaultPkg!!)
                        ?: return@intercept chain.proceed()
                    buildSupportedMusicApp(appClass, ctx, candidate) ?: chain.proceed()
                }

                module.hook(getInstalledItemsMethod).intercept { chain ->
                    val liveCfg = loadConfig()
                    if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                        return@intercept chain.proceed()
                    }
                    val defaultPkg = runCatching { getDefaultPkg.invoke(null) as? String }.getOrNull()
                    val shouldProtect = if (isCustomPackageAllowed(liveCfg, defaultPkg)) {
                        val ctx = resolveApplicationContext()
                        ctx != null && isPackageInstalled(ctx, defaultPkg!!)
                    } else {
                        false
                    }
                    if (!shouldProtect) {
                        return@intercept chain.proceed()
                    }
                    val prev = protectingDefaultReset.get() == true
                    protectingDefaultReset.set(true)
                    val rawResult = try {
                        chain.proceed()
                    } finally {
                        if (prev) {
                            protectingDefaultReset.set(true)
                        } else {
                            protectingDefaultReset.remove()
                        }
                    }
                    injectVirtualOfficialAppItem(cls, rawResult)
                    rawResult
                }

                module.hook(setDefaultPkgMethod).intercept { chain ->
                    if (protectingDefaultReset.get() == true) {
                        val nextPkg = chain.getArg(0) as? String
                        if (nextPkg == XiaoAiMusicSourcePolicy.SMART_PACKAGE) {
                            return@intercept null
                        }
                    }
                    chain.proceed()
                }
                logInfo("Hooked music helper class ${cls.name} successfully")
            }.onFailure { t ->
                val msg = "播放源回显与防重置失败：${t.message ?: t.javaClass.simpleName}"
                errors.add(msg)
                logError(msg, t)
            }.isSuccess
            if (helperOk) succeeded++

            // Optional helper hooks: record LLM search intent + inject fallback playInstruction when missing
            resolved.searchCompanionClass?.let { searchCls ->
                runCatching {
                    val buildReq = findBuildRequestJsonMethod(searchCls) ?: return@runCatching
                    module.hook(buildReq).intercept { chain ->
                        if (isEffectiveEnabled(loadConfig(), KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                            val query = chain.getArg(0) as? String
                            val song = chain.getArg(1) as? String
                            val artist = chain.getArg(2) as? String
                            val album = chain.getArg(3) as? String
                            val keyword = chain.getArg(4) as? String
                            val tag = chain.getArg(5) as? String
                            val specifiedCp = chain.getArg(6) as? String
                            val defaultPkg = readCurrentDefaultMusicPackage(getDefaultPkgMethod)
                            val defaultLabel = if (XiaoAiMusicSourcePolicy.isCustomMusicPackage(defaultPkg)) {
                                resolveApplicationContext()?.let { ctx ->
                                    XiaoAiMusicSourceScanner.loadSingleCustomApp(ctx, defaultPkg!!)?.label
                                }
                            } else {
                                null
                            }
                            val req = MusicPlayRequest(
                                song = song.orEmpty(),
                                artist = artist.orEmpty(),
                                album = album.orEmpty(),
                                rawQuery = firstNonBlank(query, keyword, tag)
                            )
                            lastSearchContext = CachedSearchContext(
                                request = req,
                                explicitCpSpecified = XiaoAiMusicQueryExtractor.isExplicitOtherCpSpecified(
                                    specifiedCp = specifiedCp,
                                    defaultCustomPkg = defaultPkg,
                                    defaultCustomLabel = defaultLabel
                                ),
                                timestampMs = System.currentTimeMillis()
                            )
                        }
                        chain.proceed()
                    }
                    logInfo("Hooked ${searchCls.name}.buildRequestJson")
                }.onFailure { t ->
                    logError("Optional search context hook failed: ${t.message}", t)
                }

                runCatching {
                    val outerSearchCls = searchCls.enclosingClass ?: return@runCatching
                    val searchMethod = outerSearchCls.getDeclaredMethod("search", String::class.java)
                        .apply { isAccessible = true }
                    module.hook(searchMethod).intercept { chain ->
                        val original = chain.proceed() as? String
                        val liveCfg = loadConfig()
                        if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                            return@intercept original
                        }
                        val recent = getFreshSearchContext() ?: return@intercept original
                        if (recent.explicitCpSpecified || !recent.request.hasSearchIntent()) {
                            return@intercept original
                        }
                        val ctx = resolveApplicationContext() ?: return@intercept original
                        val defaultPkg = readCurrentDefaultMusicPackage(getDefaultPkgMethod)
                            ?: return@intercept original
                        if (!isCustomPackageAllowed(liveCfg, defaultPkg) ||
                            !isPackageInstalled(ctx, defaultPkg!!)
                        ) {
                            return@intercept original
                        }
                        XiaoAiMusicQueryExtractor.ensurePlayInstructionInSearchResponse(
                            responseJson = original,
                            defaultCustomPkg = defaultPkg,
                            fallbackRequest = recent.request
                        )
                    }
                    logInfo("Hooked ${outerSearchCls.name}.search")
                }.onFailure { t ->
                    logError("Optional search response fallback hook failed: ${t.message}", t)
                }
            }

            // 3. Hook Channel A: MusicPlayProvider.play(String) (LLM media tool)
            attempted++
            val mediaToolOk = runCatching {
                val providerClass = loadFirstAvailableClass(classLoader, MUSIC_PLAY_PROVIDER_CLASSES)
                    ?: throw IllegalStateException("未找到 MusicPlayProvider 类")
                val playMethod = providerClass.getDeclaredMethod("play", String::class.java)
                val resultDtoClass = loadFirstAvailableClass(classLoader, PLAY_RESULT_DTO_CLASSES)
                    ?: throw IllegalStateException("未找到 PlayResultDto 类")
                val companionObj = resultDtoClass.getDeclaredField("Companion")
                    .apply { isAccessible = true }
                    .get(null)
                    ?: throw IllegalStateException("PlayResultDto.Companion 为空")
                val successMethod = companionObj.javaClass.getDeclaredMethod("success")
                    .apply { isAccessible = true }

                module.hook(playMethod).intercept { chain ->
                    val liveCfg = loadConfig()
                    if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                        return@intercept chain.proceed()
                    }
                    val ctx = resolveApplicationContext() ?: return@intercept chain.proceed()
                    val defaultPkg = readCurrentDefaultMusicPackage(getDefaultPkgMethod)
                        ?: return@intercept chain.proceed()
                    if (!isCustomPackageAllowed(liveCfg, defaultPkg) ||
                        !isPackageInstalled(ctx, defaultPkg)
                    ) {
                        return@intercept chain.proceed()
                    }
                    val instructionJson = chain.getArg(0) as? String ?: return@intercept chain.proceed()
                    val parsed = XiaoAiMusicQueryExtractor.parseMusicPlayInstructionJson(instructionJson)
                        ?: return@intercept chain.proceed()
                    val recentSearch = getFreshSearchContext()
                    val reqInstalled = parsed.requestedPackage.isNotBlank() &&
                        isPackageInstalled(ctx, parsed.requestedPackage)
                    val shouldRedirect = XiaoAiMusicQueryExtractor.shouldRedirectToCustomApp(
                        requestedPkg = parsed.requestedPackage,
                        defaultCustomPkg = defaultPkg,
                        isRequestedPkgInstalled = reqInstalled,
                        explicitCpSpecified = recentSearch?.explicitCpSpecified == true
                    )
                    if (!shouldRedirect) {
                        return@intercept chain.proceed()
                    }
                    val merged = mergeWithSearchContext(parsed, recentSearch?.request)
                    val dispatched = runCatching {
                        router.playQuery(ctx, defaultPkg, merged)
                    }.getOrDefault(false)
                    if (dispatched) {
                        val dto = runCatching { successMethod.invoke(companionObj) }.getOrNull()
                        if (dto != null) return@intercept dto
                    }
                    chain.proceed()
                }
                logInfo("Hooked ${providerClass.name}.play (dto=${resultDtoClass.name})")
            }.onFailure { t ->
                val msg = "大模型播放路由失败：${t.message ?: t.javaClass.simpleName}"
                errors.add(msg)
                logError(msg, t)
            }.isSuccess
            if (mediaToolOk) succeeded++

            // 4. Hook Channel B: Classic AutoPlayOperation (onCreateOp skips official bind + onProcessOp routes)
            attempted++
            val autoPlayOk = runCatching {
                val opClass = resolved.autoPlayOpClass
                    ?: throw IllegalStateException("未定位到 AutoPlayOperation")
                val onProcessMethod = findOnProcessOpMethod(opClass)
                    ?: throw IllegalStateException("未定位到 AutoPlayOperation.onProcessOp")

                findOnCreateOpMethod(opClass)?.let { onCreateMethod ->
                    module.hook(onCreateMethod).intercept { chain ->
                        val liveCfg = loadConfig()
                        if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                            return@intercept chain.proceed()
                        }
                        val ctx = resolveApplicationContext() ?: return@intercept chain.proceed()
                        val defaultPkg = readCurrentDefaultMusicPackage(getDefaultPkgMethod)
                            ?: return@intercept chain.proceed()
                        if (!isCustomPackageAllowed(liveCfg, defaultPkg) ||
                            !isPackageInstalled(ctx, defaultPkg)
                        ) {
                            return@intercept chain.proceed()
                        }
                        val opObj = chain.thisObject ?: return@intercept chain.proceed()
                        val requestedPkg = extractRequestedPackageFromAutoPlayOp(opObj)
                        val reqInstalled = requestedPkg.isNotBlank() && isPackageInstalled(ctx, requestedPkg)
                        val explicitOtherOfficial =
                            requestedPkg in XiaoAiMusicSourcePolicy.OFFICIAL_MUSIC_PACKAGES &&
                                requestedPkg != "com.miui.player"
                        if (XiaoAiMusicQueryExtractor.shouldRedirectToCustomApp(
                                requestedPkg = requestedPkg,
                                defaultCustomPkg = defaultPkg,
                                isRequestedPkgInstalled = reqInstalled,
                                explicitCpSpecified = explicitOtherOfficial
                            )
                        ) {
                            interceptedAutoPlayOps.add(opObj)
                            return@intercept null
                        }
                        chain.proceed()
                    }
                    logInfo("Hooked ${opClass.name}.onCreateOp (AutoPlay)")
                }

                module.hook(onProcessMethod).intercept { chain ->
                    val liveCfg = loadConfig()
                    val opObj = chain.thisObject ?: return@intercept chain.proceed()
                    val preIntercepted = interceptedAutoPlayOps.remove(opObj)
                    if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                        return@intercept chain.proceed()
                    }
                    val ctx = resolveApplicationContext() ?: return@intercept chain.proceed()
                    val defaultPkg = readCurrentDefaultMusicPackage(getDefaultPkgMethod)
                        ?: return@intercept chain.proceed()
                    if (!isCustomPackageAllowed(liveCfg, defaultPkg) ||
                        !isPackageInstalled(ctx, defaultPkg)
                    ) {
                        return@intercept chain.proceed()
                    }
                    val requestedPkg = extractRequestedPackageFromAutoPlayOp(opObj)
                    if (!preIntercepted) {
                        val reqInstalled = requestedPkg.isNotBlank() && isPackageInstalled(ctx, requestedPkg)
                        val explicitOtherOfficial =
                            requestedPkg in XiaoAiMusicSourcePolicy.OFFICIAL_MUSIC_PACKAGES &&
                                requestedPkg != "com.miui.player"
                        if (!XiaoAiMusicQueryExtractor.shouldRedirectToCustomApp(
                                requestedPkg = requestedPkg,
                                defaultCustomPkg = defaultPkg,
                                isRequestedPkgInstalled = reqInstalled,
                                explicitCpSpecified = explicitOtherOfficial
                            )
                        ) {
                            return@intercept chain.proceed()
                        }
                    }
                    // Classic NLU path must never merge LLM lastSearchContext to prevent cross-channel bleed
                    val opRequest = extractMusicRequestFromAutoPlayOp(opObj, requestedPkg)
                    val dispatched = runCatching {
                        router.playQuery(ctx, defaultPkg, opRequest)
                    }.getOrDefault(false)
                    if (dispatched) {
                        notifyPlayingInFullDuplex(classLoader)
                        notifyOperationSuccess(opObj)
                        return@intercept true
                    }
                    chain.proceed()
                }
                logInfo("Hooked ${opClass.name}.onProcessOp (AutoPlay)")
            }.onFailure { t ->
                val msg = "经典点歌路由失败：${t.message ?: t.javaClass.simpleName}"
                errors.add(msg)
                logError(msg, t)
            }.isSuccess
            if (autoPlayOk) succeeded++

            // 5. Hook Channel C: PlaybackControllerOperation.onProcessOp (wake custom app when no session active)
            attempted++
            val playbackOk = runCatching {
                val opClass = resolved.playbackOpClass
                    ?: throw IllegalStateException("未定位到 PlaybackControllerOperation")
                val onProcessMethod = findOnProcessOpMethod(opClass)
                    ?: throw IllegalStateException("未定位到 PlaybackControllerOperation.onProcessOp")

                module.hook(onProcessMethod).intercept { chain ->
                    val liveCfg = loadConfig()
                    if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                        return@intercept chain.proceed()
                    }
                    val opObj = chain.thisObject ?: return@intercept chain.proceed()
                    val fullName = readOperationInstructionFullName(opObj)
                    if (fullName != "PlaybackController.Play" && fullName != "PlaybackController.ContinuePlaying") {
                        return@intercept chain.proceed()
                    }
                    val ctx = resolveApplicationContext() ?: return@intercept chain.proceed()
                    val hasActiveSession = runCatching {
                        val msm = ctx.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
                        msm != null && !msm.getActiveSessions(null).isNullOrEmpty()
                    }.getOrDefault(false)
                    if (hasActiveSession || isBuiltinAudioPlayerInited(classLoader)) {
                        return@intercept chain.proceed()
                    }
                    val defaultPkg = readCurrentDefaultMusicPackage(getDefaultPkgMethod)
                        ?: return@intercept chain.proceed()
                    if (!isCustomPackageAllowed(liveCfg, defaultPkg) ||
                        !isPackageInstalled(ctx, defaultPkg)
                    ) {
                        return@intercept chain.proceed()
                    }
                    val dispatched = runCatching {
                        router.resumeOrStart(ctx, defaultPkg)
                    }.getOrDefault(false)
                    if (dispatched) {
                        notifyPlayingInFullDuplex(classLoader)
                        notifyOperationSuccess(opObj)
                        return@intercept true
                    }
                    chain.proceed()
                }
                logInfo("Hooked ${opClass.name}.onProcessOp (PlaybackController)")
            }.onFailure { t ->
                val msg = "播控唤醒路由失败：${t.message ?: t.javaClass.simpleName}"
                errors.add(msg)
                logError(msg, t)
            }.isSuccess
            if (playbackOk) succeeded++

            // 6. Hook Channel D: SetAudioSourceOperation (PlaybackController.SetAudioSource LOCAL)
            attempted++
            val setAudioSourceOk = runCatching {
                val opClass = resolved.setAudioSourceOpClass
                    ?: throw IllegalStateException("未定位到 SetAudioSourceOperation")
                val onProcessMethod = findOnProcessOpMethod(opClass)
                    ?: throw IllegalStateException("未定位到 SetAudioSourceOperation.onProcessOp")

                findOnCreateOpMethod(opClass)?.let { onCreateMethod ->
                    module.hook(onCreateMethod).intercept { chain ->
                        val liveCfg = loadConfig()
                        if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                            return@intercept chain.proceed()
                        }
                        val opObj = chain.thisObject ?: return@intercept chain.proceed()
                        if (!isLocalAudioSourceOp(opObj)) {
                            return@intercept chain.proceed()
                        }
                        val ctx = resolveApplicationContext() ?: return@intercept chain.proceed()
                        val defaultPkg = readCurrentDefaultMusicPackage(getDefaultPkgMethod)
                            ?: return@intercept chain.proceed()
                        if (!isCustomPackageAllowed(liveCfg, defaultPkg) ||
                            !isPackageInstalled(ctx, defaultPkg)
                        ) {
                            return@intercept chain.proceed()
                        }
                        interceptedAuxPlayOps.add(opObj)
                        null
                    }
                    logInfo("Hooked ${opClass.name}.onCreateOp (SetAudioSource)")
                }

                module.hook(onProcessMethod).intercept { chain ->
                    val liveCfg = loadConfig()
                    val opObj = chain.thisObject ?: return@intercept chain.proceed()
                    val preIntercepted = interceptedAuxPlayOps.remove(opObj)
                    if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                        return@intercept chain.proceed()
                    }
                    if (!preIntercepted && !isLocalAudioSourceOp(opObj)) {
                        return@intercept chain.proceed()
                    }
                    val ctx = resolveApplicationContext() ?: return@intercept chain.proceed()
                    val defaultPkg = readCurrentDefaultMusicPackage(getDefaultPkgMethod)
                        ?: return@intercept chain.proceed()
                    if (!isCustomPackageAllowed(liveCfg, defaultPkg) ||
                        !isPackageInstalled(ctx, defaultPkg)
                    ) {
                        return@intercept chain.proceed()
                    }
                    val dispatched = runCatching {
                        router.resumeOrStart(ctx, defaultPkg)
                    }.getOrDefault(false)
                    if (dispatched) {
                        notifyPlayingInFullDuplex(classLoader)
                        notifyOperationSuccess(opObj)
                        return@intercept true
                    }
                    chain.proceed()
                }
                logInfo("Hooked ${opClass.name}.onProcessOp (SetAudioSource)")
            }.onFailure { t ->
                val msg = "本地音源切换路由失败：${t.message ?: t.javaClass.simpleName}"
                errors.add(msg)
                logError(msg, t)
            }.isSuccess
            if (setAudioSourceOk) succeeded++

            // 7. Hook Channel E: SongListOperation (only PlayLocalMusic & PlayFavorites)
            attempted++
            val songListOk = runCatching {
                val opClass = resolved.songListOpClass
                    ?: throw IllegalStateException("未定位到 SongListOperation")
                val onProcessMethod = findOnProcessOpMethod(opClass)
                    ?: throw IllegalStateException("未定位到 SongListOperation.onProcessOp")

                findOnCreateOpMethod(opClass)?.let { onCreateMethod ->
                    module.hook(onCreateMethod).intercept { chain ->
                        val liveCfg = loadConfig()
                        if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                            return@intercept chain.proceed()
                        }
                        val opObj = chain.thisObject ?: return@intercept chain.proceed()
                        val fullName = readOperationInstructionFullName(opObj)
                        if (fullName != OP_PLAY_LOCAL_MUSIC && fullName != OP_PLAY_FAVORITES) {
                            return@intercept chain.proceed()
                        }
                        val ctx = resolveApplicationContext() ?: return@intercept chain.proceed()
                        val defaultPkg = readCurrentDefaultMusicPackage(getDefaultPkgMethod)
                            ?: return@intercept chain.proceed()
                        if (!isCustomPackageAllowed(liveCfg, defaultPkg) ||
                            !isPackageInstalled(ctx, defaultPkg)
                        ) {
                            return@intercept chain.proceed()
                        }
                        val requestedPkg = extractRequestedPackageFromSongListOp(opObj, fullName)
                        val reqInstalled = requestedPkg.isNotBlank() && isPackageInstalled(ctx, requestedPkg)
                        val explicitOtherOfficial =
                            requestedPkg in XiaoAiMusicSourcePolicy.OFFICIAL_MUSIC_PACKAGES &&
                                requestedPkg != VIRTUAL_OFFICIAL_MUSIC_PACKAGE
                        if (XiaoAiMusicQueryExtractor.shouldRedirectToCustomApp(
                                requestedPkg = requestedPkg,
                                defaultCustomPkg = defaultPkg,
                                isRequestedPkgInstalled = reqInstalled,
                                explicitCpSpecified = explicitOtherOfficial
                            )
                        ) {
                            interceptedAuxPlayOps.add(opObj)
                            return@intercept null
                        }
                        chain.proceed()
                    }
                    logInfo("Hooked ${opClass.name}.onCreateOp (SongList)")
                }

                module.hook(onProcessMethod).intercept { chain ->
                    val liveCfg = loadConfig()
                    val opObj = chain.thisObject ?: return@intercept chain.proceed()
                    val preIntercepted = interceptedAuxPlayOps.remove(opObj)
                    if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                        return@intercept chain.proceed()
                    }
                    val fullName = readOperationInstructionFullName(opObj)
                    if (fullName != OP_PLAY_LOCAL_MUSIC && fullName != OP_PLAY_FAVORITES) {
                        return@intercept chain.proceed()
                    }
                    val ctx = resolveApplicationContext() ?: return@intercept chain.proceed()
                    val defaultPkg = readCurrentDefaultMusicPackage(getDefaultPkgMethod)
                        ?: return@intercept chain.proceed()
                    if (!isCustomPackageAllowed(liveCfg, defaultPkg) ||
                        !isPackageInstalled(ctx, defaultPkg)
                    ) {
                        return@intercept chain.proceed()
                    }
                    if (!preIntercepted) {
                        val requestedPkg = extractRequestedPackageFromSongListOp(opObj, fullName)
                        val reqInstalled = requestedPkg.isNotBlank() && isPackageInstalled(ctx, requestedPkg)
                        val explicitOtherOfficial =
                            requestedPkg in XiaoAiMusicSourcePolicy.OFFICIAL_MUSIC_PACKAGES &&
                                requestedPkg != VIRTUAL_OFFICIAL_MUSIC_PACKAGE
                        if (!XiaoAiMusicQueryExtractor.shouldRedirectToCustomApp(
                                requestedPkg = requestedPkg,
                                defaultCustomPkg = defaultPkg,
                                isRequestedPkgInstalled = reqInstalled,
                                explicitCpSpecified = explicitOtherOfficial
                            )
                        ) {
                            return@intercept chain.proceed()
                        }
                    }
                    val dispatched = runCatching {
                        router.resumeOrStart(ctx, defaultPkg)
                    }.getOrDefault(false)
                    if (dispatched) {
                        notifyPlayingInFullDuplex(classLoader)
                        notifyOperationSuccess(opObj)
                        return@intercept true
                    }
                    chain.proceed()
                }
                logInfo("Hooked ${opClass.name}.onProcessOp (SongList)")
            }.onFailure { t ->
                val msg = "歌单/本地音乐路由失败：${t.message ?: t.javaClass.simpleName}"
                errors.add(msg)
                logError(msg, t)
            }.isSuccess
            if (songListOk) succeeded++

            // 8. Hook isSupportMusicApp(String) so XiaoAi recognizes custom players for media cards
            attempted++
            val supportOk = runCatching {
                val utilClass = resolved.musicUtilClass
                    ?: throw IllegalStateException("未定位到 isSupportMusicApp 工具类")
                val isSupportMethod = utilClass.getDeclaredMethod("isSupportMusicApp", String::class.java)
                    .apply { isAccessible = true }

                module.hook(isSupportMethod).intercept { chain ->
                    val liveCfg = loadConfig()
                    if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                        return@intercept chain.proceed()
                    }
                    val pkg = chain.getArg(0) as? String ?: return@intercept chain.proceed()
                    val original = (chain.proceed() as? Boolean) ?: false
                    if (original) return@intercept true
                    if (!XiaoAiMusicSourcePolicy.isCustomMusicPackage(pkg)) return@intercept false
                    val ctx = resolveApplicationContext() ?: return@intercept false
                    if (!isPackageInstalled(ctx, pkg)) return@intercept false
                    val includePkgs = readPackageSet(liveCfg, KEY_INCLUDE_PACKAGES)
                    val excludePkgs = readPackageSet(liveCfg, KEY_EXCLUDE_PACKAGES)
                    if (pkg in excludePkgs) return@intercept false
                    val defaultPkg = readCurrentDefaultMusicPackage(getDefaultPkgMethod)
                    if (pkg == defaultPkg) return@intercept true
                    if (pkg in includePkgs) return@intercept true
                    val cfgSig = 31 * includePkgs.hashCode() + excludePkgs.hashCode()
                    val now = System.currentTimeMillis()
                    val cached = supportAppCache[pkg]
                    if (cached != null &&
                        cached.configSignature == cfgSig &&
                        now - cached.timestampMs <= SUPPORT_CACHE_TTL_MS
                    ) {
                        return@intercept cached.supported
                    }
                    val detected = XiaoAiMusicSourceScanner.isSinglePackageAutoDetectedMusicApp(ctx, pkg)
                    supportAppCache[pkg] = SupportCacheEntry(detected, cfgSig, now)
                    detected
                }
                logInfo("Hooked ${utilClass.name}.isSupportMusicApp")
            }.onFailure { t ->
                val msg = "音乐卡片支持标记失败：${t.message ?: t.javaClass.simpleName}"
                errors.add(msg)
                logError(msg, t)
            }.isSuccess
            if (supportOk) succeeded++
        }

        return HookInstallSummary(attempted = attempted, succeeded = succeeded, errors = errors)
    }

    private fun injectVirtualOfficialAppItem(helperClass: Class<*>, rawResult: Any?) {
        runCatching {
            @Suppress("UNCHECKED_CAST")
            val list = rawResult as? MutableList<Any>
            if (list != null) {
                val realOfficial = list.firstOrNull { item ->
                    invokeStringGetterUnwrappingOptional(item, "getPkgName") == VIRTUAL_OFFICIAL_MUSIC_PACKAGE &&
                        invokeIntGetterUnwrappingOptional(item, "getVersionCode") > 0
                }
                if (realOfficial != null) {
                    list.removeAll { item ->
                        item !== realOfficial &&
                            invokeStringGetterUnwrappingOptional(item, "getPkgName") == XiaoAiMusicSourcePolicy.SMART_PACKAGE
                    }
                    if (list.firstOrNull() !== realOfficial) {
                        list.remove(realOfficial)
                        list.add(0, realOfficial)
                    }
                } else {
                    val template = list.firstOrNull { item ->
                        invokeStringGetterUnwrappingOptional(item, "getPkgName") == XiaoAiMusicSourcePolicy.SMART_PACKAGE
                    } ?: list.firstOrNull()
                    val virtualItem = if (template != null) {
                        template
                    } else {
                        val itemCls = helperClass.classLoader?.loadClass(APP_ITEM_CLASS)
                            ?: Class.forName(APP_ITEM_CLASS)
                        val created = itemCls.getDeclaredConstructor().newInstance()
                        try {
                            val categoryHolder = helperClass.classLoader
                                ?.loadClass(ENGINE_CONTEXT_CONST_CLASS)
                            val musicCategory = categoryHolder?.declaredFields?.firstOrNull { f ->
                                java.lang.reflect.Modifier.isStatic(f.modifiers) &&
                                    f.type == String::class.java &&
                                    runCatching {
                                        f.isAccessible = true
                                        (f.get(null) as? String)?.equals("music", ignoreCase = true) == true
                                    }.getOrDefault(false)
                            }?.let { f ->
                                f.isAccessible = true
                                f.get(null) as? String
                            }
                            if (!musicCategory.isNullOrBlank()) {
                                findMethodInHierarchy(created.javaClass, "setCategory", String::class.java)
                                    ?.invoke(created, musicCategory)
                            }
                        } catch (_: Throwable) {
                            // Keep default category when XiaoAi constant class changes
                        }
                        created
                    }

                    findMethodInHierarchy(virtualItem.javaClass, "setPkgName", String::class.java)
                        ?.invoke(virtualItem, VIRTUAL_OFFICIAL_MUSIC_PACKAGE)
                    invokeIntSetter(virtualItem, "setVersionCode", VIRTUAL_OFFICIAL_VERSION_CODE)
                    findMethodInHierarchy(virtualItem.javaClass, "setVersionName", String::class.java)
                        ?.invoke(virtualItem, VIRTUAL_OFFICIAL_VERSION_NAME)

                    list.removeAll { item ->
                        if (item === virtualItem) return@removeAll false
                        val pkg = invokeStringGetterUnwrappingOptional(item, "getPkgName")
                        val vCode = invokeIntGetterUnwrappingOptional(item, "getVersionCode")
                        pkg == XiaoAiMusicSourcePolicy.SMART_PACKAGE ||
                            (pkg == VIRTUAL_OFFICIAL_MUSIC_PACKAGE && vCode <= 0)
                    }
                    if (list.firstOrNull() !== virtualItem) {
                        list.remove(virtualItem)
                        list.add(0, virtualItem)
                    }
                }
            }
        }.onFailure { t ->
            logError("Failed to inject virtual official music item: ${t.message}", t)
        }

        // Sync version code cache map in zy1.a so getMusicAppVersionCode("com.miui.player") > 0
        runCatching {
            for (field in helperClass.declaredFields) {
                if (!java.lang.reflect.Modifier.isStatic(field.modifiers)) continue
                if (!Map::class.java.isAssignableFrom(field.type)) continue
                field.isAccessible = true
                @Suppress("UNCHECKED_CAST")
                val map = field.get(null) as? MutableMap<Any?, Any?> ?: continue
                val existing = (map[VIRTUAL_OFFICIAL_MUSIC_PACKAGE] as? Number)?.toInt() ?: 0
                if (existing <= 0) {
                    map[VIRTUAL_OFFICIAL_MUSIC_PACKAGE] = VIRTUAL_OFFICIAL_VERSION_CODE
                }
                break
            }
        }.onFailure { t ->
            logError("Failed to sync virtual official music version map: ${t.message}", t)
        }
    }

    private fun invokeIntGetterUnwrappingOptional(target: Any, name: String): Int {
        return runCatching {
            val raw = findMethodInHierarchy(target.javaClass, name)?.invoke(target) ?: return 0
            when (raw) {
                is Number -> raw.toInt()
                else -> {
                    val isPresent = runCatching {
                        raw.javaClass.getMethod("isPresent").invoke(raw) as? Boolean
                    }.getOrNull()
                    if (isPresent == true) {
                        (raw.javaClass.getMethod("get").invoke(raw) as? Number)?.toInt() ?: 0
                    } else {
                        0
                    }
                }
            }
        }.getOrDefault(0)
    }

    private fun invokeIntSetter(target: Any, name: String, value: Int) {
        val intMethod = findMethodInHierarchy(target.javaClass, name, Int::class.javaPrimitiveType!!)
        if (intMethod != null) {
            try {
                intMethod.invoke(target, value)
            } catch (_: Throwable) {
                // Ignore reflective setter mismatch
            }
            return
        }
        val boxedMethod = findMethodInHierarchy(target.javaClass, name, Int::class.javaObjectType)
        if (boxedMethod != null) {
            try {
                boxedMethod.invoke(target, value)
            } catch (_: Throwable) {
                // Ignore reflective setter mismatch
            }
        }
    }

    private fun isLocalAudioSourceOp(opObj: Any): Boolean {
        val instruction = readOperationInstruction(opObj) ?: return false
        return runCatching {
            val payload = instruction.javaClass.getMethod("getPayload").invoke(instruction) ?: return false
            val type = payload.javaClass.getMethod("getType").invoke(payload) ?: return false
            type.toString().equals("LOCAL", ignoreCase = true)
        }.getOrDefault(false)
    }

    private fun extractRequestedPackageFromSongListOp(opObj: Any, fullName: String): String {
        val instruction = readOperationInstruction(opObj) ?: return ""
        return runCatching {
            val payload = instruction.javaClass.getMethod("getPayload").invoke(instruction) ?: return ""
            val raw = when (fullName) {
                OP_PLAY_FAVORITES -> invokeStringGetterUnwrappingOptional(payload, "getAppName")
                OP_PLAY_LOCAL_MUSIC -> invokeStringGetterUnwrappingOptional(payload, "getCp")
                else -> ""
            }
            XiaoAiMusicQueryExtractor.resolveSongListRequestedPackage(fullName, raw)
        }.getOrDefault("")
    }

    private fun loadFirstAvailableClass(
        classLoader: ClassLoader,
        candidates: List<String>
    ): Class<*>? {
        for (name in candidates) {
            val loaded = runCatching { classLoader.loadClass(name) }.getOrNull()
            if (loaded != null) return loaded
        }
        return null
    }

    private fun readCurrentDefaultMusicPackage(getDefaultPkgMethod: Method?): String? {
        val m = getDefaultPkgMethod ?: return null
        return runCatching { m.invoke(null) as? String }.getOrNull()
    }

    private fun getFreshSearchContext(): CachedSearchContext? {
        val ctx = lastSearchContext ?: return null
        return if (System.currentTimeMillis() - ctx.timestampMs <= SEARCH_CONTEXT_TTL_MS) ctx else null
    }

    private fun mergeWithSearchContext(
        primary: MusicPlayRequest,
        fallback: MusicPlayRequest?
    ): MusicPlayRequest {
        if (fallback == null) return primary
        return MusicPlayRequest(
            song = primary.song.ifBlank { fallback.song },
            artist = primary.artist.ifBlank { fallback.artist },
            album = primary.album.ifBlank { fallback.album },
            rawQuery = primary.rawQuery.ifBlank { fallback.rawQuery },
            requestedPackage = primary.requestedPackage
        )
    }

    private fun extractRequestedPackageFromAutoPlayOp(opObj: Any): String {
        // 1. Check direct String field on AutoPlayOperation (field K in 8.3.50.9319)
        for (field in opObj.javaClass.declaredFields) {
            if (field.type != String::class.java) continue
            if (java.lang.reflect.Modifier.isStatic(field.modifiers)) continue
            val value = runCatching {
                field.isAccessible = true
                field.get(opObj) as? String
            }.getOrNull()?.trim().orEmpty()
            if (value in XiaoAiMusicSourcePolicy.OFFICIAL_MUSIC_PACKAGES ||
                value == XiaoAiMusicSourcePolicy.SMART_PACKAGE
            ) {
                return value
            }
        }
        // 2. Fallback: read from Instruction<AudioPlayer.PlayApp>.payload.app.pkgName
        val instruction = readOperationInstruction(opObj) ?: return ""
        return runCatching {
            val payload = instruction.javaClass.getMethod("getPayload").invoke(instruction) ?: return ""
            val app = payload.javaClass.getMethod("getApp").invoke(payload) ?: return ""
            (app.javaClass.getMethod("getPkgName").invoke(app) as? String)?.trim().orEmpty()
        }.getOrDefault("")
    }

    private fun extractMusicRequestFromAutoPlayOp(opObj: Any, requestedPkg: String): MusicPlayRequest {
        // 1. Prefer reading directly from Instruction<AudioPlayer.PlayApp>.payload.audioItems (available even when onCreateOp skipped)
        val fromPayload = readOperationInstruction(opObj)?.let { instruction ->
            runCatching {
                val payload = instruction.javaClass.getMethod("getPayload").invoke(instruction) ?: return@runCatching null
                val audioItems = payload.javaClass.getMethod("getAudioItems").invoke(payload) as? List<*>
                val first = audioItems?.firstOrNull() ?: return@runCatching null
                val song = invokeStringGetterUnwrappingOptional(first, "getAudioName")
                val artist = invokeStringGetterUnwrappingOptional(first, "getArtistName")
                val album = invokeStringGetterUnwrappingOptional(first, "getAlbumName")
                MusicPlayRequest(
                    song = song,
                    artist = artist,
                    album = album,
                    requestedPackage = requestedPkg
                )
            }.getOrNull()
        }
        if (fromPayload != null && fromPayload.hasSearchIntent()) {
            return fromPayload
        }

        // 2. Fallback: read converted MusicItem list field
        val musicItem = runCatching {
            for (field in opObj.javaClass.declaredFields) {
                if (!List::class.java.isAssignableFrom(field.type)) continue
                field.isAccessible = true
                val list = field.get(opObj) as? List<*> ?: continue
                val first = list.firstOrNull() ?: continue
                if (first.javaClass.name == MUSIC_ITEM_CLASS) return@runCatching first
            }
            null
        }.getOrNull()

        if (musicItem == null) {
            return MusicPlayRequest(requestedPackage = requestedPkg)
        }
        val originSong = invokeStringGetter(musicItem, "getOriginSong")
        val song = invokeStringGetter(musicItem, "getSong")
        val artist = invokeStringGetter(musicItem, "getArtist")
        val album = invokeStringGetter(musicItem, "getAlbumName")
        return MusicPlayRequest(
            song = firstNonBlank(originSong, song),
            artist = artist,
            album = album,
            requestedPackage = requestedPkg
        )
    }

    private fun invokeStringGetterUnwrappingOptional(target: Any, name: String): String {
        return runCatching {
            val raw = findMethodInHierarchy(target.javaClass, name)?.invoke(target) ?: return ""
            when (raw) {
                is String -> raw.trim()
                else -> {
                    val isPresent = runCatching {
                        raw.javaClass.getMethod("isPresent").invoke(raw) as? Boolean
                    }.getOrNull()
                    if (isPresent == true) {
                        (raw.javaClass.getMethod("get").invoke(raw) as? String)?.trim().orEmpty()
                    } else if (isPresent == false) {
                        ""
                    } else {
                        ""
                    }
                }
            }
        }.getOrDefault("")
    }

    private fun notifyPlayingInFullDuplex(classLoader: ClassLoader) {
        runCatching {
            val y7Class = classLoader.loadClass("com.xiaomi.voiceassistant.y7")
            val bridge = y7Class.getDeclaredMethod("getUiManagerBridge").apply { isAccessible = true }.invoke(null)
                ?: return
            findMethodInHierarchy(bridge.javaClass, "playingInFullDuplex", Boolean::class.javaPrimitiveType!!)
                ?.invoke(bridge, true)
        }
    }

    private fun invokeStringGetter(target: Any, name: String): String {
        return runCatching {
            (findMethodInHierarchy(target.javaClass, name)?.invoke(target) as? String)?.trim().orEmpty()
        }.getOrDefault("")
    }

    private fun isCustomPackageAllowed(config: JSONObject, pkg: String?): Boolean {
        if (!XiaoAiMusicSourcePolicy.isCustomMusicPackage(pkg)) return false
        return pkg !in readPackageSet(config, KEY_EXCLUDE_PACKAGES)
    }

    private fun isBuiltinAudioPlayerInited(classLoader: ClassLoader): Boolean {
        return runCatching {
            val playerCls = classLoader.loadClass("r51.c")
            val instance = playerCls.getDeclaredMethod("getInstance").apply { isAccessible = true }.invoke(null)
                ?: return false
            (findMethodInHierarchy(instance.javaClass, "isPlayerInited")?.invoke(instance) as? Boolean) ?: false
        }.getOrDefault(false)
    }

    private fun readOperationInstruction(opObj: Any): Any? {
        // 1. Prefer stable unobfuscated BaseOperation.getInstruction()
        runCatching {
            findMethodInHierarchy(opObj.javaClass, "getInstruction")?.invoke(opObj)
        }.getOrNull()?.let { return it }

        // 2. Fallback to field "a" for compatibility
        var cls: Class<*>? = opObj.javaClass
        while (cls != null && cls != Any::class.java) {
            val f = runCatching { cls.getDeclaredField("a").apply { isAccessible = true } }.getOrNull()
            if (f != null) {
                val value = runCatching { f.get(opObj) }.getOrNull()
                if (value != null && value.javaClass.name.contains("Instruction")) return value
            }
            cls = cls.superclass
        }
        return null
    }

    private fun readOperationInstructionFullName(opObj: Any): String {
        val instruction = readOperationInstruction(opObj) ?: return ""
        return runCatching {
            (instruction.javaClass.getMethod("getFullName").invoke(instruction) as? String).orEmpty()
        }.getOrDefault("")
    }

    private fun notifyOperationSuccess(opObj: Any) {
        // 1. Prefer stable unobfuscated BaseOperation.getOpExecProcedure()
        val fromGetter = runCatching {
            findMethodInHierarchy(opObj.javaClass, "getOpExecProcedure")?.invoke(opObj)
        }.getOrNull()
        if (fromGetter != null) {
            val ok = runCatching {
                val m = findMethodInHierarchy(fromGetter.javaClass, "success")
                if (m != null) {
                    m.invoke(fromGetter)
                    true
                } else {
                    false
                }
            }.getOrDefault(false)
            if (ok) return
        }

        // 2. Fallback to field "f"
        var cls: Class<*>? = opObj.javaClass
        while (cls != null && cls != Any::class.java) {
            val callback = runCatching {
                val f = cls.getDeclaredField("f").apply { isAccessible = true }
                f.get(opObj)
            }.getOrNull()
            if (callback != null) {
                val ok = runCatching {
                    val m = findMethodInHierarchy(callback.javaClass, "success")
                    if (m != null) {
                        m.invoke(callback)
                        true
                    } else {
                        false
                    }
                }.getOrDefault(false)
                if (ok) return
            }
            cls = cls.superclass
        }
    }

    private fun findBuildRequestJsonMethod(clazz: Class<*>): Method? {
        return clazz.declaredMethods.firstOrNull { m ->
            m.name == "buildRequestJson" &&
                m.parameterTypes.size == 7 &&
                m.parameterTypes.all { it == String::class.java }
        }?.apply { isAccessible = true }
    }

    private fun findOnCreateOpMethod(clazz: Class<*>): Method? {
        return clazz.declaredMethods.firstOrNull { m ->
            m.name == "onCreateOp" &&
                m.parameterTypes.size == 1 &&
                m.returnType == Void.TYPE
        }?.apply { isAccessible = true }
    }

    private fun findOnProcessOpMethod(clazz: Class<*>): Method? {
        return clazz.declaredMethods.firstOrNull { m ->
            m.name == "onProcessOp" &&
                m.parameterTypes.size == 1 &&
                m.returnType == Boolean::class.javaPrimitiveType
        }?.apply { isAccessible = true }
    }

    private fun firstNonBlank(vararg values: String?): String {
        for (value in values) {
            val trimmed = value?.trim().orEmpty()
            if (trimmed.isNotEmpty()) return trimmed
        }
        return ""
    }

    private fun isPackageInstalled(context: Context, packageName: String): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
        }.isSuccess
    }

    private fun ensureSupportedMusicAppClass(classLoader: ClassLoader): Class<*>? {
        supportedMusicAppClass?.let { return it }
        return runCatching {
            classLoader.loadClass(SUPPORTED_MUSIC_APP_CLASS)
        }.onSuccess {
            supportedMusicAppClass = it
        }.getOrNull()
    }

    private fun extractExistingPackageNames(list: List<*>, appClass: Class<*>): Set<String> {
        val getPkgMethod = findMethodInHierarchy(appClass, "getPackageName") ?: return emptySet()
        val existing = HashSet<String>()
        for (item in list) {
            if (item == null) continue
            val pkg = runCatching { getPkgMethod.invoke(item) as? String }.getOrNull()
            if (!pkg.isNullOrBlank()) existing.add(pkg)
        }
        return existing
    }

    private fun buildSupportedMusicApp(
        appClass: Class<*>,
        context: Context,
        candidate: LocalMusicAppCandidate
    ): Any? {
        return runCatching {
            val instance = appClass.getDeclaredConstructor().newInstance()
            findMethodInHierarchy(appClass, "setPackageName", String::class.java)
                ?.invoke(instance, candidate.packageName)
            findMethodInHierarchy(appClass, "setLabel", String::class.java)
                ?.invoke(instance, candidate.label)
            findMethodInHierarchy(appClass, "setSlogan", String::class.java)
                ?.invoke(instance, LOCAL_MUSIC_SLOGAN)
            findMethodInHierarchy(appClass, "setCpName", String::class.java)
                ?.invoke(instance, "local_${candidate.packageName}")
            findMethodInHierarchy(appClass, "setIconUrl", String::class.java)
                ?.invoke(instance, null)
            val iconDrawable = runCatching {
                context.packageManager.getApplicationIcon(candidate.packageName)
            }.getOrNull()
            if (iconDrawable != null) {
                findMethodInHierarchy(appClass, "setIcon", Drawable::class.java)
                    ?.invoke(instance, iconDrawable)
            }
            val safeVersionCode = candidate.versionCode.coerceAtLeast(1)
            setIntField(appClass, instance, "local_version_code", safeVersionCode)
            setIntField(appClass, instance, "min_version_code", 1)
            setIntField(appClass, instance, "latest_version_code", safeVersionCode)
            runCatching {
                appClass.getDeclaredField("local_version_name").apply { isAccessible = true }
                    .set(instance, candidate.versionName)
            }
            instance
        }.onFailure { t ->
            logError("Failed to build SupportedMusicApp for ${candidate.packageName}: ${t.message}", t)
        }.getOrNull()
    }

    private fun setIntField(clazz: Class<*>, target: Any, fieldName: String, value: Int) {
        runCatching {
            clazz.getDeclaredField(fieldName).apply { isAccessible = true }.setInt(target, value)
        }
    }

    private fun findMethodInHierarchy(
        clazz: Class<*>,
        name: String,
        vararg params: Class<*>
    ): Method? {
        var current: Class<*>? = clazz
        while (current != null && current != Any::class.java) {
            val found = runCatching {
                current.getDeclaredMethod(name, *params).apply { isAccessible = true }
            }.getOrNull()
            if (found != null) return found
            current = current.superclass
        }
        return null
    }

    private fun resolveContextFromFragment(fragment: Any?): Context? {
        if (fragment == null) return null
        for (methodName in listOf("getContext", "getActivity")) {
            val ctx = runCatching {
                findMethodInHierarchy(fragment.javaClass, methodName)?.invoke(fragment) as? Context
            }.getOrNull()
            if (ctx != null) return ctx
        }
        return null
    }

    private fun resolveApplicationContext(): Context? {
        return runCatching {
            val activityThread = Class.forName("android.app.ActivityThread")
            val currentApp = activityThread.getDeclaredMethod("currentApplication")
                .apply { isAccessible = true }
                .invoke(null) as? Context
            currentApp?.applicationContext ?: currentApp
        }.getOrNull()
    }

    private fun readPackageSet(config: JSONObject, key: String): Set<String> {
        val arr = config.optJSONArray(key) ?: return emptySet()
        val set = LinkedHashSet<String>()
        for (i in 0 until arr.length()) {
            val value = arr.optString(i).trim()
            if (value.isNotEmpty()) set.add(value)
        }
        return set
    }

    private fun resolveMusicClasses(param: XposedModuleInterface.PackageReadyParam): ResolvedMusicClasses {
        val classLoader = param.classLoader
        val sourceDir = param.applicationInfo.sourceDir
        val cacheKey = if (sourceDir != null) {
            val apkFile = File(sourceDir)
            "${apkFile.absolutePath}:${apkFile.lastModified()}:${apkFile.length()}"
        } else {
            ""
        }
        val cacheJson = if (cacheKey.isNotEmpty()) readCacheJson(cacheKey) else JSONObject()

        var helper = loadAndVerify(classLoader, FAST_PATH_HELPER_CLASS, ::verifyHelperClass)
            ?: loadAndVerify(classLoader, cacheJson.optString("helperClass"), ::verifyHelperClass)
        var search = loadAndVerify(classLoader, FAST_PATH_SEARCH_CLASS, ::verifySearchCompanionClass)
            ?: loadAndVerify(classLoader, cacheJson.optString("searchCompanionClass"), ::verifySearchCompanionClass)
        var autoPlay = loadAndVerify(classLoader, FAST_PATH_AUTOPLAY_CLASS, ::verifyOperationClass)
            ?: loadAndVerify(classLoader, cacheJson.optString("autoPlayOpClass"), ::verifyOperationClass)
        var playback = loadAndVerify(classLoader, FAST_PATH_PLAYBACK_CLASS, ::verifyOperationClass)
            ?: loadAndVerify(classLoader, cacheJson.optString("playbackOpClass"), ::verifyOperationClass)
        var setAudioSource = loadAndVerify(classLoader, FAST_PATH_SET_AUDIO_SOURCE_CLASS, ::verifyOperationClass)
            ?: loadAndVerify(classLoader, cacheJson.optString("setAudioSourceOpClass"), ::verifyOperationClass)
        var songList = loadAndVerify(classLoader, FAST_PATH_SONG_LIST_CLASS, ::verifyOperationClass)
            ?: loadAndVerify(classLoader, cacheJson.optString("songListOpClass"), ::verifyOperationClass)
        var musicUtil = loadAndVerify(classLoader, FAST_PATH_UTIL_CLASS, ::verifyMusicUtilClass)
            ?: loadAndVerify(classLoader, cacheJson.optString("musicUtilClass"), ::verifyMusicUtilClass)

        val needDexKit = helper == null ||
            search == null ||
            autoPlay == null ||
            playback == null ||
            setAudioSource == null ||
            songList == null ||
            musicUtil == null
        if (needDexKit && sourceDir != null) {
            runCatching {
                System.loadLibrary("dexkit")
                DexKitBridge.create(sourceDir).use { bridge ->
                    if (helper == null) {
                        helper = findFirstVerifiedClass(
                            bridge,
                            classLoader,
                            ClassMatcher.create()
                                .usingStrings(KEY_DEFAULT_MUSIC_PACKAGE_STR)
                                .methods(
                                    MethodsMatcher.create().add(
                                        MethodMatcher.create().name("getDefaultMusicPackage").paramCount(0)
                                    )
                                ),
                            ::verifyHelperClass
                        )
                    }
                    if (search == null) {
                        search = findFirstVerifiedClass(
                            bridge,
                            classLoader,
                            ClassMatcher.create()
                                .usingStrings("MusicSearchProvider")
                                .methods(
                                    MethodsMatcher.create().add(
                                        MethodMatcher.create().name("buildRequestJson").paramCount(7)
                                    )
                                ),
                            ::verifySearchCompanionClass
                        )
                    }
                    if (autoPlay == null) {
                        autoPlay = findFirstVerifiedClass(
                            bridge,
                            classLoader,
                            ClassMatcher.create()
                                .superClass(BASE_OPERATION_CLASS)
                                .usingStrings("AutoPlayOperation"),
                            ::verifyOperationClass
                        )
                    }
                    if (playback == null) {
                        playback = findFirstVerifiedClass(
                            bridge,
                            classLoader,
                            ClassMatcher.create()
                                .superClass(BASE_OPERATION_CLASS)
                                .usingStrings("PlaybackControllerOperation"),
                            ::verifyOperationClass
                        )
                    }
                    if (setAudioSource == null) {
                        setAudioSource = findFirstVerifiedClass(
                            bridge,
                            classLoader,
                            ClassMatcher.create()
                                .superClass(BASE_OPERATION_CLASS)
                                .usingStrings("SetAudioSourceOperation"),
                            ::verifyOperationClass
                        )
                    }
                    if (songList == null) {
                        songList = findFirstVerifiedClass(
                            bridge,
                            classLoader,
                            ClassMatcher.create()
                                .superClass(BASE_OPERATION_CLASS)
                                .usingStrings("SongListOperation"),
                            ::verifyOperationClass
                        )
                    }
                    if (musicUtil == null) {
                        musicUtil = findFirstVerifiedClass(
                            bridge,
                            classLoader,
                            ClassMatcher.create()
                                .usingStrings("com.tencent.qqmusic")
                                .methods(
                                    MethodsMatcher.create().add(
                                        MethodMatcher.create().name("isSupportMusicApp").paramCount(1)
                                    )
                                ),
                            ::verifyMusicUtilClass
                        )
                    }
                }
                if (cacheKey.isNotEmpty()) {
                    writeCacheJson(
                        cacheKey = cacheKey,
                        helper = helper?.name,
                        search = search?.name,
                        autoPlay = autoPlay?.name,
                        playback = playback?.name,
                        setAudioSource = setAudioSource?.name,
                        songList = songList?.name,
                        musicUtil = musicUtil?.name
                    )
                }
            }.onFailure { t ->
                logError("DexKit fallback failed for XiaoAi music routing: ${t.message}", t)
            }
        }

        return ResolvedMusicClasses(
            helperClass = helper,
            searchCompanionClass = search,
            autoPlayOpClass = autoPlay,
            playbackOpClass = playback,
            setAudioSourceOpClass = setAudioSource,
            songListOpClass = songList,
            musicUtilClass = musicUtil
        )
    }

    private fun findFirstVerifiedClass(
        bridge: DexKitBridge,
        classLoader: ClassLoader,
        matcher: ClassMatcher,
        verifier: (Class<*>) -> Boolean
    ): Class<*>? {
        val matches = bridge.findClass(FindClass.create().matcher(matcher))
        for (match in matches) {
            val verified = loadAndVerify(classLoader, match.name, verifier)
            if (verified != null) return verified
        }
        return null
    }

    private fun loadAndVerify(
        classLoader: ClassLoader,
        className: String?,
        verifier: (Class<*>) -> Boolean
    ): Class<*>? {
        if (className.isNullOrBlank()) return null
        return runCatching {
            val cls = classLoader.loadClass(className)
            if (verifier(cls)) cls else null
        }.getOrNull()
    }

    private fun verifyHelperClass(clazz: Class<*>): Boolean = runCatching {
        clazz.getDeclaredMethod("getDefaultMusicPackage")
        clazz.getDeclaredMethod("setDefaultMusicPackage", String::class.java)
        clazz.getDeclaredMethod("getDefaultMusicApp")
        clazz.getDeclaredMethod("getInstalledMusicAppItems")
        true
    }.getOrDefault(false)

    private fun verifySearchCompanionClass(clazz: Class<*>): Boolean =
        findBuildRequestJsonMethod(clazz) != null

    private fun inheritsFrom(clazz: Class<*>, targetName: String): Boolean {
        var cur: Class<*>? = clazz.superclass
        while (cur != null && cur != Any::class.java) {
            if (cur.name == targetName) return true
            cur = cur.superclass
        }
        return false
    }

    private fun verifyOperationClass(clazz: Class<*>): Boolean =
        inheritsFrom(clazz, BASE_OPERATION_CLASS) &&
            findOnProcessOpMethod(clazz) != null &&
            clazz.declaredMethods.any { it.name == "getOpName" }

    private fun verifyMusicUtilClass(clazz: Class<*>): Boolean = runCatching {
        val m = clazz.getDeclaredMethod("isSupportMusicApp", String::class.java)
        m.returnType == Boolean::class.javaPrimitiveType
    }.getOrDefault(false)

    private fun readCacheJson(cacheKey: String): JSONObject {
        val file = File(DEXKIT_CACHE_PATH)
        if (!file.exists() || !file.canRead()) return JSONObject()
        return runCatching {
            val json = JSONObject(file.readText(Charsets.UTF_8))
            if (json.optString("key") == cacheKey) json else JSONObject()
        }.getOrDefault(JSONObject())
    }

    private fun writeCacheJson(
        cacheKey: String,
        helper: String?,
        search: String?,
        autoPlay: String?,
        playback: String?,
        setAudioSource: String?,
        songList: String?,
        musicUtil: String?
    ) {
        runCatching {
            val file = File(DEXKIT_CACHE_PATH)
            val tmpFile = File("$DEXKIT_CACHE_PATH.tmp")
            file.parentFile?.mkdirs()
            val payload = JSONObject()
                .put("key", cacheKey)
                .put("helperClass", helper.orEmpty())
                .put("searchCompanionClass", search.orEmpty())
                .put("autoPlayOpClass", autoPlay.orEmpty())
                .put("playbackOpClass", playback.orEmpty())
                .put("setAudioSourceOpClass", setAudioSource.orEmpty())
                .put("songListOpClass", songList.orEmpty())
                .put("musicUtilClass", musicUtil.orEmpty())
                .toString()
            tmpFile.writeText(payload, Charsets.UTF_8)
            if (!tmpFile.renameTo(file)) {
                file.writeText(payload, Charsets.UTF_8)
                tmpFile.delete()
            }
        }
    }

    companion object {
        private const val KEY_MASTER = "xiaoAiMasterEnabled"
        private const val KEY_HIDE_ADS = "xiaoAiHideMusicAds"
        private const val KEY_CUSTOM_SOURCES = "xiaoAiCustomMusicSources"
        private const val KEY_INCLUDE_PACKAGES = "xiaoAiMusicIncludePackages"
        private const val KEY_EXCLUDE_PACKAGES = "xiaoAiMusicExcludePackages"

        private const val SEARCH_CONTEXT_TTL_MS = 20_000L
        private const val SUPPORT_CACHE_TTL_MS = 30_000L

        private const val VIRTUAL_OFFICIAL_MUSIC_PACKAGE = "com.miui.player"
        private const val VIRTUAL_OFFICIAL_VERSION_CODE = 999999
        private const val VIRTUAL_OFFICIAL_VERSION_NAME = "9.9.9"

        private const val OP_PLAY_LOCAL_MUSIC = "AudioPlayer.PlayLocalMusic"
        private const val OP_PLAY_FAVORITES = "AudioPlayer.PlayFavorites"

        private const val MUSIC_SETTING_FRAGMENT_CLASS =
            "com.xiaomi.voiceassistant.settings.MusicSettingActivity\$a"
        private const val SUPPORTED_MUSIC_APP_CLASS =
            "com.xiaomi.voiceassistant.fastjson.music.SupportedMusicApp"
        private const val MUSIC_ITEM_CLASS =
            "com.xiaomi.voiceassistant.fastjson.music.MusicItem"
        private const val APP_ITEM_CLASS =
            "com.xiaomi.ai.api.Application\$AppItem"
        private const val ENGINE_CONTEXT_CONST_CLASS =
            "com.xiaomi.voiceassist.engine.context.d"
        private val MUSIC_PLAY_PROVIDER_CLASSES = listOf(
            "com.xiaomi.voiceassist.mediatool.provider.MusicPlayProvider",
            "com.xiaomi.voiceassistant.mediatool.provider.MusicPlayProvider"
        )
        private val PLAY_RESULT_DTO_CLASSES = listOf(
            "com.xiaomi.voiceassist.mediatool.model.PlayResultDto",
            "com.xiaomi.voiceassistant.mediatool.model.PlayResultDto"
        )
        private const val BASE_OPERATION_CLASS =
            "com.xiaomi.voiceassistant.instruction.base.BaseOperation"

        private const val FAST_PATH_HELPER_CLASS = "zy1.a"
        private const val FAST_PATH_SEARCH_CLASS = "y61.e\$a"
        private const val FAST_PATH_AUTOPLAY_CLASS = "xy1.f"
        private const val FAST_PATH_PLAYBACK_CLASS = "xy1.m"
        private const val FAST_PATH_SET_AUDIO_SOURCE_CLASS = "xy1.n"
        private const val FAST_PATH_SONG_LIST_CLASS = "xy1.q"
        private const val FAST_PATH_UTIL_CLASS = "oz1.j"

        private const val KEY_DEFAULT_MUSIC_PACKAGE_STR = "key_default_music_package"
        private const val LOCAL_MUSIC_SLOGAN = "本地音乐应用"
        private const val DEXKIT_CACHE_PATH =
            "/data/data/com.miui.voiceassist/files/hyper_enhanced_xiaoai_music_dexkit_cache.json"
    }
}
