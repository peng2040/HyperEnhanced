# HyperEnhanced Phase 2A 设计文档

> **[历史归档]** 本文档为 2026-12-23 早期阶段设计/实施记录，其中旧模块名与接口已被当前五层单向依赖架构取代。现行规范请以 [feature-development-spec.md](../../feature-development-spec.md) 与 [README.md](../../../README.md) 为准。

> 日期：2026-12-23 | 目标系统：小米 HyperOS 4（Android 17 / API 37）

## 1. 目标与边界

1. **主 App 定位升级**：HyperEnhanced 从单页 `.ics` 导入工具进化为系统 App 增强模块控制台：
   - 保留第一期全部视觉基线：**莫奈动态取色**、**悬浮胶囊底栏 + 角标**、**Hero 大圆勾水印激活卡**、**去噪分组卡片 + 右上角极简图标**、**全面屏透明 Edge-to-Edge 无黑底额头**。
   - 主页仅采用 **按宿主应用分组（HyperCeiler 风格）**，暂不实现功能域分组切换。
   - 取消主 App 内的 `.ics` 导入主页入口，所有 `.ics` 导入统一收归到对应系统 App 设置页与系统文件「打开方式」弹窗。
2. **原生 picker 风格交互体验**：
   - 系统文件管理器 / 微信 / QQ 点开 `.ics` 文件时，拉起透明暗底的原生底部弹窗（Bottom Sheet）供选择目标：**导入到小米日历** / **导入到小爱课程表**（无多余括号文字）。
   - 从小米日历设置页或小爱课程表「教务网站导入」进入时，同样以原生 SAF Picker（`ACTION_OPEN_DOCUMENT`）+ 透明暗底 MIUIX 底部弹窗承接，观感流畅无割裂。
3. **超级小爱（`com.miui.voiceassist`）增强**：
   - 复活小爱课程表设置页已下线的「教务网站导入」（DOM ID `ai-class-shedule-fe-setting-button-jiaoyu`）：替换副标题为「已由 HyperEnhanced 接管：支持 .ics 课表导入」，拦截点击并直接拉起小爱 `.ics` 导入底部弹窗（支持自定义课表名、自动推算 5/7/3 共 15 节时间表、写入后自动回到小爱刷新完成云端建表切换）。
4. **小米日历（`com.android.calendar` `v18.0.1.36`）原生增强**：
   - 核查宿主现状：宿主设置页 `CalendarActionbarSettingsActivity` 无直接 `.ics` 导入入口、无 `.ics` 导出能力、无「预设/合订集（课程表、历史上的今天、在线订阅）」独立子日历管理。
   - 通过 Hook `PreferenceFragmentCompat` / `PreferenceScreen` 在原生设置页注入「HyperEnhanced 增强」分组，提供 3 个原生风格入口：
     1. **`.ics` 文件导入**：选择本地 `.ics` → 底部弹窗自定义合订集名称与颜色 → 创建独立本地子日历并写入全部日程（可选开启课前提醒）。
     2. **预设与合订集管理**：独立本地子日历隔离（`ACCOUNT_TYPE = LOCAL`，`ACCOUNT_NAME = HyperEnhanced`），支持小米日历原生勾显/换色以及一键整组删除不误伤个人日程。包含：
        - 内置预设：历史上的今天（366 天精选中文离线库，按年循环）、中国法定节假日与调休（2026–2027 离线库）、传统农历节日与二十四节气（按需导入为可分享子日历，标注宿主自带基础节气）；
        - 在线 `.ics` 订阅源：允许新增 `INTERNET` 权限，输入任意 `.ics` URL 拉取/刷新为独立子日历；
        - 已导入合订集列表：统一展示所有课表 / 预设 / 自定义 `.ics` 合订集，支持一键更新与一键整组删除。
     3. **导出日历为 `.ics`**：将任意本机日历或合订集导出为标准 RFC 5545 `.ics` 文件（SAF `CreateDocument` 保存）。
5. **Phase 2B 预留**：小米时钟（`com.android.deskclock` `v18.28.0`）课表联动智能早起闹钟与时钟痛点补全在主页展示占位入口，待 Phase 2A 验证闭环后实施。

## 2. 关键技术方案

- **宿主配置同步**：主控台通过 `RootShell.writeFileForPackage` 将 `hyper_enhanced_hook_config.json` 写入 `com.android.calendar` 与 `com.miui.voiceassist` 私有目录，Hook 侧按文件 mtime 热读取，默认全开启。
- **日历独立子日历**：通过 `CalendarContract.Calendars`（带 `CALLER_IS_SYNCADAPTER=true`、`ACCOUNT_NAME=HyperEnhanced`、`ACCOUNT_TYPE=LOCAL`）创建与删除子日历，每张合订集对应唯一 `NAME = "he_col_<id>"` 与可见颜色。
- **日历设置页 Hook**：拦截 `androidx.preference.PreferenceFragmentCompat.setPreferenceScreen`（及 `onViewCreated` 兜底），仅当宿主 Activity 为 `com.android.calendar.settings.CalendarActionbarSettingsActivity` 时向 `PreferenceScreen` 动态插入 `PreferenceCategory` 与 3 个原生 `Preference`，点击通过显式 `ComponentName` 拉起 `com.hyper.enhanced.bridge.CalendarActionBridgeActivity`。
- **小爱课程表「教务网站导入」Hook**：在 `WebView` 加载 `ai-schedule` 页面时注入 `@JavascriptInterface`（`HyperEnhancedBridge`）与 DOM `MutationObserver`，捕获 `#ai-class-shedule-fe-setting-button-jiaoyu` 点击事件拉起 `com.hyper.enhanced.bridge.XiaoAiIcsImportActivity`，导入完成后自动回退并刷新 WebView 触发云端导入。
