# HyperEnhanced 规划需求与大纲总汇

- **汇总日期**：2026-12-29
- **适用基线**：HyperEnhanced `v1.1.0-RC1`（`main` 分支 `d22bf99`，五层单向依赖架构）
- **源代码仓库**：[peng2040/HyperEnhanced](https://github.com/peng2040/HyperEnhanced)（已转为 public）
- **协作约定**：本阶段仅输出需求与规格大纲（目标、范围、模块边界、安全红线与验收标准），具体代码实现交由 **Google Antigravity（AGY）** 执行。

> **重要提示**：以下大纲为参考草案，实际开发严格以 [feature-development-spec.md](feature-development-spec.md) 为准。

---

## 1. 现状评估与发布前治理（基线已落盘）

对应本地文档：`main/docs/project-evaluation-2026-12-29.md`

- **架构现状**：35 个 Gradle 模块按 L0–L4 严格单向 DAG 划分，具备 Gradle 静态守卫与单测源码守卫双保险；`RootGateway` 与 Native 运行时隔离设计扎实。
- **公开版前优先事项（P0）**：
  - 仓库已转公开，需补齐根目录 `LICENSE` 与第三方开源归属声明（涉及 HyperPasskey / XiaomiHelper / FanqieHook / SuperLyric 等不同协议）；
  - 清理 `main/` 下重构遗留的未跟踪旧目录，明确游离在主构建外的 `hma-zygisk`（AGPL-3.0）边界与去留。
- **工程提质事项（P1–P2）**：建立最小 CI、收拢重复的 `AarMetadataBypass`、补齐 `build-logic` / `native-runtime` / `ui/shell` 测试、渐进拆分超千行热点文件并收窄 R8 / ProGuard 规则。

---

## 2. 开发者选项：日志、调试与命令行 CLI 管理模块（`hectl`）

对应大纲：`developer_options_logging_adb_outline_2.md`

1. **悬浮调试按钮受控化**：将主页右下角 `DebugFloatingTrigger` 收归「设置 → 开发者选项」开关控制，解耦 `HyperDebugDrawer` 与 `BuildConfig.DEBUG` 的强绑定；`publicStable` 默认隐藏开发者选项，在「关于」页连点版本号解锁。
2. **主页日志统一收口**：清除主页及各宿主详情页散落的原始日志块与独立日志开关，全部收回「设置 → 开发者选项 → 日志」；异常态支持带模块 Tag 一键直达。
3. **日志与调试深化打磨**：
   - 三源聚合查看（主进程 `RingLogBuffer` 500 条 + `RootGateway` 审计 100 条 + M3 白名单宿主 `logcat`），统一经 `LogRedactor` 脱敏；
   - 主进程日志级别（`0..3`）与宿主详细日志自动过期回落（30 分钟 / 2 小时）；
   - 单元级健康与性能矩阵（`initCostMs` / `slowCalls` / `circuitBroken` / 作用域差异 / Zygisk 探针）、配置审查重推、DexKit 分桶缓存管理、闹钟 Dry-Run 预演、小爱路由轨迹与标准化 JSON/Markdown 诊断包（SAF 零权限导出）。
4. **调试行为强制记录日志**：统一使用 `DebugAction` / `CLI` Tag 记录来源、动作、目标、脱敏参数摘要、结果/退出码与耗时（含清空缓冲后自动留存「已清空」首条记录、以及所有鉴权/策略拒绝项）。
5. **升级为命令行 CLI 管理模块（`hectl`）**：替代局限性较大的纯 ADB `content call` 长命令交互，随 KernelSU 后端安装，支持 Termux / Root Shell / `adb shell` 及 PC 端薄转发；分为「在线受控 IPC（`DebugCommandProvider`，`DUMP` 权限，`publicStable` 剔除）」与「离线急救（无主 App 依赖）」双执行平面，提供标准退出码、`--json` 输出与流式日志跟踪，**严禁任意 Shell 透传**。

---

## 3. Hook 非阻塞与宿主防卡死治理

对应大纲：`hook_nonblocking_resilience_outline.md`

- **问题目标**：消除 Hook 导致的宿主启动卡顿、ANR、Binder 线程阻塞与功能静默失效。
- **核心方向**：
  - `HostConfigStore` 改为无锁内存快照 + 低频/异步刷新，消除热路径同步读盘与 JSON 重复解析；
  - `HostStatusWriter` 改为后台异步防抖落盘；
  - DexKit 扫描全面移出主线程，走版本分桶缓存 + 异步有界扫描；
  - `SafeHookGuard` 补齐 `ThreadLocal` 重入保护、初始化耗时/慢调用统计与连续异常自动熔断（Fail-Open 旁路透传）；
  - 诊断指标联动开发者选项健康矩阵与 `hectl health` / `hectl circuit`。

---

## 4. 系统界面：图标调整与图标美化

对应大纲：`systemui_icon_tuner_customizer_outline.md`

- **上游来源**：移植 GitHub 项目 [HowieHChen/XiaomiHelper](https://github.com/HowieHChen/XiaomiHelper)（Hyper Helper，GPL-3.0）中 `com.android.systemui` 的 **图标调整（Icon Tuner）** 与 **图标美化 / 定制（Icon Customizer）** 能力。
- **约束要点**：零新增 LSPosed 作用域；尽量原样移植上游已验证逻辑 + 薄胶水层接入三层门禁与独占状态文件；保留 GPL-3.0 版权头并在关于页完成开源登记；重启生效引导走「重启 SystemUI」（严禁加入常规批量强停）。

---

## 5. KernelSU Zygisk 双运行时后端模块（`he-zygisk`）

对应大纲：`kernelsu_zygisk_backend_outline.md`

- **目标定位**：提前准备可刷入 KernelSU 的纯净通用后端模块产物（`APKS/he-zygisk-*.zip`，原 `hma-zygisk` 更名并移除手机端 `hectl`），为未来原生功能提供统一的 **Zygisk API v4（ART/Zygote）+ Zygisk Next `hyos_runtime` API v1（`/system_ext/bin/hyos_spawner`）** 双运行时后端底座。
- **约束要点**：以可插拔三层 C++ 骨架 + 双运行时 `health_beacon` 心跳探针闭环验收；与旧 AGPL 代码严格隔离；满足 `arm64-v8a`、16KB 页对齐、最小符号导出、非目标进程 `DLCLOSE_MODULE_LIBRARY` 零残留卸载与应急熔断文件保护；主 App 仅通过只读探针识别状态与双运行时列表。

---

## 6. 酷安与哔哩哔哩广告净化

对应大纲：`coolapk_bilibili_ad_purifier_outline.md`

- **酷安（`com.coolapk.market`）**：优先参考同为 MIT 协议与 `libxposed 102` 的 [yylsping/coolapk-purifier](https://github.com/yylsping/coolapk-purifier)，覆盖开屏、信息流、评论/帖子推广、热搜/热榜、屏蔽更新与底栏精简。
- **哔哩哔哩（`tv.danmaku.bili`）**：AGY 实施前先核验开源实现（如相关社区项目）的源码公开状态与协议兼容性，聚焦开屏、信息流、动态/搜索与播放/完播核心广告净化。
- **约束要点**：接入三层开关门禁、版本分桶缓存 + 异步有界扫描、异常安全降级防误杀正常内容，并同步登记独立冲突包与开源归属。

---

## 7. 全局红线与对应大纲索引

- **架构与安全**：始终保持 `:verifyModuleDependencies` 与 `ArchitectureGuardTest` 0 违规；`:app-ui` 保持 0 `.so` / 0 Xposed / 0 Root；所有 Root 操作 100% 经 `RootGateway` 与 `RootHardSafety`；默认经 `LogRedactor` 脱敏。
- **分项大纲文件**：
  - `project-evaluation-2026-12-29.md`（项目只读评估）
  - `developer_options_logging_adb_outline_2.md`（开发者选项、日志、调试行为审计与 `hectl` CLI）
  - `hook_nonblocking_resilience_outline.md`（Hook 非阻塞与宿主防卡死治理）
  - `systemui_icon_tuner_customizer_outline.md`（SystemUI 图标调整与美化）
  - `kernelsu_zygisk_backend_outline.md`（KernelSU Zygisk 后端模块）
  - `coolapk_bilibili_ad_purifier_outline.md`（酷安与哔哩哔哩广告净化）
