package com.hyper.enhanced.xiaoai

import com.hyper.enhanced.ics.CourseScheduleModel
import com.hyper.enhanced.platform.rootapi.ScopedBroadcastPort
import com.hyper.enhanced.platform.rootapi.ScopedStoragePort
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

object XiaoAiCourseImporter {

    const val XIAOAI_INJECTED_COURSE_PATH = XiaoAiFeatureManifest.PATH_INJECTED_COURSE
    const val XIAOAI_PENDING_CLOUD_IMPORT_PATH = XiaoAiFeatureManifest.PATH_PENDING_CLOUD_IMPORT
    const val ACTION_UPDATE_COURSE_DATA = XiaoAiFeatureManifest.ACTION_UPDATE_COURSE_DATA
    const val ACTION_TIMETABLE_REFRESH = XiaoAiFeatureManifest.ACTION_TIMETABLE_REFRESH
    const val ACTION_WIDGET_CONFIG_CHANGED = XiaoAiFeatureManifest.ACTION_WIDGET_CONFIG_CHANGED

    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var defaultStoragePort: ScopedStoragePort? = null

    @Volatile
    private var defaultBroadcastPort: ScopedBroadcastPort? = null

    fun setPorts(storagePort: ScopedStoragePort?, broadcastPort: ScopedBroadcastPort?) {
        defaultStoragePort = storagePort
        defaultBroadcastPort = broadcastPort
    }

    suspend fun importSchedule(
        schedule: CourseScheduleModel,
        targetExistingTable: Boolean = false,
        storagePort: ScopedStoragePort? = defaultStoragePort,
        broadcastPort: ScopedBroadcastPort? = defaultBroadcastPort
    ): XiaoAiImportResult {
        if (schedule.courses.isEmpty()) {
            return XiaoAiImportResult(
                success = false,
                courseCount = 0,
                writtenPath = XIAOAI_INJECTED_COURSE_PATH,
                broadcastSent = false,
                errorMessage = "课程表为空，已取消导入以保护现有小爱课表"
            )
        }
        val storage = storagePort ?: return XiaoAiImportResult(
            success = false,
            courseCount = 0,
            writtenPath = XIAOAI_INJECTED_COURSE_PATH,
            broadcastSent = false,
            errorMessage = "未注入 ScopedStoragePort，无法写入小爱课程表槽位"
        )
        val broadcast = broadcastPort ?: return XiaoAiImportResult(
            success = false,
            courseCount = 0,
            writtenPath = XIAOAI_INJECTED_COURSE_PATH,
            broadcastSent = false,
            errorMessage = "未注入 ScopedBroadcastPort，无法触发小爱课表刷新"
        )

        val rawPayload = XiaoAiCourseExporter.toJson(schedule)
        val pendingPayload = if (targetExistingTable) {
            markTargetExistingTable(rawPayload)
        } else {
            rawPayload
        }

        val writeRes = storage.writeScopedFile(
            slotId = XiaoAiFeatureManifest.SLOT_INJECTED_COURSE,
            content = rawPayload
        )
        if (!writeRes.isSuccess) {
            return XiaoAiImportResult(
                success = false,
                courseCount = 0,
                writtenPath = XIAOAI_INJECTED_COURSE_PATH,
                broadcastSent = false,
                errorMessage = "写入小爱课程表本地数据失败：${writeRes.outputText}"
            )
        }

        val pendingRes = storage.writeScopedFile(
            slotId = XiaoAiFeatureManifest.SLOT_PENDING_CLOUD_IMPORT,
            content = pendingPayload
        )
        if (!pendingRes.isSuccess) {
            // Roll back local override so widget doesn't get stuck on stale data without cloud sync
            storage.deleteScopedFile(XiaoAiFeatureManifest.SLOT_INJECTED_COURSE)
            return XiaoAiImportResult(
                success = false,
                courseCount = 0,
                writtenPath = XIAOAI_PENDING_CLOUD_IMPORT_PATH,
                broadcastSent = false,
                errorMessage = "写入小爱云端同步任务失败：${pendingRes.outputText}"
            )
        }

        val b1 = broadcast.sendScopedBroadcast(XiaoAiFeatureManifest.BROADCAST_UPDATE_COURSE_DATA)
        val b2 = broadcast.sendScopedBroadcast(XiaoAiFeatureManifest.BROADCAST_TIMETABLE_REFRESH)
        val b3 = broadcast.sendScopedBroadcast(XiaoAiFeatureManifest.BROADCAST_WIDGET_CONFIG_CHANGED)

        return XiaoAiImportResult(
            success = true,
            courseCount = schedule.courses.size,
            writtenPath = XIAOAI_PENDING_CLOUD_IMPORT_PATH,
            broadcastSent = b1.isSuccess || b2.isSuccess || b3.isSuccess
        )
    }

    internal fun markTargetExistingTable(rawPayload: String): String {
        return runCatching {
            val obj = json.parseToJsonElement(rawPayload).jsonObject
            val updated = LinkedHashMap(obj)
            updated["targetExistingTable"] = JsonPrimitive(true)
            JsonObject(updated).toString()
        }.getOrDefault(rawPayload)
    }
}
