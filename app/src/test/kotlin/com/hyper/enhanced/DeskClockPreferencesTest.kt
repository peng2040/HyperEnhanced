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
class DeskClockPreferencesTest {

    @Test
    fun deskClockManagedAlarmHint_defaultsPersistAndTriggerHookConfigChange() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = HyperEnhancedRepository(context)

        val initial = repo.loadPreferences()
        assertTrue(initial.deskClockMasterEnabled)
        assertTrue(initial.deskClockInjectAlarmControl)
        assertTrue(initial.deskClockShowManagedAlarmHint)

        val disabledHint = initial.copy(deskClockShowManagedAlarmHint = false)
        assertTrue(repo.hasHookConfigChanged(initial, disabledHint))
        repo.savePreferences(disabledHint, initial)

        val reloaded = repo.loadPreferences()
        assertTrue(reloaded.deskClockInjectAlarmControl)
        assertFalse(reloaded.deskClockShowManagedAlarmHint)

        assertFalse(repo.hasHookConfigChanged(ModulePreferences(), ModulePreferences()))
    }
}
