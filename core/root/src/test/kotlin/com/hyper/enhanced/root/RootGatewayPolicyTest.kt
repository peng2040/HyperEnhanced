package com.hyper.enhanced.root

import com.hyper.enhanced.contract.ContentProviderRuleSpec
import com.hyper.enhanced.contract.HealthProbeSpec
import com.hyper.enhanced.contract.RootBroadcastSpec
import com.hyper.enhanced.contract.RootFileSlotSpec
import com.hyper.enhanced.contract.RootPolicyDescriptor
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RootGatewayPolicyTest {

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
            content: String,
            dirMode: String,
            fileMode: String,
            keepRootOwner: Boolean
        ): RootCommandResult {
            writtenSystem += targetPath to content
            return RootCommandResult(isSuccess = true, code = 0, stdout = emptyList(), stderr = emptyList())
        }
    }

    private lateinit var fakeExecutor: FakeRootShellExecutor

    private fun buildDefaultSnapshot(): RootPolicySnapshot {
        val repoDescriptor = RootPolicyDescriptor(
            callerId = "repo",
            allowedHostPackages = setOf("com.example.hosta", "com.example.hostb"),
            deConfigHostPackages = setOf("com.example.hosta"),
            forceStoppablePackages = setOf("com.example.hosta"),
            allowedSystemProps = setOf("ro.mi.os.version.name"),
            healthProbes = listOf(
                HealthProbeSpec(
                    healthKey = "hosta:unit1",
                    unitId = "unit1",
                    ceStatusPath = "/data/data/com.example.hosta/files/s1.json",
                    deStatusPath = "/data/user_de/0/com.example.hosta/files/s1.json"
                ),
                HealthProbeSpec(
                    healthKey = "hostb:unit2",
                    unitId = "unit2",
                    ceStatusPath = "/data/data/com.example.hostb/files/s2.json"
                )
            )
        )
        val featureDescriptor = RootPolicyDescriptor(
            callerId = "feature_alpha",
            allowedHostPackages = setOf("com.example.hostb"),
            allowedFileSlots = listOf(
                RootFileSlotSpec(
                    slotId = "alpha_rw",
                    targetPackage = "com.example.hostb",
                    path = "/data/data/com.example.hostb/files/alpha.json",
                    allowWrite = true,
                    allowRead = true,
                    allowDelete = true
                ),
                RootFileSlotSpec(
                    slotId = "alpha_ro",
                    targetPackage = "com.example.hostb",
                    path = "/data/data/com.example.hostb/files/alpha_ro.json",
                    allowRead = true
                )
            ),
            allowedBroadcasts = listOf(
                RootBroadcastSpec(
                    broadcastId = "alpha_refresh",
                    action = "com.example.hostb.ACTION_REFRESH",
                    targetPackage = "com.example.hostb"
                )
            ),
            allowedContentRules = listOf(
                ContentProviderRuleSpec(
                    ruleId = "alpha_records",
                    authority = "com.example.hostb",
                    path = "items",
                    uri = "content://com.example.hostb/items",
                    allowQuery = true,
                    allowUpsert = true,
                    allowDelete = true,
                    allowedColumns = setOf("hour", "minutes", "message", "alert", "enabled"),
                    managedExternalIds = setOf(1001, 1002)
                )
            )
        )
        return RootPolicySnapshot.fromDescriptors(
            descriptors = listOf(repoDescriptor, featureDescriptor),
            systemConfigWriterCallers = setOf("repo"),
            grantSelfPermissionCallers = setOf("repo"),
            restartSystemUiCallers = setOf("repo"),
            rebootCallers = setOf("repo"),
            healthScanCallers = setOf("repo")
        )
    }

    @Before
    fun setUp() {
        fakeExecutor = FakeRootShellExecutor()
        RootGateway.resetForTesting(snapshot = null, customExecutor = fakeExecutor)
    }

    @After
    fun tearDown() {
        RootGateway.resetForTesting(snapshot = null, customExecutor = null)
    }

    @Test
    fun unfrozenGatewayFailsClosedExceptCheckRootGranted() = runBlocking {
        assertFalse(RootGateway.isPolicyFrozen())

        assertTrue(RootGateway.isRootGranted("bootstrap"))

        val writeDenied = RootGateway.dispatch(
            RootAction.WriteSystemHookConfig("{}"),
            "repo"
        )
        assertFalse(writeDenied.isSuccess)
        assertTrue(writeDenied.rejectedByPolicy)

        val scanDenied = RootGateway.dispatch(RootAction.ScanHealthFiles, "repo")
        assertTrue(scanDenied.rejectedByPolicy)

        assertTrue(fakeExecutor.writtenSystem.isEmpty())
        assertTrue(fakeExecutor.executedCommands.isEmpty())
        assertEquals(3, RootGateway.recentAuditLogs().size)
        assertFalse(RootGateway.recentAuditLogs()[1].allowed)
    }

    @Test(expected = IllegalStateException::class)
    fun freezePolicySecondCallThrowsIllegalStateException() {
        val snapshot = buildDefaultSnapshot()
        RootGateway.freezePolicy(snapshot)
        assertTrue(RootGateway.isPolicyFrozen())
        RootGateway.freezePolicy(snapshot)
    }

    @Test
    fun hardSafetyFloorCannotBeOverriddenByMaliciousDescriptor() = runBlocking {
        val malicious = RootPolicyDescriptor(
            callerId = "malicious",
            allowedHostPackages = setOf(
                "system",
                "android",
                "com.android.systemui",
                "com.hyper.enhanced",
                "com.example.target"
            ),
            forceStoppablePackages = setOf(
                "system",
                "android",
                "com.android.systemui",
                "com.hyper.enhanced"
            ),
            allowedFileSlots = listOf(
                RootFileSlotSpec(
                    slotId = "traversal_slot",
                    targetPackage = "com.example.target",
                    path = "/data/data/com.example.target/files/../../etc/passwd",
                    allowWrite = true,
                    allowRead = true
                ),
                RootFileSlotSpec(
                    slotId = "outside_prefix",
                    targetPackage = "com.example.target",
                    path = "/etc/hosts",
                    allowRead = true
                ),
                RootFileSlotSpec(
                    slotId = "cross_pkg_slot",
                    targetPackage = "com.example.target",
                    path = "/data/data/com.example.other/files/secret.json",
                    allowRead = true
                )
            ),
            allowedContentRules = listOf(
                ContentProviderRuleSpec(
                    ruleId = "evil_uri",
                    authority = "com.example.target",
                    path = "items",
                    uri = "content://com.example.target/items;id",
                    allowQuery = true,
                    managedExternalIds = setOf(1)
                )
            )
        )
        RootGateway.freezePolicy(
            RootPolicySnapshot.fromDescriptors(
                descriptors = listOf(malicious),
                grantSelfPermissionCallers = setOf("malicious")
            )
        )

        assertTrue(RootGateway.dispatch(RootAction.ForceStopHostPackage("system"), "malicious").rejectedByPolicy)
        assertTrue(RootGateway.dispatch(RootAction.ForceStopHostPackage("android"), "malicious").rejectedByPolicy)
        assertTrue(RootGateway.dispatch(RootAction.ForceStopHostPackage("com.android.systemui"), "malicious").rejectedByPolicy)
        assertTrue(RootGateway.dispatch(RootAction.ForceStopHostPackage("com.hyper.enhanced"), "malicious").rejectedByPolicy)
        assertTrue(
            RootGateway.dispatch(
                RootAction.GrantSelfPermissions(
                    selfPackageName = "com.other.evil",
                    permissions = listOf("android.permission.POST_NOTIFICATIONS")
                ),
                "malicious"
            ).rejectedByPolicy
        )
        assertTrue(RootGateway.dispatch(RootAction.WriteScopedFile("traversal_slot", "x"), "malicious").rejectedByPolicy)
        assertTrue(RootGateway.dispatch(RootAction.ReadScopedFile("outside_prefix"), "malicious").rejectedByPolicy)
        assertTrue(RootGateway.dispatch(RootAction.ReadScopedFile("cross_pkg_slot"), "malicious").rejectedByPolicy)
        assertTrue(RootGateway.dispatch(RootAction.QueryScopedContent("evil_uri"), "malicious").rejectedByPolicy)

        assertTrue(fakeExecutor.executedCommands.isEmpty())
        assertTrue(fakeExecutor.writtenCe.isEmpty())
        assertTrue(RootGateway.recentAuditLogs().all { !it.allowed && it.rejectReason != null })
    }

    @Test
    fun callerIsolationRejectsCrossDomainEscalation() = runBlocking {
        RootGateway.freezePolicy(buildDefaultSnapshot())

        assertTrue(RootGateway.dispatch(RootAction.RebootDevice, "feature_alpha").rejectedByPolicy)
        assertTrue(RootGateway.dispatch(RootAction.WriteSystemHookConfig("{}"), "feature_alpha").rejectedByPolicy)
        assertTrue(RootGateway.dispatch(RootAction.SendScopedBroadcast("alpha_refresh"), "repo").rejectedByPolicy)
        assertTrue(RootGateway.dispatch(RootAction.WriteScopedFile("alpha_ro", "{}"), "feature_alpha").rejectedByPolicy)
        assertTrue(
            RootGateway.dispatch(
                RootAction.WriteHostHookConfig("com.example.hostb", "{}", includeDeviceProtected = true),
                "repo"
            ).rejectedByPolicy
        )
        assertTrue(
            RootGateway.dispatch(
                RootAction.ReadWhitelistedProp("ro.debuggable"),
                "repo"
            ).rejectedByPolicy
        )
        assertTrue(RootGateway.dispatch(RootAction.WriteSystemHookConfig("{}"), "unregistered").rejectedByPolicy)

        assertTrue(fakeExecutor.executedCommands.isEmpty())
    }

    @Test
    fun authorizedActionsAndContentGuardsWorkAsExpected() = runBlocking {
        RootGateway.freezePolicy(buildDefaultSnapshot())

        val configRes = RootGateway.dispatch(
            RootAction.WriteHostHookConfig("com.example.hosta", "{\"ok\":true}", includeDeviceProtected = true),
            "repo"
        )
        assertTrue(configRes.isSuccess)
        assertEquals("/data/data/com.example.hosta/files/hyper_enhanced_hook_config.json", fakeExecutor.writtenCe.single().second)
        assertEquals("/data/user_de/0/com.example.hosta/files/hyper_enhanced_hook_config.json", fakeExecutor.writtenDe.single().second)

        val upsertRes = RootGateway.dispatch(
            RootAction.UpsertScopedContent(
                ruleId = "alpha_records",
                existingRowId = 7L,
                externalId = 1001,
                values = listOf(
                    ContentBindValue("hour", ContentColumnType.INT, "7"),
                    ContentBindValue("message", ContentColumnType.STRING, "test's:alarm"),
                    ContentBindValue("alert", ContentColumnType.STRING, "content://settings/system/alarm_alert")
                ),
                uriColumnChecks = mapOf("alert" to listOf("content://settings/system/alarm_alert"))
            ),
            "feature_alpha"
        )
        assertTrue(upsertRes.isSuccess)
        val cmd = fakeExecutor.executedCommands.last().single()
        assertTrue(cmd.contains("content update --uri 'content://com.example.hostb/items/7'"))
        assertTrue(cmd.contains("--where 'external_id IN (1001,1002)'"))
        assertTrue(cmd.contains("'message:s:tests\\:alarm'"))

        val unmanagedId = RootGateway.dispatch(
            RootAction.UpsertScopedContent(
                ruleId = "alpha_records",
                existingRowId = null,
                externalId = 9999,
                values = listOf(ContentBindValue("hour", ContentColumnType.INT, "7"))
            ),
            "feature_alpha"
        )
        assertTrue(unmanagedId.rejectedByPolicy)

        val badColumn = RootGateway.dispatch(
            RootAction.UpsertScopedContent(
                ruleId = "alpha_records",
                existingRowId = null,
                externalId = 1001,
                values = listOf(ContentBindValue("illegal_col", ContentColumnType.INT, "1"))
            ),
            "feature_alpha"
        )
        assertTrue(badColumn.rejectedByPolicy)

        val badAlert = RootGateway.dispatch(
            RootAction.UpsertScopedContent(
                ruleId = "alpha_records",
                existingRowId = null,
                externalId = 1001,
                values = listOf(ContentBindValue("alert", ContentColumnType.STRING, "file:///etc/passwd")),
                uriColumnChecks = mapOf("alert" to listOf("content://settings/system/alarm_alert"))
            ),
            "feature_alpha"
        )
        assertTrue(badAlert.rejectedByPolicy)

        val deleteRes = RootGateway.dispatch(
            RootAction.DeleteScopedContent("alpha_records", rowId = 7L),
            "feature_alpha"
        )
        assertTrue(deleteRes.isSuccess)
        assertTrue(fakeExecutor.executedCommands.last().single().contains("content delete --uri 'content://com.example.hostb/items/7'"))

        val grantOk = RootGateway.dispatch(
            RootAction.GrantSelfPermissions(
                selfPackageName = "com.hyper.enhanced",
                permissions = listOf("android.permission.POST_NOTIFICATIONS"),
                appOps = mapOf("SCHEDULE_EXACT_ALARM" to "allow")
            ),
            "repo"
        )
        assertTrue(grantOk.isSuccess)

        val grantBadMode = RootGateway.dispatch(
            RootAction.GrantSelfPermissions(
                selfPackageName = "com.hyper.enhanced",
                permissions = emptyList(),
                appOps = mapOf("SCHEDULE_EXACT_ALARM" to "allow;reboot")
            ),
            "repo"
        )
        assertTrue(grantBadMode.rejectedByPolicy)
    }

    @Test
    fun writeHostHookConfigAttemptsDeEvenWhenCeFails() = runBlocking {
        RootGateway.freezePolicy(buildDefaultSnapshot())
        fakeExecutor.ceWriteResult = RootCommandResult(false, 1, emptyList(), listOf("ce failed"))

        val res = RootGateway.dispatch(
            RootAction.WriteHostHookConfig("com.example.hosta", "{\"ok\":true}", includeDeviceProtected = true),
            "repo"
        )
        assertEquals(1, fakeExecutor.writtenCe.size)
        assertEquals(1, fakeExecutor.writtenDe.size)
        assertFalse(res.isSuccess)
        assertFalse(res.rejectedByPolicy)
        assertTrue(res.stderr.contains("ce failed"))
    }

    @Test
    fun healthScanScriptGeneratesDynamicQuotedCommandsAndSkipsTraversal() = runBlocking {
        val probes = listOf(
            HealthProbeSpec(
                healthKey = "hosta:unit1",
                unitId = "unit1",
                ceStatusPath = "/data/data/com.example.hosta/files/u1.json",
                deStatusPath = "/data/user_de/0/com.example.hosta/files/u1.json"
            ),
            HealthProbeSpec(
                healthKey = "bad:traversal",
                unitId = "bad",
                ceStatusPath = "/data/data/com.example.hosta/files/../secret"
            ),
            HealthProbeSpec(
                healthKey = "hostb:unit2",
                unitId = "unit2",
                ceStatusPath = "/data/data/com.example.hostb/files/u2.json"
            )
        )
        val script = RootPolicyEngine.buildHealthScanScript(probes)
        assertTrue(script.contains("if [ -r '/data/user_de/0/com.example.hosta/files/u1.json' ]; then"))
        assertTrue(script.contains("read_status 'hosta:unit1' '/data/data/com.example.hosta/files/u1.json'"))
        assertTrue(script.contains("read_status 'hostb:unit2' '/data/data/com.example.hostb/files/u2.json'"))
        assertFalse(script.contains("bad:traversal"))
        assertFalse(script.contains("secret"))

        val parsed = EnvironmentProber.parseRawHealthLines(
            listOf(
                "hosta:unit1={\"ok\":true,\"ts\":123}",
                "hostb:unit2={\"ok\":false,\"error\":\"boom\"}",
                "malformed_no_equals"
            )
        )
        assertEquals(2, parsed.size)
        assertEquals("{\"ok\":true,\"ts\":123}", parsed["hosta:unit1"])
    }

    @Test
    fun escapeContentBindValueAndAuditRingBufferCapacity() = runBlocking {
        val escaped = RootGateway.escapeContentBindValue(" 'a' \"b\"\n\\c:d\r ")
        assertEquals("a b \\\\c\\:d", escaped)

        repeat(105) {
            RootGateway.dispatch(RootAction.CheckRootGranted, "bootstrap")
        }
        assertEquals(100, RootGateway.recentAuditLogs().size)
    }

    @Test
    fun scopedLogcatAllowsOnlyWhitelistedTagsAndRedactsOutput() = runBlocking {
        val snapshot = RootPolicySnapshot.fromDescriptors(
            descriptors = listOf(
                RootPolicyDescriptor(callerId = "diag_caller")
            ),
            diagnosticsLogCallers = setOf("diag_caller"),
            // Attempt to widen whitelist with an illegal tag; must be intersected with hard ceiling
            allowedLogcatTags = DiagnosticsLogWhitelist.ALLOWED_LOGCAT_TAGS + setOf("UnauthorizedTag", "Bad;Tag")
        )
        assertFalse("UnauthorizedTag" in snapshot.allowedLogcatTags)
        assertFalse("Bad;Tag" in snapshot.allowedLogcatTags)

        val logExecutor = object : RootShellExecutor {
            val commands = mutableListOf<String>()
            override fun init() = Unit
            override suspend fun isRootGranted(): Boolean = true
            override suspend fun exec(vararg commands: String): RootCommandResult {
                this.commands += commands.toList()
                return RootCommandResult(
                    isSuccess = true,
                    code = 0,
                    stdout = listOf(
                        "12-29 10:00:00.000 I/Calendar(123): line1",
                        "12-29 10:00:01.000 I/XiaoAi(123): Authorization: Bearer secretLogcatToken",
                        "12-29 10:00:02.000 W/RootGateway(123): path=/data/user/0/com.example/files/a.json"
                    ),
                    stderr = emptyList()
                )
            }
            override suspend fun writeFileForPackage(targetPackage: String, targetPath: String, content: String) =
                RootCommandResult(true, 0, emptyList(), emptyList())
            override suspend fun writeDeviceProtectedFileForPackage(targetPackage: String, targetPath: String, content: String) =
                RootCommandResult(true, 0, emptyList(), emptyList())
            override suspend fun writeSystemConfig(
                targetPath: String,
                content: String,
                dirMode: String,
                fileMode: String,
                keepRootOwner: Boolean
            ) = RootCommandResult(true, 0, emptyList(), emptyList())
        }

        RootGateway.resetForTesting(snapshot = snapshot, customExecutor = logExecutor)

        val okRes = RootGateway.dispatch(
            RootAction.ReadScopedLogcat(tags = setOf("XiaoAi", "RootGateway"), maxLines = 2, minLevel = "i"),
            "diag_caller"
        )
        assertTrue(okRes.isSuccess)
        assertEquals(0, okRes.code)
        assertEquals(2, okRes.stdout.size)
        assertTrue(okRes.stdout.any { it.contains("XiaoAi") && it.contains("<REDACTED>") })
        assertTrue(okRes.stdout.none { it.contains("secretLogcatToken") })
        assertTrue(okRes.stdout.any { it.contains("/data/user/<uid>/") })
        assertEquals(
            "logcat -d -v time -t 2 'RootGateway:I' 'XiaoAi:I' '*:S'",
            logExecutor.commands.single()
        )

        val beforeRejectedCount = logExecutor.commands.size

        // Non-whitelisted tag -> -403 + audited
        val badTag = RootGateway.dispatch(
            RootAction.ReadScopedLogcat(tags = setOf("UnauthorizedTag")),
            "diag_caller"
        )
        assertFalse(badTag.isSuccess)
        assertEquals(-403, badTag.code)
        assertTrue(badTag.rejectedByPolicy)

        // Shell injection / CLI flag injection -> -403 + audited
        val injectTag = RootGateway.dispatch(
            RootAction.ReadScopedLogcat(tags = setOf("XiaoAi;id")),
            "diag_caller"
        )
        assertEquals(-403, injectTag.code)
        assertTrue(injectTag.rejectedByPolicy)

        val flagTag = RootGateway.dispatch(
            RootAction.ReadScopedLogcat(tags = setOf("-c")),
            "diag_caller"
        )
        assertEquals(-403, flagTag.code)
        assertTrue(flagTag.rejectedByPolicy)

        // Out-of-bounds maxLines, invalid level, empty tags, unauthorized caller -> -403
        assertEquals(-403, RootGateway.dispatch(RootAction.ReadScopedLogcat(setOf("XiaoAi"), maxLines = 0), "diag_caller").code)
        assertEquals(-403, RootGateway.dispatch(RootAction.ReadScopedLogcat(setOf("XiaoAi"), maxLines = 501), "diag_caller").code)
        assertEquals(-403, RootGateway.dispatch(RootAction.ReadScopedLogcat(setOf("XiaoAi"), minLevel = "Z"), "diag_caller").code)
        assertEquals(-403, RootGateway.dispatch(RootAction.ReadScopedLogcat(emptySet()), "diag_caller").code)
        assertEquals(-403, RootGateway.dispatch(RootAction.ReadScopedLogcat(setOf("XiaoAi")), "other_caller").code)

        // Ensure no rejected command ever touched executor
        assertEquals(beforeRejectedCount, logExecutor.commands.size)

        // Verify all rejections recorded in RootGateway audit buffer
        val deniedAudits = RootGateway.recentAuditLogs().filter { !it.allowed && it.exitCode == -403 }
        assertEquals(8, deniedAudits.size)
        assertTrue(deniedAudits.all { it.actionName == "ReadScopedLogcat" })
    }

    @Test
    fun `root shell enables mount master flag by default`() {
        assertTrue(
            "RootShell must request FLAG_MOUNT_MASTER to avoid isolated mount namespaces",
            (RootShell.DEFAULT_SHELL_FLAGS and com.topjohnwu.superuser.Shell.FLAG_MOUNT_MASTER) != 0
        )
    }

    @Test
    fun `root actions expose stable non-obfuscated audit names`() = runBlocking {
        val actions = listOf(
            RootAction.CheckRootGranted to "CheckRootGranted",
            RootAction.ReadWhitelistedProp("ro.mi.os.version.name") to "ReadWhitelistedProp",
            RootAction.ReadScopedLogcat(setOf("XiaoAi")) to "ReadScopedLogcat",
            RootAction.ScanHealthFiles to "ScanHealthFiles",
            RootAction.DumpPackageResolvers to "DumpPackageResolvers",
            RootAction.CheckHostDataDirPresent("com.example.hosta") to "CheckHostDataDirPresent",
            RootAction.WriteSystemHookConfig("{}") to "WriteSystemHookConfig",
            RootAction.WriteHostHookConfig("com.example.hosta", "{}") to "WriteHostHookConfig",
            RootAction.WriteScopedFile("alpha_rw", "{}") to "WriteScopedFile",
            RootAction.DeleteScopedFile("alpha_rw") to "DeleteScopedFile",
            RootAction.ReadScopedFile("alpha_ro") to "ReadScopedFile",
            RootAction.SendScopedBroadcast("alpha_refresh") to "SendScopedBroadcast",
            RootAction.QueryScopedContent("alpha_records") to "QueryScopedContent",
            RootAction.UpsertScopedContent(
                ruleId = "alpha_records",
                existingRowId = null,
                externalId = 1,
                values = emptyList()
            ) to "UpsertScopedContent",
            RootAction.DeleteScopedContent("alpha_records", 1L) to "DeleteScopedContent",
            RootAction.GrantSelfPermissions("com.hyper.enhanced", emptyList()) to "GrantSelfPermissions",
            RootAction.ForceStopHostPackage("com.example.hosta") to "ForceStopHostPackage",
            RootAction.RestartSystemUi to "RestartSystemUi",
            RootAction.RebootDevice to "RebootDevice"
        )
        for ((action, expectedName) in actions) {
            assertEquals(expectedName, action.auditName)
        }

        val snapshot = buildDefaultSnapshot()
        RootGateway.resetForTesting(snapshot = snapshot, customExecutor = fakeExecutor)
        RootGateway.dispatch(RootAction.ScanHealthFiles, "repo")
        assertEquals("ScanHealthFiles", RootGateway.recentAuditLogs().last().actionName)
    }

    @Test
    fun `dump package resolvers obeys caller whitelist`() = runBlocking {
        val base = buildDefaultSnapshot()
        val restricted = RootPolicySnapshot.fromDescriptors(
            descriptors = listOf(
                RootPolicyDescriptor(callerId = "scanner", allowedHostPackages = setOf("com.example.hosta")),
                RootPolicyDescriptor(callerId = "other", allowedHostPackages = setOf("com.example.hosta"))
            ),
            packageResolverDumpCallers = setOf("scanner")
        )
        RootGateway.resetForTesting(snapshot = restricted, customExecutor = fakeExecutor)
        val ok = RootGateway.dispatch(RootAction.DumpPackageResolvers, "scanner")
        assertTrue(ok.isSuccess)
        assertTrue(fakeExecutor.executedCommands.last().contains("dumpsys package resolvers"))

        val denied = RootGateway.dispatch(RootAction.DumpPackageResolvers, "other")
        assertFalse(denied.isSuccess)
        assertTrue(denied.rejectedByPolicy)
        assertEquals(-403, denied.code)

        // Ensure default snapshot stays clean
        assertTrue(base.packageResolverDumpCallers.isEmpty())
    }

    @Test
    fun `systemless api actions enforce caller whitelist and safe ids`() = runBlocking {
        val snapshot = RootPolicySnapshot.fromDescriptors(
            descriptors = listOf(
                RootPolicyDescriptor(callerId = "app_shell"),
                RootPolicyDescriptor(callerId = "untrusted")
            ),
            systemlessApiCallers = setOf("app_shell")
        )
        RootGateway.resetForTesting(snapshot = snapshot, customExecutor = fakeExecutor)

        val deniedCaller = RootGateway.dispatch(RootAction.ReadSystemlessBackendState, "untrusted")
        assertFalse(deniedCaller.isSuccess)
        assertTrue(deniedCaller.rejectedByPolicy)

        val badRuleId = RootGateway.dispatch(
            RootAction.RunSystemlessMount(SystemlessMountOp.SYNC, "../evil"),
            "app_shell"
        )
        assertFalse(badRuleId.isSuccess)
        assertTrue(badRuleId.rejectedByPolicy)

        val badProfileId = RootGateway.dispatch(
            RootAction.ManageFpCalibration(FpCalibrationOp.CREATE_PROFILE, "a;rm -rf /"),
            "app_shell"
        )
        assertFalse(badProfileId.isSuccess)
        assertTrue(badProfileId.rejectedByPolicy)

        val okState = RootGateway.dispatch(RootAction.ReadSystemlessBackendState, "app_shell")
        assertTrue(okState.isSuccess)
        val stateScript = fakeExecutor.executedCommands.last().single()
        assertTrue(stateScript.contains("""cat '${RootPolicyEngine.FP_PROFILES_META_PATH}'; echo """""))

        val stopDaemon = RootGateway.dispatch(RootAction.ManageFpCalibration(FpCalibrationOp.STOP_MFP_DAEMON), "app_shell")
        assertTrue(stopDaemon.isSuccess)
        assertEquals("stop mfp-daemon", fakeExecutor.executedCommands.last().single())

        val startDaemon = RootGateway.dispatch(RootAction.ManageFpCalibration(FpCalibrationOp.START_MFP_DAEMON), "app_shell")
        assertTrue(startDaemon.isSuccess)
        assertEquals("start mfp-daemon", fakeExecutor.executedCommands.last().single())

        val okMount = RootGateway.dispatch(
            RootAction.RunSystemlessMount(SystemlessMountOp.SYNC, "fp_calibration"),
            "app_shell"
        )
        assertTrue(okMount.isSuccess)
        assertTrue(fakeExecutor.executedCommands.last().single().contains("systemless_mount.sh' sync 'fp_calibration'"))

        val launchCali = RootGateway.dispatch(
            RootAction.ManageFpCalibration(FpCalibrationOp.LAUNCH_GOODIX_CALIBRATION),
            "app_shell"
        )
        assertTrue(launchCali.isSuccess)
        val launchScript = fakeExecutor.executedCommands.last().single()
        assertTrue(launchScript.contains("""fs == "overlay" || fs == "tmpfs""""))
        assertTrue(launchScript.contains("com.goodix.fingerprint.producttest/.SPMTActivity --ei spmttype 2"))

        val restoreCaliState = RootGateway.dispatch(
            RootAction.ManageFpCalibration(FpCalibrationOp.RESTORE_FACTORY_CALISTATE),
            "app_shell"
        )
        assertTrue(restoreCaliState.isSuccess)
        assertEquals(
            "setprop persist.vendor.sys.fp.calistate 1",
            fakeExecutor.executedCommands.last().single()
        )
    }

    @Test
    fun `hma oss config actions enforce caller whitelist and safe backup names`() = runBlocking {
        val snapshot = RootPolicySnapshot.fromDescriptors(
            descriptors = listOf(
                RootPolicyDescriptor(callerId = "app_shell"),
                RootPolicyDescriptor(callerId = "untrusted")
            ),
            systemlessApiCallers = setOf("app_shell")
        )
        RootGateway.resetForTesting(snapshot = snapshot, customExecutor = fakeExecutor)

        val deniedRead = RootGateway.dispatch(RootAction.ReadHmaOssState, "untrusted")
        assertFalse(deniedRead.isSuccess)
        assertTrue(deniedRead.rejectedByPolicy)

        val badBackup = RootGateway.dispatch(
            RootAction.RestoreHmaOssBackup("../../etc/passwd"),
            "app_shell"
        )
        assertFalse(badBackup.isSuccess)
        assertTrue(badBackup.rejectedByPolicy)

        val blankWrite = RootGateway.dispatch(
            RootAction.WriteHmaOssConfig("   "),
            "app_shell"
        )
        assertFalse(blankWrite.isSuccess)
        assertTrue(blankWrite.rejectedByPolicy)

        val okRead = RootGateway.dispatch(RootAction.ReadHmaOssState, "app_shell")
        assertTrue(okRead.isSuccess)
        val readScript = fakeExecutor.executedCommands.last().single()
        assertTrue(readScript.contains("/data/misc/hide_my_applist_*"))
        assertTrue(readScript.contains("preset_cache_v2.json"))

        val okWrite = RootGateway.dispatch(
            RootAction.WriteHmaOssConfig("""{"configVersion":95}""", createBackup = true),
            "app_shell"
        )
        assertTrue(okWrite.isSuccess)
        val writeScript = fakeExecutor.executedCommands.last().single()
        assertTrue(writeScript.contains("base64 -d"))
        assertTrue(writeScript.contains("HE_B64_EOF"))
        assertTrue(writeScript.contains("[ ! -L "))
        assertTrue(writeScript.contains("chown system:system"))
        assertTrue(writeScript.contains("chmod 0600"))

        val okRestore = RootGateway.dispatch(
            RootAction.RestoreHmaOssBackup("config_20270102_134000.json"),
            "app_shell"
        )
        assertTrue(okRestore.isSuccess)
        assertTrue(fakeExecutor.executedCommands.last().single().contains("config_20270102_134000.json"))
    }

    @Test
    fun `pif config actions enforce caller whitelist target paths and safe backup names`() = runBlocking {
        val snapshot = RootPolicySnapshot.fromDescriptors(
            descriptors = listOf(
                RootPolicyDescriptor(callerId = "app_shell"),
                RootPolicyDescriptor(callerId = "untrusted")
            ),
            systemlessApiCallers = setOf("app_shell")
        )
        RootGateway.resetForTesting(snapshot = snapshot, customExecutor = fakeExecutor)

        val deniedCaller = RootGateway.dispatch(RootAction.ReadPifState, "untrusted")
        assertFalse(deniedCaller.isSuccess)
        assertTrue(deniedCaller.rejectedByPolicy)

        val deniedKeybox = RootGateway.dispatch(
            RootAction.WritePifConfig("/data/adb/tricky_store/keybox.xml", "evil"),
            "app_shell"
        )
        assertFalse(deniedKeybox.isSuccess)
        assertTrue(deniedKeybox.rejectedByPolicy)

        val badBackup = RootGateway.dispatch(
            RootAction.RestorePifBackup("/data/adb/pif.prop", "../pif_evil.prop"),
            "app_shell"
        )
        assertFalse(badBackup.isSuccess)
        assertTrue(badBackup.rejectedByPolicy)

        val okRead = RootGateway.dispatch(RootAction.ReadPifState, "app_shell")
        assertTrue(okRead.isSuccess)
        assertTrue(fakeExecutor.executedCommands.last().single().contains("/data/adb/pif.prop"))

        val okWrite = RootGateway.dispatch(
            RootAction.WritePifConfig("/data/adb/pif.prop", "MODEL=Pixel 10a"),
            "app_shell"
        )
        assertTrue(okWrite.isSuccess)
        val writeScript = fakeExecutor.executedCommands.last().single()
        assertTrue(writeScript.contains("base64 -d"))
        assertTrue(writeScript.contains("HE_B64_EOF"))
        assertTrue(writeScript.contains("[ -L "))
        assertTrue(writeScript.contains("chmod 0600"))

        val okRestart = RootGateway.dispatch(RootAction.RestartGmsUnstable, "app_shell")
        assertTrue(okRestart.isSuccess)
        assertTrue(fakeExecutor.executedCommands.last().single().contains("pkill -fx"))
    }

    @Test
    fun `publicStable self package name is allowed for grant and protected from force-stop`() = runBlocking {
        val snapshot = RootPolicySnapshot.fromDescriptors(
            descriptors = listOf(
                RootPolicyDescriptor(
                    callerId = "app_shell",
                    forceStoppablePackages = setOf(RootHardSafety.PUBLIC_SELF_PACKAGE_NAME)
                )
            ),
            grantSelfPermissionCallers = setOf("app_shell")
        )
        RootGateway.resetForTesting(snapshot = snapshot, customExecutor = fakeExecutor)

        val grantPublic = RootGateway.dispatch(
            RootAction.GrantSelfPermissions(
                selfPackageName = RootHardSafety.PUBLIC_SELF_PACKAGE_NAME,
                permissions = listOf("android.permission.POST_NOTIFICATIONS"),
                appOps = emptyMap()
            ),
            "app_shell"
        )
        assertTrue(grantPublic.isSuccess)
        val cmd = fakeExecutor.executedCommands.last().single()
        assertTrue(cmd.contains(RootHardSafety.PUBLIC_SELF_PACKAGE_NAME))

        val grantThirdParty = RootGateway.dispatch(
            RootAction.GrantSelfPermissions(
                selfPackageName = "com.evil.other",
                permissions = listOf("android.permission.POST_NOTIFICATIONS"),
                appOps = emptyMap()
            ),
            "app_shell"
        )
        assertFalse(grantThirdParty.isSuccess)
        assertTrue(grantThirdParty.rejectedByPolicy)

        val stopPublic = RootGateway.dispatch(
            RootAction.ForceStopHostPackage(RootHardSafety.PUBLIC_SELF_PACKAGE_NAME),
            "app_shell"
        )
        assertFalse(stopPublic.isSuccess)
        assertTrue(stopPublic.rejectedByPolicy)
    }
}
