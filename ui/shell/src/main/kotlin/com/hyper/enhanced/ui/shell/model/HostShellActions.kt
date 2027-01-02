package com.hyper.enhanced.ui.shell.model

import com.hyper.enhanced.data.api.AlarmDryRunResultView
import com.hyper.enhanced.data.api.DiagnosticsExportFormat
import com.hyper.enhanced.data.api.FilterableAppItem
import com.hyper.enhanced.data.api.HmaOssConfigModel
import com.hyper.enhanced.data.api.LogEntryView
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.MusicAppCandidate
import com.hyper.enhanced.data.api.PifConfigModel
import com.hyper.enhanced.data.api.PifFormat
import com.hyper.enhanced.data.api.RegisteredSchemeItem
import com.hyper.enhanced.data.api.SuperLyricProbeSnapshot
import com.hyper.enhanced.data.api.XiaoAiMcpUiState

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
    fun onGetXiaoAiMcpState(): XiaoAiMcpUiState = XiaoAiMcpUiState()
    fun onToggleXiaoAiMcpService(enabled: Boolean) {}
    fun onCopyXiaoAiMcpConfigJson() {}
    fun onRotateXiaoAiMcpToken(): XiaoAiMcpUiState = onGetXiaoAiMcpState()
    suspend fun onSyncXiaoAiMcpViaRoot(): String = "当前预览模式不支持 Root 同步"

    fun onRefreshSystemlessBackend() {}
    fun onApplySystemlessMounts() {}
    fun onCreateFpProfile(name: String) {}
    fun onActivateFpProfile(profileId: String) {}
    fun onDeleteFpProfile(profileId: String) {}
    fun onLaunchFpCalibration() {}
    fun onSyncFpCalibration() {}
    fun onClearFpRuntimeCache() {}
    fun onRollbackFpToFactory() {}

    fun onRefreshHmaOss() {}
    fun onSaveHmaOssConfig(config: HmaOssConfigModel) {}
    fun onRestoreHmaOssBackup(backupName: String) {}
    fun onExportHmaOssConfigJson(jsonContent: String) {}
    fun onRequestImportHmaOssConfigJson(onLoaded: (String) -> Unit) {}

    fun onRefreshPif() {}
    fun onSavePifConfig(targetPath: String, config: PifConfigModel, format: PifFormat) {}
    fun onRestorePifBackup(targetPath: String, backupName: String) {}
    fun onFetchPixelBetaCandidates() {}
    fun onRestartGmsUnstable() {}
    fun onExportPifText(suggestedFileName: String, content: String) {}
    fun onRequestImportPifText(onLoaded: (String) -> Unit) {}
    fun onReadClipboardText(): String? = null
}
