package com.hyper.enhanced

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hyper.enhanced.data.api.DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT
import com.hyper.enhanced.data.api.DEFAULT_PREDICTIVE_BACK_DISTANCE_DP
import com.hyper.enhanced.data.api.MAX_PREDICTIVE_BACK_CURVE_PERCENT
import com.hyper.enhanced.data.api.MAX_PREDICTIVE_BACK_DISTANCE_DP
import com.hyper.enhanced.data.api.MIN_PREDICTIVE_BACK_CURVE_PERCENT
import com.hyper.enhanced.data.api.MIN_PREDICTIVE_BACK_DISTANCE_DP
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.local.SharedPrefsDataSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MiuiHomePreferencesTest {

    @Test
    fun miuiHomePreferences_defaultsPersistAndTriggerHookConfigChange() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = SharedPrefsDataSource(context)

        val initial = source.load()
        assertTrue(initial.miuiHomeMasterEnabled)
        assertTrue(initial.miuiHomeFixPredictiveBack)
        assertEquals(DEFAULT_PREDICTIVE_BACK_DISTANCE_DP, initial.miuiHomePredictiveBackDistanceDp)
        assertEquals(DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT, initial.miuiHomePredictiveBackCurvePercent)

        val disabledFix = initial.copy(miuiHomeFixPredictiveBack = false)
        assertTrue(source.hasHookConfigChanged(initial, disabledFix))
        source.save(disabledFix, initial)

        val reloaded1 = source.load()
        assertTrue(reloaded1.miuiHomeMasterEnabled)
        assertFalse(reloaded1.miuiHomeFixPredictiveBack)

        val updatedDistance = reloaded1.copy(miuiHomePredictiveBackDistanceDp = 220)
        assertTrue(source.hasHookConfigChanged(reloaded1, updatedDistance))
        source.save(updatedDistance, reloaded1)
        assertEquals(220, source.load().miuiHomePredictiveBackDistanceDp)

        val updatedCurve = updatedDistance.copy(miuiHomePredictiveBackCurvePercent = 240)
        assertTrue(source.hasHookConfigChanged(updatedDistance, updatedCurve))
        source.save(updatedCurve, updatedDistance)
        assertEquals(240, source.load().miuiHomePredictiveBackCurvePercent)

        val outOfRangeLow = updatedCurve.copy(
            miuiHomePredictiveBackDistanceDp = 10,
            miuiHomePredictiveBackCurvePercent = 50
        )
        source.save(outOfRangeLow, updatedCurve)
        val clampedLow = source.load()
        assertEquals(MIN_PREDICTIVE_BACK_DISTANCE_DP, clampedLow.miuiHomePredictiveBackDistanceDp)
        assertEquals(MIN_PREDICTIVE_BACK_CURVE_PERCENT, clampedLow.miuiHomePredictiveBackCurvePercent)

        val outOfRangeHigh = clampedLow.copy(
            miuiHomePredictiveBackDistanceDp = 999,
            miuiHomePredictiveBackCurvePercent = 500
        )
        source.save(outOfRangeHigh, clampedLow)
        val clampedHigh = source.load()
        assertEquals(MAX_PREDICTIVE_BACK_DISTANCE_DP, clampedHigh.miuiHomePredictiveBackDistanceDp)
        assertEquals(MAX_PREDICTIVE_BACK_CURVE_PERCENT, clampedHigh.miuiHomePredictiveBackCurvePercent)

        val disabledMaster = clampedHigh.copy(miuiHomeMasterEnabled = false)
        assertTrue(source.hasHookConfigChanged(clampedHigh, disabledMaster))
        source.save(disabledMaster, clampedHigh)

        val reloaded2 = source.load()
        assertFalse(reloaded2.miuiHomeMasterEnabled)
        assertFalse(reloaded2.miuiHomeFixPredictiveBack)

        assertFalse(source.hasHookConfigChanged(ModulePreferences(), ModulePreferences()))
    }
}
