package com.hyper.enhanced.data.template

import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.data.api.AuditEntryView
import com.hyper.enhanced.data.api.CalendarAccountItem
import com.hyper.enhanced.data.api.CalendarCollectionItem
import com.hyper.enhanced.data.api.DiagnosticsViewSnapshot
import com.hyper.enhanced.data.api.EnvironmentDataSource
import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.api.HostEnvironmentSnapshot
import com.hyper.enhanced.data.api.HostHealthRowView
import com.hyper.enhanced.data.api.LogEntryView
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.MusicAppCandidate
import com.hyper.enhanced.data.api.MusicAppScanner
import com.hyper.enhanced.data.api.PreferencesDataSource
import com.hyper.enhanced.data.api.SmartAlarmSyncSummary
import com.hyper.enhanced.data.api.SuperLyricProbeSnapshot
import com.hyper.enhanced.data.api.SuperLyricProbeSource
import com.hyper.enhanced.data.api.TemplateDebugController
import com.hyper.enhanced.data.api.TemplateDebugScenario
import com.hyper.enhanced.ics.CourseScheduleModel
import com.hyper.enhanced.logging.LogRedactor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Pure in-memory template store for `:app-ui` and JVM tests.
 * Implements all read/write data sources plus [TemplateDebugController] with zero
 * Android/Root/Xposed/superlyricapi dependencies.
 */
