package com.hyper.enhanced

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.local.SharedPrefsDataSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LegacyPreferencesMigrationTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(SharedPrefsDataSource.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun legacyPasskeyOnAndSuperLyricOffDoesNotReviveSuperLyric() {
        val prefs = context.getSharedPreferences(SharedPrefsDataSource.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean("passkey_master_enabled", true)
            .putBoolean("superlyric_master_enabled", false)
            .putBoolean("superlyric_system_service_enabled", true)
            .commit()

        val source = SharedPrefsDataSource(context)
        val migrated = source.load()
        assertTrue(migrated.systemMasterEnabled)
        assertTrue(migrated.securityCenterMasterEnabled)
        assertTrue(migrated.scannerMasterEnabled)
        assertTrue(migrated.passkeySystemServer)
        assertTrue(migrated.passkeySettings)
        assertFalse(migrated.superLyricSystemServiceEnabled)
        assertTrue(migrated.superLyricDisabledApps.containsAll(HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGES))

        val reloaded = source.load()
        assertEquals(migrated.superLyricSystemServiceEnabled, reloaded.superLyricSystemServiceEnabled)
        assertEquals(migrated.superLyricDisabledApps, reloaded.superLyricDisabledApps)
    }

    @Test
    fun legacyPasskeyOffAndSuperLyricOnDoesNotRevivePasskey() {
        val prefs = context.getSharedPreferences(SharedPrefsDataSource.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean("passkey_master_enabled", false)
            .putBoolean("superlyric_master_enabled", true)
            .putBoolean("passkey_system_server", true)
            .putBoolean("passkey_settings", true)
            .commit()

        val source = SharedPrefsDataSource(context)
        val migrated = source.load()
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
        val prefs = context.getSharedPreferences(SharedPrefsDataSource.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean("passkey_master_enabled", false)
            .putBoolean("superlyric_master_enabled", false)
            .commit()

        val source = SharedPrefsDataSource(context)
        val migrated = source.load()
        assertFalse(migrated.systemMasterEnabled)
        assertFalse(migrated.securityCenterMasterEnabled)
        assertFalse(migrated.scannerMasterEnabled)
        assertFalse(migrated.passkeySystemServer)
        assertFalse(migrated.passkeySettings)
        assertFalse(migrated.superLyricSystemServiceEnabled)
        assertTrue(migrated.superLyricDisabledApps.containsAll(HostCatalogRegistry.SUPERLYRIC_MUSIC_PACKAGES))
    }

    @Test
    fun legacyBothOnKeepsAllEnabledAndDoesNotRerunMigrationAfterUserChanges() {
        val prefs = context.getSharedPreferences(SharedPrefsDataSource.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean("passkey_master_enabled", true)
            .putBoolean("superlyric_master_enabled", true)
            .commit()

        val source = SharedPrefsDataSource(context)
        val migrated = source.load()
        assertTrue(migrated.systemMasterEnabled)
        assertTrue(migrated.passkeySystemServer)
        assertTrue(migrated.passkeySettings)
        assertTrue(migrated.superLyricSystemServiceEnabled)
        assertTrue(migrated.superLyricDisabledApps.isEmpty())

        prefs.edit().putBoolean("passkey_master_enabled", false).commit()
        val afterUser = source.load()
        assertTrue(afterUser.systemMasterEnabled)
        assertTrue(afterUser.passkeySystemServer)
    }
}
