package com.hyper.enhanced.root

import android.util.Base64
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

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

    private val PACKAGE_NAME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")
    private val ACTION_NAME_REGEX = Regex("^[a-zA-Z0-9_.-]+$")

    private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    private fun isValidAbsolutePath(path: String): Boolean {
        return path.startsWith("/") &&
            !path.contains('\u0000') &&
            !path.contains('\n') &&
            !path.contains('\r') &&
            !path.split('/').any { it == ".." }
    }

    suspend fun isRootGranted(): Boolean = withContext(Dispatchers.IO) {
        init()
        runCatching {
            val cached = Shell.getCachedShell()
            if (cached != null && !cached.isRoot) {
                runCatching { cached.close() }
            }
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
        if (!PACKAGE_NAME_REGEX.matches(targetPackage)) {
            return@withContext RootCommandResult(
                isSuccess = false,
                code = -1,
                stdout = emptyList(),
                stderr = listOf("非法包名: $targetPackage")
            )
        }
        val expectedPrefix = "/data/data/$targetPackage/"
        if (!isValidAbsolutePath(targetPath) || !targetPath.startsWith(expectedPrefix)) {
            return@withContext RootCommandResult(
                isSuccess = false,
                code = -1,
                stdout = emptyList(),
                stderr = listOf("非法目标路径: $targetPath")
            )
        }

        val encoded = Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val parentDir = targetPath.substringBeforeLast('/')
        val tmpPath = "$parentDir/.he_tmp_${UUID.randomUUID()}"
        val pkgDir = "/data/data/$targetPackage"

        val qParent = shellQuote(parentDir)
        val qTarget = shellQuote(targetPath)
        val qTmp = shellQuote(tmpPath)
        val qPkgDir = shellQuote(pkgDir)

        val script = buildString {
            appendLine("set -e")
            appendLine("mkdir -p $qParent")
            appendLine("OWNER=\$(stat -c %u:%g $qPkgDir 2>/dev/null || true)")
            appendLine("if [ -n \"\$OWNER\" ]; then chown \"\$OWNER\" $qParent 2>/dev/null || true; fi")
            appendLine("chcon --reference=$qPkgDir $qParent 2>/dev/null || restorecon $qParent 2>/dev/null || true")
            appendLine("cat <<'HE_B64_EOF' | base64 -d > $qTmp")
            encoded.chunked(76).forEach { appendLine(it) }
            appendLine("HE_B64_EOF")
            appendLine("if [ -n \"\$OWNER\" ]; then chown \"\$OWNER\" $qTmp; fi")
            appendLine("chmod 644 $qTmp")
            appendLine("chcon --reference=$qPkgDir $qTmp 2>/dev/null || restorecon $qTmp 2>/dev/null || true")
            appendLine("mv -f $qTmp $qTarget")
        }
        val res = exec(script)
        if (!res.isSuccess) {
            exec("rm -f $qTmp")
        }
        res
    }

    suspend fun writeDeviceProtectedFileForPackage(
        targetPackage: String,
        targetPath: String,
        content: String
    ): RootCommandResult = withContext(Dispatchers.IO) {
        if (!PACKAGE_NAME_REGEX.matches(targetPackage)) {
            return@withContext RootCommandResult(false, -1, emptyList(), listOf("非法包名: $targetPackage"))
        }
        val expectedPrefix = "/data/user_de/0/$targetPackage/"
        if (!isValidAbsolutePath(targetPath) || !targetPath.startsWith(expectedPrefix)) {
            return@withContext RootCommandResult(false, -1, emptyList(), listOf("非法 DE 目标路径: $targetPath"))
        }

        val encoded = Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val parentDir = targetPath.substringBeforeLast('/')
        val tmpPath = "$parentDir/.he_tmp_${UUID.randomUUID()}"
        val pkgDir = "/data/user_de/0/$targetPackage"

        val qParent = shellQuote(parentDir)
        val qTarget = shellQuote(targetPath)
        val qTmp = shellQuote(tmpPath)
        val qPkgDir = shellQuote(pkgDir)

        val script = buildString {
            appendLine("set -e")
            appendLine("mkdir -p $qParent")
            appendLine("OWNER=\$(stat -c %u:%g $qPkgDir 2>/dev/null || true)")
            appendLine("if [ -n \"\$OWNER\" ]; then chown \"\$OWNER\" $qParent 2>/dev/null || true; fi")
            appendLine("chcon --reference=$qPkgDir $qParent 2>/dev/null || restorecon $qParent 2>/dev/null || true")
            appendLine("cat <<'HE_B64_EOF' | base64 -d > $qTmp")
            encoded.chunked(76).forEach { appendLine(it) }
            appendLine("HE_B64_EOF")
            appendLine("if [ -n \"\$OWNER\" ]; then chown \"\$OWNER\" $qTmp; fi")
            appendLine("chmod 644 $qTmp")
            appendLine("chcon --reference=$qPkgDir $qTmp 2>/dev/null || restorecon $qTmp 2>/dev/null || true")
            appendLine("mv -f $qTmp $qTarget")
        }
        val res = exec(script)
        if (!res.isSuccess) {
            exec("rm -f $qTmp")
        }
        res
    }

    suspend fun writeSystemConfig(
        targetPath: String,
        content: String
    ): RootCommandResult = withContext(Dispatchers.IO) {
        if (!isValidAbsolutePath(targetPath) || !targetPath.startsWith("/data/system/hyper_enhanced/")) {
            return@withContext RootCommandResult(false, -1, emptyList(), listOf("非法系统配置路径: $targetPath"))
        }

        val encoded = Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val parentDir = targetPath.substringBeforeLast('/')
        val tmpPath = "$parentDir/.he_tmp_${UUID.randomUUID()}"

        val qParent = shellQuote(parentDir)
        val qTarget = shellQuote(targetPath)
        val qTmp = shellQuote(tmpPath)

        val script = buildString {
            appendLine("set -e")
            appendLine("mkdir -p $qParent")
            appendLine("chown 1000:1000 $qParent 2>/dev/null || true")
            appendLine("chmod 700 $qParent")
            appendLine("chcon --reference=/data/system $qParent 2>/dev/null || restorecon $qParent 2>/dev/null || true")
            appendLine("cat <<'HE_B64_EOF' | base64 -d > $qTmp")
            encoded.chunked(76).forEach { appendLine(it) }
            appendLine("HE_B64_EOF")
            appendLine("chown 1000:1000 $qTmp")
            appendLine("chmod 600 $qTmp")
            appendLine("restorecon $qTmp 2>/dev/null || true")
            appendLine("mv -f $qTmp $qTarget")
        }
        val res = exec(script)
        if (!res.isSuccess) {
            exec("rm -f $qTmp")
        }
        res
    }

    suspend fun grantModulePermissions(packageName: String): RootCommandResult {
        if (!PACKAGE_NAME_REGEX.matches(packageName)) {
            return RootCommandResult(false, -1, emptyList(), listOf("非法包名: $packageName"))
        }
        val qPkg = shellQuote(packageName)
        return exec(
            "pm grant $qPkg android.permission.READ_CALENDAR",
            "pm grant $qPkg android.permission.WRITE_CALENDAR",
            "pm grant $qPkg android.permission.POST_NOTIFICATIONS",
            "appops set $qPkg SCHEDULE_EXACT_ALARM allow"
        )
    }

    suspend fun sendBroadcastAsRoot(action: String, targetPackage: String? = null): RootCommandResult {
        if (!ACTION_NAME_REGEX.matches(action)) {
            return RootCommandResult(false, -1, emptyList(), listOf("非法广播 Action: $action"))
        }
        val pkgArg = targetPackage?.takeIf { it.isNotBlank() }?.let { pkg ->
            if (!PACKAGE_NAME_REGEX.matches(pkg)) {
                return RootCommandResult(false, -1, emptyList(), listOf("非法目标包名: $pkg"))
            }
            "-p ${shellQuote(pkg)}"
        }.orEmpty()
        return exec("am broadcast -a ${shellQuote(action)} $pkgArg")
    }

    suspend fun isPackageDataDirPresent(packageName: String): Boolean = withContext(Dispatchers.IO) {
        if (!PACKAGE_NAME_REGEX.matches(packageName)) return@withContext false
        val qCe = shellQuote("/data/data/$packageName")
        val qDe = shellQuote("/data/user_de/0/$packageName")
        exec("[ -d $qCe ] || [ -d $qDe ]").isSuccess
    }

    suspend fun forceStopPackage(packageName: String): RootCommandResult {
        if (!PACKAGE_NAME_REGEX.matches(packageName)) {
            return RootCommandResult(false, -1, emptyList(), listOf("非法包名: $packageName"))
        }
        return exec("am force-stop ${shellQuote(packageName)}")
    }

    suspend fun restartSystemUi(): RootCommandResult {
        return exec("pkill -x com.android.systemui || killall com.android.systemui")
    }

    suspend fun rebootDevice(): RootCommandResult {
        return exec("svc power reboot || reboot")
    }
}
