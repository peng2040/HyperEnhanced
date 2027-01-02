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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.hyper.enhanced.data.api.CURRENT_LEGAL_AGREEMENT_VERSION
import com.hyper.enhanced.design.DesignResources
import com.hyper.enhanced.design.HyperCard
import com.hyper.enhanced.design.HyperStatusBadge
import com.hyper.enhanced.design.hyperWarningTonalTextButtonColors
import com.hyper.enhanced.design.motion.HyperMotion
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import com.hyper.enhanced.design.motion.springPressClickable
import kotlinx.coroutines.delay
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
        title = "用户协议与免责声明",
        subtitle = "条款 v$CURRENT_LEGAL_AGREEMENT_VERSION · 风险警示与合规红线"
    ),
    PRIVACY_POLICY(
        title = "隐私协议",
        subtitle = "条款 v$CURRENT_LEGAL_AGREEMENT_VERSION · 透明权限、Root 与网络清单"
    )
}

private data class LegalSection(
    val heading: String,
    val body: String
)

private fun buildUserAgreementSections(isFirstPartyOnly: Boolean): List<LegalSection> {
    val buildBoundary = if (isFirstPartyOnly) {
        "当前安装的为公开稳定版（publicStable）：仅包含第一方系统级增强功能，不包含任何第三方商业应用或音乐播放器 Hook，亦不包含调试 IPC（DebugCommandProvider）。"
    } else {
        "当前安装的为完整版/测试版（debug 或 privateStable）：可能包含社区开源移植的第三方应用净化、音乐歌词适配及调试诊断接口，仅供您本人学习研究使用。"
    }
    return listOf(
        LegalSection(
            heading = "一、项目定位与非官方声明",
            body = "HyperEnhanced 是独立的个人开源技术项目，与小米集团（Xiaomi / MIUI / HyperOS）、Google LLC、Android、KernelSU、LSPosed、HMA-OSS、Play Integrity Fix 或任何被提及的第三方软件权利人之间不存在隶属、合作、授权、赞助或背书关系。所有商标、品牌与产品名称均归其各自权利人所有。$buildBoundary"
        ),
        LegalSection(
            heading = "二、开源许可、再分发与防诈骗声明",
            body = "本项目主仓库基于 GNU General Public License v3.0 or later（GPL-3.0-or-later）开源，并整合了遵循 AGPL-3.0、LGPL-2.1/3.0、MIT 与 Apache-2.0 等许可的组件（详见「关于 → 开源协议」）。依据 GPL-3.0 第 7 条与第 13 条，本软件官方渠道完全免费获取；任何第三方对本软件或其修改版进行再分发（无论是否收取分发或技术服务费用），均必须遵守对应开源许可证、完整公开对应版本的源代码并保留原作者版权与修改声明。严禁冒用官方名义、闭源加壳或植入恶意载荷。\n\n防骗提醒：作者从未授权任何收费社群、网盘倒卖包、代刷/过检服务或卡密激活版本。若您在任何渠道付费购买了本软件，请立即联系平台维权。"
        ),
        LegalSection(
            heading = "三、严禁违规滥用红线",
            body = "您必须严格遵守所在国家或地区的法律法规以及相关服务的合法条款。严禁将本软件（及其配置工具、脚本或衍生构建）用于以下场景：绕过银行/支付/金融风控与安全验证、制作或运行游戏外挂与反作弊对抗、黑灰产自动化、身份欺诈、恶意攻击或干扰他人设备与网络服务、侵犯他人知识产权或隐私权，以及任何违法违规用途。因您的违规使用产生的一切法律与民事责任均由您本人独立承担。"
        ),
        LegalSection(
            heading = "四、分模块高危风险专项警示（请逐条阅读）",
            body = "1. Root、LSPosed 与系统核心 Hook（SystemUI / IntentResolver / system）：属于高权限底层修改。系统版本升级、安全补丁更新或与其他模块冲突，随时可能导致功能失效、应用闪退、拦截误伤、界面异常甚至无法进入系统。\n" +
                "2. 环境隐藏（HMA-OSS JSON / PIF 指纹 / 重启 GMS）：本应用仅提供透明的本地配置编辑、导入导出与自动备份能力。本应用绝不提供、不生成、不分发、不读取、也不修改任何 keybox.xml 或硬件密钥文件，且绝不承诺能够通过任何第三方完整性或环境检测。因修改配置或重启 Google 服务导致的账号风控、支付/推送异常或服务不可用，风险完全由您自行承担。\n" +
                "3. HE-systemless-API 挂载与指纹校准：涉及系统叠加挂载与传感器校准状态。操作失误、电源中断或固件不兼容可能导致卡开机（Bootloop）、指纹/生物识别永久或暂时失效、OTA 升级失败或官方保修失效。操作前请务必备份重要数据，并确保您已掌握通过 KernelSU 安全模式或开机组合键禁用模块进行救砖的方法。\n" +
                "4. 本机回环 MCP 服务：仅绑定 127.0.0.1 本机回环地址，使用 Bearer Token 与 Host/Origin 校验。请妥善保管您的 Token，切勿将其暴露给公网、局域网转发或不可信的第三方客户端，否则对方可能通过该接口调用本机音乐与课表相关工具。\n" +
                "5. 课表导入与智能闹钟：受系统省电策略、后台杀进程、时区变化及宿主应用接口变动影响，智能闹钟与实时上课倒计时存在延迟、漏响或失效的可能。严禁将其作为考试、航班、医疗、值班等重要行程的唯一提醒保障，关键日程请务必同时使用系统原生闹钟核对。"
        ),
        LegalSection(
            heading = "五、无担保声明（AS-IS）、责任限制与条款更新",
            body = "依据 GPL-3.0 第 15 条与第 16 条，在适用法律允许的最大范围内，本软件及配套文档按「现状（AS-IS）」提供，不附带任何明示或默示的担保（包括但不限于适销性、特定用途适用性、稳定性、兼容性或不侵权担保）。作者与贡献者不对因使用或无法使用本软件而导致的任何直接、间接、偶然、特殊或后果性损失（包括但不限于数据丢失、设备变砖、保修失效、账号封禁、财产损失或错过重要日程）承担任何赔偿责任。\n\n若本协议中任何条款被认定为无效或不可执行，其余条款仍保持完全有效。随功能或合规要求重大更新，软件将通过协议版本号（当前为 v$CURRENT_LEGAL_AGREEMENT_VERSION）重新提示您阅读并确认。"
        )
    )
}

