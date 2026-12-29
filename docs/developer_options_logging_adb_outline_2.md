# 开发者选项：日志、调试与命令行 CLI 管理模块规划大纲

- **规划日期**：2026-12-29
- **适用基线**：HyperEnhanced `v1.1.0-RC1`（五层单向依赖架构 + KernelSU Zygisk 后端）
- **文档定位**：面向 AGY 实现阶段的规格大纲（仅定义目标、范围、命令与契约边界、安全红线与验收标准，不展开具体实现代码）

## 1. 目标与范围

1. **悬浮调试按钮受控化**：将主页右下角 `DebugFloatingTrigger` 纳入「设置 → 开发者选项」开关控制，并解耦 `HyperDebugDrawer` 与 `BuildConfig.DEBUG` 的强绑定。
2. **日志入口统一收口**：将散落在主页与各宿主详情页的原始日志、日志开关及零散调试信息全部收回「设置 → 开发者选项 → 日志」。
3. **跨进程日志与诊断闭环**：打通「主进程日志 + Root 审计 + 白名单宿主 `logcat` + Hook 耗时/熔断观测 + Zygisk 后端探针 + 一键脱敏诊断包」。
4. **命令行 CLI 管理模块（`hectl`）**：替代局限性较大的纯 ADB `content call` 长命令交互，提供**本机终端（Termux / Root Shell）、`adb shell` 与 PC 端通用**的结构化 CLI 管理工具，并支持主 App 未启动/崩溃时的离线急救与流式日志跟踪。

## 2. 功能大纲

### 2.1 开发者选项入口与悬浮按钮控制
- **解锁机制**：`debug` / `privateStable` 默认可见；`publicStable` 默认隐藏，在「关于」页连点版本号解锁（支持再次隐藏/重置）。
- **悬浮按钮开关**：「设置 → 开发者选项」提供「显示右下角调试悬浮按钮」开关（`debug` 默认开，`privateStable` / `publicStable` 默认关；`:app-ui` 预览版默认显示且支持在抽屉内临时隐藏以便截图）。
- **抽屉独立可用**：`HyperDebugDrawer` 展示状态与悬浮按钮解耦，正式版解锁后可从设置页随时拉起诊断抽屉。

### 2.2 统一日志中心（设置 → 开发者选项 → 日志）
- **主页与详情页减法**：主页及各宿主详情页仅保留三态健康胶囊与简短摘要，移除零散原始日志块与独立日志开关；仅在 `FAILED` / `PARTIAL` 时提供「查看相关日志 →」直达跳转并自动预填对应模块 Tag。
- **双侧日志级别与自动回落**：
  - 主进程日志级别（映射 `:core:logging` 既有 `0..3` 级），实时生效；
  - 宿主 Hook 详细日志开关（写入 `hook_config.json` 同步 CE/DE/System），默认关闭，开启时必选自动过期时长（30 分钟 / 2 小时后自动回落），防宿主刷屏。
- **三源聚合查看与筛选**：单页分段切换查看三类记录，均支持按级别胶囊、模块域 Tag（`RootGateway` / `DebugAction` / `CLI` / `Calendar` / `XiaoAi` / `DeskClock` / `Passkey` / `Native` / `SystemUI` / `Zygisk` / `CoolApk` / `Bilibili` / `SuperLyric` / `Fanqie` / `SystemTweaks`）及关键字实时过滤，支持暂停自动滚动、单击复制单条与清空当前缓冲：
  1. **主进程日志**：`RingLogBuffer`（500 条，入库即脱敏）；
  2. **Root 审计日志**：`RootGateway.recentAuditLogs()`（100 条，支持仅看 `-403` 策略拒绝或失败项）；
  3. **宿主进程日志（按需只读抓取，M3）**：经策略保护的固定白名单 Tag `logcat` 抓取，强制经 `LogRedactor` 脱敏。
- **脱敏导出**：全流程零存储权限，支持「复制筛选结果」与「通过系统 SAF 导出完整诊断包」，反馈统一走 `HyperFeedbackPillOverlay`。

