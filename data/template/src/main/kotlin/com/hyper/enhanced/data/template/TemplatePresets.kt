package com.hyper.enhanced.data.template

import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.data.api.CURRENT_LEGAL_AGREEMENT_VERSION
import com.hyper.enhanced.data.api.ActiveCountdownModel
import com.hyper.enhanced.data.api.AlarmDryRunResultView
import com.hyper.enhanced.data.api.AlarmSlotModel
import com.hyper.enhanced.data.api.AuditEntryView
import com.hyper.enhanced.data.api.CalendarAccountItem
import com.hyper.enhanced.data.api.CalendarCollectionItem
import com.hyper.enhanced.data.api.CalendarPalette
import com.hyper.enhanced.data.api.CountdownPreviewModel
import com.hyper.enhanced.data.api.FilterableAppItem
import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.api.HostConfigSyncItemView
import com.hyper.enhanced.data.api.HostEnvironmentSnapshot
import com.hyper.enhanced.data.api.IntentResolverPrefs
import com.hyper.enhanced.data.api.LogEntryView
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.MusicAppCandidate
import com.hyper.enhanced.data.api.RegisteredSchemeItem
import com.hyper.enhanced.data.api.RegisteredSchemeTarget
import com.hyper.enhanced.data.api.SmartAlarmConfigModel
import com.hyper.enhanced.data.api.SmartAlarmPlanItem
import com.hyper.enhanced.data.api.SmartAlarmSyncSummary
import com.hyper.enhanced.data.api.SuperLyricApiAppItem
import com.hyper.enhanced.data.api.SuperLyricProbeSnapshot
import com.hyper.enhanced.data.api.TemplateDebugScenario
import com.hyper.enhanced.data.api.UnitHealthDetailView
import com.hyper.enhanced.data.api.XiaoAiRouteTraceEntry
import com.hyper.enhanced.data.api.ZygiskStatusModel
import com.hyper.enhanced.data.api.ZygiskStatusView
import com.hyper.enhanced.ics.CourseScheduleModel
import com.hyper.enhanced.ics.EventOccurrence
import com.hyper.enhanced.ics.IcsEvent
import com.hyper.enhanced.ics.ParsedCourse
import com.hyper.enhanced.ics.SectionSlot

internal data class TemplatePresetBundle(
    val scenario: TemplateDebugScenario,
    val preferences: ModulePreferences,
    val environment: HostEnvironmentSnapshot,
    val superLyricProbe: SuperLyricProbeSnapshot,
    val musicCandidates: List<MusicAppCandidate>,
    val schedule: CourseScheduleModel?,
    val alarmSummary: SmartAlarmSyncSummary?,
    val collections: List<CalendarCollectionItem>,
    val calendarAccounts: List<CalendarAccountItem>,
    val auditEntries: List<AuditEntryView>,
    val logEntries: List<LogEntryView>,
    val unitDetailsByPackage: Map<String, List<UnitHealthDetailView>> = emptyMap(),
    val conflictModules: Map<String, String> = emptyMap(),
    val hostLogcatLines: List<LogEntryView> = emptyList(),
    val syncResults: List<HostConfigSyncItemView> = emptyList(),
    val xiaoAiRouteTraces: List<XiaoAiRouteTraceEntry> = emptyList(),
    val alarmDryRunPreview: AlarmDryRunResultView? = null
)

internal object TemplatePresets {

    private val CORE_SCOPES: Set<String> = setOf(
        "android",
        HostCatalogRegistry.PKG_SYSTEMUI,
        HostCatalogRegistry.PKG_MIUI_HOME,
        HostCatalogRegistry.PKG_CALENDAR,
        HostCatalogRegistry.PKG_XIAOAI,
        HostCatalogRegistry.PKG_DESKCLOCK,
        HostCatalogRegistry.PKG_SETTINGS,
        HostCatalogRegistry.PKG_SECURITY_CENTER,
        HostCatalogRegistry.PKG_XIAOMI_SCANNER,
        HostCatalogRegistry.PKG_CONTACTS,
        HostCatalogRegistry.PKG_INTENT_RESOLVER,
        HostCatalogRegistry.PKG_FANQIE,
        HostCatalogRegistry.PKG_COOLAPK,
        HostCatalogRegistry.PKG_BILIBILI
    )

    private val DEFAULT_MUSIC_VERSIONS: Map<String, String> = mapOf(
        "com.netease.cloudmusic" to "9.2.15 (9002015)",
        "com.tencent.qqmusic" to "19.9.0 (190900)",
        "com.apple.android.music" to "4.9.3 (1493)",
        "com.salt.music" to "10.6.4 (1064)",
        "com.spotify.music" to "9.0.12 (9012)"
    )

    private val FULL_MUSIC_VERSIONS: Map<String, String> = mapOf(
        "com.apple.android.music" to "4.9.3 (1493)",
        "cn.wenyu.bodian" to "4.4.8 (448)",
        "com.kugou.android" to "20.1.2 (200102)",
        "com.kugou.android.lite" to "12.5.0 (120500)",
        "cn.kuwo.player" to "11.2.0 (110200)",
        "cn.kuwo.kwmusiccar" to "6.8.1 (681)",
        "cmccwm.mobilemusic" to "8.9.4 (894)",
        "com.miui.player" to "4.24.0 (42400)",
        "com.netease.cloudmusic" to "9.2.15 (9002015)",
        "com.maxmpz.audioplayer" to "build-988 (988)",
        "com.tencent.qqmusic" to "19.9.0 (190900)",
        "com.salt.music" to "10.6.4 (1064)",
        "com.luna.music" to "13.3.0 (130300)",
        "com.spotify.music" to "9.0.12 (9012)"
    )

    private val DEFAULT_API_APPS: List<SuperLyricApiAppItem> = listOf(
        SuperLyricApiAppItem("com.salt.music", "椒盐音乐", 4),
        SuperLyricApiAppItem("org.oxycblt.auxio", "Auxio", 4),
        SuperLyricApiAppItem("com.example.lyrichud", "状态栏歌词 HUD", 3)
    )

