package com.hyper.enhanced.ui.shell.sections

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.api.HostEnvironmentSnapshot
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.api.SuperLyricApiAppItem
import com.hyper.enhanced.data.api.SuperLyricMusicAppSpec
import com.hyper.enhanced.data.api.SuperLyricProbeSnapshot
import com.hyper.enhanced.design.HyperCard
import com.hyper.enhanced.design.HyperCardSurfaceStyle
import com.hyper.enhanced.design.rememberHyperSemanticColors
import com.hyper.enhanced.design.motion.springPressClickable
import com.hyper.enhanced.design.HyperSwitchPreference
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import com.hyper.enhanced.ui.shell.shell.rememberShellAppIconBitmap
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ExpandLess
import top.yukonga.miuix.kmp.icon.symbol.ExpandMore1
import top.yukonga.miuix.kmp.icon.symbol.Music1
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val SuperLyricSmallTitleMargin = PaddingValues(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 0.dp)

fun LazyListScope.superLyricSystemDetailItems(
    env: HostEnvironmentSnapshot?,
    prefs: ModulePreferences,
    systemEnabled: Boolean,
    onProbeSuperLyric: suspend () -> SuperLyricProbeSnapshot,
    onUpdatePrefs: (ModulePreferences) -> Unit,
    onShowFeedback: (String, Boolean) -> Unit,
    onOpenDeveloperLogs: (String) -> Unit = {},
    isFirstPartyOnly: Boolean = false
) {
    val installedVersions = env?.installedSuperLyricMusicVersions.orEmpty()
    val uninstalledSpecs = if (isFirstPartyOnly) {
        emptyList()
    } else {
        HostCatalogRegistry.SUPERLYRIC_MUSIC_APPS.filter { it.packageName !in installedVersions }
    }

    if (env?.standaloneSuperLyricInstalled == true) {
        item(key = "superlyric_conflict_card") {
            val semantic = rememberHyperSemanticColors()
            HyperCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                insideMargin = PaddingValues(16.dp),
                style = HyperCardSurfaceStyle.Warning
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "检测到独立版 SuperLyric",
                        style = MiuixTheme.textStyles.headline2,
                        fontWeight = FontWeight.SemiBold,
                        color = semantic.warning.badgeText
                    )
                    Text(
                        text = "当前设备已安装 ${HostCatalogRegistry.PKG_SUPERLYRIC_STANDALONE}（${env.standaloneSuperLyricVersion}）。请先在 LSPosed 管理器中停用或卸载原版模块并冷重启，避免双 Hook 覆盖系统歌词服务。",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
            }
        }
    }

    item(key = "superlyric_core_title") {
        SmallTitle(text = "超级歌词服务与诊断", insideMargin = SuperLyricSmallTitleMargin)
    }

    item(key = "superlyric_core_card") {
        SuperLyricCoreServiceCard(
            env = env,
            prefs = prefs,
            superLyricEnabled = systemEnabled,
            onProbeSuperLyric = onProbeSuperLyric,
            onUpdatePrefs = onUpdatePrefs,
            onShowFeedback = onShowFeedback
        )
    }

    item(key = "superlyric_maint_title") {
        SmallTitle(text = "维护与诊断", insideMargin = SuperLyricSmallTitleMargin)
    }

    item(key = "superlyric_maint_card") {
        SuperLyricDeveloperLinkCard(
            dexKitCacheVersion = prefs.superLyricDexKitCacheVersion,
            onOpenDeveloperLogs = onOpenDeveloperLogs
        )
    }

    if (uninstalledSpecs.isNotEmpty()) {
        item(key = "superlyric_uninstalled_ref_card") {
            SuperLyricUninstalledReferenceCard(uninstalledSpecs = uninstalledSpecs)
        }
    }

    item(key = "superlyric_note_card") {
        HyperCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            insideMargin = PaddingValues(16.dp)
        ) {
            Text(
                text = if (isFirstPartyOnly) {
                    "整合自 HChenX/SuperLyric（GPL-3.0）与 SuperLyricApi（LGPL-2.1）。当前公开版仅保留 system_server 系统级超级歌词服务，未打包任何音乐播放器 Hook。"
                } else {
                    "整合自 HChenX/SuperLyric（GPL-3.0）与 SuperLyricApi（LGPL-2.1）。system_server 提供标准 super_lyric.v4 与 3.x 服务，HyperLyric 等第三方接收端无需修改即可直连。"
                },
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
    }
}

fun LazyListScope.superLyricMusicAppDetailItems(
    spec: SuperLyricMusicAppSpec,
    installedVersion: String,
    checked: Boolean,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    standaloneInstalled: Boolean,
    standaloneVersion: String,
    systemServiceActive: Boolean = true
) {
    if (!systemServiceActive) {
        item(key = "superlyric_system_inactive_card") {
            HyperCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                insideMargin = PaddingValues(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "系统歌词服务当前已停用",
                        style = MiuixTheme.textStyles.headline2,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.primary
                    )
                    Text(
                        text = "系统框架（system）中的超级歌词服务未开启，本应用提取的歌词将无法广播给接收端。可点击底部关联设置前往开启。",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
            }
        }
    }
    if (standaloneInstalled) {
        item(key = "superlyric_music_conflict_card") {
            HyperCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                insideMargin = PaddingValues(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "检测到独立版 SuperLyric",
                        style = MiuixTheme.textStyles.headline2,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.primary
                    )
                    Text(
                        text = "当前设备已安装 ${HostCatalogRegistry.PKG_SUPERLYRIC_STANDALONE}（$standaloneVersion）。请先在 LSPosed 管理器中停用或卸载原版模块并重启相关应用，避免重复 Hook。",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
            }
        }
    }

    item(key = "superlyric_music_switch_title") {
        SmallTitle(text = "超级歌词适配", insideMargin = SuperLyricSmallTitleMargin)
    }

    item(key = "superlyric_music_switch_card") {
        HyperCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            HyperSwitchPreference(
                title = "启用超级歌词适配",
                summary = "获取方式：${spec.acquireMode.label}（修改后重启${spec.displayName}生效）",
                checked = checked,
                enabled = enabled,
                onCheckedChange = onToggle
            )
        }
    }

    item(key = "superlyric_music_note_title") {
        SmallTitle(text = "说明", insideMargin = SuperLyricSmallTitleMargin)
    }

    item(key = "superlyric_music_note_card") {
        HyperCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            insideMargin = PaddingValues(16.dp)
        ) {
            Text(
                text = buildString {
                    append("目标包名：${spec.packageName}")
                    if (installedVersion.isNotBlank()) {
                        append("（$installedVersion）")
                    }
                    append("。提取到的歌词会通过系统框架（system）的 super_lyric.v4 / 3.x 服务广播给接收端应用。")
                },
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
    }
}

