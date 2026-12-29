# HyperEnhanced (`v1.1.0-RC1`)

面向小米 **HyperOS 4**（Android 17）的系统应用增强模块，基于 **KernelSU**（`libsu 6.0.0`）、**LSPosed**（`libxposed 102`）与 **MIUIX**（Jetpack Compose）构建，所有增强入口原生融入系统应用设置页，采用原生 Android Picker API 与底部浮层交互，零存储权限依赖。

## 1.1.0-RC1 核心功能

### 1. 系统 `.ics` 文件打开方式与原生底部浮层
- 注册为系统 `.ics` 打开方式，点击任意 `.ics` 文件直接弹出透明暗底 MIUIX 底部浮层，支持一键 **导入到小米日历** 与 **导入到小爱课程表**。
- 完整兼容 RFC 5545 标准及主流教务系统 / Agrife / WakeUp 导出的 `.ics` 文件（折行、转义、`TZID`/UTC 时区、单双周 `RRULE`、`EXDATE`、教师/教室/节次识别、起始周自动反推与确定性 UID 去重）。

### 2. 小米日历增强（`com.android.calendar`）
- 在小米日历设置页顶部原生注入 **HyperEnhanced 增强** 分组（R8 无关运行时不变量探测，零存储权限走 SAF Picker）：
  - **`.ics` 文件导入**：将课表或任意 `.ics` 写入独立本地子日历，原生支持小米日历勾显与配色。
  - **预设与合订集管理**：内置「历史上的今天」「中国法定节假日与调休」「传统农历与二十四节气」预设及在线 `.ics` URL 订阅，支持随时一键彻底删除整组合订集。
  - **导出日历为 `.ics`**：将本机任意日历或合订集导出为标准 RFC 5545 `.ics` 文件。

### 3. 超级小爱 · 小爱课程表与音乐增强（`com.miui.voiceassist`）
- **「教务网站导入」原地复活**：接管小爱课程表设置页已下线的教务导入按钮，直接唤起 `.ics` 课表导入弹窗；复用登录态调用云端多课表接口始终新建独立课表、先切表再上传课程，按 5 / 7 / 3（共 15 节，含午休课程）精准同步节数与作息，返回小爱自动刷新生效。
- **「课程提醒」接管**：接管小爱课程表设置页「课程提醒」，弹出统一的 **课表闹钟与上课倒计时** 控制面板。
- **音乐体验增强**：隐藏音乐卡片广告，并支持自定义音乐源路由（按包名黑白名单优先接管播放请求）。

### 4. 小米时钟联动与全课程实时上课倒计时（`com.android.deskclock`）
- **智能早课起床闹钟**：自动读取小爱当前激活课表（`CourseData.xml`，缺失时回退本地导入缓存），上午有课按第一节课前 N 分钟（默认 40 分钟）原生写入小米时钟，上午无课自动关闭，带跨日防误响保护。
- **智能午休起床闹钟**：仅当 `12:05–14:20` 无课（有午休）且 `14:20–14:40` 有课时按前 N 分钟（默认 25 分钟）开启；中午有课或 `14:30` 无课均自动关闭。
- **无侵入与防呆设计**：使用专属整型 `external_id`（`910401` / `910402`）写入 `content://com.android.deskclock/alarm`，绝不修改用户原有手动闹钟；尊重当天在小米时钟里的手动关闭状态。
- **全课程实时上课倒计时**：覆盖全天所有课程，采用 Android 16/17 原生 `Chronometer` 倒计时与 `PromotedOngoing` 实时胶囊样式，开课瞬间与无课日自动撤下，通知栏自带「关闭本次倒计时」按钮。
- **小米时钟设置页防呆总控**：在小米时钟 `SettingsActivity` / `AlarmSettingsActivity` 顶部注入「HyperEnhanced 增强 → 课表闹钟与上课倒计时」总控入口与托管闹钟提示，实现四处防呆随时关闭。

### 5. 通行密钥增强（整合自 HyperPasskey · GPL-3.0）
- 覆盖 `system`、`com.android.settings`、`com.miui.securitycenter`、`com.xiaomi.scanner` 4 个作用域，修复混合扫码、GMS 原生凭据选择器、Android 17 第三方管理器开关失灵、后台静默重置自动填充及扫一扫劫持二维码。
- DexKit 特征引擎仅在「系统设置」与「手机管家」命中且开关开启时按需懒加载，并持久化缓存至设备保护存储。

### 6. 桌面预测性返回增强（`com.miui.home` · Native Rust Runtime）
- 基于 `:native-runtime` 三层隔离 C++20 / ShadowHook 原生后端（兼容 HyperOS 4 `hyos_spawner`、`16KB` 页对齐，仅导出 `native_init`），修复桌面预测性返回手势并支持实时热调节触发距离（`120–412 dp`）与非线性曲线系数（`100–300%`）。

