# HyperEnhanced UI 设计与交互规范

> 本文档面向 **HyperEnhanced** 全部 UI 页面、组件库与交互流程，融合 **Google Material Design 3（含 M3 Expressive）**、**Apple Human Interface Guidelines (HIG)**、**WCAG 2.1 AA** 与 **Android Edge-to-Edge / Predictive Back** 四项规范，并立足 MIUIX 组件体系落地执行。

---

## 1. 文档定位与四项规范基准

| 规范基准 | 核心取向与工程落点 |
|---|---|
| **Google Material Design 3（含 M3 Expressive）** | 48dp 优先触控区、强容器状态反馈、语义色角色分级（`Error` / `ErrorContainer`）、吸顶滚动层级分隔、显性空态恢复操作、Snackbar 时长与避让 |
| **Apple Human Interface Guidelines (HIG)** | 44pt 最低触控底线、信息密度克制与清晰层级（Clarity）、简洁占位与独立等高胶囊按钮、破坏性操作二次确认与语义隔离、一致的触觉反馈 |
| **WCAG 2.1 AA** | 正文与小字号文本对比度 `>= 4.5:1`、禁止仅靠颜色传达状态、完整无障碍语义角色（`Role` / `stateDescription` / `LiveRegion`）与无重复朗读 |
| **Android Edge-to-Edge / Predictive Back** | 透明系统栏、统一 IME 键盘避让、单实例系统栏刷新、所有覆盖态与未保存编辑页接入 `BackHandler` |

与功能架构规范配合阅读：[feature-development-spec.md](./feature-development-spec.md)。

### 1.1 复杂 UI 改造 4 步协作闭环
涉及复杂页面布局重构、视觉层级调整、导航结构变动或多方案交互权衡的 UI 改造，默认按以下 4 步闭环推进：
1. **真机截屏诊断**：针对用户反馈“某页怪怪的”的页面，先结合真机截屏与源码列出具体视觉/交互病灶（挤窄、折行、叠字、割裂、热区不足等）。
2. **HTML 多方案与微调对比**：动代码前，使用全局 `miuix-html-preview` Skill（紧凑 JSON spec + 共享模板，不重复手写 CSS/JS）输出「现状 vs 2~3 个备选方案」，默认支持浅/深色切换、关键交互态预设及**细节微调开关**（信息密度 / 卡片圆角 / 卡片描边等），供用户边点边拍板。
3. **轻量真机手感验收**：按选定方案改完 Compose 后，优先通过 `:app-ui:installDebug` 轻量预览壳（或用户手动安装）在主力真机实测字体、圆角、深浅色、模糊、软键盘与侧滑返回手势。
4. **原子提交 & 合批正式打包**：单页验透且 `:ui:shell:testDebugUnitTest` 零回归后再做原子化 Git 提交，并按需合批构建正式 `privateStable` APK。

---

## 2. 触控目标与手势规范（Hit Targets & Gestures）

### 2.1 最小触控目标与间距
- **最低底线**：所有可交互元素的触控热区必须 `>= 44.dp`（对齐 Apple HIG `44pt × 44pt`）；高频按钮、主操作、反馈提示与折叠头优先达到 `48.dp`（对齐 M3 `48dp × 48dp`）。
- **视觉紧凑补偿**：胶囊、小按钮或图标视觉尺寸较小时，必须在外层叠加透明热区（`sizeIn(minWidth = 44.dp, minHeight = 44.dp)` 或 `heightIn(min = 44.dp)`），严禁出现 `24–30dp` 裸可点击文本或图标。
- **相邻间距**：同排可点击控件间距 `>= 6.dp`（推荐 `8.dp`），防止误触相邻动作（尤其是「移除 / 删除」紧邻「上移 / 下移」）。
- **边界禁用态**：步进器（如 `-5` / `+5`）或排序按钮达到边界时，必须禁用点击并将内容透明度降低至合理可读区间（步进器 `0.38f`，排序文字/图标 `>= 0.45f`），避免点击无响应但仍触发缩放动画。

