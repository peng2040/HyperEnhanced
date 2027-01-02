# HyperEnhanced 新增功能开发规范

> 本文档面向 **HyperEnhanced** 后续新增功能、宿主作用域扩展与社区模块整合，统一模块边界、三层开关门禁、健康状态上报、MIUIX 视觉与文案标准以及验证提交流程。

---

## 1. 立项与复用先决原则

### 1.1 先查现有能力与成熟方案
开发任何新功能前，必须先完成两项核查并明确边界：
1. **宿主原生与本地已有能力**：确认 HyperOS 4 目标应用 / 系统原生是否已内置相关入口、广播、ContentProvider 或可复用的项目内部模块（如 `:core:ics`、`:platform:root-api`、`:core:hook-java`、`:features:reminder:domain`），能直接复用或桥接绝不重写。
2. **GitHub / 社区成熟开源实现**：遇到复杂协议解析、UI 组件、渲染效果或系统底层 Hook 时，优先调研已有成熟开源项目，避免重复造轮子。

### 1.2 自研判定与小步快跑
- 默认复用宿主原生、本地现有能力或兼容协议的开源库；仅当现有方案的维护/适配技术债（如强依赖易变混淆类名、需大量脆弱补丁、上游停更或协议不兼容）明显大于自研成本时才自研。
- 复杂需求必须拆分为可独立编译、独立验证、闭环交付的小里程碑，禁止一次性跨多宿主堆叠大改动。

### 1.3 开源整合与移植规范
- **严禁凭摘要脑补或看懂后重写**：应查阅上游真实源码，在协议兼容前提下尽量原样移植已验证的核心文件，只编写最薄的胶水与配置适配层。
- **版权与协议留痕**：保留原作者版权头与许可证声明；在 [AboutScreen.kt](../ui/shell/src/main/kotlin/com/hyper/enhanced/ui/shell/settings/AboutScreen.kt) 中完成两处登记：
  - `INTEGRATED_MODULES`（完整模块/核心能力移植）或 `OPEN_SOURCE_REFERENCES`（依赖库与数据源引用）；
  - 「开源协议与版权声明」弹窗中的具体项目名、作者、协议类型（如 `GPL-3.0`、`AGPL-3.0`、`LGPL-3.0`、`Apache-2.0`）与说明。

---

## 2. 五层单向依赖架构与模块边界

### 2.1 模块分层与 6 条编译期硬红线
工程采用严格的 **L0 → L4 五层单向依赖 DAG**（具体模块清单以 `settings.gradle.kts` 为准），由 [build-logic](../build-logic) 中的 `:verifyModuleDependencies` 任务在构建期强制执行（**0 环、0 白名单、0 违规**）：

| 层级 | 模块 | 职责与依赖边界 |
| --- | --- | --- |
| **L0（底座）** | `:core:contract`、`:core:logging`、`:core:ics`、`:core:design`、`:core:root`、`:core:hook-java`、`:core:mcp`、`:native-runtime` | 各能力底座彼此 **0 依赖**，仅可单向依赖 `:core:contract` / `:core:logging`；`:core:root` 业务无关且策略一次性冻结 |
| **L1（平台）** | `:platform:root-api`、`:platform:hook-catalog`、`:platform:diagnostics` | 仅依赖 L0（受控放行 `:platform:diagnostics -> :platform:hook-catalog`）；`:platform:root-api` 以 6 个强类型端口隐藏 `libsu` |
| **L2-下层（数据）** | `:data:api`、`:data:local`、`:data:template` | 仅依赖 L0（`contract`/`logging`/`ics`）；`:data:local` 与 `:data:template` 实现 `:data:api` 且彼此隔离 |
| **L2-上层（UI 轨）** | `:ui:shell`、`:ui:debug` | 仅依赖 `:data:api` + L0（`design`/`contract`/`logging`）；零 Root / Xposed / DexKit / `superlyricapi` / 业务域依赖 |
| **L2-上层（业务轨）** | `:features:{calendar,xiaoai,reminder,intentresolver}:domain` 与 Hook 模块（`:features:{calendar,xiaoai,reminder,intentresolver}:hook`、`:features:{passkey,fanqie,coolapk,bilibili,system-tweaks,systemui-icons,superlyric}`） | Domain 与 Hook 双轨隔离、业务域间 **0 横向依赖**；Domain 仅走 `:platform:root-api`，Hook 仅走 `:core:hook-java`（零 Root/UI）；`:features:superlyric` 0 条 `api(project(...))` |
| **L3（入口）** | `:entry-xposed`、`:entry-xposed-public` | 极薄 `libxposed` 入口（`:entry-xposed` 为全量入口，`:entry-xposed-public` 为公开版第一方系统 Hook 入口），仅依赖 L0/L1 `hook-catalog` 与对应 Hook 模块 |
| **L4（双壳）** | `:app`（正式全功能壳）、`:app-ui`（纯 UI 模板预览壳） | `:app` 组装全部真实实现与 `AppCompositionRoot`（禁引 `:data:template`）；`:app-ui` 仅组装 `:ui:*` + `:data:template`（0 `.so` / Xposed / Root） |

