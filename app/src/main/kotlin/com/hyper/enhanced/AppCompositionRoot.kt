package com.hyper.enhanced

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.hyper.enhanced.calendar.CalendarAccountInfo
import com.hyper.enhanced.calendar.CalendarCollectionInfo
import com.hyper.enhanced.calendar.CalendarFeatureManifest
import com.hyper.enhanced.calendar.CalendarIcsExporter
import com.hyper.enhanced.calendar.CalendarImportResult
import com.hyper.enhanced.calendar.CalendarImporter
import com.hyper.enhanced.calendar.CalendarPresetSpec
import com.hyper.enhanced.calendar.CalendarPresetsCatalog
import com.hyper.enhanced.calendar.OnlineIcsFetcher
import com.hyper.enhanced.contract.AppBuildInfo
import com.hyper.enhanced.contract.HealthProbeSpec
import com.hyper.enhanced.contract.HookConfigKeys
import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.contract.HostScopeSpec
import com.hyper.enhanced.contract.RootPolicyDescriptor
import com.hyper.enhanced.data.api.ActiveCountdownModel
import com.hyper.enhanced.data.api.AlarmDryRunResultView
import com.hyper.enhanced.data.api.AlarmSlotModel
import com.hyper.enhanced.data.api.AuditEntryView
import com.hyper.enhanced.data.api.CalendarAccountItem
import com.hyper.enhanced.data.api.CalendarCollectionItem
import com.hyper.enhanced.data.api.CalendarImportSummary
import com.hyper.enhanced.data.api.CalendarPalette
import com.hyper.enhanced.data.api.CalendarPresetItem
import com.hyper.enhanced.data.api.CombinedImportSummary
import com.hyper.enhanced.data.api.CountdownPreviewModel
import com.hyper.enhanced.data.api.DiagnosticsViewSnapshot
import com.hyper.enhanced.data.api.FilterableAppItem
import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.api.HostConfigJsonCodec
import com.hyper.enhanced.data.api.HostEnvironmentSnapshot
import com.hyper.enhanced.data.api.HostHealthRowView
import com.hyper.enhanced.data.api.IntentResolverPrefs
import com.hyper.enhanced.data.api.LogEntryView
import com.hyper.enhanced.data.api.RegisteredSchemeItem
import com.hyper.enhanced.data.api.RegisteredSchemeTarget
import com.hyper.enhanced.data.api.SmartAlarmConfigModel
import com.hyper.enhanced.data.api.SmartAlarmPlanItem
import com.hyper.enhanced.data.api.SmartAlarmSyncSummary
import com.hyper.enhanced.data.api.UnitHealthDetailView
import com.hyper.enhanced.data.api.XiaoAiImportSummary
import com.hyper.enhanced.data.api.XiaoAiMcpUiState
import com.hyper.enhanced.data.api.XiaoAiRouteTraceEntry
import com.hyper.enhanced.data.api.ZygiskStatusModel
import com.hyper.enhanced.data.api.ZygiskStatusView
import com.hyper.enhanced.data.local.AndroidAppIconCache
import com.hyper.enhanced.data.local.AndroidMusicAppScanner
import com.hyper.enhanced.data.local.AndroidSuperLyricProbeSource
import com.hyper.enhanced.data.local.SharedPrefsDataSource
import com.hyper.enhanced.ics.CourseScheduleMapper
import com.hyper.enhanced.ics.CourseScheduleModel
import com.hyper.enhanced.ics.ImportDedupMode
import com.hyper.enhanced.intentresolver.domain.IntentResolverFeatureManifest
import com.hyper.enhanced.intentresolver.domain.RegisteredSchemeScannerDomain
import com.hyper.enhanced.logging.DebugActionSource
import com.hyper.enhanced.logging.HyperLog
import com.hyper.enhanced.logging.LogRedactor
import com.hyper.enhanced.logging.RingLogBuffer
import com.hyper.enhanced.platform.diagnostics.DiagnosticsBundleFormat
import com.hyper.enhanced.platform.diagnostics.DiagnosticsCollector
import com.hyper.enhanced.platform.diagnostics.DiagnosticsEnvironmentSummary
import com.hyper.enhanced.platform.diagnostics.HealthStatusAggregator
import com.hyper.enhanced.platform.diagnostics.ZygiskBackendState
import com.hyper.enhanced.platform.diagnostics.ZygiskBackendStatus
import com.hyper.enhanced.platform.diagnostics.performanceMetrics
import com.hyper.enhanced.platform.diagnostics.ZygiskStatusProbe
import com.hyper.enhanced.platform.rootapi.GatewayBackedRootPorts
import com.hyper.enhanced.platform.rootapi.ScopedDiagnosticsLogPort
import com.hyper.enhanced.platform.rootapi.ScopedStoragePort
import com.hyper.enhanced.debug.AppDebugCommandBackend
import com.hyper.enhanced.debug.DebugCommandBackend
import com.hyper.enhanced.reminder.AlarmSlot
import com.hyper.enhanced.reminder.ClassReminderDryRunPlanner
import com.hyper.enhanced.reminder.ClassReminderScheduler
import com.hyper.enhanced.reminder.CountdownEvaluation
import com.hyper.enhanced.reminder.DeskClockAlarmSyncer
import com.hyper.enhanced.reminder.PlannedSlotAlarm
import com.hyper.enhanced.reminder.ReminderFeatureManifest
import com.hyper.enhanced.reminder.ReminderStore
import com.hyper.enhanced.reminder.SmartAlarmSyncResult
import com.hyper.enhanced.reminder.SmartClassAlarmConfig
import com.hyper.enhanced.root.DiagnosticsLogWhitelist
import com.hyper.enhanced.root.EnvironmentProber
import com.hyper.enhanced.root.RootGateway
import com.hyper.enhanced.root.RootPolicySnapshot
import com.hyper.enhanced.xiaoai.XiaoAiCourseImporter
import com.hyper.enhanced.xiaoai.XiaoAiExternalCourseSource
import com.hyper.enhanced.xiaoai.XiaoAiFeatureManifest
import com.hyper.enhanced.xiaoai.XiaoAiImportResult
import com.hyper.enhanced.xiaoai.XiaoAiMusicRouteTraceReader
import com.hyper.enhanced.xiaoai.XiaoAiMusicSourceScanner
import com.hyper.enhanced.mcp.McpAlarmPatch
import com.hyper.enhanced.mcp.McpAlarmStatus
import com.hyper.enhanced.mcp.McpCourseItem
import com.hyper.enhanced.mcp.McpMusicAppItem
import com.hyper.enhanced.mcp.McpMusicPlayOutcome
import com.hyper.enhanced.mcp.XiaoAiMcpConfig
import com.hyper.enhanced.mcp.XiaoAiMcpForegroundService
import com.hyper.enhanced.mcp.XiaoAiMcpLocalMusicDispatcher
import com.hyper.enhanced.mcp.XiaoAiMcpToolProvider
import android.content.Intent
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Single top-level composition root for `:app`.
 *
 * Responsibilities:
 * 1. Aggregate all feature [RootPolicyDescriptor]s + shell policy and freeze [RootGateway] once.
 * 2. Wire typed `:platform:root-api` ports into domain singletons (zero direct `libsu` in features).
 * 3. Wire cross-feature [com.hyper.enhanced.contract.ExternalCourseSource] from XiaoAi into Reminder.
 * 4. Expose local data sources, [HostConfigOrchestrator], [DiagnosticsCollector], and Bridge helpers.
 */
object AppCompositionRoot {

    const val CALLER_APP_SHELL = "app_repository"

    private const val TAG = "AppCompositionRoot"
    private val HHMM_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val ringLogBuffer: RingLogBuffer = RingLogBuffer(capacity = 500, redactOnStore = true)
    val diagnosticsCollector: DiagnosticsCollector = DiagnosticsCollector(ringLogBuffer)

    val buildInfo: AppBuildInfo = AppBuildInfo(
        versionName = BuildConfig.VERSION_NAME,
        versionCode = BuildConfig.VERSION_CODE.toLong(),
        buildChannel = BuildConfig.BUILD_CHANNEL,
        isPrivateBuild = BuildConfig.IS_PRIVATE_BUILD,
        isFirstPartyOnly = BuildConfig.IS_FIRST_PARTY_ONLY
    )

    private val initialized = AtomicBoolean(false)

    @Volatile
    private lateinit var appContext: Context

    @Volatile
    lateinit var prefsDataSource: SharedPrefsDataSource
        private set

    @Volatile
    lateinit var hostConfigOrchestrator: HostConfigOrchestrator
        private set

    @Volatile
    lateinit var appIconCache: AndroidAppIconCache
        private set

