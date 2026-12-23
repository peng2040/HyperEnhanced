package com.hyper.enhanced.hook

import android.util.Log
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import java.io.File

class HyperEnhancedHookEntry : XposedModule() {

    override fun onModuleLoaded(param: XposedModuleInterface.ModuleLoadedParam) {
        runCatching {
            super.onModuleLoaded(param)
        }
    }

    override fun onPackageReady(param: XposedModuleInterface.PackageReadyParam) {
        if (!param.isFirstPackage) return
        when (param.packageName) {
            PKG_XIAOAI -> installXiaoAiHooks(param.classLoader)
            PKG_CALENDAR -> {
                logInfo("Attached to Xiaomi Calendar (${param.packageName})")
            }
        }
    }

    private fun installXiaoAiHooks(classLoader: ClassLoader) {
        logInfo("Installing HyperEnhanced hooks in $PKG_XIAOAI")
        runCatching {
            val beanClass = classLoader.loadClass("com.miui.voiceassist.data.entities.CourseBeanEntity")
            val getDataMethod = beanClass.getDeclaredMethod("getData")
            val getCodeMethod = beanClass.getDeclaredMethod("getCode")

            hook(getCodeMethod).intercept { chain ->
                val injected = loadInjectedBean(classLoader, beanClass)
                if (injected != null) 0 else chain.proceed()
            }

            hook(getDataMethod).intercept { chain ->
                val injected = loadInjectedBean(classLoader, beanClass)
                if (injected != null) {
                    val dataField = runCatching {
                        beanClass.getDeclaredField("data").apply { isAccessible = true }.get(injected)
                    }.getOrNull()
                    if (dataField != null) {
                        return@intercept dataField
                    }
                }
                chain.proceed()
            }
            logInfo("Hooked CourseBeanEntity successfully")
        }.onFailure { t ->
            logError("Failed to hook CourseBeanEntity: ${t.message}", t)
        }
    }

    @Volatile
    private var cachedFileMtime: Long = -1L

    @Volatile
    private var cachedBean: Any? = null

    private fun loadInjectedBean(classLoader: ClassLoader, beanClass: Class<*>): Any? {
        val file = File(XIAOAI_INJECTED_COURSE_PATH)
        if (!file.exists() || !file.canRead()) return null
        val mtime = file.lastModified()
        if (mtime == cachedFileMtime && cachedBean != null) {
            return cachedBean
        }
        return runCatching {
            val rawJson = file.readText(Charsets.UTF_8)
            val gsonClass = classLoader.loadClass("com.google.gson.Gson")
            val gson = gsonClass.getDeclaredConstructor().newInstance()
            val fromJson = gsonClass.getMethod("fromJson", String::class.java, Class::class.java)
            val parsed = fromJson.invoke(gson, rawJson, beanClass)
            if (parsed != null) {
                cachedFileMtime = mtime
                cachedBean = parsed
            }
            parsed
        }.onFailure { t ->
            logError("Failed to deserialize injected course bean: ${t.message}", t)
        }.getOrNull()
    }

    private fun logInfo(msg: String) {
        runCatching {
            Log.i(TAG, msg)
            log(Log.INFO, TAG, msg)
        }
    }

    private fun logError(msg: String, t: Throwable) {
        runCatching {
            Log.e(TAG, msg, t)
            log(Log.ERROR, TAG, msg, t)
        }
    }

    companion object {
        private const val TAG = "HyperEnhancedHook"
        private const val PKG_XIAOAI = "com.miui.voiceassist"
        private const val PKG_CALENDAR = "com.android.calendar"
        private const val XIAOAI_INJECTED_COURSE_PATH =
            "/data/data/com.miui.voiceassist/files/hyper_enhanced_course_bean.json"
    }
}
