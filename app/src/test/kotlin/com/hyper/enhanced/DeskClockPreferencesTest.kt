package com.hyper.enhanced

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.data.local.SharedPrefsDataSource
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DeskClockPreferencesTest {

    @Test
    fun deskClockManagedAlarmHint_defaultsPersistAndTriggerHookConfigChange() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = SharedPrefsDataSource(context)

        val initial = source.load()
        assertTrue(initial.deskClockMasterEnabled)
        assertTrue(initial.deskClockInjectAlarmControl)
        assertTrue(initial.deskClockShowManagedAlarmHint)

        val disabledHint = initial.copy(deskClockShowManagedAlarmHint = false)
        assertTrue(source.hasHookConfigChanged(initial, disabledHint))
        source.save(disabledHint, initial)

        val reloaded = source.load()
        assertTrue(reloaded.deskClockInjectAlarmControl)
        assertFalse(reloaded.deskClockShowManagedAlarmHint)

        assertFalse(source.hasHookConfigChanged(ModulePreferences(), ModulePreferences()))
    }
}