private fun buildPrivacyPolicySections(isFirstPartyOnly: Boolean): List<LegalSection> {
    val scopeNote = if (isFirstPartyOnly) {
        "公开稳定版（publicStable）不含任何第三方/音乐 App Hook，且完全不包含 DebugCommandProvider 调试 IPC。"
    } else {
        "调试版/私有版包含本地诊断与 DebugCommandProvider（仅限具备系统 DUMP 权限的 adb 调用，不向普通应用开放）。"
    }
    return listOf(
        LegalSection(
            heading = "一、纯本地运行与零数据收集",
            body = "HyperEnhanced 不内嵌任何广告 SDK、不包含任何第三方统计/埋点/崩溃上报 SDK、不设云端账号体系，不会向开发者或任何无关服务器收集、上传、共享或出售您的个人信息、课表、日程、应用列表、指纹配置、Token 或系统日志。$scopeNote"
        ),
        LegalSection(
            heading = "二、Android 权限与文件访问清单",
            body = "1. 文件导入导出：全程通过 Android 系统原生 SAF Picker API 由您手动选择目标文件或保存位置；本应用不申请「所有文件访问权限（MANAGE_EXTERNAL_STORAGE）」。\n" +
                "2. 日历读写、通知与精准闹钟：仅用于您主动触发的日程合订集导入/管理、智能起床闹钟与上课倒计时通知。\n" +
                "3. 已安装应用查询：仅用于在本地界面中展示图标与名称，供您搜索、筛选和勾选 HMA-OSS / IntentResolver 规则，数据绝不离开您的设备。"
        ),
        LegalSection(
            heading = "三、Root 权限完整路径白名单与边界承诺",
            body = "授予 KernelSU Root 权限后，本应用仅通过内部最小权限网关执行以下明确且可审计的操作：\n" +
                "• 宿主配置与健康状态：向已启用作用域同步开关配置 JSON，读取各 Hook 单元的脱敏状态文件；\n" +
                "• 权限静默补齐与受控重启：按您的点击指令为自身包名补齐日历/通知/闹钟权限，或在二次确认后重启作用域进程/SystemUI/冷重启；\n" +
                "• HE-systemless-API 与指纹校准：读取挂载状态并按您指令管理校准参数；\n" +
                "• 小爱 MCP 配置：在您启用并确认同步时写入小爱私有目录的 mcp_servers.json；\n" +
                "• HMA-OSS 环境隐藏：读写 /data/misc/hide_my_applist_*/config.json（原位写入以触发热重载），写入前自动备份至 /data/system/hyper_enhanced/backups/hma_oss/（保留最近 10 份）；\n" +
                "• PIF 指纹配置：仅限白名单 4 条路径（/data/adb/pif.prop、/data/adb/pif.json 及 playintegrityfix 模块对应 custom.pif.*），写入前自动备份至 /data/system/hyper_enhanced/backups/pif/（保留最近 10 份），以及按您确认重启 com.google.android.gms.unstable。\n\n硬性红线承诺：本应用绝不读取、写入、备份或分发 keybox.xml 及任何硬件密钥，亦绝不访问您的相册、聊天记录、通讯录、短信、浏览器数据或账号密码数据库。"
        ),
        LegalSection(
            heading = "四、网络请求与本地端口监听清单",
            body = "本应用默认完全离线运行，仅在您明确点击操作时才会发起以下请求或开启本地监听：\n" +
                "1. 在线日历订阅与预设：拉取您输入的 .ics 订阅链接或内置公开节假日订阅源；\n" +
                "2. 小爱课表同步：在您主动触发导入时，复用本机已登录态直连小米官方课表接口；\n" +
                "3. 官方 Pixel Beta 指纹拉取：仅在您点击「拉取官方 Beta」时访问 https://developer.android.com/about/versions/...（已强制校验 HTTPS 协议与官方域名，禁止跨源重定向，并限制响应体上限为 2MB）；\n" +
                "4. 本机回环 MCP 服务：仅在您手动开启开关后监听 127.0.0.1:28765（强制回环地址 + Bearer Token + Host/Origin 校验），不向局域网或公网开放。"
        ),
        LegalSection(
            heading = "五、本地日志、备份与数据清除",
            body = "运行日志与配置备份仅保存在您的本机设备中，并默认进行敏感字段脱敏。但当您主动导出日志、配置 JSON 或提交公开 Issue 时，仍请自行复核并剔除个人课表链接、Token、设备标识等隐私信息。\n\n清除方式：在系统设置中「清除应用数据」或卸载本应用，即可移除本应用自身存储的数据；如需同步清除 Root 备份目录或模块配置文件，请在卸载前使用对应模块的清理或恢复功能。"
        )
    )
}