必须同时遵守以下 **6 条架构铁律**（由 `:verifyModuleDependencies` 与 `ArchitectureGuardTest` 强制校验）：
1. **严格单向无环**：只允许高层单向依赖低层（`L4 → L3/L2/L1/L0`、`L3 → L2/L1/L0`、`L2-上 → L2-下/L1/L0`、`L2-下 → L0`、`L1 → L0`）。
2. **L0 能力底座横向零依赖**：`:core:root`、`:core:hook-java`、`:core:mcp`、`:native-runtime`、`:core:ics`、`:core:design` 彼此 0 依赖，仅允许单向依赖 `:core:contract` 与 `:core:logging`。
3. **L2 数据域按域切片**：`:data:api` 仅依赖 L0，严禁碰 Root / Hook / Native / UI；偏好模型按域切片放在 [PreferencesSlices.kt](../data/api/src/main/kotlin/com/hyper/enhanced/data/api/PreferencesSlices.kt)，禁止堆积无边界扁平大对象引发全仓重编。
4. **L2 双轨互斥与域间零横向依赖**：UI 轨（`:ui:*`）与业务轨（`:features:*`）**彼此 0 横向依赖**，共同单向依赖 `:data:api`；各业务域彼此 **0 横向依赖**，跨业务协作必须通过 `:core:contract` 抽象端口由 `AppCompositionRoot` 注入（如 `ExternalCourseSource`、`CourseImportTarget`）。
5. **进程域严格隔离**：Hook 模块与 `:entry-xposed` 禁止传递依赖 Compose / MIUIX / `:core:design` / `:core:root` / `:platform:root-api` / `libsu`；`:ui:*` 与 `:app-ui` 禁止传递依赖 `:features:*` / `:platform:*` / `:entry-*` / `:data:local` / `:core:root` / `:core:hook-java` / `:native-runtime` / `libsu` / `libxposed` / `dexkit` / `shadowhook` / `superlyricapi`。
6. **上游封装收口**：`:features:superlyric` 严禁以 `api(project(...))` 透出内部 7 个上游子模块；保留 `com.hchen.hooktool.HookToolBridge` 原包名及各上游模块（HyperPasskey / SuperLyric / FanqieHook / XiaomiHelper）版权头与许可证声明。

### 2.2 Root 最小权限与启动期策略冻结规范
- 除 `:core:root` 外，**严禁**任何模块引入 `libsu`、`RootShell`、`ProcessBuilder` 或 `Runtime.getRuntime().exec`（由 `ArchitectureGuardTest` 全仓扫描拦截）。
- 业务域所有 Root 操作必须 100% 经 L1 `:platform:root-api` 提供的 6 个强类型端口（`HostConfigSyncPort`、`HostProcessControlPort`、`SelfPermissionPort`、`ScopedStoragePort`、`ScopedBroadcastPort`、`ScopedContentPort`）调用。
- 新增需要 Root 能力的业务域必须在 `FeatureManifest` 中声明最小 `RootPolicyDescriptor`（仅申请自身所需宿主、文件槽位、白名单广播、ContentProvider 规则与健康探针），由 [AppCompositionRoot.kt](../app/src/main/kotlin/com/hyper/enhanced/AppCompositionRoot.kt) 在 `HyperEnhancedApp.onCreate()` 最早阶段聚合签核并调用 `RootGateway.freezePolicy(snapshot)` **一次性冻结**（未冻结前 fail-closed，二次冻结直接抛 `IllegalStateException`；`RootHardSafety` 红线不可被策略覆盖）。

