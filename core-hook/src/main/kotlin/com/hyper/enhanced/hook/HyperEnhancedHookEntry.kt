package com.hyper.enhanced.hook

import android.net.Uri
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

class HyperEnhancedHookEntry : XposedModule() {

    private val hookedWebViewClients = ConcurrentHashMap.newKeySet<String>()
    private val cloudImportLock = Any()

    @Volatile
    private var cachedFileMtime: Long = -1L

    @Volatile
    private var cachedBean: Any? = null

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
        hookWebViewClientClass(WebViewClient::class.java)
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
                    runCatching {
                        maybeTriggerCloudImport(request)
                    }.onFailure { t ->
                        logError("Cloud import check failed: ${t.message}", t)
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

    private fun maybeTriggerCloudImport(request: WebResourceRequest) {
        val uri = request.url ?: return
        val path = uri.path.orEmpty()
        if (!path.contains("/course-multi-auth/") && !path.contains("/course-multi/")) return

        val pendingFile = File(XIAOAI_PENDING_CLOUD_IMPORT_PATH)
        if (!pendingFile.exists() || !pendingFile.canRead()) return

        synchronized(cloudImportLock) {
            if (!pendingFile.exists() || !pendingFile.canRead()) return
            logInfo("Detected XiaoAi course API ($path), starting cloud multi-table import")
            performCloudMultiTableImport(uri, request.requestHeaders.orEmpty(), pendingFile)
        }
    }

    private fun performCloudMultiTableImport(
        uri: Uri,
        requestHeaders: Map<String, String>,
        pendingFile: File
    ) {
        val report = StringBuilder()
        report.appendLine("triggerUri=$uri")
        val scheme = uri.scheme ?: "https"
        val host = uri.host ?: return
        val path = uri.path.orEmpty()
        val apiSegment = if (path.contains("/course-multi-auth/")) "/course-multi-auth" else "/course-multi"
        val prefix = "$scheme://$host$apiSegment"
        val authHeader = requestHeaders.entries
            .firstOrNull { it.key.equals("Authorization", ignoreCase = true) }
            ?.value
            ?.takeIf { it.isNotBlank() }
        val cookieHeader = runCatching {
            CookieManager.getInstance().getCookie(uri.toString())
        }.getOrNull()?.takeIf { it.isNotBlank() }

        report.appendLine("prefix=$prefix hasAuth=${authHeader != null} hasCookie=${cookieHeader != null}")

        val rawJson = pendingFile.readText(Charsets.UTF_8)
        val root = JSONObject(rawJson)
        val dataObj = root.optJSONObject("data") ?: run {
            report.appendLine("ERROR: missing data object in pending json")
            writeResultLog(report.toString())
            return
        }
        val tableName = dataObj.optString("name", "导入课程表").ifBlank { "导入课程表" }
        val targetExistingTable = root.optBoolean("targetExistingTable", false)
        val coursesArray = dataObj.optJSONArray("courses") ?: JSONArray()
        val settingObj = dataObj.optJSONObject("setting") ?: JSONObject()

        // Step 0: Query existing tables to discover active ctId and check if target table already exists
        val step0 = executeGetRequest(
            urlString = "$prefix/tables?sourceName=$SOURCE_NAME",
            authHeader = authHeader,
            cookieHeader = cookieHeader,
            origin = "$scheme://$host"
        )
        report.appendLine("step0 GET /tables code=${step0.first} body=${step0.second.take(400)}")
        val existingNames = mutableSetOf<String>()
        val existingByName = mutableMapOf<String, Long>()
        val oldCurrentCtId = runCatching {
            val tablesArr = JSONObject(step0.second).optJSONArray("data") ?: return@runCatching null
            var activeId: Long? = null
            for (i in 0 until tablesArr.length()) {
                val tbl = tablesArr.optJSONObject(i) ?: continue
                val tName = tbl.optString("name")
                val tId = tbl.optLong("id", -1L)
                if (tName.isNotBlank()) {
                    existingNames += tName
                    if (tId > 0L) existingByName[tName] = tId
                }
                if (activeId == null && tbl.optInt("current", 0) == 1 && tId > 0L) {
                    activeId = tId
                }
            }
            activeId
        }.getOrNull()

        var targetCtId: Long = -1L
        var resolvedTableName = tableName
        val matchedExistingId = existingByName[tableName]

        // Reuse matching existing table if explicitly requested OR if it currently has 0 courses
        if (matchedExistingId != null && matchedExistingId > 0L) {
            val probeExisting = executeGetRequest(
                urlString = "$prefix/table?ctId=$matchedExistingId&sourceName=$SOURCE_NAME",
                authHeader = authHeader,
                cookieHeader = cookieHeader,
                origin = "$scheme://$host"
            )
            val existingCourses = runCatching {
                JSONObject(probeExisting.second).optJSONObject("data")?.optJSONArray("courses")
            }.getOrNull()
            val existingCourseCount = existingCourses?.length() ?: 0
            report.appendLine("matchedExisting ctId=$matchedExistingId existingCourses=$existingCourseCount targetExisting=$targetExistingTable")
            if (targetExistingTable || existingCourseCount == 0) {
                targetCtId = matchedExistingId
                if (existingCourseCount > 0 && existingCourses != null) {
                    var deleted = 0
                    for (i in 0 until existingCourses.length()) {
                        val cid = existingCourses.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() } ?: continue
                        val delBody = JSONObject()
                            .put("ctId", targetCtId)
                            .put("id", cid)
                            .put("sourceName", SOURCE_NAME)
                        val delRes = executeJsonRequest(
                            urlString = "$prefix/courseInfo",
                            method = "DELETE",
                            bodyJson = delBody.toString(),
                            authHeader = authHeader,
                            cookieHeader = cookieHeader,
                            origin = "$scheme://$host"
                        )
                        if (delRes.first == 200) deleted++
                    }
                    report.appendLine("cleared stale courses in existing table: deleted=$deleted/$existingCourseCount")
                }
            }
        }

        if (targetCtId <= 0L) {
            resolvedTableName = generateUniqueTableName(tableName, existingNames)
            report.appendLine("oldCurrentCtId=$oldCurrentCtId uniqueTableName=$resolvedTableName existingCount=${existingNames.size}")

            // Step 1: Create a new independent table (unique name avoids code=116 repeat request)
            val createBody = JSONObject()
                .put("name", resolvedTableName)
                .put("current", 0)
                .put("sourceName", SOURCE_NAME)
            val step1 = executeJsonRequest(
                urlString = "$prefix/table",
                method = "POST",
                bodyJson = createBody.toString(),
                authHeader = authHeader,
                cookieHeader = cookieHeader,
                origin = "$scheme://$host"
            )
            report.appendLine("step1 POST /table code=${step1.first} body=${step1.second.take(300)}")
            val step1Json = runCatching { JSONObject(step1.second) }.getOrNull()
            val newCtId = step1Json?.optLong("data", -1L) ?: -1L
            val step1Ok = step1.first == 200 && step1Json?.optInt("code", -1) == 0 && newCtId > 0L

            if (!step1Ok) {
                writeResultLog(report.toString())
                return
            }
            targetCtId = newCtId
        }

        // Step 2: Switch to target table FIRST (matches official umi.js import order before courseInfos/PUT table!)
        if (oldCurrentCtId != null && oldCurrentCtId > 0L && oldCurrentCtId != targetCtId) {
            val switchBody = JSONObject()
                .put("toCtId", targetCtId)
                .put("fromCtId", oldCurrentCtId)
                .put("sourceName", SOURCE_NAME)
            val step2Switch = executeJsonRequest(
                urlString = "$prefix/table_switch",
                method = "POST",
                bodyJson = switchBody.toString(),
                authHeader = authHeader,
                cookieHeader = cookieHeader,
                origin = "$scheme://$host"
            )
            report.appendLine("step2 POST /table_switch code=${step2Switch.first} body=${step2Switch.second.take(300)}")
        } else if (oldCurrentCtId == null) {
            val currentBody = JSONObject()
                .put("ctId", targetCtId)
                .put("sourceName", SOURCE_NAME)
            val step2Current = executeJsonRequest(
                urlString = "$prefix/table_current",
                method = "POST",
                bodyJson = currentBody.toString(),
                authHeader = authHeader,
                cookieHeader = cookieHeader,
                origin = "$scheme://$host"
            )
            report.appendLine("step2 POST /table_current code=${step2Current.first} body=${step2Current.second.take(300)}")
        } else {
            report.appendLine("step2 table already active ctId=$targetCtId")
        }

        // Step 3: Batch upload courses into the active target table
        val uploadCourses = JSONArray()
        for (i in 0 until coursesArray.length()) {
            val c = coursesArray.optJSONObject(i) ?: continue
            val item = JSONObject()
                .put("name", c.optString("name"))
                .put("position", c.optString("position"))
                .put("teacher", c.optString("teacher"))
                .put("day", c.optInt("day", 1))
                .put("sections", c.optString("sections"))
                .put("weeks", c.optString("weeks"))
                .put("style", c.optString("style"))
            uploadCourses.put(item)
        }
        val batchBody = JSONObject()
            .put("ctId", targetCtId)
            .put("courses", uploadCourses)
            .put("sourceName", SOURCE_NAME)
        val step3Courses = executeJsonRequest(
            urlString = "$prefix/courseInfos",
            method = "POST",
            bodyJson = batchBody.toString(),
            authHeader = authHeader,
            cookieHeader = cookieHeader,
            origin = "$scheme://$host"
        )
        report.appendLine("step3 POST /courseInfos code=${step3Courses.first} count=${uploadCourses.length()} body=${step3Courses.second.take(300)}")
        val step3Json = runCatching { JSONObject(step3Courses.second) }.getOrNull()
        val step3Ok = step3Courses.first == 200 && step3Json?.optInt("code", -1) == 0

        if (!step3Ok) {
            writeResultLog(report.toString())
            return
        }

        // Step 4a: Query target table setting id (required by PUT /table)
        val step4a = executeGetRequest(
            urlString = "$prefix/table?ctId=$targetCtId&sourceName=$SOURCE_NAME",
            authHeader = authHeader,
            cookieHeader = cookieHeader,
            origin = "$scheme://$host"
        )
        val settingId = runCatching {
            val d = JSONObject(step4a.second).optJSONObject("data")
            val s = d?.optJSONObject("setting")
            s?.optLong("id", 1L)?.takeIf { it > 0L } ?: 1L
        }.getOrDefault(1L)
        report.appendLine("step4a GET /table settingId=$settingId code=${step4a.first}")

        // Step 4b: Update semester start, total weeks, segment counts (morning/afternoon+noon/night), and section times
        val startSemesterStr = settingObj.optString("startSemester")
        val startSemesterNum = startSemesterStr.toLongOrNull() ?: 0L
        val hasWeekend = (0 until coursesArray.length()).any { idx ->
            (coursesArray.optJSONObject(idx)?.optInt("day", 1) ?: 1) > 5
        }
        val sectionsArr = JSONArray()
        runCatching {
            val rawSections = JSONArray(settingObj.optString("sectionTimes", "[]"))
            for (i in 0 until rawSections.length()) {
                val sec = rawSections.optJSONObject(i) ?: continue
                sectionsArr.put(
                    JSONObject()
                        .put("i", sec.optInt("i", i + 1))
                        .put("s", sec.optString("s"))
                        .put("e", sec.optString("e"))
                )
            }
        }
        val totalSections = sectionsArr.length()
        val (morningNum, afternoonNum, nightNum) = if (totalSections == 0) {
            Triple(5, 5, 5)
        } else {
            var m = 0
            var a = 0
            var n = 0
            for (i in 0 until totalSections) {
                val sMin = parseHhMmToMinutes(sectionsArr.optJSONObject(i)?.optString("s").orEmpty())
                when {
                    sMin < 12 * 60 + 30 -> m++
                    sMin < 19 * 60 -> a++
                    else -> n++
                }
            }
            Triple(m, a, n)
        }
        report.appendLine("segments=$morningNum/$afternoonNum/$nightNum totalSections=$totalSections isWeekend=${if (hasWeekend) 1 else 0}")
        val extendJson = JSONObject()
            .put("startSemester", startSemesterNum)
            .put("degree", "本科/专科")
            .put("showNotInWeek", true)
            .put("bgSetting", JSONObject().put("name", "default").put("opacity", 1))
        val nestedSetting = JSONObject()
            .put("id", settingId)
            .put("presentWeek", settingObj.optInt("presentWeek", 1))
            .put("totalWeek", settingObj.optInt("totalWeek", 20))
            .put("isWeekend", if (hasWeekend) 1 else 0)
            .put("morningNum", morningNum)
            .put("afternoonNum", afternoonNum)
            .put("nightNum", nightNum)
            .put("speak", 1)
            .put("weekStart", settingObj.optInt("weekStart", 1))
            .put("extend", extendJson.toString())
            .put("startSemester", startSemesterStr)
            .put("school", "{}")
            .put("sections", sectionsArr.toString())
        val updateBody = JSONObject()
            .put("ctId", targetCtId)
            .put("name", resolvedTableName)
            .put("setting", nestedSetting)
            .put("sourceName", SOURCE_NAME)
        val step4b = executeJsonRequest(
            urlString = "$prefix/table",
            method = "PUT",
            bodyJson = updateBody.toString(),
            authHeader = authHeader,
            cookieHeader = cookieHeader,
            origin = "$scheme://$host"
        )
        report.appendLine("step4b PUT /table code=${step4b.first} body=${step4b.second.take(300)}")

        // Step 5: Readback verification from cloud server
        val step5Verify = executeGetRequest(
            urlString = "$prefix/table?ctId=$targetCtId&sourceName=$SOURCE_NAME",
            authHeader = authHeader,
            cookieHeader = cookieHeader,
            origin = "$scheme://$host"
        )
        runCatching {
            val vData = JSONObject(step5Verify.second).optJSONObject("data")
            val vCourses = vData?.optJSONArray("courses")?.length() ?: -1
            val vSetting = vData?.optJSONObject("setting")
            report.appendLine(
                "step5 VERIFY GET /table code=${step5Verify.first} name=${vData?.optString("name")} " +
                    "courses=$vCourses seg=${vSetting?.optInt("morningNum")}/${vSetting?.optInt("afternoonNum")}/${vSetting?.optInt("nightNum")} " +
                    "totalWeek=${vSetting?.optInt("totalWeek")} startSemester=${vSetting?.optString("startSemester")}"
            )
            report.appendLine("step5 sectionTimes=${vSetting?.optString("sectionTimes")}")
        }.onFailure {
            report.appendLine("step5 VERIFY parse error: ${it.message}")
        }

        // Cleanup pending & local fallback so both fullscreen page and widget read real cloud data
        runCatching { pendingFile.delete() }
        runCatching { File(XIAOAI_INJECTED_COURSE_PATH).delete() }
        cachedBean = null
        cachedFileMtime = -1L
        report.appendLine("SUCCESS: cloud table ready ctId=$targetCtId name=$resolvedTableName")
        writeResultLog(report.toString())
        logInfo("Cloud multi-table import completed! ctId=$targetCtId name=$resolvedTableName")
    }

