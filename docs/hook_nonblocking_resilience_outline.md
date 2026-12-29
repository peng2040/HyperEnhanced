# Hook 非阻塞与宿主防卡死治理规划大纲

- **规划日期**：2026-12-29
- **适用基线**：HyperEnhanced `v1.1.0-RC1`（五层单向依赖架构，25 个 LSPosed 作用域 + `:native-runtime`）
- **文档定位**：面向实现阶段的治理与重构大纲（仅定义排查面、底座改造目标、模块边界、安全红线与验收标准，具体实现交由 AGY 执行）

## 1. 目标与问题定义

解决部分宿主进程在启用 Hook 后出现**启动卡顿、界面卡死（ANR）、Binder 线程阻塞或功能静默失效**的问题，建立统一的「热路径零阻塞 + 慢调用可观测 + 异常自动熔断」防线：
1. 消除 `onPackageReady` / `onSystemServerStarting` 主线程同步重任务（DexKit 扫描、重反射、同步 I/O）。
2. 消除高频 `intercept` 回调中的同步磁盘读写、JSON 反复解析与跨进程阻塞调用。
3. 为所有 Java / Native Hook 补齐重入防护与自动熔断机制，单点异常只降级自身、绝不拖垮宿主。

## 2. 重点排查面（AGY 审计清单）

1. **高频配置读取与状态写盘**：核查 `HostConfigStore` 与 `HostStatusWriter` 在各 Hook `intercept` 回调中是否存在每次触发都同步读文件、解析 `JSONObject` 或同步 `.tmp` + `rename` 写盘。
2. **冷启动同步 DexKit 与反射**：核查 `XiaoAi`（超大 APK）、`Passkey`（`settings`/`securitycenter`）、`Fanqie`、`SuperLyric` 是否在主线程同步加载 `libdexkit.so` 或执行全量 DEX 搜索。
3. **热路径阻塞型系统调用**：核查 Hook 回调内是否在 UI 线程或 `system_server` Binder 线程同步调用 `PackageManager` 扫描、`ContentResolver` 查询、`MediaSessionManager` 枚举或网络请求。
4. **锁竞争与重入死锁**：核查 Hook 内部是否触发被同类 Hook 拦截的方法导致递归/重入死锁，或在持有宿主内部锁时争抢模块级 `synchronized` 锁。
5. **超千行热点文件优先排查**：
   - `features/xiaoai/hook`（`XiaoAiMusicSourceHookCoordinator`、`XiaoAiHookPlugin`）
   - `features/reminder/hook`（`DeskClockManagedAlarmHook`）
   - `features/system-tweaks`（`ContactsBusinessHallAdBlockHook` 及 `system`/`systemui` 相关 Hook）
   - `features/passkey`、`features/fanqie`、`features/superlyric`
   - `:native-runtime`（桌面手势热路径无锁读配置、零磁盘 I/O 与零堆分配）

## 3. 底座改造与治理大纲

### 3.1 `HostConfigStore` 热路径零磁盘 I/O（`:core:hook-java`）
- 升级为**内存快照缓存**（`AtomicReference` 无锁读取）+ **低频节流 / 后台异步刷新**（按文件 `mtime` 或最小刷新间隔判断，绝不在高频 `intercept` 中同步读盘与重复反序列化）。
- 提供明确区分「热路径只读内存快照」与「低频强制刷新」的接口，统一供各业务 Hook 使用。

### 3.2 `HostStatusWriter` 异步防抖落盘（`:core:hook-java`）
- 改为单线程低优先级守护队列异步原子写盘，并对相同状态做去重/防抖，禁止在宿主主线程或 `system_server` Binder 线程同步执行文件 I/O。