### 2.3 Rust Runtime 原生模块接入规范
- `:native-runtime` 采用 **单 Gradle 模块 + CMake 内部三层静态库单向分层**（禁止跨多 Gradle 模块做 C++ Prefab 链）：
  1. `src/main/cpp/core/`（`STATIC hyos_core`）：通用 `hyos_runtime`、`memory_guard`、`memory_reader`、`resolve/elf_snapshot`、`resolve/arm64`、`instruction_hook`、`shadowhook_loader`、`NativeConfigStore`、`NativeStatusWriter`；**严禁反向 `#include "targets/..."` 或硬编码业务目标**。
  2. `src/main/cpp/targets/<name>/`（`STATIC hyos_target_<name>`）：仅单向依赖 `hyos_core`，复用通用配置/状态读写，对外暴露唯一注册函数 `<name>_hyos_target()`。
  3. `src/main/cpp/entry/native_entry.cpp`（`SHARED hyper_enhanced_home`）：显式装配 `HyosTarget` 表（避免静态库裁剪与 `--whole-archive` 副作用）。
- 必须保持 `exports.map`（仅导出 `native_init`）、`-rpath=$ORIGIN`、`16KB` 页对齐（`-Wl,-z,max-page-size=16384`）与 `-Wall -Wextra -Werror -fno-exceptions -fno-rtti`。

### 2.4 纯 UI 模板包、模板数据与调试层规范
- `:app-ui`（`applicationId = "com.hyper.enhanced.ui"`，应用名 `HyperEnhanced UI`）与正式版同机并存，**始终保持 0 `.so`、0 `META-INF/xposed/*`、0 重权限、0 业务/Root/Hook 依赖**。
- 新增 UI 页面、开关、探测卡或底部弹窗时：
  - 严禁在 `:ui:*` 直接调用 `PackageManager`、第三方业务 SDK（如 `superlyricapi`）或 `BuildConfig`，一律经 `:data:api` 接口（如 `LocalAppIconProvider`、`MusicAppScanner`、`SuperLyricProbeSource`）、`AppBuildInfo` 与回调接口注入；
  - 同步在 `:data:template` 补充对应的模板数据与 5 套预设场景（`ALL_ACTIVE` / `PARTIAL_FAILURE` / `GLOBAL_DISABLED` / `MUSIC_FULL_LOAD` / `SCHEDULE_AND_ALARMS`）；
  - 在 `:ui:debug` 按需接入调试场景开关或 Bridge 底部弹窗直通车（`:app-ui` 绑定 `TemplateDebugController` 实时调模板；`:app` 仅绑定只读 `DiagnosticsViewSnapshot`，且严禁打包 `:data:template`）。

### 2.5 外部运行契约与 R8 混淆保活
- 以下外部可见类名与入口契约**严禁随意重命名**：
  - `com.hyper.enhanced.hook.HyperEnhancedHookEntry`（`META-INF/xposed/java_init.list`）
  - `com.hyper.enhanced.IcsImportActivity`（跨进程 Bridge 弹窗）
  - `com.hyper.enhanced.reminder.ClassReminderReceiver`（`AndroidManifest.xml` 静态广播）
  - `com.hchen.hooktool.HookToolBridge`（包级私有访问）
  - `libhyper_enhanced_home.so`（`META-INF/xposed/native_init.list`）
- 新增反射类、Hook 插件或 `@JavascriptInterface` 桥接类时，必须同步维护 `entry-xposed/consumer-rules.pro` 与 `app/proguard-rules.pro`。

### 接入规则
- **新建业务域**：按主进程/宿主进程职责拆分为 `:features:<name>:domain`（依赖 `:platform:root-api`）与 `:features:<name>:hook`（实现 `FeatureHookPlugin` 并依赖 `:core:hook-java`），跨业务域数据协作必须经 `:core:contract` 抽象接口在 `:app` 的 `AppCompositionRoot` 中注入。
- **保持 `:entry-xposed` 与 `:app` 极薄**：`:entry-xposed` 仅注册插件到 `PackageHookCatalog` 并转发给 `PackageHookRouter`；`:app` 仅做策略冻结、端口装配与 Activity 生命周期桥接。

---

## 3. 作用域声明与环境探测规范

新增被 Hook 目标应用或系统作用域时，必须同步修改以下位置（由 `ScopeManifestConsistencyTest` 自动校验一致性）：

