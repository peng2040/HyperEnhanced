package com.hyper.enhanced.ui.shell.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyper.enhanced.design.DesignResources
import com.hyper.enhanced.design.HyperCeilerCard
import com.hyper.enhanced.design.motion.HyperMotion
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.BookCourseSchedule
import top.yukonga.miuix.kmp.icon.symbol.Document
import top.yukonga.miuix.kmp.icon.symbol.Power
import top.yukonga.miuix.kmp.icon.symbol.PrivacySecurity
import top.yukonga.miuix.kmp.icon.symbol.SecurityStatus
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

enum class LegalDocumentType(
    val title: String,
    val subtitle: String
) {
    USER_AGREEMENT(
        title = "用户协议",
        subtitle = "使用条款与免责声明"
    ),
    PRIVACY_POLICY(
        title = "隐私协议",
        subtitle = "本地运行与零数据收集声明"
    )
}

private data class LegalSection(
    val heading: String,
    val body: String
)

private val USER_AGREEMENT_SECTIONS = listOf(
    LegalSection(
        heading = "一、软件性质与开源许可",
        body = "HyperEnhanced 是一款面向 HyperOS 4 的免费开源系统增强模块，整合自多个社区开源项目（详见「关于 → 开源协议」），并遵循 GPL-3.0 / AGPL-3.0 协议分发。严禁将本软件用于任何未经授权的商业倒卖、打包收费或违法违规用途。"
    ),
    LegalSection(
        heading = "二、环境依赖与风险提示",
        body = "本模块依赖 KernelSU Root 权限与 LSPosed 框架作用域运行。系统级增强、进程强停、冷重启以及系统框架（system）Hook 均属于高权限操作，可能因系统版本差异导致宿主应用异常或功能失效。请在操作前确认已了解风险并做好重要数据备份。"
    ),
    LegalSection(
        heading = "三、用户责任与无侵入原则",
        body = "您在使用过程中应遵守所在地区法律法规及目标应用服务条款。模块默认遵循三层开关门禁：关闭任意总开关或子开关后，对应 Hook 不会注册或生效；涉及日历、闹钟与课表的操作均采用独立标识，但请仍以设备实际表现为准。"
    ),
    LegalSection(
        heading = "四、免责声明与协议更新",
        body = "本软件按「现状」提供，不作任何明示或默示担保。因使用或无法使用本软件所产生的直接或间接损失（包括但不限于数据丢失、系统异常或账号风控），作者与贡献者不承担赔偿责任。随功能迭代更新本协议后，继续使用即视为同意最新条款。"
    )
)

private val PRIVACY_POLICY_SECTIONS = listOf(
    LegalSection(
        heading = "一、纯本地运行与零数据收集",
        body = "HyperEnhanced 无内嵌广告、无埋点统计 SDK、无第三方云端账号系统，不会向开发者或任何无关服务器收集、上传或出售您的个人信息、课程表内容、日历日程、设备标识或系统日志。"
    ),
    LegalSection(
        heading = "二、权限与文件访问说明",
        body = "文件导入导出全程通过 Android 系统原生 SAF Picker API 由您手动选择目标文件或保存路径，模块不申请所有文件访问权限（MANAGE_EXTERNAL_STORAGE）。日历读写、通知与精准闹钟权限仅用于实现日程合订集管理、智能起床闹钟与上课倒计时。"
    ),
    LegalSection(
        heading = "三、Root 权限使用边界",
        body = "获取 KernelSU Root 权限后，模块仅将其用于以下明确用途：读取环境与 Hook 健康状态文件、将开关配置同步至已勾选的宿主私有目录、按您指令静默补齐必要系统权限，以及在您二次确认后执行受控的作用域进程重启或冷重启。"
    ),
    LegalSection(
        heading = "四、网络请求触发场景",
        body = "本应用默认完全离线运行，仅在以下由您主动发起的场景才会产生网络请求：拉取在线 .ics 日历订阅地址、获取中国法定节假日等在线预设源，或在您触发小爱课程表导入时复用本机已登录态直连小米官方课表接口。"
    )
)