### 2.2 整行交互与拖拽排序
- **开关与单选行**：列表中的开关行与单选色块必须支持整行/整块点击，并声明对应语义角色：
  - 开关行：`Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = ...)`
  - 单选色块/选项：`Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = ...)`
  - 颜色选择器在窄屏下应使用 `FlowRow` 自动换行，避免挤压或溢出。
- **拖拽排序保护**：参考 [DragAndDrop.kt](../ui/shell/src/main/kotlin/com/hyper/enhanced/ui/shell/sections/sysui/DragAndDrop.kt)：
  - 必须传入 `canDrag: (Int) -> Boolean` 过滤说明卡、分组标题等非排序头部项（防止拖动头部误移槽位）；
  - 必须传入 `onDragStart` 触发起手触觉反馈，跨项交换时触发 `haptics.tick()`。

---

## 3. 色彩对比度与破坏性操作分级（WCAG 2.1 AA & M3 Color Roles）

### 3.1 对比度硬门禁
- 常规文本与小字号状态徽章（`11–12.sp`）在深、浅色模式下前景色与实际渲染底色的对比度必须 **`>= 4.5:1`**。
- 已验证的浅色模式状态徽章基准色（见 [HyperStatusComponents.kt](../core/design/src/main/kotlin/com/hyper/enhanced/design/HyperStatusComponents.kt) 与 [HomeAppsTab.kt](../ui/shell/src/main/kotlin/com/hyper/enhanced/ui/shell/shell/HomeAppsTab.kt)）：
  - `ACTIVE`（已激活 / 工作中）：前景色 `#145E26`
  - `PARTIAL`（部分激活 / 已受限 / 未适配）：前景色 `#7A4700`
  - `DISABLED`（未开启 / 已停用）：前景色 `#525866`
- **禁止仅靠颜色传达状态**：状态表达必须同时具备文字标签或语义图标（例如使用 `HyperStatusBadge`），避免只画红/绿小圆点。

### 3.2 破坏性操作风险分级与二次确认
严禁对破坏性或高影响操作使用普通品牌主色（`ButtonDefaults.textButtonColorsPrimary()`），必须统一调用 `:core:design` 中的分级语义配色（见 [HyperStatusComponents.kt](../core/design/src/main/kotlin/com/hyper/enhanced/design/HyperStatusComponents.kt)）：

| 风险等级 | 典型场景 | 按钮配色函数 | 视觉样式 | 门禁要求 |
|---|---|---|---|---|
| **高危不可逆**（M3 `Error`） | 冷重启手机、删除日历合订集、全部停用闹钟、清空屏蔽/置顶名单、恢复默认识别名单、清理缓存/日志、重置全部模板数据 | `hyperDestructiveTextButtonColors()` | 实心红底白字（浅 `#D93025` / 深 `#E5484D`） | **必须二次确认** `OverlayDialog` |
| **中危可恢复**（M3 `ErrorContainer`） | 重启 SystemUI、重启常规作用域、强制停止宿主、清除单个自定义 SVG、解锁系统核心 Scheme、重置图标顺序 | `hyperWarningTonalTextButtonColors()` | 柔和红底深红字（浅 `#FDECEE` / `#B71C1C`；深 `#3F1D21` / `#FF9AA0`） | **必须二次确认** `OverlayDialog` |

- **语义隔离**：严禁将高影响/破坏性动作放在弹窗左下角并命名为中性「全部关闭」等容易与「关闭弹窗」混淆的文案；弹窗底栏左侧应固定为「取消」或「关闭」。

#### 3.2.1 高风险容器表面样式与入口防误触
除了按钮配色分级，涉及底层挂载、系统关键协议、硬件/指纹校准、模块冲突与运行错误的高风险区域与入口，必须统一使用 [HyperCard.kt](../core/design/src/main/kotlin/com/hyper/enhanced/design/HyperCard.kt) 的语义表面样式（保持 `>= 4.5:1` 文本对比度，禁止仅靠颜色传达状态）：

