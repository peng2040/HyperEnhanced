# HyperEnhanced (`v1.1.0-RC1`)

面向小米 **HyperOS 4**（Android 17）的系统应用增强模块，基于 **KernelSU**（`libsu 6.0.0`）、**LSPosed**（`libxposed 102`）与 **MIUIX**（Jetpack Compose）构建，所有增强入口原生融入系统应用设置页，采用原生 Android Picker API 与底部浮层交互，零存储权限依赖。

## 1.1.0-RC1 核心功能

### 1. 系统 `.ics` 文件打开方式与原生底部浮层
- 注册为系统 `.ics` 打开方式，点击任意 `.ics` 文件直接弹出透明暗底 MIUIX 底部浮层，支持一键 **导入到小米日历** 与 **导入到小爱课程表**。
- 完整兼容 RFC 5545 标准及主流教务系统 / Agrife / WakeUp 导出的 `.ics` 文件（折行、转义、`TZID`/UTC 时区、单双周 `RRULE`、`EXDATE`、教师/教室/节次识别、起始周自动反推与确定性 UID 去重）。

### 2. 小米日历增强（`com.android.calendar`）
- 在小米日历设置页顶部原生注入 **HyperEnhanced 增强** 分组（R8 无关运行时不变量探测，零存储权限走 SAF Picker）：
  - **`.ics` 文件导入**：将课表或任意 `.ics` 写入独立本地子日历，原生支持小米日历勾显与配色。
  - **预设与合订集管理**：内置「历史上的今天」「中国法定节假日与调休」「传统农历与二十四节气」预设及在线 `.ics` URL 订阅，支持随时一键彻底删除整组合订集。
  - **导出日历为 `.ics`**：将本机任意日历或合订集导出为标准 RFC 5545 `.ics` 文件。

### 3. 超级小爱 · 小爱课程表增强（`com.miui.voiceassist`）
- **「教务网站导入」原地复活**：接管小爱课程表设置页已下线的教务导入按钮，直接唤起 `.ics` 课表导入弹窗；复用登录态调用云端多课表接口始终新建独立课表、先切表再上传课程，按 5 / 7 / 3（共 15 节，含午休课程）精准同步节数与作息，返回小爱自动刷新生效。
- **「课程提醒」接管**：接管小爱课程表设置页「课程提醒」，弹出统一的 **课表闹钟与上课倒计时** 控制面板。

### 4. 小米时钟联动与全课程实时上课倒计时（`com.android.deskclock`）
- **智能早课起床闹钟**：自动读取小爱当前激活课表（`CourseData.xml`，缺失时回退本地导入缓存），上午有课按第一节课前 N 分钟（默认 40 分钟）原生写入小米时钟，上午无课自动关闭，带跨日防误响保护。
- **智能午休起床闹钟**：仅当 `12:05–14:20` 无课（有午休）且 `14:20–14:40` 有课时按前 N 分钟（默认 25 分钟）开启；中午有课或 `14:30` 无课均自动关闭。
- **无侵入与防呆设计**：使用专属整型 `external_id`（`910401` / `910402`）写入 `content://com.android.deskclock/alarm`，绝不修改用户原有手动闹钟；尊重当天在小米时钟里的手动关闭状态。
- **全课程实时上课倒计时**：覆盖全天所有课程，采用 Android 16/17 原生 `Chronometer` 倒计时与 `PromotedOngoing` 实时胶囊样式，开课瞬间与无课日自动撤下，通知栏自带「关闭本次倒计时」按钮。
- **小米时钟设置页防呆总控**：在小米时钟 `SettingsActivity` / `AlarmSettingsActivity` 顶部注入「HyperEnhanced 增强 → 课表闹钟与上课倒计时」总控入口，实现四处防呆随时关闭。

