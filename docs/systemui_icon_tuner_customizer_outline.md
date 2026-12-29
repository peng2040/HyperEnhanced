# 系统界面：图标调整与图标美化规划大纲

- **规划日期**：2026-12-29
- **适用基线**：HyperEnhanced `v1.1.0-RC1`（五层单向依赖架构，HyperOS 4 / Android 17）
- **上游来源**：[HowieHChen/XiaomiHelper](https://github.com/HowieHChen/XiaomiHelper)（Hyper Helper，GPL-3.0，最新 `master` 已迁移至 `libxposed` API 并适配 Android 17 / HyperOS 4.0.0）
- **文档定位**：面向实现阶段的规格大纲（仅定义目标、范围、模块边界、安全红线与验收标准，具体实现交由 AGY 执行）

## 1. 目标与范围

1. **能力移植**：基于 [HowieHChen/XiaomiHelper](https://github.com/HowieHChen/XiaomiHelper) 的 `com.android.systemui` 模块，移植其「图标调整（Icon Tuner）」与「图标美化 / 图标定制（Icon Customizer / CustomIcon）」核心能力（参考 [Releases 更新说明](https://github.com/HowieHChen/XiaomiHelper/releases)）。
2. **作用域零扩张**：目标宿主仅涉及 `com.android.systemui`（已在 `scope.list` 与 `HostCatalogRegistry` 中，**零新增 LSPosed 作用域**）；独立模块冲突包名 `dev.lackluster.mihelper` 已登记在 `AppCompositionRoot.standaloneConflictPackages`，直接复用。
3. **核心功能边界**（AGY 实现前须直接核对上游 `master` 真实源码并补齐全部子项）：
   - **图标调整（Icon Tuner）**：状态栏图标显隐控制（含忽略系统设置）、组合图标、状态栏图标左移/位置与优先级调整、电池指示器显示模式等。
   - **图标美化 / 定制（Icon Customizer / CustomIcon）**：双排信号图标、信号图标宽度调整及状态栏图标样式定制等。

## 2. 移植原则与模块落位

- **原样移植 + 薄胶水（遵守 `feature-development-spec.md` 第 1.3 条）**：直接参阅上游 `master` 真实源码，尽量原样保留已验证的 SystemUI Hook 核心逻辑，仅编写薄胶水层对接 HyperEnhanced 的三层开关门禁、`HostConfigStore` 与 `HostStatusWriter`，严禁凭摘要脑补重写。

| 模块 | 职责边界 |
| :--- | :--- |
| `:features:systemui-icons`（或 `:features:system-tweaks` 独立子包） | 承载 SystemUI 图标调整与美化 Hook 插件（视上游代码体量与资源规模决定是否独立成模块），仅依赖 `:core:hook-java` / `:core:contract` / `:core:logging`，实现 `FeatureHookPlugin` 并注册至 `:entry-xposed`。 |
| `:data:api` / `:data:local` / `:data:template` | 新增独立偏好切片（如 `SystemUiIconPrefsSlice`），接入 `SharedPrefsDataSource`、`HostConfigJsonCodec`（同步更新 `HookConfigJsonCompatibilityTest`）与 `:data:template` 的 5 套预设场景。 |
| `:ui:shell` | 在「系统界面」详情页新增「图标调整」与「图标美化」入口及对应二级配置页，严格使用 MIUIX 原生组件，零 Root / Xposed / `PackageManager` / 业务域依赖。 |
| `:app` | 在 `AppCompositionRoot.allHealthProbes` 登记新增的 SystemUI 图标独立健康探针，并确认 `HostConfigOrchestrator` 覆盖 `com.android.systemui` 所需的 CE/DE 同步路径。 |
| `:app-ui` | 接入模板偏好切片，确保新页面在纯 UI 预览模式下可完整交互，保持 0 `.so` / 0 Xposed / 0 Root。 |

## 3. 安全、生效与合规红线

1. **三层门禁与零副作用**：Hook 入口首行校验 `globalEnabled && systemUiMasterEnabled && subSwitch`；全部关闭时立即返回、严禁注册任何 Hook 或加载 DexKit，并写出正常跳过状态覆盖历史失败记录。
2. **独占健康状态文件**：为图标调整/美化分配独立 `unitId` 与独占状态文件，与现有 `media_volume_steps_systemui` 严格隔离，严禁合写同一状态 JSON。
3. **重启生效边界**：配置变更后通过 `HyperFeedbackPillOverlay` 引导用户走主页电源菜单「重启 SystemUI」生效，**严禁将 `com.android.systemui` 混入常规批量强停**（受 `RootHardSafety` 保护）。
4. **GPL-3.0 版权与留痕**：完整保留上游源码版权头与 GPL-3.0 声明，并在 `AboutScreen.kt` 的 `INTEGRATED_MODULES` 与「开源协议与版权声明」弹窗中登记 Hyper Helper（HowieHChen · GPL-3.0）。

## 4. 验收标准

- `./gradlew.bat :verifyModuleDependencies --no-daemon` 与 `ArchitectureGuardTest` 保持 0 违规。
- `ScopeManifestConsistencyTest` 与 `HookConfigJsonCompatibilityTest` 全部通过。
- `:app-ui:assembleDebug` 保持 0 `.so` / 0 Xposed / 0 Root，新页面在 5 套模板场景下均可正常渲染与交互。
- 关闭总开关或子开关并重启 SystemUI 后，状态栏完全恢复原生且零残留副作用；开启后各项图标调整与美化在 HyperOS 4 正常生效，主进程健康探针显示绿色正常。
