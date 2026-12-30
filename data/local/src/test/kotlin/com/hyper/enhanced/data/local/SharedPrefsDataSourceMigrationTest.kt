package com.hyper.enhanced.data.local

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hyper.enhanced.data.api.AppThemeMode
import com.hyper.enhanced.data.api.BilibiliPrefs
import com.hyper.enhanced.data.api.CoolApkPrefs
import com.hyper.enhanced.data.api.DEFAULT_MEDIA_VOLUME_STEPS
import com.hyper.enhanced.data.api.HostCatalogRegistry
import com.hyper.enhanced.data.api.HostConfigJsonCodec
import com.hyper.enhanced.data.api.MAX_PREDICTIVE_BACK_CURVE_PERCENT
import com.hyper.enhanced.data.api.MIN_PREDICTIVE_BACK_DISTANCE_DP
import com.hyper.enhanced.data.api.ModulePreferences
import com.hyper.enhanced.ics.ImportDedupMode
import org.json.JSONObject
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
class SharedPrefsDataSourceMigrationTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(SharedPrefsDataSource.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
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

        val migrated = SharedPrefsDataSource(context).load()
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

        val migrated = SharedPrefsDataSource(context).load()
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

    @Test
    fun saveAndLoadRoundTrip_clampsValuesAndEmitsCompatibleJson() {
        var callbackCount = 0
        val source = SharedPrefsDataSource(context) { enabled, lead ->
            assertFalse(enabled)
            assertEquals(180, lead)
            callbackCount++
        }
        val old = source.load()
        val updated = ModulePreferences(
            globalEnabled = true,
            systemMediaVolumeStepsEnabled = true,
            systemMediaVolumeSteps = 999,
            miuiHomePredictiveBackDistanceDp = 10,
            miuiHomePredictiveBackCurvePercent = 999,
            enableModuleReminder = false,
            leadMinutes = 500,
            dedupMode = ImportDedupMode.APPEND,
            themeMode = AppThemeMode.DARK,
            uiScalePercent = 200,
            developerOptionsUnlocked = true,
            showDebugFloatingButton = true,
            mainLogLevel = 9,
            hostVerboseLogEnabled = true,
            hostVerboseLogExpiresAtMs = -50L,
            coolapk = CoolApkPrefs(coolapkBlockSelfUpdate = true, coolapkHiddenBottomNavMask = 27),
            bilibili = BilibiliPrefs(bilibiliRemoveDynamicSearchAds = false)
        )
        source.save(updated, old)
        assertEquals(1, callbackCount)

        val loaded = source.load()
        assertEquals(DEFAULT_MEDIA_VOLUME_STEPS, loaded.systemMediaVolumeSteps)
        assertEquals(MIN_PREDICTIVE_BACK_DISTANCE_DP, loaded.miuiHomePredictiveBackDistanceDp)
        assertEquals(MAX_PREDICTIVE_BACK_CURVE_PERCENT, loaded.miuiHomePredictiveBackCurvePercent)
        assertEquals(180, loaded.leadMinutes)
        assertEquals(ImportDedupMode.APPEND, loaded.dedupMode)
        assertEquals(AppThemeMode.DARK, loaded.themeMode)
        assertEquals(110, loaded.uiScalePercent)
        assertTrue(loaded.developerOptionsUnlocked)
        assertTrue(loaded.showDebugFloatingButton)
        assertEquals(3, loaded.mainLogLevel)
        assertTrue(loaded.hostVerboseLogEnabled)
        assertEquals(0L, loaded.hostVerboseLogExpiresAtMs)
        assertTrue(loaded.coolapk.coolapkBlockSelfUpdate)
        assertEquals(0, loaded.coolapk.coolapkHiddenBottomNavMask)
        assertFalse(loaded.bilibili.bilibiliRemoveDynamicSearchAds)

        val json = JSONObject(HostConfigJsonCodec.buildHookConfigJson(loaded))
        assertEquals(190, json.length())
        assertEquals(DEFAULT_MEDIA_VOLUME_STEPS, json.getInt("systemMediaVolumeSteps"))
        assertEquals(MIN_PREDICTIVE_BACK_DISTANCE_DP, json.getInt("miuiHomePredictiveBackDistanceDp"))
        assertEquals(MAX_PREDICTIVE_BACK_CURVE_PERCENT, json.getInt("miuiHomePredictiveBackCurvePercent"))
    }
}
