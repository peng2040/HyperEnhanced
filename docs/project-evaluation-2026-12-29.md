# HyperEnhanced 项目全量只读评估报告

- **评估日期**：2026-12-29
- **评估基线**：`main` 分支 `d22bf99`（`v1.1.0-RC1`，`versionCode = 5`）
- **工具链与目标环境**：Android 17（`compileSdk = 37` / `targetSdk = 37` / `minSdk = 35`）、AGP `9.5.3`、Kotlin `2.5.0`、Gradle `9.9.4`、MIUIX `0.9.5-rc06`、`libxposed 102`、`libsu 6.0.0`、`ShadowHook 2.0.1`、`DexKit 2.3.1`
- **评估方式**：只读静态审计（涵盖目录结构、Gradle 模块图、架构守卫、核心安全边界、代码规模与测试分布、构建与发布配置、合规资产）

## 1. 总体结论

**HyperEnhanced（`v1.1.0-RC1`）的工程架构在个人及社区 Xposed 模块中属于第一梯队。** 项目在五层单向依赖约束、Root 最小权限网关、Native 运行时隔离以及一码双包纯 UI 预览上的设计非常克制且有自动化测试与构建守卫兜底。

当前的主要短板不在核心架构，而集中在以下四类工程治理与发布前债项：
1. **公开版（`publicStable`）发布前的开源许可证合规缺口**（根目录缺失 `LICENSE`/归属声明、多协议上游代码混编、主仓残留 AGPL-3.0 的 `hma-zygisk`）。
2. **五层重构后的磁盘遗留目录与游离模块未清理**。
3. **局部“上帝文件”超千行与 `:app` 壳层回胀趋势**。
4. **测试覆盖结构失衡（`native-runtime` / `build-logic` / `app-ui` 为 0 测试）与缺少 CI 自动化门禁**。

### 综合评分一览

| 评估维度 | 评级 | 核心结论 |
| :--- | :--- | :--- |
| **架构与模块化** | 优秀 | 35 个 Gradle 模块严格按 L0–L4 单向 DAG 组织，具备 Gradle 静态守卫 + 单测源码守卫双保险 |
| **安全与边界隔离** | 优秀 | `RootGateway` 一次性策略冻结 + `RootHardSafety` 红线 + 审计日志；Native 仅导出 `native_init` |
| **代码健康度** | 良好 | 自研核心代码约 4 万行，`0` 处 TODO/FIXME、仅 `11` 处 `@Suppress`，但存在 6 个超千行热点文件 |
| **测试与工程化** | 中上 | 架构守卫、配置编解码与 Root 策略测试扎实；UI / Native / `build-logic` 覆盖偏低且无 CI |
| **仓库整洁与合规** | 待补齐 | 根目录缺少 `LICENSE`/`NOTICE`；存在 9 个未跟踪旧目录与未纳入构建的 `hma-zygisk` |

---

## 2. 项目规模与模块分布（Git 跟踪代码）

全仓共包含 `settings.gradle.kts` 纳入的 **35 个功能/库模块**、独立复合构建 `build-logic`，以及未纳入主构建的 `hma-zygisk`：

| 模块 / 分组 | 源码文件数 | 源码行数 | 测试文件数 | 测试行数 | 说明 |
| :--- | ---: | ---: | ---: | ---: | :--- |
| `app` | 6 | 2,263 | 12 | 1,377 | 正式壳 + 架构/配置/迁移一致性单测 |
| `app-ui` | 2 | 454 | 0 | 0 | 纯 UI 预览壳（零 `.so` / Xposed / Root） |
| `build-logic` | 9 | 880 | 0 | 0 | 约定插件与 `:verifyModuleDependencies` |
| `core/*`（6 模块） | 45 | 5,988 | 10 | 1,314 | `contract`/`logging`/`ics`/`design`/`root`/`hook-java` |
| `native-runtime` | 38 | 2,724 | 0 | 0 | C++20 / ShadowHook 三层隔离原生运行时 |
| `platform/*`（3 模块） | 10 | 924 | 3 | 354 | `root-api`/`hook-catalog`/`diagnostics` |
| `data/*`（3 模块） | 14 | 2,751 | 4 | 573 | `api`/`local`/`template`（5 套预设） |
| `ui/*`（2 模块） | 21 | 7,980 | 2 | 202 | `shell`（7,308 行）+ `debug`（672 行） |
| `entry-xposed` | 2 | 103 | 1 | 68 | 极薄 `libxposed 102` 入口与路由测试 |
| `features/calendar` | 9 | 1,540 | 3 | 189 | 小米日历 Domain/Hook 双轨 |
| `features/xiaoai` | 14 | 4,911 | 6 | 713 | 小爱课表与音乐源增强 |
| `features/reminder` | 16 | 3,681 | 5 | 630 | 智能早午闹钟与实时上课倒计时 |
| `features/passkey` | 5 | 1,249 | 1 | 66 | 通行密钥增强（GPL-3.0） |
| `features/fanqie` | 13 | 2,668 | 1 | 72 | 番茄免费小说增强（MIT） |
| `features/system-tweaks` | 6 | 2,185 | 4 | 371 | 音量阶数、Google 入口、网络助手、通讯录净化 |
| `features/superlyric` | 155 | 24,461 | 58 | 9,842 | 超级歌词及 7 个封装内部子模块 |
| `hma-zygisk`（未纳入主构建） | 97 | 8,168 | 0 | 0 | 伴生 Zygisk 模块（AGPL-3.0） |

