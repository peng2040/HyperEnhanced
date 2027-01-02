## 变更说明

<!-- 简述本次 PR 解决的问题、改动动机与核心实现 -->

关联 Issue：<!-- 例如 Closes #123 -->

## 变更类型

- [ ] 新功能（`feat`）
- [ ] 问题修复（`fix`）
- [ ] 性能 / 非阻塞治理（`perf`）
- [ ] 重构（`refactor`）
- [ ] 文档 / 规范 / CI（`docs` / `chore`）
- [ ] 测试（`test`）

## 影响范围

- 涉及模块：<!-- 如 :core:hook-java / :features:coolapk / :ui:shell / :app / he-systemless-api -->
- 涉及宿主 / 作用域：<!-- 如有新增作用域请说明 -->
- 是否有新增偏好 / JSON 配置键：<!-- 是/否，如有请注明键名 -->

## 验证方式

<!-- 贴出本地执行的命令与关键结果 -->

- [ ] `./gradlew :verifyModuleDependencies --no-daemon`（0 违规、0 白名单）
- [ ] 受影响模块及 `:app:testDebugUnitTest` JVM 单元测试全部通过
- [ ] `:app-ui:assembleDebug` 构建通过且保持 0 `.so` / 0 Xposed / 0 Root（如涉及 UI）

## 必选检查清单

- [ ] 严格遵守 [docs/feature-development-spec.md](docs/feature-development-spec.md) 五层单向依赖与双轨隔离规范
- [ ] 若涉及 Hook：入口首行遵循三层开关门禁，热路径无同步磁盘 I/O / 主线程 DexKit 扫描，异常 Fail-Open
- [ ] 若涉及 Root / 调试 IPC：经 `RootGateway` / `RootHardSafety` 校验，未在 `publicStable` 暴露 `DebugCommandProvider`
- [ ] 若涉及 UI：使用 MIUIX 原生组件，同步更新 `:data:template` 5 套预设场景（无原生 `Toast`）
- [ ] 改动范围内 **0 条 `@Deprecated` 编译告警**，未引入无意义 `@Suppress("DEPRECATION")`
- [ ] 已检查无个人邮箱、手机号、本机绝对路径、密钥或 `keystore.properties` 泄漏
- [ ] 若移植或引用第三方开源代码：已保留版权头/SPDX 标识并同步更新 `THIRD_PARTY_NOTICES.md` 与 `AboutScreen.kt`
