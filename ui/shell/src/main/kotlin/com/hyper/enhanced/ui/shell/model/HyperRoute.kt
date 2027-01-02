package com.hyper.enhanced.ui.shell.model

import com.hyper.enhanced.data.api.HostCatalogRegistry
import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.nav.core.NavBackStack
import top.yukonga.miuix.kmp.nav.core.NavKey

@Serializable
sealed interface HyperRoute : NavKey {
    @Serializable
    data object Main : HyperRoute

    @Serializable
    data class HostApp(val packageName: String) : HyperRoute

    @Serializable
    data class SystemFeature(val featureId: String) : HyperRoute

    @Serializable
    data object ThemeSettings : HyperRoute

    @Serializable
    data object SystemlessBackend : HyperRoute

    @Serializable
    data object FingerprintCalibration : HyperRoute

    @Serializable
    data object XiaoAiMusicSources : HyperRoute

    @Serializable
    data object SchemeManager : HyperRoute

    @Serializable
    data class IntentFilterApps(val mode: String) : HyperRoute

    @Serializable
    data object IntentPinnedApps : HyperRoute

    @Serializable
    data object SystemUiIconDetail : HyperRoute

    @Serializable
    data object SystemUiIconPosition : HyperRoute

    @Serializable
    data class DeveloperOptions(
        val initialTag: String = "",
        val initialSection: Int = 0
    ) : HyperRoute

    @Serializable
    data class HmaOssTemplateEditor(val templateName: String) : HyperRoute

    @Serializable
    data object HmaOssScopeManager : HyperRoute

    @Serializable
    data object PifEditor : HyperRoute
}

fun NavBackStack.pushUnique(route: HyperRoute) {
    if (route !in this) {
        add(route)
    }
}

fun NavBackStack.popSafe() {
    if (size > 1) {
        removeAt(lastIndex)
    }
}

fun NavBackStack.navigateToPackage(route: HyperRoute) {
    if (lastOrNull() == route) return
    if (route in this) {
        while (size > 1 && last() != route) {
            removeAt(lastIndex)
        }
    } else {
        add(route)
    }
}

data class RelatedSettingLink(
    val packageName: String,
    val title: String,
    val summary: String
)

data class RelatedFeatureLink(
    val route: HyperRoute,
    val title: String,
    val summary: String
)

fun buildRelatedFeatureLinks(
    featureId: String,
    installedMusicPackages: Set<String>,
    isFirstPartyOnly: Boolean = false
): List<RelatedFeatureLink> = when (featureId) {
    SystemFeatureIds.SYSTEM_UI_ICONS -> listOf(
        RelatedFeatureLink(
            route = HyperRoute.SystemFeature(SystemFeatureIds.SYSTEM_TWEAKS),
            title = "系统交互与微调",
            summary = "管理媒体音量阶数及控制中心同步步长"
        )
    )
    SystemFeatureIds.SYSTEM_TWEAKS -> listOf(
        RelatedFeatureLink(
            route = HyperRoute.SystemFeature(SystemFeatureIds.SYSTEM_UI_ICONS),
            title = "系统图标美化",
            summary = "调整状态栏图标、双排信号与自定义 Wi-Fi"
        ),
        RelatedFeatureLink(
            route = HyperRoute.SystemFeature(SystemFeatureIds.PASSKEY),
            title = "通行密钥增强",
            summary = "管理共享 system / settings 作用域的通行密钥修复"
        )
    )
    SystemFeatureIds.PASSKEY -> listOf(
        RelatedFeatureLink(
            route = HyperRoute.SystemFeature(SystemFeatureIds.SYSTEM_TWEAKS),
            title = "系统交互与微调",
            summary = "管理共享 system / settings 作用域的音量阶数与 Google 入口"
        ),
        RelatedFeatureLink(
            route = HyperRoute.SystemFeature(SystemFeatureIds.SYSTEM_PURIFY),
            title = "系统应用净化与恢复",
            summary = "管理手机管家网络助手与通讯录营业厅恢复"
        )
    )
    SystemFeatureIds.SYSTEM_PURIFY -> listOf(
        RelatedFeatureLink(
            route = HyperRoute.SystemFeature(SystemFeatureIds.SCHEDULE_REMINDER),
            title = "课程表与提醒联动",
            summary = "管理超级小爱课程表导入与课程提醒接管"
        ),
        RelatedFeatureLink(
            route = HyperRoute.SystemFeature(SystemFeatureIds.PASSKEY),
            title = "通行密钥增强",
            summary = "管理手机管家防重置与通行密钥修复"
        )
    )
    SystemFeatureIds.SCHEDULE_REMINDER -> listOf(
        RelatedFeatureLink(
            route = HyperRoute.SystemFeature(SystemFeatureIds.SYSTEM_PURIFY),
            title = "系统应用净化与恢复",
            summary = "管理超级小爱音乐播放源去广告与本地扩展"
        )
    )
    SystemFeatureIds.INTENT_RESOLVER -> listOf(
        RelatedFeatureLink(
            route = HyperRoute.SystemFeature(SystemFeatureIds.SYSTEM_TWEAKS),
            title = "系统交互与微调",
            summary = "其他系统框架与设置微调选项"
        )
    )
    SystemFeatureIds.SUPER_LYRIC -> {
        if (isFirstPartyOnly) emptyList()
        else HostCatalogRegistry.SUPERLYRIC_MUSIC_APPS
            .filter { it.packageName in installedMusicPackages }
            .sortedBy { it.displayName.lowercase() }
            .map { spec ->
                RelatedFeatureLink(
                    route = HyperRoute.HostApp(spec.packageName),
                    title = "${spec.displayName} · 超级歌词适配",
                    summary = "管理该音乐应用的歌词提取开关"
                )
            }
    }
    SystemFeatureIds.XIAOAI_MCP -> listOf(
        RelatedFeatureLink(
            route = HyperRoute.SystemFeature(SystemFeatureIds.SYSTEM_PURIFY),
            title = "系统应用净化与恢复",
            summary = "管理超级小爱音乐播放源去广告与本地扩展"
        ),
        RelatedFeatureLink(
            route = HyperRoute.SystemFeature(SystemFeatureIds.SCHEDULE_REMINDER),
            title = "课程表与提醒联动",
            summary = "管理超级小爱课程表导入与课程提醒接管"
        )
    )
    else -> emptyList()
}

