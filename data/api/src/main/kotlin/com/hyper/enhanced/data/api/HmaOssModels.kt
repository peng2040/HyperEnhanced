package com.hyper.enhanced.data.api

/**
 * HMA-OSS (`org.frknkrc44.hma_oss`) 模板条目（纯 JVM，零 Android/Root 依赖）。
 */
data class HmaOssTemplate(
    val isWhitelist: Boolean = false,
    val appList: List<String> = emptyList()
)

/**
 * HMA-OSS 单应用作用域配置条目（对齐上游 `JsonConfig.AppConfig`）。
 */
data class HmaOssScopeEntry(
    val useWhitelist: Boolean = false,
    val excludeSystemApps: Boolean = true,
    val hideInstallationSource: Boolean = false,
    val hideSystemInstallationSource: Boolean = false,
    val excludeTargetInstallationSource: Boolean = false,
    val invertActivityLaunchProtection: Boolean = false,
    val excludeVoldIsolation: Boolean = false,
    val applyTemplates: List<String> = emptyList(),
    val applyPresets: List<String> = emptyList(),
    val extraAppList: List<String> = emptyList(),
    val extraOppositeAppList: List<String> = emptyList()
)

/**
 * HMA-OSS 主配置模型（对齐上游 `JsonConfig`，`configVersion = 95`）。
 *
 * [rawJson] 用于在编解码往返时无损保留未在本编辑器直接暴露的高级字段
 * （如 `settingsTemplates`、`disabledHooks`、`defaultConfig`、`extraSettings`、
 * `applySettingTemplates`、`applySettingsPresets`、`restrictedZygotePermissions`、
 * `ignoredPackagesForPresets` 等）。
 */
data class HmaOssConfigModel(
    val configVersion: Int = DEFAULT_CONFIG_VERSION,
    val detailLog: Boolean = false,
    val errorOnlyLog: Boolean = false,
    val maxLogSize: Int = DEFAULT_MAX_LOG_SIZE_KB,
    val forceMountData: Boolean = true,
    val disableActivityLaunchProtection: Boolean = false,
    val altAppDataIsolation: Boolean = false,
    val altVoldAppDataIsolation: Boolean = false,
    val skipSystemAppDataIsolation: Boolean = true,
    val templates: Map<String, HmaOssTemplate> = emptyMap(),
    val scope: Map<String, HmaOssScopeEntry> = emptyMap(),
    val rawJson: String = ""
) {
    companion object {
        const val DEFAULT_CONFIG_VERSION = 95
        const val DEFAULT_MAX_LOG_SIZE_KB = 512
        const val DEFAULT_TEMPLATE_NAME = "默认隐藏"
    }
}

/**
 * HMA-OSS 内置 `preset_cache_v2.json` 分类缓存摘要。
 */
data class HmaOssPresetCache(
    val categories: Map<String, List<String>> = emptyMap(),
    val riskyPackages: List<String> = emptyList()
)

/**
 * HMA-OSS 历史配置备份条目。
 */
data class HmaOssBackupEntry(
    val fileName: String,
    val sizeBytes: Long,
    val modifiedEpochSec: Long
)

/**
 * 面向 UI 的 HMA-OSS 运行与配置状态快照。
 */
data class HmaOssStateView(
    val loading: Boolean = false,
    val isBusy: Boolean = false,
    val probed: Boolean = false,
    val moduleInstalled: Boolean = false,
    val moduleVersion: String = "",
    val appInstalled: Boolean = false,
    val workMode: Int? = null,
    val managerUid: Int? = null,
    val runtimeDir: String = "",
    val configPresent: Boolean = false,
    val config: HmaOssConfigModel = HmaOssConfigModel(),
    val presets: HmaOssPresetCache = HmaOssPresetCache(),
    val backups: List<HmaOssBackupEntry> = emptyList(),
    val lastError: String? = null
) {
    val isServiceActive: Boolean
        get() = workMode != null && workMode > 0
}
