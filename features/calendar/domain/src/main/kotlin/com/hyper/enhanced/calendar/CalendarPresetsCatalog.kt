package com.hyper.enhanced.calendar

import com.hyper.enhanced.ics.IcsEvent
import com.hyper.enhanced.ics.IcsParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.nio.charset.Charset
import java.time.LocalDate
import java.time.ZoneOffset

object CalendarPresetsCatalog {

    const val KEY_HISTORY_TODAY = "preset_history_today"
    const val KEY_CN_HOLIDAYS = "preset_cn_holidays"
    const val KEY_CN_LUNAR_SOLAR = "preset_cn_lunar_solar"

    val BUILT_IN_PRESETS: List<CalendarPresetSpec> = listOf(
        CalendarPresetSpec(
            key = KEY_HISTORY_TODAY,
            title = "历史上的今天",
            subtitle = "全年精选中文历史大事件，按年循环，独立子日历可随时一键删除",
            badge = "内置精选",
            defaultColor = 0xFFD97706.toInt()
        ),
        CalendarPresetSpec(
            key = KEY_CN_HOLIDAYS,
            title = "中国法定节假日与调休",
            subtitle = "优先拉取在线最新放假安排，离线自动回退 2026–2027 精选库",
            badge = "在线+离线",
            defaultColor = 0xFFDB2777.toInt(),
            onlineIcsUrl = "https://calendars.icloud.com/holidays/cn_zh.ics"
        ),
        CalendarPresetSpec(
            key = KEY_CN_LUNAR_SOLAR,
            title = "传统农历节日与二十四节气",
            subtitle = "独立合订集便于导出或分享（注：小米日历设置已自带基础节气显示，按需导入）",
            badge = "2026–2027",
            defaultColor = 0xFF059669.toInt()
        )
    )

    suspend fun loadPresetEvents(spec: CalendarPresetSpec, preferOnline: Boolean = true): Pair<List<IcsEvent>, String> {
        if (preferOnline && !spec.onlineIcsUrl.isNullOrBlank()) {
            val online = OnlineIcsFetcher.fetchEvents(spec.onlineIcsUrl)
            if (online.isSuccess && online.getOrNull()?.second?.isNotEmpty() == true) {
                return online.getOrThrow().second to "已从在线源拉取最新合订集"
            }
        }
        return when (spec.key) {
            KEY_HISTORY_TODAY -> buildHistoryTodayEvents() to "已加载内置「历史上的今天」精选合订集"
            KEY_CN_HOLIDAYS -> buildOfflineCnHolidayEvents() to "已加载离线 2026–2027 中国法定节假日合订集"
            KEY_CN_LUNAR_SOLAR -> buildLunarSolarTermEvents() to "已加载 2026–2027 传统农历节日与二十四节气合订集"
            else -> emptyList<IcsEvent>() to "未知预设"
        }
    }