class TemplateDataStore(
    initialScenario: TemplateDebugScenario = TemplateDebugScenario.ALL_ACTIVE,
    private val clockMs: () -> Long = System::currentTimeMillis
) : PreferencesDataSource,
    EnvironmentDataSource,
    SuperLyricProbeSource,
    MusicAppScanner,
    TemplateDebugController {

    private val _activeScenario = MutableStateFlow(initialScenario)
    private val _preferences = MutableStateFlow(ModulePreferences())
    private val _status = MutableStateFlow(HostEnvironmentSnapshot())
    private val _probeSnapshot = MutableStateFlow(SuperLyricProbeSnapshot(false, "", ""))
    private val _musicCandidates = MutableStateFlow<List<MusicAppCandidate>>(emptyList())
    private val _schedulePreview = MutableStateFlow<CourseScheduleModel?>(null)
    private val _alarmSummary = MutableStateFlow<SmartAlarmSyncSummary?>(null)
    private val _collections = MutableStateFlow<List<CalendarCollectionItem>>(emptyList())
    private val _calendarAccounts = MutableStateFlow<List<CalendarAccountItem>>(emptyList())
    private val _auditEntries = MutableStateFlow<List<AuditEntryView>>(emptyList())
    private val _logEntries = MutableStateFlow<List<LogEntryView>>(emptyList())
    private val _diagnostics = MutableStateFlow(DiagnosticsViewSnapshot())

    override val activeScenario: StateFlow<TemplateDebugScenario> = _activeScenario.asStateFlow()
    override val preferences: StateFlow<ModulePreferences> = _preferences.asStateFlow()
    override val status: StateFlow<HostEnvironmentSnapshot> = _status.asStateFlow()
    override val diagnostics: StateFlow<DiagnosticsViewSnapshot> = _diagnostics.asStateFlow()

    val probeSnapshot: StateFlow<SuperLyricProbeSnapshot> = _probeSnapshot.asStateFlow()
    val musicCandidates: StateFlow<List<MusicAppCandidate>> = _musicCandidates.asStateFlow()
    val schedulePreview: StateFlow<CourseScheduleModel?> = _schedulePreview.asStateFlow()
    val alarmSummary: StateFlow<SmartAlarmSyncSummary?> = _alarmSummary.asStateFlow()
    val collections: StateFlow<List<CalendarCollectionItem>> = _collections.asStateFlow()
    val calendarAccounts: StateFlow<List<CalendarAccountItem>> = _calendarAccounts.asStateFlow()

    init {
        applyScenario(initialScenario)
    }

    override fun load(): ModulePreferences = _preferences.value

    override fun save(updated: ModulePreferences, old: ModulePreferences?) {
        _preferences.value = updated
        if (old != null && old.globalEnabled != updated.globalEnabled) {
            appendMockLog(
                level = "INFO",
                tag = "TemplateStore",
                message = "全局总开关切换为 ${updated.globalEnabled}"
            )
        }
        rebuildDiagnostics()
    }

    override suspend fun refresh() {
        appendMockLog("DEBUG", "Environment", "已完成模板环境刷新")
    }

    override suspend fun probe(): SuperLyricProbeSnapshot = _probeSnapshot.value

    override suspend fun scanLaunchableApps(): List<MusicAppCandidate> = _musicCandidates.value

    override fun applyScenario(scenario: TemplateDebugScenario) {
        val bundle = TemplatePresets.build(scenario, clockMs())
        _activeScenario.value = scenario
        _preferences.value = bundle.preferences
        _status.value = bundle.environment
        _probeSnapshot.value = bundle.superLyricProbe
        _musicCandidates.value = bundle.musicCandidates
        _schedulePreview.value = bundle.schedule
        _alarmSummary.value = bundle.alarmSummary
        _collections.value = bundle.collections
        _calendarAccounts.value = bundle.calendarAccounts
        _auditEntries.value = bundle.auditEntries
        _logEntries.value = bundle.logEntries
        rebuildDiagnostics()
    }

    override fun injectHostError(packageName: String, error: String) {
        val current = _status.value
        val newHealth = current.scopeHookHealth.toMutableMap().apply { put(packageName, false) }
        val newPartial = current.scopeHookPartial.toMutableMap().apply { remove(packageName) }
        val newErrors = current.scopeHookErrors.toMutableMap().apply { put(packageName, error) }
        _status.value = current.copy(
            scopeHookHealth = newHealth,
            scopeHookPartial = newPartial,
            scopeHookErrors = newErrors
        )
        appendMockLog("ERROR", "DebugFault", "注入故障 [$packageName]: $error")
    }

    override fun clearHostError(packageName: String) {
        val current = _status.value
        val newHealth = current.scopeHookHealth.toMutableMap().apply { put(packageName, true) }
        val newPartial = current.scopeHookPartial.toMutableMap().apply { remove(packageName) }
        val newErrors = current.scopeHookErrors.toMutableMap().apply { remove(packageName) }
        _status.value = current.copy(
            scopeHookHealth = newHealth,
            scopeHookPartial = newPartial,
            scopeHookErrors = newErrors
        )
        appendMockLog("INFO", "DebugFault", "已恢复宿主 [$packageName] 为正常状态")
    }

    override fun toggleLsposedScope(scope: String, enabled: Boolean) {
        val current = _status.value
        val nextScopes = current.lsposedScopes.orEmpty().toMutableSet().apply {
            if (enabled) add(scope) else remove(scope)
        }
        _status.value = current.copy(lsposedScopes = nextScopes)
        appendMockLog("INFO", "DebugScope", "LSPosed 作用域 $scope -> ${if (enabled) "已勾选" else "已移除"}")
    }

    override fun toggleRustRuntime(active: Boolean, version: String) {
        val current = _status.value
        _status.value = current.copy(
            hyperOsRustRuntimeActive = active,
            hyperOsRustRuntimeVersion = if (active) version else ""
        )
        appendMockLog("INFO", "RustRuntime", "状态切换 active=$active version=${if (active) version else "-"}")
    }

    override fun appendMockLog(level: String, tag: String, message: String) {
        val entry = LogEntryView(
            timestampMs = clockMs(),
            level = level.uppercase(),
            tag = tag,
            message = message
        )
        val next = (_logEntries.value + entry).takeLast(MAX_LOG_ENTRIES)
        _logEntries.value = next
        rebuildDiagnostics()
    }

    override fun updateSchedulePreview(
        schedule: CourseScheduleModel?,
        alarmSummary: SmartAlarmSyncSummary?,
        collections: List<CalendarCollectionItem>?
    ) {
        if (schedule != null) {
            _schedulePreview.value = schedule
        }
        if (alarmSummary != null) {
            _alarmSummary.value = alarmSummary
        }
        if (collections != null) {
            _collections.value = collections
        }
        appendMockLog("INFO", "Schedule", "已更新模板课表与闹钟预览数据")
    }

    override fun resetAll() {
        applyScenario(TemplateDebugScenario.ALL_ACTIVE)
    }

    private fun rebuildDiagnostics() {
        val env = _status.value
        val scopes = env.lsposedScopes
        val trackedHosts = HostCatalogRegistry.ALL_HOSTS.filter { host ->
            host.packageName == HostCatalogRegistry.PKG_SYSTEM ||
                host.packageName in env.installedSuperLyricMusicVersions ||
                !HostCatalogRegistry.isMusicApp(host.packageName)
        }
        val rows = trackedHosts.map { host ->
            val pkg = host.packageName
            val inScope = scopes?.let { set ->
                if (pkg == HostCatalogRegistry.PKG_SYSTEM) {
                    "system" in set || "android" in set
                } else {
                    pkg in set
                }
            }
            val ok = env.scopeHookHealth[pkg]
            val partial = env.scopeHookPartial[pkg] == true
            val state = when {
                ok == false -> HookHealthState.FAILED
                partial -> HookHealthState.PARTIAL
                ok == true -> HookHealthState.OK
                else -> HookHealthState.UNKNOWN
            }
            val errors = env.scopeHookErrors[pkg]?.lines()?.filter { it.isNotBlank() }.orEmpty()
            HostHealthRowView(
                packageName = pkg,
                displayName = host.displayName,
                state = state,
                inScope = inScope,
                versionLabel = versionFor(env, pkg),
                errors = errors
            )
        }
        val missingScopes = rows.filter { it.inScope == false }.map { it.packageName }
        val report = buildRedactedReport(env, rows, missingScopes, _logEntries.value)
        _diagnostics.value = DiagnosticsViewSnapshot(
            capturedAtMs = clockMs(),
            hostRows = rows,
            missingScopes = missingScopes,
            rootGranted = env.kernelSuRootGranted,
            lsposedActive = env.lsposedActive,
            rustRuntimeActive = env.hyperOsRustRuntimeActive,
            rustRuntimeVersion = env.hyperOsRustRuntimeVersion,
            auditEntries = _auditEntries.value,
            logEntries = _logEntries.value,
            redactedReportText = report
        )
    }

    private fun versionFor(env: HostEnvironmentSnapshot, pkg: String): String = when (pkg) {
        HostCatalogRegistry.PKG_SYSTEM -> "Android ${env.androidVersion} (SDK ${env.sdkInt})"
        HostCatalogRegistry.PKG_MIUI_HOME -> env.miuiHomeVersion
        HostCatalogRegistry.PKG_CALENDAR -> env.calendarVersion
        HostCatalogRegistry.PKG_XIAOAI -> env.xiaoAiVersion
        HostCatalogRegistry.PKG_DESKCLOCK -> env.deskClockVersion
        HostCatalogRegistry.PKG_SETTINGS -> env.settingsVersion
        HostCatalogRegistry.PKG_SECURITY_CENTER -> env.securityCenterVersion
        HostCatalogRegistry.PKG_XIAOMI_SCANNER -> env.scannerVersion
        HostCatalogRegistry.PKG_CONTACTS -> env.contactsVersion
        HostCatalogRegistry.PKG_FANQIE -> env.fanqieVersion
        else -> env.installedSuperLyricMusicVersions[pkg].orEmpty()
    }

    private fun buildRedactedReport(
        env: HostEnvironmentSnapshot,
        rows: List<HostHealthRowView>,
        missingScopes: List<String>,
        logs: List<LogEntryView>
    ): String {
        val raw = buildString {
            appendLine("=== HyperEnhanced Diagnostics (Template) ===")
            appendLine("Scenario: ${_activeScenario.value.name}")
            appendLine("HyperOS: ${env.hyperOsVersion} | Android ${env.androidVersion} (SDK ${env.sdkInt})")
            appendLine("Root: ${env.kernelSuRootGranted} | LSPosed: ${env.lsposedActive} | RustRuntime: ${env.hyperOsRustRuntimeActive} (${env.hyperOsRustRuntimeVersion})")
            appendLine("MissingScopes: ${if (missingScopes.isEmpty()) "none" else missingScopes.joinToString()}")
            appendLine("--- Hosts ---")
            for (row in rows) {
                appendLine("${row.packageName} [${row.state}] scope=${row.inScope} ${row.versionLabel}")
                row.errors.forEach { appendLine("  ERR: $it") }
            }
            appendLine("--- Recent Logs ---")
            logs.takeLast(20).forEach { log ->
                appendLine("[${log.level}] ${log.tag}: ${log.message}")
            }
        }
        return LogRedactor.redact(raw)
    }

    companion object {
        private const val MAX_LOG_ENTRIES = 200
    }
}