    private fun executeGetRequest(
        urlString: String,
        authHeader: String?,
        cookieHeader: String?,
        origin: String
    ): Pair<Int, String> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 10000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Origin", origin)
                if (!authHeader.isNullOrBlank()) {
                    setRequestProperty("Authorization", authHeader)
                }
                if (!cookieHeader.isNullOrBlank()) {
                    setRequestProperty("Cookie", cookieHeader)
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            code to text
        } catch (t: Throwable) {
            -1 to (t.message ?: t.javaClass.simpleName)
        } finally {
            conn?.disconnect()
        }
    }

    private fun executeJsonRequest(
        urlString: String,
        method: String,
        bodyJson: String,
        authHeader: String?,
        cookieHeader: String?,
        origin: String
    ): Pair<Int, String> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 8000
                readTimeout = 10000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Origin", origin)
                if (!authHeader.isNullOrBlank()) {
                    setRequestProperty("Authorization", authHeader)
                }
                if (!cookieHeader.isNullOrBlank()) {
                    setRequestProperty("Cookie", cookieHeader)
                }
            }
            conn.outputStream.use { out ->
                out.write(bodyJson.toByteArray(Charsets.UTF_8))
                out.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            code to text
        } catch (t: Throwable) {
            -1 to (t.message ?: t.javaClass.simpleName)
        } finally {
            conn?.disconnect()
        }
    }

    private fun generateUniqueTableName(baseName: String, existingNames: Set<String>): String {
        if (baseName !in existingNames) return baseName
        var suffix = 2
        while (suffix < 100) {
            val candidate = "$baseName ($suffix)"
            if (candidate !in existingNames) return candidate
            suffix++
        }
        return "$baseName (${System.currentTimeMillis() % 10000})"
    }

    private fun parseHhMmToMinutes(hhmm: String): Int {
        val parts = hhmm.split(":")
        if (parts.size != 2) return 0
        val h = parts[0].toIntOrNull() ?: 0
        val m = parts[1].toIntOrNull() ?: 0
        return h * 60 + m
    }

    private fun writeResultLog(content: String) {
        runCatching {
            File(XIAOAI_CLOUD_IMPORT_RESULT_PATH).writeText(content, Charsets.UTF_8)
        }
    }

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
        private const val SOURCE_NAME = "course-app-miui"
        private const val XIAOAI_INJECTED_COURSE_PATH =
            "/data/data/com.miui.voiceassist/files/hyper_enhanced_course_bean.json"
        private const val XIAOAI_PENDING_CLOUD_IMPORT_PATH =
            "/data/data/com.miui.voiceassist/files/hyper_enhanced_pending_cloud_import.json"
        private const val XIAOAI_CLOUD_IMPORT_RESULT_PATH =
            "/data/data/com.miui.voiceassist/files/hyper_enhanced_cloud_import_result.txt"
    }
}