| 表面样式 | 浅色底 / 描边（`1.dp`） | 深色底 / 描边（`1.dp`） | 警示标题色（浅 / 深） | 典型场景 |
|---|---|---|---|---|
| `HyperCardSurfaceStyle.Danger` | `#FDF0F1` / `#D93025` (28%) | `#2E171A` / `#FF8A90` (32%) | `#B71C1C` / `#FF8A90` | 指纹校准顶部警示卡、解锁受保护系统核心 Scheme、Scheme 已解锁摘要、后端模块 `ERROR`/`VERSION_MISMATCH`、HMA-OSS / PIF 错误卡 |
| `HyperCardSurfaceStyle.Warning` | `#FFF6E6` / `#B45309` (28%) | `#2D2212` / `#F5B94C` (32%) | `#7A4700` / `#F5B94C` | 指纹校准与回滚操作卡、`mounts.d` 挂载状态卡、独立版 SuperLyric 冲突提示卡、后端模块入口常态提示 |

- **一级页入口防误触**：首页等一级列表中的高危功能入口（如「超声波指纹校准」），应在行背景、图标容器与前景色同步弱红突出，并叠加显式文字 `HyperStatusBadge("高风险")`，让用户在点入二级页前即可明确感知风险；`HyperCard` 选中态（`selected = true`）仍优先展示 `1.5.dp` 主题主色描边。
- **独立拆分高危开关**：如「解锁受保护的系统核心 Scheme」必须从普通设置卡中拆出，单独置于 `HyperSmallTitle("高风险操作（慎用）")` 与 `HyperCardSurfaceStyle.Danger` 卡片中。

---

## 4. Hero 卡片、图标语义与信息密度（Apple HIG Clarity & M3 Expressive）

### 4.1 Hero 状态卡片结构
- **精简固定 2 行主信息**：
  - 第 1 行：主状态标题（**禁止使用中圆点 `·` 拼接**，如 `已激活`、`部分激活`、`完全适配`）+ 同色系胶囊工作状态徽章 `HyperStatusBadge`（如 `工作中`、`已受限`、`已停止`、`未工作`、`未适配`、`待命中`）。
  - 第 2 行：单行精简摘要（首页合并为 `ROOT · LSPosed API $lspApi` 或缺失项提示，移除冗余 `Rust Runtime` 行；详情页采用状态摘要型，如 `已开启 N 项增强 · 版本 $ver`、关闭态 `点击卡片开启总开关`、子项未开 `已启用总开关，请勾选下方子项`，不再在 Hero 卡片中展示适配版本号）。
- **详情页异常区**：仅展示 **1 条核心原因** `statusHint`（无前缀圆点），移除冗长的 `LSPosed 已勾选：...` 列表。
- **右侧水印图标统一**：[HyperStatusComponents.kt](../core/design/src/main/kotlin/com/hyper/enhanced/design/HyperStatusComponents.kt) 中的 `HyperHeroWatermarkIcon` 对全部 5 种状态共用统一 `88.dp` 圆形外框（`5.5.dp` 描边）与 `44.dp` 内部符号尺寸（`OK` / `Close1` / `Power` / `Refresh` / 无外圈圆角感叹号 `!`）。

### 4.2 图标语义一致性
- **`MiuixIcons.Symbol.Next`（右箭头 `>`）**：仅用于钻取跳转至下一级页面，**严禁用于重置默认值**。
- **滑块参数重置**：统一使用 `MiuixIcons.Symbol.Refresh`，且**仅在当前值偏离默认值时**显示重置图标并允许点击重置；处于默认值时仅展示纯数值。

