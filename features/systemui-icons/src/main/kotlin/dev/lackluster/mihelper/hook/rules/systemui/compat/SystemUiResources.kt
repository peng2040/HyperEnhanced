/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * This file is part of XiaomiHelper project
 * Copyright (C) 2025 HowieHChen, howie.dev@outlook.com
 */
package dev.lackluster.mihelper.hook.rules.systemui.compat

import android.annotation.SuppressLint
import android.content.Context
import com.hyper.enhanced.systemuiicons.SystemUiIconsConstants

/**
 * Resolves SystemUI resource IDs lazily from the host [Context] (subset of upstream ResourcesUtils).
 */
@SuppressLint("DiscouragedApi")
internal object SystemUiResources {
    @Volatile
    private var initialized = false

    var status_bar_clock_margin_new = 0
    var stat_sys_alarm = 0
    var stat_sys_gps_on = 0
    var stat_sys_quiet_mode = 0
    var stat_sys_ringer_silent = 0
    var stat_sys_ringer_vibrate = 0
    var stat_sys_signal_0 = 0
    var stat_sys_wifi_signal_0 = 0
    var notification_icon_area = 0
    var status_bar_view_state_tag = 0
    var status_bar_icon_height = 0
    var wifi_group = 0
    var textAppearanceStatusBarNetWorkSpeedNumber = 0

    fun ensureInitialized(context: Context?) {
        if (initialized || context == null) return
        synchronized(this) {
            if (initialized) return
            val res = context.resources
            val pkg = SystemUiIconsConstants.PKG_SYSTEMUI
            fun id(name: String, type: String): Int =
                runCatching { res.getIdentifier(name, type, pkg) }.getOrDefault(0)

            status_bar_clock_margin_new = id("status_bar_clock_margin_new", "dimen")
            stat_sys_alarm = id("stat_sys_alarm", "drawable")
            stat_sys_gps_on = id("stat_sys_gps_on", "drawable")
            stat_sys_quiet_mode = id("stat_sys_quiet_mode", "drawable")
            stat_sys_ringer_silent = id("stat_sys_ringer_silent", "drawable")
            stat_sys_ringer_vibrate = id("stat_sys_ringer_vibrate", "drawable")
            stat_sys_signal_0 = id("stat_sys_signal_0", "drawable")
            stat_sys_wifi_signal_0 = id("stat_sys_wifi_signal_0", "drawable")
            notification_icon_area = id("notification_icon_area", "id")
            status_bar_view_state_tag = id("status_bar_view_state_tag", "id")
            status_bar_icon_height = id("status_bar_icon_height", "dimen")
            wifi_group = id("wifi_group", "id")
            textAppearanceStatusBarNetWorkSpeedNumber = id("TextAppearance.StatusBar.NetWorkSpeedNumber", "style")
            initialized = true
        }
    }
}