@Composable
fun LegalDocumentDialog(
    docType: LegalDocumentType?,
    onDismiss: () -> Unit
) {
    val sections = when (docType) {
        LegalDocumentType.USER_AGREEMENT -> USER_AGREEMENT_SECTIONS
        LegalDocumentType.PRIVACY_POLICY -> PRIVACY_POLICY_SECTIONS
        null -> emptyList()
    }
    OverlayDialog(
        show = docType != null,
        title = docType?.title.orEmpty(),
        summary = docType?.subtitle.orEmpty(),
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                sections.forEach { section ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = section.heading,
                            style = MiuixTheme.textStyles.headline2,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onSurface
                        )
                        Text(
                            text = section.body,
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                }
            }
            TextButton(
                text = "我知道了",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private data class GuidePageTip(
    val title: String,
    val body: String
)

private data class GuidePageData(
    val symbol: VariableSymbol,
    val title: String,
    val subtitle: String,
    val tips: List<GuidePageTip>
)

private val GUIDE_PAGES = listOf(
    GuidePageData(
        symbol = MiuixIcons.Symbol.SecurityStatus,
        title = "环境与作用域准备",
        subtitle = "只需一次性配置 Root 与作用域，即可开启完整增强体验",
        tips = listOf(
            GuidePageTip(
                title = "KernelSU 授权",
                body = "在 KernelSU 管理器中授予 HyperEnhanced Root 权限，用于同步宿主开关配置、静默补权与受控重启。"
            ),
            GuidePageTip(
                title = "勾选 LSPosed 作用域",
                body = "按需勾选日历、超级小爱、时钟以及通行密钥增强涉及的系统框架与 3 个系统应用作用域。"
            ),
            GuidePageTip(
                title = "零存储权限补齐",
                body = "可直接在下方一键补齐日历读写、通知与精准闹钟权限，后续也可随时在设置页右上角重新补齐。"
            )
        )
    ),
    GuidePageData(
        symbol = MiuixIcons.Symbol.Power,
        title = "主页交互与电源菜单",
        subtitle = "所有开关与状态一目了然，减少多余点击与误触",
        tips = listOf(
            GuidePageTip(
                title = "Hero 卡片双热区",
                body = "点击左侧文字区域可检查并刷新 ROOT 与 LSPosed 状态；点击右侧大圆勾区域可直接切换模块全局总开关。"
            ),
            GuidePageTip(
                title = "三态状态胶囊",
                body = "应用列表右侧胶囊仅显示比例数字：绿色表示启用且正常，灰色表示已关闭，红色表示作用域未勾选或 Hook 失效。"
            ),
            GuidePageTip(
                title = "右上角电源菜单",
                body = "提供重启常规作用域、重启 SystemUI 与冷重启三级操作，全部附带二次确认；系统框架变更后请使用冷重启。"
            )
        )
    ),
    GuidePageData(
        symbol = MiuixIcons.Symbol.BookCourseSchedule,
        title = "原生融入系统应用",
        subtitle = "增强入口直接嵌入目标应用设置页，保持克制与纯净",
        tips = listOf(
            GuidePageTip(
                title = "日历与课表互通",
                body = "支持系统级 .ics 文件打开方式、独立子日历合订集、内置节假日预设及小爱云端课表同步。"
            ),
            GuidePageTip(
                title = "智能闹钟与倒计时",
                body = "自动读取当前课表联动小米时钟早课/午休起床闹钟，并可随时在闹钟列表、小爱与通知栏一键关闭。"
            ),
            GuidePageTip(
                title = "三层严格门禁",
                body = "关闭全局总开关、应用总开关或任一子开关后，对应 Hook 会跳过注册与执行，彻底做到按需生效。"
            )
        )
    )
)

@Composable
fun OnboardingFlowScreen(
    requireLegalAgreement: Boolean,
    onGrantPermissionsRoot: () -> Unit,
    onExitApp: () -> Unit,
    onAcceptLegal: () -> Unit,
    onCompleteOnboarding: () -> Unit
) {
    val haptics = rememberHyperHaptics()
    var acceptedInSession by rememberSaveable { mutableStateOf(!requireLegalAgreement) }
    var agreed by rememberSaveable { mutableStateOf(false) }
    var activeLegalDoc by remember { mutableStateOf<LegalDocumentType?>(null) }

    val showLegalGate = requireLegalAgreement && !acceptedInSession

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        AnimatedContent(
            targetState = showLegalGate,
            transitionSpec = {
                if (!targetState) {
                    (slideInHorizontally(HyperMotion.SpatialSpring) { it / 4 } + fadeIn(tween(220)))
                        .togetherWith(slideOutHorizontally(HyperMotion.SpatialSpring) { -it / 5 } + fadeOut(tween(180)))
                } else {
                    fadeIn(tween(200)).togetherWith(fadeOut(tween(160)))
                }
            },
            label = "onboardingStage"
        ) { inLegalGate ->
            if (inLegalGate) {
                BackHandler(enabled = activeLegalDoc == null) {
                    onExitApp()
                }
                LegalGateContent(
                    agreed = agreed,
                    onToggleAgreed = {
                        haptics.tick()
                        agreed = !agreed
                    },
                    onOpenDoc = { doc ->
                        haptics.tap()
                        activeLegalDoc = doc
                    },
                    onExitApp = {
                        haptics.tap()
                        onExitApp()
                    },
                    onAcceptAndContinue = {
                        haptics.confirm()
                        acceptedInSession = true
                        onAcceptLegal()
                    }
                )
            } else {
                GuidePagerContent(
                    allowBackToClose = !requireLegalAgreement,
                    onGrantPermissionsRoot = onGrantPermissionsRoot,
                    onSkipOrFinish = {
                        haptics.confirm()
                        onCompleteOnboarding()
                    }
                )
            }
        }

        LegalDocumentDialog(
            docType = activeLegalDoc,
            onDismiss = { activeLegalDoc = null }
        )
    }
}

@Composable
private fun LegalGateContent(
    agreed: Boolean,
    onToggleAgreed: () -> Unit,
    onOpenDoc: (LegalDocumentType) -> Unit,
    onExitApp: () -> Unit,
    onAcceptAndContinue: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(modifier = Modifier.height(18.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(RoundedCornerShape(22.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = DesignResources.DrawableLauncherBackground),
                        contentDescription = null,
                        modifier = Modifier.matchParentSize()
                    )
                    Image(
                        painter = painterResource(id = DesignResources.DrawableLauncherForeground),
                        contentDescription = "HyperEnhanced 图标",
                        modifier = Modifier.size(114.dp)
                    )
                }
                Text(
                    text = "欢迎使用 HyperEnhanced",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = MiuixTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "开始前，请先阅读并同意用户协议与隐私协议",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            HyperCeilerCard(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    PrincipleRow(
                        symbol = MiuixIcons.Symbol.PrivacySecurity,
                        title = "纯本地运行 · 零数据收集",
                        summary = "无广告无统计，不上传日程、课表或任何设备信息"
                    )
                    PrincipleRow(
                        symbol = MiuixIcons.Symbol.SecurityStatus,
                        title = "高权限操作透明可控",
                        summary = "Root 仅用于配置同步、静默补权与受控作用域重启"
                    )
                    PrincipleRow(
                        symbol = MiuixIcons.Symbol.Document,
                        title = "零存储权限 · 开源免费",
                        summary = "文件读写全程走系统 Picker API，代码基于 GPL-3.0 / AGPL-3.0"
                    )
                }
            }

            HyperCeilerCard(modifier = Modifier.fillMaxWidth()) {
                ArrowPreference(
                    title = LegalDocumentType.USER_AGREEMENT.title,
                    summary = LegalDocumentType.USER_AGREEMENT.subtitle,
                    onClick = { onOpenDoc(LegalDocumentType.USER_AGREEMENT) }
                )
                ArrowPreference(
                    title = LegalDocumentType.PRIVACY_POLICY.title,
                    summary = LegalDocumentType.PRIVACY_POLICY.subtitle,
                    onClick = { onOpenDoc(LegalDocumentType.PRIVACY_POLICY) }
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onToggleAgreed)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Checkbox(
                    state = if (agreed) ToggleableState.On else ToggleableState.Off,
                    onClick = onToggleAgreed
                )
                Text(
                    text = "我已阅读并同意《用户协议》与《隐私协议》",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurface
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    text = "退出应用",
                    onClick = onExitApp,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = "同意并继续",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    enabled = agreed,
                    onClick = onAcceptAndContinue,
                    modifier = Modifier.weight(1.3f)
                )
            }
        }
    }
}

