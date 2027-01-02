# HyperEnhanced

面向小米 **HyperOS** 系统应用的增强模块，基于 **KernelSU**（`libsu`）、**LSPosed**（`libxposed`）与 **MIUIX**（Jetpack Compose）构建。所有增强入口原生融入系统应用设置页，采用原生 Android Picker API 与底部浮层交互，零存储权限依赖。

> [!WARNING]
> **免责与安全声明**：本项目为独立个人免费开源项目，与小米 / Google / KernelSU / LSPosed 等无任何官方关联，**官方从未授权任何付费版本、倒卖包或过检服务**。本工具涉及高权限系统修改，按「现状（AS-IS）」提供且不提供任何稳定性或过检担保；请务必在操作前备份数据并掌握 **KernelSU 安全模式救砖**方法。  
> 使用前请阅读：[用户协议与免责声明](DISCLAIMER.md) · [隐私协议](PRIVACY.md) · [第三方开源声明](THIRD_PARTY_NOTICES.md) · [安全政策](SECURITY.md) · [GPL-3.0 许可证](LICENSE)

---

## 核心功能

### 1. 系统 `.ics` 文件打开方式与原生底部浮层
- 注册为系统 `.ics` 打开方式，点击任意 `.ics` 文件直接弹出 MIUIX 底部浮层，支持一键 **导入到小米日历** 与 **导入到小爱课程表**。
- 兼容 RFC 5545 标准及主流教务系统 / Agrife / WakeUp 导出的 `.ics` 文件（折行、转义、`TZID`/UTC 时区、单双周 `RRULE`、`EXDATE`、教师/教室/节次识别、起始周自动反推与确定性 UID 去重）。

### 2. 小米日历增强（`com.android.calendar`）
- 在小米日历设置页顶部原生注入 **HyperEnhanced 增强** 分组（运行时不变量探测，零存储权限走 SAF Picker）：
  - **`.ics` 文件导入**：将课表或任意 `.ics` 写入独立本地子日历，原生支持小米日历勾显与配色。
  - **预设与合订集管理**：内置「历史上的今天」「中国法定节假日与调休」「传统农历与二十四节气」预设及在线 `.ics` URL 订阅，支持一键彻底删除整组合订集（带二次确认）。
  - **导出日历为 `.ics`**：将本机任意日历或合订集导出为标准 RFC 5545 `.ics` 文件。

### 3. 超级小爱 · 小爱课程表与音乐增强（`com.miui.voiceassist`）
- **「教务网站导入」复活**：接管小爱课程表设置页已下线的教务导入按钮，直接唤起 `.ics` 课表导入弹窗；复用登录态调用云端多课表接口新建独立课表、先切表再上传课程，精准同步节数与作息。
- **「课程提醒」接管**：接管设置页「课程提醒」，弹出统一的 **课表闹钟与上课倒计时** 控制面板。
- **音乐体验增强**：隐藏音乐卡片广告，支持自定义音乐源路由（按包名黑白名单接管播放请求）。

### 4. 小米时钟联动与全课程实时上课倒计时（`com.android.deskclock`）
- **智能早课 / 午休起床闹钟**：自动读取小爱当前激活课表（缺失时回退本地导入缓存），上午有课与午休后有课时分别按课前自定义分钟数写入小米时钟；无课自动关闭，带跨日防误响保护。
- **无侵入与防呆设计**：使用专属整型 `external_id` 写入 `content://com.android.deskclock/alarm`，绝不修改用户原有手动闹钟；尊重当天在小米时钟里的手动关闭状态。
- **全课程实时上课倒计时**：采用系统原生 `Chronometer` 倒计时与 `PromotedOngoing` 实时胶囊样式，开课瞬间与无课日自动撤下，通知栏自带「关闭本次倒计时」按钮。
- **小米时钟设置页总控**：在小米时钟设置页顶部注入总控入口与托管闹钟提示，支持随时一键停用。

