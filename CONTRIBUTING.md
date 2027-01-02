# 贡献指南（Contributing Guide）

感谢关注并参与 **HyperEnhanced** 的开发！在提交 Issue 或 Pull Request 前，请先阅读本指南与 [docs/feature-development-spec.md](docs/feature-development-spec.md)（权威开发规范）。

## 1. 开发环境要求

- **JDK**：21（推荐 Temurin 21）
- **Android SDK**：`compileSdk = 37`（`minSdk = 35`、`targetSdk = 37`）
- **NDK & CMake**：NDK `27.2.12479018`、CMake `3.22.1`
- **目标架构**：`arm64-v8a`（16KB 页对齐）
- **依赖源**：仓内 `third_party/local-maven` 已内置 `libsu 6.0.0`，常规依赖均走 Google / Maven Central / JitPack。

## 2. 架构与安全硬红线

本项目采用 **L0 → L4 五层单向依赖 DAG**（由 `:verifyModuleDependencies` 与 `ArchitectureGuardTest` 强制校验，**0 环、0 白名单、0 违规**）：

1. **严格单向分层**：仅允许高层依赖低层；L0 能力底座（`:core:root`、`:core:hook-java`、`:core:mcp`、`:native-runtime`、`:core:ics`、`:core:design`）彼此 0 依赖。
2. **双轨隔离**：`:ui:*` 与 `:features:*` 零横向依赖；Domain 轨与 Hook 轨零交叉；各业务域零横向依赖。
3. **一码双包洁净度**：`:app-ui` 预览壳始终保持 **0 `.so` / 0 `META-INF/xposed/*` / 0 Root**；UI 变动须同步更新 `:data:template` 的 5 套预设场景。
4. **Root 最小权限**：除 `:core:root` 外禁止直接调用 `libsu` / `ProcessBuilder` / `Runtime.exec`，统一经 `:platform:root-api` 与 `RootGateway` 冻结策略执行，严禁强停 `system` / `android` / `com.android.systemui` / 自身。
5. **三层开关门禁与非阻塞**：Hook 入口首行校验 `globalEnabled && masterEnabled && subSwitch`；热路径零同步磁盘 I/O 与零主线程 DexKit 扫描，异常一律 Fail-Open 透传。
6. **零弃用 API**：新增与改动代码严禁引入 `@Deprecated` API，编译告警就地清零。
7. **渠道隔离**：`DebugCommandProvider` 仅在 `debug` / `privateStable` 注册并强制 `android.permission.DUMP`，`publicStable` 构建期 100% 剔除。

## 3. 提交前本地校验

```powershell
# 1. 五层架构守卫（必须 0 违规）
.\gradlew.bat :verifyModuleDependencies --no-daemon

# 2. 运行相关模块与核心单测
.\gradlew.bat :app:testDebugUnitTest :entry-xposed:testDebugUnitTest --no-daemon

# 3. 确认纯 UI 预览包与正式包构建正常
.\gradlew.bat :app-ui:assembleDebug --no-daemon
```

> 独立伴生后端 `he-systemless-api/` 需在其目录单独运行 `./gradlew :packageSystemlessPublicStable --no-daemon`。

## 4. 分支、PR 与提交规范

- **从 `main` 切出特性分支**：禁止直接向 `main` 强推或改写已推送历史（`main` 已启用防强推与防删保护）。
- **Conventional Commits**：提交标题使用 `feat:`、`fix:`、`refactor:`、`perf:`、`docs:`、`test:`、`chore:` 前缀，保持单次提交职责单一。
- **保护个人隐私**：推荐使用 GitHub 官方匿名 noreply 邮箱（`<id>+<login>@users.noreply.github.com`）提交；**严禁**在提交、源码、日志、Issue 或 PR 中写入真实个人邮箱、手机号、Token、私钥（`.p12`/`.jks`/`.keystore`）、`keystore.properties` 或本机用户绝对路径。
- **AI 协作署名**：由 AI 参与编写的提交请附带对应 `Co-authored-by` Trailer。
- **PR 审查**：PR 须通过 CI（`Guard, Unit Tests & PublicStable Build`）并完整勾选 PR 模板检查清单后方可合入。

## 5. 开源协议与第三方归属

- 本项目主协议为 **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)**，详见 [LICENSE](LICENSE)。
- 向本仓库提交贡献即表示同意您的贡献以 `GPL-3.0-or-later` 协议分发。
- 移植或参考外部开源代码时必须遵守供应链审计原则、保留原作者版权头与 SPDX 标识，并同步登记至 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) 与 `AboutScreen.kt`。