@Composable
fun LegalDocumentDialog(
    docType: LegalDocumentType?,
    isFirstPartyOnly: Boolean = false,
    onDismiss: () -> Unit
) {
    val sections = remember(docType, isFirstPartyOnly) {
        when (docType) {
            LegalDocumentType.USER_AGREEMENT -> buildUserAgreementSections(isFirstPartyOnly)
            LegalDocumentType.PRIVACY_POLICY -> buildPrivacyPolicySections(isFirstPartyOnly)
            null -> emptyList()
        }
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
                    .heightIn(max = 390.dp)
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
                text = "我已阅读",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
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

private fun buildGuidePages(isFirstPartyOnly: Boolean): List<GuidePageData> {
    val scopeTipBody = if (isFirstPartyOnly) {
        "公开版仅包含 11 项第一方系统作用域（含系统框架、SystemUI、桌面、设置、日历、超级小爱、时钟、IntentResolver 等）。请按需勾选，切勿盲目全选。"
    } else {
        "请在 LSPosed 中仅按需勾选你要使用的系统或目标应用作用域；未勾选对应作用域的功能会保持安全失效，不会强行注入。"
    }
    return listOf(
        GuidePageData(
            symbol = MiuixIcons.Symbol.SecurityStatus,
            title = "必读红线与救砖须知",
            subtitle = "高权限工具须知风险，先学会退路再开启增强",
            tips = listOf(
                GuidePageTip(
                    title = "救砖退路（非常重要）",
                    body = "若开启系统级 Hook 或挂载后出现异常/卡开机，请重启并进入 KernelSU 安全模式（通常为开机期间连按或长按音量减键）自动禁用全部模块，恢复进入系统后再排查。"
                ),
                GuidePageTip(
                    title = "三层总开关门禁",
                    body = "模块遵循「全局总开关 && 应用总开关 && 子开关」三层门禁。出现问题时，优先关闭对应子开关或全局总开关并重启目标应用即可立即止损。"
                ),
                GuidePageTip(
                    title = "官方免费防骗与非官方声明",
                    body = "HyperEnhanced 为个人免费开源项目，与小米/Google 等无任何官方关联，从未出售任何付费版本、过检服务或卡密。"
                )
            )
        ),
        GuidePageData(
            symbol = MiuixIcons.Symbol.PrivacySecurity,
            title = "环境与作用域准备",
            subtitle = "一次性完成 Root 授权、作用域勾选与权限补齐",
            tips = listOf(
                GuidePageTip(
                    title = "KernelSU Root 授权",
                    body = "在 KernelSU 管理器中授予本应用 Root 权限，仅用于配置同步、静默补权、自动备份以及二次确认后的受控重启。"
                ),
                GuidePageTip(
                    title = "LSPosed 按需勾选作用域",
                    body = scopeTipBody
                ),
                GuidePageTip(
                    title = "零存储权限一键补齐",
                    body = "可点击下方按钮补齐日历读写、通知与精准闹钟权限（文件读写全程走系统 SAF Picker，不申请所有文件访问权限）。"
                )
            )
        ),
        GuidePageData(
            symbol = MiuixIcons.Symbol.Power,
            title = "主页交互与电源菜单",
            subtitle = "双热区状态卡片与三级受控重启",
            tips = listOf(
                GuidePageTip(
                    title = "Hero 状态卡双热区",
                    body = "点击左侧文字区刷新 ROOT 与 LSPosed 环境状态；点击右侧大圆勾直接切换全局总开关。底栏分为「主页 / 隐藏 / 设置 / 关于」。"
                ),
                GuidePageTip(
                    title = "三态比例状态胶囊",
                    body = "列表右侧胶囊仅显示比例数字：绿色表示启用且健康，灰色表示关闭，红色表示作用域未勾选或 Hook 异常。"
                ),
                GuidePageTip(
                    title = "右上角三级电源菜单",
                    body = "提供「重启常规作用域 / 重启 SystemUI / 冷重启」，全部带二次确认弹窗。修改系统框架（system）相关开关后需使用冷重启。"
                )
            )
        ),
        GuidePageData(
            symbol = MiuixIcons.Symbol.BookCourseSchedule,
            title = "环境隐藏与系统增强",
            subtitle = "透明备份、硬件密钥零触碰与关键日程提醒",
            tips = listOf(
                GuidePageTip(
                    title = "隐藏页自动备份与零 keybox",
                    body = "底栏「隐藏」提供 HMA-OSS JSON 与 PIF 快速配置，每次写入前自动备份至本地并支持一键恢复；本应用绝不提供或触碰 keybox.xml，也不保证通过任何第三方检测。"
                ),
                GuidePageTip(
                    title = "闹钟与倒计时可靠性提示",
                    body = "小爱课表联动闹钟与上课倒计时受省电策略与宿主更新影响，请勿将其作为考试、航班或医疗等关键行程的唯一提醒保障。"
                ),
                GuidePageTip(
                    title = "日志排错与协议复查",
                    body = "遇到异常可在「设置」与「关于」中查看日志、重新打开本新手引导或复查用户协议与隐私协议。"
                )
            )
        )
    )
}

@Composable
fun OnboardingFlowScreen(
    requireLegalAgreement: Boolean,
    isFirstPartyOnly: Boolean = false,
    isLegalUpdateOnly: Boolean = false,
    onGrantPermissionsRoot: () -> Unit,
    onExitApp: () -> Unit,
    onAcceptLegal: () -> Unit,
    onCompleteOnboarding: () -> Unit
) {
    val haptics = rememberHyperHaptics()
    var acceptedInSession by rememberSaveable { mutableStateOf(!requireLegalAgreement) }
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
                    isFirstPartyOnly = isFirstPartyOnly,
                    isLegalUpdateOnly = isLegalUpdateOnly,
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
                    isFirstPartyOnly = isFirstPartyOnly,
                    allowBackToClose = !requireLegalAgreement || isLegalUpdateOnly,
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
            isFirstPartyOnly = isFirstPartyOnly,
            onDismiss = { activeLegalDoc = null }
        )
    }
}

