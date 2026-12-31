package com.hyper.enhanced.root

import android.util.Base64
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

internal data class RootCommandResult(
    val isSuccess: Boolean,
    val code: Int,
    val stdout: List<String>,
    val stderr: List<String>
) {
    val outputText: String get() = (stdout + stderr).joinToString("\n").trim()
}

/**
 * 底层 libsu 执行器：严格限定为 :core:root 内部可见，禁止外部模块直接调用。
 * 一切 Root 能力必须经由 [RootGateway.dispatch] 路由并接受冻结策略与硬性安全底线校验。
 */
internal object RootShell {

    const val SYSTEM_CONFIG_ROOT = "/data/system/hyper_enhanced/"
    internal const val DEFAULT_SHELL_FLAGS = Shell.FLAG_MOUNT_MASTER

    private val PACKAGE_NAME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")

    @Volatile
    private var configured = false

    fun init() {
        if (configured) return
        synchronized(this) {
            if (configured) return
            runCatching {
                Shell.setDefaultBuilder(
                    Shell.Builder.create()
                        .setFlags(DEFAULT_SHELL_FLAGS)
                        .setTimeout(10)
                )
            }
            configured = true
        }
    }

    fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    fun isValidAbsolutePath(path: String): Boolean {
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
    ): RootCommandResult = writeScopedPackageFile(
        rootDir = "/data/data",
        label = "CE",
        targetPackage = targetPackage,
        targetPath = targetPath,
        content = content
    )

    suspend fun writeDeviceProtectedFileForPackage(
        targetPackage: String,
        targetPath: String,
        content: String
    ): RootCommandResult = writeScopedPackageFile(
        rootDir = "/data/user_de/0",
        label = "DE",
        targetPackage = targetPackage,
        targetPath = targetPath,
        content = content
    )

    private suspend fun writeScopedPackageFile(
        rootDir: String,
        label: String,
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
        val expectedPrefix = "$rootDir/$targetPackage/"
        if (!isValidAbsolutePath(targetPath) || !targetPath.startsWith(expectedPrefix)) {
            return@withContext RootCommandResult(
                isSuccess = false,
                code = -1,
                stdout = emptyList(),
                stderr = listOf("非法 $label 目标路径: $targetPath")
            )
        }

        val encoded = Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val parentDir = targetPath.substringBeforeLast('/')
        val tmpPath = "$parentDir/.he_tmp_${UUID.randomUUID()}"
        val pkgDir = "$rootDir/$targetPackage"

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
            appendLine("if [ -n \"\$OWNER\" ]; then chown \"\$OWNER\" $qTmp && chmod 600 $qTmp; else chmod 644 $qTmp; fi")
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
        content: String,
        dirMode: String = "700",
        fileMode: String = "600",
        keepRootOwner: Boolean = false
    ): RootCommandResult = withContext(Dispatchers.IO) {
        if (!isValidAbsolutePath(targetPath) || !targetPath.startsWith(SYSTEM_CONFIG_ROOT)) {
            return@withContext RootCommandResult(
                isSuccess = false,
                code = -1,
                stdout = emptyList(),
                stderr = listOf("非法系统配置路径: $targetPath")
            )
        }

        val safeDirMode = if (dirMode.matches(Regex("^[0-7]{3,4}$"))) dirMode else "700"
        val safeFileMode = if (fileMode.matches(Regex("^[0-7]{3,4}$"))) fileMode else "600"
        val encoded = Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val parentDir = targetPath.substringBeforeLast('/')
        val tmpPath = "$parentDir/.he_tmp_${UUID.randomUUID()}"

        val qParent = shellQuote(parentDir)
        val qTarget = shellQuote(targetPath)
        val qTmp = shellQuote(tmpPath)

        val script = buildString {
            appendLine("set -e")
            appendLine("mkdir -p $qParent")
            if (!keepRootOwner) {
                appendLine("chown 1000:1000 $qParent 2>/dev/null || true")
            }
            appendLine("chmod $safeDirMode $qParent")
            appendLine("chcon --reference=/data/system $qParent 2>/dev/null || restorecon $qParent 2>/dev/null || true")
            appendLine("cat <<'HE_B64_EOF' | base64 -d > $qTmp")
            encoded.chunked(76).forEach { appendLine(it) }
            appendLine("HE_B64_EOF")
            if (!keepRootOwner) {
                appendLine("chown 1000:1000 $qTmp")
            }
            appendLine("chmod $safeFileMode $qTmp")
            appendLine("restorecon $qTmp 2>/dev/null || true")
            appendLine("mv -f $qTmp $qTarget")
        }
        val res = exec(script)
        if (!res.isSuccess) {
            exec("rm -f $qTmp")
        }
        res
    }
}