    @Volatile
    lateinit var musicAppScanner: AndroidMusicAppScanner
        private set

    @Volatile
    lateinit var superLyricProbeSource: AndroidSuperLyricProbeSource
        private set

    @Volatile
    lateinit var scopedDiagnosticsLogPort: ScopedDiagnosticsLogPort
        private set

    @Volatile
    internal lateinit var systemlessBackendController: SystemlessBackendController
        private set

    @Volatile
    internal lateinit var hmaOssController: HmaOssController
        private set

    @Volatile
    internal lateinit var pifController: PifController
        private set

    @Volatile
    private lateinit var xiaoAiStoragePort: ScopedStoragePort

    @Volatile
    lateinit var registeredSchemeScanner: RegisteredSchemeScannerDomain
        private set

    private lateinit var reminderStore: ReminderStore

    val allHostScopeSpecs: List<HostScopeSpec> =
        HostCatalogRegistry.hostsForBuild(buildInfo.isFirstPartyOnly).map { entry ->
            HostScopeSpec(
                packageName = entry.packageName,
                displayName = entry.displayName,
                deConfigSupported = entry.deConfigSupported,
                forceStoppable = entry.forceStoppable,
                isSystemServer = entry.isSystemServer,
                isSystemUi = entry.isSystemUi
            )
        }

    val standaloneConflictPackages: Set<String> = buildSet {
        add(HostCatalogRegistry.PKG_PASSKEY_STANDALONE)
        add(HostCatalogRegistry.PKG_SUPERLYRIC_STANDALONE)
        add(HostCatalogRegistry.PKG_HYPERHELPER_STANDALONE)
        if (!buildInfo.isFirstPartyOnly) {
            add(HostCatalogRegistry.PKG_FANQIE_STANDALONE)
            add(HostCatalogRegistry.PKG_COOLAPK_PURIFIER_STANDALONE)
            add(HostCatalogRegistry.PKG_BILIBILI_INNOCENT_LAB_STANDALONE)
            add(HostCatalogRegistry.PKG_FUCKBILIADS_STANDALONE)
            add(HostCatalogRegistry.PKG_BILIROAMING_STANDALONE)
        }
    }

    /**
     * Complete set of host/unit health probes matching all Java + Native hooks and `:ui:shell` keys.
     */
    val allHealthProbes: List<HealthProbeSpec> = buildList {
        // system_server (Passkey + SuperLyric + MediaVolumeSteps)
        add(
            HealthProbeSpec(
                healthKey = HostCatalogRegistry.PKG_SYSTEM,
                unitId = "passkey_system",
                ceStatusPath = "/data/system/hyper_enhanced/hook_status.json"
            )
        )
        add(
            HealthProbeSpec(
                healthKey = HostCatalogRegistry.KEY_SUPERLYRIC_SYSTEM_HEALTH,
                unitId = "superlyric_system",
                ceStatusPath = "/data/system/hyper_enhanced/superlyric_status.json"
            )
        )
        add(
            HealthProbeSpec(
                healthKey = HostCatalogRegistry.KEY_SYSTEM_MEDIA_VOLUME_HEALTH,
                unitId = "media_volume_steps_system",
                ceStatusPath = "/data/system/hyper_enhanced/media_volume_steps_status.json"
            )
        )

        // SystemUI
        add(
            HealthProbeSpec(
                healthKey = HostCatalogRegistry.KEY_SYSTEMUI_MEDIA_VOLUME_HEALTH,
                unitId = "media_volume_steps_systemui",
                ceStatusPath = "/data/data/${HostCatalogRegistry.PKG_SYSTEMUI}/files/hyper_enhanced_media_volume_status.json",
                deStatusPath = "/data/user_de/0/${HostCatalogRegistry.PKG_SYSTEMUI}/files/hyper_enhanced_media_volume_status.json"
            )
        )
        add(
            HealthProbeSpec(
                healthKey = HostCatalogRegistry.KEY_SYSTEMUI_ICONS_HEALTH,
                unitId = "systemui_icons",
                ceStatusPath = "/data/data/${HostCatalogRegistry.PKG_SYSTEMUI}/files/hyper_enhanced_status_systemui_icons.json",
                deStatusPath = "/data/user_de/0/${HostCatalogRegistry.PKG_SYSTEMUI}/files/hyper_enhanced_status_systemui_icons.json"
            )
        )

        // MIUI Home (Native runtime)
        add(
            HealthProbeSpec(
                healthKey = HostCatalogRegistry.PKG_MIUI_HOME,
                unitId = "miui_home",
                ceStatusPath = HookConfigKeys.hostCeStatusPath(HostCatalogRegistry.PKG_MIUI_HOME),
                deStatusPath = HookConfigKeys.hostDeStatusPath(HostCatalogRegistry.PKG_MIUI_HOME)
            )
        )

        // Calendar / XiaoAi / DeskClock
        add(
            HealthProbeSpec(
                healthKey = HostCatalogRegistry.PKG_CALENDAR,
                unitId = "calendar_settings",
                ceStatusPath = HookConfigKeys.hostCeStatusPath(HostCatalogRegistry.PKG_CALENDAR)
            )
        )
        add(
            HealthProbeSpec(
                healthKey = HostCatalogRegistry.PKG_XIAOAI,
                unitId = "xiaoai_schedule_and_music",
                ceStatusPath = HookConfigKeys.hostCeStatusPath(HostCatalogRegistry.PKG_XIAOAI)
            )
        )
        add(
            HealthProbeSpec(
                healthKey = HostCatalogRegistry.PKG_DESKCLOCK,
                unitId = "deskclock_alarm",
                ceStatusPath = HookConfigKeys.hostCeStatusPath(HostCatalogRegistry.PKG_DESKCLOCK)
            )
        )

        // Settings (Passkey + Google entry)
        add(
            HealthProbeSpec(
                healthKey = HostCatalogRegistry.PKG_SETTINGS,
                unitId = "passkey_settings",
                ceStatusPath = HookConfigKeys.hostCeStatusPath(HostCatalogRegistry.PKG_SETTINGS),
                deStatusPath = HookConfigKeys.hostDeStatusPath(HostCatalogRegistry.PKG_SETTINGS)
            )
        )
        add(
            HealthProbeSpec(
                healthKey = HostCatalogRegistry.KEY_SETTINGS_HEALTH,
                unitId = "settings_google_entry",
                ceStatusPath = "/data/data/${HostCatalogRegistry.PKG_SETTINGS}/files/hyper_enhanced_settings_status.json",
                deStatusPath = "/data/user_de/0/${HostCatalogRegistry.PKG_SETTINGS}/files/hyper_enhanced_settings_status.json"
            )
        )

        // SecurityCenter (Passkey + Network Assistant)
        add(
            HealthProbeSpec(
                healthKey = HostCatalogRegistry.PKG_SECURITY_CENTER,
                unitId = "passkey_security_center",
                ceStatusPath = HookConfigKeys.hostCeStatusPath(HostCatalogRegistry.PKG_SECURITY_CENTER),
                deStatusPath = HookConfigKeys.hostDeStatusPath(HostCatalogRegistry.PKG_SECURITY_CENTER)
            )
        )
        add(
            HealthProbeSpec(
                healthKey = HostCatalogRegistry.KEY_SECURITY_CENTER_TRAFFIC_HEALTH,
                unitId = "securitycenter_network_assistant",
                ceStatusPath = "/data/data/${HostCatalogRegistry.PKG_SECURITY_CENTER}/files/hyper_enhanced_sec_traffic_status.json",
                deStatusPath = "/data/user_de/0/${HostCatalogRegistry.PKG_SECURITY_CENTER}/files/hyper_enhanced_sec_traffic_status.json"
            )
        )

        // Scanner
        add(
            HealthProbeSpec(
                healthKey = HostCatalogRegistry.PKG_XIAOMI_SCANNER,
                unitId = "passkey_scanner",
                ceStatusPath = HookConfigKeys.hostCeStatusPath(HostCatalogRegistry.PKG_XIAOMI_SCANNER)
            )
        )

        // Contacts (Business hall ad block + Offline config)
        add(
            HealthProbeSpec(
                healthKey = HostCatalogRegistry.PKG_CONTACTS,
                unitId = "contacts_adblock",
                ceStatusPath = HookConfigKeys.hostCeStatusPath(HostCatalogRegistry.PKG_CONTACTS),
                deStatusPath = HookConfigKeys.hostDeStatusPath(HostCatalogRegistry.PKG_CONTACTS)
            )
        )
        add(
            HealthProbeSpec(
                healthKey = HostCatalogRegistry.KEY_CONTACTS_OFFLINE_HEALTH,
                unitId = "contacts_offline",
                ceStatusPath = "/data/data/${HostCatalogRegistry.PKG_CONTACTS}/files/hyper_enhanced_contacts_offline_status.json",
                deStatusPath = "/data/user_de/0/${HostCatalogRegistry.PKG_CONTACTS}/files/hyper_enhanced_contacts_offline_status.json"
            )
        )

        // IntentResolver & Scheme manager (system_server rule engine + panel UI status)
        add(
            HealthProbeSpec(
                healthKey = HostCatalogRegistry.KEY_INTENT_RESOLVER_SYSTEM_HEALTH,
                unitId = "intentresolver_system",
                ceStatusPath = "/data/system/hyper_enhanced/intentresolver_status.json"
            )
        )
        add(
            HealthProbeSpec(
                healthKey = HostCatalogRegistry.KEY_INTENT_RESOLVER_UI_HEALTH,
                unitId = "intentresolver_ui",
                ceStatusPath = HookConfigKeys.hostCeStatusPath(HostCatalogRegistry.PKG_INTENT_RESOLVER, "intentresolver_ui"),
                deStatusPath = HookConfigKeys.hostDeStatusPath(HostCatalogRegistry.PKG_INTENT_RESOLVER, "intentresolver_ui")
            )
        )

        if (!buildInfo.isFirstPartyOnly) {
            // Fanqie / CoolApk / Bilibili
            add(
                HealthProbeSpec(
                    healthKey = HostCatalogRegistry.PKG_FANQIE,
                    unitId = "fanqie_reader",
                    ceStatusPath = HookConfigKeys.hostCeStatusPath(HostCatalogRegistry.PKG_FANQIE)
                )
            )
            add(
                HealthProbeSpec(
                    healthKey = HostCatalogRegistry.PKG_COOLAPK,
                    unitId = "coolapk_purifier",
                    ceStatusPath = HookConfigKeys.hostCeStatusPath(HostCatalogRegistry.PKG_COOLAPK, "coolapk_purifier")
                )
            )
            add(
                HealthProbeSpec(
                    healthKey = HostCatalogRegistry.PKG_BILIBILI,
                    unitId = "bilibili_purifier",
                    ceStatusPath = HookConfigKeys.hostCeStatusPath(HostCatalogRegistry.PKG_BILIBILI, "bilibili_purifier")
                )
            )

            // SuperLyric 14 music apps
            for (musicPkg in HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGES) {
                add(
                    HealthProbeSpec(
                        healthKey = musicPkg,
                        unitId = "superlyric_music",
                        ceStatusPath = HookConfigKeys.hostCeStatusPath(musicPkg)
                    )
                )
            }
        }
    }

