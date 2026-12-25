package com.hyper.enhanced.ui

import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hchen.superlyricapi.SuperLyric
import com.hyper.enhanced.data.ModulePreferences
import com.hyper.enhanced.root.EnvironmentStatus
import com.hyper.enhanced.superlyric.SuperLyricConstants
import com.hyper.enhanced.superlyric.SuperLyricMusicAppSpec
import com.hyper.enhanced.ui.motion.rememberHyperHaptics
import com.hyper.enhanced.ui.motion.springPressClickable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ExpandLess
import top.yukonga.miuix.kmp.icon.symbol.ExpandMore1
import top.yukonga.miuix.kmp.icon.symbol.Music1
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.Serializable

data class SuperLyricServiceProbe(
    val online: Boolean,
    val title: String,
    val summary: String
)

data class SuperLyricApiAppInfo(
    val packageName: String,
    val label: String,
    val apiVersion: Int
)

private val LOG_LEVEL_LABELS = listOf("Info", "Warn", "Error", "Debug")
private val SuperLyricSmallTitleMargin = PaddingValues(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 0.dp)

suspend fun probeSuperLyricService(): SuperLyricServiceProbe = withContext(Dispatchers.IO) {
    runCatching {
        val available = SuperLyric.isAvailable()
        if (!available) {
            return@runCatching SuperLyricServiceProbe(
                online = false,
                title = "歌词服务未就绪",
                summary = "请在 LSPosed 勾选 system 作用域并冷重启手机（点击重新检测）"
            )
        }
        val apiVersion = runCatching { SuperLyric.serverApiVersion() }.getOrDefault(0)
        val latest = runCatching { SuperLyric.receiver().latest() }.getOrNull()
        val lastStop = if (latest == null) {
            runCatching { SuperLyric.receiver().lastStop() }.getOrNull()
        } else null
        val sessionText = when {
            latest != null -> {
                val title = latest.lyric.title.ifBlank { "未知曲目" }
                val lines = latest.lyric.lineCount
                val pub = latest.publisher?.takeIf { it.isNotBlank() } ?: "未知源"
                "当前曲目：$title · $lines 行 · $pub"
            }
            lastStop != null -> "当前无在播歌词（上次会话已结束）"
            else -> "服务空闲 · 暂无曲目推送"
        }
        if (apiVersion > 0) {
            SuperLyricServiceProbe(
                online = true,
                title = "歌词服务在线 · API v$apiVersion",
                summary = "$sessionText（点击重新检测）"
            )
        } else {
            SuperLyricServiceProbe(
                online = true,
                title = "歌词服务在线 · 兼容 3.x",
                summary = "$sessionText（点击重新检测）"
            )
        }
    }.getOrElse { t ->
        SuperLyricServiceProbe(
            online = false,
            title = "状态探测异常",
            summary = t.message ?: t.javaClass.simpleName
        )
    }
}

suspend fun scanSuperLyricApiApps(
    pm: PackageManager,
    selfPackage: String
): List<SuperLyricApiAppInfo> = withContext(Dispatchers.IO) {
    runCatching {
        val packages = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        packages.mapNotNull { info ->
            val pkg = info.packageName
            if (pkg == selfPackage || pkg == SuperLyricConstants.PKG_STANDALONE) return@mapNotNull null
            val meta = info.metaData ?: return@mapNotNull null
            if (!readMetaBoolean(meta, "superlyricapi")) return@mapNotNull null
            val ver = readMetaInt(meta, "superlyricapi_version_code")
            val label = runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault(pkg)
            SuperLyricApiAppInfo(packageName = pkg, label = label, apiVersion = ver)
        }.sortedBy { it.label.lowercase() }
    }.getOrDefault(emptyList())
}

private fun readMetaBoolean(meta: Bundle, key: String): Boolean {
    val raw = rawMetaValue(meta, key) ?: return false
    return when (raw) {
        is Boolean -> raw
        is String -> raw.trim().equals("true", ignoreCase = true)
        is Number -> raw.toInt() != 0
        else -> false
    }
}

private fun readMetaInt(meta: Bundle, key: String): Int {
    val raw = rawMetaValue(meta, key) ?: return 0
    return when (raw) {
        is Number -> raw.toInt()
        is String -> raw.trim().toIntOrNull() ?: 0
        else -> 0
    }
}

@Suppress("DEPRECATION")
private fun rawMetaValue(meta: Bundle, key: String): Any? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        meta.getSerializable(key, Serializable::class.java)
    } else {
        meta.get(key)
    }

