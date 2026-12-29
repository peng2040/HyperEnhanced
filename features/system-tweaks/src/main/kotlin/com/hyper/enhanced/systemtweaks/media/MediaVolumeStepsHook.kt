/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Inspired by HyperCeiler's media volume steps concept
 * (https://github.com/ReChronoRain/HyperCeiler), reimplemented from scratch
 * for HyperOS 4 (Android 17 / SDK 37) without altering ro.config.media_vol_steps
 * so native 150-level stepless sliders and Bluetooth absolute volume remain intact.
 */
package com.hyper.enhanced.systemtweaks.media

import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.hookkit.HostConfigStore
import com.hyper.enhanced.hookkit.HostStatusWriter
import com.hyper.enhanced.hookkit.SafeHookGuard
import com.hyper.enhanced.systemtweaks.MediaVolumeStepsHookPlugin
import com.hyper.enhanced.systemtweaks.common.SnapshotConfigBinder
import com.hyper.enhanced.systemtweaks.common.SystemTweaksJsonParser

import android.content.ComponentName
import android.content.ContextWrapper
import android.util.Log
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import org.json.JSONObject
import java.io.File
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.WeakHashMap

internal object MediaVolumeStepsSpec {
    const val DEFAULT_STEPS = 30
    const val STOCK_STEPS = 15
    const val STREAM_MUSIC = 3
    val SUPPORTED_STEPS: List<Int> = listOf(15, 25, 30, 50, 75, 150)

    fun sanitizeSteps(raw: Int): Int {
        return if (raw in SUPPORTED_STEPS) raw else DEFAULT_STEPS
    }

    /**
     * Computes the per-key-press index step for AudioServiceStubImpl.getMusicVolumeStep.
     * Leaves original behavior untouched when maxVolume <= 15, CTS/non-stepless fallback
     * returned <= 1, or target steps is the stock 15-step setting.
     */
    fun computeMusicVolumeStep(maxVolume: Int, targetSteps: Int, originalStep: Int): Int {
        if (maxVolume <= STOCK_STEPS || originalStep <= 1) return originalStep
        val steps = sanitizeSteps(targetSteps)
        if (steps <= STOCK_STEPS) return originalStep
        return (maxVolume / steps).coerceIn(1, maxVolume)
    }

    /**
     * Computes the Control Center VolumeSliderController.sliderKeyStep value.
     * sliderMaxValue is typically streamMaxVolume * 1000 (e.g. 150000 on HyperOS 4).
     */
    fun computeControlCenterSliderKeyStep(
        sliderMaxValue: Int,
        targetSteps: Int,
        enabled: Boolean,
        fallbackSteps: Int = STOCK_STEPS
    ): Int {
        if (sliderMaxValue <= 0) return 0
        val effectiveSteps = if (enabled) sanitizeSteps(targetSteps) else fallbackSteps.coerceAtLeast(1)
        return (sliderMaxValue / effectiveSteps).coerceAtLeast(1)
    }
}

internal data class MediaVolumeStepsConfig(
    val globalEnabled: Boolean = true,
    val systemMasterEnabled: Boolean = true,
    val enabled: Boolean = false,
    val steps: Int = MediaVolumeStepsSpec.DEFAULT_STEPS,
    val syncControlCenter: Boolean = true
) {
    val effectiveSteps: Int
        get() = MediaVolumeStepsSpec.sanitizeSteps(steps)

    val isSystemEffective: Boolean
        get() = globalEnabled && systemMasterEnabled && enabled

    val isControlCenterEffective: Boolean
        get() = isSystemEffective && syncControlCenter

    companion object {
        fun fromJsonObject(json: JSONObject): MediaVolumeStepsConfig = MediaVolumeStepsConfig(
            globalEnabled = json.optBoolean("globalEnabled", true),
            systemMasterEnabled = json.optBoolean("systemMasterEnabled", true),
            enabled = json.optBoolean("systemMediaVolumeStepsEnabled", false),
            steps = MediaVolumeStepsSpec.sanitizeSteps(
                json.optInt("systemMediaVolumeSteps", MediaVolumeStepsSpec.DEFAULT_STEPS)
            ),
            syncControlCenter = json.optBoolean("systemMediaVolumeSyncControlCenter", true)
        )

        fun parseFromJson(raw: String?): MediaVolumeStepsConfig {
            if (raw.isNullOrBlank()) return MediaVolumeStepsConfig()
            val bools = SystemTweaksJsonParser.parseBooleans(raw)
            val ints = SystemTweaksJsonParser.parseInts(raw)
            if (bools.isEmpty() && ints.isEmpty()) return MediaVolumeStepsConfig()
            return MediaVolumeStepsConfig(
                globalEnabled = bools["globalEnabled"] ?: true,
                systemMasterEnabled = bools["systemMasterEnabled"] ?: true,
                enabled = bools["systemMediaVolumeStepsEnabled"] ?: false,
                steps = MediaVolumeStepsSpec.sanitizeSteps(
                    ints["systemMediaVolumeSteps"] ?: MediaVolumeStepsSpec.DEFAULT_STEPS
                ),
                syncControlCenter = bools["systemMediaVolumeSyncControlCenter"] ?: true
            )
        }
    }
}

internal class MediaVolumeStepsHook(
    private val module: XposedModule,
    private val configStore: HostConfigStore = HostConfigStore(),
    private val statusWriter: HostStatusWriter = HostStatusWriter()
) {

    private val systemConfigBinder = SnapshotConfigBinder(
        defaultValue = MediaVolumeStepsConfig(),
        mapper = MediaVolumeStepsConfig::fromJsonObject
    )
    private val systemUiConfigBinder = SnapshotConfigBinder(
        defaultValue = MediaVolumeStepsConfig(),
        mapper = MediaVolumeStepsConfig::fromJsonObject
    )
    private val bypassingGetKeyStep = object : ThreadLocal<Boolean>() {
        override fun initialValue(): Boolean = false
    }
    private val hookedPluginLoaders = WeakHashMap<ClassLoader, Boolean>()

    fun onSystemServerStarting(param: XposedModuleInterface.SystemServerStartingParam) {
        val unitId = MediaVolumeStepsHookPlugin.UNIT_SYSTEM
        SafeHookGuard.bindUnitStatus(
            unitId = unitId,
            packageName = "system",
            statusWriter = statusWriter,
            deviceProtected = false
        )
        val config = systemConfigBinder.preloadSystem(configStore)
        if (!config.isSystemEffective) {
            writeStatus(SYSTEM_STATUS_PATH, ok = true)
            return
        }

        runCatching {
            val stubClass = param.classLoader.loadClass(CLASS_AUDIO_SERVICE_STUB_IMPL)
            val method = stubClass.getDeclaredMethod(
                "getMusicVolumeStep",
                Int::class.javaPrimitiveType,
                String::class.java,
                Int::class.javaPrimitiveType
            )
            val builder = module.hook(method)
            if (module.apiVersion >= 102) {
                builder.setId("system:media_volume_steps")
            }
            builder.intercept { chain ->
                val originalResult = chain.proceed()
                SafeHookGuard.guardCall(
                    unitId = unitId,
                    tag = TAG,
                    actionName = "getMusicVolumeStep",
                    statusWriter = statusWriter,
                    packageName = "system",
                    bypass = { originalResult },
                    block = {
                        val originalStep = originalResult as? Int ?: return@guardCall originalResult
                        val stream = chain.args.getOrNull(0) as? Int ?: return@guardCall originalResult
                        if (stream != MediaVolumeStepsSpec.STREAM_MUSIC) return@guardCall originalResult
                        val maxVolume = chain.args.getOrNull(2) as? Int ?: return@guardCall originalResult
                        // Hot path in system_server: lock-free snapshot + reference-identity cache.
                        val latest = systemConfigBinder.snapshotSystem(configStore)
                        if (!latest.isSystemEffective) return@guardCall originalResult
                        MediaVolumeStepsSpec.computeMusicVolumeStep(
                            maxVolume = maxVolume,
                            targetSteps = latest.effectiveSteps,
                            originalStep = originalStep
                        )
                    }
                )
            }
            writeStatus(SYSTEM_STATUS_PATH, ok = true)
            module.log(
                Log.INFO,
                TAG,
                "System media volume steps hook installed (initialSteps=${config.effectiveSteps})"
            )
        }.onFailure { t ->
            val err = "${t.javaClass.simpleName}: ${t.message ?: "unknown"}"
            writeStatus(SYSTEM_STATUS_PATH, ok = false, error = err)
            module.log(Log.ERROR, TAG, "Failed to install system media volume steps hook: $err", t)
        }
    }

    fun onPackageReady(
        param: XposedModuleInterface.PackageReadyParam,
        processName: String = ""
    ) {
        if (!param.isFirstPackage || param.packageName != PKG_SYSTEMUI) return
        if (processName.isNotBlank() && processName != PKG_SYSTEMUI) return

        val unitId = MediaVolumeStepsHookPlugin.UNIT_SYSTEMUI
        SafeHookGuard.bindUnitStatus(
            unitId = unitId,
            packageName = PKG_SYSTEMUI,
            statusWriter = statusWriter,
            deviceProtected = true
        )

        val appInfo = param.applicationInfo
        val deDir = appInfo.deviceProtectedDataDir
        val ceDir = appInfo.dataDir
        val statusPath = when {
            !deDir.isNullOrBlank() -> "$deDir/files/$SYSTEMUI_STATUS_FILENAME"
            !ceDir.isNullOrBlank() -> "$ceDir/files/$SYSTEMUI_STATUS_FILENAME"
            else -> SYSTEMUI_DE_STATUS_PATH
        }

        val config = systemUiConfigBinder.preloadHost(configStore, PKG_SYSTEMUI, includeDeviceProtected = true)
        if (!config.isControlCenterEffective) {
            writeStatus(statusPath, ok = true)
            return
        }

        runCatching {
            val factoryClass = param.classLoader.loadClass(CLASS_PLUGIN_FACTORY)
            val componentField = findField(factoryClass, "componentName", "mComponentName")
                ?: throw NoSuchFieldException("PluginFactory.componentName/mComponentName not found")
            val createCtxMethod = factoryClass.getDeclaredMethod("createPluginContext")

            val builder = module.hook(createCtxMethod)
            if (module.apiVersion >= 102) {
                builder.setId("systemui:plugin_factory_media_volume")
            }
            builder.intercept { chain ->
                val result = chain.proceed()
                SafeHookGuard.guardCall(
                    unitId = unitId,
                    tag = TAG,
                    actionName = "PluginFactory.createPluginContext",
                    statusWriter = statusWriter,
                    packageName = PKG_SYSTEMUI,
                    deviceProtected = true,
                    bypass = { result },
                    block = {
                        val wrapper = result as? ContextWrapper ?: return@guardCall result
                        val factory = chain.thisObject ?: return@guardCall result
                        val component = runCatching { componentField.get(factory) as? ComponentName }.getOrNull()
                            ?: return@guardCall result
                        if (component.packageName == PKG_SYSTEMUI_PLUGIN &&
                            component.className in TARGET_PLUGIN_COMPONENTS
                        ) {
                            val pluginLoader = wrapper.classLoader ?: return@guardCall result
                            installControlCenterPluginHooks(pluginLoader, statusPath)
                        }
                        result
                    }
                )
            }
            writeStatus(statusPath, ok = true)
            module.log(Log.INFO, TAG, "SystemUI PluginFactory hook installed for media volume sync")
        }.onFailure { t ->
            val err = "${t.javaClass.simpleName}: ${t.message ?: "unknown"}"
            writeStatus(statusPath, ok = false, error = err)
            module.log(Log.ERROR, TAG, "Failed to install SystemUI media volume hook: $err", t)
        }
    }

    private fun installControlCenterPluginHooks(
        pluginLoader: ClassLoader,
        statusPath: String
    ) {
        val shouldInstall = synchronized(hookedPluginLoaders) {
            if (hookedPluginLoaders[pluginLoader] == true) {
                false
            } else {
                hookedPluginLoaders[pluginLoader] = true
                true
            }
        }
        if (!shouldInstall) return

        val unitId = MediaVolumeStepsHookPlugin.UNIT_SYSTEMUI
        runCatching {
            val controllerClass = pluginLoader.loadClass(CLASS_VOLUME_SLIDER_CONTROLLER)
            val companionClass = pluginLoader.loadClass(CLASS_VOLUME_SLIDER_COMPANION)
            val getKeyStepMethod: Method = companionClass.getDeclaredMethod(
                "getKeyStep",
                Int::class.javaPrimitiveType
            )
            val changeVolumeMethod: Method = controllerClass.getDeclaredMethod(
                "changeVolume",
                Boolean::class.javaPrimitiveType
            )
            val sliderMaxField: Field = findField(controllerClass, "sliderMaxValue")
                ?: throw NoSuchFieldException("VolumeSliderController.sliderMaxValue not found")
            val sliderKeyStepField: Field = findField(controllerClass, "sliderKeyStep")
                ?: throw NoSuchFieldException("VolumeSliderController.sliderKeyStep not found")
            val streamMaxField: Field? = findField(controllerClass, "streamMaxVolume")
            val companionField: Field? = findField(controllerClass, "Companion")

            val keyStepBuilder = module.hook(getKeyStepMethod)
            if (module.apiVersion >= 102) {
                keyStepBuilder.setId("systemui:cc_volume_get_key_step")
            }
            keyStepBuilder.intercept { chain ->
                val original = chain.proceed()
                if (bypassingGetKeyStep.get() == true) {
                    return@intercept original
                }
                SafeHookGuard.guardCall(
                    unitId = unitId,
                    tag = TAG,
                    actionName = "VolumeSliderController.getKeyStep",
                    statusWriter = statusWriter,
                    packageName = PKG_SYSTEMUI,
                    deviceProtected = true,
                    bypass = { original },
                    block = {
                        // Hot path in SystemUI: lock-free snapshot + reference-identity cache.
                        val latest = systemUiConfigBinder.snapshotHost(
                            configStore,
                            PKG_SYSTEMUI,
                            includeDeviceProtected = true
                        )
                        if (!latest.isControlCenterEffective || latest.effectiveSteps <= MediaVolumeStepsSpec.STOCK_STEPS) {
                            original
                        } else {
                            latest.effectiveSteps
                        }
                    }
                )
            }

            val changeVolBuilder = module.hook(changeVolumeMethod)
            if (module.apiVersion >= 102) {
                changeVolBuilder.setId("systemui:cc_volume_change_volume")
            }
            changeVolBuilder.intercept { chain ->
                SafeHookGuard.guardCall(
                    unitId = unitId,
                    tag = TAG,
                    actionName = "VolumeSliderController.changeVolume",
                    statusWriter = statusWriter,
                    packageName = PKG_SYSTEMUI,
                    deviceProtected = true,
                    bypass = { chain.proceed() },
                    block = {
                        val instance = chain.thisObject
                        if (instance != null) {
                            runCatching {
                                val sliderMax = sliderMaxField.getInt(instance)
                                if (sliderMax > 0) {
                                    // Hot path in SystemUI: lock-free snapshot + reference-identity cache.
                                    val latest = systemUiConfigBinder.snapshotHost(
                                        configStore,
                                        PKG_SYSTEMUI,
                                        includeDeviceProtected = true
                                    )
                                    val fallbackSteps = if (!latest.isControlCenterEffective || latest.effectiveSteps <= MediaVolumeStepsSpec.STOCK_STEPS) {
                                        resolveOriginalKeyStep(
                                            companionField = companionField,
                                            getKeyStepMethod = getKeyStepMethod,
                                            streamMaxField = streamMaxField,
                                            instance = instance
                                        )
                                    } else {
                                        MediaVolumeStepsSpec.STOCK_STEPS
                                    }
                                    val nextStep = MediaVolumeStepsSpec.computeControlCenterSliderKeyStep(
                                        sliderMaxValue = sliderMax,
                                        targetSteps = latest.effectiveSteps,
                                        enabled = latest.isControlCenterEffective && latest.effectiveSteps > MediaVolumeStepsSpec.STOCK_STEPS,
                                        fallbackSteps = fallbackSteps
                                    )
                                    if (nextStep > 0) {
                                        sliderKeyStepField.setInt(instance, nextStep)
                                    }
                                }
                            }.onFailure { t ->
                                module.log(Log.WARN, TAG, "Failed to refresh Control Center sliderKeyStep: ${t.message}")
                            }
                        }
                        chain.proceed()
                    }
                )
            }
            writeStatus(statusPath, ok = true)
            module.log(Log.INFO, TAG, "Control Center VolumeSliderController hooks installed")
        }.onFailure { t ->
            synchronized(hookedPluginLoaders) {
                hookedPluginLoaders.remove(pluginLoader)
            }
            val err = "${t.javaClass.simpleName}: ${t.message ?: "unknown"}"
            writeStatus(statusPath, ok = false, error = err)
            module.log(Log.ERROR, TAG, "Failed to hook Control Center VolumeSliderController: $err", t)
        }
    }

    private fun resolveOriginalKeyStep(
        companionField: Field?,
        getKeyStepMethod: Method,
        streamMaxField: Field?,
        instance: Any
    ): Int {
        return runCatching {
            val companion = companionField?.get(null) ?: return MediaVolumeStepsSpec.STOCK_STEPS
            val streamMax = streamMaxField?.getInt(instance) ?: return MediaVolumeStepsSpec.STOCK_STEPS
            // Bypass our own getKeyStep hook to prevent reentrant recursion or false reentrantSkips.
            val prev = bypassingGetKeyStep.get() == true
            bypassingGetKeyStep.set(true)
            val resolved = try {
                getKeyStepMethod.invoke(companion, streamMax) as? Int
            } finally {
                bypassingGetKeyStep.set(prev)
            }
            if (resolved != null && resolved > 0) resolved else MediaVolumeStepsSpec.STOCK_STEPS
        }.getOrDefault(MediaVolumeStepsSpec.STOCK_STEPS)
    }

    private fun findField(cls: Class<*>, vararg names: String): Field? {
        for (name in names) {
            try {
                return cls.getDeclaredField(name).apply { isAccessible = true }
            } catch (_: NoSuchFieldException) {
            }
        }
        return null
    }

    private fun writeStatus(
        path: String,
        ok: Boolean,
        error: String? = null
    ) {
        val state = if (ok) HookHealthState.OK else HookHealthState.FAILED
        val cleanError = error?.replace('\n', ' ')?.replace('\r', ' ')?.trim()?.takeIf { it.isNotEmpty() }
        val isSystem = path == SYSTEM_STATUS_PATH
        val unitId = if (isSystem) {
            MediaVolumeStepsHookPlugin.UNIT_SYSTEM
        } else {
            MediaVolumeStepsHookPlugin.UNIT_SYSTEMUI
        }
        val payload = JSONObject()
            .put("unitId", unitId)
            .put("ok", ok)
            .put("partial", false)
            .put("state", state.name)
            .put("ts", System.currentTimeMillis())
            .apply {
                if (cleanError != null) put("error", cleanError)
            }
            .toString()
        // Async debounced writes off host main / Binder threads.
        statusWriter.writeStatusFile(File(path), payload)
        statusWriter.writeUnitStatus(
            packageName = if (isSystem) "system" else PKG_SYSTEMUI,
            unitId = unitId,
            state = state,
            error = cleanError,
            deviceProtected = !isSystem
        )
    }

    companion object {
        private const val TAG = "HyperEnhancedMediaVol"
        private const val CONFIG_FILENAME = "hyper_enhanced_hook_config.json"
        private const val SYSTEM_CONFIG_PATH = "/data/system/hyper_enhanced/$CONFIG_FILENAME"
        private const val SYSTEM_STATUS_PATH = "/data/system/hyper_enhanced/media_volume_steps_status.json"
        const val PKG_SYSTEMUI = "com.android.systemui"
        private const val PKG_SYSTEMUI_PLUGIN = "miui.systemui.plugin"
        private const val SYSTEMUI_STATUS_FILENAME = "hyper_enhanced_media_volume_status.json"
        private const val SYSTEMUI_DE_CONFIG_PATH = "/data/user_de/0/com.android.systemui/files/$CONFIG_FILENAME"
        private const val SYSTEMUI_CE_CONFIG_PATH = "/data/data/com.android.systemui/files/$CONFIG_FILENAME"
        private const val SYSTEMUI_DE_STATUS_PATH = "/data/user_de/0/com.android.systemui/files/$SYSTEMUI_STATUS_FILENAME"
        private const val CLASS_AUDIO_SERVICE_STUB_IMPL = "com.android.server.audio.AudioServiceStubImpl"
        private const val CLASS_PLUGIN_FACTORY = "com.android.systemui.shared.plugins.PluginInstance\$PluginFactory"
        private const val CLASS_VOLUME_SLIDER_CONTROLLER = "miui.systemui.controlcenter.panel.main.volume.VolumeSliderController"
        private const val CLASS_VOLUME_SLIDER_COMPANION = "miui.systemui.controlcenter.panel.main.volume.VolumeSliderController\$Companion"
        private val TARGET_PLUGIN_COMPONENTS = setOf(
            "miui.systemui.controlcenter.MiuiControlCenter",
            "miui.systemui.quicksettings.LocalMiuiQSTilePlugin"
        )
    }
}