    private val probesByHealthKey: Map<String, HealthProbeSpec> = allHealthProbes.associateBy { it.healthKey }

    private val probesByPackage: Map<String, List<HealthProbeSpec>> = buildMap<String, MutableList<HealthProbeSpec>> {
        fun addProbe(pkg: String, key: String) {
            val probe = probesByHealthKey[key] ?: return
            getOrPut(pkg) { mutableListOf() }.add(probe)
        }
        addProbe(HostCatalogRegistry.PKG_SYSTEM, HostCatalogRegistry.PKG_SYSTEM)
        addProbe(HostCatalogRegistry.PKG_SYSTEM, HostCatalogRegistry.KEY_SUPERLYRIC_SYSTEM_HEALTH)
        addProbe(HostCatalogRegistry.PKG_SYSTEM, HostCatalogRegistry.KEY_SYSTEM_MEDIA_VOLUME_HEALTH)
        addProbe(HostCatalogRegistry.PKG_SYSTEM, HostCatalogRegistry.KEY_INTENT_RESOLVER_SYSTEM_HEALTH)
        addProbe(HostCatalogRegistry.PKG_INTENT_RESOLVER, HostCatalogRegistry.KEY_INTENT_RESOLVER_UI_HEALTH)
        addProbe(HostCatalogRegistry.PKG_SYSTEMUI, HostCatalogRegistry.KEY_SYSTEMUI_MEDIA_VOLUME_HEALTH)
        addProbe(HostCatalogRegistry.PKG_SYSTEMUI, HostCatalogRegistry.KEY_SYSTEMUI_ICONS_HEALTH)
        addProbe(HostCatalogRegistry.PKG_MIUI_HOME, HostCatalogRegistry.PKG_MIUI_HOME)
        addProbe(HostCatalogRegistry.PKG_CALENDAR, HostCatalogRegistry.PKG_CALENDAR)
        addProbe(HostCatalogRegistry.PKG_XIAOAI, HostCatalogRegistry.PKG_XIAOAI)
        addProbe(HostCatalogRegistry.PKG_DESKCLOCK, HostCatalogRegistry.PKG_DESKCLOCK)
        addProbe(HostCatalogRegistry.PKG_SETTINGS, HostCatalogRegistry.PKG_SETTINGS)
        addProbe(HostCatalogRegistry.PKG_SETTINGS, HostCatalogRegistry.KEY_SETTINGS_HEALTH)
        addProbe(HostCatalogRegistry.PKG_SECURITY_CENTER, HostCatalogRegistry.PKG_SECURITY_CENTER)
        addProbe(HostCatalogRegistry.PKG_SECURITY_CENTER, HostCatalogRegistry.KEY_SECURITY_CENTER_TRAFFIC_HEALTH)
        addProbe(HostCatalogRegistry.PKG_XIAOMI_SCANNER, HostCatalogRegistry.PKG_XIAOMI_SCANNER)
        addProbe(HostCatalogRegistry.PKG_CONTACTS, HostCatalogRegistry.PKG_CONTACTS)
        addProbe(HostCatalogRegistry.PKG_CONTACTS, HostCatalogRegistry.KEY_CONTACTS_OFFLINE_HEALTH)
        if (!buildInfo.isFirstPartyOnly) {
            addProbe(HostCatalogRegistry.PKG_FANQIE, HostCatalogRegistry.PKG_FANQIE)
            addProbe(HostCatalogRegistry.PKG_COOLAPK, HostCatalogRegistry.PKG_COOLAPK)
            addProbe(HostCatalogRegistry.PKG_BILIBILI, HostCatalogRegistry.PKG_BILIBILI)
            for (musicPkg in HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGES) {
                addProbe(musicPkg, musicPkg)
            }
        }
    }.mapValues { it.value.toList() }

    fun init(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        val app = context.applicationContext
        appContext = app

        // 1. Mount ring log buffer onto HyperLog
        HyperLog.addSink(ringLogBuffer)

        // 2. Initialize RootGateway and freeze the immutable least-privilege policy snapshot once
        RootGateway.init()
        if (!RootGateway.isPolicyFrozen()) {
            RootGateway.freezePolicy(buildRootPolicySnapshot())
        }

        // 3. Construct per-caller typed ports and wire into domain singletons
        val appPorts = GatewayBackedRootPorts.forCaller(CALLER_APP_SHELL)
        scopedDiagnosticsLogPort = appPorts
        systemlessBackendController = SystemlessBackendController(appPorts)
        hmaOssController = HmaOssController(appPorts)
        pifController = PifController(appPorts)
        val calendarPorts = GatewayBackedRootPorts.forCaller(CalendarFeatureManifest.CALLER_ID)
        val xiaoAiPorts = GatewayBackedRootPorts.forCaller(XiaoAiFeatureManifest.CALLER_ID)
        xiaoAiStoragePort = xiaoAiPorts
        val reminderPorts = GatewayBackedRootPorts.forCaller(ReminderFeatureManifest.CALLER_ID)
        val intentResolverPorts = GatewayBackedRootPorts.forCaller(IntentResolverFeatureManifest.CALLER_ID)

        CalendarImporter.setSelfPermissionPort(calendarPorts)
        CalendarIcsExporter.setSelfPermissionPort(calendarPorts)
        XiaoAiCourseImporter.setPorts(storagePort = xiaoAiPorts, broadcastPort = xiaoAiPorts)
        val xiaoAiExternalCourseSource = XiaoAiExternalCourseSource(storagePort = xiaoAiPorts)
        DeskClockAlarmSyncer.setPorts(contentPort = reminderPorts, broadcastPort = reminderPorts)
        DeskClockAlarmSyncer.setExternalCourseSource(
            source = xiaoAiExternalCourseSource,
            displayLabel = "超级小爱课表"
        )
        registeredSchemeScanner = RegisteredSchemeScannerDomain(
            context = app,
            resolverPort = intentResolverPorts,
            protectedSchemes = IntentResolverPrefs.PROTECTED_SYSTEM_SCHEMES
        )

        // 4. Construct local Android data sources and orchestrators
        reminderStore = ReminderStore(app)
        XiaoAiMcpForegroundService.setToolProviderFactory { ctx ->
            buildXiaoAiMcpToolProvider(ctx, xiaoAiExternalCourseSource)
        }
        prefsDataSource = SharedPrefsDataSource(
            context = app,
            onReminderSettingsChanged = { enabled, leadMinutes ->
                appScope.launch {
                    reminderStore.updateSettings(enabled, leadMinutes)
                    ClassReminderScheduler.rescheduleNext(app)
                }
            }
        )
        hostConfigOrchestrator = HostConfigOrchestrator(
            appContext = app,
            appScope = appScope,
            prefsDataSource = prefsDataSource,
            rootPorts = appPorts,
            syncTargetPackages = HostCatalogRegistry.syncTargetPackagesForBuild(buildInfo.isFirstPartyOnly),
            regularRestartPackages = HostCatalogRegistry.regularRestartPackagesForBuild(buildInfo.isFirstPartyOnly)
        )
        appIconCache = AndroidAppIconCache(app)
        musicAppScanner = AndroidMusicAppScanner(app)
        superLyricProbeSource = AndroidSuperLyricProbeSource(app)

        HyperLog.setLogLevelIndex(prefsDataSource.load().mainLogLevel)
        HyperLog.i(TAG, "AppCompositionRoot initialized (version=${buildInfo.versionName})")
    }