fun LazyListScope.superLyricSystemDetailItems(
    env: EnvironmentStatus?,
    prefs: ModulePreferences,
    systemEnabled: Boolean,
    apiApps: List<SuperLyricApiAppInfo>,
    onUpdatePrefs: (ModulePreferences) -> Unit,
    onShowFeedback: (String, Boolean) -> Unit
) {
    val installedVersions = env?.installedSuperLyricMusicVersions.orEmpty()
    val uninstalledSpecs = SuperLyricConstants.SUPPORTED_MUSIC_APPS.filter { it.packageName !in installedVersions }

    if (env?.standaloneSuperLyricInstalled == true) {
        item(key = "superlyric_conflict_card") {
            HyperCeilerCard(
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
                        text = "当前设备已安装 ${SuperLyricConstants.PKG_STANDALONE}（${env.standaloneSuperLyricVersion}）。请先在 LSPosed 管理器中停用或卸载原版模块并冷重启，避免双 Hook 覆盖系统歌词服务。",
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
            onUpdatePrefs = onUpdatePrefs,
            onShowFeedback = onShowFeedback
        )
    }

    if (apiApps.isNotEmpty()) {
        item(key = "superlyric_api_apps_title") {
            SmallTitle(text = "API 生态应用", insideMargin = SuperLyricSmallTitleMargin)
        }
        item(key = "superlyric_api_apps_card") {
            SuperLyricApiEcosystemCard(apps = apiApps)
        }
    }

    item(key = "superlyric_maint_title") {
        SmallTitle(text = "超级歌词维护与调试", insideMargin = SuperLyricSmallTitleMargin)
    }

    item(key = "superlyric_maint_card") {
        SuperLyricMaintenanceCard(
            prefs = prefs,
            onUpdatePrefs = onUpdatePrefs
        )
    }

    if (uninstalledSpecs.isNotEmpty()) {
        item(key = "superlyric_uninstalled_ref_card") {
            SuperLyricUninstalledReferenceCard(uninstalledSpecs = uninstalledSpecs)
        }
    }

    item(key = "superlyric_note_card") {
        HyperCeilerCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            insideMargin = PaddingValues(16.dp)
        ) {
            Text(
                text = "整合自 HChenX/SuperLyric（GPL-3.0）与 SuperLyricApi（LGPL-2.1）。system_server 提供标准 super_lyric.v4 与 3.x 服务，HyperLyric 等第三方接收端无需修改即可直连。",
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
            HyperCeilerCard(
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
            HyperCeilerCard(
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
                        text = "当前设备已安装 ${SuperLyricConstants.PKG_STANDALONE}（$standaloneVersion）。请先在 LSPosed 管理器中停用或卸载原版模块并重启相关应用，避免重复 Hook。",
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
        HyperCeilerCard(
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
        HyperCeilerCard(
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
    env: EnvironmentStatus?,
    prefs: ModulePreferences,
    superLyricEnabled: Boolean,
    onUpdatePrefs: (ModulePreferences) -> Unit,
    onShowFeedback: (String, Boolean) -> Unit
) {
    val haptics = rememberHyperHaptics()
    val scope = rememberCoroutineScope()
    var probe by remember {
        mutableStateOf(
            SuperLyricServiceProbe(
                online = false,
                title = "检测歌词服务中",
                summary = "正在探测 super_lyric.v4 / 3.x Binder 状态"
            )
        )
    }
    var checking by remember { mutableStateOf(false) }

    LaunchedEffect(env) {
        probe = probeSuperLyricService()
    }

    HyperCeilerCard(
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
                    val result = probeSuperLyricService()
                    probe = result
                    checking = false
                    onShowFeedback(result.title, !result.online)
                }
            }
        )
    }
}

@Composable
private fun SuperLyricUninstalledReferenceCard(
    uninstalledSpecs: List<SuperLyricMusicAppSpec>
) {
    val haptics = rememberHyperHaptics()
    var expanded by remember { mutableStateOf(false) }
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f

    HyperCeilerCard(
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
                    .clip(RoundedCornerShape(12.dp))
                    .springPressClickable(scaleDown = 0.985f) {
                        haptics.tap()
                        expanded = !expanded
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
private fun SuperLyricApiEcosystemCard(apps: List<SuperLyricApiAppInfo>) {
    HyperCeilerCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            apps.forEach { app ->
                val iconBitmap = rememberAppIconBitmap(app.packageName)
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
                            contentDescription = app.label,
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
                        fontSize = 11.sp,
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
private fun SuperLyricMaintenanceCard(
    prefs: ModulePreferences,
    onUpdatePrefs: (ModulePreferences) -> Unit
) {
    val haptics = rememberHyperHaptics()
    var showLogLevelDialog by remember { mutableStateOf(false) }
    val currentLevelLabel = LOG_LEVEL_LABELS.getOrElse(prefs.superLyricLogLevel) { "Info" }

    HyperCeilerCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
    ) {
        ArrowPreference(
            title = "日志等级",
            summary = "当前：$currentLevelLabel（Debug 构建默认输出全部日志）",
            onClick = {
                haptics.tap()
                showLogLevelDialog = true
            }
        )
        ArrowPreference(
            title = "清理 DexKit 缓存",
            summary = "当前版本 ${prefs.superLyricDexKitCacheVersion} · 下次启动音乐应用时自动重建",
            onClick = {
                haptics.confirm()
                val nextVer = prefs.superLyricDexKitCacheVersion + 1
                onUpdatePrefs(prefs.copy(superLyricDexKitCacheVersion = nextVer))
            }
        )
    }

    OverlayDialog(
        show = showLogLevelDialog,
        title = "选择日志等级",
        summary = "仅作用于 Release / 稳定版构建的宿主 Hook 日志过滤",
        onDismissRequest = { showLogLevelDialog = false }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LOG_LEVEL_LABELS.forEachIndexed { index, label ->
                val selected = index == prefs.superLyricLogLevel
                TextButton(
                    text = if (selected) "$label · 当前" else label,
                    colors = if (selected) ButtonDefaults.textButtonColorsPrimary() else ButtonDefaults.textButtonColors(),
                    onClick = {
                        haptics.tick()
                        showLogLevelDialog = false
                        if (!selected) {
                            onUpdatePrefs(prefs.copy(superLyricLogLevel = index))
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            TextButton(
                text = "取消",
                onClick = { showLogLevelDialog = false },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
