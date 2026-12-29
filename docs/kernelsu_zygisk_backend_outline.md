# KernelSU Zygisk 后端模块规划大纲

- **规划日期**：2026-12-29
- **适用基线**：HyperEnhanced `v1.1.0-RC1`（HyperOS 4 / Android 17，`arm64-v8a`）
- **文档定位**：面向实现阶段的规格大纲（仅定义目标、架构边界、模块结构、安全红线与验收标准，具体实现交由 AGY 执行）

## 1. 目标与定位

1. **提前打通 KernelSU 可刷入 Zygisk 后端管线**：构建独立可刷入的 KernelSU 模块产物（输出至 `APKS/HyperEnhanced-Zygisk-<channel>.zip`），兼容 KernelSU + Zygisk Next / ReZygisk，为后续需要早期原生注入或特权守护进程的增强功能提供统一底座。
2. **与现有能力清晰分工**：
   - 与 `:native-runtime`（LSPosed `native_init`）解耦并存，互不抢占状态文件；
   - 与仓内遗留的 `hma-zygisk`（AGPL-3.0）严格隔离，**不复用其 AGPL 代码**，保持 HyperEnhanced 自研后端许可证纯净。
3. **首期以“最小闭环骨架 + 心跳探针”验收**：M1 阶段不堆砌重业务 Hook，仅落地可插拔目标注册框架、Companion 通信、配置读取与健康状态上报，跑通「编译打包 → KernelSU 刷入 → Zygisk 加载 → 主 App 识别版本与绿灯状态」全链路。

## 2. 模块结构与产物大纲

### 2.1 构建与目录边界
- 建议作为独立构建单元（如 `:zygisk-backend` 或独立 `includeBuild` 子工程，不污染 L0–L2 主 App 依赖图；严禁被 `:ui:*` 或 `:app-ui` 依赖）。
- 产物统一归档至 `APKS/`（`HyperEnhanced-Zygisk-debug.zip` / `private-stable` / `public-stable`），与主 App 版本号保持同步或独立声明 `moduleApiVersion` 以便双向兼容校验。

### 2.2 KernelSU 模块包结构
- `module.prop`：声明模块 ID（如 `hyper_enhanced_zygisk`）、名称、版本、`versionCode` 与描述。
- `customize.sh`：安装期环境校验（架构仅 `arm64-v8a`、Android 15+/API 35+、KernelSU / Zygisk 环境提示）与权限设置。
- `post-fs-data.sh` / `service.sh`：最小化初始化配置与状态目录（如 `/data/system/hyper_enhanced/` 权限校验），严禁执行耗时阻塞逻辑。
- `zygisk/arm64-v8a.so`：Zygisk 主模块动态库（同时包含 Module 与 Companion 入口）。

### 2.3 C++ 内部三层可插拔架构（对齐 `:native-runtime` 风格）
- **`core/`（底座层）**：Zygisk API 封装、非目标进程自动卸载（`DLCLOSE_MODULE_LIBRARY`）、安全熔断开关、配置加载、Companion Unix Socket 通信协议、原子状态写盘（`.tmp` + `rename`）与脱敏日志。
- **`targets/<feature>/`（可插拔业务层）**：单向依赖 `core/`，通过显式注册表接入 `preAppSpecialize` / `postAppSpecialize` / `preServerSpecialize` / `postServerSpecialize` 钩子；M1 仅注册内置 `health_beacon` 探针目标用于验证链路。
- **`companion/`（特权守护层）**：在 Root 上下文按需响应模块请求（读取受保护配置、落盘全局健康状态、提供受限白名单能力），严格限制协议指令集，严禁开放任意命令执行。

## 3. 与主 App 的契约对接

| 接入点 | 职责边界 |
| :--- | :--- |
| **配置共享** | 复用 `/data/system/hyper_enhanced/hook_config.json`（或独立的 `zygisk_config.json` 子段），由主进程通过既有 `HostConfigSyncPort` 写入，Zygisk 后端只读消费。 |
| **独占健康状态** | Zygisk 后端原子写出独立状态文件（如 `/data/system/hyper_enhanced/zygisk_status.json`），记录 `moduleVersion`、`apiVersion`、`active`、`loadedTargets`、`ts` 与 `error`。 |
| **主 App 识别与展示** | 在 `:platform:diagnostics` / `AppCompositionRoot.allHealthProbes` 接入 Zygisk 探针，`:data:api` 增加只读状态模型（未安装 / 已激活 / 版本不匹配 / 异常），在主页环境卡片或「设置 → 开发者选项」展示状态，并在 `:data:template` 同步补齐模板状态。 |

## 4. 安全、稳定性与构建红线

1. **零残留卸载原则**：在 `preAppSpecialize` 识别非目标包名、全局开关关闭或命中熔断开关时，必须立即调用 `setOption(DLCLOSE_MODULE_LIBRARY)` 卸载自身，确保对无关应用零内存与性能占用。
2. **16KB 页对齐与符号隐藏**：强制 `arm64-v8a`、`-Wl,-z,max-page-size=16384`、`-fno-exceptions -fno-rtti`、`-Wall -Wextra -Werror`，通过 `exports.map` 仅导出 Zygisk 标准入口符号，避免符号冲突。
3. **防变砖与安全模式熔断**：支持 KernelSU 禁用标记与应急熔断文件（如 `/data/system/hyper_enhanced/zygisk_disable`）；异常初始化一律 fail-open 静默降级并写错误状态，严禁导致 `zygote` 或 `system_server` 崩溃。
4. **架构与双包隔离红线**：更新 `VerifyModuleDependenciesTask` 对新模块的分类规则（若纳入主 `settings.gradle.kts`），确保 `:verifyModuleDependencies` 与 `ArchitectureGuardTest` 保持 0 违规，`:app-ui` 保持 0 `.so` / 0 Root / 0 Zygisk。

## 5. 验收标准

- 一条 Gradle 命令即可产出可刷入的 `APKS/HyperEnhanced-Zygisk-*.zip`，经 `readelf` 校验 `arm64-v8a.so` 满足 16KB 页对齐且仅导出预期 Zygisk 入口符号。
- 在 KernelSU（配合 Zygisk Next / ReZygisk）刷入重启后，系统正常开机无崩溃，非目标进程日志确认触发 `DLCLOSE_MODULE_LIBRARY`。
- Zygisk Companion 正常响应并原子写出 `zygisk_status.json`，主 App 可准确识别已安装版本与激活状态，版本不匹配或未刷入时状态提示清晰。
- `./gradlew.bat :verifyModuleDependencies --no-daemon`、`ArchitectureGuardTest` 与 `:app-ui:assembleDebug` 全部通过。