@Composable
private fun SuperLyricCoreServiceCard(
    env: HostEnvironmentSnapshot?,
    prefs: ModulePreferences,
    superLyricEnabled: Boolean,
    onProbeSuperLyric: suspend () -> SuperLyricProbeSnapshot,
    onUpdatePrefs: (ModulePreferences) -> Unit,
    onShowFeedback: (String, Boolean) -> Unit
) {
    val haptics = rememberHyperHaptics()
    val scope = rememberCoroutineScope()
    var probe by remember {
        mutableStateOf(
            SuperLyricProbeSnapshot(
                online = false,
                title = "检测歌词服务中",
                summary = "正在探测 super_lyric.v4 / 3.x Binder 状态"
            )
        )
    }
    var checking by remember { mutableStateOf(false) }

    LaunchedEffect(env, onProbeSuperLyric) {
        probe = onProbeSuperLyric()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HyperCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            HyperSwitchPreference(
                title = "系统歌词服务（system）",
                summary = "在 system_server 注册 super_lyric.v4 与 3.x 服务，供 HyperLyric 等接收端连接（修改后需冷重启）",
                checked = prefs.superLyricSystemServiceEnabled,
                enabled = superLyricEnabled,
                onCheckedChange = {
                    onUpdatePrefs(prefs.copy(superLyricSystemServiceEnabled = it))
                }
            )
            ArrowPreference(
                title = if (checking) "正在检测歌词服务" else probe.title,
                summary = probe.summary,
                onClick = {
                    if (checking) return@ArrowPreference
                    haptics.tap()
                    checking = true
                    scope.launch {
                        val result = onProbeSuperLyric()
                        probe = result
                        checking = false
                        onShowFeedback(result.title, !result.online)
                    }
                }
            )
        }

        if (probe.apiApps.isNotEmpty()) {
            SmallTitle(text = "API 生态应用", insideMargin = SuperLyricSmallTitleMargin)
            SuperLyricApiEcosystemCard(apps = probe.apiApps)
        }
    }
}

@Composable
private fun SuperLyricUninstalledReferenceCard(
    uninstalledSpecs: List<SuperLyricMusicAppSpec>
) {
    val haptics = rememberHyperHaptics()
    var expanded by remember { mutableStateOf(false) }
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f

    HyperCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 420f)),
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .springPressClickable(scaleDown = 0.985f) {
                        haptics.tap()
                        expanded = !expanded
                    }
                    .semantics(mergeDescendants = true) {
                        stateDescription = if (expanded) "已展开" else "已收起"
                    }
                    .padding(horizontal = 6.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "其余支持适配的音乐应用（未安装）· ${uninstalledSpecs.size}",
                    style = MiuixTheme.textStyles.footnote1,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
                Symbol(
                    symbol = if (expanded) MiuixIcons.Symbol.ExpandLess else MiuixIcons.Symbol.ExpandMore1,
                    contentDescription = if (expanded) "收起未安装应用列表" else "展开未安装应用列表",
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.size(16.dp)
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    uninstalledSpecs.forEach { spec ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Symbol(
                                    symbol = MiuixIcons.Symbol.Music1,
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = spec.displayName,
                                    style = MiuixTheme.textStyles.body2,
                                    fontWeight = FontWeight.Medium,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${spec.packageName} · ${spec.acquireMode.label}",
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SuperLyricApiEcosystemCard(apps: List<SuperLyricApiAppItem>) {
    HyperCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            apps.forEach { app ->
                val iconBitmap = rememberShellAppIconBitmap(app.packageName)
                val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (iconBitmap != null) {
                        Image(
                            bitmap = iconBitmap,
                            contentDescription = null,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Symbol(
                                symbol = MiuixIcons.Symbol.Music1,
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = app.label,
                            style = MiuixTheme.textStyles.body2,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = app.packageName,
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (app.apiVersion > 0) "API ${app.apiVersion}" else "API 原生",
                        style = MiuixTheme.textStyles.footnote2,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MiuixTheme.colorScheme.primary.copy(alpha = if (isDark) 0.18f else 0.10f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SuperLyricDeveloperLinkCard(
    dexKitCacheVersion: Int,
    onOpenDeveloperLogs: (String) -> Unit
) {
    val haptics = rememberHyperHaptics()
    HyperCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
    ) {
        ArrowPreference(
            title = "前往开发者选项管理日志与缓存",
            summary = "日志级别、宿主详细日志与 DexKit 分桶缓存（代际 $dexKitCacheVersion）已统一收口至开发者选项",
            onClick = {
                haptics.tap()
                onOpenDeveloperLogs("SuperLyric")
            }
        )
    }
}