fun buildRelatedSettings(
    currentPackage: String,
    installedMusicPackages: Set<String>,
    installedPackages: Set<String>? = null
): List<RelatedSettingLink> {
    val passkeyGroup = listOf(
        RelatedSettingLink(
            packageName = HostCatalogRegistry.PKG_SYSTEM,
            title = "系统框架 · 通行密钥修复",
            summary = "修复 RequestSession 混合扫码与 GMS 原生 CredMan 选择器"
        ),
        RelatedSettingLink(
            packageName = HostCatalogRegistry.PKG_SETTINGS,
            title = "系统设置 · 通行密钥入口",
            summary = "恢复通行密钥/自动填充设置项并修复第三方管理器开关"
        ),
        RelatedSettingLink(
            packageName = HostCatalogRegistry.PKG_SECURITY_CENTER,
            title = "手机管家 · 防重置保护",
            summary = "拦截开机或后台静默重置自动填充与凭据管理服务"
        ),
        RelatedSettingLink(
            packageName = HostCatalogRegistry.PKG_XIAOMI_SCANNER,
            title = "扫一扫 · 扫码放行",
            summary = "阻止小米扫一扫劫持 FIDO / Passkey 二维码"
        )
    )
    val scheduleGroup = listOf(
        RelatedSettingLink(
            packageName = HostCatalogRegistry.PKG_CALENDAR,
            title = "日历 · .ics 与合订集",
            summary = "导入/导出课表与预设日历合订集"
        ),
        RelatedSettingLink(
            packageName = HostCatalogRegistry.PKG_XIAOAI,
            title = "超级小爱 · 课表与提醒",
            summary = "教务导入复活、课程提醒入口与音乐播放源"
        ),
        RelatedSettingLink(
            packageName = HostCatalogRegistry.PKG_DESKCLOCK,
            title = "时钟 · 课表闹钟总控",
            summary = "早课/午休闹钟与实时上课倒计时总控入口"
        )
    )
    val links = LinkedHashMap<String, RelatedSettingLink>()
    fun addLink(link: RelatedSettingLink) {
        if (link.packageName == currentPackage || link.packageName in links) return
        if (installedPackages != null &&
            link.packageName != HostCatalogRegistry.PKG_SYSTEM &&
            link.packageName !in installedPackages
        ) {
            return
        }
        links[link.packageName] = link
    }
    if (passkeyGroup.any { it.packageName == currentPackage }) {
        passkeyGroup.forEach(::addLink)
    }
    if (scheduleGroup.any { it.packageName == currentPackage }) {
        scheduleGroup.forEach(::addLink)
    }
    if (currentPackage == HostCatalogRegistry.PKG_CONTACTS) {
        addLink(
            RelatedSettingLink(
                packageName = HostCatalogRegistry.PKG_SECURITY_CENTER,
                title = "手机管家 · 网络助手恢复",
                summary = "联动解除网络助手服务下线限制并恢复控制中心剩余流量显示"
            )
        )
    } else if (currentPackage == HostCatalogRegistry.PKG_SECURITY_CENTER) {
        addLink(
            RelatedSettingLink(
                packageName = HostCatalogRegistry.PKG_CONTACTS,
                title = "通讯录与拨号 · 营业厅离线恢复",
                summary = "联动屏蔽营业厅顶部红色下线提示并恢复套餐/余额显示"
            )
        )
    }
    if (currentPackage == HostCatalogRegistry.PKG_SYSTEM) {
        HostCatalogRegistry.SUPERLYRIC_MUSIC_APPS
            .filter { it.packageName in installedMusicPackages }
            .sortedBy { it.displayName.lowercase() }
            .forEach { spec ->
                addLink(
                    RelatedSettingLink(
                        packageName = spec.packageName,
                        title = "${spec.displayName} · 超级歌词适配",
                        summary = "管理该音乐应用的歌词提取开关"
                    )
                )
            }
    } else if (currentPackage in HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGE_SET) {
        addLink(
            RelatedSettingLink(
                packageName = HostCatalogRegistry.PKG_SYSTEM,
                title = "系统框架 · 超级歌词服务",
                summary = "管理 super_lyric.v4 / 3.x 服务、生态探测与调试选项"
            )
        )
    }
    return links.values.toList()
}
