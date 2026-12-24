# HyperEnhanced 新增功能开发规范

> 本文档面向 **HyperEnhanced** 后续新增功能、宿主作用域扩展与社区模块整合，统一模块边界、三层开关门禁、健康状态上报、MIUIX 视觉与文案标准以及验证提交流程。

---

## 1. 立项与复用先决原则

### 1.1 先查现有能力与成熟方案
开发任何新功能前，必须先完成两项核查并明确边界：
1. **宿主原生与本地已有能力**：确认 HyperOS 4 目标应用 / 系统原生是否已内置相关入口、广播、ContentProvider 或可复用的项目内部模块（如 `:core-ics`、`:core-root`、`:feature-reminder`），能直接复用或桥接绝不重写。
2. **GitHub / 社区成熟开源实现**：遇到复杂协议解析、UI 组件、渲染效果或系统底层 Hook 时，优先调研已有成熟开源项目，避免重复造轮子。

### 1.2 自研判定与小步快跑
- 默认复用宿主原生、本地现有能力或兼容协议的开源库；仅当现有方案的维护/适配技术债（如强依赖易变混淆类名、需大量脆弱补丁、上游停更或协议不兼容）明显大于自研成本时才自研。
- 复杂需求必须拆分为可独立编译、独立验证、闭环交付的小里程碑，禁止一次性跨多宿主堆叠大改动。

### 1.3 开源整合与移植规范
- **严禁凭摘要脑补或看懂后重写**：应查阅上游真实源码，在协议兼容前提下尽量原样移植已验证的核心文件，只编写最薄的胶水与配置适配层。
- **版权与协议留痕**：保留原作者版权头与许可证声明；在 [AboutScreen.kt](../app/src/main/kotlin/com/hyper/enhanced/ui/AboutScreen.kt) 中完成两处登记：
  - `INTEGRATED_MODULES`（完整模块/核心能力移植）或 `OPEN_SOURCE_REFERENCES`（依赖库与数据源引用）；
  - 「开源协议与版权声明」弹窗中的具体项目名、作者、协议类型（如 `GPL-3.0`、`AGPL-3.0`、`LGPL-3.0`、`Apache-2.0`）与说明。

---

## 2. 模块划分与接入边界

当前工程模块结构如下：

| 模块 | 职责定位 |
| --- | --- |
| `:app` | MIUIX Compose 控制台、底部浮层、导航、主题、全局状态与 `XposedService` 绑定 |
| `:core-root` | KernelSU / `libsu` 封装、文件写入、宿主进程重启与环境/健康状态探测 |
| `:core-hook` | LSPosed (`libxposed 102`) 统一入口与轻量化 Hook 分发器 |
| `:core-ics` | 纯 JVM RFC 5545 `.ics` 解析与课程结构推断引擎（含单元测试） |
| `:feature-calendar` | 小米日历独立子日历合订集、预设与 `.ics` 导出（含单元测试） |
| `:feature-xiaoai` | 超级小爱课表云端/本地序列化与 15 节作息同步（含单元测试） |
| `:feature-reminder` | 课表读取、早课/午休智能闹钟、小米时钟同步与实时上课倒计时（含单元测试） |
| `:feature-passkey` | 移植自 HyperPasskey 的通行密钥与自动填充增强（含按需 DexKit 与独立协调器） |

### 接入规则
- **新建独立功能模块**：独立新功能或社区移植模块应新建 `:feature-<name>`（遵循最小职责原则），并在 `settings.gradle.kts`、`app/build.gradle.kts`（若需在 Hook 入口调用，再同步挂入 `core-hook/build.gradle.kts`）中声明依赖。
- **保持 `:core-hook` 轻量**：`:core-hook` 只负责进程路由、配置门禁与薄桥接分发，禁止在其中直接堆砌重型业务解析、网络请求或 UI 逻辑。

---

## 3. 作用域声明与环境探测规范

新增被 Hook 目标应用或系统作用域时，必须同步修改以下位置：

1. **声明 LSPosed 作用域**
   在 `app/src/main/resources/META-INF/xposed/scope.list` 追加目标包名（系统框架填写 `system`）。
2. **补充包名常量与环境探测**
   在 [HyperOsEnvironment.kt](../core-root/src/main/kotlin/com/hyper/enhanced/root/HyperOsEnvironment.kt) 中：
   - 新增 `const val PKG_<NAME> = "<package.name>"`；
   - 在 `EnvironmentStatus` 中按需补充 `<name>Installed` / `<name>Version` 字段并在 `probe()` 中探测；
   - 在 `readScopeHookHealth()` 的 shell 探测脚本中添加对应 `read_status "<package.name>" "<status_path>"` 条目。