### 4.3 自研卡片组件、并列模块等宽等高卡片与操作按钮对齐规范
- **统一使用自研 `HyperCard`，禁用 `HyperCeilerCard`**：全仓卡片统一调用 `:core:design` 的纯 Compose 自绘 `HyperCard`（默认 `16.dp` 圆角 + `surfaceContainer` 底色 + **常驻 `0.5.dp` 极细描边**，浅色 `6%` 黑 / 深色 `8%` 白；选中态 `1.5.dp` 主色描边；不强加 `fillMaxWidth()`）。
- **同级模块禁止一上一下堆叠**：同一页面内的同级并列核心模块/状态摘要卡（如「隐藏」页的 `HMA-OSS` 与 `PIF 指纹`），必须统一使用 **`HyperEqualWidthCardRow`** 双列等宽等高容器（内部锁定 `IntrinsicSize.Min` + 双列 `weight(1f).fillMaxHeight()`），禁止将同级模块一上一下拉成超长垂直瀑布。
- **按钮区严格等宽对齐，禁止锯齿排布**：卡片内的多按钮操作区必须保持每行等宽（推荐 `2×N` 网格，每行 2 个 `Modifier.weight(1f).heightIn(min = 44.dp)`），严禁出现“上 1 下 2”、“上 2 下 3”或“上 2 下 1”等不等宽锯齿排布。
- **弹窗按钮排布一致**：`OverlayDialog` 含 2 个按钮时同行等宽 2 列（左「取消」，右确认）；含 3 个按钮时统一采用等宽通栏竖排（每个按钮 `Modifier.fillMaxWidth().heightIn(min = 44.dp)`，顺序：主操作 → 次/警示操作 → 取消），严禁“上 2 下 1”混排。

---

## 5. 搜索栏、筛选排序与分段 Tab 规范（TopBar Collapse & Sliding Tabs）

### 5.1 全仓统一：TopAppBar 顶栏收纳模式
主页（`HomeAppsTab`）与全部二级列表页（`SchemeManagerScreen`、`IntentFilterAppsScreen`、`IntentPinnedAppsScreen`、`HmaOssEditorScreens`、`XiaoAiMusicSourcesScreen`）统一复用 [AppPickerComponents.kt](../ui/shell/src/main/kotlin/com/hyper/enhanced/ui/shell/settings/AppPickerComponents.kt) 中的顶栏收纳组件套装：
- **默认浏览态零割裂**：不在顶部说明卡/Hero 卡与内容之间常驻吸顶搜索栏。
- **顶栏收纳入口（`TopBarSearchAndFilterActions`）**：搜索（`MiuixIcons.Symbol.Search`）与合并后的筛选/排序菜单（`OverlayIconDropdownMenu` + `MiuixIcons.Symbol.Filter`）收纳至 `TopAppBar` 右侧 `actions`，热区均 `>= 44.dp`。激活非默认筛选或排序时，图标切换主色底并叠加状态圆点。
- **按需展开原生 `SearchBar`（`ExpandableTopSearchBar`）**：点击搜索图标后，在 `TopAppBar` 下方展开全宽原生 MIUIX `SearchBar` +「取消」按钮，并隐藏顶部摘要/Hero 卡以直达结果；必须接入 `BackHandler(enabled = isSearchExpanded || searchQuery.isNotEmpty())`，确保侧滑返回先收起搜索栏。
- **轻量状态条（`ActiveFilterStatusStrip`）**：仅当搜索态或筛选/排序非默认时，在列表上方展示一行主题色胶囊提示（含匹配数、当前筛选/排序）与一键「重置」按钮。
- **无顶栏弹窗例外**：如 `CallerAppPickerDialog` 等无 `TopAppBar` 的弹窗继续复用内联 `AppListFilterBar` / `ListFilterSortBar`。

### 5.2 分段 Tab 滑块规范（Dock 同源物理反馈）
- 主页与二级页的分段 Tab 统一复用 [AppPickerComponents.kt](../ui/shell/src/main/kotlin/com/hyper/enhanced/ui/shell/settings/AppPickerComponents.kt) 中的 **`HyperSlidingTabRow`**（底层基于 MIUIX `GlassSegmentedTabRow`），支持与底部 Dock 栏一致的**按住跟手拖动、边缘弹簧拉伸形变、按压加深**及索引切换 `haptics.tick()` 反馈；配合内容区 `AnimatedContent` 方向性 Folme 物理弹簧切换（`HyperMotion.SpatialSpring` + `EffectSpring`）。

### 5.3 通用要求：滚动收键盘与可操作空态
- 列表中统一添加：
  ```kotlin
  LaunchedEffect(listState.isScrollInProgress) {
      if (listState.isScrollInProgress) {
          focusManager.clearFocus()
      }
  }
  ```