### 5. 通行密钥增强（整合自 HyperPasskey · GPL-3.0）
- 覆盖 `system`、`com.android.settings`、`com.miui.securitycenter`、`com.xiaomi.scanner` 4 个作用域，修复混合扫码、GMS 原生凭据选择器、Android 17 第三方管理器开关失灵、后台静默重置自动填充及扫一扫劫持二维码。
- DexKit 特征引擎仅在「系统设置」与「手机管家」命中且开关开启时按需懒加载，并持久化缓存至设备保护存储。

### 6. 控制台体验
- 纯净 3 胶囊悬浮毛玻璃底栏（**主页（带启用项角标）/ 设置 / 关于**）、LSPosed 风格 Hero 双热区卡片（左侧检查 ROOT / LSPosed，右侧大圆勾切换全局总开关）、绿/灰/红三态对齐胶囊徽章、全套 MIUIX 原生 `Symbol` 图标。
- 三层严格开关门禁（全局总开关 && 应用总开关 && 子开关），关闭后跳过 Hook 注册与 DexKit 加载，并落盘健康状态 JSON。
- 首次启动一体化流程（用户协议 / 隐私协议确认 + 3 屏极简新手引导），在「关于 → 其他」常驻重看与查阅入口。
- 全面屏 Edge-to-Edge 与 Android 预测性返回 / `BackHandler` 逐层回退，右上角电源三级菜单（重启常规作用域 / 重启 SystemUI / 冷重启，均附二次确认），全应用禁用原生 `Toast` 并统一采用底部自绘悬浮胶囊。

## LSPosed 推荐作用域

- `com.android.calendar`（小米日历）
- `com.miui.voiceassist`（超级小爱）
- `com.android.deskclock`（小米时钟）
- `system`（系统框架）
- `com.android.settings`（系统设置）
- `com.miui.securitycenter`（手机管家）
- `com.xiaomi.scanner`（扫一扫）

## 模块结构

```text
HyperEnhanced/
├── app/                # MIUIX Compose 控制台、原生底部浮层、首启协议与新手引导
├── core-ics/           # 纯 JVM RFC 5545 .ics 解析与课程结构推断引擎（含单元测试）
├── core-root/          # KernelSU / libsu 封装、宿主配置同步与环境/健康探测
├── core-hook/          # LSPosed (libxposed 102) 入口：日历/时钟设置页原生注入与小爱课程表 Hook
├── feature-calendar/   # 独立子日历合订集、内置预设、在线 .ics 订阅与 RFC 5545 导出（含单元测试）
├── feature-xiaoai/     # 超级小爱云端/本地课表序列化与 15 节作息同步（含单元测试）
├── feature-reminder/   # 小爱课表读取、早课/午休智能闹钟、小米时钟同步与全课程实时倒计时（含单元测试）
├── feature-passkey/    # 通行密钥与自动填充增强（移植自 HyperPasskey · GPL-3.0）
└── docs/               # 设计文档、开发规范、实施计划与架构蓝图
```

## 构建与测试

```powershell
# 运行全模块单元测试
.\gradlew.bat :core-ics:test :feature-calendar:testDebugUnitTest :feature-xiaoai:testDebugUnitTest :feature-reminder:testDebugUnitTest --no-daemon

# 个人自用稳定版（沿用本机 debug 签名，产物位于 APKS/HyperEnhanced-private-stable.apk）
.\gradlew.bat :app:assemblePrivateStable --no-daemon

# 对外公开稳定版（先参考 keystore.properties.example 配置独立私钥，产物位于 APKS/HyperEnhanced-public-stable.apk）
.\gradlew.bat :app:assemblePublicStable --no-daemon
```

## 相关文档

- [新增功能开发规范](docs/feature-development-spec.md)
- [二期路线图：社区模块整合计划](docs/roadmap-phase2-consolidation.md)
- [未来 UI 架构蓝图](docs/ui-architecture-blueprint.md)
- [第一期设计文档](docs/superpowers/specs/2026-12-23-hyper-enhanced-phase1-design.md)
- [第二期设计文档](docs/superpowers/specs/2026-12-23-hyper-enhanced-phase2a-design.md)