1. **声明 LSPosed 作用域与 `<queries>`**
   在 `app/src/main/resources/META-INF/xposed/scope.list` 追加目标包名（系统框架填写 `system`），并在 `app/src/main/AndroidManifest.xml` `<queries>` 补充对应 `<package>` 声明。
2. **补充宿主目录与健康探针**
   - 在 [HostCatalogRegistry.kt](../data/api/src/main/kotlin/com/hyper/enhanced/data/api/HostCatalogRegistry.kt) 中登记包名常量、`CORE_HOSTS`/`ALL_HOSTS` 与健康键；
   - 在 [AppCompositionRoot.kt](../app/src/main/kotlin/com/hyper/enhanced/AppCompositionRoot.kt) 的 `allHealthProbes` / `probesByPackage` 注册对应 `HealthProbeSpec`（由 `RootGateway` 冻结策略驱动动态扫描）；
   - 将新增 `FeatureHookPlugin` 注册至 [HyperEnhancedHookEntry.kt](../entry-xposed/src/main/kotlin/com/hyper/enhanced/hook/HyperEnhancedHookEntry.kt) 的 `HyperEnhancedHookCatalog`。
3. **常规作用域批量重启边界**
   - 常规应用作用域按需加入 `HostCatalogRegistry.REGULAR_RESTART_PACKAGES`；
   - **严禁将 `system`（系统框架）、`android`、`com.android.systemui` 与自身包名混入常规批量强停**（由 `:core:root` 的 `RootHardSafety` 强制拦截）：
     - `com.android.systemui` 走主页电源菜单「重启 SystemUI」；
     - `system`（`system_server`）变更必须引导用户走主页电源菜单「冷重启」。

---

## 4. 三层开关持久化与宿主配置同步规范

所有面向用户的 Hook 功能必须接入统一的三层开关模型：

```text
有效开关 = globalEnabled (主页全局总开关) && <app>MasterEnabled (应用总开关) && <subFeature> (子功能开关)
```

### 4.1 数据层必改项
1. [PreferencesSlices.kt](../data/api/src/main/kotlin/com/hyper/enhanced/data/api/PreferencesSlices.kt)：新增 `<app>MasterEnabled: Boolean = true` 与各子开关字段及域切片。
2. [SharedPrefsDataSource.kt](../data/local/src/main/kotlin/com/hyper/enhanced/data/local/SharedPrefsDataSource.kt)：补齐对应的 SharedPreferences key 读写与边界裁剪。
3. [HostConfigJsonCodec.kt](../data/api/src/main/kotlin/com/hyper/enhanced/data/api/HostConfigJsonCodec.kt)：将新增总开关与子开关纳入 `hasHookConfigChanged` 与 `buildHookConfigJson`（同时写入总开关原值与子开关有效值，并同步更新 `HookConfigJsonCompatibilityTest`）。
4. [HostConfigOrchestrator.kt](../app/src/main/kotlin/com/hyper/enhanced/HostConfigOrchestrator.kt)：经 `HostConfigSyncPort` 将 JSON 同步至 `/data/system/hyper_enhanced/hook_config.json` 与已安装宿主 CE/DE 路径。

### 4.2 宿主配置文件路径约定
所有宿主配置文件写入必须经 `:platform:root-api` 的 `HostConfigSyncPort`（底层由 `:core:root` 的 `RootGateway` 策略校验并调用原子写盘）：
- **普通应用（CE 存储）**：`/data/data/<pkg>/files/hyper_enhanced_hook_config.json`
- **系统框架（`system_server`）**：`/data/system/hyper_enhanced/hook_config.json`
- **需开机/锁屏早期生效的宿主（DE 存储）**：同步写入 `/data/user_de/0/<pkg>/files/hyper_enhanced_hook_config.json`（宿主需登记在 `HostCatalogRegistry.DE_CONFIG_HOST_PACKAGES` 与冻结策略中）

---

## 5. Hook 编写、严格门禁与健康状态上报规范

### 5.1 入口零副作用门禁
- 在 `onSystemServerStarting` 或 `onPackageReady` 的**第一行**读取宿主配置并校验三层有效开关（`globalEnabled && appMasterEnabled && subSwitch`）。
- 若该宿主下全部有效开关均为 `false`：
  - **立即 `return`**，严禁注册任何 Hook；
  - 严禁加载 `libdexkit.so`；
  - 严禁注入 WebView `JavascriptInterface` 或执行 `evaluateJavascript`；
  - 写出 `{"ok":true,"ts":...}` 覆盖可能残留的历史失败状态。