    private val DEFAULT_MUSIC_CANDIDATES: List<MusicAppCandidate> = listOf(
        MusicAppCandidate("com.apple.android.music", "Apple Music", 1493, "4.9.3", autoDetected = true, isSystemApp = false),
        MusicAppCandidate("com.salt.music", "椒盐音乐", 1064, "10.6.4", autoDetected = true, isSystemApp = false),
        MusicAppCandidate("com.spotify.music", "Spotify", 9012, "9.0.12", autoDetected = true, isSystemApp = false),
        MusicAppCandidate("com.luna.music", "汽水音乐", 130300, "13.3.0", autoDetected = true, isSystemApp = false),
        MusicAppCandidate("org.videolan.vlc", "VLC", 3060300, "3.6.3", autoDetected = false, isSystemApp = false),
        MusicAppCandidate("com.mxtech.videoplayer.ad", "MX Player", 2001001, "1.86.0", autoDetected = false, isSystemApp = false)
    )

    fun build(scenario: TemplateDebugScenario, nowMs: Long): TemplatePresetBundle = when (scenario) {
        TemplateDebugScenario.ALL_ACTIVE -> allActive(nowMs)
        TemplateDebugScenario.PARTIAL_FAILURE -> partialFailure(nowMs)
        TemplateDebugScenario.GLOBAL_DISABLED -> globalDisabled(nowMs)
        TemplateDebugScenario.MUSIC_FULL_LOAD -> musicFullLoad(nowMs)
        TemplateDebugScenario.SCHEDULE_AND_ALARMS -> scheduleAndAlarms(nowMs)
    }

    private fun baseEnv(
        scopes: Set<String>,
        musicVersions: Map<String, String>,
        health: Map<String, Boolean>,
        partial: Map<String, Boolean> = emptyMap(),
        errors: Map<String, String> = emptyMap(),
        rustActive: Boolean = true,
        rustVersion: String = "1.4.2-hyos",
        spawnerPresent: Boolean = true,
        zygiskStatus: ZygiskStatusView = ZygiskStatusView(
            state = ZygiskStatusModel.ACTIVE,
            moduleVersion = "1.1.0-RC1",
            apiVersion = 4,
            expectedApiVersion = 4,
            active = true,
            loadedTargets = listOf("health_beacon")
        )
    ): HostEnvironmentSnapshot = HostEnvironmentSnapshot(
        androidVersion = "16",
        sdkInt = 36,
        hyperOsVersion = "OS3.0.12.0.WOCCNXM",
        kernelSuRootGranted = true,
        lsposedActive = true,
        xiaoAiInstalled = true,
        calendarInstalled = true,
        deskClockInstalled = true,
        xiaoAiVersion = "7.12.4 (71204)",
        calendarVersion = "16.1.3 (160103)",
        deskClockVersion = "16.3.1 (160301)",
        settingsVersion = "16 (36)",
        miuiHomeVersion = "RELEASE-6.01.02.1842",
        securityCenterVersion = "11.2.4-261120",
        scannerVersion = "14.8.2 (140802)",
        contactsVersion = "16.0.8 (160008)",
        intentResolverVersion = "17 (37)",
        fanqieInstalled = true,
        fanqieVersion = "6.5.9.32 (74532)",
        coolapkInstalled = true,
        coolapkVersion = "16.7.5 (2612081)",
        bilibiliInstalled = true,
        bilibiliVersion = "8.32.0 (8320000)",
        installedSuperLyricMusicVersions = musicVersions,
        lsposedScopes = scopes,
        scopeHookHealth = health,
        scopeHookPartial = partial,
        scopeHookErrors = errors,
        hyperOsRustRuntimeActive = rustActive,
        hyperOsRustRuntimeVersion = rustVersion,
        hyosSpawnerPresent = spawnerPresent,
        zygiskStatus = zygiskStatus
    )

    private fun allHealthyMap(musicVersions: Map<String, String>): Map<String, Boolean> = buildMap {
        put(HostCatalogRegistry.PKG_SYSTEM, true)
        put(HostCatalogRegistry.KEY_SYSTEM_MEDIA_VOLUME_HEALTH, true)
        put(HostCatalogRegistry.KEY_SYSTEMUI_MEDIA_VOLUME_HEALTH, true)
        put(HostCatalogRegistry.KEY_SYSTEMUI_ICONS_HEALTH, true)
        put(HostCatalogRegistry.KEY_SUPERLYRIC_SYSTEM_HEALTH, true)
        put(HostCatalogRegistry.PKG_MIUI_HOME, true)
        put(HostCatalogRegistry.PKG_CALENDAR, true)
        put(HostCatalogRegistry.PKG_XIAOAI, true)
        put(HostCatalogRegistry.PKG_DESKCLOCK, true)
        put(HostCatalogRegistry.PKG_SETTINGS, true)
        put(HostCatalogRegistry.KEY_SETTINGS_HEALTH, true)
        put(HostCatalogRegistry.PKG_SECURITY_CENTER, true)
        put(HostCatalogRegistry.KEY_SECURITY_CENTER_TRAFFIC_HEALTH, true)
        put(HostCatalogRegistry.PKG_XIAOMI_SCANNER, true)
        put(HostCatalogRegistry.PKG_CONTACTS, true)
        put(HostCatalogRegistry.KEY_CONTACTS_OFFLINE_HEALTH, true)
        put(HostCatalogRegistry.PKG_INTENT_RESOLVER, true)
        put(HostCatalogRegistry.KEY_INTENT_RESOLVER_SYSTEM_HEALTH, true)
        put(HostCatalogRegistry.KEY_INTENT_RESOLVER_UI_HEALTH, true)
        put(HostCatalogRegistry.PKG_FANQIE, true)
        put(HostCatalogRegistry.PKG_COOLAPK, true)
        put(HostCatalogRegistry.PKG_BILIBILI, true)
        for (pkg in musicVersions.keys) {
            put(pkg, true)
        }
    }

