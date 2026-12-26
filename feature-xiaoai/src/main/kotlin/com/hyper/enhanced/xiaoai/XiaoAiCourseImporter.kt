package com.hyper.enhanced.xiaoai

import com.hyper.enhanced.ics.CourseScheduleModel
import com.hyper.enhanced.root.AllowedRootBroadcast
import com.hyper.enhanced.root.RootAction
import com.hyper.enhanced.root.RootCaller
import com.hyper.enhanced.root.RootRouter
import com.hyper.enhanced.root.XiaoAiCourseFileSlot
import org.json.JSONObject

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
        if (schedule.courses.isEmpty()) {
            return XiaoAiImportResult(
                success = false,
                courseCount = 0,
                writtenPath = XIAOAI_INJECTED_COURSE_PATH,
                broadcastSent = false,
                errorMessage = "课程表为空，已取消导入以保护现有小爱课表"
            )
        }
        if (!RootRouter.isRootGranted(RootCaller.FEATURE_XIAOAI)) {
            return XiaoAiImportResult(
                success = false,
                courseCount = 0,
                writtenPath = XIAOAI_INJECTED_COURSE_PATH,
                broadcastSent = false,
                errorMessage = "未获取 KernelSU Root 权限，请在 KernelSU 管理器中为 HyperEnhanced 授权"
            )
        }

        val rawPayload = XiaoAiCourseExporter.toJson(schedule)
        val pendingPayload = if (targetExistingTable) {
            runCatching {
                JSONObject(rawPayload).put("targetExistingTable", true).toString()
            }.getOrDefault(rawPayload)
        } else {
            rawPayload
        }
        val writeRes = RootRouter.dispatch(
            RootAction.WriteXiaoAiCourseFile(
                slot = XiaoAiCourseFileSlot.INJECTED_COURSE,
                content = rawPayload
            ),
            RootCaller.FEATURE_XIAOAI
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

        val pendingRes = RootRouter.dispatch(
            RootAction.WriteXiaoAiCourseFile(
                slot = XiaoAiCourseFileSlot.PENDING_CLOUD_IMPORT,
                content = pendingPayload
            ),
            RootCaller.FEATURE_XIAOAI
        )
        if (!pendingRes.isSuccess) {
            // Roll back local override so widget doesn't get stuck on stale data without cloud sync
            RootRouter.dispatch(RootAction.RollbackXiaoAiInjectedCourse, RootCaller.FEATURE_XIAOAI)
            return XiaoAiImportResult(
                success = false,
                courseCount = 0,
                writtenPath = XIAOAI_PENDING_CLOUD_IMPORT_PATH,
                broadcastSent = false,
                errorMessage = "写入小爱云端同步任务失败：${pendingRes.outputText}"
            )
        }

        val b1 = RootRouter.dispatch(
            RootAction.SendWhitelistedBroadcast(AllowedRootBroadcast.XIAOAI_UPDATE_COURSE_DATA),
            RootCaller.FEATURE_XIAOAI
        )
        val b2 = RootRouter.dispatch(
            RootAction.SendWhitelistedBroadcast(AllowedRootBroadcast.XIAOAI_TIMETABLE_REFRESH),
            RootCaller.FEATURE_XIAOAI
        )
        val b3 = RootRouter.dispatch(
            RootAction.SendWhitelistedBroadcast(AllowedRootBroadcast.XIAOAI_WIDGET_CONFIG_CHANGED),
            RootCaller.FEATURE_XIAOAI
        )

        return XiaoAiImportResult(
            success = true,
            courseCount = schedule.courses.size,
            writtenPath = XIAOAI_PENDING_CLOUD_IMPORT_PATH,
            broadcastSent = b1.isSuccess || b2.isSuccess || b3.isSuccess
        )
    }
}