### 5. 系统界面状态栏图标调整与美化（`com.android.systemui`）
- **槽位显隐与自定义排序**：支持状态栏 / 控制中心各图标槽位显隐策略与长按拖拽排序（含未保存退出确认拦截）。
- **信号与 Wi-Fi 图标美化**：支持单卡/双排信号样式、自定义 Wi-Fi 样式与外部 `.svg` 导入、图标缩放与宽度调节、实时状态栏预览。
- **网速与电池样式**：支持网速格式/字重定制与电池样式微调。

### 6. 系统分享 / 打开方式与 Scheme 管控（`com.android.intentresolver`）
- **应用屏蔽与置顶排序**：分别管控系统分享面板与打开方式中展示的应用，支持置顶应用顺序与清空恢复。
- **Scheme 规则引擎**：扫描本机已注册协议，支持按规则放行、默认目标应用或按来源应用黑白名单管控；默认锁定受保护的系统核心 Scheme（解锁需二次确认）。

### 7. 通行密钥增强（`system` / `com.android.settings` / `com.miui.securitycenter` / `com.xiaomi.scanner`）
- 修复混合扫码、GMS 原生凭据选择器、第三方凭据管理器开关失灵、后台静默重置自动填充及扫一扫劫持二维码。
- DexKit 特征引擎仅在命中且开关开启时按需懒加载，并持久化分桶缓存至设备保护存储。

### 8. 桌面预测性返回增强（`com.miui.home` · Native Runtime）
- 基于 `:native-runtime` 三层隔离 C++20 / ShadowHook 原生后端（兼容 HyperOS `hyos_spawner`、16KB 页对齐，仅导出 `native_init`），修复桌面预测性返回手势并支持实时热调节触发距离与非线性曲线系数。

### 9. 超级歌词系统服务（`system`）
- 提供系统级歌词服务插件（`:features:superlyric:system-plugin`），仅包含系统服务侧实现。

### 10. 系统轻量微调（`:features:system-tweaks`）
- **媒体音量阶数**（`system` + `com.android.systemui`）：支持自定义阶数并可选同步控制中心。
- **系统设置 Google 入口**（`com.android.settings`）：恢复隐藏的 Google 设置入口。
- **手机管家网络助手**（`com.miui.securitycenter`）：恢复被隐藏的网络助手流量管理入口。
- **通讯录净化**（`com.android.contacts`）：拦截营业厅广告并禁用离线配置下发。

### 11. 控制台体验、开发者诊断与纯 UI 模板包
- 遵循 **Google Material Design 3（含 M3 Expressive）**、**Apple HIG**、**WCAG 2.1 AA** 与 **Android Edge-to-Edge / Predictive Back** 规范（详见 [docs/ui-design-spec.md](docs/ui-design-spec.md)）。
- 精简 2 行 Hero 状态卡片 + 统一圆环水印图标与胶囊工作状态徽章；首页与全部列表子页支持滑动吸顶冻结搜索栏、等高筛选/排序胶囊、滚动自动收键盘与可操作空态。
- 三层严格开关门禁（全局总开关 && 应用总开关 && 子开关），每 Hook 单元独占状态文件原子写盘，主进程统一聚合健康状态。
- 内置分级破坏性确认配色、可拖拽下拉关闭的 Bottom Sheet、带 IME 避让与 `LiveRegion` 的悬浮反馈胶囊，右上角提供电源三级重启菜单。
- **一码双包（`:app` / `:app-ui`）**：独立纯 UI 模板预览包 `com.hyper.enhanced.ui`（零 `.so` / 零 Xposed / 零 Root），内置 `:data:template` 与双模式 `:ui:debug` 调试抽屉，可与正式版同机并存。

---

## 部署教程（用户安装与生效）

### 前置环境
- **系统**：已解锁并运行小米 HyperOS 的 Android 设备
- **Root**：已安装并配置 **KernelSU**
- **Hook 框架**：已安装 **LSPosed**（支持现代 `libxposed` API）
- **可选组件**：如计划使用 `HE-systemless-API`（分区 systemless overlay/bind 覆写与双运行时 Zygisk 后端），需安装 **Zygisk Next** 或 **ReZygisk**