    private fun allActive(nowMs: Long): TemplatePresetBundle {
        val scopes = CORE_SCOPES + DEFAULT_MUSIC_VERSIONS.keys
        return TemplatePresetBundle(
            scenario = TemplateDebugScenario.ALL_ACTIVE,
            preferences = ModulePreferences(
                globalEnabled = true,
                systemMediaVolumeStepsEnabled = true,
                systemMediaVolumeSteps = 30,
                settingsShowGoogleEntry = true,
                legalAccepted = true,
                legalAcceptedVersion = CURRENT_LEGAL_AGREEMENT_VERSION,
                onboardingCompleted = true,
                developerOptionsUnlocked = true,
                showDebugFloatingButton = true
            ),
            environment = baseEnv(
                scopes = scopes,
                musicVersions = DEFAULT_MUSIC_VERSIONS,
                health = allHealthyMap(DEFAULT_MUSIC_VERSIONS),
                zygiskStatus = ZygiskStatusView(
                    state = ZygiskStatusModel.ACTIVE,
                    moduleVersion = "1.1.0-RC1",
                    apiVersion = 4,
                    expectedApiVersion = 4,
                    active = true,
                    loadedTargets = listOf("health_beacon"),
                    timestampMs = nowMs - 2_000L
                )
            ),
            superLyricProbe = SuperLyricProbeSnapshot(
                online = true,
                title = "歌词服务在线 · API v4",
                summary = "当前曲目：晴天 · 48 行 · com.netease.cloudmusic（点击重新检测）",
                apiVersion = 4,
                currentTrackTitle = "晴天",
                currentLineCount = 48,
                currentPublisher = "com.netease.cloudmusic",
                apiApps = DEFAULT_API_APPS
            ),
            musicCandidates = DEFAULT_MUSIC_CANDIDATES,
            schedule = sampleSchedule(nowMs),
            alarmSummary = sampleAlarmSummary(nowMs),
            collections = sampleCollections(),
            calendarAccounts = sampleCalendarAccounts(),
            auditEntries = sampleAuditEntries(nowMs),
            logEntries = sampleLogs(nowMs, TemplateDebugScenario.ALL_ACTIVE),
            unitDetailsByPackage = sampleUnitDetails(nowMs, degraded = false),
            hostLogcatLines = sampleHostLogcat(nowMs, degraded = false),
            syncResults = sampleSyncResults(nowMs, partialFailure = false),
            xiaoAiRouteTraces = sampleXiaoAiTraces(nowMs),
            alarmDryRunPreview = sampleAlarmDryRun()
        )
    }

    private fun partialFailure(nowMs: Long): TemplatePresetBundle {
        val partialScopes = (CORE_SCOPES + DEFAULT_MUSIC_VERSIONS.keys) -
            setOf(HostCatalogRegistry.PKG_XIAOMI_SCANNER, "com.spotify.music")
        val health = allHealthyMap(DEFAULT_MUSIC_VERSIONS).toMutableMap().apply {
            put(HostCatalogRegistry.PKG_SETTINGS, true)
            put(HostCatalogRegistry.KEY_SETTINGS_HEALTH, false)
            put(HostCatalogRegistry.PKG_SECURITY_CENTER, false)
            put(HostCatalogRegistry.KEY_SECURITY_CENTER_TRAFFIC_HEALTH, false)
            put(HostCatalogRegistry.PKG_FANQIE, false)
            put("com.apple.android.music", false)
        }
        val partial = mapOf(
            HostCatalogRegistry.PKG_SETTINGS to true,
            HostCatalogRegistry.PKG_XIAOAI to true
        )
        val errors = mapOf(
            HostCatalogRegistry.PKG_SETTINGS to "未匹配到 Google 设置入口控制器（HyperOS 3.0.12 资源偏移变化）",
            HostCatalogRegistry.PKG_SECURITY_CENTER to "NetworkAssistantHook: ClassNotFoundException com.miui.networkassistant.ui.MainFragment\nTrafficMonitor: DexKit 缓存已过期，请刷新缓存后重试",
            HostCatalogRegistry.PKG_FANQIE to "当前番茄版本 74599 未在审计清单内，广告屏蔽子单元已安全熔断",
            HostCatalogRegistry.PKG_XIAOAI to "课程提醒广播监听器未就绪，已自动降级为模块内置提醒",
            "com.apple.android.music" to "Native lyric hook symbol mismatch on Apple Music 4.9.3"
        )
        return TemplatePresetBundle(
            scenario = TemplateDebugScenario.PARTIAL_FAILURE,
            preferences = ModulePreferences(
                globalEnabled = true,
                systemMediaVolumeStepsEnabled = true,
                settingsShowGoogleEntry = true,
                legalAccepted = true,
                legalAcceptedVersion = CURRENT_LEGAL_AGREEMENT_VERSION,
                onboardingCompleted = true,
                developerOptionsUnlocked = true,
                showDebugFloatingButton = true
            ),
            environment = baseEnv(
                scopes = partialScopes,
                musicVersions = DEFAULT_MUSIC_VERSIONS,
                health = health,
                partial = partial,
                errors = errors,
                rustActive = false,
                rustVersion = "",
                spawnerPresent = true,
                zygiskStatus = ZygiskStatusView(
                    state = ZygiskStatusModel.VERSION_MISMATCH,
                    moduleVersion = "1.0.0",
                    apiVersion = 3,
                    expectedApiVersion = 4,
                    active = true,
                    loadedTargets = listOf("health_beacon"),
                    timestampMs = nowMs - 5_000L,
                    error = "API 版本不匹配（实测=3，期望=4）"
                )
            ),
            superLyricProbe = SuperLyricProbeSnapshot(
                online = false,
                title = "歌词服务部分异常 · API v4",
                summary = "Apple Music 钩子失效，其余 4 个音源正常（点击重新检测）",
                apiVersion = 4,
                apiApps = DEFAULT_API_APPS
            ),
            musicCandidates = DEFAULT_MUSIC_CANDIDATES,
            schedule = sampleSchedule(nowMs),
            alarmSummary = sampleAlarmSummary(nowMs),
            collections = sampleCollections(),
            calendarAccounts = sampleCalendarAccounts(),
            auditEntries = listOf(
                AuditEntryView(nowMs - 15_000L, "APP_REPO", "WriteHostHookConfig", HostCatalogRegistry.PKG_SETTINGS, true, "CE+DE synced"),
                AuditEntryView(nowMs - 12_000L, "APP_REPO", "ForceStopHostPackage", HostCatalogRegistry.PKG_SYSTEMUI, false, "blocked by hard safety rule"),
                AuditEntryView(nowMs - 8_000L, "FEATURE_REMINDER", "QueryScopedContent", "com.android.deskclock/alarm", true, "2 rows"),
                AuditEntryView(nowMs - 3_000L, "APP_ENV", "ScanHealthFiles", "21 probes", true, "3 failed, 2 partial"),
                AuditEntryView(nowMs - 1_500L, "diag_cli", "ReadScopedLogcat", "UnauthorizedTag", false, "code=-403 非白名单 Tag")
            ),
            logEntries = sampleLogs(nowMs, TemplateDebugScenario.PARTIAL_FAILURE),
            unitDetailsByPackage = sampleUnitDetails(nowMs, degraded = true),
            conflictModules = mapOf(
                HostCatalogRegistry.PKG_FANQIE_STANDALONE to "1.4.2 (142)",
                HostCatalogRegistry.PKG_COOLAPK_PURIFIER_STANDALONE to "2.11.0 (211)"
            ),
            hostLogcatLines = sampleHostLogcat(nowMs, degraded = true),
            syncResults = sampleSyncResults(nowMs, partialFailure = true),
            xiaoAiRouteTraces = sampleXiaoAiTraces(nowMs),
            alarmDryRunPreview = sampleAlarmDryRun()
        )
    }