- 若存在运行期动态触发的回调（如 `onResume`、数据拦截、WebView 注入、`shouldInterceptRequest`），也应二次校验有效开关，防止用户在运行中关闭后仍产生副作用。

### 5.2 运行时安全与兼容
- **异常隔离**：所有类查找、反射与 `hook(...)` 注册必须包裹在 `runCatching` / `try-catch` 中，严禁异常穿透导致宿主或 `system_server` 崩溃。
- **DexKit 懒加载与缓存**：仅在真正需要特征检索且对应开关开启时调用 `System.loadLibrary("dexkit")`，并复用持久化缓存（按 `pkg:versionName-versionCode` 分桶）；严禁在无关进程或 `system_server` 中加载 DexKit。
- **抗混淆策略**：针对 R8/ProGuard 混淆的宿主类与方法，优先通过稳定方法签名、资源/字符串特征与运行时不变量探测，避免硬编码短混淆名。
- **无侵入数据安全**：涉及写入系统库/用户数据（如日历、时钟闹钟、课表）时，必须使用独立集合/专属 `external_id`，绝不覆盖或删除用户原有手动数据。

### 5.3 健康状态独占落盘、主进程聚合与统一日志规范
- **并发红线（每 Hook 单元独占状态文件）**：**严禁**同包名多 Hook 单元（尤其多进程应用或 Java + Native 共存的 `com.miui.home`）合并写入同一个状态 JSON 文件。必须通过 `:core:hook-java` 的 `HostStatusWriter.writeUnitStatus(...)`（Native 侧通过 `NativeStatusWriter`）使用同目录 `.tmp` + `rename` 原子写出独占文件（如 `hyper_enhanced_status_<unitId>.json`），仅在迁移兼容期间保留旧路径 `hyper_enhanced_hook_status.json`。

```json
// 正常或已关闭跳过
{"ok":true,"partial":false,"state":"OK","ts":1798047000000}

// 部分未命中或核心 Hook 全部失败
{"ok":false,"partial":false,"state":"FAILED","ts":1798047000000,"error":"No target hooks installed"}
```

- **主进程读取侧聚合**：按包名聚合多单元健康状态（`OK` / `PARTIAL` / `FAILED` / `UNKNOWN` + 多条错误明细 + LSPosed 作用域比对）统一由 `:platform:diagnostics` 的 `HealthStatusAggregator` 完成；新增单元必须在 [AppCompositionRoot.kt](../app/src/main/kotlin/com/hyper/enhanced/AppCompositionRoot.kt) 的 `allHealthProbes` 登记对应 `HealthProbeSpec`。
- **判定口径**：宿主尚未启动过（状态文件不存在）时保持 `UNKNOWN`，不得误判为失效；只有明确读到 `"ok":false`、LSPosed 未激活、宿主未安装，或 `XposedService.getScope()` 非空但缺少已启用作用域（`system` 兼容匹配 `"system"` 与 `"android"`）时，才标记为失效（红色）。
- **统一分级日志**：全工程统一使用 `:core:logging` 的 `HyperLog`（`0..3` 级映射）、`LogRedactor`（敏感字段与路径脱敏）与 `RingLogBuffer`（供 `:platform:diagnostics` / `:ui:debug` 展示与导出脱敏报告）。

---

## 6. UI / UX 与文案规范（MIUIX HyperOS 风格）

### 6.1 原生组件与材质基线
- 统一使用 **MIUIX** 原生组件：
  - 页面框架：`Scaffold` + `TopAppBar` + `MiuixScrollBehavior`；
  - 列表与交互：`Switch`、`HyperSwitchPreference`（禁止裸用 `SwitchPreference`）、`ArrowPreference`、`Slider(showKeyPoints = true)`、`OverlayIconDropdownMenu`、`OverlayDialog`；
  - 图标：`MiuixIcons.Symbol.*` 配合 `Symbol(...)`（目标系统应用行左侧通过 `LocalAppIconProvider` 加载真实图标）。