### 安装与激活步骤
1. **下载并安装 APK**
   - 前往 GitHub Releases 下载最新 `HyperEnhanced-public-stable.apk`（或按下方说明本地构建）并安装。
2. **在 LSPosed 中启用并勾选作用域**
   - 打开 LSPosed 管理器 → 模块 → 启用 **HyperEnhanced**。
   - 勾选下方推荐的 **11 个第一方系统作用域**（切勿遗漏需要增强的对应宿主）。
3. **授予 Root 权限**
   - 打开 KernelSU 管理器 → 超级用户 → 授予 **HyperEnhanced** Root 权限。
4. **（可选）刷入 `HE-systemless-API` 模块**
   - 在 KernelSU 模块页刷入 `HE-systemless-API-public-stable.zip` 并重启设备（详见 [he-systemless-api/README.md](he-systemless-api/README.md)）。
5. **检查激活状态并重启作用域**
   - 打开 **HyperEnhanced** 主页，确认顶部 Hero 卡片显示 **`已激活` / `工作中`**（副标题显示 `ROOT` 与 `LSPosed` 均就绪）。
   - 修改功能开关后，点击右上角 **电源图标** 按需执行：
     - **重启常规作用域**（日历、超级小爱、时钟、系统设置、手机管家、扫一扫、通讯录等）
     - **重启 SystemUI**（状态栏图标、媒体音量步长等）
     - **冷重启**（系统框架 `system` 作用域变更）

---

## LSPosed 推荐作用域（11 个第一方系统作用域）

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
- `com.android.intentresolver`（系统分享与打开方式）

---

## 技术栈与工具链

| 领域 | 技术 / 工具 | 用途说明 |
|---|---|---|
| **语言与界面** | Kotlin、Jetpack Compose、MIUIX | 声明式 UI、Edge-to-Edge、预测性返回与动态配色 |
| **Hook 框架** | LSPosed（`libxposed`）、DexKit | 系统与应用 Hook 注入、按需懒加载特征索引与分桶缓存 |
| **Native 与双运行时** | C++20、Android NDK、CMake、ShadowHook | `:native-runtime` 16KB 页对齐原生库与 HyperOS `hyos_spawner` 适配 |
| **Systemless 与 Zygisk 底座** | `HE-systemless-API`（独立 Gradle 工程） | 声明式分区 overlay/bind 覆写 API 与双运行时 Zygisk / Zygisk Next 后端 |
| **Root 网关** | KernelSU、`libsu`、`RootGateway` | 最小权限强类型 Root 端口（一次性策略冻结 + 硬性红线） |
| **解析与诊断** | 纯 JVM RFC 5545 `.ics` 引擎、`RingLogBuffer`、`LogRedactor` | 课表/日程解析、脱敏日志、健康状态聚合与报告导出 |
| **工程治理** | `build-logic` 约定插件、`:verifyModuleDependencies` | 五层单向依赖 DAG 静态守卫（0 环、0 白名单、0 违规） |
| **开发与调试工具** | `:app-ui` 预览壳、`tools/hectl`（Python 3 + ADB） | 无 Root/Xposed 纯 UI 预览与 PC 端命令行诊断工具 |

---

## 本地开发与克隆构建前提（Clone & Run）

克隆本仓库后，请按需准备以下环境（具体工具与依赖版本以 [gradle/libs.versions.toml](gradle/libs.versions.toml) 和 [build-logic/](build-logic/) 为准）：

### 1. 基础环境
- **JDK**：安装并配置 `JAVA_HOME`，直接使用仓库内置的 `gradlew` / `gradlew.bat` 构建（无需手动安装 Gradle）。
- **Android SDK**：配置 `ANDROID_HOME`（或 `ANDROID_SDK_ROOT`）环境变量，或在仓库根目录新建 `local.properties` 写入 `sdk.dir=...`（使用正斜杠 `/`），安装对应 Platform、Build-Tools 与 `adb`。
- **Android NDK 与 CMake**：
  - 构建 `:app`（含 `:native-runtime`）及 `he-systemless-api/` 时**必需**；
  - 若仅开发或预览 UI，构建纯 UI 模板壳 **`:app-ui:assembleDebug` 无需 NDK、CMake、Root 或 LSPosed**。
