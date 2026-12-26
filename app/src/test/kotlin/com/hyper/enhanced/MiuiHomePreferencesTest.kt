package com.hyper.enhanced

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hyper.enhanced.data.DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT
import com.hyper.enhanced.data.DEFAULT_PREDICTIVE_BACK_DISTANCE_DP
import com.hyper.enhanced.data.HyperEnhancedRepository
import com.hyper.enhanced.data.MAX_PREDICTIVE_BACK_CURVE_PERCENT
import com.hyper.enhanced.data.MAX_PREDICTIVE_BACK_DISTANCE_DP
import com.hyper.enhanced.data.MIN_PREDICTIVE_BACK_CURVE_PERCENT
import com.hyper.enhanced.data.MIN_PREDICTIVE_BACK_DISTANCE_DP
import com.hyper.enhanced.data.ModulePreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MiuiHomePreferencesTest {

    @Test
    fun miuiHomePreferences_defaultsPersistAndTriggerHookConfigChange() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = HyperEnhancedRepository(context)

        val initial = repo.loadPreferences()
        assertTrue(initial.miuiHomeMasterEnabled)
        assertTrue(initial.miuiHomeFixPredictiveBack)
        assertEquals(DEFAULT_PREDICTIVE_BACK_DISTANCE_DP, initial.miuiHomePredictiveBackDistanceDp)
        assertEquals(DEFAULT_PREDICTIVE_BACK_CURVE_PERCENT, initial.miuiHomePredictiveBackCurvePercent)

        val disabledFix = initial.copy(miuiHomeFixPredictiveBack = false)
        assertTrue(repo.hasHookConfigChanged(initial, disabledFix))
        repo.savePreferences(disabledFix, initial)

        val reloaded1 = repo.loadPreferences()
        assertTrue(reloaded1.miuiHomeMasterEnabled)
        assertFalse(reloaded1.miuiHomeFixPredictiveBack)

        val updatedDistance = reloaded1.copy(miuiHomePredictiveBackDistanceDp = 220)
        assertTrue(repo.hasHookConfigChanged(reloaded1, updatedDistance))
        repo.savePreferences(updatedDistance, reloaded1)
        assertEquals(220, repo.loadPreferences().miuiHomePredictiveBackDistanceDp)

        val updatedCurve = updatedDistance.copy(miuiHomePredictiveBackCurvePercent = 240)
        assertTrue(repo.hasHookConfigChanged(updatedDistance, updatedCurve))
        repo.savePreferences(updatedCurve, updatedDistance)
        assertEquals(240, repo.loadPreferences().miuiHomePredictiveBackCurvePercent)

        // Verify out-of-range values are clamped on save and load
        val outOfRangeLow = updatedCurve.copy(
            miuiHomePredictiveBackDistanceDp = 10,
            miuiHomePredictiveBackCurvePercent = 50
        )
        repo.savePreferences(outOfRangeLow, updatedCurve)
        val clampedLow = repo.loadPreferences()
        assertEquals(MIN_PREDICTIVE_BACK_DISTANCE_DP, clampedLow.miuiHomePredictiveBackDistanceDp)
        assertEquals(MIN_PREDICTIVE_BACK_CURVE_PERCENT, clampedLow.miuiHomePredictiveBackCurvePercent)

        val outOfRangeHigh = clampedLow.copy(
            miuiHomePredictiveBackDistanceDp = 999,
            miuiHomePredictiveBackCurvePercent = 500
        )
        repo.savePreferences(outOfRangeHigh, clampedLow)
        val clampedHigh = repo.loadPreferences()
        assertEquals(MAX_PREDICTIVE_BACK_DISTANCE_DP, clampedHigh.miuiHomePredictiveBackDistanceDp)
        assertEquals(MAX_PREDICTIVE_BACK_CURVE_PERCENT, clampedHigh.miuiHomePredictiveBackCurvePercent)

        val disabledMaster = clampedHigh.copy(miuiHomeMasterEnabled = false)
        assertTrue(repo.hasHookConfigChanged(clampedHigh, disabledMaster))
        repo.savePreferences(disabledMaster, clampedHigh)

        val reloaded2 = repo.loadPreferences()
        assertFalse(reloaded2.miuiHomeMasterEnabled)
        assertFalse(reloaded2.miuiHomeFixPredictiveBack)

        assertFalse(repo.hasHookConfigChanged(ModulePreferences(), ModulePreferences()))
    }
}
