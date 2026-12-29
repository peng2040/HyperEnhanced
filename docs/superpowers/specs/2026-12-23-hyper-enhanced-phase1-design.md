# HyperEnhanced 第一期设计文档

> **[历史归档]** 本文档为 2026-12-23 早期阶段设计/实施记录，其中旧模块名与接口已被当前五层单向依赖架构取代。现行规范请以 [feature-development-spec.md](../../feature-development-spec.md) 与 [README.md](../../../README.md) 为准。

- **日期**：2026-12-23
- **目标平台**：小米 HyperOS 4（已实测真机：Android 17 / SDK 37，HyperOS `OS4.0` / `V816`）
- **权限与框架**：KernelSU（`libsu 6.0.0`）+ LSPosed（`libxposed 102.0.0`）+ MIUIX（`0.9.5-rc05` Jetpack Compose）
- **应用标识**：应用名 `HyperEnhanced`，包名 `com.hyper.enhanced`

## 1. 背景与目标

HyperOS 4 系统内置的日历、时钟、超级小爱等应用存在功能缺失与体验不佳的问题。本项目旨在打造一个可扩展的 HyperOS 4 增强模块，**第一期聚焦三大核心痛点**：

1. **`.ics` 文件完整解析与双向导入**：支持从文件管理器 / 微信 / QQ 直接点击 `.ics` 唤起导入，也支持在模块内选择文件导入；完整兼容 RFC 5545（含教务系统 / WakeUp 导出的单双周 `RRULE`、`EXDATE`、时区、教室与教师提取）及 UID 幂等去重（增量更新/覆盖或追加）。
2. **双目标写入（小米日历 + 超级小爱「小爱课程表」）**：
   - **小米日历**：通过标准 `CalendarContract`（配合 KernelSU Root 兜底保障写入权限）写入 `Events`、`Reminders`、`ExtendedProperties` 与 `uid2445`，支持增量更新与清理。
   - **超级小爱 · 小爱课程表**：基于真机逆向探测得到的 `com.miui.voiceassist` 真实数据结构（`CourseBeanEntity` / `CourseBeanDataEntity` / `CoursesEntity` / `CourseSetting` / `SectionsEntity`、`class_schedule_widget_config.json`、`com.miui.data.action.UPDATE_COURSE_DATA`、`com.xiaomi.voiceassistant.timeTableWidget.refresh`），实现结构化转换、KernelSU 安全落盘与 LSPosed Hook 注入/刷新。
3. **上课前双保险提醒**：导入时写入日历原生提醒分钟数，同时由模块自身通过 `AlarmManager` 精准定时触发高优先级课前通知（展示课程名、教室、上课时间，开机与时间变更自动重排），并为后续接入 HyperOS 超级岛焦点通知与系统时钟闹钟预留策略接口。
4. **MIUIX 原生风格与线条画图标**：宿主 App 全面使用 MIUIX 组件库，应用图标与内页功能图标统一采用极简等宽描边**线条画（Line-Art）**矢量风格。

## 2. 非目标与边界

- 第一期不实现小米时钟深度改造（仅在架构中预留扩展位 `feature-clock` 与提醒联动接口）。
- 第一期不强制修改小米云端服务器接口（超级小爱课程表通过本地持久化 + LSPosed Hook 合并与桌面组件刷新实现离线可用且不丢数据）。
- 宿主 App 保持零网络权限（无 `INTERNET` 声明），纯本地隐私安全运行。

## 3. 架构路线对比与选型

| 方案 | 优点 | 缺点 | 结论 |
| :--- | :--- | :--- | :--- |
| A. 纯 LSPosed Hook 注入 | 直接寄生在系统 App 内 | 系统 App 更新易失效，进程未启动时无法保障精准课前提醒 | 不采用 |
| B. 纯 KernelSU Root 写入 | 无 Hook 维护成本 | 超级小爱课程表有内存缓存与云同步，纯写文件难以实时刷新 UI/小组件 | 不采用 |
| **C. 混合分层架构** | **独立 MIUIX 宿主 + KernelSU Root 通道 + LSPosed 精准 Hook** | 模块略多，但职责清晰、易单测、易扩展到时钟/日历等后续期 | **采用** |

## 4. 模块划分与核心契约

```text
d:\HyperEnhanced
├── core-ics/             # 纯 JVM Kotlin 模块：RFC 5545 .ics 解析、RRULE 展开、课程结构推断、CourseScheduleModel
├── core-root/            # Android Library：KernelSU / libsu 封装、安全文件读写、Broadcast/DB 辅助、环境诊断
├── core-hook/            # Android Library：libxposed 102 入口、跨进程配置读取、按包名路由到 XiaoAi / Calendar Hook
├── feature-calendar/     # Android Library：小米日历 CalendarContract + Root 兜底写入、UID 去重覆盖、Reminders
├── feature-xiaoai/       # Android Library：CourseBeanEntity JSON 序列化、class_schedule_widget_config 写入、刷新广播与 Hook
├── feature-reminder/     # Android Library：AlarmManager 精准课前提醒调度、高优先级通知、开机/时区重排
└── app/                  # MIUIX Compose 宿主 App：首页仪表盘、.ics 双向导入预览、课表与提醒管理、线条画图标
```

