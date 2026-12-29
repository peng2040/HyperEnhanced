package com.hyper.enhanced.systemtweaks

import com.hyper.enhanced.hookkit.FeatureHookPlugin
import com.hyper.enhanced.hookkit.HookRuntimeContext
import com.hyper.enhanced.systemtweaks.contacts.ContactsBusinessHallAdBlockHook
import com.hyper.enhanced.systemtweaks.media.MediaVolumeStepsHook
import com.hyper.enhanced.systemtweaks.securitycenter.SecurityCenterNetworkAssistantHook
import com.hyper.enhanced.systemtweaks.settings.SettingsGoogleEntryHook

/**
 * [FeatureHookPlugin] for media volume steps across `system_server` and `com.android.systemui`.
 */
class MediaVolumeStepsHookPlugin : FeatureHookPlugin {
    override val pluginId: String = PLUGIN_ID
    override val handlesSystemServer: Boolean = true
    override val targetPackages: Set<String> = setOf(MediaVolumeStepsHook.PKG_SYSTEMUI)

    @Volatile
    private var hook: MediaVolumeStepsHook? = null

    private fun getOrCreate(context: HookRuntimeContext): MediaVolumeStepsHook {
        hook?.let { return it }
        synchronized(this) {
            hook?.let { return it }
            return MediaVolumeStepsHook(
                module = context.module,
                configStore = context.configStore,
                statusWriter = context.statusWriter
            ).also { hook = it }
        }
    }

    override fun onSystemServerStarting(context: HookRuntimeContext) {
        val param = context.systemServerParam ?: return
        getOrCreate(context).onSystemServerStarting(param)
    }

    override fun onPackageReady(context: HookRuntimeContext) {
        val param = context.packageReadyParam ?: return
        getOrCreate(context).onPackageReady(param, context.processName)
    }

    companion object {
        const val PLUGIN_ID = "system-tweaks-media-volume"
        const val UNIT_SYSTEM = "media_volume_steps_system"
        const val UNIT_SYSTEMUI = "media_volume_steps_systemui"
    }
}

/**
 * [FeatureHookPlugin] for restoring the Google settings entry in `com.android.settings`.
 */
class SettingsGoogleHookPlugin : FeatureHookPlugin {
    override val pluginId: String = PLUGIN_ID
    override val targetPackages: Set<String> = setOf(SettingsGoogleEntryHook.PKG_SETTINGS)

    @Volatile
    private var hook: SettingsGoogleEntryHook? = null

    private fun getOrCreate(context: HookRuntimeContext): SettingsGoogleEntryHook {
        hook?.let { return it }
        synchronized(this) {
            hook?.let { return it }
            return SettingsGoogleEntryHook(
                module = context.module,
                configStore = context.configStore,
                statusWriter = context.statusWriter
            ).also { hook = it }
        }
    }

    override fun onPackageReady(context: HookRuntimeContext) {
        val param = context.packageReadyParam ?: return
        getOrCreate(context).onPackageReady(param)
    }

    companion object {
        const val PLUGIN_ID = "system-tweaks-settings-google"
        const val UNIT_ID = "settings_google_entry"
    }
}

/**
 * [FeatureHookPlugin] for restoring NetworkAssistant in `com.miui.securitycenter`.
 */
class SecurityCenterNetworkAssistantHookPlugin : FeatureHookPlugin {
    override val pluginId: String = PLUGIN_ID
    override val targetPackages: Set<String> = setOf(SecurityCenterNetworkAssistantHook.PKG_SECURITY_CENTER)

    @Volatile
    private var hook: SecurityCenterNetworkAssistantHook? = null

    private fun getOrCreate(context: HookRuntimeContext): SecurityCenterNetworkAssistantHook {
        hook?.let { return it }
        synchronized(this) {
            hook?.let { return it }
            return SecurityCenterNetworkAssistantHook(
                module = context.module,
                configStore = context.configStore,
                statusWriter = context.statusWriter
            ).also { hook = it }
        }
    }

    override fun onPackageReady(context: HookRuntimeContext) {
        val param = context.packageReadyParam ?: return
        getOrCreate(context).onPackageReady(param, context.processName)
    }

    companion object {
        const val PLUGIN_ID = "system-tweaks-securitycenter-traffic"
        const val UNIT_ID = "securitycenter_network_assistant"
    }
}

/**
 * [FeatureHookPlugin] for Contacts BusinessHall ad blocking and offline bypass (`com.android.contacts`).
 */
class ContactsBusinessHallHookPlugin : FeatureHookPlugin {
    override val pluginId: String = PLUGIN_ID
    override val targetPackages: Set<String> = setOf(ContactsBusinessHallAdBlockHook.PKG_CONTACTS)

    @Volatile
    private var hook: ContactsBusinessHallAdBlockHook? = null

    private fun getOrCreate(context: HookRuntimeContext): ContactsBusinessHallAdBlockHook {
        hook?.let { return it }
        synchronized(this) {
            hook?.let { return it }
            return ContactsBusinessHallAdBlockHook(
                module = context.module,
                configStore = context.configStore,
                statusWriter = context.statusWriter
            ).also { hook = it }
        }
    }

    override fun onPackageReady(context: HookRuntimeContext) {
        val param = context.packageReadyParam ?: return
        getOrCreate(context).onPackageReady(param, context.processName)
    }

    companion object {
        const val PLUGIN_ID = "system-tweaks-contacts-businesshall"
        const val UNIT_AD_BLOCK = "contacts_businesshall_adblock"
        const val UNIT_OFFLINE_BYPASS = "contacts_offline_bypass"
    }
}

/**
 * Registry helper exporting all 4 lightweight system tweak plugins.
 */
object SystemTweaksHookPlugins {
    fun all(): List<FeatureHookPlugin> = listOf(
        MediaVolumeStepsHookPlugin(),
        SettingsGoogleHookPlugin(),
        SecurityCenterNetworkAssistantHookPlugin(),
        ContactsBusinessHallHookPlugin()
    )
}