- 卡片统一复用自研 [HyperCard.kt](../core/design/src/main/kotlin/com/hyper/enhanced/design/HyperCard.kt)（纯 Compose 自绘 + 常驻 `0.5.dp` 极细描边，双列并列模块复用 `HyperEqualWidthCardRow`），保持中性深浅色主题与克制强调色。
- **共享资源归口**：字体、矢量图标与透明 Edge-to-Edge 主题（`Theme.HyperEnhanced` / `Theme.HyperEnhanced.BottomSheet`）统一沉淀至 `:core:design/src/main/res/`；在 `nonTransitiveRClass=true` 下统一经 `DesignResources` 或 `com.hyper.enhanced.design.R` 引用，供 `:app` 与 `:app-ui` 共用。
- **禁止**手搓非 HyperOS 风格的自定义图标/指示控件；**禁止**重新引入高开销液态玻璃底栏渲染。

### 6.2 标题文案规则
- 页面标题、列表项标题、`SmallTitle` 小节标题、输入框 `label` **禁止带非包名的括号后缀**。
  - 来源、开源协议、数量、可选提示等辅助信息统一移至 `summary`、`placeholder`、分隔符（如 `已导入合订集 · N`）或关于页。
  - ✅ 正确示例：`通行密钥增强`、`作用域功能开关`、`HyperCeiler`、`订阅地址`
  - ❌ 错误示例：`通行密钥增强（HyperPasskey）`、`作用域功能开关（GPL-3.0）`、`合订集名称（可选）`
- **例外允许**：**括号内为包名或作用域标识时允许保留**，如 `系统框架（system）`、`系统设置（com.android.settings）`、`手机管家（com.miui.securitycenter）`、`扫一扫（com.xiaomi.scanner）`。

### 6.3 主页 Hero 总开关、应用列表与三态右对齐徽章
- **Hero 卡片双热区与五态原生图标**：主页顶部 Hero 激活卡采用左右互不重叠的双热区——点击**左侧文字区域**检查/刷新 ROOT 权限与 LSPosed 状态，点击**右侧大圆图标区域**切换全局总开关；**禁止**在 Hero 卡片上额外叠加割裂的 `Switch` 控件。
  - **主状态标题与徽章**：主状态标题 + 同色系胶囊工作状态徽章 `HyperStatusBadge`（如 `已激活` / `工作中`、`部分激活` / `已受限`、`未激活` / `已停止`、`已停用` / `未工作`、`检测中`），禁止使用中圆点 `·` 拼接大标题（详见 [ui-design-spec.md](./ui-design-spec.md) 第 4.1 节）。
  - **100% 复用 MIUIX 原生符号**：正常 `Ok`（粗圆环 + √）、部分 `Error1`（直出警示，不套双圈）、失效/未激活 `Close1`（粗圆环 + ×）、已停用/未开启 `Prohibit`（直出禁用，不套双圈）、检测中 `Refresh`（粗圆环 + 匀速旋转）。
- 在 [HomeAppsTab.kt](../ui/shell/src/main/kotlin/com/hyper/enhanced/ui/shell/shell/HomeAppsTab.kt) 中新增 `HostAppEntry` 时必须满足：
- 补齐 `keywords`（中文名、英文名、包名与核心功能关键字）供主页搜索过滤；
- 将有效启用数纳入 `enabledFeatureCount`（驱动底栏角标，`!prefs.globalEnabled` 时归零）；
- **状态小圆胶囊位置与文案**：统一置于行末右箭头左侧，`CircleShape` + `Modifier.widthIn(min = 42.dp)` 垂直对齐；文案仅使用纯比例数字（如 `3/3`、`0/3`），**不带「项已启用」字样**；
- **三态语义配色**：
  - **绿色 (`ACTIVE`)**：有效开启项数 > 0 且未命中任何失效条件；
  - **灰色 (`DISABLED`)**：全局总开关关闭、对应应用总开关关闭，或有效子项为 0；
  - **红色 (`FAILED`)**：有效开启项数 > 0，且命中以下任一条件——LSPosed 未激活、宿主未安装、`XposedService.getScope()` 非空但缺少已启用作用域（`system` 兼容匹配 `"system"` 与 `"android"`），或宿主状态文件上报 `"ok":false`。