    fun buildRootPolicySnapshot(): RootPolicySnapshot {
        val shellDescriptor = RootPolicyDescriptor(
            callerId = CALLER_APP_SHELL,
            allowedHostPackages = HostCatalogRegistry.syncTargetPackagesForBuild(buildInfo.isFirstPartyOnly).toSet(),
            deConfigHostPackages = HostCatalogRegistry.DE_CONFIG_HOST_PACKAGES,
            forceStoppablePackages = HostCatalogRegistry.regularRestartPackagesForBuild(buildInfo.isFirstPartyOnly).toSet(),
            allowedSystemProps = setOf(
                EnvironmentProber.DEFAULT_PROP_HYPEROS_VERSION,
                EnvironmentProber.DEFAULT_PROP_RUST_ACTIVE,
                EnvironmentProber.DEFAULT_PROP_RUST_VERSION
            ),
            healthProbes = allHealthProbes
        )
        val grantCallers = buildSet {
            add(CALLER_APP_SHELL)
            if (CalendarFeatureManifest.REQUIRES_GRANT_SELF_PERMISSIONS) {
                add(CalendarFeatureManifest.CALLER_ID)
            }
        }
        return RootPolicySnapshot.fromDescriptors(
            descriptors = listOf(
                shellDescriptor,
                CalendarFeatureManifest.rootPolicy,
                XiaoAiFeatureManifest.rootPolicy,
                ReminderFeatureManifest.rootPolicy,
                IntentResolverFeatureManifest.rootPolicy
            ),
            systemConfigWriterCallers = setOf(CALLER_APP_SHELL),
            grantSelfPermissionCallers = grantCallers,
            restartSystemUiCallers = setOf(CALLER_APP_SHELL),
            rebootCallers = setOf(CALLER_APP_SHELL),
            healthScanCallers = setOf(CALLER_APP_SHELL),
            diagnosticsLogCallers = setOf(CALLER_APP_SHELL),
            packageResolverDumpCallers = setOf(IntentResolverFeatureManifest.CALLER_ID, CALLER_APP_SHELL),
            allowedLogcatTags = DiagnosticsLogWhitelist.ALLOWED_LOGCAT_TAGS,
            systemlessApiCallers = setOf(CALLER_APP_SHELL)
        )
    }

    internal fun createDebugCommandBackend(): DebugCommandBackend = AppDebugCommandBackend(this)

    fun readZygiskStatus(): ZygiskBackendStatus = ZygiskStatusProbe.readFromFile()

    fun exportRedactedConfigSnapshot(): String =
        LogRedactor.redact(HostConfigJsonCodec.buildHookConfigJson(prefsDataSource.load()))

    fun clearMainLogsWithAudit(
        source: DebugActionSource = DebugActionSource.UI_SETTINGS,
        reason: String? = null
    ) {
        ringLogBuffer.clearAndRecordAudit(
            source = source.label,
            reason = reason,
            tag = source.defaultTag
        )
    }

    suspend fun readScopedHostLogcat(
        tags: Set<String>,
        maxLines: Int = ScopedDiagnosticsLogPort.DEFAULT_MAX_LINES,
        minLevel: String = "I"
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        val result = scopedDiagnosticsLogPort.readScopedLogcat(
            tags = tags,
            maxLines = maxLines,
            minLevel = minLevel
        )
        if (result.isSuccess) {
            Result.success(result.stdout.map { LogRedactor.redactPayload(it, maxChars = 1024) })
        } else {
            val detail = result.outputText.ifBlank { "code=${result.code}" }
            Result.failure(
                IllegalStateException(
                    if (result.rejectedByPolicy) "-403 策略拒绝：$detail" else "抓取宿主 logcat 失败：$detail"
                )
            )
        }
    }

    suspend fun buildDiagnosticsBundle(
        format: DiagnosticsBundleFormat,
        lsposedActive: Boolean,
        lsposedScopes: Set<String>?,
        hostLogcatLines: List<String> = emptyList()
    ): String = withContext(Dispatchers.IO) {
        val raw = EnvironmentProber.probe(
            context = appContext,
            callerId = CALLER_APP_SHELL,
            hostScopes = allHostScopeSpecs,
            extraPackageNames = standaloneConflictPackages,
            lsposedActive = lsposedActive,
            lsposedScopes = lsposedScopes
        )
        val versions = raw.installedPackageVersions
        val conflicts = buildMap {
            for (pkg in standaloneConflictPackages) {
                val ver = versions[pkg].orEmpty()
                if (ver.isNotEmpty()) put(pkg, ver)
            }
        }
        val diagEnv = DiagnosticsEnvironmentSummary(
            androidVersion = raw.androidVersion,
            sdkInt = raw.sdkInt,
            hyperOsVersion = raw.hyperOsVersion,
            kernelSuRootGranted = raw.kernelSuRootGranted,
            lsposedActive = raw.lsposedActive,
            rustRuntimeActive = raw.rustRuntimeActive,
            rustRuntimeVersion = raw.rustRuntimeVersion,
            hyosSpawnerPresent = raw.hyosSpawnerPresent,
            installedPackageVersions = versions,
            lsposedScopes = raw.lsposedScopes,
            appVersionName = buildInfo.versionName,
            appVersionCode = buildInfo.versionCode,
            buildChannel = buildInfo.buildChannel,
            zygiskStatus = readZygiskStatus(),
            conflictModules = conflicts
        )
        val snapshot = diagnosticsCollector.buildSnapshot(
            environment = diagEnv,
            rawHealthJsonByKey = raw.rawHealthJsonByKey,
            hostScopes = allHostScopeSpecs,
            probesByPackage = probesByPackage,
            redactedConfigSnapshot = exportRedactedConfigSnapshot(),
            hostLogcatLines = hostLogcatLines
        )
        diagnosticsCollector.exportDiagnosticsBundle(snapshot, format)
    }

    fun clearAppIconCache() {
        if (initialized.get()) {
            appIconCache.clearCache()
        }
    }