@Composable
private fun LegalGateContent(
    isFirstPartyOnly: Boolean,
    isLegalUpdateOnly: Boolean,
    onOpenDoc: (LegalDocumentType) -> Unit,
    onExitApp: () -> Unit,
    onAcceptAndContinue: () -> Unit
) {
    val haptics = rememberHyperHaptics()
    var readUserAgreement by rememberSaveable { mutableStateOf(false) }
    var readPrivacyPolicy by rememberSaveable { mutableStateOf(false) }
    var ackRootRisk by rememberSaveable { mutableStateOf(false) }
    var ackNoAbuse by rememberSaveable { mutableStateOf(false) }
    var ackFreeAndAsIs by rememberSaveable { mutableStateOf(false) }
    var cooldownSeconds by rememberSaveable { mutableIntStateOf(5) }

    LaunchedEffect(Unit) {
        while (cooldownSeconds > 0) {
            delay(1000L)
            cooldownSeconds--
        }
    }

    val allDocsRead = readUserAgreement && readPrivacyPolicy
    val allChecksDone = ackRootRisk && ackNoAbuse && ackFreeAndAsIs
    val canProceed = allDocsRead && allChecksDone && cooldownSeconds == 0

    val hintText = when {
        !allDocsRead -> "请先依次点开阅读以上两份必读协议"
        !allChecksDone -> "请手动勾选全部 3 项高危知情确认"
        cooldownSeconds > 0 -> "请仔细核对条款（剩余 ${cooldownSeconds}s）"
        else -> null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(RoundedCornerShape(20.dp)),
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
                        modifier = Modifier.size(102.dp)
                    )
                }
                Text(
                    text = if (isLegalUpdateOnly) "协议已更新至 v$CURRENT_LEGAL_AGREEMENT_VERSION" else "欢迎使用 HyperEnhanced",
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    color = MiuixTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (isFirstPartyOnly) {
                        "公开稳定版仅含第一方系统增强 · 继续前请阅读并逐项确认"
                    } else {
                        "高权限系统增强工具 · 继续前请阅读并逐项确认"
                    },
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    textAlign = TextAlign.Center
                )
            }

            HyperCard(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PrincipleRow(
                        symbol = MiuixIcons.Symbol.SecurityStatus,
                        title = "高权限风险与无担保（AS-IS）",
                        summary = "涉及 Root、LSPosed 与系统挂载，误操作可能闪退、失活或卡开机；不提供任何稳定性或过检担保"
                    )
                    PrincipleRow(
                        symbol = MiuixIcons.Symbol.PrivacySecurity,
                        title = "纯本地运行 · 零 keybox 接触",
                        summary = "无广告无遥测，仅主动操作触发联网或回环 MCP；绝不读取、生成或分发 keybox.xml"
                    )
                    PrincipleRow(
                        symbol = MiuixIcons.Symbol.Document,
                        title = "非官方免费开源 · 严防付费倒卖",
                        summary = "与小米/Google 等无官方关联；GPL-3.0 / AGPL-3.0 开源免费，禁止用于违规或违法场景"
                    )
                }
            }

            HyperCard(modifier = Modifier.fillMaxWidth()) {
                ArrowPreference(
                    title = LegalDocumentType.USER_AGREEMENT.title,
                    summary = LegalDocumentType.USER_AGREEMENT.subtitle,
                    endActions = {
                        HyperStatusBadge(
                            text = if (readUserAgreement) "已阅读" else "必读",
                            containerColor = if (readUserAgreement) {
                                MiuixTheme.colorScheme.primaryContainer
                            } else {
                                MiuixTheme.colorScheme.secondaryContainer
                            },
                            contentColor = if (readUserAgreement) {
                                MiuixTheme.colorScheme.onPrimaryContainer
                            } else {
                                MiuixTheme.colorScheme.onSecondaryContainer
                            }
                        )
                    },
                    onClick = {
                        readUserAgreement = true
                        onOpenDoc(LegalDocumentType.USER_AGREEMENT)
                    }
                )
                ArrowPreference(
                    title = LegalDocumentType.PRIVACY_POLICY.title,
                    summary = LegalDocumentType.PRIVACY_POLICY.subtitle,
                    endActions = {
                        HyperStatusBadge(
                            text = if (readPrivacyPolicy) "已阅读" else "必读",
                            containerColor = if (readPrivacyPolicy) {
                                MiuixTheme.colorScheme.primaryContainer
                            } else {
                                MiuixTheme.colorScheme.secondaryContainer
                            },
                            contentColor = if (readPrivacyPolicy) {
                                MiuixTheme.colorScheme.onPrimaryContainer
                            } else {
                                MiuixTheme.colorScheme.onSecondaryContainer
                            }
                        )
                    },
                    onClick = {
                        readPrivacyPolicy = true
                        onOpenDoc(LegalDocumentType.PRIVACY_POLICY)
                    }
                )
            }

            HyperCard(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AckCheckboxRow(
                        checked = ackRootRisk,
                        text = "我知晓 Root / LSPosed / 系统挂载风险，已备份数据并具备通过 KernelSU 安全模式救砖的能力，风险自负。",
                        onToggle = {
                            haptics.tick()
                            ackRootRisk = !ackRootRisk
                        }
                    )
                    AckCheckboxRow(
                        checked = ackNoAbuse,
                        text = "我知晓本软件与小米 / Google / KernelSU 等无任何官方关联，并承诺绝不用于风控绕过、外挂、欺诈或任何违法违规用途。",
                        onToggle = {
                            haptics.tick()
                            ackNoAbuse = !ackNoAbuse
                        }
                    )
                    AckCheckboxRow(
                        checked = ackFreeAndAsIs,
                        text = "我知晓官方渠道完全免费开源，不轻信付费倒卖版本；接受本软件按「现状（AS-IS）」提供且作者不承担赔偿责任。",
                        onToggle = {
                            haptics.tick()
                            ackFreeAndAsIs = !ackFreeAndAsIs
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (hintText != null) {
                Text(
                    text = hintText,
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    text = "不同意并退出",
                    colors = hyperWarningTonalTextButtonColors(),
                    onClick = onExitApp,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                )
                TextButton(
                    text = if (cooldownSeconds > 0) "请阅读 (${cooldownSeconds}s)" else "充分理解并同意",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    enabled = canProceed,
                    onClick = onAcceptAndContinue,
                    modifier = Modifier
                        .weight(1.3f)
                        .heightIn(min = 44.dp)
                )
            }
        }
    }
}