    fun buildHistoryTodayEvents(): List<IcsEvent> {
        val entries = listOf(
            Triple(1, 1, "1912年 中华民国成立 · 1979年 中美正式建交"),
            Triple(1, 8, "1976年 周恩来逝世"),
            Triple(1, 15, "1935年 遵义会议召开"),
            Triple(1, 21, "1924年 列宁逝世 · 1976年 协和超音速客机首航"),
            Triple(1, 27, "1756年 莫扎特诞辰 · 1945年 奥斯威辛集中营解放"),
            Triple(2, 4, "2022年 北京冬奥会开幕"),
            Triple(2, 11, "1847年 爱迪生诞辰 · 1990年 曼德拉获释"),
            Triple(2, 12, "1809年 达尔文与林肯同日诞辰"),
            Triple(2, 18, "1930年 冥王星被发现"),
            Triple(2, 24, "1955年 史蒂夫·乔布斯诞辰"),
            Triple(3, 5, "1963年 毛泽东题词「向雷锋同志学习」发表"),
            Triple(3, 12, "1925年 孙中山逝世 · 中国植树节"),
            Triple(3, 14, "1879年 爱因斯坦诞辰 · 国际圆周率日"),
            Triple(3, 21, "1685年 巴赫诞辰 · 1960年 世界诗歌日"),
            Triple(3, 28, "1959年 西藏百万农奴解放纪念日"),
            Triple(4, 12, "1961年 加加林成为首位进入太空的人类"),
            Triple(4, 15, "1452年 达·芬奇诞辰 · 1912年 泰坦尼克号沉没"),
            Triple(4, 23, "1616年 莎士比亚逝世 · 1949年 人民海军成立 · 世界读书日"),
            Triple(4, 24, "1970年 中国首颗人造卫星「东方红一号」发射成功"),
            Triple(4, 29, "2021年 中国空间站「天和」核心舱发射成功"),
            Triple(5, 4, "1919年 五四运动爆发"),
            Triple(5, 5, "1818年 马克思诞辰"),
            Triple(5, 8, "1945年 纳粹德国投降，欧洲战事结束"),
            Triple(5, 12, "2008年 汶川大地震纪念日 · 国际护士节"),
            Triple(5, 15, "2021年 「天问一号」祝融号火星车着陆火星"),
            Triple(5, 22, "2021年 「杂交水稻之父」袁隆平逝世"),
            Triple(6, 3, "1839年 林则徐虎门销烟"),
            Triple(6, 6, "1944年 诺曼底登陆"),
            Triple(6, 17, "1967年 中国第一颗氢弹空爆试验成功"),
            Triple(6, 23, "1912年 计算机科学之父艾伦·图灵诞辰"),
            Triple(6, 29, "2007年 第一代 iPhone 正式发售"),
            Triple(7, 1, "1921年 中国共产党成立 · 1997年 香港回归祖国"),
            Triple(7, 7, "1937年 七七事变（卢沟桥事变）爆发"),
            Triple(7, 14, "1789年 法国大革命攻占巴士底狱"),
            Triple(7, 20, "1969年 阿波罗 11 号人类首次登月"),
            Triple(7, 23, "2020年 中国首次火星探测任务「天问一号」发射"),
            Triple(8, 1, "1927年 南昌起义 · 中国人民解放军建军节"),
            Triple(8, 6, "1991年 万维网（WWW）向公众开放"),
            Triple(8, 8, "2008年 第 29 届北京夏季奥运会开幕"),
            Triple(8, 15, "1945年 日本宣布无条件投降"),
            Triple(8, 25, "1991年 Linus Torvalds 宣布 Linux 内核诞生"),
            Triple(9, 3, "1945年 中国人民抗日战争胜利纪念日"),
            Triple(9, 10, "1985年 中国第一个教师节"),
            Triple(9, 18, "1931年 九一八事变爆发"),
            Triple(9, 25, "2008年 神舟七号发射，中国航天员首次太空出舱"),
            Triple(9, 28, "前551年 孔子诞辰"),
            Triple(10, 1, "1949年 中华人民共和国成立"),
            Triple(10, 4, "1957年 人类首颗人造卫星斯普特尼克一号发射"),
            Triple(10, 15, "2003年 神舟五号发射，杨利伟进入太空"),
            Triple(10, 16, "1964年 中国第一颗原子弹爆炸成功"),
            Triple(10, 24, "1945年 联合国正式成立 · 2007年 嫦娥一号发射"),
            Triple(11, 7, "1867年 居里夫人诞辰 · 1917年 十月革命"),
            Triple(11, 9, "1989年 柏林墙倒塌"),
            Triple(11, 11, "1918年 第一次世界大战结束 · 1949年 人民空军成立"),
            Triple(11, 20, "1998年 国际空间站首个组件发射"),
            Triple(11, 24, "1859年 达尔文《物种起源》出版 · 2020年 嫦娥五号发射"),
            Triple(12, 10, "1901年 首届诺贝尔奖颁发"),
            Triple(12, 11, "2001年 中国正式加入世界贸易组织（WTO）"),
            Triple(12, 13, "1937年 南京大屠杀死难者国家公祭日"),
            Triple(12, 17, "1903年 莱特兄弟人类首次动力飞行成功"),
            Triple(12, 20, "1999年 澳门回归祖国"),
            Triple(12, 26, "1893年 毛泽东诞辰")
        )
        return entries.map { (month, day, summary) ->
            allDayEvent(
                uid = "he-history-$month-$day@hyperenhanced",
                date = LocalDate.of(2026, month, day),
                summary = "历史上的今天：$summary",
                description = "HyperEnhanced「历史上的今天」合订集，按年循环。",
                rrule = "FREQ=YEARLY"
            )
        }
    }

