/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Adapted from XiaomiHelper (https://github.com/HowieHChen/XiaomiHelper)
 * Copyright (C) 2023-2025 HowieHChen, howie.dev@outlook.com
 */
package com.hyper.enhanced.systemuiicons

import com.hyper.enhanced.hookkit.FeatureHookPlugin
import com.hyper.enhanced.hookkit.HookRuntimeContext

/**
 * [FeatureHookPlugin] for SystemUI Icon Tuner & Customizer (`com.android.systemui`).
 *
 * Uses exclusive unit ID [UNIT_ID] (`systemui_icons`), strictly isolated from
 * `media_volume_steps_systemui`.
 */
class SystemUiIconsHookPlugin : FeatureHookPlugin {
    override val pluginId: String = PLUGIN_ID
    override val targetPackages: Set<String> = setOf(SystemUiIconsConstants.PKG_SYSTEMUI)
    override val handlesSystemServer: Boolean = false

    @Volatile
    private var coordinator: SystemUiIconsHookCoordinator? = null

    private fun getOrCreateCoordinator(context: HookRuntimeContext): SystemUiIconsHookCoordinator {
        coordinator?.let { return it }
        synchronized(this) {
            coordinator?.let { return it }
            return SystemUiIconsHookCoordinator(
                module = context.module,
                configStore = context.configStore,
                statusWriter = context.statusWriter
            ).also { coordinator = it }
        }
    }

    override fun onPackageLoaded(context: HookRuntimeContext) {
        val param = context.packageLoadedParam ?: return
        getOrCreateCoordinator(context).onPackageLoaded(param, context.processName)
    }

    override fun onPackageReady(context: HookRuntimeContext) {
        val param = context.packageReadyParam ?: return
        getOrCreateCoordinator(context).onPackageReady(param, context.processName)
    }

    companion object {
        const val PLUGIN_ID = SystemUiIconsConstants.PLUGIN_ID
        const val UNIT_ID = SystemUiIconsConstants.UNIT_ID
    }
}