    private fun globalDisabled(nowMs: Long): TemplatePresetBundle {
        return TemplatePresetBundle(
            scenario = TemplateDebugScenario.GLOBAL_DISABLED,
            preferences = ModulePreferences(
                globalEnabled = false,
                legalAccepted = true,
                legalAcceptedVersion = CURRENT_LEGAL_AGREEMENT_VERSION,
                onboardingCompleted = true,
                developerOptionsUnlocked = true,
                showDebugFloatingButton = true
            ),
            environment = baseEnv(
                scopes = CORE_SCOPES,
                musicVersions = DEFAULT_MUSIC_VERSIONS,
                health = emptyMap(),
                rustActive = false,
                rustVersion = "",
                spawnerPresent = true,
                zygiskStatus = ZygiskStatusView(state = ZygiskStatusModel.NOT_INSTALLED)
            ),
            superLyricProbe = SuperLyricProbeSnapshot(
                online = false,
                title = "全局总开关已关闭",
                summary = "所有宿主 Hook 处于三层门禁休眠状态，不写入任何运行时副作用",
                apiApps = DEFAULT_API_APPS
            ),
            musicCandidates = DEFAULT_MUSIC_CANDIDATES,
            schedule = null,
            alarmSummary = null,
            collections = emptyList(),
            calendarAccounts = sampleCalendarAccounts().filterNot { it.isManagedCollection },
            auditEntries = listOf(
                AuditEntryView(nowMs - 20_000L, "APP_REPO", "WriteSystemHookConfig", "globalEnabled=false", true, "all hosts notified")
            ),
            logEntries = sampleLogs(nowMs, TemplateDebugScenario.GLOBAL_DISABLED)
        )
    }

    private fun musicFullLoad(nowMs: Long): TemplatePresetBundle {
        val scopes = CORE_SCOPES + FULL_MUSIC_VERSIONS.keys
        return TemplatePresetBundle(
            scenario = TemplateDebugScenario.MUSIC_FULL_LOAD,
            preferences = ModulePreferences(
                globalEnabled = true,
                superLyricMasterEnabled = true,
                superLyricSystemServiceEnabled = true,
                superLyricDisabledApps = emptySet(),
                superLyricLogLevel = 3,
                superLyricDexKitCacheVersion = 2,
                legalAccepted = true,
                legalAcceptedVersion = CURRENT_LEGAL_AGREEMENT_VERSION,
                onboardingCompleted = true,
                developerOptionsUnlocked = true,
                showDebugFloatingButton = true,
                mainLogLevel = 3
            ),
            environment = baseEnv(
                scopes = scopes,
                musicVersions = FULL_MUSIC_VERSIONS,
                health = allHealthyMap(FULL_MUSIC_VERSIONS),
                zygiskStatus = ZygiskStatusView(
                    state = ZygiskStatusModel.ACTIVE,
                    moduleVersion = "1.1.0-RC1",
                    apiVersion = 4,
                    expectedApiVersion = 4,
                    active = true,
                    loadedTargets = listOf("health_beacon"),
                    timestampMs = nowMs - 1_000L
                )
            ),
            superLyricProbe = SuperLyricProbeSnapshot(
                online = true,
                title = "歌词服务在线 · API v4",
                summary = "当前曲目：青花瓷（Live） · 62 行 · com.tencent.qqmusic（点击重新检测）",
                apiVersion = 4,
                currentTrackTitle = "青花瓷（Live）",
                currentLineCount = 62,
                currentPublisher = "com.tencent.qqmusic",
                apiApps = DEFAULT_API_APPS + listOf(
                    SuperLyricApiAppItem("com.salt.player.pro", "Salt Player Pro", 4),
                    SuperLyricApiAppItem("com.example.islandlyric", "灵动歌词岛", 4)
                )
            ),
            musicCandidates = HostCatalogRegistry.SUPERLYRIC_MUSIC_APPS.mapIndexed { idx, spec ->
                MusicAppCandidate(
                    packageName = spec.packageName,
                    label = spec.displayName,
                    versionCode = 1000 + idx,
                    versionName = FULL_MUSIC_VERSIONS[spec.packageName].orEmpty().substringBefore(" "),
                    autoDetected = true,
                    isSystemApp = spec.packageName == "com.miui.player"
                )
            },
            schedule = sampleSchedule(nowMs),
            alarmSummary = sampleAlarmSummary(nowMs),
            collections = sampleCollections(),
            calendarAccounts = sampleCalendarAccounts(),
            auditEntries = sampleAuditEntries(nowMs),
            logEntries = sampleLogs(nowMs, TemplateDebugScenario.MUSIC_FULL_LOAD),
            unitDetailsByPackage = sampleUnitDetails(nowMs, degraded = false),
            hostLogcatLines = sampleHostLogcat(nowMs, degraded = false),
            syncResults = sampleSyncResults(nowMs, partialFailure = false),
            xiaoAiRouteTraces = sampleXiaoAiTraces(nowMs)
        )
    }

