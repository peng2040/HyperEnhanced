package com.hyper.enhanced

import com.hyper.enhanced.data.api.FpCalibrationProfileView
import com.hyper.enhanced.data.api.SystemlessBackendView
import com.hyper.enhanced.data.api.SystemlessMountEntryView
import com.hyper.enhanced.data.api.ZygiskStatusModel
import com.hyper.enhanced.data.api.ZygiskStatusView
import com.hyper.enhanced.platform.diagnostics.ZygiskBackendState
import com.hyper.enhanced.platform.diagnostics.ZygiskStatusProbe
import com.hyper.enhanced.platform.rootapi.FpCalibrationPortOp
import com.hyper.enhanced.platform.rootapi.SystemlessApiPort
import com.hyper.enhanced.platform.rootapi.SystemlessMountPortOp
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import java.security.SecureRandom

@Serializable
private data class StoredFpProfile(
    val id: String,
    val name: String,
    val updatedAtMs: Long = 0L
)

@Serializable
private data class StoredFpProfilesMeta(
    val activeProfileId: String = "",
    val profiles: List<StoredFpProfile> = emptyList()
)

internal data class SystemlessOpOutcome(
    val ok: Boolean,
    val message: String,
    val state: SystemlessBackendView
)

/**
 * Business orchestrator for HE-systemless-API backend health and
 * Goodix ultrasonic fingerprint multi-profile overlay calibration.
 */
