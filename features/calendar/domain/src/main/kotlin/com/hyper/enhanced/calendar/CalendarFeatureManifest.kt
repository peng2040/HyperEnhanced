package com.hyper.enhanced.calendar

import com.hyper.enhanced.contract.FeatureManifest
import com.hyper.enhanced.contract.HostScopeSpec
import com.hyper.enhanced.contract.RelatedGroupId
import com.hyper.enhanced.contract.RootPolicyDescriptor

/**
 * 日历业务域静态清单与最小权限 Root 策略声明。
 *
 * 注意：该域仅申请自身权限授予（GrantSelfPermissions），不申请任何宿主文件、
 * 广播、ContentProvider 或强制停止权限。组装根构建 RootPolicySnapshot 时，
 * 应依据 [REQUIRES_GRANT_SELF_PERMISSIONS] 将 [CALLER_ID] 加入 `grantSelfPermissionCallers`。
 */
object CalendarFeatureManifest {

    const val FEATURE_ID = "calendar"
    const val CALLER_ID = "feature_calendar"
    const val PKG_CALENDAR = "com.android.calendar"
    const val REQUIRES_GRANT_SELF_PERMISSIONS = true

    val DEFAULT_SELF_PERMISSIONS: List<String> = listOf(
        "android.permission.READ_CALENDAR",
        "android.permission.WRITE_CALENDAR",
        "android.permission.POST_NOTIFICATIONS"
    )

    val DEFAULT_SELF_APP_OPS: Map<String, String> = mapOf(
        "SCHEDULE_EXACT_ALARM" to "allow"
    )

    val rootPolicy: RootPolicyDescriptor = RootPolicyDescriptor(
        callerId = CALLER_ID
    )

    val manifest: FeatureManifest = FeatureManifest(
        id = FEATURE_ID,
        displayName = "小米日历增强",
        relatedGroupIds = setOf(RelatedGroupId.SCHEDULE),
        hostScopes = listOf(
            HostScopeSpec(
                packageName = PKG_CALENDAR,
                displayName = "小米日历",
                deConfigSupported = false,
                forceStoppable = false
            )
        ),
        rootPolicy = rootPolicy
    )
}
