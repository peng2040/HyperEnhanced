package com.hyper.enhanced.hook

import android.util.Log
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class HyperEnhancedHookEntry : XposedModule() {

    private val hookedWebViewClients = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var cachedFileMtime: Long = -1L

    @Volatile
    private var cachedBean: Any? = null

    @Volatile
    private var cachedJsonMtime: Long = -1L

    @Volatile
    private var cachedRawJson: String? = null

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
        installCourseBeanHooks(classLoader)
        installXiaoAiWebViewHooks()
    }

    private fun installCourseBeanHooks(classLoader: ClassLoader) {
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

    private fun installXiaoAiWebViewHooks() {
        runCatching {
            val setClientMethod = WebView::class.java.getDeclaredMethod(
                "setWebViewClient",
                WebViewClient::class.java
            )
            hook(setClientMethod).intercept { chain ->
                val client = chain.getArg(0) as? WebViewClient
                if (client != null) {
                    hookWebViewClientClass(client.javaClass)
                }
                chain.proceed()
            }
            logInfo("Hooked WebView.setWebViewClient successfully")
        }.onFailure { t ->
            logError("Failed to hook WebView.setWebViewClient: ${t.message}", t)
        }
    }

    private fun hookWebViewClientClass(clientClass: Class<*>) {
        val className = clientClass.name
        if (!hookedWebViewClients.add(className)) return
        val targetMethod = findShouldInterceptRequest(clientClass) ?: return
        runCatching {
            hook(targetMethod).intercept { chain ->
                val request = chain.getArg(1) as? WebResourceRequest
                if (request != null) {
                    val intercepted = tryInterceptCourseApi(request)
                    if (intercepted != null) {
                        return@intercept intercepted
                    }
                }
                chain.proceed()
            }
            logInfo("Hooked $className.shouldInterceptRequest")
        }.onFailure { t ->
            logError("Failed to hook $className.shouldInterceptRequest: ${t.message}", t)
        }
    }

    private fun findShouldInterceptRequest(startClass: Class<*>): java.lang.reflect.Method? {
        var current: Class<*>? = startClass
        while (current != null && current != Any::class.java) {
            val found = runCatching {
                current.getDeclaredMethod(
                    "shouldInterceptRequest",
                    WebView::class.java,
                    WebResourceRequest::class.java
                )
            }.getOrNull()
            if (found != null) return found
            current = current.superclass
        }
        return null
    }

    private fun tryInterceptCourseApi(request: WebResourceRequest): WebResourceResponse? {
        val method = request.method.orEmpty()
        if (!method.equals("GET", ignoreCase = true)) return null
        val path = request.url?.path.orEmpty()
        val isTables = path.contains("/course-multi/tables") || path.contains("/course/tables")
        val isSingleTable = !isTables && (path.contains("/course-multi/table") || path.contains("/course/table"))
        if (!isTables && !isSingleTable) return null

        val rawJson = loadInjectedRawJson() ?: return null
        val responseBody = if (isTables) {
            buildTablesEnvelope(rawJson) ?: return null
        } else {
            rawJson
        }
        val origin = request.requestHeaders?.entries
            ?.firstOrNull { it.key.equals("Origin", ignoreCase = true) }
            ?.value
            ?.takeIf { it.isNotBlank() }
            ?: DEFAULT_ORIGIN

        val headers = mapOf(
            "Access-Control-Allow-Origin" to origin,
            "Access-Control-Allow-Credentials" to "true",
            "Cache-Control" to "no-store",
            "Content-Type" to "application/json; charset=utf-8"
        )
        logInfo("Intercepted H5 course API: $path (tables=$isTables)")
        return WebResourceResponse(
            "application/json",
            "UTF-8",
            200,
            "OK",
            headers,
            ByteArrayInputStream(responseBody.toByteArray(Charsets.UTF_8))
        )
    }

    private fun buildTablesEnvelope(rawJson: String): String? {
        return runCatching {
            val root = JSONObject(rawJson)
            val dataObj = root.optJSONObject("data") ?: return null
            val wrapper = JSONObject()
            wrapper.put("code", 0)
            wrapper.put("data", JSONArray().put(dataObj))
            wrapper.toString()
        }.onFailure { t ->
            logError("Failed to build /course-multi/tables envelope: ${t.message}", t)
        }.getOrNull()
    }

    private fun loadInjectedRawJson(): String? {
        val file = File(XIAOAI_INJECTED_COURSE_PATH)
        if (!file.exists() || !file.canRead()) return null
        val mtime = file.lastModified()
        if (mtime == cachedJsonMtime && cachedRawJson != null) {
            return cachedRawJson
        }
        return runCatching {
            val text = file.readText(Charsets.UTF_8)
            cachedJsonMtime = mtime
            cachedRawJson = text
            text
        }.onFailure { t ->
            logError("Failed to read injected course json: ${t.message}", t)
        }.getOrNull()
    }

    private fun loadInjectedBean(classLoader: ClassLoader, beanClass: Class<*>): Any? {
        val file = File(XIAOAI_INJECTED_COURSE_PATH)
        if (!file.exists() || !file.canRead()) return null
        val mtime = file.lastModified()
        if (mtime == cachedFileMtime && cachedBean != null) {
            return cachedBean
        }
        return runCatching {
            val rawJson = loadInjectedRawJson() ?: return null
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
        private const val DEFAULT_ORIGIN = "https://i.xiaomixiaoai.com"
        private const val XIAOAI_INJECTED_COURSE_PATH =
            "/data/data/com.miui.voiceassist/files/hyper_enhanced_course_bean.json"
    }
}
