# 酷安与哔哩哔哩广告净化规划大纲

- **规划日期**：2026-12-29
- **适用基线**：HyperEnhanced `v1.1.0-RC1`（五层单向依赖架构，HyperOS 4 / Android 17，`libxposed 102`）
- **文档定位**：面向实现阶段的规格大纲（仅定义上游选型、范围、模块边界、安全红线与验收标准，具体实现交由 AGY 执行）

## 1. 目标与上游选型

新增两个第三方常用应用的广告净化业务域，优先复用协议兼容的成熟开源方案，避免重复造轮子：

1. **酷安（`com.coolapk.market`）**：
   - **推荐上游**：[yylsping/coolapk-purifier](https://github.com/yylsping/coolapk-purifier)（**MIT License**，已基于 `libxposed Modern API 102` 与 Android SDK 37，适配酷安 `16.6.x` / `16.7.5`）。
   - **复用亮点**：采用运行时语义指纹 + 版本分桶缓存，就绪后自动释放 DexKit Bridge 与临时 Hook，天然契合 HyperEnhanced 的非阻塞防卡死要求。
   - **首期功能范围（按需分层暴露）**：开屏/全屏广告、首页信息流与赞助卡片、帖子评论区赞助、帖子内推广与相关推荐、话题/机型推荐、热搜/热榜净化、屏蔽酷安自身更新、精简底部导航（保留原液态玻璃与手势体验）。
2. **哔哩哔哩（`tv.danmaku.bili`）**：
   - **上游核查要求**：AGY 实施前需先核验开源实现（如 [jichuo1/Bilibili_Innocent_Lab](https://github.com/jichuo1/Bilibili_Innocent_Lab/releases)、[yujincheng08/BiliRoaming](https://github.com/yujincheng08/BiliRoaming) 及相关社区项目）的源码公开状态与许可证兼容性；**严禁引入闭源或与主项目协议冲突的代码**。若无直接兼容的 `libxposed 102` 开源实现，则按最小高价值广告位做轻量自研/薄适配。
   - **首期功能范围**：开屏商业广告拦截、首页信息流推广卡、动态与搜索页广告卡片、视频播放页/详情页推广与完播广告净化（首期不做地区解锁、AI 过滤等重功能，保持轻量稳定）。

## 2. 作用域与模块落位

| 模块 / 清单 | 职责边界 |
| :--- | :--- |
| **作用域与清单（`:app` / `:data:api`）** | 新增 `com.coolapk.market` 与 `tv.danmaku.bili` 至 `scope.list`、`AndroidManifest.xml` `<queries>`、`HostCatalogRegistry`（`CORE_HOSTS` 与 `REGULAR_RESTART_PACKAGES`）；同步登记独立冲突包（如 `io.github.yylsping.coolapkpurifier`、`com.Bilibili_Innocent_Lab.xposedmodule`、`io.github.fesht377.biliads`）。 |
| **`:features:coolapk`** | 独立 Hook 模块，仅依赖 `:core:hook-java` / `:core:contract` / `:core:logging`，实现 `FeatureHookPlugin` 并注册至 `:entry-xposed`；按 `feature-development-spec.md` 第 1.3 条尽量原样移植上游已验证核心，仅写薄胶水接入三层门禁与 `HostStatusWriter`。 |
| **`:features:bilibili`** | 独立 Hook 模块，依赖边界与 `:features:coolapk` 一致，与其它业务域零横向依赖。 |
| **`:data:api` / `:data:local` / `:data:template`** | 新增独立偏好切片 `CoolApkPrefsSlice` 与 `BilibiliPrefsSlice`，接入 `SharedPrefsDataSource`、`HostConfigJsonCodec`（同步更新 `HookConfigJsonCompatibilityTest`）与 `:data:template` 的 5 套预设场景。 |
| **`:ui:shell`** | 在主页应用列表展示「酷安」「哔哩哔哩」卡片及三态徽章，详情页提供总开关、分组子开关与已审计版本提示（零 Root/Xposed/`PackageManager` 依赖）。 |
| **`:app`** | 在 `AppCompositionRoot.allHealthProbes` 登记两者的独立健康探针，支持常规作用域批量重启与脱敏诊断报告聚合。 |

## 3. 安全、稳定性与合规红线

1. **三层开关门禁与零副作用**：入口首行校验 `globalEnabled && <app>MasterEnabled && <subFeature>`；全关时立即返回，严禁注册任何 Hook 或加载 DexKit，并写出正常跳过状态。
2. **非阻塞与加固分阶段 DEX 安全**：酷安/B 站 APK 体量大且存在加固或延迟加载 DEX 场景，严禁在主线程同步全量扫描 DexKit；必须走版本分桶缓存 + 异步有界扫描 + 就绪后释放临时 Hook，并接入 `SafeHookGuard` 异常/重入熔断。
3. **安全降级（防误杀正常内容）**：无法唯一确认广告特征或宿主版本漂移时，必须保留原生内容并向独占状态文件上报 `PARTIAL` / `FAILED`，严禁用用户可控文本做宽泛正则误删正常帖子或视频。
4. **配置收口与零原生 Toast**：配置统一由 HyperEnhanced 主进程经 `HostConfigSyncPort` 写入宿主 CE 路径（不要求保留上游独立的宿主内设置页入口，除非另有需求）；UI 反馈统一走 `HyperFeedbackPillOverlay`。
5. **开源合规与归属**：保留 MIT / 对应上游版权头，并在 `AboutScreen.kt`（`INTEGRATED_MODULES` 与「开源协议与版权声明」弹窗）完成登记。

## 4. 验收标准

- `./gradlew.bat :verifyModuleDependencies --no-daemon`、`ArchitectureGuardTest`、`ScopeManifestConsistencyTest` 与 `HookConfigJsonCompatibilityTest` 全部通过（0 违规）。
- `:app-ui:assembleDebug` 保持 0 `.so` / 0 Xposed / 0 Root，酷安与哔哩哔哩详情页在 5 套模板场景下渲染与交互正常。
- 关闭总开关或对应子开关并重启目标应用后，广告与界面完全恢复原生且零残留；开启后核心广告位有效净化，连续冷启动无 ANR/卡死，主进程健康探针显示绿色正常。