    fun buildOfflineCnHolidayEvents(): List<IcsEvent> {
        val holidays = listOf(
            // 2026
            Triple(LocalDate.of(2026, 1, 1), 1L, "元旦（休）"),
            Triple(LocalDate.of(2026, 2, 16), 7L, "春节假期（2026）"),
            Triple(LocalDate.of(2026, 4, 5), 3L, "清明节假期（2026）"),
            Triple(LocalDate.of(2026, 5, 1), 5L, "劳动节假期（2026）"),
            Triple(LocalDate.of(2026, 6, 19), 3L, "端午节假期（2026）"),
            Triple(LocalDate.of(2026, 9, 25), 3L, "中秋节假期（2026）"),
            Triple(LocalDate.of(2026, 10, 1), 7L, "国庆节假期（2026）"),
            // 2027
            Triple(LocalDate.of(2027, 1, 1), 3L, "元旦假期（2027）"),
            Triple(LocalDate.of(2027, 2, 5), 7L, "春节假期（2027）"),
            Triple(LocalDate.of(2027, 4, 5), 3L, "清明节假期（2027）"),
            Triple(LocalDate.of(2027, 5, 1), 5L, "劳动节假期（2027）"),
            Triple(LocalDate.of(2027, 6, 9), 3L, "端午节假期（2027）"),
            Triple(LocalDate.of(2027, 9, 15), 3L, "中秋节假期（2027）"),
            Triple(LocalDate.of(2027, 10, 1), 7L, "国庆节假期（2027）")
        )
        return holidays.mapIndexed { idx, (start, days, title) ->
            allDayEvent(
                uid = "he-holiday-${start.year}-$idx@hyperenhanced",
                date = start,
                durationDays = days,
                summary = title,
                description = "HyperEnhanced 中国法定节假日合订集（离线兜底）"
            )
        }
    }

