package com.hyper.enhanced.root

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

data class EnvironmentStatus(
    val androidVersion: String,
    val sdkInt: Int,
    val hyperOsVersion: String,
    val kernelSuRootGranted: Boolean,
    val lsposedActive: Boolean,
    val xiaoAiInstalled: Boolean,
    val calendarInstalled: Boolean,
    val deskClockInstalled: Boolean = false,
    val xiaoAiVersion: String = "",
    val calendarVersion: String = "",
    val deskClockVersion: String = "",
    val settingsVersion: String = "",
    val securityCenterVersion: String = "",
    val scannerVersion: String = "",
    val standaloneHyperPasskeyInstalled: Boolean = false,
    val standaloneHyperPasskeyVersion: String = "",
    val lsposedScopes: Set<String>? = null,
    val scopeHookHealth: Map<String, Boolean> = emptyMap()
)

object HyperOsEnvironment {

    const val PKG_XIAOAI = "com.miui.voiceassist"
    const val PKG_CALENDAR = "com.android.calendar"
    const val PKG_DESKCLOCK = "com.android.deskclock"
    const val PKG_SYSTEM = "system"
    const val PKG_SETTINGS = "com.android.settings"
    const val PKG_SECURITY_CENTER = "com.miui.securitycenter"
    const val PKG_XIAOMI_SCANNER = "com.xiaomi.scanner"
    const val PKG_PASSKEY_STANDALONE = "io.github.howard20181.hyperpasskey"
    const val KEY_PASSKEY_GROUP = "feature_passkey_group"

    suspend fun probe(
        context: Context,
        lsposedActive: Boolean,
        lsposedScopes: Set<String>? = null
    ): EnvironmentStatus {
        val rootGranted = RootShell.isRootGranted()
        val hyperOs = readSystemProp("ro.mi.os.version.name")
            ?: if (rootGranted) {
                RootShell.exec("getprop ro.mi.os.version.name").stdout.firstOrNull()?.takeIf { it.isNotBlank() }
            } else {
                null
            }
            ?: "HyperOS"
        val hookHealth = if (rootGranted) readScopeHookHealth() else emptyMap()
        val pm = context.packageManager
        val xiaoAiVer = getVersionLabel(pm, PKG_XIAOAI)
        val calVer = getVersionLabel(pm, PKG_CALENDAR)
        val clockVer = getVersionLabel(pm, PKG_DESKCLOCK)
        val settingsVer = getVersionLabel(pm, PKG_SETTINGS)
        val securityVer = getVersionLabel(pm, PKG_SECURITY_CENTER)
        val scannerVer = getVersionLabel(pm, PKG_XIAOMI_SCANNER)
        val standalonePasskeyVer = getVersionLabel(pm, PKG_PASSKEY_STANDALONE)
        return EnvironmentStatus(
            androidVersion = Build.VERSION.RELEASE ?: "",
            sdkInt = Build.VERSION.SDK_INT,
            hyperOsVersion = hyperOs,
            kernelSuRootGranted = rootGranted,
            lsposedActive = lsposedActive,
            xiaoAiInstalled = xiaoAiVer.isNotEmpty(),
            calendarInstalled = calVer.isNotEmpty(),
            deskClockInstalled = clockVer.isNotEmpty(),
            xiaoAiVersion = xiaoAiVer,
            calendarVersion = calVer,
            deskClockVersion = clockVer,
            settingsVersion = settingsVer,
            securityCenterVersion = securityVer,
            scannerVersion = scannerVer,
            standaloneHyperPasskeyInstalled = standalonePasskeyVer.isNotEmpty(),
            standaloneHyperPasskeyVersion = standalonePasskeyVer,
            lsposedScopes = lsposedScopes,
            scopeHookHealth = hookHealth
        )
    }

    private suspend fun readScopeHookHealth(): Map<String, Boolean> {
        val script = listOf(
            "read_status() {",
            "  key=\"\$1\"",
            "  p=\"\$2\"",
            "  if [ -r \"\$p\" ]; then",
            "    printf '%s=%s\\n' \"\$key\" \"\$(cat \"\$p\" 2>/dev/null | tr -d '\\r\\n')\"",
            "  fi",
            "}",
            "read_status \"system\" \"/data/system/hyper_enhanced/hook_status.json\"",
            "read_status \"com.android.calendar\" \"/data/data/com.android.calendar/files/hyper_enhanced_hook_status.json\"",
            "read_status \"com.miui.voiceassist\" \"/data/data/com.miui.voiceassist/files/hyper_enhanced_hook_status.json\"",
            "read_status \"com.android.deskclock\" \"/data/data/com.android.deskclock/files/hyper_enhanced_hook_status.json\"",
            "if [ -r \"/data/user_de/0/com.android.settings/files/hyper_enhanced_hook_status.json\" ]; then",
            "  read_status \"com.android.settings\" \"/data/user_de/0/com.android.settings/files/hyper_enhanced_hook_status.json\"",
            "else",
            "  read_status \"com.android.settings\" \"/data/data/com.android.settings/files/hyper_enhanced_hook_status.json\"",
            "fi",
            "if [ -r \"/data/user_de/0/com.miui.securitycenter/files/hyper_enhanced_hook_status.json\" ]; then",
            "  read_status \"com.miui.securitycenter\" \"/data/user_de/0/com.miui.securitycenter/files/hyper_enhanced_hook_status.json\"",
            "else",
            "  read_status \"com.miui.securitycenter\" \"/data/data/com.miui.securitycenter/files/hyper_enhanced_hook_status.json\"",
            "fi",
            "read_status \"com.xiaomi.scanner\" \"/data/data/com.xiaomi.scanner/files/hyper_enhanced_hook_status.json\""
        ).joinToString("\n")
        val res = RootShell.exec(script)
        if (!res.isSuccess && res.stdout.isEmpty()) return emptyMap()
        val okRegex = Regex(""""ok"\s*:\s*(true|false)""")
        val out = LinkedHashMap<String, Boolean>()
        for (line in res.stdout) {
            val eqIdx = line.indexOf('=')
            if (eqIdx <= 0) continue
            val key = line.substring(0, eqIdx).trim()
            val payload = line.substring(eqIdx + 1).trim()
            val m = okRegex.find(payload) ?: continue
            out[key] = m.groupValues[1].toBooleanStrict()
        }
        return out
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
            val info = pm.getPackageInfo(pkg, 0)
            val code = info.longVersionCode
            val name = info.versionName.orEmpty()
            if (name.isNotBlank()) "$name ($code)" else code.toString()
        }.getOrDefault("")
    }
}
