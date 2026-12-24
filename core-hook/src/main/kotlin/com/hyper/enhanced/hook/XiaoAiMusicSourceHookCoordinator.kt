package com.hyper.enhanced.hook

import android.content.Context
import android.graphics.drawable.Drawable
import com.hyper.enhanced.xiaoai.LocalMusicAppCandidate
import com.hyper.enhanced.xiaoai.XiaoAiMusicSourcePolicy
import com.hyper.enhanced.xiaoai.XiaoAiMusicSourceScanner
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import org.json.JSONArray
import org.json.JSONObject
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.query.FindClass
import org.luckypray.dexkit.query.matchers.ClassMatcher
import org.luckypray.dexkit.query.matchers.MethodMatcher
import org.luckypray.dexkit.query.matchers.MethodsMatcher
import java.io.File
import java.lang.reflect.Method
import java.util.ArrayList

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

    private val protectingDefaultReset = ThreadLocal.withInitial { false }

    @Volatile
    private var supportedMusicAppClass: Class<*>? = null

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

            // 2. Hook music source helper class (zy1.a fast-path + DexKit fallback)
            attempted++
            val helperResult = runCatching {
                val helperClass = resolveMusicHelperClass(param)
                    ?: throw IllegalStateException("未定位到音乐源配置管理类")
                val getDefaultPkgMethod = helperClass.getDeclaredMethod("getDefaultMusicPackage")
                    .apply { isAccessible = true }
                val setDefaultPkgMethod = helperClass.getDeclaredMethod("setDefaultMusicPackage", String::class.java)
                    .apply { isAccessible = true }
                val getDefaultAppMethod = helperClass.getDeclaredMethod("getDefaultMusicApp")
                    .apply { isAccessible = true }
                val getInstalledItemsMethod = helperClass.getDeclaredMethod("getInstalledMusicAppItems")
                    .apply { isAccessible = true }

                module.hook(getDefaultAppMethod).intercept { chain ->
                    val liveCfg = loadConfig()
                    if (!isEffectiveEnabled(liveCfg, KEY_MASTER, KEY_CUSTOM_SOURCES)) {
                        return@intercept chain.proceed()
                    }
                    val defaultPkg = runCatching { getDefaultPkgMethod.invoke(null) as? String }.getOrNull()
                    if (!XiaoAiMusicSourcePolicy.isCustomMusicPackage(defaultPkg)) {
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
                    val defaultPkg = runCatching { getDefaultPkgMethod.invoke(null) as? String }.getOrNull()
                    val shouldProtect = if (XiaoAiMusicSourcePolicy.isCustomMusicPackage(defaultPkg)) {
                        val ctx = resolveApplicationContext()
                        ctx != null && runCatching {
                            ctx.packageManager.getPackageInfo(defaultPkg!!, 0)
                        }.isSuccess
                    } else {
                        false
                    }
                    if (!shouldProtect) {
                        return@intercept chain.proceed()
                    }
                    val prev = protectingDefaultReset.get() == true
                    protectingDefaultReset.set(true)
                    try {
                        chain.proceed()
                    } finally {
                        protectingDefaultReset.set(prev)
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
                logInfo("Hooked music helper class ${helperClass.name} successfully")
            }.onFailure { t ->
                val msg = "播放源回显与防重置失败：${t.message ?: t.javaClass.simpleName}"
                errors.add(msg)
                logError(msg, t)
            }.isSuccess
            if (helperResult) succeeded++
        }

        return HookInstallSummary(attempted = attempted, succeeded = succeeded, errors = errors)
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

    private fun resolveMusicHelperClass(param: XposedModuleInterface.PackageReadyParam): Class<*>? {
        val classLoader = param.classLoader
        // 1. Fast path: known class name for HyperOS 4 voiceassist 8.3.50.9319
        loadAndVerifyHelperClass(classLoader, FAST_PATH_HELPER_CLASS)?.let { return it }

        val sourceDir = param.applicationInfo.sourceDir ?: return null
        val apkFile = File(sourceDir)
        val cacheKey = "${apkFile.absolutePath}:${apkFile.lastModified()}:${apkFile.length()}"

        // 2. Persistent cache path
        readCachedHelperClass(cacheKey)?.let { cachedName ->
            loadAndVerifyHelperClass(classLoader, cachedName)?.let {
                logInfo("Resolved music helper class from cache: $cachedName")
                return it
            }
        }

        // 3. Lazy DexKit fallback (only loaded if fast-path & cache both miss)
        return runCatching<Class<*>?> {
            System.loadLibrary("dexkit")
            DexKitBridge.create(sourceDir).use { bridge ->
                val matches = bridge.findClass(
                    FindClass.create().matcher(
                        ClassMatcher.create()
                            .usingStrings(KEY_DEFAULT_MUSIC_PACKAGE_STR)
                            .methods(
                                MethodsMatcher.create().add(
                                    MethodMatcher.create()
                                        .name("getDefaultMusicPackage")
                                        .paramCount(0)
                                )
                            )
                    )
                )
                for (match in matches) {
                    val candidate = loadAndVerifyHelperClass(classLoader, match.name)
                    if (candidate != null) {
                        writeCachedHelperClass(cacheKey, match.name)
                        logInfo("Resolved music helper class via DexKit: ${match.name}")
                        return@use candidate
                    }
                }
                null
            }
        }.onFailure { t ->
            logError("DexKit fallback failed for XiaoAi music helper: ${t.message}", t)
        }.getOrNull()
    }

    private fun loadAndVerifyHelperClass(classLoader: ClassLoader, className: String): Class<*>? {
        return runCatching {
            val clazz = classLoader.loadClass(className)
            clazz.getDeclaredMethod("getDefaultMusicPackage")
            clazz.getDeclaredMethod("setDefaultMusicPackage", String::class.java)
            clazz.getDeclaredMethod("getDefaultMusicApp")
            clazz.getDeclaredMethod("getInstalledMusicAppItems")
            clazz
        }.getOrNull()
    }

    private fun readCachedHelperClass(cacheKey: String): String? {
        val file = File(DEXKIT_CACHE_PATH)
        if (!file.exists() || !file.canRead()) return null
        return runCatching {
            val json = JSONObject(file.readText(Charsets.UTF_8))
            if (json.optString("key") == cacheKey) {
                json.optString("className").takeIf { it.isNotBlank() }
            } else {
                null
            }
        }.getOrNull()
    }

    private fun writeCachedHelperClass(cacheKey: String, className: String) {
        runCatching {
            val file = File(DEXKIT_CACHE_PATH)
            file.parentFile?.mkdirs()
            val payload = JSONObject()
                .put("key", cacheKey)
                .put("className", className)
                .toString()
            file.writeText(payload, Charsets.UTF_8)
        }
    }

    companion object {
        private const val KEY_MASTER = "xiaoAiMasterEnabled"
        private const val KEY_HIDE_ADS = "xiaoAiHideMusicAds"
        private const val KEY_CUSTOM_SOURCES = "xiaoAiCustomMusicSources"
        private const val KEY_INCLUDE_PACKAGES = "xiaoAiMusicIncludePackages"
        private const val KEY_EXCLUDE_PACKAGES = "xiaoAiMusicExcludePackages"

        private const val MUSIC_SETTING_FRAGMENT_CLASS =
            "com.xiaomi.voiceassistant.settings.MusicSettingActivity\$a"
        private const val SUPPORTED_MUSIC_APP_CLASS =
            "com.xiaomi.voiceassistant.fastjson.music.SupportedMusicApp"
        private const val FAST_PATH_HELPER_CLASS = "zy1.a"
        private const val KEY_DEFAULT_MUSIC_PACKAGE_STR = "key_default_music_package"
        private const val LOCAL_MUSIC_SLOGAN = "本地音乐应用"
        private const val DEXKIT_CACHE_PATH =
            "/data/data/com.miui.voiceassist/files/hyper_enhanced_xiaoai_music_dexkit_cache.json"
    }
}
