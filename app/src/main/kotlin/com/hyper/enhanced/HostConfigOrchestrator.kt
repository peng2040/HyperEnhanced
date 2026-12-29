package com.hyper.enhanced

import android.content.Context
import android.content.pm.PackageManager
import com.hyper.enhanced.calendar.CalendarFeatureManifest
import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.api.HostConfigJsonCodec
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.PreferencesDataSource
import com.hyper.enhanced.logging.HyperLog
import com.hyper.enhanced.platform.rootapi.GatewayBackedRootPorts
import com.hyper.enhanced.platform.rootapi.HostConfigSyncPort
import com.hyper.enhanced.platform.rootapi.HostProcessControlPort
import com.hyper.enhanced.platform.rootapi.SelfPermissionPort
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Coordinates debounced hook configuration serialization & hot-sync to system and
 * installed host scopes (CE + DE), plus safe host process control and self-permission grants.
 */
class HostConfigOrchestrator(
    private val appContext: Context,
    private val appScope: CoroutineScope,
    private val prefsDataSource: PreferencesDataSource,
    private val rootPorts: GatewayBackedRootPorts,
    private val hostConfigSyncPort: HostConfigSyncPort = rootPorts,
    private val hostProcessControlPort: HostProcessControlPort = rootPorts,
    private val selfPermissionPort: SelfPermissionPort = rootPorts,
    private val syncTargetPackages: List<String> = HostCatalogRegistry.SYNC_TARGET_PACKAGES,
    private val regularRestartPackages: List<String> = HostCatalogRegistry.REGULAR_RESTART_PACKAGES
) {
    private val hostConfigMutex = Mutex()

    @Volatile
    private var pendingSyncJob: Job? = null

    @Volatile
    private var hostSyncListener: ((Boolean) -> Unit)? = null

    fun setHostSyncListener(listener: ((Boolean) -> Unit)?) {
        hostSyncListener = listener
    }

    fun scheduleHostConfigSync() {
        pendingSyncJob?.cancel()
        pendingSyncJob = appScope.launch {
            delay(250L)
            val latest = prefsDataSource.load()
            val synced = syncHookConfigToHosts(latest)
            withContext(Dispatchers.Main) {
                hostSyncListener?.invoke(synced)
            }
        }
    }

    suspend fun syncHookConfigToHosts(updated: ModulePreferences): Boolean = hostConfigMutex.withLock {
        if (!rootPorts.isRootGranted()) return@withLock false
        val json = HostConfigJsonCodec.buildHookConfigJson(updated)
        val installedTargets = resolveInstalledTargets(syncTargetPackages)
        val sysOk = hostConfigSyncPort.writeSystemHookConfig(json).isSuccess
        var pkgsOk = true
        for (pkg in installedTargets) {
            val includeDe = pkg in HostCatalogRegistry.DE_CONFIG_HOST_PACKAGES
            val res = hostConfigSyncPort.writeHostHookConfig(
                targetPackage = pkg,
                content = json,
                includeDeviceProtected = includeDe
            )
            if (!res.isSuccess) {
                pkgsOk = false
                HyperLog.w(TAG, "Failed to sync hook config to $pkg (de=$includeDe): ${res.outputText}")
            }
        }
        sysOk && pkgsOk
    }

    suspend fun restartHostPackage(packageName: String): Boolean {
        if (!HostCatalogRegistry.isForceStoppable(packageName)) return false
        if (!rootPorts.isRootGranted()) return false
        return hostProcessControlPort.forceStopHostPackage(packageName).isSuccess
    }

    suspend fun restartRegularScopes(): Int {
        if (!rootPorts.isRootGranted()) return -1
        val targets = resolveInstalledTargets(
            regularRestartPackages.filter { HostCatalogRegistry.isForceStoppable(it) }
        )
        var stopped = 0
        for (pkg in targets) {
            if (hostProcessControlPort.forceStopHostPackage(pkg).isSuccess) {
                stopped++
            }
        }
        return stopped
    }

    suspend fun restartSystemUi(): Boolean {
        if (!rootPorts.isRootGranted()) return false
        return hostProcessControlPort.restartSystemUi().isSuccess
    }

    suspend fun rebootDevice(): Boolean {
        if (!rootPorts.isRootGranted()) return false
        return hostProcessControlPort.rebootDevice().isSuccess
    }

    suspend fun grantAllPermissionsViaRoot(): Boolean {
        return selfPermissionPort.grantSelfPermissions(
            permissions = CalendarFeatureManifest.DEFAULT_SELF_PERMISSIONS,
            appOps = CalendarFeatureManifest.DEFAULT_SELF_APP_OPS,
            selfPackageName = appContext.packageName
        ).isSuccess
    }

    private suspend fun resolveInstalledTargets(candidates: List<String>): List<String> {
        val pm = appContext.packageManager
        val flags = PackageManager.PackageInfoFlags.of(0L)
        return candidates.distinct().filter { pkg ->
            runCatching { pm.getPackageInfo(pkg, flags) }.isSuccess ||
                hostConfigSyncPort.isHostDataDirPresent(pkg)
        }
    }

    private companion object {
        const val TAG = "HostConfigOrchestrator"
    }
}