internal class SystemlessBackendController(
    private val port: SystemlessApiPort
) {
    companion object {
        const val FP_RULE_ID = "fp_calibration"
        const val FP_TARGET_DIR = "/mnt/vendor/persist/fingerprint"
        const val FP_PROFILES_ROOT = "/data/system/hyper_enhanced/fp_calibration/profiles"
        const val FP_OWNER = "system:system"
        const val FP_SECONTEXT = "u:object_r:vendor_fingerprint_data_file:s0"
        private val SAFE_ID = Regex("^[A-Za-z0-9_-]{1,64}$")
        private val RANDOM = SecureRandom()
    }

    private val opMutex = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun refreshState(): SystemlessBackendView = readStateUnlocked()

    private suspend fun readStateUnlocked(): SystemlessBackendView {
        val res = port.readSystemlessBackendState()
        if (!res.isSuccess) {
            return SystemlessBackendView(
                error = res.outputText.ifBlank { "读取后端状态失败（请确认已授予 Root 权限）" }
            )
        }
        return parseBackendState(res.stdout)
    }

    suspend fun applyAllMounts(): SystemlessOpOutcome = opMutex.withLock {
        val res = port.runSystemlessMount(SystemlessMountPortOp.APPLY)
        val refreshed = readStateUnlocked()
        if (res.isSuccess) {
            val active = refreshed.mountEntries.count { it.active }
            SystemlessOpOutcome(true, "已应用挂载规则（当前生效 $active 项）", refreshed)
        } else {
            SystemlessOpOutcome(false, res.outputText.ifBlank { "应用挂载失败" }, refreshed)
        }
    }

    suspend fun createFpProfile(rawName: String): SystemlessOpOutcome = opMutex.withLock {
        val name = rawName.trim()
        val initial = readStateUnlocked()
        if (name.isEmpty()) {
            return@withLock SystemlessOpOutcome(false, "快照名称不能为空", initial)
        }
        if (initial.fpMetaParseError != null) {
            return@withLock SystemlessOpOutcome(
                false,
                "快照元数据损坏（已阻止覆写）：${initial.fpMetaParseError}",
                initial
            )
        }
        val currentMeta = loadProfilesMeta(initial)
        val suffix = RANDOM.nextInt(0x10000).toString(16).padStart(4, '0')
        val profileId = "p_${System.currentTimeMillis()}_$suffix"
        val mkdirRes = port.manageFpCalibration(FpCalibrationPortOp.CREATE_PROFILE, profileId)
        if (!mkdirRes.isSuccess) {
            return@withLock SystemlessOpOutcome(
                false,
                mkdirRes.outputText.ifBlank { "创建快照目录失败" },
                readStateUnlocked()
            )
        }
        val updatedMeta = currentMeta.copy(
            profiles = currentMeta.profiles + StoredFpProfile(
                id = profileId,
                name = name,
                updatedAtMs = System.currentTimeMillis()
            )
        )
        val metaRes = port.writeFpProfilesMeta(json.encodeToString(StoredFpProfilesMeta.serializer(), updatedMeta))
        if (!metaRes.isSuccess) {
            // Compensate orphan directory creation on metadata write failure
            port.manageFpCalibration(FpCalibrationPortOp.DELETE_PROFILE, profileId)
            return@withLock SystemlessOpOutcome(
                false,
                metaRes.outputText.ifBlank { "写入快照元数据失败" },
                readStateUnlocked()
            )
        }
        SystemlessOpOutcome(true, "已创建快照「$name」", readStateUnlocked())
    }

    suspend fun activateFpProfile(profileId: String): SystemlessOpOutcome = opMutex.withLock {
        val initial = readStateUnlocked()
        if (!SAFE_ID.matches(profileId)) {
            return@withLock SystemlessOpOutcome(false, "非法快照 ID", initial)
        }
        if (!initial.moduleInstalled) {
            return@withLock SystemlessOpOutcome(false, "未检测到 HE-systemless-API 模块", initial)
        }
        if (!initial.isGoodixUltrasonicSupported) {
            return@withLock SystemlessOpOutcome(false, "当前设备不支持汇顶超声波指纹校准", initial)
        }
        if (initial.fpMetaParseError != null) {
            return@withLock SystemlessOpOutcome(
                false,
                "快照元数据损坏（已阻止切换）：${initial.fpMetaParseError}",
                initial
            )
        }
        val meta = loadProfilesMeta(initial)
        if (meta.profiles.none { it.id == profileId }) {
            return@withLock SystemlessOpOutcome(false, "目标快照不存在", initial)
        }

        // Transactional switch: stop mfp-daemon -> unmount old overlay (verify!) -> write new conf -> apply -> start mfp-daemon
        port.manageFpCalibration(FpCalibrationPortOp.STOP_MFP_DAEMON)
        if (initial.fpOverlayActive) {
            val umountRes = port.runSystemlessMount(SystemlessMountPortOp.UMOUNT, FP_RULE_ID)
            val afterUmount = readStateUnlocked()
            if (!umountRes.isSuccess || afterUmount.fpOverlayActive) {
                port.manageFpCalibration(FpCalibrationPortOp.START_MFP_DAEMON)
                return@withLock SystemlessOpOutcome(
                    false,
                    umountRes.outputText.ifBlank { "旧 overlay 卸载失败（可能被占用），已中止切换" },
                    readStateUnlocked()
                )
            }
        }

        val upperPath = "$FP_PROFILES_ROOT/$profileId/upper"
        val conf = buildString {
            append("ID=$FP_RULE_ID\n")
            append("ENABLED=1\n")
            append("MODE=tmpfs_bind\n")
            append("TARGET=$FP_TARGET_DIR\n")
            append("UPPER=$upperPath\n")
            append("OWNER=$FP_OWNER\n")
            append("SECONTEXT=$FP_SECONTEXT\n")
            append("ALLOW_EMPTY_UPPER=1\n")
            append("VERIFY_FILE=cali_data_0.so\n")
        }

        val writeRes = port.writeSystemlessMountRule(FP_RULE_ID, conf)
        if (!writeRes.isSuccess) {
            port.manageFpCalibration(FpCalibrationPortOp.START_MFP_DAEMON)
            return@withLock SystemlessOpOutcome(
                false,
                writeRes.outputText.ifBlank { "写入挂载规则失败" },
                readStateUnlocked()
            )
        }

        val applyRes = port.runSystemlessMount(SystemlessMountPortOp.APPLY)
        val startRes = port.manageFpCalibration(FpCalibrationPortOp.START_MFP_DAEMON)
        if (!applyRes.isSuccess) {
            return@withLock SystemlessOpOutcome(
                false,
                applyRes.outputText.ifBlank { "挂载 tmpfs_bind 失败" },
                readStateUnlocked()
            )
        }

        val updatedMeta = meta.copy(activeProfileId = profileId)
        val metaRes = port.writeFpProfilesMeta(json.encodeToString(StoredFpProfilesMeta.serializer(), updatedMeta))
        val refreshed = readStateUnlocked()
        val label = refreshed.fpProfiles.firstOrNull { it.id == profileId }?.name ?: profileId
        when {
            !refreshed.fpOverlayActive -> SystemlessOpOutcome(false, "挂载未生效，请前往后端模块管理查看报错", refreshed)
            !metaRes.isSuccess -> SystemlessOpOutcome(false, "已挂载但更新快照元数据失败：${metaRes.outputText}", refreshed)
            !startRes.isSuccess -> SystemlessOpOutcome(false, "已激活快照「$label」，但重启指纹服务失败", refreshed)
            else -> SystemlessOpOutcome(true, "已激活快照「$label」并重启指纹守护进程", refreshed)
        }
    }

    suspend fun deleteFpProfile(profileId: String): SystemlessOpOutcome = opMutex.withLock {
        val initial = readStateUnlocked()
        if (!SAFE_ID.matches(profileId)) {
            return@withLock SystemlessOpOutcome(false, "非法快照 ID", initial)
        }
        if (initial.fpMetaParseError != null) {
            return@withLock SystemlessOpOutcome(
                false,
                "快照元数据损坏（已阻止删除）：${initial.fpMetaParseError}",
                initial
            )
        }
        val meta = loadProfilesMeta(initial)
        if (meta.activeProfileId == profileId && initial.fpOverlayActive) {
            val rollback = rollbackUnlocked()
            if (!rollback.ok) return@withLock rollback
        }
        val delRes = port.manageFpCalibration(FpCalibrationPortOp.DELETE_PROFILE, profileId)
        if (!delRes.isSuccess) {
            return@withLock SystemlessOpOutcome(
                false,
                delRes.outputText.ifBlank { "删除快照目录失败" },
                readStateUnlocked()
            )
        }
        val updatedMeta = meta.copy(
            activeProfileId = if (meta.activeProfileId == profileId) "" else meta.activeProfileId,
            profiles = meta.profiles.filterNot { it.id == profileId }
        )
        val metaRes = port.writeFpProfilesMeta(json.encodeToString(StoredFpProfilesMeta.serializer(), updatedMeta))
        val refreshed = readStateUnlocked()
        if (!metaRes.isSuccess) {
            SystemlessOpOutcome(false, "目录已删除，但更新快照元数据失败：${metaRes.outputText}", refreshed)
        } else {
            SystemlessOpOutcome(true, "已删除快照", refreshed)
        }
    }

    suspend fun launchFpCalibration(): SystemlessOpOutcome = opMutex.withLock {
        val state = readStateUnlocked()
        if (!state.fpOverlayActive) {
            return@withLock SystemlessOpOutcome(false, "请先激活一个快照以启用 Systemless 隔离", state)
        }
        val res = port.manageFpCalibration(FpCalibrationPortOp.LAUNCH_GOODIX_CALIBRATION)
        if (res.isSuccess) {
            SystemlessOpOutcome(true, "已拉起小米 CIT 同款售后校准界面；校准完成后请返回点击保存快照", state)
        } else {
            SystemlessOpOutcome(false, res.outputText.ifBlank { "拉起校准界面失败" }, state)
        }
    }

    suspend fun syncFpCalibration(): SystemlessOpOutcome = opMutex.withLock {
        val syncRes = port.runSystemlessMount(SystemlessMountPortOp.SYNC, FP_RULE_ID)
        if (!syncRes.isSuccess) {
            return@withLock SystemlessOpOutcome(
                false,
                syncRes.outputText.ifBlank { "同步快照失败" },
                readStateUnlocked()
            )
        }
        val restartRes = port.manageFpCalibration(FpCalibrationPortOp.RESTART_MFP_DAEMON)
        val refreshed = readStateUnlocked()
        if (!restartRes.isSuccess) {
            SystemlessOpOutcome(false, "快照已保存，但重启指纹服务失败", refreshed)
        } else {
            SystemlessOpOutcome(true, "校准数据已持久化到当前快照并重启指纹服务", refreshed)
        }
    }

    suspend fun clearFpRuntimeCache(): SystemlessOpOutcome = opMutex.withLock {
        val res = port.manageFpCalibration(FpCalibrationPortOp.CLEAR_RUNTIME_CACHE)
        if (!res.isSuccess) {
            return@withLock SystemlessOpOutcome(
                false,
                res.outputText.ifBlank { "清理缓存失败" },
                readStateUnlocked()
            )
        }
        val restartRes = port.manageFpCalibration(FpCalibrationPortOp.RESTART_MFP_DAEMON)
        val refreshed = readStateUnlocked()
        if (!restartRes.isSuccess) {
            SystemlessOpOutcome(false, "缓存已清理，但重启指纹服务失败", refreshed)
        } else {
            SystemlessOpOutcome(true, "已清理动态校准缓存（已录指纹未受影响）", refreshed)
        }
    }

    suspend fun rollbackFpToFactory(): SystemlessOpOutcome = opMutex.withLock {
        rollbackUnlocked()
    }

    private suspend fun rollbackUnlocked(): SystemlessOpOutcome {
        val current = readStateUnlocked()
        port.manageFpCalibration(FpCalibrationPortOp.STOP_MFP_DAEMON)
        val umountRes = port.runSystemlessMount(SystemlessMountPortOp.UMOUNT, FP_RULE_ID)
        val afterUmount = readStateUnlocked()
        if (!umountRes.isSuccess || afterUmount.fpOverlayActive) {
            port.manageFpCalibration(FpCalibrationPortOp.START_MFP_DAEMON)
            return SystemlessOpOutcome(
                false,
                umountRes.outputText.ifBlank { "卸载挂载失败（保留配置防孤儿挂载），请重启设备后检查" },
                readStateUnlocked()
            )
        }

        // Only remove rule and clear activeProfileId AFTER confirming overlay is unmounted
        val delRuleRes = port.deleteSystemlessMountRule(FP_RULE_ID)
        val caliStateRes = port.manageFpCalibration(FpCalibrationPortOp.RESTORE_FACTORY_CALISTATE)
        val startRes = port.manageFpCalibration(FpCalibrationPortOp.START_MFP_DAEMON)
        var metaOk = true
        if (current.fpMetaParseError == null) {
            val meta = loadProfilesMeta(current).copy(activeProfileId = "")
            metaOk = port.writeFpProfilesMeta(json.encodeToString(StoredFpProfilesMeta.serializer(), meta)).isSuccess
        }
        val refreshed = readStateUnlocked()
        return when {
            !delRuleRes.isSuccess -> SystemlessOpOutcome(false, "已卸载但删除挂载规则失败：${delRuleRes.outputText}", refreshed)
            !metaOk -> SystemlessOpOutcome(false, "已回滚但更新元数据失败", refreshed)
            !startRes.isSuccess -> SystemlessOpOutcome(false, "已回滚但重启指纹服务失败", refreshed)
            !caliStateRes.isSuccess -> SystemlessOpOutcome(false, "已回滚出厂校准，但还原 calistate 失败：${caliStateRes.outputText}", refreshed)
            else -> SystemlessOpOutcome(true, "已回滚出厂校准、还原 calistate=1 并恢复物理 persist 视图", refreshed)
        }
    }

    private fun loadProfilesMeta(state: SystemlessBackendView): StoredFpProfilesMeta {
        return StoredFpProfilesMeta(
            activeProfileId = state.activeFpProfileId,
            profiles = state.fpProfiles.map {
                StoredFpProfile(id = it.id, name = it.name, updatedAtMs = it.updatedAtMs)
            }
        )
    }

    private fun parseBackendState(lines: List<String>): SystemlessBackendView {
        val sections = mutableMapOf<String, MutableList<String>>()
        var currentKey: String? = null
        for (line in lines) {
            if (line.startsWith("===") && line.endsWith("===")) {
                currentKey = line.removeSurrounding("===").takeUnless { it == "END" }
                if (currentKey != null && !sections.containsKey(currentKey)) {
                    sections[currentKey] = mutableListOf()
                }
            } else if (currentKey != null) {
                sections.getOrPut(currentKey) { mutableListOf() }.add(line)
            }
        }

        val propMap = mutableMapOf<String, String>()
        sections["MOD_PROP"]?.forEach { line ->
            val idx = line.indexOf('=')
            if (idx > 0) propMap[line.substring(0, idx).trim()] = line.substring(idx + 1).trim()
        }
        val moduleInstalled = propMap.containsKey("id")

        val zygiskRaw = sections["ZYGISK_JSON"]?.joinToString("\n")?.trim().orEmpty()
        val parsedZygisk = ZygiskStatusProbe.parse(rawJson = zygiskRaw.ifEmpty { null }, expectedApiVersion = 4)
        val zygiskView = ZygiskStatusView(
            state = when (parsedZygisk.state) {
                ZygiskBackendState.NOT_INSTALLED -> ZygiskStatusModel.NOT_INSTALLED
                ZygiskBackendState.ACTIVE -> ZygiskStatusModel.ACTIVE
                ZygiskBackendState.VERSION_MISMATCH -> ZygiskStatusModel.VERSION_MISMATCH
                ZygiskBackendState.ERROR -> ZygiskStatusModel.ERROR
            },
            moduleVersion = parsedZygisk.moduleVersion,
            apiVersion = parsedZygisk.apiVersion,
            expectedApiVersion = parsedZygisk.expectedApiVersion,
            active = parsedZygisk.active,
            loadedTargets = parsedZygisk.loadedTargets,
            runtimes = parsedZygisk.runtimes,
            timestampMs = parsedZygisk.timestampMs,
            error = parsedZygisk.error
        )

        val mountJsonRaw = sections["MOUNT_JSON"]?.joinToString("\n")?.trim().orEmpty()
        var mountStatusTsMs = 0L
        val mountEntries = mutableListOf<SystemlessMountEntryView>()
        if (mountJsonRaw.isNotEmpty()) {
            val rootObj = runCatching { json.parseToJsonElement(mountJsonRaw) as? JsonObject }.getOrNull()
            mountStatusTsMs = (rootObj?.get("ts") as? JsonPrimitive)?.longOrNull ?: 0L
            val arr = rootObj?.get("mounts") as? JsonArray
            arr?.forEach { el ->
                val o = el as? JsonObject ?: return@forEach
                mountEntries += SystemlessMountEntryView(
                    id = (o["id"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                    mode = (o["mode"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                    target = (o["target"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                    enabled = (o["enabled"] as? JsonPrimitive)?.booleanOrNull ?: false,
                    active = (o["active"] as? JsonPrimitive)?.booleanOrNull ?: false,
                    status = (o["status"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                    fsType = (o["fsType"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                    error = (o["error"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                )
            }
        }

        val procMounts = sections["PROC_MOUNTS"].orEmpty()
        val fpTopFsType = procMounts.mapNotNull { line ->
            val cols = line.trim().split(Regex("\\s+"))
            if (cols.size >= 3 && cols[1] == FP_TARGET_DIR) cols[2] else null
        }.lastOrNull()
        val fpOverlayActive = fpTopFsType == "overlay" || fpTopFsType == "tmpfs"

        val fpProps = mutableMapOf<String, String>()
        sections["FP_PROPS"]?.forEach { line ->
            val idx = line.indexOf('=')
            if (idx > 0) fpProps[line.substring(0, idx).trim()] = line.substring(idx + 1).trim()
        }

        val fpSha = sections["FP_SHA256"]?.firstOrNull()?.trim().orEmpty()

        val metaRaw = sections["FP_META"]?.joinToString("\n")?.trim().orEmpty()
        var fpMetaParseError: String? = null
        val meta = if (metaRaw.isNotEmpty()) {
            runCatching { json.decodeFromString(StoredFpProfilesMeta.serializer(), metaRaw) }
                .getOrElse { tr ->
                    fpMetaParseError = tr.message ?: tr.javaClass.simpleName
                    StoredFpProfilesMeta()
                }
        } else {
            StoredFpProfilesMeta()
        }

        data class FsStat(val hasCali: Boolean, val sizeBytes: Long, val mtimeMs: Long)
        val fsMap = mutableMapOf<String, FsStat>()
        sections["FP_PROFILES_FS"]?.forEach { line ->
            val parts = line.split('|')
            if (parts.size >= 4) {
                val id = parts[0].trim()
                val hasCali = parts[1].trim() == "1"
                val sz = parts[2].trim().toLongOrNull() ?: 0L
                val mt = (parts[3].trim().toLongOrNull() ?: 0L) * 1000L
                fsMap[id] = FsStat(hasCali, sz, mt)
            }
        }

        val profiles = meta.profiles.map { p ->
            val stat = fsMap[p.id]
            FpCalibrationProfileView(
                id = p.id,
                name = p.name,
                hasCaliData = stat?.hasCali ?: false,
                caliSizeBytes = stat?.sizeBytes ?: 0L,
                updatedAtMs = maxOf(p.updatedAtMs, stat?.mtimeMs ?: 0L),
                isActive = fpOverlayActive && meta.activeProfileId == p.id
            )
        }

        return SystemlessBackendView(
            moduleInstalled = moduleInstalled,
            moduleId = propMap["id"].orEmpty(),
            moduleName = propMap["name"].orEmpty(),
            moduleVersion = propMap["version"].orEmpty(),
            moduleVersionCode = propMap["versionCode"]?.toIntOrNull() ?: 0,
            zygisk = zygiskView,
            mountEntries = mountEntries,
            mountStatusTsMs = mountStatusTsMs,
            fpSensorVendor = fpProps["vendor"].orEmpty(),
            fpCaliState = fpProps["calistate"].orEmpty(),
            fpCaliSha256 = fpSha,
            fpOverlayActive = fpOverlayActive,
            fpProfiles = profiles,
            activeFpProfileId = meta.activeProfileId,
            fpMetaParseError = fpMetaParseError
        )
    }
}