### 6.4 详情页标准结构（`HostAppDetailScreen`）
1. **顶栏保持纯净**：`TopAppBar(title = title, scrollBehavior = scrollBehavior, ...)` 仅展示应用大标题与右上角作用域重启防呆按钮，不重复显示版本 `subtitle`。
2. **统一 Hero 卡片（`AppDetailHeroCard`）**：详情页顶部固定放置一张与主页 Hero 同源的「顶部双栏（`clipToBounds()` 裁切右下角五态大图标）+ 底部按需全宽平滑展开诊断区（`animateContentSize`）」卡片，合并承载 **状态、总开关、适配/安装版本与失效诊断**：
   - **左侧文字区域**：点击原地刷新环境与诊断；展示主状态标题 + 同色系 `HyperStatusBadge`（如 `完全适配` / `工作中`、`Hook 已生效` / `工作中`、`部分可用` / `未适配`、`Hook 失效` / `未工作`、`已停用` / `未工作`、`未开启` / `待命中`、`检测中`，禁止使用中圆点 `·` 拼接大标题）以及单行精简版本摘要；存在失效、部分生效或主页全局总开关关闭时于底部全宽展开，仅展示 **1 条核心原因** `statusHint`（详见 [ui-design-spec.md](./ui-design-spec.md) 第 4.1 节）。
   - **右侧大圆图标区域**：点击直接切换当前应用总开关（`xxxMasterEnabled`），下方所有子开关继续绑定 `enabled = prefs.globalEnabled && <app>MasterEnabled`（置灰但保留子开关原有记忆值）。
   - 不再在详情页额外堆叠独立的「启用 `<应用>` 增强」开关卡片或诊断卡片。
3. **右上角重启防呆**：
   - 单作用域：右上角刷新图标按钮，点击弹出 `OverlayDialog` 二次确认；
   - 多作用域组：右上角使用 `OverlayIconDropdownMenu(renderInRootScaffold = false)` 提供全部/单项菜单，选中后再弹 `OverlayDialog` 二次确认；
   - **禁止**在列表正文放置冗余的「作用域生效与安全重启」卡片。

### 6.5 全面屏、返回手势、动效与权限
- **Edge-to-Edge 与返回手势**：任何新增 `Activity` 必须启用透明状态栏/导航栏（`SystemBarStyle.auto(TRANSPARENT, TRANSPARENT)`）、关闭对比度遮罩，并配置 `BackHandler` 支持逐层回退与预测性返回。
- **触感与反馈**：统一使用 `rememberHyperHaptics()`（`tap` / `tick` / `confirm` / `reject`）与 `HyperMotion` 物理弹簧；**全应用禁用原生 `Toast`**，统一使用底部自绘悬浮胶囊 `HyperFeedbackPillOverlay`（自动避让悬浮底栏与底部操作按钮）。
- **零存储权限**：涉及文件导入/导出必须走系统 SAF Picker API（`OpenDocument` / `CreateDocument`），严禁申请 `MANAGE_EXTERNAL_STORAGE` 等重权限。

---

## 7. 测试、构建与提交上线检查清单

