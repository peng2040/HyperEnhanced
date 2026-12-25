package com.hyper.enhanced

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hyper.enhanced.data.HyperEnhancedRepository
import com.hyper.enhanced.root.HyperOsEnvironment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LegacyPreferencesMigrationTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("hyper_enhanced_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun legacyPasskeyOnAndSuperLyricOffDoesNotReviveSuperLyric() {
        val prefs = context.getSharedPreferences("hyper_enhanced_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean("passkey_master_enabled", true)
            .putBoolean("superlyric_master_enabled", false)
            .putBoolean("superlyric_system_service_enabled", true)
            .commit()

        val repo = HyperEnhancedRepository(context)
        val migrated = repo.loadPreferences()
        assertTrue(migrated.systemMasterEnabled)
        assertTrue(migrated.securityCenterMasterEnabled)
        assertTrue(migrated.scannerMasterEnabled)
        assertTrue(migrated.passkeySystemServer)
        assertTrue(migrated.passkeySettings)
        assertFalse(migrated.superLyricSystemServiceEnabled)
        assertTrue(migrated.superLyricDisabledApps.containsAll(HyperOsEnvironment.SUPERLYRIC_MUSIC_PACKAGES))

        // Idempotent on second load
        val reloaded = repo.loadPreferences()
        assertEquals(migrated.superLyricSystemServiceEnabled, reloaded.superLyricSystemServiceEnabled)
        assertEquals(migrated.superLyricDisabledApps, reloaded.superLyricDisabledApps)
    }

    @Test
    fun legacyPasskeyOffAndSuperLyricOnDoesNotRevivePasskey() {
        val prefs = context.getSharedPreferences("hyper_enhanced_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean("passkey_master_enabled", false)
            .putBoolean("superlyric_master_enabled", true)
            .putBoolean("passkey_system_server", true)
            .putBoolean("passkey_settings", true)
            .commit()

        val repo = HyperEnhancedRepository(context)
        val migrated = repo.loadPreferences()
        assertTrue(migrated.systemMasterEnabled)
        assertFalse(migrated.securityCenterMasterEnabled)
        assertFalse(migrated.scannerMasterEnabled)
        assertFalse(migrated.passkeySystemServer)
        assertFalse(migrated.passkeySettings)
        assertTrue(migrated.superLyricSystemServiceEnabled)
        assertTrue(migrated.superLyricDisabledApps.isEmpty())
    }

    @Test
    fun legacyBothOffDisablesAllAssociatedMastersAndSubs() {
        val prefs = context.getSharedPreferences("hyper_enhanced_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean("passkey_master_enabled", false)
            .putBoolean("superlyric_master_enabled", false)
            .commit()

        val repo = HyperEnhancedRepository(context)
        val migrated = repo.loadPreferences()
        assertFalse(migrated.systemMasterEnabled)
        assertFalse(migrated.securityCenterMasterEnabled)
        assertFalse(migrated.scannerMasterEnabled)
        assertFalse(migrated.passkeySystemServer)
        assertFalse(migrated.passkeySettings)
        assertFalse(migrated.superLyricSystemServiceEnabled)
        assertTrue(migrated.superLyricDisabledApps.containsAll(HyperOsEnvironment.SUPERLYRIC_MUSIC_PACKAGES))
    }

    @Test
    fun legacyBothOnKeepsAllEnabledAndDoesNotRerunMigrationAfterUserChanges() {
        val prefs = context.getSharedPreferences("hyper_enhanced_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean("passkey_master_enabled", true)
            .putBoolean("superlyric_master_enabled", true)
            .commit()

        val repo = HyperEnhancedRepository(context)
        val migrated = repo.loadPreferences()
        assertTrue(migrated.systemMasterEnabled)
        assertTrue(migrated.passkeySystemServer)
        assertTrue(migrated.passkeySettings)
        assertTrue(migrated.superLyricSystemServiceEnabled)
        assertTrue(migrated.superLyricDisabledApps.isEmpty())

        // Simulate user later toggling passkey_master_enabled false in old key space — migration must NOT rerun
        prefs.edit().putBoolean("passkey_master_enabled", false).commit()
        val afterUser = repo.loadPreferences()
        assertTrue(afterUser.systemMasterEnabled)
        assertTrue(afterUser.passkeySystemServer)
    }
}