3. **常规作用域批量重启边界**
   - 常规应用作用域按需加入 [HyperEnhancedRepository.kt](../app/src/main/kotlin/com/hyper/enhanced/data/HyperEnhancedRepository.kt) 的 `restartRegularScopes()`；
   - **严禁将 `system`（系统框架）与 `com.android.systemui`（SystemUI）混入常规批量强停**：
     - `com.android.systemui` 走主页电源菜单「重启 SystemUI」；
     - `system`（`system_server`）变更必须引导用户走主页电源菜单「冷重启」。

---

## 4. 三层开关持久化与宿主配置同步规范

所有面向用户的 Hook 功能必须接入统一的三层开关模型：

```text
有效开关 = globalEnabled (主页全局总开关) && <app>MasterEnabled (应用总开关) && <subFeature> (子功能开关)
```

### 4.1 仓库层必改项（[HyperEnhancedRepository.kt](../app/src/main/kotlin/com/hyper/enhanced/data/HyperEnhancedRepository.kt)）
1. `ModulePreferences`：新增 `<app>MasterEnabled: Boolean = true` 与各子开关字段。
2. `loadPreferences()` / `savePreferences()`：补齐对应的 SharedPreferences key（如 `<app>_master_enabled`）。
3. `hasHookConfigChanged(old, new)`：将新增的总开关与全部子开关纳入变更检测，确保修改后触发宿主配置同步。
4. `syncHookConfigToHosts(updated)`：
   - JSON 中同时写入**总开关原值**（如 `globalEnabled`、`<app>MasterEnabled`）以及**子开关有效值**（`updated.globalEnabled && appMaster && subSwitch`）；
   - 将新增常规目标包名加入 `installedTargets` 同步清单。

### 4.2 宿主配置文件路径约定
- **普通应用（CE 存储）**：`/data/data/<pkg>/files/hyper_enhanced_hook_config.json`
- **系统框架（`system_server`）**：`/data/system/hyper_enhanced/hook_config.json`（使用 `RootShell.writeSystemConfig`）
- **需开机/锁屏早期生效的宿主（DE 存储）**：同步写入 `/data/user_de/0/<pkg>/files/hyper_enhanced_hook_config.json`（使用 `RootShell.writeDeviceProtectedFileForPackage`）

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

### 5.3 健康状态落盘（`hyper_enhanced_hook_status.json`）
Hook 注册完成后，必须在宿主私有目录写入轻量状态 JSON（供主页三态徽章精准感知）：

```json
// 正常或已关闭跳过
{"ok":true,"ts":1798047000000}

// 核心 Hook 全部失败或 DexKit 加载失败
{"ok":false,"ts":1798047000000,"error":"No target hooks installed"}
```

- 文件路径与配置路径一一对应：
  - 普通应用：`/data/data/<pkg>/files/hyper_enhanced_hook_status.json`
  - DE 优先宿主（如 `com.miui.securitycenter`）：优先 `$dataDir/files/hyper_enhanced_hook_status.json`
  - 系统框架：`/data/system/hyper_enhanced/hook_status.json`
- **判定口径**：宿主尚未启动过（状态文件不存在）时不得误判为失效；只有明确读到 `"ok":false`、LSPosed 未激活、宿主未安装，或 `XposedService.getScope()` 非空但缺少已启用作用域时，才标记为失效（红色）。

---

## 6. UI / UX 与文案规范（MIUIX HyperOS 风格）

### 6.1 原生组件与材质基线
- 统一使用 **MIUIX (`0.9.5-rc06`)** 原生组件：
  - 页面框架：`Scaffold` + `TopAppBar` + `MiuixScrollBehavior`；
  - 列表与交互：`Switch`、`SwitchPreference`、`ArrowPreference`、`Slider(showKeyPoints = true)`、`OverlayIconDropdownMenu`、`OverlayDialog`；
  - 图标：`MiuixIcons.Symbol.*` 配合 `Symbol(...)`（目标系统应用行左侧使用 `PackageManager.getApplicationIcon` 真实图标）。
- 卡片统一复用 [HyperCeilerCard.kt](../app/src/main/kotlin/com/hyper/enhanced/ui/HyperCeilerCard.kt)，保持中性深浅色主题与克制强调色。
- **禁止**手搓非 HyperOS 风格的自定义图标/指示控件；**禁止**重新引入高开销液态玻璃底栏渲染。

### 6.2 标题文案规则
- 页面标题、列表项标题、`SmallTitle` 小节标题、输入框 `label` **禁止带非包名的括号后缀**。
  - 来源、开源协议、数量、可选提示等辅助信息统一移至 `summary`、`placeholder`、分隔符（如 `已导入合订集 · N`）或关于页。
  - ✅ 正确示例：`通行密钥增强`、`作用域功能开关`、`HyperCeiler`、`订阅地址`
  - ❌ 错误示例：`通行密钥增强（HyperPasskey）`、`作用域功能开关（GPL-3.0）`、`合订集名称（可选）`
