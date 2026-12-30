/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Adapted from XiaomiHelper (https://github.com/HowieHChen/XiaomiHelper)
 * Copyright (C) 2023-2025 HowieHChen, howie.dev@outlook.com
 */
package com.hyper.enhanced.systemuiicons

import android.content.pm.ApplicationInfo
import android.util.Log
import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.hookkit.HostConfigStore
import com.hyper.enhanced.hookkit.HostStatusWriter
import com.hyper.enhanced.hookkit.SafeHookGuard
import dev.lackluster.mihelper.hook.rules.systemui.compat.CommonClassUtils
import dev.lackluster.mihelper.hook.rules.systemui.compat.FlowCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.IconControllerCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.PairCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.TripleCompat
import dev.lackluster.mihelper.hook.rules.systemui.mobile.StackedMobileIconHook
import dev.lackluster.mihelper.hook.rules.systemui.statusbar.BatteryIndicatorHook
import dev.lackluster.mihelper.hook.rules.systemui.statusbar.CellularIconHook
import dev.lackluster.mihelper.hook.rules.systemui.statusbar.CompoundIconHook
import dev.lackluster.mihelper.hook.rules.systemui.statusbar.IconManagerHook
import dev.lackluster.mihelper.hook.rules.systemui.statusbar.IgnoreSysIconSettingsHook
import dev.lackluster.mihelper.hook.rules.systemui.statusbar.LeftContainerHook
import dev.lackluster.mihelper.hook.rules.systemui.statusbar.NetworkSpeedHook
import dev.lackluster.mihelper.hook.rules.systemui.statusbar.StatusBarIconTintHook
import dev.lackluster.mihelper.hook.rules.systemui.statusbar.WifiIconHook
import dev.lackluster.mihelper.hook.rules.systemui.wifi.CustomWifiSignalIconHook
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Thin coordinator wiring SystemUI Icon Tuner & Customizer hooks to HyperEnhanced's:
 * - three-layer gate (`globalEnabled && systemUiMasterEnabled && anySubFeature`),
 * - cached CE/DE [HostConfigStore] (zero repeated disk I/O inside `intercept` callbacks),
 * - exclusive per-unit [HostStatusWriter] (`unitId = "systemui_icons"`, device-protected),
 * - [SafeHookGuard] fault isolation & Fail-Open behavior.
 */
internal class SystemUiIconsHookCoordinator(
    private val module: XposedModule,
    private val configStore: HostConfigStore = HostConfigStore(),
    private val statusWriter: HostStatusWriter = HostStatusWriter(),
    private val configLoaderOverride: (() -> SystemUiIconsConfig)? = null
) {
    @Volatile
    private var cachedConfig: SystemUiIconsConfig = SystemUiIconsConfig()
    private val initialized = AtomicBoolean(false)

    fun onPackageLoaded(
        param: XposedModuleInterface.PackageLoadedParam,
        processName: String = ""
    ) {
        initializeOnce(
            packageName = param.packageName,
            isFirstPackage = param.isFirstPackage,
            classLoader = param.defaultClassLoader,
            applicationInfo = param.applicationInfo,
            processName = processName,
            phase = "onPackageLoaded"
        )
    }

    fun onPackageReady(
        param: XposedModuleInterface.PackageReadyParam,
        processName: String = ""
    ) {
        initializeOnce(
            packageName = param.packageName,
            isFirstPackage = param.isFirstPackage,
            classLoader = param.classLoader,
            applicationInfo = param.applicationInfo,
            processName = processName,
            phase = "onPackageReady"
        )
    }

    private fun initializeOnce(
        packageName: String,
        isFirstPackage: Boolean,
        classLoader: ClassLoader,
        applicationInfo: ApplicationInfo?,
        processName: String,
        phase: String
    ) {
        if (!isFirstPackage || packageName != SystemUiIconsConstants.PKG_SYSTEMUI) return
        if (processName.isNotBlank() && processName != SystemUiIconsConstants.PKG_SYSTEMUI) return
        if (!initialized.compareAndSet(false, true)) return

        val config = loadInitialConfig(applicationInfo)
        cachedConfig = config

        // First-line zero-side-effect three-layer gate:
        // When globally disabled, master disabled, or no icon sub-feature is active,
        // return immediately without installing ANY hooks or loading ANY classes.
        if (!config.isAnyEffective) {
            writeStatus(HookHealthState.OK, error = null)
            runCatching {
                module.log(
                    Log.INFO,
                    SystemUiIconsConstants.TAG,
                    "SystemUI icons disabled by gate at $phase: " +
                        "globalEnabled=${config.globalEnabled}, systemUiMasterEnabled=${config.systemUiMasterEnabled}"
                )
            }
            return
        }

        val classes = CommonClassUtils(classLoader)
        val flowCompat = FlowCompat(classes)
        val pairCompat = PairCompat(classes)
        val tripleCompat = TripleCompat(classes)
        val iconControllerCompat = IconControllerCompat(classes)
        val configProvider: () -> SystemUiIconsConfig = { cachedConfig }

        val errors = ArrayList<String>()
        var attempted = 0
        var succeeded = 0

        fun runSubHook(name: String, block: () -> Boolean) {
            attempted++
            var installed = false
            val ok = SafeHookGuard.runSafely(
                tag = SystemUiIconsConstants.TAG,
                actionName = "install $name",
                onError = { tr -> errors.add("$name: ${tr.javaClass.simpleName}") }
            ) {
                installed = block()
            }
            if (ok && installed) {
                succeeded++
            } else if (ok) {
                errors.add("$name: target not found")
            }
        }

        if (config.isIgnoreSysSettingsActive) {
            runSubHook("IgnoreSysIconSettings") {
                IgnoreSysIconSettingsHook(module, classLoader, classes, flowCompat, configProvider).install()
            }
        }
        if (config.isIconManagerActive) {
            runSubHook("IconManager") {
                IconManagerHook(module, classLoader, classes, flowCompat, configProvider).install()
            }
        }
        if (config.isCompoundIconActive) {
            runSubHook("CompoundIcon") {
                CompoundIconHook(module, classLoader, classes, iconControllerCompat, configProvider).install()
            }
        }
        if (config.isLeftContainerActive) {
            runSubHook("LeftContainer") {
                LeftContainerHook(module, classLoader, classes, flowCompat, configProvider).install()
            }
        }
        if (config.isBatteryStyleActive || config.isBatteryDetailActive) {
            val batteryHook = BatteryIndicatorHook(module, classLoader, classes, configProvider)
            if (config.isBatteryStyleActive) {
                runSubHook("BatteryIndicatorStyle") { batteryHook.installStyle() }
            }
            if (config.isBatteryDetailActive) {
                runSubHook("BatteryIndicatorDetail") { batteryHook.installDetail() }
            }
        }
        if (config.isHideCellularActive || config.isCellularDetailActive) {
            val cellularHook = CellularIconHook(module, classLoader, classes, flowCompat, pairCompat, configProvider)
            if (config.isHideCellularActive) {
                runSubHook("HideCellularIcon") { cellularHook.installHideCellular() }
            }
            if (config.isCellularDetailActive) {
                runSubHook("CellularIconDetails") { cellularHook.installCellularDetails() }
            }
        }
        if (config.isHideUnavailableWifiActive || config.isWifiPaddingActive || config.isWifiDetailActive) {
            val wifiHook = WifiIconHook(module, classLoader, classes, flowCompat, configProvider)
            if (config.isHideUnavailableWifiActive) {
                runSubHook("HideUnavailableWifi") { wifiHook.installHideUnavailableWifi() }
            }
            if (config.isWifiPaddingActive) {
                runSubHook("CustomizeWifiIconPadding") { wifiHook.installPadding() }
            }
            if (config.isWifiDetailActive) {
                runSubHook("WifiIconDetails") { wifiHook.installDetails() }
            }
        }
        if (config.isStackedMobileActive || config.isCustomWifiActive) {
            runSubHook("StatusBarIconTint") {
                StatusBarIconTintHook(module, classLoader, configProvider).install()
            }
        }
        if (config.isStackedMobileActive) {
            runSubHook("StackedMobileIcon") {
                StackedMobileIconHook(
                    module, classLoader, classes, flowCompat, tripleCompat, iconControllerCompat, configProvider
                ).install()
            }
        }
        if (config.isCustomWifiActive) {
            runSubHook("CustomWifiSignalIcon") {
                CustomWifiSignalIconHook(
                    module, classLoader, classes, flowCompat, iconControllerCompat, configProvider
                ).install()
            }
        }
        if (config.isNetworkSpeedActive) {
            runSubHook("NetworkSpeed") {
                NetworkSpeedHook(module, classLoader, classes, configProvider).install()
            }
        }

        val state = resolveHealthState(attempted, succeeded)
        val errorSummary = errors.takeIf { it.isNotEmpty() }?.joinToString("; ")
        writeStatus(state, errorSummary)
        runCatching {
            module.log(
                if (state == HookHealthState.FAILED) Log.ERROR else Log.INFO,
                SystemUiIconsConstants.TAG,
                "SystemUI icons initialized at $phase: state=$state ($succeeded/$attempted)" +
                    if (errorSummary != null) " errors=[$errorSummary]" else ""
            )
        }
    }

    private fun loadInitialConfig(appInfo: ApplicationInfo?): SystemUiIconsConfig {
        configLoaderOverride?.let { return it() }
        val deDir = appInfo?.deviceProtectedDataDir
        val ceDir = appInfo?.dataDir
        val configFileName = com.hyper.enhanced.contract.HookConfigKeys.HOOK_CONFIG_FILENAME
        val deFile = deDir?.takeIf { it.isNotBlank() }?.let { File(it, "files/$configFileName") }
            ?.takeIf { it.exists() && it.canRead() }
        val ceFile = ceDir?.takeIf { it.isNotBlank() }?.let { File(it, "files/$configFileName") }
            ?.takeIf { it.exists() && it.canRead() }
        val chosen = when {
            deFile != null && ceFile != null -> if (ceFile.lastModified() > deFile.lastModified()) ceFile else deFile
            deFile != null -> deFile
            ceFile != null -> ceFile
            else -> null
        }
        if (chosen != null) {
            return SystemUiIconsConfig.fromJson(configStore.loadFile(chosen))
        }
        val json = configStore.loadHostConfig(SystemUiIconsConstants.PKG_SYSTEMUI, includeDeviceProtected = true)
        return SystemUiIconsConfig.fromJson(json)
    }

    private fun writeStatus(state: HookHealthState, error: String?) {
        statusWriter.writeUnitStatus(
            packageName = SystemUiIconsConstants.PKG_SYSTEMUI,
            unitId = SystemUiIconsConstants.UNIT_ID,
            state = state,
            error = error,
            deviceProtected = true
        )
    }

    internal companion object {
        fun resolveHealthState(attempted: Int, succeeded: Int): HookHealthState = when {
            attempted <= 0 -> HookHealthState.OK
            succeeded <= 0 -> HookHealthState.FAILED
            succeeded < attempted -> HookHealthState.PARTIAL
            else -> HookHealthState.OK
        }
    }
}