### 7.1 新增功能提测前自检清单
- [ ] 已调研宿主原生/本地已有模块/开源实现，协议兼容且已更新 [AboutScreen.kt](../ui/shell/src/main/kotlin/com/hyper/enhanced/ui/shell/settings/AboutScreen.kt)（如有外部依赖/移植）。
- [ ] 已通过 `:verifyModuleDependencies` 静态守卫（0 白名单、0 违规）以及 `ArchitectureGuardTest` / `ScopeManifestConsistencyTest`。
- [ ] 业务域 Root 调用 100% 经 `:platform:root-api`，且已在 `FeatureManifest` 声明最小 `RootPolicyDescriptor` 并纳入 `AppCompositionRoot` 冻结策略。
- [ ] 已在 `scope.list`、`AndroidManifest.xml` `<queries>`、`HostCatalogRegistry`、`AppCompositionRoot`（`allHealthProbes`）与 `HyperEnhancedHookCatalog` 完成作用域、探针与插件登记。
- [ ] 已在 `PreferencesSlices`、`SharedPrefsDataSource` 与 `HostConfigJsonCodec` 补齐切片、持久化、`hasHookConfigChanged` 与 `buildHookConfigJson`（并更新 `HookConfigJsonCompatibilityTest`）。
- [ ] Hook 入口及运行期回调已严格接入三层开关门禁；关闭时零注册、零 DexKit 加载、零 WebView 注入。
- [ ] 每个 Hook 单元独占状态文件原子落盘（关闭跳过写 `ok:true`；全部核心 Hook 失败写 `ok:false`），严禁多单元合并写单文件。
- [ ] 如有新增反射类、`@JavascriptInterface` 或原生目标，已同步维护 `entry-xposed/consumer-rules.pro` / `app/proguard-rules.pro` 或 `native_entry.cpp`。
- [ ] 如涉及 UI 新增或改动，已保持 `:ui:*` 零业务/零 Root/零 Xposed/零 `PackageManager`/零 `superlyricapi`，并同步补充 `:data:template` 模板数据与 `:ui:debug` 预览入口。
- [ ] 主页 `HostAppEntry` 已对齐右置纯数字三态胶囊（绿/灰/红），且计入 `enabledFeatureCount` 与搜索关键字。
- [ ] 详情页 `TopAppBar` 保持纯净（不重复显示版本 `subtitle`），顶部使用统一 `AppDetailHeroCard` 合并承载状态、总开关、版本对比与诊断，右上角重启已做二次确认、无冗余安全重启卡片。
- [ ] 全部标题已去除非包名括号后缀（保留包名/作用域括号标识），全应用禁用裸 `SwitchPreference` 与原生 `Toast`。
- [ ] 新增/修改代码 **0 新增 `deprecated` 编译告警**，严禁无故使用 `@Suppress("DEPRECATION")`。
- [ ] 若包含纯逻辑解析/序列化/规划代码，已补充对应单元测试。

### 7.2 标准验证命令
```powershell
# 1. 运行五层单向依赖静态架构守卫（严格 0 白名单、0 违规）
.\gradlew.bat :verifyModuleDependencies --no-daemon --configuration-cache

# 2. 运行纯逻辑、平台护栏、数据层、UI 域与架构一致性单元测试
.\gradlew.bat :core:contract:test :core:logging:test :core:ics:test :core:design:testDebugUnitTest :core:root:testDebugUnitTest :core:hook-java:testDebugUnitTest :platform:root-api:testDebugUnitTest :platform:hook-catalog:testDebugUnitTest :platform:diagnostics:testDebugUnitTest :data:api:test :data:local:testDebugUnitTest :data:template:test :ui:shell:testDebugUnitTest :ui:debug:testDebugUnitTest :entry-xposed:testDebugUnitTest :app:testDebugUnitTest --no-daemon

# 3. 构建双壳 APK（纯 UI 预览版 + 正式 Debug 版自动同步至 APKS/HyperEnhanced-debug.apk）
.\gradlew.bat :app-ui:assembleDebug :app:assembleDebug --no-daemon
```

> 说明：Windows 环境下若 Gradle 拉取 Maven Central 返回 403 或超时，按本地规范优先临时使用本机代理或通过 `-I <scratch/aliyun-init.gradle.kts>` 注入阿里云镜像（兼容 `FAIL_ON_PROJECT_REPOS`，需在 `beforeSettings` 与 `allprojects.buildscript` 配置），**严禁将本机代理或镜像配置写入仓库 `gradle.properties` / `settings.gradle.kts`**。

### 7.3 双 APK 交付洁净度底线
- **`app-ui/build/outputs/apk/debug/app-ui-debug.apk`**（`com.hyper.enhanced.ui`）：0 个 `.so`、0 个 `META-INF/xposed/*`、0 重权限，DEX 不含 `libsu` / `libxposed` / `dexkit` / `shadowhook` / `superlyricapi` / `hooktool` / `:data:local` / `:platform`。
- **`APKS/HyperEnhanced-debug.apk`**（`com.hyper.enhanced`）：完整包含 `lib/arm64-v8a/libhyper_enhanced_home.so`（仅导出 `native_init`、4 个 `LOAD` 段 16KB 页对齐）、`libshadowhook.so`、`libshadowhook_nothing.so` 及 `META-INF/xposed/{java_init.list,native_init.list,scope.list,module.prop}`，DEX 不含 `:data:template` 泄漏。

### 7.4 Git 提交规范
- 每个验证通过的小里程碑立即执行原子化 Conventional Commit（`feat:`、`fix:`、`refactor:`、`docs:`、`chore:`），保持工作区干净可回退。
- 未经用户明确指令，不得推送到远程仓库。
