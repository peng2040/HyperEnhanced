package com.hyper.enhanced.hookkit

import android.os.Process
import com.hyper.enhanced.contract.HookConfigKeys
import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.logging.HyperLog
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicLong

/**
 * Atomic per-unit Hook status file writer.
 *
 * Red line: every Hook unit MUST write its own exclusive status file via same-directory
 * `.tmp` + `renameTo`. Never merge multiple units into a single shared file from host processes.
 */
class HostStatusWriter(
    private val pidProvider: () -> Int = { runCatching { Process.myPid() }.getOrDefault(0) },
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val ceStatusPathProvider: (String, String?) -> String = HookConfigKeys::hostCeStatusPath,
    private val deStatusPathProvider: (String, String?) -> String = HookConfigKeys::hostDeStatusPath
) {
    /**
     * Writes an exclusive status file for a single Hook unit.
     */
    fun writeUnitStatus(
        packageName: String,
        unitId: String,
        state: HookHealthState,
        error: String? = null,
        deviceProtected: Boolean = false,
        extraFields: Map<String, Any?> = emptyMap()
    ): File? {
        require(unitId.isNotBlank()) { "unitId must not be blank for exclusive status file" }
        val targetPath = if (deviceProtected) {
            deStatusPathProvider(packageName, unitId)
        } else {
            ceStatusPathProvider(packageName, unitId)
        }
        val payload = JSONObject().apply {
            put("unitId", unitId)
            put("ok", state == HookHealthState.OK || state == HookHealthState.PARTIAL)
            put("partial", state == HookHealthState.PARTIAL)
            put("state", state.name)
            put("ts", clockMs())
            if (!error.isNullOrBlank()) {
                put("error", sanitizeErrorMessage(error))
            }
            for ((k, v) in extraFields) {
                if (v != null) put(k, v)
            }
        }
        return writeStatusFile(File(targetPath), payload.toString())
    }

    /**
     * Legacy compatibility overload writing to `hyper_enhanced_hook_status.json`
     * for single-unit hosts probed via the legacy path.
     */
    fun writeLegacyStatus(
        packageName: String,
        ok: Boolean,
        partial: Boolean = false,
        error: String? = null,
        deviceProtected: Boolean = false
    ): File? {
        val targetPath = if (deviceProtected) {
            deStatusPathProvider(packageName, null)
        } else {
            ceStatusPathProvider(packageName, null)
        }
        val state = when {
            !ok -> HookHealthState.FAILED
            partial -> HookHealthState.PARTIAL
            else -> HookHealthState.OK
        }
        val payload = JSONObject().apply {
            put("ok", ok)
            put("partial", partial)
            put("state", state.name)
            put("ts", clockMs())
            if (!error.isNullOrBlank()) {
                put("error", sanitizeErrorMessage(error))
            }
        }
        return writeStatusFile(File(targetPath), payload.toString())
    }

    /**
     * Atomically writes [payload] to [targetFile] using a same-directory unique temp file + `renameTo`.
     */
    fun writeStatusFile(targetFile: File, payload: String): File? {
        val parent = targetFile.parentFile
        val tmpFile = File(
            parent,
            "${targetFile.name}.${pidProvider()}.${TEMP_SEQ.incrementAndGet()}.tmp"
        )
        return runCatching {
            parent?.mkdirs()
            tmpFile.writeText(payload, Charsets.UTF_8)
            if (!tmpFile.renameTo(targetFile)) {
                targetFile.writeText(payload, Charsets.UTF_8)
                runCatching { tmpFile.delete() }
            }
            targetFile
        }.onFailure { tr ->
            runCatching { tmpFile.delete() }
            HyperLog.w(TAG, "Failed to write status file ${targetFile.name}: ${tr.message}", tr)
        }.getOrNull()
    }

    private fun sanitizeErrorMessage(error: String): String =
        error.replace('\n', ' ').replace('\r', ' ').trim()

    private companion object {
        const val TAG = "HostStatusWriter"
        val TEMP_SEQ = AtomicLong(0L)
    }
}
