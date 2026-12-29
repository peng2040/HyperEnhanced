/*
 * Adapted from HyperPasskey (https://github.com/Howard20181/HyperPasskey)
 * Copyright (C) Howard20181
 * Modified for HyperEnhanced integration (2026-12-23)
 *
 * Licensed under the GNU General Public License v3.0 (GPL-3.0).
 */
package com.hyper.enhanced.passkey

import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.hookkit.FeatureHookPlugin
import com.hyper.enhanced.hookkit.HookRuntimeContext

/**
 * [FeatureHookPlugin] adapter for HyperPasskey covering `system_server`,
 * `com.android.settings`, `com.miui.securitycenter`, and `com.xiaomi.scanner`.
 */
class PasskeyHookPlugin : FeatureHookPlugin {
    override val pluginId: String = PLUGIN_ID
    override val handlesSystemServer: Boolean = true
    override val targetPackages: Set<String> = setOf(
        PasskeyConstants.PKG_SETTINGS,
        PasskeyConstants.PKG_SECURITY_CENTER,
        PasskeyConstants.PKG_XIAOMI_SCANNER
    )

    @Volatile
    private var coordinator: PasskeyHookCoordinator? = null

    private fun getOrCreateCoordinator(context: HookRuntimeContext): PasskeyHookCoordinator {
        coordinator?.let { return it }
        synchronized(this) {
            coordinator?.let { return it }
            return PasskeyHookCoordinator(
                module = context.module,
                configStore = context.configStore,
                statusWriter = context.statusWriter
            ).also { coordinator = it }
        }
    }

    override fun onSystemServerStarting(context: HookRuntimeContext) {
        val param = context.systemServerParam ?: return
        getOrCreateCoordinator(context).onSystemServerStarting(param)
    }

    override fun onPackageReady(context: HookRuntimeContext) {
        val param = context.packageReadyParam ?: return
        getOrCreateCoordinator(context).onPackageReady(param, context.processName)
    }

    companion object {
        const val PLUGIN_ID = "passkey"
        const val UNIT_SYSTEM = "passkey_system"
        const val UNIT_SETTINGS = "passkey_settings"
        const val UNIT_SECURITY_CENTER = "passkey_securitycenter"
        const val UNIT_SCANNER = "passkey_scanner"

        internal fun toHealthState(ok: Boolean, partial: Boolean): HookHealthState = when {
            !ok -> HookHealthState.FAILED
            partial -> HookHealthState.PARTIAL
            else -> HookHealthState.OK
        }
    }
}