### 4.1 `.ics` 解析与数据模型 (`core-ics`)

- `IcsEvent`: `uid`, `summary`, `location`, `description`, `startEpochMillis`, `endEpochMillis`, `timeZoneId`, `allDay`, `rrule`, `exDates`, `alarmMinutes`
- `ParsedCourse`: 从 `IcsEvent` 推断课程名 `name`、教室 `location`、教师 `teacher`、星期 `dayOfWeek (1..7)`、起止节次 `startSection..endSection`、周次列表 `weeks: List<Int>`、单次上课起止时间 `startTime` / `endTime`
- `IcsParser.parse(content: String): IcsParseResult`：处理折行（CRLF + 空格/Tab）、转义字符（`\n`, `\,`, `\;`）、`TZID` 与 `Z` UTC 时间、单双周 `RRULE`（`FREQ=WEEKLY`, `INTERVAL`, `COUNT`, `UNTIL`, `BYDAY`）与 `EXDATE` 排除。
- `ImportDedupMode`: `REPLACE_BY_UID_OR_SOURCE`（增量更新/覆盖已有课表）与 `APPEND`（仅追加）。

### 4.2 小米日历适配 (`feature-calendar`)

- 优先通过 `ContentResolver` + `CalendarContract` 读写；若系统权限受限，提供一键授予 `READ_CALENDAR`/`WRITE_CALENDAR`（支持通过 KernelSU `pm grant` 自动授权）。
- 在 `Events` 中写入 `UID_2445` 与 `CUSTOM_APP_PACKAGE = "com.hyper.enhanced"`，使增量更新/覆盖精准识别模块导入的日程，绝不误删用户原有个人日程。
- 按用户选择的提前分钟数写入 `CalendarContract.Reminders`（`METHOD_ALERT`）。

### 4.3 超级小爱「小爱课程表」适配 (`feature-xiaoai` + `core-hook`)

- **数据结构**：严格对齐真机 `com.miui.voiceassist` 的 `CourseBeanEntity` JSON 协议：
  - `code = 0`
  - `data`: `id`, `name`, `current = 1`, `courses: List<CoursesEntity>`, `setting: CourseSetting`（含 `startSemester`, `totalWeek`, `presentWeek`, `weekStart`, `sectionTimes` JSON）, `info: CourseInfoEntity`
  - `CoursesEntity`: `id`, `ctId`, `name`, `day (1..7)`, `position`（教室）, `teacher`, `sections`（如 `"1,2"`）, `weeks`（如 `"1,2,3,..."`）, `sectionsData`（`i`, `s`, `e`, `index`）, `order`, `legal = true`
- **双通道落盘与生效**：
  1. 通过 KernelSU Root 将生成的 `CourseBeanEntity` JSON 写入 `/data/data/com.miui.voiceassist/files/hyper_enhanced_course_bean.json`（及兼容写入小组件配置）并修正属主（与 `com.miui.voiceassist` UID 一致）。
  2. 通过 LSPosed Hook `com.miui.voiceassist` 中的 `AbsTimeTableWidget` / `CourseBeanEntity` 加载与 `ClassScheduleUpdateReceiver`，优先读取本地注入的 `.ics` 课表数据并防止云端空课表覆盖；导入完成后发送 `com.miui.data.action.UPDATE_COURSE_DATA` 与 `com.xiaomi.voiceassistant.timeTableWidget.refresh` 广播立即刷新桌面小组件。

### 4.4 上课前双保险提醒 (`feature-reminder`)

- 将导入后的课程未来实例持久化到本地 JSON 存储（`ReminderStore`）。
- 通过 `AlarmManager.setExactAndAllowWhileIdle`（配合 KernelSU 自动放行精确闹钟与通知权限）为最近即将到来的课程注册精准闹钟，触发时通过 `NotificationManager` 弹出高优先级 `IMPORTANCE_HIGH` 课前提醒通知（显示课程名、教室、上课时间与提前分钟数），并在触发后自动调度下一节课。
- 监听 `BOOT_COMPLETED`、`TIME_SET`、`TIMEZONE_CHANGED` 自动重排提醒。

### 4.5 UI 与图标规范 (`app`)

- 使用 MIUIX (`top.yukonga.miuix.kmp`) 构建 3 个主标签页：
  1. **概览（导入）**：KernelSU / LSPosed 状态卡片、一键选择 `.ics` 文件、最近导入课表摘要与快捷操作。
  2. **课表与提醒**：已导入课程列表预览、课前提醒总开关与提前分钟数配置、立即测试提醒。
  3. **模块设置**：默认写入目标（日历/小爱课程表）、去重策略、权限一键自检（通过 Root 自动补齐日历/通知/精确闹钟权限）、关于页。
- **外部 `.ics` 接管**：注册 `IcsImportActivity` 处理 `ACTION_VIEW`（`text/calendar`、`application/octet-stream`、`.ics` 路径）与 `ACTION_SEND`，弹出完整 MIUIX 导入预览与确认页。
- **线条画图标**：
  - App 启动图标采用自定义矢量线条画（等宽圆头描边：日历格线 + 课程波纹/星芒，HyperOS 蓝灰极简配色）。
  - App 内功能图标统一采用自定义线条画 `ImageVector` 或 MIUIX 细线符号图标，保持全应用视觉一致。
