package com.hyper.enhanced.debug

import com.hyper.enhanced.AppCompositionRoot
import com.hyper.enhanced.HyperEnhancedApp
import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.api.HostConfigJsonCodec
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.logging.HostVerboseLogPolicy
import com.hyper.enhanced.logging.HyperLog
import com.hyper.enhanced.logging.LogRedactor
import com.hyper.enhanced.logging.RingLogBuffer
import com.hyper.enhanced.platform.diagnostics.DiagnosticsBundleFormat
import com.hyper.enhanced.root.RootGateway
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * [DebugCommandBackend] implementation delegating strictly to [AppCompositionRoot].
 * Supports both synchronous CLI queries and policy-guarded control actions.
 */
internal class AppDebugCommandBackend(
    private val root: AppCompositionRoot = AppCompositionRoot
) : DebugCommandBackend {

    override val buildChannel: String get() = root.buildInfo.buildChannel
    override val ringLogBuffer: RingLogBuffer get() = root.ringLogBuffer

    override fun healthJson(target: String?): String = runBlocking {
        val lsposedActive = HyperEnhancedApp.lsposedActive.value
        val lsposedScopes = HyperEnhancedApp.refreshLsposedScopes() ?: HyperEnhancedApp.lsposedScopes.value
        val (_, diag) = root.probeEnvironmentAndDiagnostics(
            lsposedActive = lsposedActive,
            lsposedScopes = lsposedScopes
        )
        val filter = target?.trim()?.takeIf { it.isNotEmpty() }
        val rows = if (filter == null) {
            diag.hostRows
        } else {
            diag.hostRows.filter {
                it.packageName.equals(filter, ignoreCase = true) ||
                    it.displayName.contains(filter, ignoreCase = true)
            }
        }
        val zygisk = root.readZygiskStatus()
        buildJsonObject {
            put("capturedAtMs", diag.capturedAtMs)
            put("rootGranted", diag.rootGranted)
            put("lsposedActive", diag.lsposedActive)
            put("rustRuntimeActive", diag.rustRuntimeActive)
            put("rustRuntimeVersion", diag.rustRuntimeVersion)
            put("missingScopes", DebugCommandDispatcher.jsonStringList(diag.missingScopes))
            put(
                "zygisk",
                buildJsonObject {
                    put("state", zygisk.state.name)
                    put("moduleVersion", zygisk.moduleVersion)
                    put("apiVersion", zygisk.apiVersion)
                    put("active", zygisk.active)
                    put("error", zygisk.error?.let(::JsonPrimitive) ?: kotlinx.serialization.json.JsonNull)
                }
            )
            put(
                "hosts",
                buildJsonArray {
                    for (row in rows) {
                        add(
                            buildJsonObject {
                                put("packageName", row.packageName)
                                put("displayName", row.displayName)
                                put("state", row.state.name)
                                put("inScope", row.inScope)
                                put("versionLabel", row.versionLabel)
                                put("initCostMs", row.initCostMs?.let(::JsonPrimitive) ?: kotlinx.serialization.json.JsonNull)
                                put("slowCalls", row.slowCalls?.let(::JsonPrimitive) ?: kotlinx.serialization.json.JsonNull)
                                put("circuitBroken", row.circuitBroken)
                                put("errors", DebugCommandDispatcher.jsonStringList(row.errors))
                                put(
                                    "units",
                                    buildJsonArray {
                                        for (unit in row.units) {
                                            add(
                                                buildJsonObject {
                                                    put("unitId", unit.unitId)
                                                    put("healthKey", unit.healthKey)
                                                    put("state", unit.state.name)
                                                    put("ts", unit.timestampMs)
                                                    put("initCostMs", unit.initCostMs?.let(::JsonPrimitive) ?: kotlinx.serialization.json.JsonNull)
                                                    put("slowCalls", unit.slowCalls?.let(::JsonPrimitive) ?: kotlinx.serialization.json.JsonNull)
                                                    put("circuitBroken", unit.circuitBroken?.let(::JsonPrimitive) ?: kotlinx.serialization.json.JsonNull)
                                                    put("error", unit.error?.let(::JsonPrimitive) ?: kotlinx.serialization.json.JsonNull)
                                                }
                                            )
                                        }
                                    }
                                )
                            }
                        )
                    }
                }
            )
        }.toString()
    }

    override fun configDumpJson(): String = root.exportRedactedConfigSnapshot()

    override fun syncConfig(target: String?): Result<String> = runBlocking {
        val prefs = root.prefsDataSource.load()
        val ok = root.hostConfigOrchestrator.syncHookConfigToHosts(prefs)
        if (ok) {
            Result.success(
                buildJsonObject {
                    put("ok", true)
                    put("target", target?.ifBlank { "all" } ?: "all")
                }.toString()
            )
        } else {
            Result.failure(IllegalStateException("同步宿主配置失败（请检查 Root 授权）"))
        }
    }

    override fun auditJson(deniedOnly: Boolean, limit: Int): String {
        val safeLimit = limit.coerceIn(1, 100)
        val records = RootGateway.recentAuditLogs()
            .let { list -> if (deniedOnly) list.filter { !it.allowed } else list }
            .takeLast(safeLimit)
        return buildJsonObject {
            put("count", records.size)
            put("deniedOnly", deniedOnly)
            put(
                "entries",
                buildJsonArray {
                    for (item in records) {
                        add(
                            buildJsonObject {
                                put("timestampMs", item.timestampMs)
                                put("callerId", item.callerId)
                                put("actionName", item.actionName)
                                put("level", item.level.name)
                                put("allowed", item.allowed)
                                put("success", item.success)
                                put("exitCode", item.exitCode)
                                put("durationMs", item.durationMs)
                                put(
                                    "rejectReason",
                                    item.rejectReason?.let { JsonPrimitive(LogRedactor.redact(it)) }
                                        ?: kotlinx.serialization.json.JsonNull
                                )
                            }
                        )
                    }
                }
            )
        }.toString()
    }

    override fun readHostLogcat(
        tags: Set<String>,
        maxLines: Int,
        minLevel: String
    ): Result<List<String>> = runBlocking {
        root.readScopedHostLogcat(tags = tags, maxLines = maxLines, minLevel = minLevel)
    }

    override fun setLogPolicy(levelIndex: Int?, hostVerboseDurationKey: String?): Result<String> {
        val oldPrefs = root.prefsDataSource.load()
        var updated = oldPrefs
        if (levelIndex != null) {
            val safe = levelIndex.coerceIn(0, 3)
            HyperLog.setLogLevelIndex(safe)
            updated = updated.copy(
                mainLogLevel = safe,
                superLyricLogLevel = safe
            )
        }
        val verboseNote = when (hostVerboseDurationKey?.lowercase()) {
            null -> "unchanged"
            "off", "false", "0" -> {
                updated = updated.copy(
                    hostVerboseLogEnabled = false,
                    hostVerboseLogExpiresAtMs = 0L
                )
                "disabled"
            }
            else -> {
                val duration = HostVerboseLogPolicy.DurationOption.fromKey(hostVerboseDurationKey)
                    ?: return Result.failure(IllegalArgumentException("非法宿主详细日志时长：$hostVerboseDurationKey"))
                val expiresAt = HostVerboseLogPolicy.computeExpiresAtMs(enabled = true, duration = duration)
                updated = updated.copy(
                    hostVerboseLogEnabled = true,
                    hostVerboseLogExpiresAtMs = expiresAt
                )
                "${duration.key}:$expiresAt"
            }
        }
        if (updated != oldPrefs) {
            root.prefsDataSource.save(updated, oldPrefs)
            root.hostConfigOrchestrator.scheduleHostConfigSync()
        }
        return Result.success(
            buildJsonObject {
                put("ok", true)
                put("logLevelIndex", HyperLog.currentLogLevelIndex())
                put("logLevel", HyperLog.minLevel.name)
                put("hostVerbose", verboseNote)
                put("hostVerboseLogEnabled", updated.hostVerboseLogEnabled)
                put("hostVerboseLogExpiresAtMs", updated.hostVerboseLogExpiresAtMs)
            }.toString()
        )
    }

    override fun listSwitchesJson(): String {
        val prefs = root.prefsDataSource.load()
        val entries = buildSwitchAccessors()
        return buildJsonObject {
            put("count", entries.size)
            put(
                "switches",
                buildJsonObject {
                    entries.toSortedMap().forEach { (k, accessor) ->
                        put(k, accessor.getter(prefs))
                    }
                }
            )
        }.toString()
    }

    override fun getSwitch(key: String): Result<Boolean> {
        val accessor = buildSwitchAccessors()[key]
            ?: return Result.failure(IllegalArgumentException("未知开关：$key"))
        return Result.success(accessor.getter(root.prefsDataSource.load()))
    }

    override fun setSwitch(key: String, value: Boolean): Result<String> = runBlocking {
        val accessor = buildSwitchAccessors()[key]
            ?: return@runBlocking Result.failure(IllegalArgumentException("未知开关：$key"))
        val oldPrefs = root.prefsDataSource.load()
        val updated = accessor.setter(oldPrefs, value)
        root.prefsDataSource.save(updated, oldPrefs)
        val synced = if (HostConfigJsonCodec.hasHookConfigChanged(oldPrefs, updated)) {
            root.hostConfigOrchestrator.syncHookConfigToHosts(updated)
        } else {
            true
        }
        Result.success(
            buildJsonObject {
                put("ok", true)
                put("key", key)
                put("value", value)
                put("synced", synced)
            }.toString()
        )
    }

    override fun listHostsJson(): String = buildJsonObject {
        put(
            "hosts",
            buildJsonArray {
                for (entry in HostCatalogRegistry.ALL_HOSTS) {
                    add(
                        buildJsonObject {
                            put("packageName", entry.packageName)
                            put("displayName", entry.displayName)
                            put("forceStoppable", HostCatalogRegistry.isForceStoppable(entry.packageName))
                            put("deConfigSupported", entry.deConfigSupported)
                            put("isSystemServer", entry.isSystemServer)
                            put("isSystemUi", entry.isSystemUi)
                        }
                    )
                }
            }
        )
    }.toString()

    override fun isForceStoppableHost(target: String): Boolean =
        HostCatalogRegistry.isForceStoppable(target)

    override fun restartHost(target: String): Result<String> = runBlocking {
        if (target.equals("regular", ignoreCase = true)) {
            val count = root.hostConfigOrchestrator.restartRegularScopes()
            return@runBlocking if (count >= 0) {
                Result.success(
                    buildJsonObject {
                        put("ok", true)
                        put("target", "regular")
                        put("stoppedCount", count)
                    }.toString()
                )
            } else {
                Result.failure(IllegalStateException("重启常规作用域失败（未获取 Root 权限）"))
            }
        }
        if (!HostCatalogRegistry.isForceStoppable(target)) {
            return@runBlocking Result.failure(IllegalStateException("-403 拒绝强停受保护宿主：$target"))
        }
        val ok = root.hostConfigOrchestrator.restartHostPackage(target)
        if (ok) {
            Result.success(
                buildJsonObject {
                    put("ok", true)
                    put("target", target)
                }.toString()
            )
        } else {
            Result.failure(IllegalStateException("重启宿主失败：$target"))
        }
    }

    override fun dexkitStatusJson(target: String?): String = buildJsonObject {
        put("status", "pending_hook_resilience_wiring")
        put("target", target ?: "all")
    }.toString()

    override fun clearDexkit(target: String): Result<String> {
        val oldPrefs = root.prefsDataSource.load()
        val updated = oldPrefs.copy(superLyricDexKitCacheVersion = oldPrefs.superLyricDexKitCacheVersion + 1)
        root.prefsDataSource.save(updated, oldPrefs)
        root.hostConfigOrchestrator.scheduleHostConfigSync()
        return Result.success(
            buildJsonObject {
                put("ok", true)
                put("target", target)
                put("superLyricDexKitCacheVersion", updated.superLyricDexKitCacheVersion)
            }.toString()
        )
    }

    override fun circuitListJson(): String = buildJsonObject {
        put("units", buildJsonArray {})
        put("status", "pending_hook_resilience_wiring")
    }.toString()

    override fun resetCircuit(unitId: String): Result<String> = Result.success(
        buildJsonObject {
            put("ok", true)
            put("unitId", unitId)
            put("status", "pending_hook_resilience_wiring")
            put("hint", "请重启对应宿主应用生效")
        }.toString()
    )

    override fun zygiskStatusJson(): String {
        val z = root.readZygiskStatus()
        return buildJsonObject {
            put("state", z.state.name)
            put("moduleVersion", z.moduleVersion)
            put("apiVersion", z.apiVersion)
            put("active", z.active)
            put("loadedTargets", DebugCommandDispatcher.jsonStringList(z.loadedTargets))
            put("ts", z.timestampMs)
            put("error", z.error?.let(::JsonPrimitive) ?: kotlinx.serialization.json.JsonNull)
        }.toString()
    }

    override fun exportDiagnosticsBundle(format: String): Result<String> = runBlocking {
        val bundleFormat = if (format.equals("md", ignoreCase = true) || format.equals("markdown", ignoreCase = true)) {
            DiagnosticsBundleFormat.MARKDOWN
        } else {
            DiagnosticsBundleFormat.JSON
        }
        val active = HyperEnhancedApp.lsposedActive.value
        val scopes = HyperEnhancedApp.refreshLsposedScopes() ?: HyperEnhancedApp.lsposedScopes.value
        Result.success(
            root.buildDiagnosticsBundle(
                format = bundleFormat,
                lsposedActive = active,
                lsposedScopes = scopes
            )
        )
    }

    override fun xiaoAiTraceJson(): String = runBlocking {
        val traces = root.readXiaoAiRouteTraces(limit = 20)
        buildJsonObject {
            put("count", traces.size)
            put(
                "entries",
                buildJsonArray {
                    for (entry in traces) {
                        add(
                            buildJsonObject {
                                put("timestampMs", entry.timestampMs)
                                put("channel", LogRedactor.redact(entry.channel))
                                put("trackSummary", LogRedactor.redact(entry.trackSummary))
                                put("targetPackage", entry.targetPackage)
                                put("reason", LogRedactor.redact(entry.reason))
                            }
                        )
                    }
                }
            )
        }.toString()
    }

    override fun reminderDryRunJson(dateIso: String?): Result<String> = runBlocking {
        root.dryRunSmartAlarmsForDate(dateIso).map { dryRun ->
            buildJsonObject {
                put("ok", true)
                put("targetDateIso", dryRun.targetDateIso)
                put("morningSummary", dryRun.morningSummary)
                put("noonSummary", dryRun.noonSummary)
                put("countdownSummary", dryRun.countdownSummary)
                put("warnings", DebugCommandDispatcher.jsonStringList(dryRun.warnings))
            }.toString()
        }
    }

    private data class SwitchAccessor(
        val getter: (ModulePreferences) -> Boolean,
        val setter: (ModulePreferences, Boolean) -> ModulePreferences
    )

    private fun buildSwitchAccessors(): Map<String, SwitchAccessor> = mapOf(
        "globalEnabled" to SwitchAccessor({ it.globalEnabled }, { p, v -> p.copy(globalEnabled = v) }),
        "systemMasterEnabled" to SwitchAccessor({ it.systemMasterEnabled }, { p, v -> p.copy(systemMasterEnabled = v) }),
        "systemUiMasterEnabled" to SwitchAccessor({ it.systemUiIcons.systemUiMasterEnabled }, { p, v -> p.withSystemUiIcons(p.systemUiIcons.copy(systemUiMasterEnabled = v)) }),
        "systemMediaVolumeStepsEnabled" to SwitchAccessor({ it.systemMediaVolumeStepsEnabled }, { p, v -> p.copy(systemMediaVolumeStepsEnabled = v) }),
        "systemMediaVolumeSyncControlCenter" to SwitchAccessor({ it.systemMediaVolumeSyncControlCenter }, { p, v -> p.copy(systemMediaVolumeSyncControlCenter = v) }),
        "calendarMasterEnabled" to SwitchAccessor({ it.calendarMasterEnabled }, { p, v -> p.copy(calendarMasterEnabled = v) }),
        "calendarInjectIcsImport" to SwitchAccessor({ it.calendarInjectIcsImport }, { p, v -> p.copy(calendarInjectIcsImport = v) }),
        "calendarInjectPresets" to SwitchAccessor({ it.calendarInjectPresets }, { p, v -> p.copy(calendarInjectPresets = v) }),
        "calendarInjectExport" to SwitchAccessor({ it.calendarInjectExport }, { p, v -> p.copy(calendarInjectExport = v) }),
        "xiaoAiMasterEnabled" to SwitchAccessor({ it.xiaoAiMasterEnabled }, { p, v -> p.copy(xiaoAiMasterEnabled = v) }),
        "xiaoAiReviveAcademicImport" to SwitchAccessor({ it.xiaoAiReviveAcademicImport }, { p, v -> p.copy(xiaoAiReviveAcademicImport = v) }),
        "xiaoAiTakeoverCourseReminder" to SwitchAccessor({ it.xiaoAiTakeoverCourseReminder }, { p, v -> p.copy(xiaoAiTakeoverCourseReminder = v) }),
        "xiaoAiHideMusicAds" to SwitchAccessor({ it.xiaoAiHideMusicAds }, { p, v -> p.copy(xiaoAiHideMusicAds = v) }),
        "xiaoAiCustomMusicSources" to SwitchAccessor({ it.xiaoAiCustomMusicSources }, { p, v -> p.copy(xiaoAiCustomMusicSources = v) }),
        "deskClockMasterEnabled" to SwitchAccessor({ it.deskClockMasterEnabled }, { p, v -> p.copy(deskClockMasterEnabled = v) }),
        "deskClockInjectAlarmControl" to SwitchAccessor({ it.deskClockInjectAlarmControl }, { p, v -> p.copy(deskClockInjectAlarmControl = v) }),
        "deskClockShowManagedAlarmHint" to SwitchAccessor({ it.deskClockShowManagedAlarmHint }, { p, v -> p.copy(deskClockShowManagedAlarmHint = v) }),
        "settingsMasterEnabled" to SwitchAccessor({ it.settingsMasterEnabled }, { p, v -> p.copy(settingsMasterEnabled = v) }),
        "settingsShowGoogleEntry" to SwitchAccessor({ it.settingsShowGoogleEntry }, { p, v -> p.copy(settingsShowGoogleEntry = v) }),
        "miuiHomeMasterEnabled" to SwitchAccessor({ it.miuiHomeMasterEnabled }, { p, v -> p.copy(miuiHomeMasterEnabled = v) }),
        "miuiHomeFixPredictiveBack" to SwitchAccessor({ it.miuiHomeFixPredictiveBack }, { p, v -> p.copy(miuiHomeFixPredictiveBack = v) }),
        "securityCenterMasterEnabled" to SwitchAccessor({ it.securityCenterMasterEnabled }, { p, v -> p.copy(securityCenterMasterEnabled = v) }),
        "securityCenterRestoreNetworkAssistant" to SwitchAccessor({ it.securityCenterRestoreNetworkAssistant }, { p, v -> p.copy(securityCenterRestoreNetworkAssistant = v) }),
        "scannerMasterEnabled" to SwitchAccessor({ it.scannerMasterEnabled }, { p, v -> p.copy(scannerMasterEnabled = v) }),
        "contactsMasterEnabled" to SwitchAccessor({ it.contactsMasterEnabled }, { p, v -> p.copy(contactsMasterEnabled = v) }),
        "contactsBlockBusinessHallAds" to SwitchAccessor({ it.contactsBlockBusinessHallAds }, { p, v -> p.copy(contactsBlockBusinessHallAds = v) }),
        "contactsDisableOfflineConfig" to SwitchAccessor({ it.contactsDisableOfflineConfig }, { p, v -> p.copy(contactsDisableOfflineConfig = v) }),
        "fanqieMasterEnabled" to SwitchAccessor({ it.fanqieMasterEnabled }, { p, v -> p.copy(fanqieMasterEnabled = v) }),
        "fanqieBlockAds" to SwitchAccessor({ it.fanqieBlockAds }, { p, v -> p.copy(fanqieBlockAds = v) }),
        "fanqiePurifyUi" to SwitchAccessor({ it.fanqiePurifyUi }, { p, v -> p.copy(fanqiePurifyUi = v) }),
        "fanqieUnlockLocalVip" to SwitchAccessor({ it.fanqieUnlockLocalVip }, { p, v -> p.copy(fanqieUnlockLocalVip = v) }),
        "fanqieAntiDetect" to SwitchAccessor({ it.fanqieAntiDetect }, { p, v -> p.copy(fanqieAntiDetect = v) }),
        "coolapkMasterEnabled" to SwitchAccessor({ it.coolapk.coolapkMasterEnabled }, { p, v -> p.withCoolApk(p.coolapk.copy(coolapkMasterEnabled = v)) }),
        "coolapkRemoveSplashAds" to SwitchAccessor({ it.coolapk.coolapkRemoveSplashAds }, { p, v -> p.withCoolApk(p.coolapk.copy(coolapkRemoveSplashAds = v)) }),
        "coolapkRemoveFeedSponsor" to SwitchAccessor({ it.coolapk.coolapkRemoveFeedSponsor }, { p, v -> p.withCoolApk(p.coolapk.copy(coolapkRemoveFeedSponsor = v)) }),
        "coolapkRemoveReplySponsor" to SwitchAccessor({ it.coolapk.coolapkRemoveReplySponsor }, { p, v -> p.withCoolApk(p.coolapk.copy(coolapkRemoveReplySponsor = v)) }),
        "coolapkRemoveDetailSponsor" to SwitchAccessor({ it.coolapk.coolapkRemoveDetailSponsor }, { p, v -> p.withCoolApk(p.coolapk.copy(coolapkRemoveDetailSponsor = v)) }),
        "coolapkRemoveRelatedData" to SwitchAccessor({ it.coolapk.coolapkRemoveRelatedData }, { p, v -> p.withCoolApk(p.coolapk.copy(coolapkRemoveRelatedData = v)) }),
        "coolapkRemoveSameTopicFeed" to SwitchAccessor({ it.coolapk.coolapkRemoveSameTopicFeed }, { p, v -> p.withCoolApk(p.coolapk.copy(coolapkRemoveSameTopicFeed = v)) }),
        "coolapkRemoveTopicDeviceRecommend" to SwitchAccessor({ it.coolapk.coolapkRemoveTopicDeviceRecommend }, { p, v -> p.withCoolApk(p.coolapk.copy(coolapkRemoveTopicDeviceRecommend = v)) }),
        "coolapkRemoveAutoComment" to SwitchAccessor({ it.coolapk.coolapkRemoveAutoComment }, { p, v -> p.withCoolApk(p.coolapk.copy(coolapkRemoveAutoComment = v)) }),
        "coolapkRemoveSearchHotWords" to SwitchAccessor({ it.coolapk.coolapkRemoveSearchHotWords }, { p, v -> p.withCoolApk(p.coolapk.copy(coolapkRemoveSearchHotWords = v)) }),
        "coolapkRemoveSearchHotRankings" to SwitchAccessor({ it.coolapk.coolapkRemoveSearchHotRankings }, { p, v -> p.withCoolApk(p.coolapk.copy(coolapkRemoveSearchHotRankings = v)) }),
        "coolapkBlockSelfUpdate" to SwitchAccessor({ it.coolapk.coolapkBlockSelfUpdate }, { p, v -> p.withCoolApk(p.coolapk.copy(coolapkBlockSelfUpdate = v)) }),
        "bilibiliMasterEnabled" to SwitchAccessor({ it.bilibili.bilibiliMasterEnabled }, { p, v -> p.withBilibili(p.bilibili.copy(bilibiliMasterEnabled = v)) }),
        "bilibiliRemoveSplashAds" to SwitchAccessor({ it.bilibili.bilibiliRemoveSplashAds }, { p, v -> p.withBilibili(p.bilibili.copy(bilibiliRemoveSplashAds = v)) }),
        "bilibiliRemoveFeedAds" to SwitchAccessor({ it.bilibili.bilibiliRemoveFeedAds }, { p, v -> p.withBilibili(p.bilibili.copy(bilibiliRemoveFeedAds = v)) }),
        "bilibiliRemoveDynamicSearchAds" to SwitchAccessor({ it.bilibili.bilibiliRemoveDynamicSearchAds }, { p, v -> p.withBilibili(p.bilibili.copy(bilibiliRemoveDynamicSearchAds = v)) }),
        "bilibiliRemovePlayerDetailAds" to SwitchAccessor({ it.bilibili.bilibiliRemovePlayerDetailAds }, { p, v -> p.withBilibili(p.bilibili.copy(bilibiliRemovePlayerDetailAds = v)) }),
        "superLyricSystemServiceEnabled" to SwitchAccessor({ it.superLyricSystemServiceEnabled }, { p, v -> p.copy(superLyricSystemServiceEnabled = v) }),
        "passkeySystemServer" to SwitchAccessor({ it.passkeySystemServer }, { p, v -> p.copy(passkeySystemServer = v) }),
        "passkeySettings" to SwitchAccessor({ it.passkeySettings }, { p, v -> p.copy(passkeySettings = v) }),
        "passkeySecurityCenter" to SwitchAccessor({ it.passkeySecurityCenter }, { p, v -> p.copy(passkeySecurityCenter = v) }),
        "passkeyScanner" to SwitchAccessor({ it.passkeyScanner }, { p, v -> p.copy(passkeyScanner = v) })
    )
}