@Composable
private fun PrincipleRow(
    symbol: VariableSymbol,
    title: String,
    summary: String
) {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)),
            contentAlignment = Alignment.Center
        ) {
            Symbol(
                symbol = symbol,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.primary,
                modifier = Modifier.size(19.dp)
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MiuixTheme.textStyles.body2,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface
            )
            Text(
                text = summary,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
    }
}

@Composable
private fun GuidePagerContent(
    allowBackToClose: Boolean,
    onGrantPermissionsRoot: () -> Unit,
    onSkipOrFinish: () -> Unit
) {
    val haptics = rememberHyperHaptics()
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { GUIDE_PAGES.size })
    val isLastPage = pagerState.currentPage == GUIDE_PAGES.lastIndex

    BackHandler(enabled = pagerState.currentPage > 0 || allowBackToClose) {
        if (pagerState.currentPage > 0) {
            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
        } else {
            onSkipOrFinish()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "跳过",
                style = MiuixTheme.textStyles.body2,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onSkipOrFinish)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) { pageIdx ->
            val page = GUIDE_PAGES[pageIdx]
            val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            if (isDark) MiuixTheme.colorScheme.primary.copy(alpha = 0.18f)
                            else MiuixTheme.colorScheme.primary.copy(alpha = 0.12f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Symbol(
                        symbol = page.symbol,
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Text(
                    text = page.title,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    color = MiuixTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = page.subtitle,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                HyperCeilerCard(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        page.tips.forEachIndexed { idx, tip ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MiuixTheme.colorScheme.primary
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = tip.title,
                                        style = MiuixTheme.textStyles.body2,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = tip.body,
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    )
                                }
                            }
                        }
                    }
                }

                if (pageIdx == 0) {
                    TextButton(
                        text = "一键补齐系统权限",
                        onClick = onGrantPermissionsRoot,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(GUIDE_PAGES.size) { idx ->
                    val selected = idx == pagerState.currentPage
                    val dotWidth by animateDpAsState(
                        targetValue = if (selected) 20.dp else 7.dp,
                        animationSpec = spring(dampingRatio = 0.82f, stiffness = 500f),
                        label = "guideDotWidth"
                    )
                    val dotColor by animateColorAsState(
                        targetValue = if (selected) MiuixTheme.colorScheme.primary
                        else MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.28f),
                        animationSpec = tween(180),
                        label = "guideDotColor"
                    )
                    Box(
                        modifier = Modifier
                            .height(7.dp)
                            .width(dotWidth)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (pagerState.currentPage > 0) {
                    TextButton(
                        text = "上一步",
                        onClick = {
                            haptics.tap()
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                TextButton(
                    text = if (isLastPage) "开始使用" else "下一步",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        if (isLastPage) {
                            onSkipOrFinish()
                        } else {
                            haptics.tap()
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        }
                    },
                    modifier = Modifier.weight(1.3f)
                )
            }
        }
    }
}
