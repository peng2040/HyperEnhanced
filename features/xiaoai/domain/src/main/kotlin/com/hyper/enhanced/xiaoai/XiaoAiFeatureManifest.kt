package com.hyper.enhanced.xiaoai

import com.hyper.enhanced.contract.FeatureManifest
import com.hyper.enhanced.contract.HealthProbeSpec
import com.hyper.enhanced.contract.HookConfigKeys
import com.hyper.enhanced.contract.HostScopeSpec
import com.hyper.enhanced.contract.RelatedGroupId
import com.hyper.enhanced.contract.RootBroadcastSpec
import com.hyper.enhanced.contract.RootFileSlotSpec
import com.hyper.enhanced.contract.RootPolicyDescriptor

/**
 * 小爱业务域静态清单与最小权限 Root 策略声明。
 */
object XiaoAiFeatureManifest {

    const val FEATURE_ID = "xiaoai"
    const val CALLER_ID = "feature_xiaoai"
    const val PKG_XIAOAI = "com.miui.voiceassist"

    const val SLOT_INJECTED_COURSE = "xiaoai_injected_course"
    const val SLOT_PENDING_CLOUD_IMPORT = "xiaoai_pending_cloud_import"
    const val SLOT_COURSE_DATA_XML = "xiaoai_course_data_xml"
    const val SLOT_MUSIC_ROUTE_TRACE = "xiaoai_music_route_trace"
    const val SLOT_MCP_SERVERS_JSON = "xiaoai_mcp_servers_json"

    const val PATH_INJECTED_COURSE =
        "/data/data/com.miui.voiceassist/files/hyper_enhanced_course_bean.json"
    const val PATH_PENDING_CLOUD_IMPORT =
        "/data/data/com.miui.voiceassist/files/hyper_enhanced_pending_cloud_import.json"
    const val PATH_COURSE_DATA_XML =
        "/data/data/com.miui.voiceassist/shared_prefs/CourseData.xml"
    const val PATH_MUSIC_ROUTE_TRACE =
        "/data/data/com.miui.voiceassist/files/hyper_enhanced_xiaoai_music_trace.json"
    const val PATH_MCP_SERVERS_JSON =
        "/data/data/com.miui.voiceassist/files/mcp/mcp_servers.json"

    const val BROADCAST_UPDATE_COURSE_DATA = "xiaoai_update_course_data"
    const val BROADCAST_TIMETABLE_REFRESH = "xiaoai_timetable_refresh"
    const val BROADCAST_WIDGET_CONFIG_CHANGED = "xiaoai_widget_config_changed"

    const val ACTION_UPDATE_COURSE_DATA = "com.miui.data.action.UPDATE_COURSE_DATA"
    const val ACTION_TIMETABLE_REFRESH = "com.xiaomi.voiceassistant.timeTableWidget.refresh"
    const val ACTION_WIDGET_CONFIG_CHANGED =
        "com.miui.timetable.config.action.APPWIDGET_CONFIG_CHANGED"

    val rootPolicy: RootPolicyDescriptor = RootPolicyDescriptor(
        callerId = CALLER_ID,
        allowedHostPackages = setOf(PKG_XIAOAI),
        forceStoppablePackages = setOf(PKG_XIAOAI),
        allowedFileSlots = listOf(
            RootFileSlotSpec(
                slotId = SLOT_INJECTED_COURSE,
                targetPackage = PKG_XIAOAI,
                path = PATH_INJECTED_COURSE,
                allowWrite = true,
                allowRead = false,
                allowDelete = true,
                deviceProtected = false
            ),
            RootFileSlotSpec(
                slotId = SLOT_PENDING_CLOUD_IMPORT,
                targetPackage = PKG_XIAOAI,
                path = PATH_PENDING_CLOUD_IMPORT,
                allowWrite = true,
                allowRead = false,
                allowDelete = false,
                deviceProtected = false
            ),
            RootFileSlotSpec(
                slotId = SLOT_COURSE_DATA_XML,
                targetPackage = PKG_XIAOAI,
                path = PATH_COURSE_DATA_XML,
                allowWrite = false,
                allowRead = true,
                allowDelete = false,
                deviceProtected = false
            ),
            RootFileSlotSpec(
                slotId = SLOT_MUSIC_ROUTE_TRACE,
                targetPackage = PKG_XIAOAI,
                path = PATH_MUSIC_ROUTE_TRACE,
                allowWrite = false,
                allowRead = true,
                allowDelete = false,
                deviceProtected = false
            ),
            RootFileSlotSpec(
                slotId = SLOT_MCP_SERVERS_JSON,
                targetPackage = PKG_XIAOAI,
                path = PATH_MCP_SERVERS_JSON,
                allowWrite = true,
                allowRead = true,
                allowDelete = false,
                deviceProtected = false
            )
        ),
        allowedBroadcasts = listOf(
            RootBroadcastSpec(
                broadcastId = BROADCAST_UPDATE_COURSE_DATA,
                action = ACTION_UPDATE_COURSE_DATA,
                targetPackage = PKG_XIAOAI
            ),
            RootBroadcastSpec(
                broadcastId = BROADCAST_TIMETABLE_REFRESH,
                action = ACTION_TIMETABLE_REFRESH,
                targetPackage = PKG_XIAOAI
            ),
            RootBroadcastSpec(
                broadcastId = BROADCAST_WIDGET_CONFIG_CHANGED,
                action = ACTION_WIDGET_CONFIG_CHANGED,
                targetPackage = PKG_XIAOAI
            )
        ),
        healthProbes = listOf(
            HealthProbeSpec(
                healthKey = PKG_XIAOAI,
                unitId = FEATURE_ID,
                ceStatusPath = HookConfigKeys.hostCeStatusPath(PKG_XIAOAI)
            )
        )
    )

    val manifest: FeatureManifest = FeatureManifest(
        id = FEATURE_ID,
        displayName = "小爱同学增强",
        relatedGroupIds = setOf(RelatedGroupId.SCHEDULE),
        hostScopes = listOf(
            HostScopeSpec(
                packageName = PKG_XIAOAI,
                displayName = "小爱同学",
                deConfigSupported = false,
                forceStoppable = true
            )
        ),
        rootPolicy = rootPolicy
    )
}