    suspend fun probeEnvironmentAndDiagnostics(
        lsposedActive: Boolean,
        lsposedScopes: Set<String>?
    ): Pair<HostEnvironmentSnapshot, DiagnosticsViewSnapshot> = withContext(Dispatchers.IO) {
        val raw = EnvironmentProber.probe(
            context = appContext,
            callerId = CALLER_APP_SHELL,
            hostScopes = allHostScopeSpecs,
            extraPackageNames = standaloneConflictPackages,
            lsposedActive = lsposedActive,
            lsposedScopes = lsposedScopes
        )

        val scopeHealth = LinkedHashMap<String, Boolean>()
        val scopePartial = LinkedHashMap<String, Boolean>()
        val scopeErrors = LinkedHashMap<String, String>()
        for ((healthKey, rawJson) in raw.rawHealthJsonByKey) {
            val probe = probesByHealthKey[healthKey] ?: HealthProbeSpec(
                healthKey = healthKey,
                unitId = healthKey,
                ceStatusPath = HookConfigKeys.hostCeStatusPath(healthKey)
            )
            val report = HealthStatusAggregator.parseUnitReport(probe, healthKey, rawJson)
            when (report.state) {
                HookHealthState.OK -> scopeHealth[healthKey] = true
                HookHealthState.PARTIAL -> {
                    scopeHealth[healthKey] = true
                    scopePartial[healthKey] = true
                    report.error?.let { scopeErrors[healthKey] = it }
                }
                HookHealthState.FAILED -> {
                    scopeHealth[healthKey] = false
                    report.error?.let { scopeErrors[healthKey] = it }
                }
                HookHealthState.UNKNOWN -> Unit
            }
        }

        val versions = raw.installedPackageVersions
        val xiaoAiVer = versions[HostCatalogRegistry.PKG_XIAOAI].orEmpty()
        val calVer = versions[HostCatalogRegistry.PKG_CALENDAR].orEmpty()
        val clockVer = versions[HostCatalogRegistry.PKG_DESKCLOCK].orEmpty()
        val standalonePasskeyVer = versions[HostCatalogRegistry.PKG_PASSKEY_STANDALONE].orEmpty()
        val standaloneSuperLyricVer = versions[HostCatalogRegistry.PKG_SUPERLYRIC_STANDALONE].orEmpty()
        val standaloneHyperHelperVer = versions[HostCatalogRegistry.PKG_HYPERHELPER_STANDALONE].orEmpty()
        val fanqieVer = versions[HostCatalogRegistry.PKG_FANQIE].orEmpty()
        val standaloneFanqieVer = versions[HostCatalogRegistry.PKG_FANQIE_STANDALONE].orEmpty()
        val coolapkVer = versions[HostCatalogRegistry.PKG_COOLAPK].orEmpty()
        val standaloneCoolApkVer = versions[HostCatalogRegistry.PKG_COOLAPK_PURIFIER_STANDALONE].orEmpty()
        val bilibiliVer = versions[HostCatalogRegistry.PKG_BILIBILI].orEmpty()
        val standaloneBiliInnocentVer = versions[HostCatalogRegistry.PKG_BILIBILI_INNOCENT_LAB_STANDALONE].orEmpty()
        val standaloneFuckBiliVer = versions[HostCatalogRegistry.PKG_FUCKBILIADS_STANDALONE].orEmpty()
        val standaloneBiliRoamingVer = versions[HostCatalogRegistry.PKG_BILIROAMING_STANDALONE].orEmpty()
        val musicVersions = buildMap {
            for (pkg in HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGES) {
                val ver = versions[pkg].orEmpty()
                if (ver.isNotEmpty()) put(pkg, ver)
            }
        }

        val zygiskStatus = readZygiskStatus()
        val zygiskView = zygiskStatus.toViewModel()
        val envSnapshot = HostEnvironmentSnapshot(
            androidVersion = raw.androidVersion,
            sdkInt = raw.sdkInt,
            hyperOsVersion = raw.hyperOsVersion,
            kernelSuRootGranted = raw.kernelSuRootGranted,
            lsposedActive = raw.lsposedActive,
            xiaoAiInstalled = xiaoAiVer.isNotEmpty(),
            calendarInstalled = calVer.isNotEmpty(),
            deskClockInstalled = clockVer.isNotEmpty(),
            xiaoAiVersion = xiaoAiVer,
            calendarVersion = calVer,
            deskClockVersion = clockVer,
            settingsVersion = versions[HostCatalogRegistry.PKG_SETTINGS].orEmpty(),
            miuiHomeVersion = versions[HostCatalogRegistry.PKG_MIUI_HOME].orEmpty(),
            securityCenterVersion = versions[HostCatalogRegistry.PKG_SECURITY_CENTER].orEmpty(),
            scannerVersion = versions[HostCatalogRegistry.PKG_XIAOMI_SCANNER].orEmpty(),
            contactsVersion = versions[HostCatalogRegistry.PKG_CONTACTS].orEmpty(),
            intentResolverVersion = versions[HostCatalogRegistry.PKG_INTENT_RESOLVER].orEmpty(),
            standaloneHyperPasskeyInstalled = standalonePasskeyVer.isNotEmpty(),
            standaloneHyperPasskeyVersion = standalonePasskeyVer,
            standaloneSuperLyricInstalled = standaloneSuperLyricVer.isNotEmpty(),
            standaloneSuperLyricVersion = standaloneSuperLyricVer,
            standaloneHyperHelperInstalled = standaloneHyperHelperVer.isNotEmpty(),
            standaloneHyperHelperVersion = standaloneHyperHelperVer,
            fanqieInstalled = fanqieVer.isNotEmpty(),
            fanqieVersion = fanqieVer,
            standaloneFanqieHookInstalled = standaloneFanqieVer.isNotEmpty(),
            standaloneFanqieHookVersion = standaloneFanqieVer,
            coolapkInstalled = coolapkVer.isNotEmpty(),
            coolapkVersion = coolapkVer,
            standaloneCoolApkPurifierInstalled = standaloneCoolApkVer.isNotEmpty(),
            standaloneCoolApkPurifierVersion = standaloneCoolApkVer,
            bilibiliInstalled = bilibiliVer.isNotEmpty(),
            bilibiliVersion = bilibiliVer,
            standaloneBilibiliInnocentLabInstalled = standaloneBiliInnocentVer.isNotEmpty(),
            standaloneBilibiliInnocentLabVersion = standaloneBiliInnocentVer,
            standaloneFuckBiliAdsInstalled = standaloneFuckBiliVer.isNotEmpty(),
            standaloneFuckBiliAdsVersion = standaloneFuckBiliVer,
            standaloneBiliRoamingInstalled = standaloneBiliRoamingVer.isNotEmpty(),
            standaloneBiliRoamingVersion = standaloneBiliRoamingVer,
            installedSuperLyricMusicVersions = musicVersions,
            lsposedScopes = raw.lsposedScopes,
            scopeHookHealth = scopeHealth,
            scopeHookPartial = scopePartial,
            scopeHookErrors = scopeErrors,
            hyperOsRustRuntimeActive = raw.rustRuntimeActive,
            hyperOsRustRuntimeVersion = raw.rustRuntimeVersion,
            hyosSpawnerPresent = raw.hyosSpawnerPresent,
            zygiskStatus = zygiskView
        )

        val conflicts = buildMap {
            for (pkg in standaloneConflictPackages) {
                val ver = versions[pkg].orEmpty()
                if (ver.isNotEmpty()) put(pkg, ver)
            }
        }
        val redactedConfig = exportRedactedConfigSnapshot()
        val diagEnv = DiagnosticsEnvironmentSummary(
            androidVersion = raw.androidVersion,
            sdkInt = raw.sdkInt,
            hyperOsVersion = raw.hyperOsVersion,
            kernelSuRootGranted = raw.kernelSuRootGranted,
            lsposedActive = raw.lsposedActive,
            rustRuntimeActive = raw.rustRuntimeActive,
            rustRuntimeVersion = raw.rustRuntimeVersion,
            hyosSpawnerPresent = raw.hyosSpawnerPresent,
            installedPackageVersions = versions,
            lsposedScopes = raw.lsposedScopes,
            appVersionName = buildInfo.versionName,
            appVersionCode = buildInfo.versionCode,
            buildChannel = buildInfo.buildChannel,
            zygiskStatus = zygiskStatus,
            conflictModules = conflicts
        )
        val diagSnapshot = diagnosticsCollector.buildSnapshot(
            environment = diagEnv,
            rawHealthJsonByKey = raw.rawHealthJsonByKey,
            hostScopes = allHostScopeSpecs,
            probesByPackage = probesByPackage,
            redactedConfigSnapshot = redactedConfig
        )
        val redactedReport = diagnosticsCollector.exportRedactedReport(diagSnapshot)
        val bundleJson = diagnosticsCollector.exportDiagnosticsBundleJson(diagSnapshot)
        val bundleMd = diagnosticsCollector.exportDiagnosticsBundleMarkdown(diagSnapshot)
        val hostRows = diagSnapshot.hostHealth.map { host ->
            val unitViews = host.unitReports.map { unit ->
                val metrics = unit.performanceMetrics()
                UnitHealthDetailView(
                    unitId = unit.unitId,
                    healthKey = unit.healthKey,
                    state = unit.state,
                    timestampMs = unit.timestampMs,
                    initCostMs = metrics.initCostMs,
                    slowCalls = metrics.slowCalls,
                    circuitBroken = metrics.circuitBroken,
                    error = unit.error
                )
            }
            val maxInitCostMs = unitViews.mapNotNull { it.initCostMs }.maxOrNull()
            val totalSlow = unitViews.sumOf { it.slowCalls ?: 0 }.takeIf { sum -> sum > 0 || unitViews.any { it.slowCalls != null } }
            HostHealthRowView(
                packageName = host.packageName,
                displayName = HostCatalogRegistry.findHost(host.packageName)?.displayName ?: host.packageName,
                state = host.state,
                inScope = host.scopeRegistered,
                versionLabel = versions[host.packageName].orEmpty(),
                errors = host.errorMessages,
                initCostMs = maxInitCostMs,
                slowCalls = totalSlow,
                circuitBroken = host.hasCircuitBrokenUnit(),
                units = unitViews
            )
        }
        val missingScopes = diagSnapshot.hostHealth
            .filter { it.scopeMissing && (it.packageName == HostCatalogRegistry.PKG_SYSTEM || it.packageName == HostCatalogRegistry.PKG_SYSTEMUI || versions[it.packageName].orEmpty().isNotEmpty()) }
            .map { it.packageName }

        val diagView = DiagnosticsViewSnapshot(
            capturedAtMs = diagSnapshot.collectedAtMs,
            hostRows = hostRows,
            missingScopes = missingScopes,
            rootGranted = raw.kernelSuRootGranted,
            lsposedActive = raw.lsposedActive,
            rustRuntimeActive = raw.rustRuntimeActive,
            rustRuntimeVersion = raw.rustRuntimeVersion,
            auditEntries = diagSnapshot.recentRootAudits.map { audit ->
                AuditEntryView(
                    timestampMs = audit.timestampMs,
                    callerId = audit.callerId,
                    action = audit.actionName,
                    target = audit.level,
                    allowed = audit.allowed,
                    detail = buildString {
                        append("ok=${audit.success} code=${audit.exitCode} ${audit.durationMs}ms")
                        audit.rejectReason?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                    }
                )
            },
            logEntries = diagSnapshot.recentLogs.map { entry ->
                LogEntryView(
                    timestampMs = entry.timestampMs,
                    level = entry.level.name,
                    tag = entry.tag,
                    message = entry.message
                )
            },
            redactedReportText = redactedReport,
            zygiskStatus = zygiskView,
            conflictModules = conflicts,
            redactedConfigJson = redactedConfig,
            xiaoAiRouteTraces = readXiaoAiRouteTraces(limit = 20),
            redactedBundleJson = bundleJson,
            redactedBundleMarkdown = bundleMd
        )

        envSnapshot to diagView
    }

