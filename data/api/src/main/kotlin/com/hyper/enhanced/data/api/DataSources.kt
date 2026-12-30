package com.hyper.enhanced.data.api

import com.hyper.enhanced.ics.CourseScheduleModel
import kotlinx.coroutines.flow.StateFlow

interface PreferencesDataSource {
    val preferences: StateFlow<ModulePreferences>
    fun load(): ModulePreferences
    fun save(updated: ModulePreferences, old: ModulePreferences? = null)
    fun hasHookConfigChanged(old: ModulePreferences, new: ModulePreferences): Boolean =
        HostConfigJsonCodec.hasHookConfigChanged(old, new)
    fun hasNonThemeConfigChanged(old: ModulePreferences, new: ModulePreferences): Boolean =
        HostConfigJsonCodec.hasNonThemeConfigChanged(old, new)
}

interface EnvironmentDataSource {
    val status: StateFlow<HostEnvironmentSnapshot>
    suspend fun refresh()
}

interface SuperLyricProbeSource {
    suspend fun probe(): SuperLyricProbeSnapshot
}

interface MusicAppScanner {
    suspend fun scanLaunchableApps(): List<MusicAppCandidate>
}

interface LocalAppIconProvider {
    fun loadAppIconBitmap(packageName: String): Any?
    fun peekCachedAppIconBitmap(packageName: String): Any? = null
    fun clearCache()
}

enum class TemplateDebugScenario(val label: String, val description: String) {
    ALL_ACTIVE("全绿满载", "全部宿主已启用、LSPosed 作用域完整、Rust Runtime 在线"),
    PARTIAL_FAILURE("部分失效", "含多行 Hook 报错、缺失作用域与红黄警告状态"),
    GLOBAL_DISABLED("全局停用", "globalEnabled=false，用于检查门控置灰与空状态表现"),
    MUSIC_FULL_LOAD("14 音乐满载", "14 个支持音乐 App 全装 + SuperLyric v4 在线播放歌词"),
    SCHEDULE_AND_ALARMS("课表与闹钟", "已导入示例课表、早午智能闹钟预览、倒计时与 3 个合订集")
}

interface TemplateDebugController {
    val activeScenario: StateFlow<TemplateDebugScenario>
    val diagnostics: StateFlow<DiagnosticsViewSnapshot>
    fun applyScenario(scenario: TemplateDebugScenario)
    fun injectHostError(packageName: String, error: String)
    fun clearHostError(packageName: String)
    fun toggleLsposedScope(scope: String, enabled: Boolean)
    fun toggleRustRuntime(active: Boolean, version: String = "1.4.2-hyos")
    fun appendMockLog(level: String, tag: String, message: String)
    fun updateSchedulePreview(
        schedule: CourseScheduleModel?,
        alarmSummary: SmartAlarmSyncSummary? = null,
        collections: List<CalendarCollectionItem>? = null
    )
    fun clearLogsWithAudit(source: String = "debug_drawer", reason: String? = null) {}
    fun resetUnitCircuitBreaker(unitId: String) {}
    fun setZygiskStatus(status: ZygiskStatusView) {}
    fun resetAll()
}