    private fun scheduleAndAlarms(nowMs: Long): TemplatePresetBundle {
        val scopes = CORE_SCOPES + DEFAULT_MUSIC_VERSIONS.keys
        return TemplatePresetBundle(
            scenario = TemplateDebugScenario.SCHEDULE_AND_ALARMS,
            preferences = ModulePreferences(
                globalEnabled = true,
                calendarMasterEnabled = true,
                xiaoAiMasterEnabled = true,
                deskClockMasterEnabled = true,
                importToCalendar = true,
                importToXiaoAi = true,
                enableModuleReminder = true,
                leadMinutes = 15,
                legalAccepted = true,
                legalAcceptedVersion = CURRENT_LEGAL_AGREEMENT_VERSION,
                onboardingCompleted = true,
                developerOptionsUnlocked = true,
                showDebugFloatingButton = true
            ),
            environment = baseEnv(
                scopes = scopes,
                musicVersions = DEFAULT_MUSIC_VERSIONS,
                health = allHealthyMap(DEFAULT_MUSIC_VERSIONS),
                zygiskStatus = ZygiskStatusView(
                    state = ZygiskStatusModel.ACTIVE,
                    moduleVersion = "1.1.0-RC1",
                    apiVersion = 4,
                    expectedApiVersion = 4,
                    active = true,
                    loadedTargets = listOf("health_beacon"),
                    timestampMs = nowMs - 2_000L
                )
            ),
            superLyricProbe = SuperLyricProbeSnapshot(
                online = true,
                title = "歌词服务在线 · API v4",
                summary = "服务空闲 · 暂无曲目推送（点击重新检测）",
                apiVersion = 4,
                apiApps = DEFAULT_API_APPS
            ),
            musicCandidates = DEFAULT_MUSIC_CANDIDATES,
            schedule = sampleSchedule(nowMs),
            alarmSummary = sampleAlarmSummary(nowMs),
            collections = sampleCollections(),
            calendarAccounts = sampleCalendarAccounts(),
            auditEntries = sampleAuditEntries(nowMs),
            logEntries = sampleLogs(nowMs, TemplateDebugScenario.SCHEDULE_AND_ALARMS),
            unitDetailsByPackage = sampleUnitDetails(nowMs, degraded = false),
            syncResults = sampleSyncResults(nowMs, partialFailure = false),
            xiaoAiRouteTraces = sampleXiaoAiTraces(nowMs),
            alarmDryRunPreview = sampleAlarmDryRun()
        )
    }

    fun sampleSchedule(nowMs: Long): CourseScheduleModel {
        val oneHour = 3_600_000L
        val courses = listOf(
            sampleCourse("c1", "高等数学（上）", "教一 203", "张教授", 1, "08:00", "09:40", 1, 2, nowMs + oneHour),
            sampleCourse("c2", "数据结构与算法", "信工楼 B401", "李老师", 1, "14:20", "16:00", 5, 6, nowMs + 6 * oneHour),
            sampleCourse("c3", "操作系统原理", "教三 105", "王教授", 2, "10:00", "11:40", 3, 4, nowMs + 26 * oneHour),
            sampleCourse("c4", "计算机网络", "实验楼 302", "陈老师", 3, "14:20", "16:00", 5, 6, nowMs + 54 * oneHour),
            sampleCourse("c5", "软件工程导论", "教二 412", "周老师", 4, "08:00", "09:40", 1, 2, nowMs + 72 * oneHour),
            sampleCourse("c6", "大学物理实验", "物理楼 108", "赵老师", 5, "19:00", "20:40", 9, 10, nowMs + 107 * oneHour)
        )
        return CourseScheduleModel(
            name = "2026 秋季学期课表（示例）",
            semesterStartDate = "2026-09-07",
            totalWeeks = 18,
            sectionSlots = listOf(
                SectionSlot(1, "08:00", "08:45"),
                SectionSlot(2, "08:55", "09:40"),
                SectionSlot(3, "10:00", "10:45"),
                SectionSlot(4, "10:55", "11:40"),
                SectionSlot(5, "14:20", "15:05"),
                SectionSlot(6, "15:15", "16:00")
            ),
            courses = courses,
            rawEvents = courses.map { c ->
                IcsEvent(
                    uid = c.uid,
                    summary = c.name,
                    location = c.location,
                    description = "教师：${c.teacher}",
                    startEpochMillis = c.occurrences.first().startEpochMillis,
                    endEpochMillis = c.occurrences.first().endEpochMillis,
                    rawRRule = "FREQ=WEEKLY;COUNT=16"
                )
            }
        )
    }

    private fun sampleCourse(
        id: String,
        title: String,
        location: String,
        teacher: String,
        dayOfWeek: Int,
        startTime: String,
        endTime: String,
        startSection: Int,
        endSection: Int,
        startMs: Long
    ): ParsedCourse {
        val uid = "tpl-$id@hyperenhanced"
        return ParsedCourse(
            id = id,
            uid = uid,
            name = title,
            location = location,
            teacher = teacher,
            dayOfWeek = dayOfWeek,
            startTime = startTime,
            endTime = endTime,
            startSection = startSection,
            endSection = endSection,
            weeks = (1..16).toList(),
            occurrences = listOf(
                EventOccurrence(
                    uid = uid,
                    title = title,
                    location = location,
                    teacher = teacher,
                    description = "教师：$teacher",
                    startEpochMillis = startMs,
                    endEpochMillis = startMs + 6_000_000L,
                    timeZoneId = "Asia/Shanghai",
                    weekIndex = 12,
                    dayOfWeek = dayOfWeek
                )
            )
        )
    }

