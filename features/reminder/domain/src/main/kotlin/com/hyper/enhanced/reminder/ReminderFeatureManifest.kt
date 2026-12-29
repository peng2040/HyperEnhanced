package com.hyper.enhanced.reminder

import com.hyper.enhanced.contract.ContentProviderRuleSpec
import com.hyper.enhanced.contract.FeatureManifest
import com.hyper.enhanced.contract.HealthProbeSpec
import com.hyper.enhanced.contract.HookConfigKeys
import com.hyper.enhanced.contract.HostScopeSpec
import com.hyper.enhanced.contract.RelatedGroupId
import com.hyper.enhanced.contract.RootBroadcastSpec
import com.hyper.enhanced.contract.RootPolicyDescriptor

/**
 * 智能课程闹钟与提醒业务域静态清单与最小权限 Root 策略声明。
 *
 * 严格零域间依赖：不声明任何小爱路径或槽位，小爱课表经由 `:core:contract` 的
 * `ExternalCourseSource` 端口由组装壳在启动期注入。
 */
object ReminderFeatureManifest {

    const val FEATURE_ID = "reminder"
    const val CALLER_ID = "feature_reminder"
    const val PKG_DESKCLOCK = "com.android.deskclock"

    const val RULE_DESKCLOCK_ALARM = "deskclock_alarm"
    const val DESKCLOCK_ALARM_AUTHORITY = "com.android.deskclock"
    const val DESKCLOCK_ALARM_PATH = "alarm"
    const val DESKCLOCK_ALARM_URI = "content://com.android.deskclock/alarm"

    const val EXTERNAL_ID_MORNING = 910401
    const val EXTERNAL_ID_NOON = 910402
    val MANAGED_EXTERNAL_IDS: Set<Int> = setOf(EXTERNAL_ID_MORNING, EXTERNAL_ID_NOON)

    const val BROADCAST_DESKCLOCK_ALARM_CHANGED = "deskclock_alarm_changed"
    const val ACTION_DESKCLOCK_ALARM_CHANGED = "miui.intent.action.ALARM_CHANGED"

    val ALLOWED_ALARM_COLUMNS: Set<String> = setOf(
        "hour",
        "minutes",
        "daysofweek",
        "alarmtime",
        "enabled",
        "vibrate",
        "message",
        "alert",
        "type",
        "deleteAfterUse",
        "skiptime",
        "external_id"
    )

    val ALLOWED_ALERT_URI_PREFIXES: List<String> = listOf(
        "content://settings/system/alarm_alert",
        "content://media/",
        "content://com.android.deskclock/"
    )

    val rootPolicy: RootPolicyDescriptor = RootPolicyDescriptor(
        callerId = CALLER_ID,
        allowedHostPackages = setOf(PKG_DESKCLOCK),
        forceStoppablePackages = setOf(PKG_DESKCLOCK),
        allowedBroadcasts = listOf(
            RootBroadcastSpec(
                broadcastId = BROADCAST_DESKCLOCK_ALARM_CHANGED,
                action = ACTION_DESKCLOCK_ALARM_CHANGED,
                targetPackage = PKG_DESKCLOCK
            )
        ),
        allowedContentRules = listOf(
            ContentProviderRuleSpec(
                ruleId = RULE_DESKCLOCK_ALARM,
                authority = DESKCLOCK_ALARM_AUTHORITY,
                path = DESKCLOCK_ALARM_PATH,
                uri = DESKCLOCK_ALARM_URI,
                allowQuery = true,
                allowUpsert = true,
                allowDelete = true,
                allowedColumns = ALLOWED_ALARM_COLUMNS,
                managedExternalIds = MANAGED_EXTERNAL_IDS
            )
        ),
        healthProbes = listOf(
            HealthProbeSpec(
                healthKey = PKG_DESKCLOCK,
                unitId = "deskclock",
                ceStatusPath = HookConfigKeys.hostCeStatusPath(PKG_DESKCLOCK)
            )
        ),
        allowedExternalIds = MANAGED_EXTERNAL_IDS
    )

    val manifest: FeatureManifest = FeatureManifest(
        id = FEATURE_ID,
        displayName = "智能课程闹钟与提醒",
        relatedGroupIds = setOf(RelatedGroupId.SCHEDULE),
        hostScopes = listOf(
            HostScopeSpec(
                packageName = PKG_DESKCLOCK,
                displayName = "小米时钟",
                deConfigSupported = false,
                forceStoppable = true
            )
        ),
        rootPolicy = rootPolicy
    )
}