### 3.3 后台异步 DexKit 与启动预算（`:core:hook-java` + 各 Hook 模块）
- `onPackageReady` / `onSystemServerStarting` 仅执行轻量内存门禁检查与低开销挂钩；DexKit 特征检索与缓存重建一律移至独立低优先级守护线程，并设置单次扫描超时上限与失败退避。
- 命中持久化分桶缓存（`pkg:versionName-versionCode`）时走快速路径；未命中时异步完成并延迟挂钩（或标记待下次冷启生效），绝不阻塞宿主首帧与 `Application.onCreate`。

### 3.4 `SafeHookGuard` 升级：重入保护 + 慢调用监控 + 自动熔断
- **重入保护**：统一基于 `ThreadLocal` 拦截同线程递归重入，触发时直接透传 `chain.proceed()`。
- **耗时监控**：记录各 Hook 单元初始化耗时（`initCostMs`）与回调慢调用计数（超过阈值自动记录告警日志）。
- **自动熔断（Circuit Breaker）**：单个 Hook 单元连续异常或严重超时达到阈值时自动熔断并旁路透传，同时通过独占状态文件上报 `PARTIAL` / `FAILED` 与熔断原因，避免反复卡死宿主。

### 3.5 可观测性联动（`:platform:diagnostics` / 开发者选项 / ADB）
- 扩展单元状态 JSON 可选诊断字段（`initCostMs`、`slowCalls`、`circuitBroken`），兼容既有解析口径。
- 在「设置 → 开发者选项 → 日志与调试」的单元健康矩阵及 ADB `health` 指令中直接展示慢 Hook 与已熔断单元，方便快速定位瓶颈。

## 4. 模块落位与架构红线

| 模块 | 职责边界 |
| :--- | :--- |
| `:core:hook-java` | 升级 `HostConfigStore`（无锁内存快照）、`HostStatusWriter`（异步防抖队列）、`DexKitPersistentCache`（异步超时封装）与 `SafeHookGuard`（重入保护 + 熔断器 + 慢调用统计）。 |
| `:platform:hook-catalog` | 在 `PackageHookRouter` 补充单插件初始化耗时统计与异常/超时隔离。 |
| `:features:*`（Hook 轨） | 按热点优先级整改同步 I/O、主线程 DexKit 与重入风险；严格维持与 Domain 轨及跨业务域零横向依赖。 |
| `:native-runtime` | 核查并固化热路径无锁读配置、异步/节流状态上报与异常 fail-open。 |
| `:platform:diagnostics` / `:data:api` / `:ui:debug` | 透传并展示单元初始化耗时、慢调用与熔断状态；同步更新 `:data:template`。 |

**硬红线**：
1. **`system_server` 与 `com.android.systemui` 严禁任何主线程/Binder 线程同步磁盘 I/O、网络 I/O、DexKit 扫描或重锁**，确保绝不触发系统 Watchdog 重启或 SystemUI 假死。
2. **Fail-Open 原则**：任何配置读取失败、异步未就绪或熔断触发时，一律立即透传原始调用 `chain.proceed()`，绝不吞掉宿主正常逻辑。
3. 保持 `:verifyModuleDependencies` 与 `ArchitectureGuardTest` 0 违规，`:app-ui` 保持 0 `.so` / 0 Xposed / 0 Root。

## 5. 验收标准

- `./gradlew.bat :verifyModuleDependencies --no-daemon` 与全量 JVM 单测通过；`:core:hook-java` 补齐 `HostConfigStore` 缓存节流、`HostStatusWriter` 异步落盘与 `SafeHookGuard` 重入/熔断单测。
- 重点宿主（超级小爱、小米时钟、小米日历、系统设置、手机管家、SystemUI、系统桌面、番茄小说）冷启动与高频交互无 ANR/卡死，各 Hook 单元 `onPackageReady` 主线程初始化耗时控制在极低毫秒级预算内。
- 模拟单点 Hook 抛出异常或触发重入时，能自动旁路/熔断且不影响同进程其他功能，主进程诊断面板与 ADB `health` 能准确反映对应单元的熔断状态与耗时。
