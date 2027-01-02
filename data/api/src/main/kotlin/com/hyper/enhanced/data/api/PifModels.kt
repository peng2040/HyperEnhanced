package com.hyper.enhanced.data.api

/**
 * PIF 配置文件格式枚举。
 */
enum class PifFormat(val extension: String, val displayLabel: String) {
    PROP("prop", "pif.prop"),
    JSON("json", "pif.json")
}

/**
 * PIF 指纹与 `spoof*` 开关模型（纯 JVM，零 Android/Root 依赖）。
 *
 * 对齐真机 `/data/adb/pif.prop` 与主流 PlayIntegrityFix `custom.pif.json` / `custom.pif.prop`。
 * [extraFields] 用于无损保留未知字段（如 `BRAND`、`PRODUCT`、`DEVICE`、`ID`、`TAGS`、`TYPE` 等）。
 */
data class PifConfigModel(
    val fingerprint: String = "",
    val manufacturer: String = "Google",
    val model: String = "",
    val securityPatch: String = "",
    val deviceInitialSdkInt: String = "",
    val spoofBuild: Boolean = true,
    val spoofProps: Boolean = true,
    val spoofProvider: Boolean = false,
    val spoofSignature: Boolean = false,
    val spoofVendingBuild: Boolean = true,
    val spoofVendingSdk: Boolean = true,
    val debug: Boolean = false,
    val extraFields: Map<String, String> = emptyMap()
)

/**
 * PIF 历史备份条目。
 */
data class PifBackupEntry(
    val fileName: String,
    val sizeBytes: Long,
    val modifiedEpochSec: Long
)

/**
 * 从 Google Developer 官方公开 Pixel Beta / Canary OTA 页面解析出的候选指纹条目。
 */
data class PixelBetaCandidate(
    val model: String,
    val device: String,
    val product: String,
    val buildId: String,
    val fingerprint: String,
    val securityPatch: String,
    val channelLabel: String
)

/**
 * 面向 UI 的 PIF 运行与配置状态快照。
 */
data class PifStateView(
    val loading: Boolean = false,
    val isBusy: Boolean = false,
    val fetchingOnline: Boolean = false,
    val probed: Boolean = false,
    val targetPath: String = PifConfigCodec.DEFAULT_PIF_PROP_PATH,
    val format: PifFormat = PifFormat.PROP,
    val filePresent: Boolean = false,
    val config: PifConfigModel = PifConfigModel(),
    val backups: List<PifBackupEntry> = emptyList(),
    val fetchedCandidates: List<PixelBetaCandidate> = emptyList(),
    val lastError: String? = null
)