- 日志类页面（如 `DeveloperOptionsScreen`）的自动滚底逻辑必须仅在搜索词为空（`normalizedQuery.isEmpty()`）时触发，防止输入筛选词时强制将搜索框滚出视野。
- 因搜索或筛选无匹配结果时，必须提供一键恢复操作（复用 `EmptyFilterResultCard` 或首页 `HomeEmptyFilterCard`）。

---

## 6. 弹窗、Bottom Sheet、反馈与 Edge-to-Edge

### 6.1 底部弹窗（Bottom Sheet）
参考 [NativePickerSheetFrame.kt](../core/design/src/main/kotlin/com/hyper/enhanced/design/NativePickerSheetFrame.kt)：
- 必须具备联动 `Scrim` 半透明遮罩（点击遮罩触发平滑退场关闭）、拖拽手柄与标题区下拉关闭手势（避免与内部 `verticalScroll` 冲突）及退场动画。
- 必须同时包含 `statusBarsPadding()`、`navigationBarsPadding()`、`imePadding()`，并使用 `BoxWithConstraints` 按屏幕高度比例（如 `min(560.dp, maxHeight * 0.78f)`）限制内容滚动区高度。
- 防点击穿透必须使用 `Modifier.pointerInput(Unit) { detectTapGestures {} }`，**严禁使用空 `.clickable(onClick = {})`**（否则 TalkBack 会把整个面板误读为按钮）。

### 6.2 对话框（Dialog）与未保存编辑保护
- **含输入控件的 `OverlayDialog`**：必须附加 `.imePadding()`，内部列表使用 `weight(1f, fill = false)` 配合 `heightIn(max = ...)`，确保软键盘弹出时底部操作按钮不被遮挡。
- **长文弹窗**（协议、开源声明等）：滚动容器仅包裹正文（并设置 `heightIn(max = 380.dp)`），底部的「我知道了」等确认按钮必须固定在滚动区域之外（参考 [AboutScreen.kt](../ui/shell/src/main/kotlin/com/hyper/enhanced/ui/shell/settings/AboutScreen.kt) 与 [LegalAndOnboarding.kt](../ui/shell/src/main/kotlin/com/hyper/enhanced/ui/shell/settings/LegalAndOnboarding.kt)）。
- **未保存编辑保护**：排序、表单等需点击「保存」才落盘的页面（如 [SystemUiIconPositionScreen.kt](../ui/shell/src/main/kotlin/com/hyper/enhanced/ui/shell/sections/sysui/SystemUiIconPositionScreen.kt)），必须：
  - 使用 `derivedStateOf` 计算 `hasUnsavedChanges`，无修改时禁用「保存」按钮；
  - 通过 `BackHandler(enabled = hasUnsavedChanges)` 与顶栏返回共用退出确认弹窗，提供三向选项：**保存并退出 / 放弃更改（警示色） / 取消**。

### 6.3 瞬态反馈提示（Feedback Pill）
参考 [HyperFeedback.kt](../core/design/src/main/kotlin/com/hyper/enhanced/design/HyperFeedback.kt)：
- 内置 `.navigationBarsPadding()` 与 `.imePadding()`；根路由底部偏移留出充足间隙（`96.dp`），不与底部导航栏重叠。
- 容器最小高度 `48.dp`，声明 `clickable(onClickLabel = "关闭提示")` 及 `semantics { liveRegion = if (isError) LiveRegionMode.Assertive else LiveRegionMode.Polite }`。
- 自动消失时长统一通过 `resolveFeedbackTimeoutMillis(text, isError)` 获取基线（常规 `3500ms`，错误或 ≥20 字长文案 `5000ms`），并经 `LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(...)` 动态适配无障碍用户。

### 6.4 Edge-to-Edge 与系统栏刷新
- 参考 [HyperAppTheme.kt](../core/design/src/main/kotlin/com/hyper/enhanced/design/HyperAppTheme.kt)：系统栏风格仅在 `LaunchedEffect(activity, effectiveDark, applySystemBars)` 中更新，禁止放在无条件 `SideEffect` 中反复触发。
- 同一 Activity 内若存在辅助/叠加的 `HyperAppTheme`（如调试浮层），必须传入 `applySystemBars = false`，避免双实例互相覆盖系统栏。
- 重看引导页等全屏覆盖态必须由 `BackHandler` 兜底逐层退出（参考 [HyperEnhancedRoot.kt](../ui/shell/src/main/kotlin/com/hyper/enhanced/ui/shell/shell/HyperEnhancedRoot.kt)）。