    // ==================== Bridge & Domain Facade for IcsImportActivity ====================

    suspend fun parseIcsUri(uri: Uri): Result<CourseScheduleModel> = withContext(Dispatchers.IO) {
        runCatching {
            val maxBytes = 5 * 1024 * 1024
            val declaredSize = resolveFileSize(uri)
            if (declaredSize != null && declaredSize > maxBytes) {
                error(".ics 文件超过 5 MB 限制")
            }
            val fileName = resolveDisplayName(uri)
                ?.removeSuffix(".ics")
                ?.removeSuffix(".ICS")
                ?.takeIf { it.isNotBlank() } ?: "导入课程表"
            val bytes = appContext.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(8192)
                val out = ByteArrayOutputStream()
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (read == 0) continue
                    total += read
                    if (total > maxBytes) error(".ics 文件超过 5 MB 限制")
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            } ?: error("无法读取所选 .ics 文件内容")
            val content = String(bytes, Charsets.UTF_8)
            CourseScheduleMapper.parseToSchedule(content, fallbackName = fileName)
        }
    }

    suspend fun executeImport(
        schedule: CourseScheduleModel,
        toCalendar: Boolean,
        toXiaoAi: Boolean,
        enableReminder: Boolean,
        leadMinutes: Int,
        dedupMode: ImportDedupMode,
        collectionColor: Int = CalendarPalette.DEFAULT_COLOR,
        targetExistingXiaoAiTable: Boolean = false
    ): CombinedImportSummary = withContext(Dispatchers.IO) {
        val calResult = if (toCalendar) {
            CalendarImporter.importSchedule(
                context = appContext,
                schedule = schedule,
                dedupMode = dedupMode,
                reminderMinutes = leadMinutes,
                collectionColor = collectionColor
            )
        } else null

        val xiaoAiResult = if (toXiaoAi) {
            XiaoAiCourseImporter.importSchedule(
                schedule = schedule,
                targetExistingTable = targetExistingXiaoAiTable
            )
        } else null

        reminderStore.mergeFromSchedule(
            schedule = schedule,
            dedupMode = dedupMode,
            enabled = enableReminder,
            leadMinutes = leadMinutes
        )
        if (enableReminder) {
            val smartCfg = reminderStore.loadSmartAlarmConfig()
            if (smartCfg.morningEnabled || smartCfg.noonEnabled) {
                try {
                    DeskClockAlarmSyncer.syncToDeskClock(appContext, forceManual = false)
                } catch (_: Throwable) {
                    // Best-effort auto-sync after schedule import
                }
            }
        }

        CombinedImportSummary(
            scheduleName = schedule.name,
            courseCount = schedule.courses.size,
            calendarResult = calResult?.toDisplayModel(),
            xiaoAiResult = xiaoAiResult?.toDisplayModel(schedule.name)
        )
    }

    suspend fun listManagedCollections(): List<CalendarCollectionItem> =
        CalendarImporter.listManagedCollections(appContext).map { it.toDisplayModel() }

    suspend fun listAllReadableCalendars(): List<CalendarAccountItem> =
        CalendarImporter.listAllReadableCalendars(appContext).map { it.toDisplayModel() }

    suspend fun deleteManagedCollection(calendarId: Long): Boolean =
        CalendarImporter.deleteCollection(appContext, calendarId)

    suspend fun importBuiltInPreset(preset: CalendarPresetItem): Pair<CalendarImportSummary, String> {
        val spec = CalendarPresetsCatalog.BUILT_IN_PRESETS.firstOrNull { it.key == preset.key }
            ?: CalendarPresetSpec(
                key = preset.key,
                title = preset.title,
                subtitle = preset.subtitle,
                badge = preset.badge,
                defaultColor = preset.defaultColor,
                onlineIcsUrl = preset.onlineIcsUrl
            )
        val (events, note) = CalendarPresetsCatalog.loadPresetEvents(spec, preferOnline = true)
        val res = CalendarImporter.importEventsAsCollection(
            context = appContext,
            collectionKey = spec.key,
            displayName = spec.title,
            colorInt = spec.defaultColor,
            events = events,
            reminderMinutes = 0,
            replaceExisting = true
        )
        return res.toDisplayModel() to note
    }

    suspend fun importOnlineSubscription(
        url: String,
        customName: String?,
        colorInt: Int
    ): Result<CalendarImportSummary> {
        return OnlineIcsFetcher.fetchEvents(url).map { (parsedName, events) ->
            val finalName = customName?.takeIf { it.isNotBlank() } ?: parsedName
            CalendarImporter.importEventsAsCollection(
                context = appContext,
                collectionKey = "sub_${url.trim().hashCode().toUInt()}",
                displayName = finalName,
                colorInt = colorInt,
                events = events,
                reminderMinutes = 0,
                replaceExisting = true
            ).toDisplayModel()
        }
    }

    suspend fun exportCalendarToUri(
        calendarId: Long,
        calendarName: String,
        outputUri: Uri
    ): Result<Int> = withContext(Dispatchers.IO) {
        val result = CalendarIcsExporter.exportCalendarToIcs(appContext, calendarId, calendarName)
            .mapCatching { (ics, count) ->
                appContext.contentResolver.openOutputStream(outputUri)?.use { out ->
                    out.write(ics.toByteArray(Charsets.UTF_8))
                    out.flush()
                } ?: error("无法写入目标导出文件")
                count
            }
        if (result.isFailure) {
            try {
                DocumentsContract.deleteDocument(appContext.contentResolver, outputUri)
            } catch (_: Throwable) {
                // Best-effort cleanup of empty SAF document on export failure
            }
        }
        result
    }

    fun loadSmartAlarmConfig(): SmartAlarmConfigModel = reminderStore.loadSmartAlarmConfig().toDisplayModel()

    fun saveSmartAlarmConfig(model: SmartAlarmConfigModel) {
        reminderStore.saveSmartAlarmConfig(model.toDomainModel())
    }

    suspend fun readXiaoAiRouteTraces(limit: Int = 20): List<XiaoAiRouteTraceEntry> = withContext(Dispatchers.IO) {
        if (!::xiaoAiStoragePort.isInitialized) return@withContext emptyList()
        runCatching {
            XiaoAiMusicRouteTraceReader.readRecentTraces(xiaoAiStoragePort, limit).map {
                XiaoAiRouteTraceEntry(
                    timestampMs = it.timestampMs,
                    channel = it.channel,
                    trackSummary = it.trackSummary,
                    targetPackage = it.targetPackage,
                    reason = it.reason
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun dryRunSmartAlarmsForDate(dateIso: String?): Result<AlarmDryRunResultView> = withContext(Dispatchers.IO) {
        val parsedDate = ClassReminderDryRunPlanner.parseTargetDate(dateIso)
        if (parsedDate.isFailure) {
            return@withContext Result.failure(
                IllegalArgumentException(parsedDate.exceptionOrNull()?.message ?: "非法日期格式：$dateIso")
            )
        }
        runCatching {
            val report = DeskClockAlarmSyncer.dryRunForDate(
                context = appContext,
                targetDate = parsedDate.getOrThrow()
            )
            AlarmDryRunResultView(
                targetDateIso = report.targetDateIso,
                morningSummary = report.morningSummary,
                noonSummary = report.noonSummary,
                countdownSummary = report.countdownSummary,
                warnings = report.warnings
            )
        }
    }

    suspend fun previewSmartAlarms(configOverride: SmartAlarmConfigModel? = null): SmartAlarmSyncSummary {
        return DeskClockAlarmSyncer.previewPlan(
            context = appContext,
            configOverride = configOverride?.toDomainModel()
        ).toDisplayModel()
    }

    suspend fun syncSmartAlarms(forceManual: Boolean = true): SmartAlarmSyncSummary {
        return DeskClockAlarmSyncer.syncToDeskClock(
            context = appContext,
            forceManual = forceManual
        ).toDisplayModel()
    }

    suspend fun disableAllSmartAlarms(): SmartAlarmSyncSummary {
        return DeskClockAlarmSyncer.disableAllManagedAlarms(appContext).toDisplayModel()
    }

    // ==================== Private helpers & domain <-> display mappers ====================

    private fun resolveDisplayName(uri: Uri): String? = runCatching {
        appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment

    private fun resolveFileSize(uri: Uri): Long? = runCatching {
        appContext.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
        }
    }.getOrNull()

    private fun CalendarCollectionInfo.toDisplayModel() = CalendarCollectionItem(
        calendarId = calendarId,
        collectionKey = collectionKey,
        displayName = displayName,
        color = color,
        eventCount = eventCount
    )

    private fun CalendarAccountInfo.toDisplayModel() = CalendarAccountItem(
        id = id,
        accountName = accountName,
        accountType = accountType,
        displayName = displayName,
        isPrimary = isPrimary,
        color = color,
        eventCount = eventCount,
        isManagedCollection = isManagedCollection
    )

    private fun CalendarImportResult.toDisplayModel() = CalendarImportSummary(
        success = success,
        calendarId = calendarId,
        calendarDisplayName = calendarDisplayName,
        insertedCount = insertedCount,
        replacedCount = replacedCount,
        reminderMinutes = reminderMinutes,
        errorMessage = errorMessage
    )

    private fun XiaoAiImportResult.toDisplayModel(tableName: String) = XiaoAiImportSummary(
        success = success,
        importedCount = courseCount,
        tableName = tableName,
        message = writtenPath,
        errorMessage = errorMessage
    )

    private fun SmartClassAlarmConfig.toDisplayModel() = SmartAlarmConfigModel(
        morningEnabled = morningEnabled,
        morningLeadMinutes = morningLeadMinutes,
        noonEnabled = noonEnabled,
        noonLeadMinutes = noonLeadMinutes,
        countdownEnabled = countdownEnabled,
        countdownLeadMinutes = countdownLeadMinutes,
        dismissedCountdownCourseId = dismissedCountdownCourseId,
        dismissedCountdownCourseIds = dismissedCountdownCourseIds,
        lastSyncedMorningDate = lastSyncedMorningDate,
        lastSyncedMorningTime = lastSyncedMorningTime,
        morningSuppressedDate = morningSuppressedDate,
        lastSyncedNoonDate = lastSyncedNoonDate,
        lastSyncedNoonTime = lastSyncedNoonTime,
        noonSuppressedDate = noonSuppressedDate,
        lastSyncSummary = lastSyncSummary,
        lastSyncEpochMillis = lastSyncEpochMillis
    )

    private fun SmartAlarmConfigModel.toDomainModel() = SmartClassAlarmConfig(
        morningEnabled = morningEnabled,
        morningLeadMinutes = morningLeadMinutes,
        noonEnabled = noonEnabled,
        noonLeadMinutes = noonLeadMinutes,
        countdownEnabled = countdownEnabled,
        countdownLeadMinutes = countdownLeadMinutes,
        dismissedCountdownCourseId = dismissedCountdownCourseId,
        dismissedCountdownCourseIds = dismissedCountdownCourseIds,
        lastSyncedMorningDate = lastSyncedMorningDate,
        lastSyncedMorningTime = lastSyncedMorningTime,
        morningSuppressedDate = morningSuppressedDate,
        lastSyncedNoonDate = lastSyncedNoonDate,
        lastSyncedNoonTime = lastSyncedNoonTime,
        noonSuppressedDate = noonSuppressedDate,
        lastSyncSummary = lastSyncSummary,
        lastSyncEpochMillis = lastSyncEpochMillis
    )

    private fun PlannedSlotAlarm.toDisplayModel() = SmartAlarmPlanItem(
        slot = when (slot) {
            AlarmSlot.MORNING -> AlarmSlotModel.MORNING
            AlarmSlot.NOON -> AlarmSlotModel.NOON
        },
        targetDateIso = targetDate.toString(),
        shouldEnable = shouldEnable,
        suppressedByUser = suppressedByUser,
        timeText = timeText,
        triggerEpochMillis = triggerEpochMillis,
        label = label,
        courseTitle = courseTitle,
        courseStartTimeText = courseStartTime?.format(HHMM_FMT),
        reason = reason
    )

    private fun CountdownEvaluation.toDisplayModel() = CountdownPreviewModel(
        shouldShow = shouldShow,
        active = active?.let {
            ActiveCountdownModel(
                courseId = it.courseId,
                title = it.title,
                location = it.location,
                teacher = it.teacher,
                startEpochMillis = it.startEpochMillis,
                startTimeText = it.startTimeText,
                remainingMinutes = it.remainingMinutes
            )
        },
        nextTriggerEpochMillis = nextTriggerEpochMillis,
        statusText = statusText
    )

    private fun ZygiskBackendStatus.toViewModel() = ZygiskStatusView(
        state = when (state) {
            ZygiskBackendState.NOT_INSTALLED -> ZygiskStatusModel.NOT_INSTALLED
            ZygiskBackendState.ACTIVE -> ZygiskStatusModel.ACTIVE
            ZygiskBackendState.VERSION_MISMATCH -> ZygiskStatusModel.VERSION_MISMATCH
            ZygiskBackendState.ERROR -> ZygiskStatusModel.ERROR
        },
        moduleVersion = moduleVersion,
        apiVersion = apiVersion,
        expectedApiVersion = expectedApiVersion,
        active = active,
        loadedTargets = loadedTargets,
        timestampMs = timestampMs,
        error = error
    )

    fun invalidateAppScanCaches() {
        if (initialized.get()) {
            registeredSchemeScanner.invalidateCache()
            musicAppScanner.clearCache()
        }
    }

    suspend fun scanRegisteredSchemes(forceRefresh: Boolean = false): List<RegisteredSchemeItem> {
        if (!initialized.get()) return emptyList()
        return registeredSchemeScanner.scanRegisteredSchemes(forceRefresh = forceRefresh).map { entry ->
            RegisteredSchemeItem(
                scheme = entry.scheme,
                isProtectedSystem = entry.isProtectedSystem,
                targets = entry.targets.map { t ->
                    RegisteredSchemeTarget(
                        packageName = t.packageName,
                        appLabel = t.appLabel,
                        activityName = t.activityName,
                        isSystemApp = t.isSystemApp
                    )
                }
            )
        }
    }

    suspend fun scanFilterableApps(forceRefresh: Boolean = false): List<FilterableAppItem> {
        if (!initialized.get()) return emptyList()
        return registeredSchemeScanner.scanFilterableApps(forceRefresh = forceRefresh).map { app ->
            FilterableAppItem(
                packageName = app.packageName,
                label = app.label,
                isSystemApp = app.isSystemApp
            )
        }
    }

    fun getXiaoAiMcpUiState(): XiaoAiMcpUiState {
        if (!initialized.get()) return XiaoAiMcpUiState()
        val token = XiaoAiMcpConfig.getOrCreateBearerToken(appContext)
        return XiaoAiMcpUiState(
            running = XiaoAiMcpForegroundService.isServiceRunning,
            endpointUrl = XiaoAiMcpConfig.endpointUrl(),
            maskedToken = XiaoAiMcpConfig.maskToken(token)
        )
    }

    fun setXiaoAiMcpServiceEnabled(enabled: Boolean) {
        if (!initialized.get()) return
        if (enabled) {
            XiaoAiMcpForegroundService.start(appContext)
        } else {
            XiaoAiMcpForegroundService.stop(appContext)
        }
    }

    fun buildXiaoAiMcpImportJson(): String {
        val token = XiaoAiMcpConfig.getOrCreateBearerToken(appContext)
        return XiaoAiMcpConfig.buildXiaoAiImportJson(token = token)
    }

    fun rotateXiaoAiMcpToken(): XiaoAiMcpUiState {
        val token = XiaoAiMcpConfig.rotateBearerToken(appContext)
        if (XiaoAiMcpForegroundService.isServiceRunning) {
            XiaoAiMcpForegroundService.stop(appContext)
            XiaoAiMcpForegroundService.start(appContext)
        }
        return XiaoAiMcpUiState(
            running = XiaoAiMcpForegroundService.isServiceRunning,
            endpointUrl = XiaoAiMcpConfig.endpointUrl(),
            maskedToken = XiaoAiMcpConfig.maskToken(token)
        )
    }

    suspend fun syncXiaoAiMcpToVoiceAssistViaRoot(): String = withContext(Dispatchers.IO) {
        if (!initialized.get()) return@withContext "同步失败：应用尚未初始化"
        val token = XiaoAiMcpConfig.getOrCreateBearerToken(appContext)
        val existingRes = xiaoAiStoragePort.readScopedFile(XiaoAiFeatureManifest.SLOT_MCP_SERVERS_JSON)
        val existing = if (existingRes.isSuccess && existingRes.stdout.isNotEmpty()) {
            existingRes.stdout.joinToString("\n")
        } else {
            null
        }
        val merged = XiaoAiMcpConfig.mergeIntoXiaoAiServersJson(
            existingJson = existing,
            token = token
        )
        val writeRes = xiaoAiStoragePort.writeScopedFile(
            slotId = XiaoAiFeatureManifest.SLOT_MCP_SERVERS_JSON,
            content = merged
        )
        if (writeRes.isSuccess) {
            "已通过 Root 写入小爱 MCP 配置，重启小爱后生效"
        } else {
            "Root 写入失败：${writeRes.stderr.joinToString(" ").ifBlank { "请检查 KernelSU 授权" }}"
        }
    }

    private fun buildXiaoAiMcpToolProvider(
        ctx: Context,
        courseSource: XiaoAiExternalCourseSource
    ): XiaoAiMcpToolProvider {
        val listApps: () -> List<McpMusicAppItem> = {
            val prefs = prefsDataSource.preferences.value
            XiaoAiMusicSourceScanner.scanEffectiveCustomMusicApps(
                context = ctx,
                includePackages = prefs.xiaoAiMusicIncludePackages,
                excludePackages = prefs.xiaoAiMusicExcludePackages
            ).map { app ->
                McpMusicAppItem(
                    packageName = app.packageName,
                    label = app.label,
                    versionName = app.versionName,
                    autoDetected = app.autoDetected
                )
            }
        }
        val zone = ZoneId.systemDefault()
        return object : XiaoAiMcpToolProvider {
            override fun listMusicApps(): List<McpMusicAppItem> = listApps()

            override fun playMusic(
                query: String,
                song: String,
                artist: String,
                targetPackage: String?
            ): McpMusicPlayOutcome = XiaoAiMcpLocalMusicDispatcher.play(
                context = ctx,
                targetPackage = targetPackage,
                query = query,
                song = song,
                artist = artist,
                availableApps = listApps
            )

            override fun resumeMusic(targetPackage: String?): McpMusicPlayOutcome =
                XiaoAiMcpLocalMusicDispatcher.resume(
                    context = ctx,
                    targetPackage = targetPackage,
                    availableApps = listApps
                )

            override suspend fun getScheduleForDay(dayOffset: Int): List<McpCourseItem> {
                val targetDate = LocalDate.now(zone).plusDays(dayOffset.toLong())
                val fromXiaoAi = runCatching {
                    courseSource.loadActiveCoursesForDates(listOf(targetDate))
                }.getOrDefault(emptyList())
                if (fromXiaoAi.isNotEmpty()) {
                    return fromXiaoAi.map { slot ->
                        McpCourseItem(
                            title = slot.name,
                            location = slot.location,
                            teacher = slot.teacher,
                            startTime = slot.startTime,
                            endTime = slot.endTime,
                            dayOfWeek = slot.dayOfWeek
                        )
                    }.sortedBy { it.startTime }
                }
                val startOfDay = targetDate.atStartOfDay(zone).toInstant().toEpochMilli()
                val endOfDay = targetDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                return reminderStore.load().items
                    .filter { it.startEpochMillis in startOfDay until endOfDay }
                    .sortedBy { it.startEpochMillis }
                    .map { item ->
                        McpCourseItem(
                            title = item.title,
                            location = item.location,
                            teacher = item.teacher,
                            startTime = Instant.ofEpochMilli(item.startEpochMillis).atZone(zone).toLocalTime().format(HHMM_FMT),
                            endTime = Instant.ofEpochMilli(item.endEpochMillis).atZone(zone).toLocalTime().format(HHMM_FMT),
                            dayOfWeek = item.dayOfWeek,
                            startEpochMillis = item.startEpochMillis,
                            endEpochMillis = item.endEpochMillis
                        )
                    }
            }

            override suspend fun getNextClass(): McpCourseItem? {
                val now = System.currentTimeMillis()
                val nowTime = LocalTime.now(zone)
                val todaySlots = getScheduleForDay(0)
                val upcomingToday = todaySlots.firstOrNull { item ->
                    if (item.endEpochMillis > 0L) {
                        item.endEpochMillis > now
                    } else {
                        runCatching { LocalTime.parse(item.endTime, HHMM_FMT) > nowTime }.getOrDefault(false)
                    }
                }
                if (upcomingToday != null) return upcomingToday
                return getScheduleForDay(1).firstOrNull()
            }

            override fun getAlarmStatus(): McpAlarmStatus {
                val cfg = reminderStore.loadSmartAlarmConfig()
                return McpAlarmStatus(
                    morningEnabled = cfg.morningEnabled,
                    morningLeadMinutes = cfg.morningLeadMinutes,
                    noonEnabled = cfg.noonEnabled,
                    noonLeadMinutes = cfg.noonLeadMinutes,
                    countdownEnabled = cfg.countdownEnabled,
                    countdownLeadMinutes = cfg.countdownLeadMinutes,
                    lastSyncedMorning = listOf(cfg.lastSyncedMorningDate, cfg.lastSyncedMorningTime)
                        .filter { it.isNotBlank() }.joinToString(" "),
                    lastSyncedNoon = listOf(cfg.lastSyncedNoonDate, cfg.lastSyncedNoonTime)
                        .filter { it.isNotBlank() }.joinToString(" "),
                    lastSyncSummary = cfg.lastSyncSummary
                )
            }

            override fun updateAlarmConfig(patch: McpAlarmPatch): McpAlarmStatus {
                val current = reminderStore.loadSmartAlarmConfig()
                val updated = current.copy(
                    morningEnabled = patch.morningEnabled ?: current.morningEnabled,
                    morningLeadMinutes = patch.morningLeadMinutes ?: current.morningLeadMinutes,
                    noonEnabled = patch.noonEnabled ?: current.noonEnabled,
                    noonLeadMinutes = patch.noonLeadMinutes ?: current.noonLeadMinutes,
                    countdownEnabled = patch.countdownEnabled ?: current.countdownEnabled,
                    countdownLeadMinutes = patch.countdownLeadMinutes ?: current.countdownLeadMinutes
                )
                reminderStore.saveSmartAlarmConfig(updated)
                try {
                    ctx.sendBroadcast(
                        Intent("com.hyper.enhanced.action.SYNC_SMART_ALARMS").setPackage(ctx.packageName)
                    )
                } catch (_: Throwable) {
                }
                return getAlarmStatus()
            }
        }
    }

    private fun SmartAlarmSyncResult.toDisplayModel() = SmartAlarmSyncSummary(
        success = success,
        sourceLabel = sourceLabel,
        tableName = tableName,
        morningPlan = plan.morning.toDisplayModel(),
        noonPlan = plan.noon.toDisplayModel(),
        nextRolloverEpochMillis = plan.nextRolloverEpochMillis,
        countdown = countdown.toDisplayModel(),
        config = config.toDisplayModel(),
        summaryMessage = summaryMessage,
        errorMessage = errorMessage
    )
}