    fun buildLunarSolarTermEvents(): List<IcsEvent> {
        val items = listOf(
            // 2026 24 solar terms + traditional festivals
            LocalDate.of(2026, 1, 5) to "小寒",
            LocalDate.of(2026, 1, 20) to "大寒",
            LocalDate.of(2026, 1, 26) to "腊八节",
            LocalDate.of(2026, 2, 4) to "立春",
            LocalDate.of(2026, 2, 16) to "除夕",
            LocalDate.of(2026, 2, 17) to "春节（丙午马年）",
            LocalDate.of(2026, 2, 18) to "雨水",
            LocalDate.of(2026, 3, 3) to "元宵节",
            LocalDate.of(2026, 3, 5) to "惊蛰",
            LocalDate.of(2026, 3, 20) to "春分 · 龙抬头",
            LocalDate.of(2026, 4, 5) to "清明",
            LocalDate.of(2026, 4, 20) to "谷雨",
            LocalDate.of(2026, 5, 5) to "立夏",
            LocalDate.of(2026, 5, 21) to "小满",
            LocalDate.of(2026, 6, 5) to "芒种",
            LocalDate.of(2026, 6, 19) to "端午节",
            LocalDate.of(2026, 6, 21) to "夏至",
            LocalDate.of(2026, 7, 7) to "小暑",
            LocalDate.of(2026, 7, 23) to "大暑",
            LocalDate.of(2026, 8, 7) to "立秋",
            LocalDate.of(2026, 8, 19) to "七夕节",
            LocalDate.of(2026, 8, 23) to "处暑",
            LocalDate.of(2026, 8, 27) to "中元节",
            LocalDate.of(2026, 9, 7) to "白露",
            LocalDate.of(2026, 9, 23) to "秋分",
            LocalDate.of(2026, 9, 25) to "中秋节",
            LocalDate.of(2026, 10, 8) to "寒露",
            LocalDate.of(2026, 10, 18) to "重阳节",
            LocalDate.of(2026, 10, 23) to "霜降",
            LocalDate.of(2026, 11, 7) to "立冬",
            LocalDate.of(2026, 11, 22) to "小雪",
            LocalDate.of(2026, 12, 7) to "大雪",
            LocalDate.of(2026, 12, 22) to "冬至",
            // 2027 key solar terms + traditional festivals
            LocalDate.of(2027, 1, 5) to "小寒",
            LocalDate.of(2027, 1, 15) to "腊八节",
            LocalDate.of(2027, 1, 20) to "大寒",
            LocalDate.of(2027, 2, 4) to "立春",
            LocalDate.of(2027, 2, 5) to "除夕",
            LocalDate.of(2027, 2, 6) to "春节（丁未羊年）",
            LocalDate.of(2027, 2, 19) to "雨水",
            LocalDate.of(2027, 2, 20) to "元宵节",
            LocalDate.of(2027, 3, 6) to "惊蛰",
            LocalDate.of(2027, 3, 21) to "春分",
            LocalDate.of(2027, 4, 5) to "清明",
            LocalDate.of(2027, 4, 20) to "谷雨",
            LocalDate.of(2027, 5, 6) to "立夏",
            LocalDate.of(2027, 5, 21) to "小满",
            LocalDate.of(2027, 6, 6) to "芒种",
            LocalDate.of(2027, 6, 9) to "端午节",
            LocalDate.of(2027, 6, 21) to "夏至",
            LocalDate.of(2027, 7, 7) to "小暑",
            LocalDate.of(2027, 7, 23) to "大暑",
            LocalDate.of(2027, 8, 8) to "立秋 · 七夕节",
            LocalDate.of(2027, 8, 23) to "处暑",
            LocalDate.of(2027, 9, 8) to "白露",
            LocalDate.of(2027, 9, 15) to "中秋节",
            LocalDate.of(2027, 9, 23) to "秋分",
            LocalDate.of(2027, 10, 8) to "寒露 · 重阳节",
            LocalDate.of(2027, 10, 24) to "霜降",
            LocalDate.of(2027, 11, 7) to "立冬",
            LocalDate.of(2027, 11, 22) to "小雪",
            LocalDate.of(2027, 12, 7) to "大雪",
            LocalDate.of(2027, 12, 22) to "冬至"
        )
        return items.mapIndexed { idx, (date, title) ->
            allDayEvent(
                uid = "he-lunar-${date.year}-$idx@hyperenhanced",
                date = date,
                summary = title,
                description = "HyperEnhanced 传统农历节日与二十四节气合订集"
            )
        }
    }

    private fun allDayEvent(
        uid: String,
        date: LocalDate,
        durationDays: Long = 1L,
        summary: String,
        description: String,
        rrule: String? = null
    ): IcsEvent {
        val startMs = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val endMs = date.plusDays(durationDays.coerceAtLeast(1L)).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        return IcsEvent(
            uid = uid,
            summary = summary,
            location = "",
            description = description,
            startEpochMillis = startMs,
            endEpochMillis = endMs,
            timeZoneId = "UTC",
            allDay = true,
            rawRRule = rrule,
            exDateMillis = emptyList(),
            alarmMinutes = null,
            alarmMinutesList = emptyList()
        )
    }
}