### 7. 超级歌词增强（整合自 SuperLyric · 14 款音乐 App）
- 覆盖 `system` 系统服务与 14 款主流音乐播放器（Apple Music、波点、酷狗、酷狗概念版、酷我、酷我车机版、咪咕、小米音乐、网易云、Poweramp、QQ 音乐、椒盐、汽水、Spotify），内部 7 个上游子模块严格封装（0 `api` 泄漏）。

### 8. 番茄免费小说增强（`com.dragon.read` · 整合自 FanqieHook · MIT）
- 提供广告拦截、界面净化、本地 VIP 解锁与反检测 4 项独立开关。

### 9. 系统轻量微调（`:features:system-tweaks`）
- **媒体音量阶数**（`system` + `com.android.systemui`）：支持 15 / 25 / 30 / 50 / 75 / 150 阶自定义并可选同步控制中心。
- **系统设置 Google 入口**（`com.android.settings`）：恢复隐藏的 Google 设置入口。
- **手机管家网络助手**（`com.miui.securitycenter`）：恢复被隐藏的网络助手流量管理入口。
- **通讯录净化**（`com.android.contacts`）：拦截营业厅广告并禁用离线配置下发。

### 10. 控制台体验、双模式调试与纯 UI 模板包
- 纯净 3 胶囊悬浮底栏（**主页（带启用项角标）/ 设置 / 关于**）、LSPosed 风格 Hero 双热区卡片（左侧检查 ROOT / LSPosed，右侧大圆图标切换全局总开关）、绿/灰/红三态对齐胶囊徽章、全套 MIUIX 原生 `Symbol` 图标与可切换莫奈动态配色。
- 三层严格开关门禁（全局总开关 && 应用总开关 && 子开关），关闭后跳过 Hook 注册与 DexKit 加载，每 Hook 单元独占状态文件原子写盘，主进程读取侧统一聚合健康状态。
- 首次启动一体化流程（用户协议 / 隐私协议确认 + 新手引导），在「关于 → 其他」常驻重看与查阅入口。
- 全面屏 Edge-to-Edge 与 Android 预测性返回 / `BackHandler` 逐层回退，右上角电源三级菜单（重启常规作用域 / 重启 SystemUI / 冷重启，均附二次确认），全应用禁用原生 `Toast` 并统一采用底部自绘悬浮胶囊。
- **一码双包（`:app` / `:app-ui`）**：独立纯 UI 模板预览包 `com.hyper.enhanced.ui`（0 `.so` / 0 Xposed / 0 Root），内置 `:data:template`（5 套预设场景）与双模式 `:ui:debug` 调试抽屉（含 Bridge 5 弹窗直通车），可与正式版同机并存。

## LSPosed 推荐作用域（共 25 个）

与 [scope.list](app/src/main/resources/META-INF/xposed/scope.list) 严格一致（由 `ScopeManifestConsistencyTest` 自动校验）：

### 核心系统与应用（11 个）
- `system`（系统框架）
- `com.android.systemui`（系统界面）
- `com.miui.home`（系统桌面）
- `com.android.calendar`（小米日历）
- `com.miui.voiceassist`（超级小爱）
- `com.android.deskclock`（小米时钟）
- `com.android.settings`（系统设置）
- `com.miui.securitycenter`（手机管家）
- `com.xiaomi.scanner`（扫一扫）
- `com.android.contacts`（通讯录与拨号）
- `com.dragon.read`（番茄免费小说）

### 超级歌词音乐应用（14 个）
- `com.apple.android.music`、`cn.wenyu.bodian`、`com.kugou.android`、`com.kugou.android.lite`、`cn.kuwo.player`、`cn.kuwo.kwmusiccar`、`cmccwm.mobilemusic`、`com.miui.player`、`com.netease.cloudmusic`、`com.maxmpz.audioplayer`、`com.tencent.qqmusic`、`com.salt.music`、`com.luna.music`、`com.spotify.music`

## 模块结构（五层严格单向依赖 DAG）

全工程共 35 个功能/库模块，由 `build-logic` 中的 `:verifyModuleDependencies` 静态守卫实现 **0 环、0 白名单、0 跨层/跨业务域违规**，并支持正式全功能壳（`:app`）与纯 UI 模板预览壳（`:app-ui`）双 APK 并存构建：

