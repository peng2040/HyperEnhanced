package com.hyper.enhanced.root

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.hyper.enhanced.contract.HostScopeSpec
import java.io.File

/**
 * 业务无关的环境探测原始结果。
 * 宿主包版本与健康状态 JSON 均以动态 Map 返回，由上层 `:platform:diagnostics` 聚合解释。
 */
data class RawEnvironmentProbeResult(
    val androidVersion: String,
    val sdkInt: Int,
    val hyperOsVersion: String,
    val kernelSuRootGranted: Boolean,
    val lsposedActive: Boolean,
    val rustRuntimeActive: Boolean,
    val rustRuntimeVersion: String,
    val hyosSpawnerPresent: Boolean,
    val installedPackageVersions: Map<String, String> = emptyMap(),
    val lsposedScopes: Set<String>? = null,
    val rawHealthJsonByKey: Map<String, String> = emptyMap()
)

/**
 * 通用环境探测器：零硬编码业务包名，按传入的 [HostScopeSpec] 列表与冻结策略中的 `healthProbes` 动态探测。
 */
object EnvironmentProber {

    const val DEFAULT_PROP_HYPEROS_VERSION = "ro.mi.os.version.name"
    const val DEFAULT_PROP_RUST_ACTIVE = "rust.runtime_active"
    const val DEFAULT_PROP_RUST_VERSION = "rust.runtime_version"
    const val DEFAULT_HYOS_SPAWNER_PATH = "/system_ext/bin/hyos_spawner"

    suspend fun probe(
        context: Context,
        callerId: String,
        hostScopes: List<HostScopeSpec>,
        extraPackageNames: Set<String> = emptySet(),
        lsposedActive: Boolean = false,
        lsposedScopes: Set<String>? = null,
        hyperOsPropName: String = DEFAULT_PROP_HYPEROS_VERSION,
        rustActivePropName: String = DEFAULT_PROP_RUST_ACTIVE,
        rustVersionPropName: String = DEFAULT_PROP_RUST_VERSION,
        hyosSpawnerPath: String = DEFAULT_HYOS_SPAWNER_PATH
    ): RawEnvironmentProbeResult {
        val rootGranted = RootGateway.isRootGranted(callerId)

        val hyperOs = readPropWithRootFallback(callerId, rootGranted, hyperOsPropName) ?: "HyperOS"
        val rustActiveRaw = readPropWithRootFallback(callerId, rootGranted, rustActivePropName).orEmpty()
        val rustVersion = readPropWithRootFallback(callerId, rootGranted, rustVersionPropName).orEmpty()
        val rustRuntimeActive = rustActiveRaw == "1" || rustActiveRaw.equals("true", ignoreCase = true)
        val hyosSpawnerPresent = runCatching { File(hyosSpawnerPath).exists() }.getOrDefault(false)

        val rawHealth = if (rootGranted) {
            val scanRes = RootGateway.dispatch(RootAction.ScanHealthFiles, callerId)
            if (scanRes.isSuccess || scanRes.stdout.isNotEmpty()) {
                parseRawHealthLines(scanRes.stdout)
            } else {
                emptyMap()
            }
        } else {
            emptyMap()
        }

        val pm = context.packageManager
        val targetPackages = buildSet {
            hostScopes.forEach { scope ->
                if (!scope.isSystemServer) {
                    add(scope.packageName)
                }
            }
            addAll(extraPackageNames)
        }
        val versions = buildMap {
            for (pkg in targetPackages) {
                val ver = getVersionLabel(pm, pkg)
                if (ver.isNotEmpty()) {
                    put(pkg, ver)
                }
            }
        }

        return RawEnvironmentProbeResult(
            androidVersion = Build.VERSION.RELEASE.orEmpty(),
            sdkInt = Build.VERSION.SDK_INT,
            hyperOsVersion = hyperOs,
            kernelSuRootGranted = rootGranted,
            lsposedActive = lsposedActive,
            rustRuntimeActive = rustRuntimeActive,
            rustRuntimeVersion = rustVersion,
            hyosSpawnerPresent = hyosSpawnerPresent,
            installedPackageVersions = versions,
            lsposedScopes = lsposedScopes,
            rawHealthJsonByKey = rawHealth
        )
    }

    internal fun parseRawHealthLines(lines: List<String>): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (line in lines) {
            val eqIdx = line.indexOf('=')
            if (eqIdx <= 0) continue
            val key = line.substring(0, eqIdx).trim()
            val payload = line.substring(eqIdx + 1).trim()
            if (key.isNotEmpty() && payload.isNotEmpty()) {
                out[key] = payload
            }
        }
        return out
    }

    private suspend fun readPropWithRootFallback(
        callerId: String,
        rootGranted: Boolean,
        propName: String
    ): String? {
        val direct = readSystemProp(propName)
        if (direct != null) return direct
        if (!rootGranted) return null
        return RootGateway.dispatch(
            RootAction.ReadWhitelistedProp(propName),
            callerId
        ).stdout.firstOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun readSystemProp(key: String): String? {
        return runCatching {
            val proc = ProcessBuilder("getprop", key).redirectErrorStream(true).start()
            val out = proc.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText().trim() }
            proc.waitFor()
            out.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun getVersionLabel(pm: PackageManager, pkg: String): String {
        return runCatching {
            val info = pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0L))
            val code = info.longVersionCode
            val name = info.versionName.orEmpty()
            if (name.isNotBlank()) "$name ($code)" else code.toString()
        }.getOrDefault("")
    }
}