object OnlineIcsFetcher {

    private const val MAX_ICS_BYTES = 5 * 1024 * 1024
    private const val MAX_REDIRECTS = 5

    suspend fun fetchRawIcs(urlString: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = urlString.trim()
            var currentUrl = when {
                trimmed.startsWith("webcal://", ignoreCase = true) -> "https://" + trimmed.substring(9)
                else -> trimmed
            }
            require(
                currentUrl.startsWith("http://", ignoreCase = true) ||
                    currentUrl.startsWith("https://", ignoreCase = true)
            ) {
                "仅支持 http://、https:// 或 webcal:// 链接"
            }

            var redirects = 0
            while (true) {
                var conn: HttpURLConnection? = null
                try {
                    val uri = URI(currentUrl)
                    val url = uri.toURL()
                    conn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        instanceFollowRedirects = false
                        connectTimeout = 10_000
                        readTimeout = 15_000
                        setRequestProperty("User-Agent", "HyperEnhanced/1.1.0-RC1 (Android)")
                        setRequestProperty("Accept", "text/calendar, text/plain, */*")
                    }
                    val code = conn.responseCode
                    if (code in listOf(301, 302, 303, 307, 308)) {
                        val location = conn.getHeaderField("Location")?.trim()
                            ?: error("服务器返回重定向 HTTP $code，但缺少 Location")
                        require(redirects < MAX_REDIRECTS) { "重定向次数过多（超过 $MAX_REDIRECTS 次）" }
                        val resolvedUri = uri.resolve(location)
                        val oldHttps = uri.scheme.equals("https", ignoreCase = true)
                        val newProtocol = resolvedUri.scheme?.lowercase().orEmpty()
                        require(newProtocol == "http" || newProtocol == "https") {
                            "不支持的重定向协议：$newProtocol"
                        }
                        if (oldHttps && newProtocol == "http") {
                            error("出于安全考虑已拦截 HTTPS → HTTP 降级重定向")
                        }
                        currentUrl = resolvedUri.toString()
                        redirects++
                        continue
                    }
                    require(code in 200..299) { "服务器返回 HTTP $code" }
                    val declaredLength = conn.contentLengthLong
                    require(declaredLength <= MAX_ICS_BYTES) { "订阅文件超过 5 MB 限制" }
                    val charset = parseCharset(conn.contentType)
                    val bytes = readBoundedBytes(conn.inputStream, MAX_ICS_BYTES)
                    val text = String(bytes, charset)
                    require(text.contains("BEGIN:VCALENDAR")) { "返回内容不是有效的 .ics 日历文件" }
                    return@runCatching text
                } finally {
                    conn?.disconnect()
                }
            }
            @Suppress("UNREACHABLE_CODE")
            error("无法获取订阅内容")
        }
    }

    private fun parseCharset(contentType: String?): Charset {
        if (contentType.isNullOrBlank()) return Charsets.UTF_8
        val match = Regex("""charset\s*=\s*["']?([^;"'\s]+)""", RegexOption.IGNORE_CASE)
            .find(contentType) ?: return Charsets.UTF_8
        return runCatching { Charset.forName(match.groupValues[1]) }
            .getOrDefault(Charsets.UTF_8)
    }

    private fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray {
        input.use { stream ->
            val buffer = ByteArray(8192)
            val out = ByteArrayOutputStream()
            var total = 0
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                if (read == 0) continue
                total += read
                require(total <= maxBytes) { "订阅文件超过 5 MB 限制" }
                out.write(buffer, 0, read)
            }
            return out.toByteArray()
        }
    }

    suspend fun fetchEvents(urlString: String): Result<Pair<String, List<IcsEvent>>> = withContext(Dispatchers.IO) {
        fetchRawIcs(urlString).mapCatching { raw ->
            val (calName, events) = IcsParser.parse(raw)
            (calName?.takeIf { it.isNotBlank() } ?: "在线订阅合订集") to events
        }
    }
}
