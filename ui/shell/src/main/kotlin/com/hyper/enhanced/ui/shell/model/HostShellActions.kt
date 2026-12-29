package com.hyper.enhanced.ui.shell.model

import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.MusicAppCandidate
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
}