@Composable
private fun AckCheckboxRow(
    checked: Boolean,
    text: String,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .springPressClickable(scaleDown = 0.985f, onClick = onToggle)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Checkbox(
            state = if (checked) ToggleableState.On else ToggleableState.Off,
            onClick = onToggle,
            modifier = Modifier.padding(top = 2.dp)
        )
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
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
    isFirstPartyOnly: Boolean,
    allowBackToClose: Boolean,
    onGrantPermissionsRoot: () -> Unit,
    onSkipOrFinish: () -> Unit
) {
    val pages = remember(isFirstPartyOnly) { buildGuidePages(isFirstPartyOnly) }
    val haptics = rememberHyperHaptics()
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { pages.size })
    val isLastPage = pagerState.currentPage == pages.lastIndex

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
                    .springPressClickable(scaleDown = 0.94f, onClick = onSkipOrFinish)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) { pageIdx ->
            val page = pages[pageIdx]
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
                HyperCard(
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
                                        .background(MiuixTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        style = MiuixTheme.textStyles.footnote2,
                                        fontWeight = FontWeight.Bold,
                                        color = MiuixTheme.colorScheme.onPrimaryContainer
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

                if (pageIdx == 1) {
                    TextButton(
                        text = "一键补齐系统权限",
                        onClick = onGrantPermissionsRoot,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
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
                repeat(pages.size) { idx ->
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
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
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
                    modifier = Modifier
                        .weight(1.3f)
                        .heightIn(min = 44.dp)
                )
            }
        }
    }
}