    fun sampleAlarmSummary(nowMs: Long): SmartAlarmSyncSummary {
        val morning = SmartAlarmPlanItem(
            slot = AlarmSlotModel.MORNING,
            targetDateIso = "2026-12-30",
            shouldEnable = true,
            suppressedByUser = false,
            timeText = "07:20",
            triggerEpochMillis = nowMs + 8 * 3_600_000L,
            label = "早课起床 · 高等数学（上）",
            courseTitle = "高等数学（上）",
            courseStartTimeText = "08:00",
            reason = "明日首节早课 08:00「高等数学（上）」，提前 40 分钟"
        )
        val noon = SmartAlarmPlanItem(
            slot = AlarmSlotModel.NOON,
            targetDateIso = "2026-12-30",
            shouldEnable = true,
            suppressedByUser = false,
            timeText = "13:55",
            triggerEpochMillis = nowMs + 14 * 3_600_000L,
            label = "午休起床 · 数据结构与算法",
            courseTitle = "数据结构与算法",
            courseStartTimeText = "14:20",
            reason = "明日中午无课且 14:20 有「数据结构与算法」，提前 25 分钟"
        )
        val countdown = CountdownPreviewModel(
            shouldShow = true,
            active = ActiveCountdownModel(
                courseId = "c1",
                title = "高等数学（上）",
                location = "教一 203",
                teacher = "张教授",
                startEpochMillis = nowMs + 18 * 60_000L,
                startTimeText = "08:00",
                remainingMinutes = 18
            ),
            nextTriggerEpochMillis = nowMs + 18 * 60_000L,
            statusText = "倒计时进行中：高等数学（上）（08:00 上课，约剩 18 分钟）"
        )
        return SmartAlarmSyncSummary(
            success = true,
            sourceLabel = "超级小爱课表（模板示例）",
            tableName = "2026 秋季主课表",
            morningPlan = morning,
            noonPlan = noon,
            nextRolloverEpochMillis = nowMs + 4 * 3_600_000L,
            countdown = countdown,
            config = SmartAlarmConfigModel(
                morningEnabled = true,
                morningLeadMinutes = 40,
                noonEnabled = true,
                noonLeadMinutes = 25,
                countdownEnabled = true,
                countdownLeadMinutes = 30,
                lastSyncedMorningDate = "2026-12-30",
                lastSyncedMorningTime = "07:20",
                lastSyncedNoonDate = "2026-12-30",
                lastSyncedNoonTime = "13:55",
                lastSyncSummary = "早 07:20 · 午 13:55 · 倒计时进行中",
                lastSyncEpochMillis = nowMs
            ),
            summaryMessage = "早课 07:20 已就绪 · 午休 13:55 已就绪 · 倒计时剩余 18 分钟"
        )
    }

    fun sampleCollections(): List<CalendarCollectionItem> = listOf(
        CalendarCollectionItem(
            calendarId = 101L,
            collectionKey = CalendarPalette.KEY_HISTORY_TODAY,
            displayName = "历史上的今天",
            color = 0xFFD97706.toInt(),
            eventCount = 62
        ),
        CalendarCollectionItem(
            calendarId = 102L,
            collectionKey = CalendarPalette.KEY_CN_HOLIDAYS,
            displayName = "中国法定节假日与调休",
            color = 0xFFDB2777.toInt(),
            eventCount = 14
        ),
        CalendarCollectionItem(
            calendarId = 103L,
            collectionKey = CalendarPalette.KEY_CN_LUNAR_SOLAR,
            displayName = "传统农历节日与二十四节气",
            color = 0xFF059669.toInt(),
            eventCount = 63
        )
    )

    fun sampleCalendarAccounts(): List<CalendarAccountItem> = listOf(
        CalendarAccountItem(1L, "本地日历", "LOCAL", "我的日历", isPrimary = true, color = 0xFF2563EB.toInt(), eventCount = 24),
        CalendarAccountItem(2L, "user@xiaomi.com", "com.xiaomi", "小米云日历", isPrimary = false, color = 0xFF0891B2.toInt(), eventCount = 51),
        CalendarAccountItem(101L, "HyperEnhanced", "LOCAL", "历史上的今天", isPrimary = false, color = 0xFFD97706.toInt(), eventCount = 62, isManagedCollection = true),
        CalendarAccountItem(102L, "HyperEnhanced", "LOCAL", "中国法定节假日与调休", isPrimary = false, color = 0xFFDB2777.toInt(), eventCount = 14, isManagedCollection = true),
        CalendarAccountItem(103L, "HyperEnhanced", "LOCAL", "传统农历节日与二十四节气", isPrimary = false, color = 0xFF059669.toInt(), eventCount = 63, isManagedCollection = true)
    )

    fun sampleAuditEntries(nowMs: Long): List<AuditEntryView> = listOf(
        AuditEntryView(nowMs - 18_000L, "APP_ENV", "CheckRootGranted", "ksu", true, "uid=0"),
        AuditEntryView(nowMs - 14_000L, "APP_ENV", "ScanHealthFiles", "16 probes", true, "all ok"),
        AuditEntryView(nowMs - 6_000L, "APP_REPO", "WriteSystemHookConfig", "globalEnabled=true", true, "45 keys"),
        AuditEntryView(nowMs - 2_000L, "FEATURE_REMINDER", "UpsertScopedContent", "deskclock/alarm", true, "morning+noon")
    )

    fun sampleLogs(nowMs: Long, scenario: TemplateDebugScenario): List<LogEntryView> = listOf(
        LogEntryView(nowMs - 15_000L, "INFO", "TemplateStore", "已载入预览场景：${scenario.label}"),
        LogEntryView(nowMs - 10_000L, "DEBUG", "HostConfig", "已生成 45 个兼容 JSON 配置键"),
        LogEntryView(nowMs - 5_000L, "INFO", "SuperLyric", "歌词服务探针完成"),
        LogEntryView(
            nowMs - 1_500L,
            if (scenario == TemplateDebugScenario.PARTIAL_FAILURE) "WARN" else "INFO",
            "Diagnostics",
            if (scenario == TemplateDebugScenario.PARTIAL_FAILURE) {
                "检测到 3 个失败宿主、2 个部分生效宿主与 2 个缺失作用域"
            } else {
                "宿主健康聚合完成"
            }
        )
    )

