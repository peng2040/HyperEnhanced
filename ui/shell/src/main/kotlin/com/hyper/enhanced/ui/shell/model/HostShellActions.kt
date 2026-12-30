package com.hyper.enhanced.ui.shell.model

import com.hyper.enhanced.data.api.AlarmDryRunResultView
import com.hyper.enhanced.data.api.DiagnosticsExportFormat
import com.hyper.enhanced.data.api.FilterableAppItem
import com.hyper.enhanced.data.api.LogEntryView
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.MusicAppCandidate
import com.hyper.enhanced.data.api.RegisteredSchemeItem
import com.hyper.enhanced.data.api.SuperLyricProbeSnapshot

/**
 * Unidirectional outbound callbacks from `:ui:shell`.
 * `:app` wires real Root / repository / SuperLyric / PackageManager implementations;
 * `:app-ui` wires pure in-memory template store + mock feedback pills.
 */
interface HostShellActions {
    fun onRefreshEnv()
    fun onGrantPermissionsRoot()
    fun onUpdatePrefs(updated: ModulePreferences)
    fun onRestartHostApp(packageName: String, displayName: String)
    fun onRestartRegularScopes()
    fun onRestartSystemUi()
    fun onRebootDevice()
    fun onExitApp()
    fun onShowFeedback(message: String, isError: Boolean = false)
    fun onDismissFeedback()
    fun onOpenUrl(url: String)
    suspend fun onProbeSuperLyric(): SuperLyricProbeSnapshot
    suspend fun onScanMusicApps(): List<MusicAppCandidate>
    suspend fun onScanRegisteredSchemes(): List<RegisteredSchemeItem> = emptyList()
    suspend fun onScanFilterableApps(): List<FilterableAppItem> = emptyList()
    fun onInvalidateAppScanCache() {}

    fun onOpenDebugDrawer() {}
    fun onRefreshDiagnostics() {
        onRefreshEnv()
    }
    fun onCopyText(label: String, text: String) {
        onShowFeedback("已复制：$label")
    }
    fun onClearLogBuffer(reason: String = "manual_clear") {}
    fun onExportDiagnosticsBundle(format: DiagnosticsExportFormat) {}
    suspend fun onFetchHostLogcat(
        tags: List<String>,
        maxLines: Int = 120,
        minLevel: String = "I"
    ): List<LogEntryView> = emptyList()
    fun onForceResyncAllHostConfigs() {}
    fun onResetUnitCircuitBreaker(unitId: String) {}
    fun onClearDexKitCache(targetPackage: String = "all") {}
    suspend fun onRunAlarmDryRun(dateIso: String? = null): AlarmDryRunResultView? = null
}
