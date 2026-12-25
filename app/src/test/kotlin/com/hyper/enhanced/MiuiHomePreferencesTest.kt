package com.hyper.enhanced

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hyper.enhanced.data.HyperEnhancedRepository
import com.hyper.enhanced.data.ModulePreferences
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

        val disabledFix = initial.copy(miuiHomeFixPredictiveBack = false)
        assertTrue(repo.hasHookConfigChanged(initial, disabledFix))
        repo.savePreferences(disabledFix, initial)

        val reloaded1 = repo.loadPreferences()
        assertTrue(reloaded1.miuiHomeMasterEnabled)
        assertFalse(reloaded1.miuiHomeFixPredictiveBack)

        val disabledMaster = reloaded1.copy(miuiHomeMasterEnabled = false)
        assertTrue(repo.hasHookConfigChanged(reloaded1, disabledMaster))
        repo.savePreferences(disabledMaster, reloaded1)

        val reloaded2 = repo.loadPreferences()
        assertFalse(reloaded2.miuiHomeMasterEnabled)
        assertFalse(reloaded2.miuiHomeFixPredictiveBack)

        assertFalse(repo.hasHookConfigChanged(ModulePreferences(), ModulePreferences()))
    }
}
