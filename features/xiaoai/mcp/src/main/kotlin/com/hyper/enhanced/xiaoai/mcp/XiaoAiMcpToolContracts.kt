package com.hyper.enhanced.xiaoai.mcp

data class McpMusicAppItem(
    val packageName: String,
    val label: String,
    val versionName: String,
    val autoDetected: Boolean
)

data class McpMusicPlayOutcome(
    val dispatched: Boolean,
    val targetPackage: String,
    val strategy: String,
    val message: String
)

data class McpCourseItem(
    val title: String,
    val location: String = "",
    val teacher: String = "",
    val startTime: String = "",
    val endTime: String = "",
    val dayOfWeek: Int = 1,
    val startEpochMillis: Long = 0L,
    val endEpochMillis: Long = 0L
)

data class McpAlarmStatus(
    val morningEnabled: Boolean,
    val morningLeadMinutes: Int,
    val noonEnabled: Boolean,
    val noonLeadMinutes: Int,
    val countdownEnabled: Boolean,
    val countdownLeadMinutes: Int,
    val lastSyncedMorning: String = "",
    val lastSyncedNoon: String = "",
    val lastSyncSummary: String = ""
)

data class McpAlarmPatch(
    val morningEnabled: Boolean? = null,
    val morningLeadMinutes: Int? = null,
    val noonEnabled: Boolean? = null,
    val noonLeadMinutes: Int? = null,
    val countdownEnabled: Boolean? = null,
    val countdownLeadMinutes: Int? = null
)

/**
 * Dependency-inversion boundary decoupling `:features:xiaoai:mcp` from `:features:reminder:domain`
 * and `:app`-level wiring.
 */
interface XiaoAiMcpToolProvider {
    fun listMusicApps(): List<McpMusicAppItem>
    fun playMusic(
        query: String,
        song: String,
        artist: String,
        targetPackage: String?
    ): McpMusicPlayOutcome

    fun resumeMusic(targetPackage: String?): McpMusicPlayOutcome
    suspend fun getScheduleForDay(dayOffset: Int): List<McpCourseItem>
    suspend fun getNextClass(): McpCourseItem?
    fun getAlarmStatus(): McpAlarmStatus
    fun updateAlarmConfig(patch: McpAlarmPatch): McpAlarmStatus
}

/**
 * Safe empty-schedule fallback provider when no host-app provider has been wired yet.
 */
class DefaultXiaoAiMcpToolProvider(
    private val listApps: () -> List<McpMusicAppItem> = { emptyList() },
    private val playAction: (String, String, String, String?) -> McpMusicPlayOutcome = { _, _, _, pkg ->
        McpMusicPlayOutcome(
            dispatched = false,
            targetPackage = pkg.orEmpty(),
            strategy = "none",
            message = "Music dispatcher not configured"
        )
    },
    private val resumeAction: (String?) -> McpMusicPlayOutcome = { pkg ->
        McpMusicPlayOutcome(
            dispatched = false,
            targetPackage = pkg.orEmpty(),
            strategy = "none",
            message = "Music dispatcher not configured"
        )
    }
) : XiaoAiMcpToolProvider {
    override fun listMusicApps(): List<McpMusicAppItem> = listApps()

    override fun playMusic(
        query: String,
        song: String,
        artist: String,
        targetPackage: String?
    ): McpMusicPlayOutcome = playAction(query, song, artist, targetPackage)

    override fun resumeMusic(targetPackage: String?): McpMusicPlayOutcome =
        resumeAction(targetPackage)

    override suspend fun getScheduleForDay(dayOffset: Int): List<McpCourseItem> = emptyList()

    override suspend fun getNextClass(): McpCourseItem? = null

    override fun getAlarmStatus(): McpAlarmStatus = McpAlarmStatus(
        morningEnabled = false,
        morningLeadMinutes = 40,
        noonEnabled = false,
        noonLeadMinutes = 25,
        countdownEnabled = false,
        countdownLeadMinutes = 30,
        lastSyncSummary = "Course alarm provider not attached"
    )

    override fun updateAlarmConfig(patch: McpAlarmPatch): McpAlarmStatus = getAlarmStatus()
}
