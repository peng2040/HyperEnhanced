package com.hyper.enhanced.ui.debug

/**
 * Targets for the "Bridge 5 弹窗直通车" launcher inside the debug drawer.
 */
enum class DebugBridgeSheetTarget(val title: String, val subtitle: String) {
    ICS_IMPORT(title = ".ics 导入弹窗", subtitle = "通用选择模式（日历 + 小爱）"),
    CALENDAR_PRESETS(title = "预设与合订集", subtitle = "管理子日历与一键内置预设"),
    CALENDAR_EXPORT(title = "日历导出弹窗", subtitle = "选择日历导出为 RFC 5545 .ics"),
    XIAOAI_IMPORT(title = "小爱课表导入", subtitle = "直达小爱云端课表导入弹窗"),
    CLASS_ALARM_CONTROL(title = "课表闹钟总控", subtitle = "早课 / 午休闹钟与实时倒计时")
}
