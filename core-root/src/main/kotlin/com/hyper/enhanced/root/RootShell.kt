package com.hyper.enhanced.root

import android.util.Base64
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class RootCommandResult(
    val isSuccess: Boolean,
    val code: Int,
    val stdout: List<String>,
    val stderr: List<String>
) {
    val outputText: String get() = (stdout + stderr).joinToString("\n").trim()
}

object RootShell {

    @Volatile
    private var configured = false

    fun init() {
        if (configured) return
        synchronized(this) {
            if (configured) return
            runCatching {
                Shell.setDefaultBuilder(
                    Shell.Builder.create()
                        .setFlags(Shell.FLAG_MOUNT_MASTER)
                        .setTimeout(10)
                )
            }
            configured = true
        }
    }

    suspend fun isRootGranted(): Boolean = withContext(Dispatchers.IO) {
        init()
        runCatching {
            val shell = Shell.getShell()
            shell.isRoot
        }.getOrDefault(false)
    }

    suspend fun exec(vararg commands: String): RootCommandResult = withContext(Dispatchers.IO) {
        init()
        runCatching {
            val res = Shell.cmd(*commands).exec()
            RootCommandResult(
                isSuccess = res.isSuccess,
                code = res.code,
                stdout = res.out,
                stderr = res.err
            )
        }.getOrElse { t ->
            RootCommandResult(
                isSuccess = false,
                code = -1,
                stdout = emptyList(),
                stderr = listOf(t.message ?: t.javaClass.simpleName)
            )
        }
    }

    suspend fun writeFileForPackage(
        targetPackage: String,
        targetPath: String,
        content: String
    ): RootCommandResult = withContext(Dispatchers.IO) {
        val encoded = Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val tmpPath = "/data/local/tmp/he_write_${System.currentTimeMillis()}.tmp"
        val parentDir = targetPath.substringBeforeLast('/')
        val script = buildString {
            appendLine("printf '%s' '$encoded' | base64 -d > '$tmpPath'")
            appendLine("mkdir -p '$parentDir'")
            appendLine("cp '$tmpPath' '$targetPath'")
            appendLine("rm -f '$tmpPath'")
            appendLine("OWNER=$(stat -c %u:%g '/data/data/$targetPackage' 2>/dev/null)")
            appendLine("if [ -n \"\$OWNER\" ]; then chown \"\$OWNER\" '$targetPath'; fi")
            appendLine("chmod 644 '$targetPath'")
        }
        exec(script)
    }

    suspend fun grantModulePermissions(packageName: String): RootCommandResult {
        return exec(
            "pm grant $packageName android.permission.READ_CALENDAR",
            "pm grant $packageName android.permission.WRITE_CALENDAR",
            "pm grant $packageName android.permission.POST_NOTIFICATIONS",
            "appops set $packageName SCHEDULE_EXACT_ALARM allow"
        )
    }

    suspend fun sendBroadcastAsRoot(action: String, targetPackage: String? = null): RootCommandResult {
        val pkgArg = targetPackage?.takeIf { it.isNotBlank() }?.let { "-p $it" }.orEmpty()
        return exec("am broadcast -a $action $pkgArg")
    }

    suspend fun forceStopPackage(packageName: String): RootCommandResult {
        return exec("am force-stop $packageName")
    }

    suspend fun restartPackage(packageName: String): RootCommandResult {
        return exec(
            "am force-stop $packageName",
            "monkey -p $packageName -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 || true"
        )
    }
}
