package com.hyper.enhanced.reminder

import com.hyper.enhanced.root.RootAction
import com.hyper.enhanced.root.RootCaller
import com.hyper.enhanced.root.RootRouter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

data class XiaoAiSectionTime(
    val index: Int,
    val start: LocalTime,
    val end: LocalTime
)

data class XiaoAiParsedCourse(
    val id: String,
    val name: String,
    val position: String,
    val teacher: String,
    val dayOfWeek: Int, // 1=Mon .. 7=Sun
    val sections: List<Int>,
    val weeks: Set<Int>
)

data class XiaoAiParsedSchedule(
    val tableName: String,
    val tableId: Long,
    val semesterStartMonday: LocalDate,
    val weekStartDay: DayOfWeek = DayOfWeek.MONDAY,
    val totalWeeks: Int,
    val sections: Map<Int, XiaoAiSectionTime>,
    val courses: List<XiaoAiParsedCourse>
)

data class ResolvedCourseSource(
    val sourceLabel: String,
    val tableName: String,
    val fromXiaoAi: Boolean,
    val items: List<ScheduledClassItem>
)

object XiaoAiCourseDataParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val weekCourseBeanRegex = Regex(
        pattern = """<string\s+name="weekCourseBean"\s*>(.*?)</string>""",
        options = setOf(RegexOption.DOT_MATCHES_ALL)
    )

    fun parseCourseDataXml(
        xmlContent: String,
        zoneId: ZoneId = ZoneId.systemDefault(),
        fallbackToday: LocalDate = LocalDate.now(zoneId)
    ): XiaoAiParsedSchedule? {
        val rawEncoded = weekCourseBeanRegex.find(xmlContent)?.groupValues?.getOrNull(1)?.trim()
            ?: return null
        val jsonText = unescapeXmlEntities(rawEncoded)
        return parseWeekCourseBeanJson(jsonText, zoneId, fallbackToday)
    }

    fun parseWeekCourseBeanJson(
        jsonText: String,
        zoneId: ZoneId = ZoneId.systemDefault(),
        fallbackToday: LocalDate = LocalDate.now(zoneId)
    ): XiaoAiParsedSchedule? {
        val root = runCatching { json.parseToJsonElement(jsonText).jsonObject }.getOrNull() ?: return null
        val data = root["data"]?.jsonObject ?: return null
        val coursesArr = data["courses"]?.jsonArray ?: JsonArray(emptyList())
        val settingObj = data["setting"]?.jsonObject

        val tableName = data["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: "小爱课程表"
        val tableId = data["id"]?.jsonPrimitive?.longOrNull ?: 0L
        val totalWeeks = settingObj?.get("totalWeek")?.jsonPrimitive?.intOrNull?.coerceIn(1, 52) ?: 25
        val rawWeekStart = settingObj?.get("weekStart")?.jsonPrimitive?.intOrNull ?: 1
        val weekStartDay = if (rawWeekStart == 0 || rawWeekStart == 7) DayOfWeek.SUNDAY else DayOfWeek.MONDAY
        val semesterStartDate = resolveSemesterStartDate(settingObj, weekStartDay, fallbackToday)
        val sections = parseSectionTimes(settingObj)

        val courses = coursesArr.mapNotNull { elem ->
            val obj = runCatching { elem.jsonObject }.getOrNull() ?: return@mapNotNull null
            val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (name.isEmpty()) return@mapNotNull null
            val day = obj["day"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            if (day !in 1..7) return@mapNotNull null
            val secList = parseIntCsv(obj["sections"]?.jsonPrimitive?.contentOrNull.orEmpty())
            val weekSet = parseIntCsv(obj["weeks"]?.jsonPrimitive?.contentOrNull.orEmpty()).toSet()
            if (secList.isEmpty() || weekSet.isEmpty()) return@mapNotNull null
            XiaoAiParsedCourse(
                id = obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                name = name,
                position = obj["position"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                teacher = obj["teacher"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                dayOfWeek = day,
                sections = secList,
                weeks = weekSet
            )
        }

        return XiaoAiParsedSchedule(
            tableName = tableName,
            tableId = tableId,
            semesterStartMonday = semesterStartDate,
            weekStartDay = weekStartDay,
            totalWeeks = totalWeeks,
            sections = sections,
            courses = courses
        )
    }

    fun expandForDates(
        schedule: XiaoAiParsedSchedule,
        dates: List<LocalDate>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<ScheduledClassItem> {
        val out = mutableListOf<ScheduledClassItem>()
        for (date in dates) {
            val daysSinceStart = ChronoUnit.DAYS.between(schedule.semesterStartMonday, date)
            if (daysSinceStart < 0L) continue
            val weekIndex = (daysSinceStart / 7L).toInt() + 1
            if (weekIndex < 1 || weekIndex > schedule.totalWeeks) continue
            val dayOfWeek = date.dayOfWeek.value // 1=Mon..7=Sun

            for (course in schedule.courses) {
                if (course.dayOfWeek != dayOfWeek || weekIndex !in course.weeks) continue
                val firstSec = course.sections.minOrNull() ?: continue
                val lastSec = course.sections.maxOrNull() ?: continue
                val startTime = schedule.sections[firstSec]?.start ?: defaultStartTime(firstSec)
                val endTime = schedule.sections[lastSec]?.end ?: defaultStartTime(lastSec).plusMinutes(45)
                val startMillis = date.atTime(startTime).atZone(zoneId).toInstant().toEpochMilli()
                val endMillis = date.atTime(endTime).atZone(zoneId).toInstant().toEpochMilli()
                out += ScheduledClassItem(
                    id = "xa_${schedule.tableId}_${course.id}_${date}_$firstSec",
                    uid = "xa_${schedule.tableId}_${course.id}",
                    title = course.name,
                    location = course.position,
                    teacher = course.teacher,
                    startEpochMillis = startMillis,
                    endEpochMillis = endMillis,
                    weekIndex = weekIndex,
                    dayOfWeek = dayOfWeek
                )
            }
        }
        return out.sortedBy { it.startEpochMillis }
    }

    private val SHANGHAI_ZONE: ZoneId = ZoneId.of("Asia/Shanghai")

    private fun resolveSemesterStartDate(
        settingObj: JsonObject?,
        weekStartDay: DayOfWeek,
        fallbackToday: LocalDate
    ): LocalDate {
        if (settingObj != null) {
            val rawStart = settingObj["startSemester"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val millis = parseEpochMillis(rawStart)
                ?: extractExtendStartSemester(settingObj["extend"]?.jsonPrimitive?.contentOrNull)
            if (millis != null && millis > 0L) {
                val date = Instant.ofEpochMilli(millis).atZone(SHANGHAI_ZONE).toLocalDate()
                return date.with(TemporalAdjusters.previousOrSame(weekStartDay))
            }
            val presentWeek = settingObj["presentWeek"]?.jsonPrimitive?.intOrNull
                ?: settingObj["rtPresentWeek"]?.jsonPrimitive?.intOrNull
            if (presentWeek != null && presentWeek >= 1) {
                val thisWeekStart = fallbackToday.with(TemporalAdjusters.previousOrSame(weekStartDay))
                return thisWeekStart.minusWeeks((presentWeek - 1).toLong())
            }
        }
        return fallbackToday.with(TemporalAdjusters.previousOrSame(weekStartDay))
    }

    private fun extractExtendStartSemester(extendRaw: String?): Long? {
        if (extendRaw.isNullOrBlank()) return null
        return runCatching {
            val ext = json.parseToJsonElement(extendRaw).jsonObject
            parseEpochMillis(ext["startSemester"]?.jsonPrimitive?.contentOrNull)
        }.getOrNull()
    }

    private fun parseEpochMillis(raw: String?): Long? {
        val num = raw?.trim()?.toLongOrNull() ?: return null
        if (num <= 0L) return null
        return if (num < 10_000_000_000L) num * 1000L else num
    }

    private fun parseSectionTimes(settingObj: JsonObject?): Map<Int, XiaoAiSectionTime> {
        val rawStr = settingObj?.get("sectionTimes")?.jsonPrimitive?.contentOrNull
            ?: settingObj?.get("sections")?.jsonPrimitive?.contentOrNull
            ?: return emptyMap()
        val arr = runCatching { json.parseToJsonElement(rawStr).jsonArray }.getOrNull() ?: return emptyMap()
        val map = linkedMapOf<Int, XiaoAiSectionTime>()
        arr.forEachIndexed { idx, elem ->
            val obj = runCatching { elem.jsonObject }.getOrNull() ?: return@forEachIndexed
            val secIndex = obj["i"]?.jsonPrimitive?.intOrNull ?: (idx + 1)
            val s = parseHhMm(obj["s"]?.jsonPrimitive?.contentOrNull) ?: return@forEachIndexed
            val e = parseHhMm(obj["e"]?.jsonPrimitive?.contentOrNull) ?: s.plusMinutes(45)
            map[secIndex] = XiaoAiSectionTime(secIndex, s, e)
        }
        return map
    }

    private fun parseHhMm(raw: String?): LocalTime? {
        val parts = raw?.trim()?.split(":") ?: return null
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return LocalTime.of(h, m)
    }

    private fun parseIntCsv(csv: String): List<Int> {
        return csv.split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it > 0 }.sorted()
    }

    private fun defaultStartTime(sectionIndex: Int): LocalTime {
        val defaults = listOf(
            "08:00", "08:45", "09:55", "10:40", "11:25",
            "12:40", "13:25", "14:30", "15:15", "16:25",
            "17:10", "17:55", "19:30", "20:15", "21:00"
        )
        val hhmm = defaults.getOrNull(sectionIndex - 1) ?: "08:00"
        return parseHhMm(hhmm) ?: LocalTime.of(8, 0)
    }

    private val numericDecEntity = Regex("&#(\\d+);")
    private val numericHexEntity = Regex("&#[xX]([0-9a-fA-F]+);")

    internal fun unescapeXmlEntities(input: String): String {
        val named = input
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
        val withHex = numericHexEntity.replace(named) { m ->
            val code = m.groupValues[1].toIntOrNull(16) ?: return@replace m.value
            code.toChar().toString()
        }
        val withDec = numericDecEntity.replace(withHex) { m ->
            val code = m.groupValues[1].toIntOrNull(10) ?: return@replace m.value
            code.toChar().toString()
        }
        return withDec.replace("&amp;", "&")
    }
}

object XiaoAiActiveCourseLoader {

    suspend fun loadCoursesForDates(
        store: ReminderStore,
        dates: List<LocalDate>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ResolvedCourseSource {
        if (RootRouter.isRootGranted(RootCaller.FEATURE_REMINDER)) {
            val res = RootRouter.dispatch(
                RootAction.ReadXiaoAiCourseDataXml,
                RootCaller.FEATURE_REMINDER
            )
            if (res.isSuccess && res.stdout.isNotEmpty()) {
                val xml = res.stdout.joinToString("\n")
                val parsed = XiaoAiCourseDataParser.parseCourseDataXml(
                    xmlContent = xml,
                    zoneId = zoneId,
                    fallbackToday = dates.firstOrNull() ?: LocalDate.now(zoneId)
                )
                if (parsed != null && parsed.courses.isNotEmpty()) {
                    val expanded = XiaoAiCourseDataParser.expandForDates(parsed, dates, zoneId)
                    return ResolvedCourseSource(
                        sourceLabel = "小爱当前课表",
                        tableName = parsed.tableName,
                        fromXiaoAi = true,
                        items = expanded
                    )
                }
            }
        }

        val fallbackConfig = store.load()
        val dateSet = dates.toHashSet()
        val matching = fallbackConfig.items.filter { item ->
            val d = Instant.ofEpochMilli(item.startEpochMillis).atZone(zoneId).toLocalDate()
            d in dateSet
        }.sortedBy { it.startEpochMillis }
        return ResolvedCourseSource(
            sourceLabel = if (fallbackConfig.items.isNotEmpty()) "本地已导入课表" else "未检测到课表",
            tableName = if (fallbackConfig.items.isNotEmpty()) "本地缓存课表" else "请先导入课表",
            fromXiaoAi = false,
            items = matching
        )
    }
}
