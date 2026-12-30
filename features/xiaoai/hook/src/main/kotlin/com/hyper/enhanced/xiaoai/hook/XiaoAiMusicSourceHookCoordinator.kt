package com.hyper.enhanced.xiaoai.hook

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.media.session.MediaSessionManager
import android.os.Looper
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.hyper.enhanced.hookkit.DexKitAsyncScanner
import com.hyper.enhanced.hookkit.DexKitCacheBucket
import com.hyper.enhanced.hookkit.DexKitCancellationToken
import com.hyper.enhanced.hookkit.DexKitScanConfig
import com.hyper.enhanced.hookkit.DexKitScanOutcome
import com.hyper.enhanced.hookkit.SafeHookGuard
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
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

internal data class HookInstallSummary(
    val attempted: Int,
    val succeeded: Int,
    val errors: List<String>,
    val asyncResolutionPending: Boolean = false
)

internal class XiaoAiMusicSourceHookCoordinator(
    private val module: XposedModule,
    private val loadConfig: () -> JSONObject,
    private val isEffectiveEnabled: (JSONObject, String, String) -> Boolean,
    private val logInfo: (String) -> Unit,
    private val logError: (String, Throwable?) -> Unit,
    private val traceRecorder: XiaoAiMusicRouteTraceRecorder = XiaoAiMusicRouteTraceRecorder(),
    private val dexKitScanner: DexKitAsyncScanner = DexKitAsyncScanner(
        config = DexKitScanConfig(timeoutMs = DEXKIT_SCAN_TIMEOUT_MS)
    ),
    private val onAsyncSummaryUpdated: ((HookInstallSummary) -> Unit)? = null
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
        val musicUtilClass: Class<*>? = null,
        val musicPlayHelperClass: Class<*>? = null
    ) {
        fun hasMissing(): Boolean =
            helperClass == null ||
                searchCompanionClass == null ||
                autoPlayOpClass == null ||
                playbackOpClass == null ||
                setAudioSourceOpClass == null ||
                songListOpClass == null ||
                musicUtilClass == null ||
                musicPlayHelperClass == null
    }

    private data class SupportCacheEntry(
        val supported: Boolean,
        val configSignature: Int,
        val timestampMs: Long
    )

    private data class TimedBoolean(
        val value: Boolean,
        val timestampMs: Long
    )

    private data class TimedCandidate(
        val candidate: LocalMusicAppCandidate?,
        val timestampMs: Long
    )

    private data class QualifiedAppsCache(
        val configSignature: Int,
        val candidates: List<LocalMusicAppCandidate>,
        val timestampMs: Long
    )

    private data class ParsedPackageSets(
        val configIdentity: Int,
        val includePackages: Set<String>,
        val excludePackages: Set<String>
    )

    private class MethodSlot(val method: Method?)

    private val protectingDefaultReset = ThreadLocal.withInitial { false }
    private val interceptedAutoPlayOps =
        Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap<Any, Boolean>()))
    private val interceptedAuxPlayOps =
        Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap<Any, Boolean>()))
    private val supportAppCache = ConcurrentHashMap<String, SupportCacheEntry>()
    private val inFlightSupportProbes = ConcurrentHashMap.newKeySet<String>()
    private val packageInstalledCache = ConcurrentHashMap<String, TimedBoolean>()
    private val singleAppCache = ConcurrentHashMap<String, TimedCandidate>()
    private val methodCache = ConcurrentHashMap<String, MethodSlot>()
    private val router = XiaoAiUniversalMusicRouter(logInfo = logInfo, logError = logError)

    private val hideAdsHooked = AtomicBoolean(false)
    private val qualifiedHooked = AtomicBoolean(false)
    private val mediaToolHooked = AtomicBoolean(false)
    private val helperHooked = AtomicBoolean(false)
    private val searchHooked = AtomicBoolean(false)
    private val autoPlayHooked = AtomicBoolean(false)
    private val playbackHooked = AtomicBoolean(false)
    private val setAudioSourceHooked = AtomicBoolean(false)
    private val songListHooked = AtomicBoolean(false)
    private val supportHooked = AtomicBoolean(false)
    private val musicPlayHelperHooked = AtomicBoolean(false)
    private val setPlayerSourceViewHooked = AtomicBoolean(false)
    private val settingsRefreshGuardHooked = AtomicBoolean(false)

    private val supportProbeExecutor by lazy {
        Executors.newSingleThreadExecutor { r ->
            Thread(r, "he-xiaoai-support-probe").apply {
                isDaemon = true
                priority = Thread.MIN_PRIORITY
            }
        }
    }

    @Volatile
    private var supportedMusicAppClass: Class<*>? = null

    @Volatile
    private var cachedAppContext: Context? = null

    @Volatile
    private var cachedPackageSets: ParsedPackageSets? = null

    @Volatile
    private var qualifiedAppsCache: QualifiedAppsCache? = null

    @Volatile
    private var getDefaultPkgMethod: Method? = null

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
            val (ok, err) = installHideAdsHook(classLoader)
            if (ok) succeeded++ else if (err != null) errors.add(err)
        }

        var asyncPending = false
        if (customSources) {
            // 1. Unobfuscated MusicSettingActivity$a.getQualifiedAppList
            attempted++
            val (qualifiedOk, qualifiedErr) = installQualifiedAppListHook(classLoader)
            if (qualifiedOk) succeeded++ else if (qualifiedErr != null) errors.add(qualifiedErr)

            // 2. Unobfuscated Channel A: MusicPlayProvider.play(String)
            attempted++
            val (mediaToolOk, mediaToolErr) = installMediaToolHook(classLoader)
            if (mediaToolOk) succeeded++ else if (mediaToolErr != null) errors.add(mediaToolErr)

            // 2b. Best-effort UI echo fix for SetPlayerSourceView (does not degrade unit health on drift)
            installSetPlayerSourceViewHook(classLoader)

            // 3. Fast-path in-memory class resolution ONLY (zero disk I/O, zero DexKit on main thread)
            val fastResolved = resolveFastPathClasses(classLoader)
            val fastSummary = installResolvedClassHooks(
                classLoader = classLoader,
                resolved = fastResolved,
                reportMissingAsError = !fastResolved.hasMissing() || param.applicationInfo.sourceDir == null
            )
            attempted += fastSummary.attempted
            succeeded += fastSummary.succeeded
            errors.addAll(fastSummary.errors)

            // 4. Schedule bounded background cache/DexKit scan ONLY for classes missing from fast path
            if (fastResolved.hasMissing() && param.applicationInfo.sourceDir != null) {
                asyncPending = scheduleBackgroundClassResolution(
                    param = param,
                    fastResolved = fastResolved,
                    baseAttempted = attempted,
                    baseSucceeded = succeeded,
                    baseErrors = errors.toList()
                )
            }
        }

        return HookInstallSummary(
            attempted = attempted,
            succeeded = succeeded,
            errors = errors,
            asyncResolutionPending = asyncPending
        )
    }

    private fun scheduleBackgroundClassResolution(
        param: XposedModuleInterface.PackageReadyParam,
        fastResolved: ResolvedMusicClasses,
        baseAttempted: Int,
        baseSucceeded: Int,
        baseErrors: List<String>
    ): Boolean {
        val sourceDir = param.applicationInfo.sourceDir ?: return false
        val bucketKey = DexKitCacheBucket.bucketId(
            PKG_XIAOAI,
            sourceDir.hashCode().toUInt().toString(16)
        )
        val outcome = dexKitScanner.resolveOrScanAsync(
            bucketKey = bucketKey,
            timeoutMs = DEXKIT_SCAN_TIMEOUT_MS,
            fastCacheLookup = null,
            scanAction = { token ->
                resolveMissingClassesInBackground(param, fastResolved, token)
            },
            onAsyncComplete = { asyncOutcome ->
                when (asyncOutcome) {
                    is DexKitScanOutcome.Scanned -> {
                        val merged = asyncOutcome.value
                        val delta = installResolvedClassHooks(
                            classLoader = param.classLoader,
                            resolved = merged,
                            reportMissingAsError = true
                        )
                        val totalAttempted = baseAttempted + delta.attempted
                        val totalSucceeded = baseSucceeded + delta.succeeded
                        val totalErrors = ArrayList<String>(baseErrors.size + delta.errors.size).apply {
                            addAll(baseErrors)
                            addAll(delta.errors)
                        }
                        logInfo(
                            "XiaoAi async DexKit resolution finished in ${asyncOutcome.elapsedMs}ms " +
                                "(delta=${delta.succeeded}/${delta.attempted})"
                        )
                        onAsyncSummaryUpdated?.invoke(
                            HookInstallSummary(
                                attempted = totalAttempted,
                                succeeded = totalSucceeded,
                                errors = totalErrors,
                                asyncResolutionPending = false
                            )
                        )
                    }
                    is DexKitScanOutcome.CacheHit -> {
                        val delta = installResolvedClassHooks(
                            classLoader = param.classLoader,
                            resolved = asyncOutcome.value,
                            reportMissingAsError = true
                        )
                        onAsyncSummaryUpdated?.invoke(
                            HookInstallSummary(
                                attempted = baseAttempted + delta.attempted,
                                succeeded = baseSucceeded + delta.succeeded,
                                errors = baseErrors + delta.errors,
                                asyncResolutionPending = false
                            )
                        )
                    }
                    is DexKitScanOutcome.TimedOut -> {
                        val msg = "小爱 DexKit 后台扫描超时（${asyncOutcome.timeoutMs}ms），已安全退避"
                        logError(msg, null)
                        onAsyncSummaryUpdated?.invoke(
                            HookInstallSummary(
                                attempted = baseAttempted + countUninstalledGroups(),
                                succeeded = baseSucceeded,
                                errors = baseErrors + msg,
                                asyncResolutionPending = false
                            )
                        )
                    }
                    is DexKitScanOutcome.Failed -> {
                        val msg = "小爱 DexKit 后台扫描失败：${asyncOutcome.error.message ?: asyncOutcome.error.javaClass.simpleName}"
                        logError(msg, asyncOutcome.error)
                        onAsyncSummaryUpdated?.invoke(
                            HookInstallSummary(
                                attempted = baseAttempted + countUninstalledGroups(),
                                succeeded = baseSucceeded,
                                errors = baseErrors + msg,
                                asyncResolutionPending = false
                            )
                        )
                    }
                    is DexKitScanOutcome.BackedOff,
                    is DexKitScanOutcome.Cancelled,
                    is DexKitScanOutcome.InFlight,
                    is DexKitScanOutcome.Scheduled -> Unit
                }
            }
        )
        return when (outcome) {
            is DexKitScanOutcome.Scheduled, is DexKitScanOutcome.InFlight -> {
                logInfo("XiaoAi fast-path had missing obfuscated classes; scheduled async bounded DexKit scan ($bucketKey)")
                true
            }
            is DexKitScanOutcome.BackedOff -> {
                logInfo("XiaoAi DexKit scan currently backed off (${outcome.retryAfterMs}ms remaining)")
                false
            }
            else -> false
        }
    }

    private fun countUninstalledGroups(): Int {
        var missing = 0
        if (!helperHooked.get()) missing++
        if (!autoPlayHooked.get()) missing++
        if (!playbackHooked.get()) missing++
        if (!setAudioSourceHooked.get()) missing++
        if (!songListHooked.get()) missing++
        if (!supportHooked.get()) missing++
        if (!musicPlayHelperHooked.get()) missing++
        return missing
    }

    private fun installHideAdsHook(classLoader: ClassLoader): Pair<Boolean, String?> {
        if (hideAdsHooked.get()) return true to null
        return runCatching {
            val fragClass = classLoader.loadClass(MUSIC_SETTING_FRAGMENT_CLASS)
            val method = fragClass.getDeclaredMethod("getUnqualifiedAppList")
            if (hideAdsHooked.compareAndSet(false, true)) {
                module.hook(method).intercept { chain ->
                    SafeHookGuard.guardCall(
                        unitId = GUARD_UNIT_ID,
                        tag = TAG,
                        actionName = "XiaoAi.getUnqualifiedAppList",
                        bypass = { chain.proceed() }
                    ) {
                        if (!isEffectiveEnabled(loadConfig(), KEY_MASTER, KEY_HIDE_ADS)) {
                            return@guardCall chain.proceed()
                        }
                        ArrayList<Any>()
                    }
                }
                logInfo("Hooked MusicSettingActivity\$a.getUnqualifiedAppList")
            }
            installSettingsRefreshResetGuardHook(fragClass)
            true to null
        }.getOrElse { t ->
            val msg = "隐藏推广失败：${t.message ?: t.javaClass.simpleName}"
            logError(msg, t)
            false to msg
        }
    }

    private fun installQualifiedAppListHook(classLoader: ClassLoader): Pair<Boolean, String?> {
        if (qualifiedHooked.get()) return true to null
        return runCatching {
            val fragClass = classLoader.loadClass(MUSIC_SETTING_FRAGMENT_CLASS)
            val method = fragClass.getDeclaredMethod("getQualifiedAppList")
            if (qualifiedHooked.compareAndSet(false, true)) {
                module.hook(method).intercept { chain ->
                    SafeHookGuard.guardCall(
                        unitId = GUARD_UNIT_ID,
                        tag = TAG,
                        actionName = "XiaoAi.getQualifiedAppList",
                        bypass = { chain.proceed() }
                    ) {
                        val original = chain.proceed()
                        val liveCfg = loadConfig()
                        if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                            return@guardCall original
                        }
                        @Suppress("UNCHECKED_CAST")
                        val list = (original as? MutableList<Any>) ?: return@guardCall original
                        val ctx = resolveContextFromFragment(chain.thisObject) ?: resolveApplicationContext()
                            ?: return@guardCall original
                        val appClass = ensureSupportedMusicAppClass(classLoader) ?: return@guardCall original
                        val pkgSets = readPackageSetsCached(liveCfg)
                        val existingPkgs = extractExistingPackageNames(list, appClass)
                        val candidates = scanEffectiveCustomMusicAppsCached(
                            ctx = ctx,
                            includePkgs = pkgSets.includePackages,
                            excludePkgs = pkgSets.excludePackages
                        )
                        for (candidate in candidates) {
                            if (candidate.packageName in existingPkgs) continue
                            val entity = buildSupportedMusicApp(appClass, ctx, candidate) ?: continue
                            list.add(entity)
                            existingPkgs.add(candidate.packageName)
                        }
                        val defaultPkg = readCurrentDefaultMusicPackage()
                        if (isCustomPackageAllowed(liveCfg, defaultPkg) &&
                            defaultPkg !in existingPkgs &&
                            isPackageInstalledCached(ctx, defaultPkg!!)
                        ) {
                            val fallbackCandidate = loadSingleCustomAppCached(ctx, defaultPkg)
                            val fallbackEntity = fallbackCandidate?.let {
                                buildSupportedMusicApp(appClass, ctx, it)
                            }
                            if (fallbackEntity != null) {
                                list.add(fallbackEntity)
                                existingPkgs.add(defaultPkg)
                            }
                        }
                        list
                    }
                }
                logInfo("Hooked MusicSettingActivity\$a.getQualifiedAppList")
            }
            installSettingsRefreshResetGuardHook(fragClass)
            true to null
        }.getOrElse { t ->
            val msg = "扩展播放源列表失败：${t.message ?: t.javaClass.simpleName}"
            logError(msg, t)
            false to msg
        }
    }

    private fun installSettingsRefreshResetGuardHook(fragClass: Class<*>) {
        if (settingsRefreshGuardHooked.get()) return
        runCatching {
            val refreshMethod = fragClass.declaredMethods.firstOrNull { m ->
                m.name == "k0" && m.parameterTypes.isEmpty() && m.returnType == Void.TYPE
            }?.apply { isAccessible = true } ?: return
            if (settingsRefreshGuardHooked.compareAndSet(false, true)) {
                module.hook(refreshMethod).intercept { chain ->
                    val liveCfg = runCatching { loadConfig() }.getOrNull()
                    val shouldProtect = if (liveCfg != null && isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                        runCatching {
                            val defaultPkg = readCurrentDefaultMusicPackage()
                            if (isCustomPackageAllowed(liveCfg, defaultPkg)) {
                                val ctx = resolveContextFromFragment(chain.thisObject)
                                    ?: resolveApplicationContext()
                                ctx != null && isPackageInstalledCached(ctx, defaultPkg!!)
                            } else {
                                false
                            }
                        }.getOrDefault(false)
                    } else {
                        false
                    }
                    val prev = protectingDefaultReset.get() == true
                    if (shouldProtect) {
                        protectingDefaultReset.set(true)
                    }
                    val res = try {
                        chain.proceed()
                    } finally {
                        if (shouldProtect) {
                            if (prev) {
                                protectingDefaultReset.set(true)
                            } else {
                                protectingDefaultReset.remove()
                            }
                        }
                    }
                    if (liveCfg != null && isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_HIDE_ADS)) {
                        runCatching {
                            hideOptionalMusicCategory(chain.thisObject)
                        }.onFailure { t ->
                            logError("Failed to hide pc_to_install_apps outer category: ${t.message}", t)
                        }
                    }
                    res
                }
                logInfo("Hooked MusicSettingActivity\$a.k0 (anti-reset guard + ad category hide)")
            }
        }.onFailure { t ->
            logError("Optional MusicSettingActivity\$a.k0 guard hook failed: ${t.message}", t)
        }
    }

    private fun hideOptionalMusicCategory(fragment: Any?) {
        fragment ?: return
        val pref = runCatching {
            val field = fragment.javaClass.getDeclaredField("y1").apply { isAccessible = true }
            field.get(fragment)
        }.getOrNull() ?: runCatching {
            val findMethod = findMethodInHierarchy(fragment.javaClass, "findPreference", CharSequence::class.java)
            findMethod?.invoke(fragment, "pc_to_install_apps")
        }.getOrNull() ?: return

        try {
            findMethodInHierarchy(pref.javaClass, "setVisible", Boolean::class.javaPrimitiveType!!)
                ?.invoke(pref, false)
        } catch (_: Throwable) {
        }
        val parent = runCatching {
            findMethodInHierarchy(pref.javaClass, "getParent")?.invoke(pref)
        }.getOrNull() ?: return
        val parentName = parent.javaClass.name
        if (parentName.contains("PreferenceCategory") && !parentName.contains("PreferenceScreen")) {
            try {
                findMethodInHierarchy(parent.javaClass, "setVisible", Boolean::class.javaPrimitiveType!!)
                    ?.invoke(parent, false)
            } catch (_: Throwable) {
            }
        }
    }

    private fun installSetPlayerSourceViewHook(classLoader: ClassLoader) {
        if (setPlayerSourceViewHooked.get()) return
        runCatching {
            val viewCls = classLoader.loadClass(SET_PLAYER_SOURCE_VIEW_CLASS)
            val initMethod = viewCls.declaredMethods.firstOrNull { m ->
                m.name == "b" &&
                    m.parameterTypes.size == 1 &&
                    m.parameterTypes[0] == Context::class.java &&
                    m.returnType == Void.TYPE
            }?.apply { isAccessible = true } ?: return
            if (setPlayerSourceViewHooked.compareAndSet(false, true)) {
                module.hook(initMethod).intercept { chain ->
                    val res = chain.proceed()
                    SafeHookGuard.guardCall(
                        unitId = GUARD_UNIT_ID,
                        tag = TAG,
                        actionName = "XiaoAi.SetPlayerSourceView.bind",
                        bypass = { res }
                    ) {
                        val liveCfg = loadConfig()
                        if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                            return@guardCall res
                        }
                        val defaultPkg = readCurrentDefaultMusicPackage()
                            ?: return@guardCall res
                        if (!isCustomPackageAllowed(liveCfg, defaultPkg)) {
                            return@guardCall res
                        }
                        val rootView = chain.thisObject as? View ?: return@guardCall res
                        val viewCtx = (chain.getArg(0) as? Context) ?: rootView.context ?: return@guardCall res
                        if (!isPackageInstalledCached(viewCtx, defaultPkg)) {
                            return@guardCall res
                        }
                        val candidate = loadSingleCustomAppCached(viewCtx, defaultPkg)
                            ?: return@guardCall res
                        val resObj = viewCtx.resources
                        val resPkg = viewCtx.packageName
                        val iconId = resObj.getIdentifier("ivSetSource", "id", resPkg)
                        val nameId = resObj.getIdentifier("tvApp", "id", resPkg)
                        val sloganId = resObj.getIdentifier("tvSlogan", "id", resPkg)
                        if (iconId != 0) {
                            val iv = rootView.findViewById<ImageView>(iconId)
                            val iconDrawable = runCatching {
                                viewCtx.packageManager.getApplicationIcon(defaultPkg)
                            }.getOrNull()
                            if (iv != null && iconDrawable != null) {
                                iv.setImageDrawable(iconDrawable)
                            }
                        }
                        if (nameId != 0) {
                            rootView.findViewById<TextView>(nameId)?.text = candidate.label
                        }
                        if (sloganId != 0) {
                            rootView.findViewById<TextView>(sloganId)?.text = LOCAL_MUSIC_SLOGAN
                        }
                        res
                    }
                }
                logInfo("Hooked SetPlayerSourceView.b (custom music echo)")
            }
        }.onFailure { t ->
            logError("Optional SetPlayerSourceView hook failed: ${t.message}", t)
        }
    }

    private fun installMediaToolHook(classLoader: ClassLoader): Pair<Boolean, String?> {
        if (mediaToolHooked.get()) return true to null
        return runCatching {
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

            if (mediaToolHooked.compareAndSet(false, true)) {
                module.hook(playMethod).intercept { chain ->
                    SafeHookGuard.guardCall(
                        unitId = GUARD_UNIT_ID,
                        tag = TAG,
                        actionName = "XiaoAi.MusicPlayProvider.play",
                        bypass = { chain.proceed() }
                    ) {
                        val liveCfg = loadConfig()
                        if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                            return@guardCall chain.proceed()
                        }
                        val ctx = resolveApplicationContext() ?: return@guardCall chain.proceed()
                        val defaultPkg = readCurrentDefaultMusicPackage()
                            ?: return@guardCall chain.proceed()
                        if (!isCustomPackageAllowed(liveCfg, defaultPkg) ||
                            !isPackageInstalledCached(ctx, defaultPkg)
                        ) {
                            return@guardCall chain.proceed()
                        }
                        val instructionJson = chain.getArg(0) as? String ?: return@guardCall chain.proceed()
                        val parsed = XiaoAiMusicQueryExtractor.parseMusicPlayInstructionJson(instructionJson)
                            ?: return@guardCall chain.proceed()
                        val recentSearch = getFreshSearchContext()
                        val reqInstalled = parsed.requestedPackage.isNotBlank() &&
                            isPackageInstalledCached(ctx, parsed.requestedPackage)
                        val shouldRedirect = XiaoAiMusicQueryExtractor.shouldRedirectToCustomApp(
                            requestedPkg = parsed.requestedPackage,
                            defaultCustomPkg = defaultPkg,
                            isRequestedPkgInstalled = reqInstalled,
                            explicitCpSpecified = recentSearch?.explicitCpSpecified == true
                        )
                        if (!shouldRedirect) {
                            return@guardCall chain.proceed()
                        }
                        val merged = mergeWithSearchContext(parsed, recentSearch?.request)
                        val dispatched = runCatching {
                            router.playQuery(ctx, defaultPkg, merged)
                        }.getOrDefault(false)
                        if (dispatched) {
                            traceRecorder.recordHit(
                                channel = XiaoAiMusicRouteTraceRecorder.CHANNEL_LLM_MEDIA_TOOL,
                                targetPackage = defaultPkg,
                                request = merged,
                                reason = "redirect_llm_media_tool"
                            )
                            val dto = runCatching { successMethod.invoke(companionObj) }.getOrNull()
                            if (dto != null) return@guardCall dto
                        }
                        chain.proceed()
                    }
                }
                logInfo("Hooked ${providerClass.name}.play (dto=${resultDtoClass.name})")
            }
            true to null
        }.getOrElse { t ->
            val msg = "大模型播放路由失败：${t.message ?: t.javaClass.simpleName}"
            logError(msg, t)
            false to msg
        }
    }

    private fun installResolvedClassHooks(
        classLoader: ClassLoader,
        resolved: ResolvedMusicClasses,
        reportMissingAsError: Boolean
    ): HookInstallSummary {
        var attempted = 0
        var succeeded = 0
        val errors = ArrayList<String>()

        resolved.helperClass?.let { helperCls ->
            if (getDefaultPkgMethod == null) {
                getDefaultPkgMethod = runCatching {
                    helperCls.getDeclaredMethod("getDefaultMusicPackage").apply { isAccessible = true }
                }.getOrNull()
            }
        }

        // Helper class (display echo + anti-reset)
        if (!helperHooked.get() && (resolved.helperClass != null || reportMissingAsError)) {
            attempted++
            val ok = runCatching {
                val cls = resolved.helperClass ?: throw IllegalStateException("未定位到音乐源配置管理类")
                val getDefaultPkg = getDefaultPkgMethod
                    ?: throw IllegalStateException("未定位到 getDefaultMusicPackage")
                val setDefaultPkgMethod = cls.getDeclaredMethod("setDefaultMusicPackage", String::class.java)
                    .apply { isAccessible = true }
                val getDefaultAppMethod = cls.getDeclaredMethod("getDefaultMusicApp")
                    .apply { isAccessible = true }
                val getInstalledItemsMethod = cls.getDeclaredMethod("getInstalledMusicAppItems")
                    .apply { isAccessible = true }

                if (helperHooked.compareAndSet(false, true)) {
                    module.hook(getDefaultAppMethod).intercept { chain ->
                        SafeHookGuard.guardCall(
                            unitId = GUARD_UNIT_ID,
                            tag = TAG,
                            actionName = "XiaoAi.getDefaultMusicApp",
                            bypass = { chain.proceed() }
                        ) {
                            val liveCfg = loadConfig()
                            if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                                return@guardCall chain.proceed()
                            }
                            val defaultPkg = runCatching { getDefaultPkg.invoke(null) as? String }.getOrNull()
                            if (!isCustomPackageAllowed(liveCfg, defaultPkg)) {
                                return@guardCall chain.proceed()
                            }
                            val ctx = resolveApplicationContext() ?: return@guardCall chain.proceed()
                            val appClass = ensureSupportedMusicAppClass(classLoader) ?: return@guardCall chain.proceed()
                            val candidate = loadSingleCustomAppCached(ctx, defaultPkg!!)
                                ?: return@guardCall chain.proceed()
                            buildSupportedMusicApp(appClass, ctx, candidate) ?: chain.proceed()
                        }
                    }

                    module.hook(getInstalledItemsMethod).intercept { chain ->
                        SafeHookGuard.guardCall(
                            unitId = GUARD_UNIT_ID,
                            tag = TAG,
                            actionName = "XiaoAi.getInstalledMusicAppItems",
                            bypass = { chain.proceed() }
                        ) {
                            val liveCfg = loadConfig()
                            if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                                return@guardCall chain.proceed()
                            }
                            val defaultPkg = runCatching { getDefaultPkg.invoke(null) as? String }.getOrNull()
                            val shouldProtect = if (isCustomPackageAllowed(liveCfg, defaultPkg)) {
                                val ctx = resolveApplicationContext()
                                ctx != null && isPackageInstalledCached(ctx, defaultPkg!!)
                            } else {
                                false
                            }
                            if (!shouldProtect) {
                                return@guardCall chain.proceed()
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
                }
            }.onFailure { t ->
                val msg = "播放源回显与防重置失败：${t.message ?: t.javaClass.simpleName}"
                errors.add(msg)
                logError(msg, t)
            }.isSuccess
            if (ok) succeeded++
        }

        // Optional search helper hooks
        if (!searchHooked.get() && resolved.searchCompanionClass != null) {
            val searchCls = resolved.searchCompanionClass
            if (searchHooked.compareAndSet(false, true)) {
                runCatching {
                    val buildReq = findBuildRequestJsonMethod(searchCls) ?: return@runCatching
                    module.hook(buildReq).intercept { chain ->
                        SafeHookGuard.guardCall(
                            unitId = GUARD_UNIT_ID,
                            tag = TAG,
                            actionName = "XiaoAi.buildRequestJson",
                            bypass = { chain.proceed() }
                        ) {
                            if (isEffectiveEnabled(loadConfig(), KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                                val query = chain.getArg(0) as? String
                                val song = chain.getArg(1) as? String
                                val artist = chain.getArg(2) as? String
                                val album = chain.getArg(3) as? String
                                val keyword = chain.getArg(4) as? String
                                val tag = chain.getArg(5) as? String
                                val specifiedCp = chain.getArg(6) as? String
                                val defaultPkg = readCurrentDefaultMusicPackage()
                                val defaultLabel = if (XiaoAiMusicSourcePolicy.isCustomMusicPackage(defaultPkg)) {
                                    resolveApplicationContext()?.let { ctx ->
                                        loadSingleCustomAppCached(ctx, defaultPkg!!)?.label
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
                        SafeHookGuard.guardCall(
                            unitId = GUARD_UNIT_ID,
                            tag = TAG,
                            actionName = "XiaoAi.MusicSearch.search",
                            bypass = { chain.proceed() }
                        ) {
                            val original = chain.proceed() as? String
                            val liveCfg = loadConfig()
                            if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                                return@guardCall original
                            }
                            val recent = getFreshSearchContext() ?: return@guardCall original
                            if (recent.explicitCpSpecified || !recent.request.hasSearchIntent()) {
                                return@guardCall original
                            }
                            val ctx = resolveApplicationContext() ?: return@guardCall original
                            val defaultPkg = readCurrentDefaultMusicPackage()
                                ?: return@guardCall original
                            if (!isCustomPackageAllowed(liveCfg, defaultPkg) ||
                                !isPackageInstalledCached(ctx, defaultPkg)
                            ) {
                                return@guardCall original
                            }
                            XiaoAiMusicQueryExtractor.ensurePlayInstructionInSearchResponse(
                                responseJson = original,
                                defaultCustomPkg = defaultPkg,
                                fallbackRequest = recent.request
                            )
                        }
                    }
                    logInfo("Hooked ${outerSearchCls.name}.search")
                }.onFailure { t ->
                    logError("Optional search response fallback hook failed: ${t.message}", t)
                }
            }
        }

        // Channel B: Classic AutoPlayOperation
        if (!autoPlayHooked.get() && (resolved.autoPlayOpClass != null || reportMissingAsError)) {
            attempted++
            val ok = runCatching {
                val opClass = resolved.autoPlayOpClass
                    ?: throw IllegalStateException("未定位到 AutoPlayOperation")
                val onProcessMethod = findOnProcessOpMethod(opClass)
                    ?: throw IllegalStateException("未定位到 AutoPlayOperation.onProcessOp")

                if (autoPlayHooked.compareAndSet(false, true)) {
                    findOnCreateOpMethod(opClass)?.let { onCreateMethod ->
                        module.hook(onCreateMethod).intercept { chain ->
                            SafeHookGuard.guardCall(
                                unitId = GUARD_UNIT_ID,
                                tag = TAG,
                                actionName = "XiaoAi.AutoPlay.onCreateOp",
                                bypass = { chain.proceed() }
                            ) {
                                val liveCfg = loadConfig()
                                if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                                    return@guardCall chain.proceed()
                                }
                                val ctx = resolveApplicationContext() ?: return@guardCall chain.proceed()
                                val defaultPkg = readCurrentDefaultMusicPackage()
                                    ?: return@guardCall chain.proceed()
                                if (!isCustomPackageAllowed(liveCfg, defaultPkg) ||
                                    !isPackageInstalledCached(ctx, defaultPkg)
                                ) {
                                    return@guardCall chain.proceed()
                                }
                                val opObj = chain.thisObject ?: return@guardCall chain.proceed()
                                val requestedPkg = extractRequestedPackageFromAutoPlayOp(opObj)
                                val reqInstalled = requestedPkg.isNotBlank() && isPackageInstalledCached(ctx, requestedPkg)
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
                                    interceptedAutoPlayOps.add(opObj)
                                    return@guardCall null
                                }
                                chain.proceed()
                            }
                        }
                        logInfo("Hooked ${opClass.name}.onCreateOp (AutoPlay)")
                    }

                    module.hook(onProcessMethod).intercept { chain ->
                        SafeHookGuard.guardCall(
                            unitId = GUARD_UNIT_ID,
                            tag = TAG,
                            actionName = "XiaoAi.AutoPlay.onProcessOp",
                            bypass = { chain.proceed() }
                        ) {
                            val liveCfg = loadConfig()
                            val opObj = chain.thisObject ?: return@guardCall chain.proceed()
                            val preIntercepted = interceptedAutoPlayOps.remove(opObj)
                            if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                                return@guardCall chain.proceed()
                            }
                            val ctx = resolveApplicationContext() ?: return@guardCall chain.proceed()
                            val defaultPkg = readCurrentDefaultMusicPackage()
                                ?: return@guardCall chain.proceed()
                            if (!isCustomPackageAllowed(liveCfg, defaultPkg) ||
                                !isPackageInstalledCached(ctx, defaultPkg)
                            ) {
                                return@guardCall chain.proceed()
                            }
                            val requestedPkg = extractRequestedPackageFromAutoPlayOp(opObj)
                            if (!preIntercepted) {
                                val reqInstalled = requestedPkg.isNotBlank() && isPackageInstalledCached(ctx, requestedPkg)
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
                                    return@guardCall chain.proceed()
                                }
                            }
                            val opRequest = extractMusicRequestFromAutoPlayOp(opObj, requestedPkg)
                            val dispatched = runCatching {
                                router.playQuery(ctx, defaultPkg, opRequest)
                            }.getOrDefault(false)
                            if (dispatched) {
                                traceRecorder.recordHit(
                                    channel = XiaoAiMusicRouteTraceRecorder.CHANNEL_CLASSIC_AUTO_PLAY,
                                    targetPackage = defaultPkg,
                                    request = opRequest,
                                    reason = "redirect_classic_autoplay"
                                )
                                notifyPlayingInFullDuplex(classLoader)
                                notifyOperationSuccess(opObj)
                                return@guardCall true
                            }
                            chain.proceed()
                        }
                    }
                    logInfo("Hooked ${opClass.name}.onProcessOp (AutoPlay)")
                }
            }.onFailure { t ->
                val msg = "经典点歌路由失败：${t.message ?: t.javaClass.simpleName}"
                errors.add(msg)
                logError(msg, t)
            }.isSuccess
            if (ok) succeeded++
        }

        // Channel C: PlaybackControllerOperation
        if (!playbackHooked.get() && (resolved.playbackOpClass != null || reportMissingAsError)) {
            attempted++
            val ok = runCatching {
                val opClass = resolved.playbackOpClass
                    ?: throw IllegalStateException("未定位到 PlaybackControllerOperation")
                val onProcessMethod = findOnProcessOpMethod(opClass)
                    ?: throw IllegalStateException("未定位到 PlaybackControllerOperation.onProcessOp")

                if (playbackHooked.compareAndSet(false, true)) {
                    module.hook(onProcessMethod).intercept { chain ->
                        SafeHookGuard.guardCall(
                            unitId = GUARD_UNIT_ID,
                            tag = TAG,
                            actionName = "XiaoAi.PlaybackController.onProcessOp",
                            bypass = { chain.proceed() }
                        ) {
                            val liveCfg = loadConfig()
                            if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                                return@guardCall chain.proceed()
                            }
                            val opObj = chain.thisObject ?: return@guardCall chain.proceed()
                            val fullName = readOperationInstructionFullName(opObj)
                            if (fullName != "PlaybackController.Play" && fullName != "PlaybackController.ContinuePlaying") {
                                return@guardCall chain.proceed()
                            }
                            val ctx = resolveApplicationContext() ?: return@guardCall chain.proceed()
                            val hasActiveSession = runCatching {
                                val msm = ctx.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
                                msm != null && !msm.getActiveSessions(null).isNullOrEmpty()
                            }.getOrDefault(false)
                            if (hasActiveSession || isBuiltinAudioPlayerInited(classLoader)) {
                                return@guardCall chain.proceed()
                            }
                            val defaultPkg = readCurrentDefaultMusicPackage()
                                ?: return@guardCall chain.proceed()
                            if (!isCustomPackageAllowed(liveCfg, defaultPkg) ||
                                !isPackageInstalledCached(ctx, defaultPkg)
                            ) {
                                return@guardCall chain.proceed()
                            }
                            val dispatched = runCatching {
                                router.resumeOrStart(ctx, defaultPkg)
                            }.getOrDefault(false)
                            if (dispatched) {
                                traceRecorder.recordHit(
                                    channel = XiaoAiMusicRouteTraceRecorder.CHANNEL_PLAYBACK_CONTROLLER,
                                    targetPackage = defaultPkg,
                                    request = null,
                                    reason = "wake_playback_controller"
                                )
                                notifyPlayingInFullDuplex(classLoader)
                                notifyOperationSuccess(opObj)
                                return@guardCall true
                            }
                            chain.proceed()
                        }
                    }
                    logInfo("Hooked ${opClass.name}.onProcessOp (PlaybackController)")
                }
            }.onFailure { t ->
                val msg = "播控唤醒路由失败：${t.message ?: t.javaClass.simpleName}"
                errors.add(msg)
                logError(msg, t)
            }.isSuccess
            if (ok) succeeded++
        }

        // Channel D: SetAudioSourceOperation
        if (!setAudioSourceHooked.get() && (resolved.setAudioSourceOpClass != null || reportMissingAsError)) {
            attempted++
            val ok = runCatching {
                val opClass = resolved.setAudioSourceOpClass
                    ?: throw IllegalStateException("未定位到 SetAudioSourceOperation")
                val onProcessMethod = findOnProcessOpMethod(opClass)
                    ?: throw IllegalStateException("未定位到 SetAudioSourceOperation.onProcessOp")

                if (setAudioSourceHooked.compareAndSet(false, true)) {
                    findOnCreateOpMethod(opClass)?.let { onCreateMethod ->
                        module.hook(onCreateMethod).intercept { chain ->
                            SafeHookGuard.guardCall(
                                unitId = GUARD_UNIT_ID,
                                tag = TAG,
                                actionName = "XiaoAi.SetAudioSource.onCreateOp",
                                bypass = { chain.proceed() }
                            ) {
                                val liveCfg = loadConfig()
                                if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                                    return@guardCall chain.proceed()
                                }
                                val opObj = chain.thisObject ?: return@guardCall chain.proceed()
                                if (!isLocalAudioSourceOp(opObj)) {
                                    return@guardCall chain.proceed()
                                }
                                val ctx = resolveApplicationContext() ?: return@guardCall chain.proceed()
                                val defaultPkg = readCurrentDefaultMusicPackage()
                                    ?: return@guardCall chain.proceed()
                                if (!isCustomPackageAllowed(liveCfg, defaultPkg) ||
                                    !isPackageInstalledCached(ctx, defaultPkg)
                                ) {
                                    return@guardCall chain.proceed()
                                }
                                interceptedAuxPlayOps.add(opObj)
                                null
                            }
                        }
                        logInfo("Hooked ${opClass.name}.onCreateOp (SetAudioSource)")
                    }

                    module.hook(onProcessMethod).intercept { chain ->
                        SafeHookGuard.guardCall(
                            unitId = GUARD_UNIT_ID,
                            tag = TAG,
                            actionName = "XiaoAi.SetAudioSource.onProcessOp",
                            bypass = { chain.proceed() }
                        ) {
                            val liveCfg = loadConfig()
                            val opObj = chain.thisObject ?: return@guardCall chain.proceed()
                            val preIntercepted = interceptedAuxPlayOps.remove(opObj)
                            if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                                return@guardCall chain.proceed()
                            }
                            if (!preIntercepted && !isLocalAudioSourceOp(opObj)) {
                                return@guardCall chain.proceed()
                            }
                            val ctx = resolveApplicationContext() ?: return@guardCall chain.proceed()
                            val defaultPkg = readCurrentDefaultMusicPackage()
                                ?: return@guardCall chain.proceed()
                            if (!isCustomPackageAllowed(liveCfg, defaultPkg) ||
                                !isPackageInstalledCached(ctx, defaultPkg)
                            ) {
                                return@guardCall chain.proceed()
                            }
                            val dispatched = runCatching {
                                router.resumeOrStart(ctx, defaultPkg)
                            }.getOrDefault(false)
                            if (dispatched) {
                                traceRecorder.recordHit(
                                    channel = XiaoAiMusicRouteTraceRecorder.CHANNEL_SET_AUDIO_SOURCE,
                                    targetPackage = defaultPkg,
                                    request = null,
                                    reason = "redirect_local_audio_source"
                                )
                                notifyPlayingInFullDuplex(classLoader)
                                notifyOperationSuccess(opObj)
                                return@guardCall true
                            }
                            chain.proceed()
                        }
                    }
                    logInfo("Hooked ${opClass.name}.onProcessOp (SetAudioSource)")
                }
            }.onFailure { t ->
                val msg = "本地音源切换路由失败：${t.message ?: t.javaClass.simpleName}"
                errors.add(msg)
                logError(msg, t)
            }.isSuccess
            if (ok) succeeded++
        }

        // Channel E: SongListOperation
        if (!songListHooked.get() && (resolved.songListOpClass != null || reportMissingAsError)) {
            attempted++
            val ok = runCatching {
                val opClass = resolved.songListOpClass
                    ?: throw IllegalStateException("未定位到 SongListOperation")
                val onProcessMethod = findOnProcessOpMethod(opClass)
                    ?: throw IllegalStateException("未定位到 SongListOperation.onProcessOp")

                if (songListHooked.compareAndSet(false, true)) {
                    findOnCreateOpMethod(opClass)?.let { onCreateMethod ->
                        module.hook(onCreateMethod).intercept { chain ->
                            SafeHookGuard.guardCall(
                                unitId = GUARD_UNIT_ID,
                                tag = TAG,
                                actionName = "XiaoAi.SongList.onCreateOp",
                                bypass = { chain.proceed() }
                            ) {
                                val liveCfg = loadConfig()
                                if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                                    return@guardCall chain.proceed()
                                }
                                val opObj = chain.thisObject ?: return@guardCall chain.proceed()
                                val fullName = readOperationInstructionFullName(opObj)
                                if (fullName != OP_PLAY_LOCAL_MUSIC && fullName != OP_PLAY_FAVORITES) {
                                    return@guardCall chain.proceed()
                                }
                                val ctx = resolveApplicationContext() ?: return@guardCall chain.proceed()
                                val defaultPkg = readCurrentDefaultMusicPackage()
                                    ?: return@guardCall chain.proceed()
                                if (!isCustomPackageAllowed(liveCfg, defaultPkg) ||
                                    !isPackageInstalledCached(ctx, defaultPkg)
                                ) {
                                    return@guardCall chain.proceed()
                                }
                                val requestedPkg = extractRequestedPackageFromSongListOp(opObj, fullName)
                                val reqInstalled = requestedPkg.isNotBlank() && isPackageInstalledCached(ctx, requestedPkg)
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
                                    return@guardCall null
                                }
                                chain.proceed()
                            }
                        }
                        logInfo("Hooked ${opClass.name}.onCreateOp (SongList)")
                    }

                    module.hook(onProcessMethod).intercept { chain ->
                        SafeHookGuard.guardCall(
                            unitId = GUARD_UNIT_ID,
                            tag = TAG,
                            actionName = "XiaoAi.SongList.onProcessOp",
                            bypass = { chain.proceed() }
                        ) {
                            val liveCfg = loadConfig()
                            val opObj = chain.thisObject ?: return@guardCall chain.proceed()
                            val preIntercepted = interceptedAuxPlayOps.remove(opObj)
                            if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                                return@guardCall chain.proceed()
                            }
                            val fullName = readOperationInstructionFullName(opObj)
                            if (fullName != OP_PLAY_LOCAL_MUSIC && fullName != OP_PLAY_FAVORITES) {
                                return@guardCall chain.proceed()
                            }
                            val ctx = resolveApplicationContext() ?: return@guardCall chain.proceed()
                            val defaultPkg = readCurrentDefaultMusicPackage()
                                ?: return@guardCall chain.proceed()
                            if (!isCustomPackageAllowed(liveCfg, defaultPkg) ||
                                !isPackageInstalledCached(ctx, defaultPkg)
                            ) {
                                return@guardCall chain.proceed()
                            }
                            if (!preIntercepted) {
                                val requestedPkg = extractRequestedPackageFromSongListOp(opObj, fullName)
                                val reqInstalled = requestedPkg.isNotBlank() && isPackageInstalledCached(ctx, requestedPkg)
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
                                    return@guardCall chain.proceed()
                                }
                            }
                            val dispatched = runCatching {
                                router.resumeOrStart(ctx, defaultPkg)
                            }.getOrDefault(false)
                            if (dispatched) {
                                traceRecorder.recordHit(
                                    channel = XiaoAiMusicRouteTraceRecorder.CHANNEL_SONG_LIST,
                                    targetPackage = defaultPkg,
                                    request = null,
                                    reason = if (fullName == OP_PLAY_FAVORITES) {
                                        "redirect_play_favorites"
                                    } else {
                                        "redirect_play_local_music"
                                    }
                                )
                                notifyPlayingInFullDuplex(classLoader)
                                notifyOperationSuccess(opObj)
                                return@guardCall true
                            }
                            chain.proceed()
                        }
                    }
                    logInfo("Hooked ${opClass.name}.onProcessOp (SongList)")
                }
            }.onFailure { t ->
                val msg = "歌单/本地音乐路由失败：${t.message ?: t.javaClass.simpleName}"
                errors.add(msg)
                logError(msg, t)
            }.isSuccess
            if (ok) succeeded++
        }

        // isSupportMusicApp(String)
        if (!supportHooked.get() && (resolved.musicUtilClass != null || reportMissingAsError)) {
            attempted++
            val ok = runCatching {
                val utilClass = resolved.musicUtilClass
                    ?: throw IllegalStateException("未定位到 isSupportMusicApp 工具类")
                val isSupportMethod = utilClass.getDeclaredMethod("isSupportMusicApp", String::class.java)
                    .apply { isAccessible = true }

                if (supportHooked.compareAndSet(false, true)) {
                    module.hook(isSupportMethod).intercept { chain ->
                        SafeHookGuard.guardCall(
                            unitId = GUARD_UNIT_ID,
                            tag = TAG,
                            actionName = "XiaoAi.isSupportMusicApp",
                            bypass = { chain.proceed() }
                        ) {
                            val liveCfg = loadConfig()
                            if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                                return@guardCall chain.proceed()
                            }
                            val pkg = chain.getArg(0) as? String ?: return@guardCall chain.proceed()
                            val original = (chain.proceed() as? Boolean) ?: false
                            if (original) return@guardCall true
                            if (!XiaoAiMusicSourcePolicy.isCustomMusicPackage(pkg)) return@guardCall false
                            val ctx = resolveApplicationContext() ?: return@guardCall false
                            if (!isPackageInstalledCached(ctx, pkg)) return@guardCall false
                            val pkgSets = readPackageSetsCached(liveCfg)
                            if (pkg in pkgSets.excludePackages) return@guardCall false
                            val defaultPkg = readCurrentDefaultMusicPackage()
                            if (pkg == defaultPkg) return@guardCall true
                            if (pkg in pkgSets.includePackages) return@guardCall true
                            val cfgSig = 31 * pkgSets.includePackages.hashCode() + pkgSets.excludePackages.hashCode()
                            val now = System.currentTimeMillis()
                            val cached = supportAppCache[pkg]
                            if (cached != null &&
                                cached.configSignature == cfgSig &&
                                now - cached.timestampMs <= SUPPORT_CACHE_TTL_MS
                            ) {
                                return@guardCall cached.supported
                            }
                            // Never run 5 PackageManager queries synchronously on UI/main thread
                            if (isMainThread()) {
                                scheduleAsyncSupportProbe(ctx, pkg, cfgSig)
                                return@guardCall cached?.supported ?: false
                            }
                            val detected = XiaoAiMusicSourceScanner.isSinglePackageAutoDetectedMusicApp(ctx, pkg)
                            supportAppCache[pkg] = SupportCacheEntry(detected, cfgSig, now)
                            detected
                        }
                    }
                    logInfo("Hooked ${utilClass.name}.isSupportMusicApp")
                    hookIsInstalledOnUtilClass(utilClass)
                }
            }.onFailure { t ->
                val msg = "音乐卡片支持标记失败：${t.message ?: t.javaClass.simpleName}"
                errors.add(msg)
                logError(msg, t)
            }.isSuccess
            if (ok) succeeded++
        }

        // Channel F: MusicPlayHelper (zy1.e)
        if (!musicPlayHelperHooked.get() && (resolved.musicPlayHelperClass != null || reportMissingAsError)) {
            attempted++
            val ok = runCatching {
                val helperCls = resolved.musicPlayHelperClass
                    ?: throw IllegalStateException("未定位到 MusicPlayHelper")
                val playSongListMethod = findPlaySongListMethod(helperCls)
                    ?: throw IllegalStateException("未定位到 MusicPlayHelper.playSongList")
                val playFavoriteMethod = findPlayFavoriteMethod(helperCls)
                    ?: throw IllegalStateException("未定位到 MusicPlayHelper.playFavorite")

                if (musicPlayHelperHooked.compareAndSet(false, true)) {
                    module.hook(playSongListMethod).intercept { chain ->
                        SafeHookGuard.guardCall(
                            unitId = GUARD_UNIT_ID,
                            tag = TAG,
                            actionName = "XiaoAi.MusicPlayHelper.playSongList",
                            bypass = { chain.proceed() }
                        ) {
                            val liveCfg = loadConfig()
                            if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                                return@guardCall chain.proceed()
                            }
                            val ctx = resolveApplicationContext() ?: return@guardCall chain.proceed()
                            val defaultPkg = readCurrentDefaultMusicPackage()
                                ?: return@guardCall chain.proceed()
                            if (!isCustomPackageAllowed(liveCfg, defaultPkg) ||
                                !isPackageInstalledCached(ctx, defaultPkg)
                            ) {
                                return@guardCall chain.proceed()
                            }
                            val requestedPkg = (chain.getArg(0) as? String)?.trim().orEmpty()
                            val playDataJson = chain.getArg(1) as? String
                            val callback = chain.getArg(2)
                            val reqInstalled = requestedPkg.isNotBlank() &&
                                isPackageInstalledCached(ctx, requestedPkg)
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
                                return@guardCall chain.proceed()
                            }
                            val request = XiaoAiMusicQueryExtractor.parseMusicPlayHelperDataJson(
                                playDataJson = playDataJson,
                                requestedPkg = requestedPkg
                            )
                            val dispatched = runCatching {
                                router.playQuery(ctx, defaultPkg, request)
                            }.getOrDefault(false)
                            if (dispatched) {
                                traceRecorder.recordHit(
                                    channel = XiaoAiMusicRouteTraceRecorder.CHANNEL_MUSIC_PLAY_HELPER,
                                    targetPackage = defaultPkg,
                                    request = request,
                                    reason = "redirect_play_song_list"
                                )
                                notifyPlayResultSuccess(callback)
                                return@guardCall null
                            }
                            chain.proceed()
                        }
                    }

                    module.hook(playFavoriteMethod).intercept { chain ->
                        SafeHookGuard.guardCall(
                            unitId = GUARD_UNIT_ID,
                            tag = TAG,
                            actionName = "XiaoAi.MusicPlayHelper.playFavorite",
                            bypass = { chain.proceed() }
                        ) {
                            val liveCfg = loadConfig()
                            if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                                return@guardCall chain.proceed()
                            }
                            val ctx = resolveApplicationContext() ?: return@guardCall chain.proceed()
                            val defaultPkg = readCurrentDefaultMusicPackage()
                                ?: return@guardCall chain.proceed()
                            if (!isCustomPackageAllowed(liveCfg, defaultPkg) ||
                                !isPackageInstalledCached(ctx, defaultPkg)
                            ) {
                                return@guardCall chain.proceed()
                            }
                            val requestedPkg = (chain.getArg(0) as? String)?.trim().orEmpty()
                            val callback = chain.getArg(1)
                            val reqInstalled = requestedPkg.isNotBlank() &&
                                isPackageInstalledCached(ctx, requestedPkg)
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
                                return@guardCall chain.proceed()
                            }
                            val dispatched = runCatching {
                                router.resumeOrStart(ctx, defaultPkg)
                            }.getOrDefault(false)
                            if (dispatched) {
                                traceRecorder.recordHit(
                                    channel = XiaoAiMusicRouteTraceRecorder.CHANNEL_MUSIC_PLAY_HELPER,
                                    targetPackage = defaultPkg,
                                    request = null,
                                    reason = "redirect_play_favorite"
                                )
                                notifyPlayResultSuccess(callback)
                                return@guardCall null
                            }
                            chain.proceed()
                        }
                    }
                    logInfo("Hooked ${helperCls.name}.playSongList & playFavorite")
                }
            }.onFailure { t ->
                val msg = "直接歌单/收藏播放路由失败：${t.message ?: t.javaClass.simpleName}"
                errors.add(msg)
                logError(msg, t)
            }.isSuccess
            if (ok) succeeded++
        }

        return HookInstallSummary(attempted = attempted, succeeded = succeeded, errors = errors)
    }

    private fun hookIsInstalledOnUtilClass(utilClass: Class<*>) {
        runCatching {
            val isInstalledMethod = utilClass.declaredMethods.firstOrNull { m ->
                m.name == "isInstalled" &&
                    m.parameterTypes.size == 1 &&
                    m.returnType == Boolean::class.javaPrimitiveType
            }?.apply { isAccessible = true } ?: return
            module.hook(isInstalledMethod).intercept { chain ->
                SafeHookGuard.guardCall(
                    unitId = GUARD_UNIT_ID,
                    tag = TAG,
                    actionName = "XiaoAi.isInstalled",
                    bypass = { chain.proceed() }
                ) {
                    val original = (chain.proceed() as? Boolean) ?: false
                    if (original) return@guardCall true
                    val liveCfg = loadConfig()
                    if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                        return@guardCall false
                    }
                    val ctx = resolveApplicationContext() ?: return@guardCall false
                    val defaultPkg = readCurrentDefaultMusicPackage() ?: return@guardCall false
                    if (!isCustomPackageAllowed(liveCfg, defaultPkg) ||
                        !isPackageInstalledCached(ctx, defaultPkg)
                    ) {
                        return@guardCall false
                    }
                    val entityPkg = extractMusicEntityPackageName(chain.getArg(0))
                    if (entityPkg.isEmpty() ||
                        (entityPkg in XiaoAiMusicSourcePolicy.OFFICIAL_MUSIC_PACKAGES &&
                            entityPkg !in readPackageSetsCached(liveCfg).excludePackages)
                    ) {
                        return@guardCall true
                    }
                    false
                }
            }
            logInfo("Hooked ${utilClass.name}.isInstalled")
        }.onFailure { t ->
            logError("Optional ${utilClass.name}.isInstalled hook failed: ${t.message}", t)
        }
    }

    private fun extractMusicEntityPackageName(musicEntity: Any?): String {
        if (musicEntity == null) return ""
        return runCatching {
            val appEntity = findMethodInHierarchy(musicEntity.javaClass, "getApp")?.invoke(musicEntity)
                ?: return ""
            val androidApp = findMethodInHierarchy(appEntity.javaClass, "getApp")?.invoke(appEntity)
                ?: return ""
            invokeStringGetterUnwrappingOptional(androidApp, "getPkgName")
        }.getOrDefault("")
    }

    private fun notifyPlayResultSuccess(callback: Any?) {
        if (callback == null) return
        try {
            findMethodInHierarchy(
                callback.javaClass,
                "onPlayResult",
                Int::class.javaPrimitiveType!!,
                String::class.java
            )?.invoke(callback, 0, "")
        } catch (_: Throwable) {
        }
    }

    private fun scheduleAsyncSupportProbe(ctx: Context, pkg: String, cfgSig: Int) {
        if (!inFlightSupportProbes.add(pkg)) return
        val appCtx = ctx.applicationContext ?: ctx
        runCatching {
            supportProbeExecutor.execute {
                try {
                    val detected = XiaoAiMusicSourceScanner.isSinglePackageAutoDetectedMusicApp(appCtx, pkg)
                    supportAppCache[pkg] = SupportCacheEntry(detected, cfgSig, System.currentTimeMillis())
                } catch (_: Throwable) {
                    // Fail-Open
                } finally {
                    inFlightSupportProbes.remove(pkg)
                }
            }
        }.onFailure {
            inFlightSupportProbes.remove(pkg)
        }
    }

    private fun scanEffectiveCustomMusicAppsCached(
        ctx: Context,
        includePkgs: Set<String>,
        excludePkgs: Set<String>
    ): List<LocalMusicAppCandidate> {
        val cfgSig = 31 * includePkgs.hashCode() + excludePkgs.hashCode()
        val now = System.currentTimeMillis()
        val existing = qualifiedAppsCache
        if (existing != null &&
            existing.configSignature == cfgSig &&
            now - existing.timestampMs <= QUALIFIED_CACHE_TTL_MS
        ) {
            return existing.candidates
        }
        val scanned = XiaoAiMusicSourceScanner.scanEffectiveCustomMusicApps(
            context = ctx,
            includePackages = includePkgs,
            excludePackages = excludePkgs
        )
        qualifiedAppsCache = QualifiedAppsCache(cfgSig, scanned, now)
        for (candidate in scanned) {
            packageInstalledCache[candidate.packageName] = TimedBoolean(true, now)
            singleAppCache[candidate.packageName] = TimedCandidate(candidate, now)
            if (candidate.autoDetected) {
                supportAppCache[candidate.packageName] = SupportCacheEntry(true, cfgSig, now)
            }
        }
        return scanned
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

        // Sync version code cache map in helper class so getMusicAppVersionCode("com.miui.player") > 0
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
                        findMethodInHierarchy(raw.javaClass, "isPresent")?.invoke(raw) as? Boolean
                    }.getOrNull()
                    if (isPresent == true) {
                        (findMethodInHierarchy(raw.javaClass, "get")?.invoke(raw) as? Number)?.toInt() ?: 0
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
            val payload = findMethodInHierarchy(instruction.javaClass, "getPayload")?.invoke(instruction) ?: return false
            val type = findMethodInHierarchy(payload.javaClass, "getType")?.invoke(payload) ?: return false
            type.toString().equals("LOCAL", ignoreCase = true)
        }.getOrDefault(false)
    }

    private fun extractRequestedPackageFromSongListOp(opObj: Any, fullName: String): String {
        val instruction = readOperationInstruction(opObj) ?: return ""
        return runCatching {
            val payload = findMethodInHierarchy(instruction.javaClass, "getPayload")?.invoke(instruction) ?: return ""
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

    private fun readCurrentDefaultMusicPackage(): String? {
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
        val instruction = readOperationInstruction(opObj) ?: return ""
        return runCatching {
            val payload = findMethodInHierarchy(instruction.javaClass, "getPayload")?.invoke(instruction) ?: return ""
            val app = findMethodInHierarchy(payload.javaClass, "getApp")?.invoke(payload) ?: return ""
            (findMethodInHierarchy(app.javaClass, "getPkgName")?.invoke(app) as? String)?.trim().orEmpty()
        }.getOrDefault("")
    }

    private fun extractMusicRequestFromAutoPlayOp(opObj: Any, requestedPkg: String): MusicPlayRequest {
        val fromPayload = readOperationInstruction(opObj)?.let { instruction ->
            runCatching {
                val payload = findMethodInHierarchy(instruction.javaClass, "getPayload")?.invoke(instruction)
                    ?: return@runCatching null
                val audioItems = findMethodInHierarchy(payload.javaClass, "getAudioItems")?.invoke(payload) as? List<*>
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
                        findMethodInHierarchy(raw.javaClass, "isPresent")?.invoke(raw) as? Boolean
                    }.getOrNull()
                    if (isPresent == true) {
                        (findMethodInHierarchy(raw.javaClass, "get")?.invoke(raw) as? String)?.trim().orEmpty()
                    } else {
                        ""
                    }
                }
            }
        }.getOrDefault("")
    }

    private fun notifyPlayingInFullDuplex(classLoader: ClassLoader) {
        try {
            val y7Class = classLoader.loadClass("com.xiaomi.voiceassistant.y7")
            val bridge = findMethodInHierarchy(y7Class, "getUiManagerBridge")?.invoke(null) ?: return
            findMethodInHierarchy(bridge.javaClass, "playingInFullDuplex", Boolean::class.javaPrimitiveType!!)
                ?.invoke(bridge, true)
        } catch (_: Throwable) {
        }
    }

    private fun invokeStringGetter(target: Any, name: String): String {
        return runCatching {
            (findMethodInHierarchy(target.javaClass, name)?.invoke(target) as? String)?.trim().orEmpty()
        }.getOrDefault("")
    }

    private fun isCustomPackageAllowed(config: JSONObject, pkg: String?): Boolean {
        if (!XiaoAiMusicSourcePolicy.isCustomMusicPackage(pkg)) return false
        return pkg !in readPackageSetsCached(config).excludePackages
    }

    private fun isBuiltinAudioPlayerInited(classLoader: ClassLoader): Boolean {
        return runCatching {
            val playerCls = classLoader.loadClass("r51.c")
            val instance = findMethodInHierarchy(playerCls, "getInstance")?.invoke(null) ?: return false
            (findMethodInHierarchy(instance.javaClass, "isPlayerInited")?.invoke(instance) as? Boolean) ?: false
        }.getOrDefault(false)
    }

    private fun readOperationInstruction(opObj: Any): Any? {
        runCatching {
            findMethodInHierarchy(opObj.javaClass, "getInstruction")?.invoke(opObj)
        }.getOrNull()?.let { return it }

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
            (findMethodInHierarchy(instruction.javaClass, "getFullName")?.invoke(instruction) as? String).orEmpty()
        }.getOrDefault("")
    }

    private fun notifyOperationSuccess(opObj: Any) {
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

    private fun isPackageInstalledCached(context: Context, packageName: String): Boolean {
        val now = System.currentTimeMillis()
        val cached = packageInstalledCache[packageName]
        if (cached != null && now - cached.timestampMs <= PACKAGE_CACHE_TTL_MS) {
            return cached.value
        }
        val installed = runCatching {
            context.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
        }.isSuccess
        packageInstalledCache[packageName] = TimedBoolean(installed, now)
        return installed
    }

    private fun loadSingleCustomAppCached(context: Context, packageName: String): LocalMusicAppCandidate? {
        val now = System.currentTimeMillis()
        val cached = singleAppCache[packageName]
        if (cached != null && now - cached.timestampMs <= APP_INFO_CACHE_TTL_MS) {
            return cached.candidate
        }
        val loaded = XiaoAiMusicSourceScanner.loadSingleCustomApp(context, packageName)
        singleAppCache[packageName] = TimedCandidate(loaded, now)
        return loaded
    }

    private fun ensureSupportedMusicAppClass(classLoader: ClassLoader): Class<*>? {
        supportedMusicAppClass?.let { return it }
        return runCatching {
            classLoader.loadClass(SUPPORTED_MUSIC_APP_CLASS)
        }.onSuccess {
            supportedMusicAppClass = it
        }.getOrNull()
    }

    private fun extractExistingPackageNames(list: List<*>, appClass: Class<*>): MutableSet<String> {
        val getPkgMethod = findMethodInHierarchy(appClass, "getPackageName") ?: return HashSet()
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
            try {
                appClass.getDeclaredField("local_version_name").apply { isAccessible = true }
                    .set(instance, candidate.versionName)
            } catch (_: Throwable) {
            }
            instance
        }.onFailure { t ->
            logError("Failed to build SupportedMusicApp for ${candidate.packageName}: ${t.message}", t)
        }.getOrNull()
    }

    private fun setIntField(clazz: Class<*>, target: Any, fieldName: String, value: Int) {
        try {
            clazz.getDeclaredField(fieldName).apply { isAccessible = true }.setInt(target, value)
        } catch (_: Throwable) {
        }
    }

    private fun findMethodInHierarchy(
        clazz: Class<*>,
        name: String,
        vararg params: Class<*>
    ): Method? {
        val key = buildString(64) {
            append(clazz.name).append('#').append(name)
            for (p in params) append(':').append(p.name)
        }
        methodCache[key]?.let { return it.method }
        var current: Class<*>? = clazz
        var found: Method? = null
        while (current != null && current != Any::class.java) {
            val candidate = runCatching {
                current.getDeclaredMethod(name, *params).apply { isAccessible = true }
            }.getOrNull()
            if (candidate != null) {
                found = candidate
                break
            }
            current = current.superclass
        }
        methodCache[key] = MethodSlot(found)
        return found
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
        cachedAppContext?.let { return it }
        val resolved = runCatching {
            val activityThread = Class.forName("android.app.ActivityThread")
            val currentApp = activityThread.getDeclaredMethod("currentApplication")
                .apply { isAccessible = true }
                .invoke(null) as? Context
            currentApp?.applicationContext ?: currentApp
        }.getOrNull()
        if (resolved != null) {
            cachedAppContext = resolved
        }
        return resolved
    }

    private fun readPackageSetsCached(config: JSONObject): ParsedPackageSets {
        val identity = System.identityHashCode(config)
        val cached = cachedPackageSets
        if (cached != null && cached.configIdentity == identity) {
            return cached
        }
        val parsed = ParsedPackageSets(
            configIdentity = identity,
            includePackages = readPackageSet(config, KEY_INCLUDE_PACKAGES),
            excludePackages = readPackageSet(config, KEY_EXCLUDE_PACKAGES)
        )
        cachedPackageSets = parsed
        return parsed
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

    private fun isMainThread(): Boolean {
        val mainLooper = runCatching { Looper.getMainLooper() }.getOrNull() ?: return false
        return runCatching { Looper.myLooper() === mainLooper }.getOrDefault(false)
    }

    private fun resolveFastPathClasses(classLoader: ClassLoader): ResolvedMusicClasses {
        return ResolvedMusicClasses(
            helperClass = loadAndVerify(classLoader, FAST_PATH_HELPER_CLASS, ::verifyHelperClass),
            searchCompanionClass = loadAndVerify(classLoader, FAST_PATH_SEARCH_CLASS, ::verifySearchCompanionClass),
            autoPlayOpClass = loadAndVerify(classLoader, FAST_PATH_AUTOPLAY_CLASS, ::verifyOperationClass),
            playbackOpClass = loadAndVerify(classLoader, FAST_PATH_PLAYBACK_CLASS, ::verifyOperationClass),
            setAudioSourceOpClass = loadAndVerify(classLoader, FAST_PATH_SET_AUDIO_SOURCE_CLASS, ::verifyOperationClass),
            songListOpClass = loadAndVerify(classLoader, FAST_PATH_SONG_LIST_CLASS, ::verifyOperationClass),
            musicUtilClass = loadAndVerify(classLoader, FAST_PATH_UTIL_CLASS, ::verifyMusicUtilClass),
            musicPlayHelperClass = loadAndVerify(
                classLoader,
                FAST_PATH_MUSIC_PLAY_HELPER_CLASS,
                ::verifyMusicPlayHelperClass
            )
        )
    }

    /**
     * Runs strictly on a low-priority daemon background thread via [DexKitAsyncScanner].
     * Checks persisted version-bucketed cache first; invokes `libdexkit.so` only if still missing.
     */
    private fun resolveMissingClassesInBackground(
        param: XposedModuleInterface.PackageReadyParam,
        fastResolved: ResolvedMusicClasses,
        token: DexKitCancellationToken
    ): ResolvedMusicClasses {
        val classLoader = param.classLoader
        val sourceDir = param.applicationInfo.sourceDir ?: return fastResolved
        val apkFile = File(sourceDir)
        val cacheKey = "${apkFile.absolutePath}:${apkFile.lastModified()}:${apkFile.length()}"
        val cacheJson = readCacheJson(cacheKey)

        var helper = fastResolved.helperClass
            ?: loadAndVerify(classLoader, cacheJson.optString("helperClass"), ::verifyHelperClass)
        var search = fastResolved.searchCompanionClass
            ?: loadAndVerify(classLoader, cacheJson.optString("searchCompanionClass"), ::verifySearchCompanionClass)
        var autoPlay = fastResolved.autoPlayOpClass
            ?: loadAndVerify(classLoader, cacheJson.optString("autoPlayOpClass"), ::verifyOperationClass)
        var playback = fastResolved.playbackOpClass
            ?: loadAndVerify(classLoader, cacheJson.optString("playbackOpClass"), ::verifyOperationClass)
        var setAudioSource = fastResolved.setAudioSourceOpClass
            ?: loadAndVerify(classLoader, cacheJson.optString("setAudioSourceOpClass"), ::verifyOperationClass)
        var songList = fastResolved.songListOpClass
            ?: loadAndVerify(classLoader, cacheJson.optString("songListOpClass"), ::verifyOperationClass)
        var musicUtil = fastResolved.musicUtilClass
            ?: loadAndVerify(classLoader, cacheJson.optString("musicUtilClass"), ::verifyMusicUtilClass)
        var musicPlayHelper = fastResolved.musicPlayHelperClass
            ?: loadAndVerify(
                classLoader,
                cacheJson.optString("musicPlayHelperClass"),
                ::verifyMusicPlayHelperClass
            )

        val needDexKit = helper == null ||
            search == null ||
            autoPlay == null ||
            playback == null ||
            setAudioSource == null ||
            songList == null ||
            musicUtil == null ||
            musicPlayHelper == null

        if (needDexKit && !token.isCancelled) {
            System.loadLibrary("dexkit")
            DexKitBridge.create(sourceDir).use { bridge ->
                token.onCancel {
                    try {
                        bridge.close()
                    } catch (_: Throwable) {
                    }
                }
                if (helper == null && !token.isCancelled) {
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
                if (search == null && !token.isCancelled) {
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
                if (autoPlay == null && !token.isCancelled) {
                    autoPlay = findFirstVerifiedClass(
                        bridge,
                        classLoader,
                        ClassMatcher.create()
                            .superClass(BASE_OPERATION_CLASS)
                            .usingStrings("AutoPlayOperation"),
                        ::verifyOperationClass
                    )
                }
                if (playback == null && !token.isCancelled) {
                    playback = findFirstVerifiedClass(
                        bridge,
                        classLoader,
                        ClassMatcher.create()
                            .superClass(BASE_OPERATION_CLASS)
                            .usingStrings("PlaybackControllerOperation"),
                        ::verifyOperationClass
                    )
                }
                if (setAudioSource == null && !token.isCancelled) {
                    setAudioSource = findFirstVerifiedClass(
                        bridge,
                        classLoader,
                        ClassMatcher.create()
                            .superClass(BASE_OPERATION_CLASS)
                            .usingStrings("SetAudioSourceOperation"),
                        ::verifyOperationClass
                    )
                }
                if (songList == null && !token.isCancelled) {
                    songList = findFirstVerifiedClass(
                        bridge,
                        classLoader,
                        ClassMatcher.create()
                            .superClass(BASE_OPERATION_CLASS)
                            .usingStrings("SongListOperation"),
                        ::verifyOperationClass
                    )
                }
                if (musicUtil == null && !token.isCancelled) {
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
                if (musicPlayHelper == null && !token.isCancelled) {
                    musicPlayHelper = findFirstVerifiedClass(
                        bridge,
                        classLoader,
                        ClassMatcher.create()
                            .usingStrings("MusicPlayHelper")
                            .methods(
                                MethodsMatcher.create().add(
                                    MethodMatcher.create().name("playSongList").paramCount(3)
                                )
                            ),
                        ::verifyMusicPlayHelperClass
                    )
                }
            }
            if (!token.isCancelled) {
                writeCacheJson(
                    cacheKey = cacheKey,
                    helper = helper?.name,
                    search = search?.name,
                    autoPlay = autoPlay?.name,
                    playback = playback?.name,
                    setAudioSource = setAudioSource?.name,
                    songList = songList?.name,
                    musicUtil = musicUtil?.name,
                    musicPlayHelper = musicPlayHelper?.name
                )
            }
        }

        return ResolvedMusicClasses(
            helperClass = helper,
            searchCompanionClass = search,
            autoPlayOpClass = autoPlay,
            playbackOpClass = playback,
            setAudioSourceOpClass = setAudioSource,
            songListOpClass = songList,
            musicUtilClass = musicUtil,
            musicPlayHelperClass = musicPlayHelper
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

    private fun findPlaySongListMethod(clazz: Class<*>): Method? =
        clazz.declaredMethods.firstOrNull { m ->
            m.name == "playSongList" &&
                m.parameterTypes.size == 3 &&
                m.parameterTypes[0] == String::class.java &&
                m.parameterTypes[1] == String::class.java
        }?.apply { isAccessible = true }

    private fun findPlayFavoriteMethod(clazz: Class<*>): Method? =
        clazz.declaredMethods.firstOrNull { m ->
            m.name == "playFavorite" &&
                m.parameterTypes.size == 2 &&
                m.parameterTypes[0] == String::class.java
        }?.apply { isAccessible = true }

    private fun verifyMusicPlayHelperClass(clazz: Class<*>): Boolean =
        findPlaySongListMethod(clazz) != null && findPlayFavoriteMethod(clazz) != null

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
        musicUtil: String?,
        musicPlayHelper: String?
    ) {
        try {
            val file = File(DEXKIT_CACHE_PATH)
            val tmpFile = File("$DEXKIT_CACHE_PATH.${System.nanoTime()}.tmp")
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
                .put("musicPlayHelperClass", musicPlayHelper.orEmpty())
                .toString()
            tmpFile.writeText(payload, Charsets.UTF_8)
            if (!tmpFile.renameTo(file)) {
                file.writeText(payload, Charsets.UTF_8)
                try {
                    tmpFile.delete()
                } catch (_: Throwable) {
                }
            }
        } catch (_: Throwable) {
        }
    }

    companion object {
        private const val TAG = "HyperEnhancedXiaoAi"
        private const val PKG_XIAOAI = XiaoAiHookPlugin.PKG_XIAOAI
        private const val GUARD_UNIT_ID = XiaoAiHookPlugin.UNIT_ID

        private const val KEY_MASTER = "xiaoAiMasterEnabled"
        private const val KEY_HIDE_ADS = "xiaoAiHideMusicAds"
        private const val KEY_CUSTOM_SOURCES = "xiaoAiCustomMusicSources"
        private const val KEY_INCLUDE_PACKAGES = "xiaoAiMusicIncludePackages"
        private const val KEY_EXCLUDE_PACKAGES = "xiaoAiMusicExcludePackages"

        private const val SEARCH_CONTEXT_TTL_MS = 20_000L
        private const val SUPPORT_CACHE_TTL_MS = 30_000L
        private const val PACKAGE_CACHE_TTL_MS = 15_000L
        private const val APP_INFO_CACHE_TTL_MS = 30_000L
        private const val QUALIFIED_CACHE_TTL_MS = 10_000L
        private const val DEXKIT_SCAN_TIMEOUT_MS = 12_000L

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
        private const val SET_PLAYER_SOURCE_VIEW_CLASS =
            "com.xiaomi.voiceassistant.v2.ui.SetPlayerSourceView"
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
        private const val FAST_PATH_MUSIC_PLAY_HELPER_CLASS = "zy1.e"

        private const val KEY_DEFAULT_MUSIC_PACKAGE_STR = "key_default_music_package"
        private const val LOCAL_MUSIC_SLOGAN = "本地音乐应用"
        private const val DEXKIT_CACHE_PATH =
            "/data/data/com.miui.voiceassist/files/hyper_enhanced_xiaoai_music_dexkit_cache.json"
    }
}