### 2.3 调试与健康诊断矩阵（设置 → 开发者选项 → 调试）
- **单元级健康与性能矩阵**：按 `unitId`（含 `system_server` 下多单元、`miui_home` Native 及 `zygisk_status.json` 后端探针）展开展示状态（`OK` / `PARTIAL` / `FAILED` / `UNKNOWN`）、最后写入时间、CE/DE 命中路径、原始 `error`，并联动非阻塞治理指标（`initCostMs`、`slowCalls`、`circuitBroken`）、`XposedService.getScope()` 差异及冲突模块清单。
- **宿主配置审查与重推**：只读预览当前脱敏有效 JSON，展示最近一次配置同步至 `/data/system/hyper_enhanced/` 与各宿主 CE/DE 目录的逐项结果，提供「强制重推全部已安装宿主配置」。
- **高频专项排障（折叠区）**：DexKit 分桶缓存管理、小爱音乐路由最近命中轨迹、课表闹钟/倒计时 Dry-Run 预演。

### 2.4 统一脱敏诊断包标准格式（面向 `publicStable` 反馈）
由 `:platform:diagnostics` 的 `DiagnosticsCollector` 组装为单份结构化 **JSON / Markdown**（默认全部经过 `LogRedactor` 脱敏），包含：**环境头**（系统/应用/渠道/LSPosed/Root/Zygisk）、**脱敏配置快照**、**单元矩阵与宿主版本清单**、**日志与审计摘要**（100 条 Root 审计 + 500 条主进程日志 + 可选白名单 `logcat` 片段）。

### 2.5 命令行 CLI 管理模块（PC-First `hectl`）

#### 运行形态与双模式架构
- **核心定位与受众**：`hectl` 的一等受众是 **PC 端开发者与 LLM Coding Agent**（零手机端依赖、零第三方依赖），位于 `tools/hectl/`（纯 Python 3 标准库，跨 Windows/Linux/macOS 同一套实现），通过极薄包装脚本 `scripts/hectl.ps1` / `scripts/hectl.sh` / `scripts/hectl.cmd` 直接调用。
- **无需刷入 Zygisk 模块**：只要 PC 连接 `adb`，即可直接完整使用在线 IPC 与离线直读双执行平面，并将 `content call` 返回的 `Result: Bundle[{...}]` 自动解包为纯净 JSON。
- **双执行平面**：
  1. **在线应用态（经受控 IPC 通道）**：连接主 App 的 `DebugCommandProvider`（`android.permission.DUMP`，仅 `debug` / `privateStable` 注册），处理需要主进程上下文的指令（开关同步、主进程 `RingLogBuffer`、Root 审计、闹钟预演、小爱路由轨迹、完整 `diag_bundle`）；
  2. **离线急救态（`--offline`，无主 App 依赖）**：主 App 未启动或异常崩溃时，CLI 通过受控白名单只读脚本直接核查各宿主独占状态 JSON、`zygisk_status.json`、比对 `system` 与各宿主 CE/DE `hyper_enhanced_hook_config.json`（size/mtime/SHA-256）、管理应急熔断标记（`/data/system/hyper_enhanced/zygisk_disable`）、执行白名单 Tag 的 `logcat` 流式跟踪、查看 LSPosed 最新日志，以及按白名单安全重启宿主。
- **Agent / 开发者高频复合命令**：`doctor`（一键全量体检）、`smoke <pkg|new|core>`（受控冷启冒烟并核查存活 PID / 状态 JSON / 缓存文件）、`deploy`（装包并带冷启动自动重试执行 `config.sync`）。

#### 标准输出与退出码契约
- 全局选项：`--json`（严格可解析的单对象纯净 JSON，便于 `jq` 与 Agent 直接消费）、`--offline`、`-s / --serial <id>`、`--no-color`、`--help`、`--version`。
- 退出码约定：`0` 成功；`1` 一般执行失败；`2` 参数错误；`3` 权限/鉴权拒绝或策略拦截（`-403`）；`4` 设备或主 App IPC 不可用（可加 `--offline`）；`5` 配置漂移、熔断、`PARTIAL` 或冒烟异常。

#### 子命令树大纲