    private fun sampleUnitDetails(nowMs: Long, degraded: Boolean): Map<String, List<UnitHealthDetailView>> = mapOf(
        HostCatalogRegistry.PKG_SYSTEM to listOf(
            UnitHealthDetailView("passkey_system", HostCatalogRegistry.PKG_SYSTEM, HookHealthState.OK, nowMs - 4_000L, initCostMs = 12L, slowCalls = 0, circuitBroken = false),
            UnitHealthDetailView("superlyric_system", HostCatalogRegistry.KEY_SUPERLYRIC_SYSTEM_HEALTH, HookHealthState.OK, nowMs - 3_800L, initCostMs = 8L, slowCalls = 0, circuitBroken = false),
            UnitHealthDetailView("media_volume_steps_system", HostCatalogRegistry.KEY_SYSTEM_MEDIA_VOLUME_HEALTH, HookHealthState.OK, nowMs - 3_500L, initCostMs = 4L, slowCalls = 0, circuitBroken = false)
        ),
        HostCatalogRegistry.PKG_XIAOAI to listOf(
            UnitHealthDetailView(
                unitId = "xiaoai_schedule_and_music",
                healthKey = HostCatalogRegistry.PKG_XIAOAI,
                state = if (degraded) HookHealthState.PARTIAL else HookHealthState.OK,
                timestampMs = nowMs - 3_000L,
                initCostMs = if (degraded) 186L else 28L,
                slowCalls = if (degraded) 4 else 0,
                circuitBroken = false,
                error = if (degraded) "课程提醒广播监听器未就绪，已降级" else null
            )
        ),
        HostCatalogRegistry.PKG_SECURITY_CENTER to listOf(
            UnitHealthDetailView("passkey_security_center", HostCatalogRegistry.PKG_SECURITY_CENTER, HookHealthState.OK, nowMs - 2_800L, initCostMs = 14L, slowCalls = 0, circuitBroken = false),
            UnitHealthDetailView(
                unitId = "securitycenter_network_assistant",
                healthKey = HostCatalogRegistry.KEY_SECURITY_CENTER_TRAFFIC_HEALTH,
                state = if (degraded) HookHealthState.FAILED else HookHealthState.OK,
                timestampMs = nowMs - 2_500L,
                initCostMs = if (degraded) 412L else 22L,
                slowCalls = if (degraded) 7 else 0,
                circuitBroken = degraded,
                error = if (degraded) "连续超时触发自动熔断，已 Fail-Open 旁路" else null
            )
        ),
        HostCatalogRegistry.PKG_MIUI_HOME to listOf(
            UnitHealthDetailView("miui_home", HostCatalogRegistry.PKG_MIUI_HOME, HookHealthState.OK, nowMs - 2_000L, initCostMs = 5L, slowCalls = 0, circuitBroken = false)
        ),
        HostCatalogRegistry.PKG_SYSTEMUI to listOf(
            UnitHealthDetailView("media_volume_steps_systemui", HostCatalogRegistry.KEY_SYSTEMUI_MEDIA_VOLUME_HEALTH, HookHealthState.OK, nowMs - 3_200L, initCostMs = 6L, slowCalls = 0, circuitBroken = false),
            UnitHealthDetailView("systemui_icons", HostCatalogRegistry.KEY_SYSTEMUI_ICONS_HEALTH, HookHealthState.OK, nowMs - 3_100L, initCostMs = 19L, slowCalls = 0, circuitBroken = false)
        ),
        HostCatalogRegistry.PKG_COOLAPK to listOf(
            UnitHealthDetailView("coolapk_purifier", HostCatalogRegistry.PKG_COOLAPK, HookHealthState.OK, nowMs - 2_200L, initCostMs = 24L, slowCalls = 0, circuitBroken = false)
        ),
        HostCatalogRegistry.PKG_BILIBILI to listOf(
            UnitHealthDetailView("bilibili_purifier", HostCatalogRegistry.PKG_BILIBILI, HookHealthState.OK, nowMs - 2_100L, initCostMs = 16L, slowCalls = 0, circuitBroken = false)
        )
    )

    private fun sampleHostLogcat(nowMs: Long, degraded: Boolean): List<LogEntryView> = listOf(
        LogEntryView(nowMs - 4_500L, "I", "XiaoAi", "路由命中 channel=music_source pkg=com.netease.cloudmusic"),
        LogEntryView(nowMs - 3_200L, "I", "Zygisk", "health_beacon Companion 写入 zygisk_status.json 成功"),
        LogEntryView(
            nowMs - 1_200L,
            if (degraded) "W" else "D",
            if (degraded) "RootGateway" else "Calendar",
            if (degraded) "Denied ReadScopedLogcat: 非白名单 Tag (code=-403)" else "ICS 解析完成 count=12"
        )
    )

    private fun sampleSyncResults(nowMs: Long, partialFailure: Boolean): List<HostConfigSyncItemView> = listOf(
        HostConfigSyncItemView("system", "SYSTEM", true, nowMs - 6_000L, "/data/system/hyper_enhanced/hook_config.json"),
        HostConfigSyncItemView(HostCatalogRegistry.PKG_MIUI_HOME, "CE+DE", true, nowMs - 5_900L, "2/2 写入成功"),
        HostConfigSyncItemView(
            HostCatalogRegistry.PKG_SETTINGS,
            "CE+DE",
            !partialFailure,
            nowMs - 5_800L,
            if (partialFailure) "DE 路径权限拒绝" else "2/2 写入成功"
        )
    )

    private fun sampleXiaoAiTraces(nowMs: Long): List<XiaoAiRouteTraceEntry> = listOf(
        XiaoAiRouteTraceEntry(nowMs - 12_000L, "music_route", "晴天 · 周**", "com.netease.cloudmusic", "用户首选音源"),
        XiaoAiRouteTraceEntry(nowMs - 6_000L, "music_route", "青花瓷 · 周**", "com.tencent.qqmusic", "关键词命中")
    )

    private fun sampleAlarmDryRun(): AlarmDryRunResultView = AlarmDryRunResultView(
        targetDateIso = "2026-12-30",
        morningSummary = "07:20 · 高等数学（上）08:00（提前 40 分钟）",
        noonSummary = "13:55 · 数据结构与算法 14:20（提前 25 分钟）",
        countdownSummary = "上课前 30 分钟触发实况倒计时卡片",
        warnings = emptyList()
    )