- **网络访问**：首次构建需要拉取依赖，确保可访问 Google Maven、Maven Central 与 JitPack。

### 2. 签名配置前提
- **Debug / UI 预览构建**（`:app-ui:assembleDebug`、`:app:assembleDebug`）：克隆后开箱即跑，无签名文件时自动回退本地 debug 签名。
- **正式公开构建**（`:app:assemblePublicStable`）：构建脚本强制校验独立签名私钥，禁止回退 debug 签名。请按以下步骤之一配置：
  - 复制 [keystore.properties.example](keystore.properties.example) 为 `keystore.properties`（已被 `.gitignore` 忽略，路径使用正斜杠 `/`）并填入真实签名信息；或
  - 设置环境变量：`HYPER_KEYSTORE_PATH`、`HYPER_KEYSTORE_PASSWORD`、`HYPER_KEYSTORE_ALIAS`、`HYPER_KEY_PASSWORD`。

### 3. 可选工具前提
- **Python 3 + ADB**：仅运行 PC 端 CLI 工具 `hectl`（`scripts/hectl.ps1` / `scripts/hectl.sh` / `scripts/hectl.cmd`）时需要。
- **运行设备**：`:app-ui` 可在任意普通 Android 手机或模拟器直接运行；完整 Hook 功能验证需要已启用 KernelSU + LSPosed 的 HyperOS 真机。

---

## 模块结构（五层严格单向依赖 DAG）

由 `build-logic` 中的 `:verifyModuleDependencies` 在构建期强制校验 **0 环、0 白名单、0 跨层/跨业务域违规**：

```text
HyperEnhanced/
├── build-logic/                    # 约定插件与 :verifyModuleDependencies 静态架构守卫
├── core/                           # L0：契约、脱敏日志与零互依赖能力底座
│   ├── contract/                   #   FeatureManifest / BridgeRoute / HookConfigKeys / ExternalCourseSource
│   ├── logging/                    #   HyperLog / RingLogBuffer / LogRedactor
│   ├── ics/                        #   纯 JVM RFC 5545 .ics 解析与课程结构推断引擎
│   ├── design/                     #   MIUIX 主题系统、卡片/徽章/分级按钮/Bottom Sheet 与动效
│   ├── root/                       #   业务无关 KernelSU/libsu 网关（RootGateway）
│   ├── hook-java/                  #   FeatureHookPlugin / HostConfigStore / ThreeLayerGate / HostStatusWriter / DexKit 缓存
│   └── mcp/                        #   业务无关本机回环 MCP 服务器引擎与前台服务（Ktor CIO + MCP SDK）
├── native-runtime/                 # L0：三层隔离 CMake Native 运行时（libhyper_enhanced_home.so）
├── platform/                       # L1：平台门面与注册中心
│   ├── root-api/                   #   最小权限强类型 Root 端口（对外隐藏 libsu/Shell）
│   ├── hook-catalog/               #   不可变 PackageHookCatalog 与异常隔离 PackageHookRouter
│   └── diagnostics/                #   主进程健康聚合器与脱敏诊断报告导出
├── data/                           # L2-下层：数据域
│   ├── api/                        #   纯 JVM 偏好切片、HostCatalogRegistry、HostConfigJsonCodec 与展示模型
│   ├── local/                      #   SharedPreferences 持久化、音乐扫描、图标缓存与探针
│   └── template/                   #   纯 JVM 内存模板数据源（仅接入 :app-ui）
├── ui/                             # L2-上层（UI 轨，零 Root/Xposed/业务依赖）
│   ├── shell/                      #   MIUIX Compose 控制台、导航、主题设置与 Bridge 底部浮层
│   └── debug/                      #   双模式统一调试抽屉（:app 只读诊断 / :app-ui 模板控制台）
├── features/                       # L2-上层（业务轨，Domain/Hook 双轨隔离、零域间横向依赖）
│   ├── calendar/{domain,hook}/     #   小米日历合订集/预设/导出 + 设置页原生注入
│   ├── xiaoai/{domain,hook}/       #   超级小爱课表导出/解析 + 教务复活/音乐源 Hook
│   ├── reminder/{domain,hook}/     #   早午智能闹钟/倒计时规划 + 小米时钟托管闹钟 Hook
│   ├── intentresolver/{domain,hook}/ # 系统分享/打开方式屏蔽、置顶与 Scheme 管控
│   ├── passkey/                    #   通行密钥与自动填充增强（HyperPasskey）
│   ├── system-tweaks/              #   媒体音量阶数、Google 设置入口、网络助手与通讯录净化
│   ├── systemui-icons/             #   状态栏图标显隐、排序、信号/Wi-Fi SVG、网速与电池样式
│   └── superlyric/system-plugin/   #   超级歌词系统服务插件
├── entry-xposed-public/            # L3：公开版极薄 libxposed 入口（仅第一方系统 Hook）
├── app/                            # L4：正式全功能组装壳（AppCompositionRoot + MainActivity + IcsImportActivity）
├── app-ui/                         # L4：纯 UI 模板预览壳（com.hyper.enhanced.ui）
├── he-systemless-api/              # 独立 Gradle 工程：HE-systemless-API（分区覆写 + 双运行时 Zygisk 后端）
├── tools/hectl/                    # PC 端命令行管理与诊断工具（配套 scripts/hectl.*）
└── docs/                           # 现行开发、UI 与协作规范文档
```

