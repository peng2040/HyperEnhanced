package com.hyper.enhanced.root

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RootRouterPolicyTest {

    private class FakeRootShellExecutor : RootShellExecutor {
        val executedCommands = mutableListOf<List<String>>()
        val writtenCe = mutableListOf<Triple<String, String, String>>()
        val writtenDe = mutableListOf<Triple<String, String, String>>()
        val writtenSystem = mutableListOf<Pair<String, String>>()
        var rootGranted: Boolean = true
        var ceWriteResult: RootCommandResult = RootCommandResult(
            isSuccess = true,
            code = 0,
            stdout = emptyList(),
            stderr = emptyList()
        )

        override fun init() = Unit

        override suspend fun isRootGranted(): Boolean = rootGranted

        override suspend fun exec(vararg commands: String): RootCommandResult {
            executedCommands += commands.toList()
            return RootCommandResult(isSuccess = true, code = 0, stdout = listOf("ok"), stderr = emptyList())
        }

        override suspend fun writeFileForPackage(
            targetPackage: String,
            targetPath: String,
            content: String
        ): RootCommandResult {
            writtenCe += Triple(targetPackage, targetPath, content)
            return ceWriteResult
        }

        override suspend fun writeDeviceProtectedFileForPackage(
            targetPackage: String,
            targetPath: String,
            content: String
        ): RootCommandResult {
            writtenDe += Triple(targetPackage, targetPath, content)
            return RootCommandResult(isSuccess = true, code = 0, stdout = emptyList(), stderr = emptyList())
        }

        override suspend fun writeSystemConfig(
            targetPath: String,
            content: String
        ): RootCommandResult {
            writtenSystem += targetPath to content
            return RootCommandResult(isSuccess = true, code = 0, stdout = emptyList(), stderr = emptyList())
        }
    }

    private lateinit var fakeExecutor: FakeRootShellExecutor

    @Before
    fun setUp() {
        fakeExecutor = FakeRootShellExecutor()
        RootRouter.setExecutorForTesting(fakeExecutor)
    }

    @After
    fun tearDown() {
        RootRouter.setExecutorForTesting(null)
    }

    @Test
    fun callerMatrixRejectsCrossDomainPrivilegeEscalation() = runBlocking {
        val rebootByCalendar = RootRouter.dispatch(RootAction.RebootDevice, RootCaller.FEATURE_CALENDAR)
        assertFalse(rebootByCalendar.isSuccess)
        assertTrue(rebootByCalendar.rejectedByPolicy)

        val clockBroadcastByXiaoAi = RootRouter.dispatch(
            RootAction.SendWhitelistedBroadcast(AllowedRootBroadcast.DESKCLOCK_ALARM_CHANGED),
            RootCaller.FEATURE_XIAOAI
        )
        assertFalse(clockBroadcastByXiaoAi.isSuccess)
        assertTrue(clockBroadcastByXiaoAi.rejectedByPolicy)

        val writeConfigByEnv = RootRouter.dispatch(
            RootAction.WriteSystemHookConfig("{}"),
            RootCaller.APP_ENVIRONMENT
        )
        assertFalse(writeConfigByEnv.isSuccess)
        assertTrue(writeConfigByEnv.rejectedByPolicy)

        assertTrue(fakeExecutor.executedCommands.isEmpty())
        assertTrue(fakeExecutor.writtenSystem.isEmpty())
        assertEquals(3, RootRouter.recentAuditLogs().size)
        assertTrue(RootRouter.recentAuditLogs().all { !it.allowed && !it.success && it.rejectReason != null })
    }

    @Test
    fun allowlistsRejectArbitraryPackagesPropsAndAlarms() = runBlocking {
        val unknownHost = RootRouter.dispatch(
            RootAction.WriteHostHookConfig("com.evil.app", "{}"),
            RootCaller.APP_REPOSITORY
        )
        assertTrue(unknownHost.rejectedByPolicy)

        val invalidDeHost = RootRouter.dispatch(
            RootAction.WriteHostHookConfig(
                targetPackage = HyperOsEnvironment.PKG_CALENDAR,
                content = "{}",
                includeDeviceProtected = true
            ),
            RootCaller.APP_REPOSITORY
        )
        assertTrue(invalidDeHost.rejectedByPolicy)

        val stopSystemUi = RootRouter.dispatch(
            RootAction.ForceStopHostPackage(HyperOsEnvironment.PKG_SYSTEMUI),
            RootCaller.APP_REPOSITORY
        )
        assertTrue(stopSystemUi.rejectedByPolicy)

        val grantOtherPkg = RootRouter.dispatch(
            RootAction.GrantSelfPermissions("com.other.pkg"),
            RootCaller.FEATURE_CALENDAR
        )
        assertTrue(grantOtherPkg.rejectedByPolicy)

        val unknownProp = RootRouter.dispatch(
            RootAction.ReadWhitelistedProp("ro.debuggable"),
            RootCaller.APP_ENVIRONMENT
        )
        assertTrue(unknownProp.rejectedByPolicy)

        val unmanagedAlarm = RootRouter.dispatch(
            RootAction.UpsertManagedDeskClockAlarm(
                existingRowId = null,
                externalId = 12345,
                hour = 7,
                minutes = 30,
                alarmTime = 1000L,
                enabled = true,
                message = "test",
                alertUri = "content://settings/system/alarm_alert",
                resetSkipTime = true
            ),
            RootCaller.FEATURE_REMINDER
        )
        assertTrue(unmanagedAlarm.rejectedByPolicy)

        val invalidDeleteId = RootRouter.dispatch(
            RootAction.DeleteManagedDeskClockAlarm(rowId = 0L),
            RootCaller.FEATURE_REMINDER
        )
        assertTrue(invalidDeleteId.rejectedByPolicy)

        assertTrue(fakeExecutor.executedCommands.isEmpty())
        assertTrue(fakeExecutor.writtenCe.isEmpty())
        assertTrue(fakeExecutor.writtenDe.isEmpty())
    }

    @Test
    fun authorizedActionsExecuteExpectedMinimizedOperationsAndAudit() = runBlocking {
        val writeRes = RootRouter.dispatch(
            RootAction.WriteHostHookConfig(
                targetPackage = HyperOsEnvironment.PKG_SETTINGS,
                content = "{\"ok\":true}",
                includeDeviceProtected = true
            ),
            RootCaller.APP_REPOSITORY
        )
        assertTrue(writeRes.isSuccess)
        assertEquals(1, fakeExecutor.writtenCe.size)
        assertEquals(1, fakeExecutor.writtenDe.size)
        assertEquals(
            "/data/data/com.android.settings/files/hyper_enhanced_hook_config.json",
            fakeExecutor.writtenCe.first().second
        )
        assertEquals(
            "/data/user_de/0/com.android.settings/files/hyper_enhanced_hook_config.json",
            fakeExecutor.writtenDe.first().second
        )

        val deleteRes = RootRouter.dispatch(
            RootAction.DeleteManagedDeskClockAlarm(rowId = 42L),
            RootCaller.FEATURE_REMINDER
        )
        assertTrue(deleteRes.isSuccess)
        val deleteCmd = fakeExecutor.executedCommands.last().single()
        assertTrue(deleteCmd.contains("content delete --uri content://com.android.deskclock/alarm/42"))
        assertTrue(deleteCmd.contains("external_id IN (910401,910402)"))

        val audits = RootRouter.recentAuditLogs()
        assertEquals(2, audits.size)
        assertTrue(audits.all { it.allowed && it.success })
    }

    @Test
    fun contactsAllowsCeDeConfigWriteAndForceStop() = runBlocking {
        val writeRes = RootRouter.dispatch(
            RootAction.WriteHostHookConfig(
                targetPackage = HyperOsEnvironment.PKG_CONTACTS,
                content = "{\"contactsBlockBusinessHallAds\":true}",
                includeDeviceProtected = true
            ),
            RootCaller.APP_REPOSITORY
        )
        assertTrue(writeRes.isSuccess)
        assertFalse(writeRes.rejectedByPolicy)
        assertEquals(
            "/data/data/com.android.contacts/files/hyper_enhanced_hook_config.json",
            fakeExecutor.writtenCe.last().second
        )
        assertEquals(
            "/data/user_de/0/com.android.contacts/files/hyper_enhanced_hook_config.json",
            fakeExecutor.writtenDe.last().second
        )

        val stopRes = RootRouter.dispatch(
            RootAction.ForceStopHostPackage(HyperOsEnvironment.PKG_CONTACTS),
            RootCaller.APP_REPOSITORY
        )
        assertTrue(stopRes.isSuccess)
        assertFalse(stopRes.rejectedByPolicy)
        assertTrue(fakeExecutor.executedCommands.last().single().contains("am force-stop"))
        assertTrue(fakeExecutor.executedCommands.last().single().contains("com.android.contacts"))
    }

    @Test
    fun appEnvironmentCanReadRustRuntimeProps() = runBlocking {
        val activeRes = RootRouter.dispatch(
            RootAction.ReadWhitelistedProp("rust.runtime_active"),
            RootCaller.APP_ENVIRONMENT
        )
        assertTrue(activeRes.isSuccess)
        assertFalse(activeRes.rejectedByPolicy)

        val versionRes = RootRouter.dispatch(
            RootAction.ReadWhitelistedProp("rust.runtime_version"),
            RootCaller.APP_ENVIRONMENT
        )
        assertTrue(versionRes.isSuccess)
        assertFalse(versionRes.rejectedByPolicy)
    }

    @Test
    fun writeHostHookConfigStillWritesDeWhenCeFails() = runBlocking {
        fakeExecutor.ceWriteResult = RootCommandResult(
            isSuccess = false,
            code = 1,
            stdout = emptyList(),
            stderr = listOf("ce failed")
        )

        val res = RootRouter.dispatch(
            RootAction.WriteHostHookConfig(
                targetPackage = HyperOsEnvironment.PKG_SETTINGS,
                content = "{\"ok\":true}",
                includeDeviceProtected = true
            ),
            RootCaller.APP_REPOSITORY
        )

        assertEquals(1, fakeExecutor.writtenCe.size)
        assertEquals(1, fakeExecutor.writtenDe.size)
        assertFalse(res.isSuccess)
        assertFalse(res.rejectedByPolicy)
        assertEquals(1, res.code)
        assertTrue(res.stderr.contains("ce failed"))
    }

    @Test
    fun upsertManagedDeskClockAlarmUpdateGuardsManagedExternalIds() = runBlocking {
        val res = RootRouter.dispatch(
            RootAction.UpsertManagedDeskClockAlarm(
                existingRowId = 42L,
                externalId = RootRouter.MANAGED_ALARM_EXTERNAL_ID_MORNING,
                hour = 7,
                minutes = 15,
                alarmTime = 1000L,
                enabled = true,
                message = "早课起床",
                alertUri = "content://settings/system/alarm_alert",
                resetSkipTime = true
            ),
            RootCaller.FEATURE_REMINDER
        )

        assertTrue(res.isSuccess)
        val cmd = fakeExecutor.executedCommands.last().single()
        assertTrue(cmd.contains("content update --uri content://com.android.deskclock/alarm/42"))
        assertTrue(cmd.contains("--where \"external_id IN (910401,910402)\""))
    }

    @Test
    fun escapeContentBindValueAndAuditLogCapacity() = runBlocking {
        val escaped = RootRouter.escapeContentBindValue(" 'a' \"b\"\n\\c:d\r ")
        assertEquals("a b \\\\c\\:d", escaped)

        repeat(105) {
            RootRouter.dispatch(RootAction.CheckRootGranted, RootCaller.APP_INIT)
        }
        assertEquals(100, RootRouter.recentAuditLogs().size)
    }
}
