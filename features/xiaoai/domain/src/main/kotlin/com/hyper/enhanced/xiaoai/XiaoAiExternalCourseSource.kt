package com.hyper.enhanced.xiaoai

import com.hyper.enhanced.contract.ExternalCourseSlot
import com.hyper.enhanced.contract.ExternalCourseSource
import com.hyper.enhanced.platform.rootapi.ScopedStoragePort
import java.time.LocalDate
import java.time.ZoneId

/**
 * [ExternalCourseSource] 实现：通过 [ScopedStoragePort] 读取小爱 `CourseData.xml`
 * 并展开为与小爱无关的 [ExternalCourseSlot]（默认覆盖今日与明日，含跨周周日→周一处理）。
 *
 * 由组装壳（`:app`）在启动期注入至 `features/reminder/domain`，消除域间横向耦合。
 */
class XiaoAiExternalCourseSource(
    private val storagePort: ScopedStoragePort,
    private val zoneId: ZoneId = ZoneId.systemDefault(),
    private val todayProvider: () -> LocalDate = { LocalDate.now(zoneId) }
) : ExternalCourseSource {

    override val sourceId: String = XiaoAiFeatureManifest.FEATURE_ID

    override suspend fun loadActiveCourses(): List<ExternalCourseSlot> {
        val today = todayProvider()
        return loadActiveCoursesForDates(listOf(today, today.plusDays(1)))
    }

    suspend fun loadActiveCoursesForDates(dates: List<LocalDate>): List<ExternalCourseSlot> {
        if (dates.isEmpty()) return emptyList()
        val res = storagePort.readScopedFile(XiaoAiFeatureManifest.SLOT_COURSE_DATA_XML)
        if (!res.isSuccess || res.stdout.isEmpty()) return emptyList()
        val xml = res.stdout.joinToString("\n")
        val parsed = XiaoAiCourseDataParser.parseCourseDataXml(
            xmlContent = xml,
            zoneId = zoneId,
            fallbackToday = dates.first()
        ) ?: return emptyList()
        if (parsed.courses.isEmpty()) return emptyList()
        return XiaoAiCourseDataParser.expandToExternalSlots(parsed, dates)
    }
}