| 命令组 | 代表子命令 | 说明 |
| :--- | :--- | :--- |
| `status` / `health` | `hectl health [pkg\|unit] [--json]` | 总览环境、单元健康、`initCostMs`/`slowCalls`/`circuitBroken` 与作用域差异 |
| `log` | `hectl log main [--level W] [--tag XiaoAi] [-n 80]`<br>`hectl log host --follow [--tag ...]`<br>`hectl log level <0-3> [--host-verbose 30m]` | 主进程日志筛选、白名单宿主 `logcat` 实时流式跟踪、双侧日志级别与自动回落控制 |
| `audit` | `hectl audit [--denied-only] [--json]` | 查询 `RootGateway` 最近 100 条审计记录 |
| `config` | `hectl config dump \| diff \| sync [pkg\|all] \| export <path> \| import <path>` | 脱敏配置审查、差异比对、强制重推 CE/DE/System、文件导入导出（不触发存储权限） |
| `switch` | `hectl switch list \| get <key> \| set <key> <bool>` | 枚举并修改开关（自动触发宿主配置同步） |
| `host` | `hectl host list \| restart <pkg\|regular>` | 查看宿主版本/安装状态，按白名单安全重启（禁强停 `system`/`systemui`/自身） |
| `dexkit` | `hectl dexkit status \| clear <pkg\|all>` | 查看/清理按版本分桶的 DexKit 缓存 |
| `circuit` | `hectl circuit list \| reset <unitId>` | 查看/重置非阻塞熔断器状态并提示重启对应宿主 |
| `zygisk` | `hectl zygisk status \| enable \| disable` | 查看 Zygisk 后端版本与探针状态，管理应急熔断文件 |
| `diag` | `hectl diag bundle [--format json\|md] [-o <path>]` | 生成并输出统一脱敏诊断包 |
| `xiaoai` / `reminder` | `hectl xiaoai trace`<br>`hectl reminder dry-run [--date YYYY-MM-DD]` | 小爱语音点歌路由命中轨迹、课表闹钟/倒计时只读预演 |
| `ui` | `hectl ui open <route>` / `hectl ui scenario <name>` | 唤起正式版开发者子页（带 Tag 过滤）或切换 `:app-ui` 5 套模板场景 |

### 2.6 核心日志埋点基线（含调试行为审计）
所有关键节点统一通过 `:core:logging` 落入 `RingLogBuffer`（高频正常路径仅在 `DEBUG` 记录，避免刷屏）：
1. **启动与环境**：应用启动、策略冻结结果、LSPosed 激活与作用域变化、Zygisk 后端版本校验。
2. **配置同步**：每次 `hook_config.json` 推送摘要、逐宿主 CE/DE/System 写入结果与耗时。
3. **Hook 生命周期**：三层门禁跳过（`DEBUG`）、DexKit 缓存命中/重扫/超时/失效、初始化耗时、慢调用告警、重入拦截与熔断触发（`WARN` / `ERROR`）。
4. **关键业务动作**：日历 `.ics` 导入/导出结果、小爱课表同步与点歌路由命中、智能闹钟创建/关闭/跳过原因、酷安/B 站适配降级原因。
5. **异常与恢复**：未捕获异常摘要（截断堆栈）、关键资源/权限缺失。
6. **调试行为审计（统一 Tag：`DebugAction` / `CLI`）**：必须记录**来源（UI 设置页 / 调试抽屉 / CLI `hectl` / 在线 IPC）、动作名、目标对象、脱敏参数摘要、结果/退出码与耗时**；涵盖开关/级别/过期时间变更、配置重推、宿主管控、DexKit 清理、熔断重置、Zygisk 应急开关、诊断包导出、清空缓冲（清空后首条自动写入「日志缓冲已清空」），以及所有被鉴权或策略拒绝的非法调用。

## 3. 脱敏规则与模块边界

### 3.1 `LogRedactor` 脱敏清单
- 账号与凭据：Token / Cookie / Authorization / `access_key` / Session / UID 哈希掩码。
- 隐私与外部数据：`.ics` 订阅 URL 参数、教务接口查询串、用户本地路径敏感段。
- 宿主通信原文：仅保留结构化摘要与错误类型，截断超长载荷/堆栈。

### 3.2 模块落位