    fun sampleRegisteredSchemes(): List<RegisteredSchemeItem> = listOf(
        RegisteredSchemeItem(
            scheme = "bilibili",
            isProtectedSystem = false,
            targets = listOf(
                RegisteredSchemeTarget("tv.danmaku.bili", "哔哩哔哩", "tv.danmaku.bili.MainActivityV2")
            )
        ),
        RegisteredSchemeItem(
            scheme = "taobao",
            isProtectedSystem = false,
            targets = listOf(
                RegisteredSchemeTarget("com.taobao.taobao", "淘宝", "com.taobao.tao.TBMainActivity")
            )
        ),
        RegisteredSchemeItem(
            scheme = "market",
            isProtectedSystem = false,
            targets = listOf(
                RegisteredSchemeTarget("com.xiaomi.market", "小米应用商店", "com.xiaomi.market.ui.JoinActivity", isSystemApp = true),
                RegisteredSchemeTarget("com.coolapk.market", "酷安", "com.coolapk.market.view.main.MainActivity")
            )
        ),
        RegisteredSchemeItem(
            scheme = "mimarket",
            isProtectedSystem = false,
            targets = listOf(
                RegisteredSchemeTarget("com.xiaomi.market", "小米应用商店", "com.xiaomi.market.ui.JoinActivity", isSystemApp = true)
            )
        ),
        RegisteredSchemeItem(
            scheme = "weixin",
            isProtectedSystem = false,
            targets = listOf(
                RegisteredSchemeTarget("com.tencent.mm", "微信", "com.tencent.mm.ui.LauncherUI")
            )
        ),
        RegisteredSchemeItem(
            scheme = "alipays",
            isProtectedSystem = false,
            targets = listOf(
                RegisteredSchemeTarget("com.eg.android.AlipayGphone", "支付宝", "com.alipay.mobile.quinox.LauncherActivity")
            )
        ),
        RegisteredSchemeItem(
            scheme = "zhihu",
            isProtectedSystem = false,
            targets = listOf(
                RegisteredSchemeTarget("com.zhihu.android", "知乎", "com.zhihu.android.app.ui.activity.LauncherActivity")
            )
        ),
        RegisteredSchemeItem(
            scheme = "coolmarket",
            isProtectedSystem = false,
            targets = listOf(
                RegisteredSchemeTarget("com.coolapk.market", "酷安", "com.coolapk.market.view.main.MainActivity")
            )
        ),
        RegisteredSchemeItem(
            scheme = "https",
            isProtectedSystem = false,
            targets = listOf(
                RegisteredSchemeTarget("com.android.browser", "浏览器", "com.android.browser.BrowserActivity", isSystemApp = true),
                RegisteredSchemeTarget("org.mozilla.firefox", "Firefox", "org.mozilla.fenix.IntentReceiverActivity"),
                RegisteredSchemeTarget("tv.danmaku.bili", "哔哩哔哩", "tv.danmaku.bili.MainActivityV2")
            )
        ),
        RegisteredSchemeItem(
            scheme = "http",
            isProtectedSystem = false,
            targets = listOf(
                RegisteredSchemeTarget("com.android.browser", "浏览器", "com.android.browser.BrowserActivity", isSystemApp = true),
                RegisteredSchemeTarget("org.mozilla.firefox", "Firefox", "org.mozilla.fenix.IntentReceiverActivity")
            )
        ),
        RegisteredSchemeItem(
            scheme = "tel",
            isProtectedSystem = true,
            targets = listOf(
                RegisteredSchemeTarget("com.android.contacts", "通讯录与拨号", "com.android.contacts.activities.DialtactsActivity", isSystemApp = true)
            )
        ),
        RegisteredSchemeItem(
            scheme = "mailto",
            isProtectedSystem = true,
            targets = listOf(
                RegisteredSchemeTarget("com.android.email", "电子邮件", "com.android.email.activity.MessageCompose", isSystemApp = true)
            )
        ),
        RegisteredSchemeItem(
            scheme = "content",
            isProtectedSystem = true,
            targets = listOf(
                RegisteredSchemeTarget("com.android.gallery3d", "相册", "com.miui.gallery.activity.HomePageActivity", isSystemApp = true)
            )
        ),
        RegisteredSchemeItem(
            scheme = "file",
            isProtectedSystem = true,
            targets = listOf(
                RegisteredSchemeTarget("com.android.fileexplorer", "文件管理", "com.android.fileexplorer.FileExplorerTabActivity", isSystemApp = true)
            )
        ),
        RegisteredSchemeItem(
            scheme = "package",
            isProtectedSystem = true,
            targets = listOf(
                RegisteredSchemeTarget("com.android.packageinstaller", "应用包安装程序", "com.android.packageinstaller.PackageInstallerActivity", isSystemApp = true)
            )
        )
    ).sortedWith(compareBy<RegisteredSchemeItem> { it.isProtectedSystem }.thenBy { it.scheme })

    fun sampleFilterableApps(): List<FilterableAppItem> = listOf(
        FilterableAppItem("com.miui.mishare.connectivity", "小米互传", isSystemApp = true),
        FilterableAppItem("com.android.printspooler", "打印处理服务", isSystemApp = true),
        FilterableAppItem("com.xiaomi.market", "小米应用商店", isSystemApp = true),
        FilterableAppItem("com.android.browser", "浏览器", isSystemApp = true),
        FilterableAppItem("com.android.contacts", "通讯录与拨号", isSystemApp = true),
        FilterableAppItem("com.tencent.mm", "微信", isSystemApp = false),
        FilterableAppItem("com.tencent.mobileqq", "QQ", isSystemApp = false),
        FilterableAppItem("tv.danmaku.bili", "哔哩哔哩", isSystemApp = false),
        FilterableAppItem("com.coolapk.market", "酷安", isSystemApp = false),
        FilterableAppItem("com.taobao.taobao", "淘宝", isSystemApp = false),
        FilterableAppItem("com.eg.android.AlipayGphone", "支付宝", isSystemApp = false),
        FilterableAppItem("com.zhihu.android", "知乎", isSystemApp = false),
        FilterableAppItem("com.dragon.read", "番茄小说", isSystemApp = false),
        FilterableAppItem("org.mozilla.firefox", "Firefox", isSystemApp = false),
        FilterableAppItem("com.netease.cloudmusic", "网易云音乐", isSystemApp = false)
    ).sortedBy { it.label.lowercase() }
}
