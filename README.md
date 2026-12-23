# HyperEnhanced

面向小米 **HyperOS 4**（Android 17）的系统增强模块，基于 **KernelSU**（Root 通道）、**LSPosed**（`libxposed 102` Hook 框架）与 **MIUIX**（Jetpack Compose UI 组件库）构建，零网络权限，纯本地运行。

## 第一期已实现功能

- **`.ics` 完整解析与双向导入**（`core-ics`）：
  - 兼容 RFC 5545 标准及主流教务系统 / Agrife / WakeUp 导出的 `.ics` 文件（折行、转义、`TZID`/UTC 时区、单双周 `RRULE`、`EXDATE`、教师/教室/`节次: 8-9` 识别、`周次: 4-18` 起始周自动反推、双 `VALARM` 提醒保留与确定性 UID 去重）。
  - 支持从文件管理器 / 微信 / QQ 直接点击 `.ics` 唤起导入页，也支持在 App 内选择文件解析预览。
- **双目标写入与 LSPosed 注入**：
  - **小米日历**（`feature-calendar`）：基于标准 `CalendarContract` 写入事件、`RRULE` + `DURATION` 与全部原生提醒；通过 `CUSTOM_APP_PACKAGE = "com.hyper.enhanced"` 精准增量更新/覆盖，不误删原有个人日程。
  - **超级小爱 · 小爱课程表**（`feature-xiaoai` + `core-hook`）：按 HyperOS 4 真机实测 `com.miui.voiceassist` `CourseBeanEntity` 结构落盘并发送刷新广播，通过 LSPosed Hook 注入与防覆盖。
- **上课前双保险提醒**（`feature-reminder`）：
  - 在写入系统原生提醒的同时，由模块通过 `AlarmManager` 精准定时弹出高优先级课前通知，支持开机/时间/时区变更自动重排。
- **无 Root 兼容兜底**：
  - 未授予 Root 时仍可正常解析 `.ics`、导入小米日历与使用模块课前提醒；有 Root 自动走 KernelSU 静默授权，无 Root 自动弹出标准系统运行时权限请求并在授权后自动续跑操作。
- **视觉与交互**：
  - MIUIX `MonetSystem` 莫奈动态取色 + 悬浮胶囊底栏 + LSPosed 风格 Hero 大圆勾水印激活卡 + 全套极简等宽线条画图标 + 语义化触感振动反馈与连续物理弹簧动画 + `NoActionBar` 挖孔屏全透明 Edge-to-Edge。

## 模块结构

```text
HyperEnhanced/
├── app/                # MIUIX Compose 宿主 App（主界面、.ics 双向导入预览、线条画图标、动效与触感）
├── core-ics/           # 纯 JVM RFC 5545 .ics 解析与课程结构推断引擎（含单元测试）
├── core-root/          # KernelSU / libsu 封装、安全文件写入与环境诊断
├── core-hook/          # LSPosed (libxposed 102) 入口与超级小爱课程表 Hook
├── feature-calendar/   # 小米日历 CalendarContract 写入与 UID 幂等去重
├── feature-xiaoai/     # 超级小爱 CourseBeanEntity 序列化、Root 落盘与广播刷新（含单元测试）
├── feature-reminder/   # AlarmManager 精准课前提醒调度与高优先级通知（含单元测试）
└── docs/               # 设计文档、实施计划与未来 UI 架构蓝图
```

## 构建与测试

```powershell
# 运行单元测试并编译 Debug APK（产物位于 APKS/HyperEnhanced-debug.apk）
.\gradlew.bat :core-ics:test :feature-xiaoai:testDebugUnitTest :feature-reminder:testDebugUnitTest :app:assembleDebug --no-daemon
```

## 相关文档

- [未来 UI 架构蓝图](docs/ui-architecture-blueprint.md)（第二期起启用的双视角分组 + LSPosed Hero 状态卡 + 目标应用重启卡规范）
- [第一期设计文档](docs/superpowers/specs/2026-12-23-hyper-enhanced-phase1-design.md)
- [第一期实施计划](docs/superpowers/plans/2026-12-23-hyper-enhanced-phase1.md)