---

## 常用构建与验证命令

```powershell
# 运行五层依赖架构静态守卫（0 白名单、0 违规）
.\gradlew.bat :verifyModuleDependencies --no-daemon

# 构建纯 UI 模板预览版（无需 NDK / Xposed / Root，可与正式版同机并存）
.\gradlew.bat :app-ui:assembleDebug --no-daemon

# 构建正式 Debug 版（产物自动输出至 APKS/HyperEnhanced-debug.apk）
.\gradlew.bat :app:assembleDebug --no-daemon

# 构建对外公开稳定版（需先配置独立签名私钥，产物输出至 APKS/HyperEnhanced-public-stable.apk）
.\gradlew.bat :app:assemblePublicStable --no-daemon

# 打包 HE-systemless-API 模块（在 he-systemless-api/ 目录下执行）
.\gradlew.bat :packageSystemlessPublicStable --no-daemon

# 调用 PC 端 CLI 工具（需 Python 3 + ADB）
.\scripts\hectl.ps1 --help
```

> 自动化 CI / Release workflow 已调整为仅通过 `workflow_dispatch` 手动触发，避免无谓消耗云端构建额度。

---

## 相关文档与合规

### 现行规范
- [新增功能开发规范](docs/feature-development-spec.md)
- [UI 设计与交互规范（MD3 / Apple HIG / WCAG 2.1 AA / Edge-to-Edge）](docs/ui-design-spec.md)
- [本地多对话协作规范（Git Worktree）](docs/local-worktree-workflow.md)
- [HE-systemless-API 模块说明](he-systemless-api/README.md)

### 开源合规与社区
- [第三方开源声明（THIRD_PARTY_NOTICES.md）](THIRD_PARTY_NOTICES.md)
- [贡献指南（CONTRIBUTING.md）](CONTRIBUTING.md)
- [安全策略（SECURITY.md）](SECURITY.md)

## 贡献者（Contributors）

- **Gemini**（[`gemini-code-assist[bot]`](https://github.com/apps/gemini-code-assist)）— AI 协作开发与工程治理贡献者（提交记录统一附带 `Co-authored-by: gemini-code-assist[bot] <176961590+gemini-code-assist[bot]@users.noreply.github.com>`）
