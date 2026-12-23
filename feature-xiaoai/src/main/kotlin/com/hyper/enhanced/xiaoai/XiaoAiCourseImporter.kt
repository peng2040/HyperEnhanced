package com.hyper.enhanced.xiaoai

import com.hyper.enhanced.ics.CourseScheduleModel
import com.hyper.enhanced.root.HyperOsEnvironment
import com.hyper.enhanced.root.RootShell

object XiaoAiCourseImporter {

    const val XIAOAI_INJECTED_COURSE_PATH =
        "/data/data/com.miui.voiceassist/files/hyper_enhanced_course_bean.json"
    const val XIAOAI_PENDING_CLOUD_IMPORT_PATH =
        "/data/data/com.miui.voiceassist/files/hyper_enhanced_pending_cloud_import.json"
    const val ACTION_UPDATE_COURSE_DATA = "com.miui.data.action.UPDATE_COURSE_DATA"
    const val ACTION_TIMETABLE_REFRESH = "com.xiaomi.voiceassistant.timeTableWidget.refresh"
    const val ACTION_WIDGET_CONFIG_CHANGED = "com.miui.timetable.config.action.APPWIDGET_CONFIG_CHANGED"

    suspend fun importSchedule(
        schedule: CourseScheduleModel,
        targetExistingTable: Boolean = false
    ): XiaoAiImportResult {
        if (!RootShell.isRootGranted()) {
            return XiaoAiImportResult(
                success = false,
                courseCount = 0,
                writtenPath = XIAOAI_INJECTED_COURSE_PATH,
                broadcastSent = false,
                errorMessage = "未获取 KernelSU Root 权限，请在 KernelSU 管理器中为 HyperEnhanced 授权"
            )
        }

        val rawPayload = XiaoAiCourseExporter.toJson(schedule)
        val pendingPayload = if (targetExistingTable && rawPayload.startsWith("{")) {
            """{"targetExistingTable":true,""" + rawPayload.substring(1)
        } else {
            rawPayload
        }
        val writeRes = RootShell.writeFileForPackage(
            targetPackage = HyperOsEnvironment.PKG_XIAOAI,
            targetPath = XIAOAI_INJECTED_COURSE_PATH,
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

        val pendingRes = RootShell.writeFileForPackage(
            targetPackage = HyperOsEnvironment.PKG_XIAOAI,
            targetPath = XIAOAI_PENDING_CLOUD_IMPORT_PATH,
            content = pendingPayload
        )
        if (!pendingRes.isSuccess) {
            return XiaoAiImportResult(
                success = false,
                courseCount = 0,
                writtenPath = XIAOAI_PENDING_CLOUD_IMPORT_PATH,
                broadcastSent = false,
                errorMessage = "写入小爱云端同步任务失败：${pendingRes.outputText}"
            )
        }

        val b1 = RootShell.sendBroadcastAsRoot(ACTION_UPDATE_COURSE_DATA, HyperOsEnvironment.PKG_XIAOAI)
        val b2 = RootShell.sendBroadcastAsRoot(ACTION_TIMETABLE_REFRESH, HyperOsEnvironment.PKG_XIAOAI)
        RootShell.sendBroadcastAsRoot(ACTION_WIDGET_CONFIG_CHANGED, HyperOsEnvironment.PKG_XIAOAI)

        return XiaoAiImportResult(
            success = true,
            courseCount = schedule.courses.size,
            writtenPath = XIAOAI_PENDING_CLOUD_IMPORT_PATH,
            broadcastSent = b1.isSuccess || b2.isSuccess
        )
    }
}
