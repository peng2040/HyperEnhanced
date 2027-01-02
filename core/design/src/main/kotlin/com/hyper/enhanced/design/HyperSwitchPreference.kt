package com.hyper.enhanced.design

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hyper.enhanced.design.motion.rememberHyperHaptics
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentColors
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.SwitchColors
import top.yukonga.miuix.kmp.basic.SwitchDefaults

val HyperSwitchPreferenceInsideMargin = PaddingValues(
    start = 16.dp,
    top = 16.dp,
    end = 24.dp,
    bottom = 16.dp
)

@Composable
fun HyperSwitchPreference(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    titleColor: BasicComponentColors = BasicComponentDefaults.titleColor(),
    summaryColor: BasicComponentColors = BasicComponentDefaults.summaryColor(),
    switchColors: SwitchColors = SwitchDefaults.switchColors(),
    insideMargin: PaddingValues = HyperSwitchPreferenceInsideMargin,
    holdDownState: Boolean = false,
    enabled: Boolean = true
) {
    val haptics = rememberHyperHaptics()
    val currentOnCheckedChange by rememberUpdatedState(onCheckedChange)
    BasicComponent(
        modifier = modifier,
        insideMargin = insideMargin,
        title = title,
        titleColor = titleColor,
        summary = summary,
        summaryColor = summaryColor,
        endActions = {
            Switch(
                checked = checked,
                onCheckedChange = currentOnCheckedChange,
                enabled = enabled,
                colors = switchColors,
                modifier = Modifier.semantics { contentDescription = title }
            )
        },
        onClick = {
            haptics.tick()
            currentOnCheckedChange(!checked)
        },
        holdDownState = holdDownState,
        enabled = enabled
    )
}