**静态卫生指标**（剔除 `features/superlyric` 与 `hma-zygisk` 后）：
- `TODO` / `FIXME` / `HACK` / `XXX`：**0 处**
- `@Suppress`：**11 处**
- `catch (Exception / Throwable)`：**93 处**（Xposed Hook 场景下防御性捕获属正常范围）

---

## 3. 核心架构亮点

1. **可执行而非文档化的五层架构守卫**
   - `build-logic/.../VerifyModuleDependenciesTask.kt` 在 Gradle 阶段静态检查全工程 0 环、0 白名单、严格层级单向边、L0 能力底座零互依赖、Domain/Hook 双轨零交叉、UI 轨传递依赖禁用。
   - `app/src/test/.../ArchitectureGuardTest.kt` 在源码层面补充扫描 `import`、禁止在 `:core:root` 之外直接引用 `libsu` / `ProcessBuilder` / `Runtime.exec`，并校验 `:core:root` 业务无关以及 `:features:superlyric` 零 `api(project(...))` 泄漏。
2. **生产级 Root 最小权限安全模型**
   - `core/root/.../RootGateway.kt` 通过 `freezePolicy()` 实现进程生命周期内一次性不可变冻结，冻结前严格 fail-closed（仅允许 `CheckRootGranted`）。
   - `RootHardSafety.kt` 硬编码保护 `system`、`android`、`com.android.systemui` 与自身包名不被强停，对包名、路径前缀、Content URI、列名、广播 Action 全部执行白名单正则校验，并维护 100 条环形审计记录。
   - `:platform:root-api` 将 Root 能力收敛为 6 个强类型端口，业务域完全接触不到 Shell 拼接与 `libsu`。
3. **高效的一码双包（`:app` 与 `:app-ui`）**
   - `:ui:shell`、`:ui:debug` 与 `:app-ui` 零 Root、零 Xposed、零 `.so`（主动排除 `libandroidx.graphics.path.so`），配合 `:data:template` 的 5 套预设场景，可在无 Root 环境或与正式版同机并存进行 UI 与交互回归。
4. **清晰的 Hook 隔离与 Native 封装**
   - `entry-xposed/.../HyperEnhancedHookEntry.kt` 仅 72 行，经 `PackageHookRouter` 做插件级异常隔离与三层开关门禁（全局 && 应用 && 子开关），降低单个宿主异常拖垮同进程其他插件的风险。
   - `:native-runtime` 分为 `core` → `targets/miuihome` → `entry` 三层 CMake 隔离，配合 `exports.map` 仅导出 `native_init`，适配 `hyos_spawner` 与 16KB 页对齐。
5. **稳妥的渠道与签名控制**
   - `app/build.gradle.kts` 区分 `debug`、`privateStable`、`publicStable`，其中 `assemblePublicStable` / `packagePublicStable` 绑定 `verifyPublicSigningConfigured` 任务，未配置独立 keystore 时直接中止构建，避免调试签名误发公开包。

---

## 4. 主要风险与技术债

### 4.1 开源许可证合规风险（公开版发布前高优）
- `main/` 根目录当前缺少 `LICENSE` 与 `NOTICE` 文件。
- 仓库内整合了多种上游协议代码：
  - `features/passkey`：整合自 HyperPasskey（**GPL-3.0**）
  - `native-runtime`：改编自 XiaomiHelper / Hyper Helper（**GPL-3.0-or-later**）
  - `features/fanqie`：整合自 FanqieHook（**MIT**）
  - `features/superlyric`：整合自 SuperLyric，当前目录内未保留上游许可证文件
  - `hma-zygisk`：伴生模块（**AGPL-3.0**）
- **风险**：在包含 GPL-3.0 代码的前提下分发 `publicStable` 二进制包，需要明确主项目许可证（合并分发通常需兼容 GPL-3.0-or-later）并补齐源码披露与第三方归属说明；同时需避免 AGPL-3.0 的 `hma-zygisk` 与主仓边界不清。

### 4.2 重构遗留目录与游离资产
- **磁盘残留未跟踪旧目录**：`main/` 下仍保留 9 个五层重构前的空壳或旧代码目录（`core-hook`、`core-ics`、`core-root`、`feature-calendar`、`feature-fanqie`、`feature-passkey`、`feature-reminder`、`feature-superlyric`、`feature-xiaoai` 及 `Microsoft`），均未被 Git 跟踪，其中 `core-ics`（759 行）与 `feature-superlyric`（3,992 行源码 + 4,005 行测试）磁盘仍有旧文件，容易干扰 IDE 索引与全局搜索。
- **`hma-zygisk` 游离于主工程外**：120 个文件（8,168 行）被 Git 跟踪在 `main/hma-zygisk`，但未列入 `settings.gradle.kts`、未在 `README.md` 提及、也不受 `VerifyModuleDependenciesTask` 管辖。
- 根级 `D:\HyperEnhanced\Temp` 存放约 270MB+ 反编译产物（`xiaoai_base.apk`、`dex*_src`），虽不在 `main` 仓库内，建议定期归档或清理。

