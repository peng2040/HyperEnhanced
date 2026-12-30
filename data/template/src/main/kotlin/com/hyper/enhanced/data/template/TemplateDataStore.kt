package com.hyper.enhanced.data.template

import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.data.api.AlarmDryRunResultView
import com.hyper.enhanced.data.api.AuditEntryView
import com.hyper.enhanced.data.api.CalendarAccountItem
import com.hyper.enhanced.data.api.CalendarCollectionItem
import com.hyper.enhanced.data.api.DiagnosticsViewSnapshot
import com.hyper.enhanced.data.api.EnvironmentDataSource
import com.hyper.enhanced.data.api.FilterableAppItem
import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.api.HostConfigJsonCodec
import com.hyper.enhanced.data.api.HostConfigSyncItemView
import com.hyper.enhanced.data.api.HostEnvironmentSnapshot
import com.hyper.enhanced.data.api.HostHealthRowView
import com.hyper.enhanced.data.api.LogEntryView
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.MusicAppCandidate
import com.hyper.enhanced.data.api.MusicAppScanner
import com.hyper.enhanced.data.api.PreferencesDataSource
import com.hyper.enhanced.data.api.RegisteredSchemeItem
import com.hyper.enhanced.data.api.SmartAlarmSyncSummary
import com.hyper.enhanced.data.api.SuperLyricProbeSnapshot
import com.hyper.enhanced.data.api.SuperLyricProbeSource
import com.hyper.enhanced.data.api.TemplateDebugController
import com.hyper.enhanced.data.api.TemplateDebugScenario
import com.hyper.enhanced.data.api.UnitHealthDetailView
import com.hyper.enhanced.data.api.XiaoAiRouteTraceEntry
import com.hyper.enhanced.data.api.ZygiskStatusView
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
    private val _unitDetailsByPackage = MutableStateFlow<Map<String, List<UnitHealthDetailView>>>(emptyMap())
    private val _conflictModules = MutableStateFlow<Map<String, String>>(emptyMap())
    private val _hostLogcatLines = MutableStateFlow<List<LogEntryView>>(emptyList())
    private val _syncResults = MutableStateFlow<List<HostConfigSyncItemView>>(emptyList())
    private val _xiaoAiRouteTraces = MutableStateFlow<List<XiaoAiRouteTraceEntry>>(emptyList())
    private val _alarmDryRunPreview = MutableStateFlow<AlarmDryRunResultView?>(null)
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

    fun scanRegisteredSchemes(): List<RegisteredSchemeItem> = TemplatePresets.sampleRegisteredSchemes()

    fun scanFilterableApps(): List<FilterableAppItem> = TemplatePresets.sampleFilterableApps()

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
        _unitDetailsByPackage.value = bundle.unitDetailsByPackage
        _conflictModules.value = bundle.conflictModules
        _hostLogcatLines.value = bundle.hostLogcatLines
        _syncResults.value = bundle.syncResults
        _xiaoAiRouteTraces.value = bundle.xiaoAiRouteTraces
        _alarmDryRunPreview.value = bundle.alarmDryRunPreview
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

    override fun clearLogsWithAudit(source: String, reason: String?) {
        val cleared = _logEntries.value.size
        val reasonPart = reason?.trim()?.takeIf { it.isNotEmpty() }?.let { " reason=${LogRedactor.redact(it)}" }.orEmpty()
        val msg = LogRedactor.redact("日志缓冲已清空 src=$source cleared=$cleared$reasonPart")
        _logEntries.value = listOf(
            LogEntryView(
                timestampMs = clockMs(),
                level = "INFO",
                tag = "DebugAction",
                message = msg
            )
        )
        rebuildDiagnostics()
    }

    override fun resetUnitCircuitBreaker(unitId: String) {
        val updated = _unitDetailsByPackage.value.mapValues { (_, list) ->
            list.map { unit ->
                if (unit.unitId == unitId) {
                    unit.copy(
                        circuitBroken = false,
                        slowCalls = 0,
                        state = if (unit.state == HookHealthState.FAILED) HookHealthState.OK else unit.state,
                        error = null
                    )
                } else {
                    unit
                }
            }
        }
        _unitDetailsByPackage.value = updated
        appendMockLog("INFO", "DebugAction", "src=debug_drawer action=circuit.reset target=$unitId result=OK code=0")
    }

    override fun setZygiskStatus(status: ZygiskStatusView) {
        _status.value = _status.value.copy(zygiskStatus = status)
        appendMockLog("INFO", "Zygisk", "状态更新 state=${status.state.name} version=${status.moduleVersion}")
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
            val units = _unitDetailsByPackage.value[pkg].orEmpty()
            val maxInitCost = units.mapNotNull { it.initCostMs }.maxOrNull()
            val totalSlow = units.mapNotNull { it.slowCalls }.takeIf { it.isNotEmpty() }?.sum()
            val anyBroken = units.any { it.circuitBroken == true }
            HostHealthRowView(
                packageName = pkg,
                displayName = host.displayName,
                state = state,
                inScope = inScope,
                versionLabel = versionFor(env, pkg),
                errors = errors,
                initCostMs = maxInitCost,
                slowCalls = totalSlow,
                circuitBroken = anyBroken,
                units = units
            )
        }
        val missingScopes = rows.filter { it.inScope == false }.map { it.packageName }
        val configSnapshot = LogRedactor.redact(HostConfigJsonCodec.buildHookConfigJson(_preferences.value))
        val report = buildRedactedReport(env, rows, missingScopes, _logEntries.value)
        val bundleJson = buildRedactedBundleJson(env, rows, configSnapshot)
        val bundleMd = buildRedactedBundleMarkdown(env, rows, configSnapshot)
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
            redactedReportText = report,
            zygiskStatus = env.zygiskStatus,
            conflictModules = _conflictModules.value,
            redactedConfigJson = configSnapshot,
            hostLogcatLines = _hostLogcatLines.value,
            syncResults = _syncResults.value,
            xiaoAiRouteTraces = _xiaoAiRouteTraces.value,
            alarmDryRunPreview = _alarmDryRunPreview.value,
            redactedBundleJson = bundleJson,
            redactedBundleMarkdown = bundleMd
        )
    }

    private fun buildRedactedBundleJson(
        env: HostEnvironmentSnapshot,
        rows: List<HostHealthRowView>,
        configJson: String
    ): String {
        val raw = buildString {
            appendLine("{")
            appendLine("""  "schemaVersion": 1,""")
            appendLine("""  "collectedAtMs": ${clockMs()},""")
            appendLine("""  "scenario": "${escapeJson(_activeScenario.value.name)}",""")
            appendLine("""  "zygiskState": "${escapeJson(env.zygiskStatus.state.name)}",""")
            appendLine("""  "rootGranted": ${env.kernelSuRootGranted},""")
            appendLine("""  "lsposedActive": ${env.lsposedActive},""")
            appendLine("""  "hostCount": ${rows.size},""")
            appendLine("""  "auditCount": ${_auditEntries.value.size},""")
            appendLine("""  "logCount": ${_logEntries.value.size},""")
            appendLine("""  "configSnapshot": $configJson""")
            append("}")
        }
        return LogRedactor.redact(raw)
    }

    private fun buildRedactedBundleMarkdown(
        env: HostEnvironmentSnapshot,
        rows: List<HostHealthRowView>,
        configJson: String
    ): String {
        val raw = buildString {
            appendLine("# HyperEnhanced 模板诊断报告")
            appendLine("- 场景：`${_activeScenario.value.label}`")
            appendLine("- Zygisk：`${env.zygiskStatus.state.name}` (`${env.zygiskStatus.moduleVersion.ifBlank { "-" }}`)")
            appendLine("- 宿主数：`${rows.size}` · 审计：`${_auditEntries.value.size}` · 日志：`${_logEntries.value.size}`")
            appendLine("```json")
            appendLine(configJson)
            appendLine("```")
        }
        return LogRedactor.redact(raw)
    }

    private fun escapeJson(value: String): String = value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "\\r")

    private fun versionFor(env: HostEnvironmentSnapshot, pkg: String): String = when (pkg) {
        HostCatalogRegistry.PKG_SYSTEM -> "Android ${env.androidVersion} (SDK ${env.sdkInt})"
        HostCatalogRegistry.PKG_SYSTEMUI -> "Android ${env.androidVersion} (SDK ${env.sdkInt})"
        HostCatalogRegistry.PKG_MIUI_HOME -> env.miuiHomeVersion
        HostCatalogRegistry.PKG_CALENDAR -> env.calendarVersion
        HostCatalogRegistry.PKG_XIAOAI -> env.xiaoAiVersion
        HostCatalogRegistry.PKG_DESKCLOCK -> env.deskClockVersion
        HostCatalogRegistry.PKG_SETTINGS -> env.settingsVersion
        HostCatalogRegistry.PKG_SECURITY_CENTER -> env.securityCenterVersion
        HostCatalogRegistry.PKG_XIAOMI_SCANNER -> env.scannerVersion
        HostCatalogRegistry.PKG_CONTACTS -> env.contactsVersion
        HostCatalogRegistry.PKG_INTENT_RESOLVER -> env.intentResolverVersion
        HostCatalogRegistry.PKG_FANQIE -> env.fanqieVersion
        HostCatalogRegistry.PKG_COOLAPK -> env.coolapkVersion
        HostCatalogRegistry.PKG_BILIBILI -> env.bilibiliVersion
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
