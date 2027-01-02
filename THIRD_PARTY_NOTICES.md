# 第三方开源组件与归属声明（Third-Party Notices）

**HyperEnhanced** 以 **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)** 协议开源（见根目录 [LICENSE](LICENSE)）。

本项目整合了来自多个开源项目的代码与能力（含 GPL-3.0、AGPL-3.0、LGPL-2.1 / LGPL-3.0、MIT 与 Apache-2.0 等协议）。依据 **GPL-3.0 第 13 条**，与 AGPL-3.0 组件的合并作品在分发时需同时满足对应协议义务：**保留原作者版权头与许可证声明、明确标注修改内容，并在对外分发二进制包（如 `publicStable`）时提供对应完整源代码。**

> 本声明与 [AboutScreen.kt](ui/shell/src/main/kotlin/com/hyper/enhanced/ui/shell/settings/AboutScreen.kt) 中的 `INTEGRATED_MODULES` / `OPEN_SOURCE_REFERENCES` 及「开源协议与版权声明」弹窗保持同步。

---

## 1. 整合的开源模块与移植代码

| 项目 | 作者 / 版权归属 | 协议 | 涉及模块 / 位置 | 用途与修改说明 |
| :--- | :--- | :--- | :--- | :--- |
| [HyperPasskey](https://github.com/Howard20181/HyperPasskey) (`v1.6.0-beta1`) | Copyright (C) Howard20181 | `GPL-3.0` | `:features:passkey`、`:core:hook-java`（`DexKitPersistentCache.kt`） | 通行密钥与自动填充增强、DexKit 持久化缓存适配；已接入三层开关门禁与独占状态文件 |
| [XiaomiHelper / Hyper Helper](https://github.com/HowieHChen/XiaomiHelper) | Copyright (C) 2023-2026 HowieHChen (`howie.dev@outlook.com`) | `GPL-3.0-or-later` / `AGPL-3.0-or-later`（注：上游仓库根目录 LICENSE 为 GPL-3.0，部分整合文件头标注 GPL-3.0-or-later / AGPL-3.0-or-later） | `:native-runtime`（`entry/native_entry.cpp`、`targets/miuihome/home_runtime.cpp`）、`:features:system-tweaks`（`SettingsGoogleEntryHook.kt`）、`:features:systemui-icons`（`dev.lackluster.mihelper.hook.rules.systemui.*`） | 桌面预测性返回原生引擎（改用通用 `hyos_spawner` 路由与直接 CE/DE JSON 配置读取）、设置首页 Google 入口与 SystemUI 状态栏图标调整/双排信号/自定义 Wi-Fi 图标美化（移植至原生 `libxposed 102`，接入三层门禁与独占状态文件 `systemui_icons`） |
| [HyperCeiler](https://github.com/ReChronoRain/HyperCeiler) | Copyright (C) 2023-2026 HyperCeiler Contributors / ReChronoRain | `AGPL-3.0`（依 GPL-3.0 第 13 条兼容） | `:core:design`（`HyperAuroraBackground.kt`）、`:ui:shell`（`AboutScreen.kt`）、`:features:system-tweaks`（`ContactsBusinessHallAdBlockHook.kt`、`SecurityCenterNetworkAssistantHook.kt`、`MediaVolumeStepsHook.kt` 概念参考）、`:features:intentresolver`（规则点概念参考） | BgEffect 动态着色器、关于页布局与滚动动效、网络助手离线配置恢复、通讯录营业厅去广告与离线配置禁用、IntentResolver 规则点参考；`HyperCard` / `HyperEqualWidthCardRow` / `HyperSwitchPreference` 卡片与开关组件及媒体音量阶数为 HyperEnhanced 纯 Compose 独立原创自研 |
| [SuperLyric](https://github.com/HChenX/SuperLyric) (`v4.2`) | Copyright (C) 2025-2026 HChenX；`MobileMusicProvider.java` 另保留 Copyright (C) 2026 liuran001 | `GPL-3.0` | `:features:superlyric` 及其 7 个内部子模块 | 超级歌词系统服务与 14 款主流音乐播放器适配；已按架构规范严格封装，不对外以 `api(project(...))` 透出子模块 |
| [FanqieHook](https://github.com/afwfv/FanqieHook) (`v0.9.3`) | Copyright (c) 2026 afwfv | `MIT` | `:features:fanqie`（`dev.operit.fanqiehook.*`） | 番茄免费小说广告拦截、界面净化、本地 VIP 解锁与反检测；保留原作者版权头并接入统一三层门禁 |
| [Coolapk Purifier](https://github.com/yylsping/coolapk-purifier) (`v2.11.0`) | Copyright (c) 2026 yylsping | `MIT` | `:features:coolapk`（`io.github.yylsping.coolapkpurifier.*`） | 酷安开屏/信息流/评论/热搜去广告、屏蔽更新与底栏精简（已通过供应链安全审计；移除独立宿主页 UI 与原生 `Toast`，适配 `extractNativeLibs=false` 与 API 33+ `PackageInfoFlags`，接入三层门禁与独占状态文件 `coolapk_purifier`） |
| [Hybrid Mount](https://github.com/Hybrid-Mount/meta-hybrid_mount) | Hybrid-Mount Contributors | `Apache-2.0` | `:core:design`（`HyperDynamicLogo.kt`） | 移植 `webui/src/components/DynamicLogo.vue` 同心圆弧几何与动效时序 |

---

## 2. 外部依赖库、字体与数据源

| 组件 | 坐标 / 来源 | 作者 / 组织 | 协议 | 用途说明 |
| :--- | :--- | :--- | :--- | :--- |
| SuperLyricApi | `com.github.HChenX:SuperLyricApi` (`https://github.com/HChenX/SuperLyricApi`) | HChenX | `LGPL-2.1` | 超级歌词跨进程接口与探针协议 |
| HookTool & DexkitCache | `com.github.HChenX:HookTool`、`com.github.HChenX:DexkitCache` (`https://github.com/HChenX/HookTool`) | HChenX | 上游开源库（请分发时核对对应版本仓库许可声明） | SuperLyric Hook 工具与 DexKit 持久化缓存 |
| MIUIX | `top.yukonga.miuix.kmp:*` (`https://github.com/compose-miuix-ui/miuix`) | compose-miuix-ui | `Apache-2.0` | HyperOS 风格 Jetpack Compose UI 组件库与 HyperOS 3 极光参数（`BgEffectConfig.kt`） |
| libxposed | `io.github.libxposed:{api,service}` (`https://github.com/libxposed/api`) | libxposed | `Apache-2.0` | Modern Xposed API 102 与服务绑定 |
| libsu | `com.github.topjohnwu.libsu:core:6.0.0` (`https://github.com/topjohnwu/libsu`) | topjohnwu | `Apache-2.0` | Root Shell 封装（仅 `:core:root` 使用；`third_party/local-maven/` 提供离线构建镜像副本） |
| DexKit | `org.luckypray:dexkit` (`https://github.com/LuckyPray/DexKit`) | LuckyPray | `LGPL-3.0` | 按需懒加载与缓存的 DEX 特征检索库 |
| ShadowHook | `com.bytedance.android:shadowhook` (`https://github.com/bytedance/android-inline-hook`) | ByteDance | `MIT` | Android Inline Hook 原生后端（供 `:native-runtime` 使用） |
| lyrics-core | `com.mocharealm.accompanist:lyrics-core` (`https://github.com/mocharealm/accompanist`) | MochaRealm | `Apache-2.0` | 歌词解析核心依赖 |
| OkHttp | `com.squareup.okhttp3:okhttp` (`https://github.com/square/okhttp`) | Square | `Apache-2.0` | HTTP 客户端（供歌词网络模块使用） |
| MCP Kotlin SDK | `io.modelcontextprotocol:kotlin-sdk-server` | Anthropic / Model Context Protocol | `MIT` | 本机回环 MCP 服务器协议实现（`:core:mcp`） |
| Ktor | `io.ktor:ktor-server-{cio,core,auth}` | JetBrains | `Apache-2.0` | 本机回环 MCP HTTP/SSE 服务端引擎（`:core:mcp`） |
| Gson | `com.google.code.gson:gson` (`https://github.com/google/gson`) | Google | `Apache-2.0` | JSON 序列化/反序列化 |
| Kotlin & kotlinx | `org.jetbrains.kotlin:*`、`org.jetbrains.kotlinx:*` | JetBrains | `Apache-2.0` | 开发语言、协程与序列化库 |
| Jetpack Compose & AndroidX | `androidx.*` | Google Inc. / AndroidX | `Apache-2.0` | 界面框架与基础支持库 |
| org.json | `org.json:json` | JSON.org | JSON License | JVM 单元测试 JSON 依赖 |
| JUnit 4 / JUnit 5 / Robolectric | `junit:junit`、`org.junit:*`、`org.robolectric:robolectric` | JUnit / Robolectric | `EPL-1.0` / `EPL-2.0` / `MIT` | 单元测试框架与 Android 运行时模拟（仅测试作用域） |
| Josefin Sans | `https://github.com/googlefonts/josefinsans` | Santiago Orozco | `SIL OFL-1.1` | 关于页眉题展示字体 |
| iCloud 中国节假日日历源 | `https://calendars.icloud.com/holidays/cn_zh.ics` | Apple Inc. | Public ICS Feed | 小米日历增强「中国法定节假日与调休」预设订阅源 |

---

## 3. 伴生独立子工程边界说明：`he-systemless-api`

仓库根目录下的 `he-systemless-api/` 为独立自研的 **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)** KernelSU Systemless Overlay/Bind 与双运行时 Zygisk 后端子工程（使用独立的 `he-systemless-api/LICENSE`；`hectl` CLI 工具已独立位于主仓库 `tools/hectl/`）：

- **构建隔离**：当前未纳入主工程 `settings.gradle.kts` 构建，不被 `:app` 或 `:app-ui` 依赖，也不会打入主 APK。
- **许可证与代码边界**：已彻底清除历史 HMA-OSS / `AGPL-3.0` 遗产代码与 `LICENSE.md`，零复用任何原 `AGPL-3.0` 代码，独立输出可刷入 KernelSU 的 ZIP 产物（`APKS/HE-systemless-API-*.zip`）。

---

## 4. 新增模块合规核验记录（酷安与哔哩哔哩）

- **酷安广告净化（`com.coolapk.market` / `:features:coolapk`）**：已落盘并登记于第 1 节（移植自 `yylsping/coolapk-purifier` `v2.11.0`，`MIT` 协议，供应链审计通过）。
- **哔哩哔哩广告净化（`tv.danmaku.bili` / `:features:bilibili`）**：为 **HyperEnhanced 原创自研实现（`GPL-3.0-or-later`）**，无外部移植代码。此前审计的社区项目因协议冲突、禁止二次分发或归档均已明确拒绝复用：
  - `jichuo1/Bilibili_Innocent_Lab`（`AGPL-3.0-or-later` / 历史 `GPL-3.0-only`）— 拒绝
  - `feSHt377/FuckBiliAds`（无标准开源许可证，禁止二次分发）— 拒绝
  - `HSSkyBoy/BBZQ`（`MulanPubL-2.0`）— 拒绝
  - `yujincheng08/BiliRoaming`（已归档、`GPL-3.0-only` / 旧 Xposed API）— 拒绝
  - `BiliRoamingX/BiliRoamingX`（ReVanced 字节码补丁框架，不适用 `libxposed 102`）— 拒绝

---

## 5. 合规与维护约定

1. **禁止移除版权头**：任何移植或修改自上游项目的源码文件，须保留原有 `SPDX-License-Identifier`、作者 `Copyright` 行及修改记录注释。
2. **源码公开义务**：凡公开发布包含 `GPL-3.0` / `AGPL-3.0` 组件的构建产物（如 `publicStable`），须同时公开对应版本的完整源代码与构建脚本说明。
3. **LGPL 义务说明**：`SuperLyricApi`（`LGPL-2.1`）与 `DexKit`（`LGPL-3.0`）依对应许可证要求保留声明与来源信息。
4. **同步登记流程**：每次新增第三方依赖或整合模块时，须同步更新本文件与 [AboutScreen.kt](ui/shell/src/main/kotlin/com/hyper/enhanced/ui/shell/settings/AboutScreen.kt)。
