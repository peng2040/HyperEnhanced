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
    data object ThemeSettings : HyperRoute

    @Serializable
    data object XiaoAiMusicSources : HyperRoute

    @Serializable
    data class DeveloperOptions(
        val initialTag: String = "",
        val initialSection: Int = 0
    ) : HyperRoute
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