| 模块 | 职责边界 |
| :--- | :--- |
| `:core:logging` | 动态日志级别、宿主详细日志过期校验、统一 `LogRedactor` 脱敏清单扩展。 |
| `:core:root` / `:platform:root-api` | （M3）新增只读白名单 Tag 的 `ScopedDiagnosticsLogPort`，严禁任意命令或参数注入。 |
| `:platform:diagnostics` | 汇总单元健康/耗时/熔断、Zygisk 探针、配置同步结果与统一脱敏诊断包生成。 |
| `:data:api` / `:data:local` / `:data:template` | 新增 `DeveloperPrefsSlice`、筛选/诊断视图模型及 5 套模板数据（含慢调用/熔断演示态）。 |
| `:ui:shell` / `:ui:debug` | 「设置 → 开发者选项 → 日志与调试」二级页，复用 `HyperDebugDrawer` 子组件；迁出主页散落日志。严禁引入 Root / Xposed / `PackageManager` 依赖。 |
| `:app` | 解耦 `MainActivity` 抽屉与 `BuildConfig.DEBUG`；仅在 `debug` / `privateStable` 注册受控 IPC `DebugCommandProvider` 与指令分发器，全部委托 `AppCompositionRoot`。 |
| `:app-ui` | 接入模板调试状态与 `ui scenario` 直达，保持 0 `.so` / 0 Xposed / 0 Root。 |
| **`hectl` CLI 模块（伴生 KSU / `scripts/`）** | 独立命令行管理前端（不污染 L0–L4 主工程依赖图），打包至 KernelSU 后端模块，提供离线急救、流式日志与 PC 转发封装。 |

## 4. 安全与架构红线

1. **鉴权与渠道隔离**：应用侧 IPC（`DebugCommandProvider`）强制声明 `android:permission="android.permission.DUMP"`，仅在 `debug` / `privateStable` 的 manifest overlay 中注册，**`publicStable` 构建期彻底剔除**。
2. **禁止任意 Shell 透传**：`hectl` 与底层 IPC 一律采用显式子命令与参数白名单校验，**严禁提供 `exec <raw_cmd>` 类任意命令执行入口**。
3. **Root 最小权限与硬保护**：宿主管控、配置写入与跨进程 `logcat` 抓取 100% 遵循白名单与 `RootHardSafety`（禁强停 `system` / `systemui` / 自身）。
4. **默认脱敏**：UI 查看、剪贴板复制、SAF 导出、CLI stdout/JSON 与 `DebugAction` / `CLI` 审计日志默认全部经过 `LogRedactor`。
5. **分阶段落地**：
   - **M1**：开发者选项解锁、悬浮按钮受控、主页日志收口、主进程日志/Root 审计查看器、`DebugAction` 审计基线、基础受控 IPC 与 `hectl` 核心只读/控制子命令（`health`/`log main`/`audit`/`config`/`switch`/`host`）。
   - **M2**：宿主详细日志自动回落、DexKit 分桶缓存、熔断重置与非阻塞指标（`initCostMs`/`slowCalls`/`circuitBroken`）、闹钟 Dry-Run、小爱路由轨迹、PC 端薄转发脚本。
   - **M3**：`ScopedDiagnosticsLogPort` 白名单 `logcat --follow` 流式抓取、离线急救模式、Zygisk 后端 `zygisk enable|disable` 联动与完整 `diag bundle`。

## 5. 验收标准

- `./gradlew.bat :verifyModuleDependencies --no-daemon` 与 `ArchitectureGuardTest` 保持 0 违规。
- `:app-ui:assembleDebug` 保持 0 `.so` / 0 Xposed / 0 Root，5 套模板场景（含慢调用/熔断展示态）渲染与交互正常。
- 检查 `publicStable` APK 清单确认不含 `DebugCommandProvider`，且默认隐藏开发者选项与悬浮按钮。
- 正式版主页与各宿主详情页不再残留零散日志块，异常状态可一键带 Tag 跳转开发者日志页。
- UI / 抽屉 / `hectl` 执行的每一次调试操作均可在日志中心筛选 `DebugAction` / `CLI` 看到脱敏审计记录，清空缓冲后留有「已清空」首条记录。
- `hectl` 在 Termux / Root Shell / `adb shell` 下支持 `--json` 与标准退出码；离线模式下仍能读取独占状态文件与操作 Zygisk 熔断开关；非法 Tag 与越权强停请求被拒绝并记入审计。