---

## 7. 无障碍与触觉反馈规范（Accessibility & Haptics）

### 7.1 TalkBack / 屏幕阅读器语义
- **图标去重复朗读**：与紧邻标题/应用名重复的装饰性图标或应用图标必须设置 `contentDescription = null`。
- **滑块与折叠控件**：
  - 所有 `Slider` 必须声明 `semantics { contentDescription = title; stateDescription = valueText }`；
  - 折叠触发头必须声明 `semantics(mergeDescendants = true) { stateDescription = if (expanded) "已展开" else "已收起" }`。
- **操作上下文**：微调/删除按钮（如 `↑` / `↓` / `移除` / `-5` / `+5` / 颜色圆点）的 `contentDescription` 必须包含对象名称或字段名（如 `"上移 ${label}"`、`"课前提醒 减少 5 分钟"`）。
- **本地化文案**：禁止向用户界面直接输出代码枚举名（如 `OK`、`PARTIAL`、`FAILED`、`UNKNOWN`）。

### 7.2 触觉反馈统一约定
统一通过 `rememberHyperHaptics()` 触发：

| 交互类型 | 调用方法 |
|---|---|
| 页面跳转、展开菜单、打开确认弹窗 | `haptics.tap()` |
| 开关切换、滑块跨步、步进微调、排序交换、筛选选中 | `haptics.tick()` |
| 保存配置、提交导入、同步生效、常规确认 | `haptics.confirm()` |
| 确认删除、放弃未保存更改、全部停用、操作被拦截 | `haptics.reject()` |

---

## 8. 迭代交付 UI 自检清单

每次新增或改造 UI 页面/组件，提交前请逐项核对：

1. [ ] 所有可点击区域均 `>= 44.dp`（高频/主操作优先 `48.dp`），相邻按钮间距 `>= 6–8.dp`。
2. [ ] 高危操作使用 `hyperDestructiveTextButtonColors()`，中危操作使用 `hyperWarningTonalTextButtonColors()`，且均具备二次确认。
3. [ ] 弹窗左下角未把危险动作伪装成「关闭 / 取消」。
4. [ ] 浅/深色模式下文本与小字号状态徽章对比度均 `>= 4.5:1`，且无纯颜色传达状态。
5. [ ] 重置默认图标统一为 `Refresh`（仅在值非默认时可点），未使用 `Next` 右箭头。
6. [ ] 主页与全部二级列表页已统一使用 TopAppBar 顶栏收纳搜索/筛选/排序（`TopBarSearchAndFilterActions` + `ExpandableTopSearchBar` + `ActiveFilterStatusStrip` + `BackHandler`）；无顶栏弹窗复用 `AppListFilterBar`；分段 Tab 统一使用支持 Dock 风格跟手拖动的 `HyperSlidingTabRow`。
7. [ ] 含输入框的弹窗与 Sheet 已附加 `.imePadding()`；长文弹窗操作按钮已固定在滚动区外。
8. [ ] 未保存编辑页与全屏覆盖态已接入 `BackHandler` 防静默丢失/误退 App。
9. [ ] 紧邻文本的图标 `contentDescription = null`；`Slider`、折叠头、微调按钮语义完整；无裸露英文枚举。
10. [ ] 触觉反馈按 `tap / tick / confirm / reject` 统一使用；无新增 deprecated API 告警。
11. [ ] 全仓卡片统一使用自研 `HyperCard`（纯 Compose 自绘 + 常驻 `0.5.dp` 极细描边）；同级并列模块使用 `HyperEqualWidthCardRow` 等宽等高双列排布（无一上一下堆叠）；多按钮操作区严格 `2×N` 等宽对齐；含 3 个按钮的弹窗统一等宽通栏竖排（无“上 2 下 1”或锯齿排布）。
12. [ ] 涉及复杂布局重构或多方案权衡的 UI 改造，开工前已提供可交互 HTML 视觉对比原型并获用户确认。
