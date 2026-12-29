package com.hyper.enhanced.xiaoai

import com.hyper.enhanced.platform.rootapi.RootPortResult
import com.hyper.enhanced.platform.rootapi.ScopedStoragePort
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

class XiaoAiCourseDataParserTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    @Test
    fun `parses real XiaoAi CourseData xml and expands exact week courses`() {
        val sampleXml = """
            <?xml version='1.0' encoding='utf-8' standalone='yes' ?>
            <map>
                <string name="weekCourseBean">{&quot;code&quot;:0,&quot;data&quot;:{&quot;id&quot;:33516876,&quot;name&quot;:&quot;大一上 test&quot;,&quot;courses&quot;:[{&quot;ctId&quot;:33516876,&quot;day&quot;:1,&quot;id&quot;:&quot;101&quot;,&quot;name&quot;:&quot;高等数学AⅠ&quot;,&quot;position&quot;:&quot;4208&quot;,&quot;sections&quot;:&quot;1,2&quot;,&quot;teacher&quot;:&quot;王雪琴&quot;,&quot;weeks&quot;:&quot;4,5,6&quot;},{&quot;ctId&quot;:33516876,&quot;day&quot;:1,&quot;id&quot;:&quot;102&quot;,&quot;name&quot;:&quot;离散数学&quot;,&quot;position&quot;:&quot;4106&quot;,&quot;sections&quot;:&quot;8,9&quot;,&quot;teacher&quot;:&quot;项灿&quot;,&quot;weeks&quot;:&quot;4,5&quot;}],&quot;setting&quot;:{&quot;presentWeek&quot;:4,&quot;sectionTimes&quot;:&quot;[{\&quot;i\&quot;:1,\&quot;s\&quot;:\&quot;08:00\&quot;,\&quot;e\&quot;:\&quot;08:40\&quot;},{\&quot;i\&quot;:2,\&quot;s\&quot;:\&quot;08:45\&quot;,\&quot;e\&quot;:\&quot;09:25\&quot;},{\&quot;i\&quot;:8,\&quot;s\&quot;:\&quot;14:30\&quot;,\&quot;e\&quot;:\&quot;15:10\&quot;},{\&quot;i\&quot;:9,\&quot;s\&quot;:\&quot;15:15\&quot;,\&quot;e\&quot;:\&quot;15:55\&quot;}]&quot;,&quot;startSemester&quot;:&quot;1788105600000&quot;,&quot;totalWeek&quot;:20,&quot;weekStart&quot;:1}}}</string>
            </map>
        """.trimIndent()

        val parsed = XiaoAiCourseDataParser.parseCourseDataXml(sampleXml, zone)
        assertNotNull(parsed)
        parsed!!
        assertEquals("大一上 test", parsed.tableName)
        assertEquals(LocalDate.of(2026, 8, 31), parsed.semesterStartMonday)
        assertEquals(2, parsed.courses.size)

        // Week 4 Monday = 2026-08-31 + 21 days = 2026-09-21
        val week4Mon = LocalDate.of(2026, 9, 21)
        val expanded = XiaoAiCourseDataParser.expandToExternalSlots(parsed, listOf(week4Mon))
        assertEquals(2, expanded.size)
        assertEquals("高等数学AⅠ", expanded[0].name)
        assertEquals("08:00", expanded[0].startTime)
        assertEquals("09:25", expanded[0].endTime)
        assertEquals(listOf(4), expanded[0].weeks)
        assertEquals("离散数学", expanded[1].name)
        assertEquals("14:30", expanded[1].startTime)
        assertEquals("15:55", expanded[1].endTime)
    }

    @Test
    fun `respects sunday weekStart when parsing XiaoAi CourseData xml`() {
        val xml = """
            <?xml version='1.0' encoding='utf-8' standalone='yes' ?>
            <map>
                <string name="weekCourseBean">{&quot;code&quot;:0,&quot;data&quot;:{&quot;id&quot;:1,&quot;name&quot;:&quot;周日表&quot;,&quot;courses&quot;:[{&quot;ctId&quot;:1,&quot;day&quot;:7,&quot;id&quot;:&quot;201&quot;,&quot;name&quot;:&quot;周日实验&quot;,&quot;position&quot;:&quot;A101&quot;,&quot;sections&quot;:&quot;1,2&quot;,&quot;teacher&quot;:&quot;李&quot;,&quot;weeks&quot;:&quot;1&quot;}],&quot;setting&quot;:{&quot;presentWeek&quot;:1,&quot;startSemester&quot;:&quot;1788019200000&quot;,&quot;totalWeek&quot;:20,&quot;weekStart&quot;:7}}}</string>
            </map>
        """.trimIndent()
        val parsed = XiaoAiCourseDataParser.parseCourseDataXml(xml, ZoneId.of("America/New_York"))!!
        assertEquals(LocalDate.of(2026, 8, 30), parsed.semesterStartMonday)
        assertEquals(DayOfWeek.SUNDAY, parsed.weekStartDay)
    }

    @Test
    fun `external course source handles sunday to monday week rollover via ScopedStoragePort`() = runTest {
        val xml = """
            <map>
                <string name="weekCourseBean">{&quot;code&quot;:0,&quot;data&quot;:{&quot;id&quot;:10,&quot;name&quot;:&quot;跨周测试&quot;,&quot;courses&quot;:[{&quot;day&quot;:7,&quot;id&quot;:&quot;c1&quot;,&quot;name&quot;:&quot;周日选修&quot;,&quot;position&quot;:&quot;B101&quot;,&quot;sections&quot;:&quot;1,2&quot;,&quot;teacher&quot;:&quot;张&quot;,&quot;weeks&quot;:&quot;4&quot;},{&quot;day&quot;:1,&quot;id&quot;:&quot;c2&quot;,&quot;name&quot;:&quot;周一高数&quot;,&quot;position&quot;:&quot;A202&quot;,&quot;sections&quot;:&quot;1,2&quot;,&quot;teacher&quot;:&quot;王&quot;,&quot;weeks&quot;:&quot;5&quot;},{&quot;day&quot;:1,&quot;id&quot;:&quot;c3&quot;,&quot;name&quot;:&quot;过期课程&quot;,&quot;position&quot;:&quot;C303&quot;,&quot;sections&quot;:&quot;3,4&quot;,&quot;teacher&quot;:&quot;赵&quot;,&quot;weeks&quot;:&quot;4&quot;}],&quot;setting&quot;:{&quot;startSemester&quot;:&quot;1788105600000&quot;,&quot;totalWeek&quot;:20,&quot;weekStart&quot;:1}}}</string>
            </map>
        """.trimIndent()
        val readSlots = mutableListOf<String>()
        val fakeStorage = object : ScopedStoragePort {
            override suspend fun writeScopedFile(slotId: String, content: String) = RootPortResult(false, -1)
            override suspend fun readScopedFile(slotId: String): RootPortResult {
                readSlots += slotId
                return if (slotId == XiaoAiFeatureManifest.SLOT_COURSE_DATA_XML) {
                    RootPortResult(true, 0, stdout = xml.lines())
                } else {
                    RootPortResult(false, -403, rejectedByPolicy = true)
                }
            }
            override suspend fun deleteScopedFile(slotId: String) = RootPortResult(false, -1)
        }

        // 2026-09-27 is Sunday of Week 4; 2026-09-28 is Monday of Week 5
        val source = XiaoAiExternalCourseSource(
            storagePort = fakeStorage,
            zoneId = zone,
            todayProvider = { LocalDate.of(2026, 9, 27) }
        )

        val slots = source.loadActiveCourses()
        assertEquals(listOf(XiaoAiFeatureManifest.SLOT_COURSE_DATA_XML), readSlots)
        assertEquals(2, slots.size)
        assertEquals("周日选修", slots[0].name)
        assertEquals(7, slots[0].dayOfWeek)
        assertEquals(listOf(4), slots[0].weeks)
        assertEquals("周一高数", slots[1].name)
        assertEquals(1, slots[1].dayOfWeek)
        assertEquals(listOf(5), slots[1].weeks)
        assertTrue(slots.none { it.name == "过期课程" })
    }
}