- **例外允许**：**括号内为包名或作用域标识时允许保留**，如 `系统框架（system）`、`系统设置（com.android.settings）`、`手机管家（com.miui.securitycenter）`、`扫一扫（com.xiaomi.scanner）`。

### 6.3 主页 Hero 总开关、应用列表与三态右对齐徽章
- **Hero 卡片双热区与五态原生图标**：主页顶部 Hero 激活卡采用左右互不重叠的双热区——点击**左侧文字区域**检查/刷新 ROOT 权限与 LSPosed 状态，点击**右侧大圆图标区域**切换全局总开关；**禁止**在 Hero 卡片上额外叠加割裂的 `Switch` 控件。
  - **统一大标题**：`已激活 · 工作中` / `部分激活 · 受限中` / `未激活 · 已停止` / `已停用 · 未工作` / `检测中`。
  - **100% 复用 MIUIX 原生符号**：正常 `Ok`（粗圆环 + √）、部分 `Error1`（直出警示，不套双圈）、失效/未激活 `Close1`（粗圆环 + ×）、已停用/未开启 `Prohibit`（直出禁用，不套双圈）、检测中 `Refresh`（粗圆环 + 匀速旋转）。
- 在 [HyperEnhancedRoot.kt](../app/src/main/kotlin/com/hyper/enhanced/ui/HyperEnhancedRoot.kt) 中新增 `HostAppEntry` 时必须满足：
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
   - **左侧文字区域**：点击原地刷新环境与诊断；展示统一大标题（`完全适配 · 工作中` / `Hook 已生效 · 工作中` / `部分可用 · 未适配` / `Hook 失效 · 未工作` / `已停用 · 未工作` / `未开启 · 待命中` / `检测中`）、`已适配 · ...` 与 `已安装 · ...`；仅在存在失效、部分生效或主页全局总开关关闭时于底部全宽展开逐条原因（缺作用域时附带一行 LSPosed 实测已勾选作用域）。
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
- [ ] 已调研宿主原生/本地已有模块/开源实现，协议兼容且已更新 [AboutScreen.kt](../app/src/main/kotlin/com/hyper/enhanced/ui/AboutScreen.kt)（如有外部依赖/移植）。
- [ ] 已在 `scope.list` 与 [HyperOsEnvironment.kt](../core-root/src/main/kotlin/com/hyper/enhanced/root/HyperOsEnvironment.kt) 完成作用域声明与探测登记。
- [ ] 已在 [HyperEnhancedRepository.kt](../app/src/main/kotlin/com/hyper/enhanced/data/HyperEnhancedRepository.kt) 补齐总开关 + 子开关持久化、`hasHookConfigChanged` 与 `syncHookConfigToHosts`（含有效值计算与 DE/系统目录同步）。
- [ ] Hook 入口及运行期回调已严格接入三层开关门禁；关闭时零注册、零 DexKit 加载、零 WebView 注入。
- [ ] Hook 注册后已正确写入 `hyper_enhanced_hook_status.json` 健康状态（关闭跳过写 `ok:true`；全部核心 Hook 失败写 `ok:false`）。
- [ ] 主页 `HostAppEntry` 已对齐右置纯数字三态胶囊（绿/灰/红），且计入 `enabledFeatureCount` 与搜索关键字。
- [ ] 详情页 `TopAppBar` 已使用原生 `subtitle` 显示版本对比、顶部已加总开关卡片并联动置灰子开关、右上角重启已做二次确认、无冗余安全重启卡片。
- [ ] 全部标题已去除非包名括号后缀（保留包名/作用域括号标识）。
- [ ] 新增界面 100% 复用 MIUIX 原生组件与 `HyperCeilerCard`，无液态玻璃渲染、无手搓非 HyperOS 图标。
- [ ] 若包含纯逻辑解析/序列化/规划代码，已补充对应单元测试。

### 7.2 标准验证命令
```powershell
# 运行纯逻辑与功能模块单元测试（按实际改动范围增减）
.\gradlew.bat :core-ics:test :feature-calendar:testDebugUnitTest :feature-xiaoai:testDebugUnitTest :feature-reminder:testDebugUnitTest --no-daemon

# 构建 Debug APK（产物自动同步至 APKS/HyperEnhanced-debug.apk）
.\gradlew.bat :app:assembleDebug --no-daemon
```

> 说明：Windows 环境下若 Gradle 需访问用户级缓存目录 `D:\Libs\gradle` 或网络依赖，请确保环境权限与临时代理参数（如 `"-Dhttp.proxyHost=127.0.0.1"`）配置正确，勿将本机代理写入仓库 `gradle.properties`。

### 7.3 Git 提交规范
- 每个验证通过的小里程碑立即执行原子化 Conventional Commit（`feat:`、`fix:`、`refactor:`、`docs:`、`chore:`），保持工作区干净可回退。
- 未经用户明确指令，不得推送到远程仓库。