```text
HyperEnhanced/
├── build-logic/                    # 约定插件与 :verifyModuleDependencies 静态五层架构守卫
├── core/                           # L0：契约、脱敏日志与 5 大零互依赖能力底座
│   ├── contract/                   #   FeatureManifest / BridgeRoute / HookConfigKeys / ExternalCourseSource
│   ├── logging/                    #   HyperLog / RingLogBuffer / LogRedactor
│   ├── ics/                        #   纯 JVM RFC 5545 .ics 解析与课程结构推断引擎
│   ├── design/                     #   MIUIX 主题系统、卡片/徽章/动效与共享矢量资源
│   ├── root/                       #   业务无关 KernelSU/libsu 网关（RootGateway 一次性策略冻结 + 硬性红线）
│   └── hook-java/                  #   FeatureHookPlugin / HostConfigStore / ThreeLayerGate / HostStatusWriter / DexKit 缓存
├── native-runtime/                 # L0：三层隔离 CMake Native 运行时（hyos_core -> hyos_target_miuihome -> libhyper_enhanced_home.so）
├── platform/                       # L1：平台门面与注册中心
│   ├── root-api/                   #   6 个最小权限强类型 Root 端口（对外隐藏 libsu/Shell）
│   ├── hook-catalog/               #   不可变 PackageHookCatalog 与异常隔离 PackageHookRouter
│   └── diagnostics/                #   主进程健康聚合器与脱敏诊断报告导出
├── data/                           # L2-下层：数据域
│   ├── api/                        #   纯 JVM 偏好切片、HostCatalogRegistry、45-key HostConfigJsonCodec 与展示模型
│   ├── local/                      #   SharedPreferences 持久化、音乐扫描、图标缓存与 SuperLyric 探针
│   └── template/                   #   纯 JVM 内存模板数据源（5 套调试预设，仅接入 :app-ui）
├── ui/                             # L2-上层（UI 轨，零 Root/Xposed/业务依赖）
│   ├── shell/                      #   MIUIX Compose 控制台、导航、主题设置与 5 个 Bridge 底部浮层
│   └── debug/                      #   双模式统一调试抽屉（:app 只读诊断 / :app-ui 模板控制台）
├── features/                       # L2-上层（业务轨，Domain/Hook 双轨隔离、零域间横向依赖）
│   ├── calendar/{domain,hook}/     #   小米日历合订集/预设/导出 + 设置页原生注入
│   ├── xiaoai/{domain,hook}/       #   超级小爱课表导出/解析 + 教务复活/音乐源 Hook
│   ├── reminder/{domain,hook}/     #   早午智能闹钟/倒计时规划 + 小米时钟托管闹钟 Hook
│   ├── passkey/                    #   通行密钥与自动填充增强（HyperPasskey · GPL-3.0）
│   ├── fanqie/                     #   番茄免费小说增强（FanqieHook · MIT）
│   ├── system-tweaks/              #   系统媒体音量阶数、Google 设置入口、网络助手与通讯录净化
│   └── superlyric/                 #   超级歌词增强与 7 个封装内部子模块（0 api 泄漏）
├── entry-xposed/                   # L3：极薄 libxposed 102 入口（HyperEnhancedHookEntry）
├── app/                            # L4：正式全功能极薄组装壳（AppCompositionRoot + MainActivity + IcsImportActivity）
├── app-ui/                         # L4：纯 UI 模板预览壳（com.hyper.enhanced.ui，零 .so / Xposed / Root）
└── docs/                           # 设计文档、开发规范、实施计划与架构蓝图
```

## 构建与测试

```powershell
# 运行五层依赖架构静态守卫（严格 0 白名单、0 违规）
.\gradlew.bat :verifyModuleDependencies --no-daemon

# 构建纯 UI 模板预览版（零 NDK / Xposed / Root，可与正式版同机并存安装）
.\gradlew.bat :app-ui:assembleDebug --no-daemon

# 构建正式 Debug 版（产物自动同步至 APKS/HyperEnhanced-debug.apk）
.\gradlew.bat :app:assembleDebug --no-daemon

# 个人自用稳定版（沿用本机 debug 签名，产物位于 APKS/HyperEnhanced-private-stable.apk）
.\gradlew.bat :app:assemblePrivateStable --no-daemon

# 对外公开稳定版（先参考 keystore.properties.example 配置独立私钥，产物位于 APKS/HyperEnhanced-public-stable.apk）
.\gradlew.bat :app:assemblePublicStable --no-daemon
```

## 相关文档

### 现行规范
- [新增功能开发规范](docs/feature-development-spec.md)
- [本地多对话协作规范（Git Worktree）](docs/local-worktree-workflow.md)

### 历史设计归档（仅供参考）
- [第一期设计文档（2026-12-23）](docs/superpowers/specs/2026-12-23-hyper-enhanced-phase1-design.md)
- [第一期实施计划（2026-12-23）](docs/superpowers/plans/2026-12-23-hyper-enhanced-phase1.md)
- [第二期 A 设计文档（2026-12-23）](docs/superpowers/specs/2026-12-23-hyper-enhanced-phase2a-design.md)

## 贡献者（Contributors）

- **Gemini**（[`gemini-code-assist[bot]`](https://github.com/apps/gemini-code-assist)）— AI 协作开发与工程治理贡献者（提交记录统一附带 `Co-authored-by: gemini-code-assist[bot] <176961590+gemini-code-assist[bot]@users.noreply.github.com>`）