### 4.3 局部超千行热点文件与“极薄壳”回胀
- **热点单文件过长**：
  - `features/xiaoai/hook/.../XiaoAiMusicSourceHookCoordinator.kt`：**1,558 行**
  - `features/reminder/hook/.../DeskClockManagedAlarmHook.kt`：**1,427 行**
  - `ui/shell/.../HostAppDetailScreen.kt`：**1,411 行**
  - `features/xiaoai/hook/.../XiaoAiHookPlugin.kt`：**1,126 行**
  - `features/system-tweaks/.../ContactsBusinessHallAdBlockHook.kt`：**1,085 行**
  - `ui/shell/.../BridgeSheets.kt`：**953 行**
- **`:app` 组装壳偏重**：`AppCompositionRoot.kt`（903 行）中硬编码维护了全量健康探针清单（`allHealthProbes`），`IcsImportActivity.kt`（597 行）承载了较多状态机与权限回调编排，随着功能增加容易重新成为耦合中心。

### 4.4 测试覆盖不均衡与缺少 CI 门禁
- `native-runtime`（2,724 行 C++）、`build-logic`（880 行）、`app-ui` 均为 **0 测试**；`ui/shell`（7,308 行）仅 1 个测试文件（181 行）。
- 仓库内尚未配置 `.github/workflows`（CI）与静态分析工具（Detekt / ktlint / Android Lint 基线）。在多 Worktree 并发协作模式下，架构守卫与单测完全依赖本地人工触发，存在合入漏检风险。

### 4.5 前沿工具链与重复的临时绕过补丁
- 当前锁定 `compileSdk = 37`、AGP `9.5.3`、Kotlin `2.5.0`、MIUIX `0.9.5-rc06`，由于依赖声明了 `minCompileSdk = 37.1 / 37.2`，工程通过清空 `check*AarMetadata` 任务动作来绕过校验。
- 该补丁同时存在于 `build-logic/.../AarMetadataBypass.kt` 和 `app-ui/build.gradle.kts` 两处（代码重复）。长期跳过 AAR 元数据检查可能在后续依赖升级时掩盖真正的 API 兼容性问题。

### 4.6 R8 / ProGuard 规则偏宽松
- `app/proguard-rules.pro` 对 `com.hyper.enhanced.{xiaoai,ics,calendar,reminder,passkey,superlyric,fanqie}.**` 及 `dev.operit.fanqiehook.**` 采用了整包 `-keep { *; }`。虽然避免了反射与序列化在混淆后崩溃，但也削弱了 `privateStable`（当前 APK 约 7.0 MB）与 `publicStable` 的体积裁剪与代码保护效果。

---

## 5. 优先级行动建议

### P0（对外发布 `publicStable` 前）
1. **补齐合规文档**：在 `main/` 根目录新增 `LICENSE` 与 `THIRD_PARTY_NOTICES.md`，明确主项目协议及各整合模块（HyperPasskey、XiaomiHelper、FanqieHook、SuperLyric）的版权与许可来源。
2. **清理仓库遗留**：删除 `main/` 下 9 个未跟踪的重构旧目录；明确 `hma-zygisk` 的去留（建议迁移至独立仓库，或在 `README.md` 与构建流程中显式声明其独立边界）。

### P1（近期工程提质）
3. **建立最小可用 CI**：增加 GitHub Actions 工作流，在 PR / push 时自动运行 `:verifyModuleDependencies` 与全量 JVM 单元测试（必要时配合 `third_party/local-maven` 或离线缓存配置）。
4. **收拢临时补丁与补齐守卫测试**：让 `app-ui` 复用 `build-logic` 中的 `AarMetadataBypass` 消除重复代码，待 SDK 升级至 `37.2+` 后统一移除；为 `VerifyModuleDependenciesTask` 增加针对违规场景的 Gradle TestKit 单测。

### P2（随功能迭代渐进优化）
5. **拆分超千行热点文件**：优先将 `XiaoAiMusicSourceHookCoordinator`（按音乐渠道/控制路径拆分）、`DeskClockManagedAlarmHook`（按设置页注入/托管闹钟拦截拆分）和 `HostAppDetailScreen`（按卡片区块拆分）解耦；同时将 `AppCompositionRoot.allHealthProbes` 下沉至各 Feature Manifest 声明聚合。
6. **逐步收窄 ProGuard 规则并补齐 UI / Native 测试**：将整包 `-keep` 收窄至具体入口类、反射目标与 `@Serializable` 模型；为 `native-runtime` 的配置解析/边界逻辑补充纯 C++ Host 单测，为 `ui/shell` 核心交互补 Robolectric / Compose UI 测试。
