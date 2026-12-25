package com.hyper.enhanced.root

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONObject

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
    val miuiHomeVersion: String = "",
    val securityCenterVersion: String = "",
    val scannerVersion: String = "",
    val standaloneHyperPasskeyInstalled: Boolean = false,
    val standaloneHyperPasskeyVersion: String = "",
    val standaloneSuperLyricInstalled: Boolean = false,
    val standaloneSuperLyricVersion: String = "",
    val standaloneHyperHelperInstalled: Boolean = false,
    val standaloneHyperHelperVersion: String = "",
    val fanqieInstalled: Boolean = false,
    val fanqieVersion: String = "",
    val standaloneFanqieHookInstalled: Boolean = false,
    val standaloneFanqieHookVersion: String = "",
    val installedSuperLyricMusicVersions: Map<String, String> = emptyMap(),
    val lsposedScopes: Set<String>? = null,
    val scopeHookHealth: Map<String, Boolean> = emptyMap(),
    val scopeHookPartial: Map<String, Boolean> = emptyMap(),
    val scopeHookErrors: Map<String, String> = emptyMap()
)

private data class ScopeHealthSnapshot(
    val health: Map<String, Boolean> = emptyMap(),
    val partial: Map<String, Boolean> = emptyMap(),
    val errors: Map<String, String> = emptyMap()
)

object HyperOsEnvironment {

    const val PKG_XIAOAI = "com.miui.voiceassist"
    const val PKG_CALENDAR = "com.android.calendar"
    const val PKG_DESKCLOCK = "com.android.deskclock"
    const val PKG_SYSTEM = "system"
    const val PKG_SYSTEMUI = "com.android.systemui"
    const val PKG_MIUI_HOME = "com.miui.home"
    const val PKG_SETTINGS = "com.android.settings"
    const val PKG_SECURITY_CENTER = "com.miui.securitycenter"
    const val PKG_XIAOMI_SCANNER = "com.xiaomi.scanner"
    const val PKG_PASSKEY_STANDALONE = "io.github.howard20181.hyperpasskey"
    const val KEY_PASSKEY_GROUP = "feature_passkey_group"
    const val PKG_SUPERLYRIC_STANDALONE = "com.hchen.superlyric"
    const val PKG_HYPERHELPER_STANDALONE = "dev.lackluster.mihelper"
    const val PKG_FANQIE = "com.dragon.read"
    const val PKG_FANQIE_STANDALONE = "dev.operit.fanqiehook"
    const val KEY_SUPERLYRIC_GROUP = "feature_superlyric_group"
    const val KEY_SUPERLYRIC_SYSTEM_HEALTH = "superlyric:system"
    const val KEY_SYSTEM_MEDIA_VOLUME_HEALTH = "system:media_volume"
    const val KEY_SYSTEMUI_MEDIA_VOLUME_HEALTH = "systemui:media_volume"
    const val KEY_SETTINGS_HEALTH = "settings:google"
    const val KEY_SECURITY_CENTER_TRAFFIC_HEALTH = "securitycenter:traffic"
    val SUPERLYRIC_MUSIC_PACKAGES: List<String> = listOf(
        "com.apple.android.music",
        "cn.wenyu.bodian",
        "com.kugou.android",
        "com.kugou.android.lite",
        "cn.kuwo.player",
        "cn.kuwo.kwmusiccar",
        "cmccwm.mobilemusic",
        "com.miui.player",
        "com.netease.cloudmusic",
        "com.maxmpz.audioplayer",
        "com.tencent.qqmusic",
        "com.salt.music",
        "com.luna.music",
        "com.spotify.music"
    )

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
        val healthSnapshot = if (rootGranted) {
            readScopeHookHealth()
        } else {
            ScopeHealthSnapshot()
        }
        val pm = context.packageManager
        val xiaoAiVer = getVersionLabel(pm, PKG_XIAOAI)
        val calVer = getVersionLabel(pm, PKG_CALENDAR)
        val clockVer = getVersionLabel(pm, PKG_DESKCLOCK)
        val settingsVer = getVersionLabel(pm, PKG_SETTINGS)
        val miuiHomeVer = getVersionLabel(pm, PKG_MIUI_HOME)
        val securityVer = getVersionLabel(pm, PKG_SECURITY_CENTER)
        val scannerVer = getVersionLabel(pm, PKG_XIAOMI_SCANNER)
        val standalonePasskeyVer = getVersionLabel(pm, PKG_PASSKEY_STANDALONE)
        val standaloneSuperLyricVer = getVersionLabel(pm, PKG_SUPERLYRIC_STANDALONE)
        val standaloneHyperHelperVer = getVersionLabel(pm, PKG_HYPERHELPER_STANDALONE)
        val fanqieVer = getVersionLabel(pm, PKG_FANQIE)
        val standaloneFanqieVer = getVersionLabel(pm, PKG_FANQIE_STANDALONE)
        val installedMusicVersions = buildMap {
            for (pkg in SUPERLYRIC_MUSIC_PACKAGES) {
                val ver = getVersionLabel(pm, pkg)
                if (ver.isNotEmpty()) put(pkg, ver)
            }
        }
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
            miuiHomeVersion = miuiHomeVer,
            securityCenterVersion = securityVer,
            scannerVersion = scannerVer,
            standaloneHyperPasskeyInstalled = standalonePasskeyVer.isNotEmpty(),
            standaloneHyperPasskeyVersion = standalonePasskeyVer,
            standaloneSuperLyricInstalled = standaloneSuperLyricVer.isNotEmpty(),
            standaloneSuperLyricVersion = standaloneSuperLyricVer,
            standaloneHyperHelperInstalled = standaloneHyperHelperVer.isNotEmpty(),
            standaloneHyperHelperVersion = standaloneHyperHelperVer,
            fanqieInstalled = fanqieVer.isNotEmpty(),
            fanqieVersion = fanqieVer,
            standaloneFanqieHookInstalled = standaloneFanqieVer.isNotEmpty(),
            standaloneFanqieHookVersion = standaloneFanqieVer,
            installedSuperLyricMusicVersions = installedMusicVersions,
            lsposedScopes = lsposedScopes,
            scopeHookHealth = healthSnapshot.health,
            scopeHookPartial = healthSnapshot.partial,
            scopeHookErrors = healthSnapshot.errors
        )
    }

    private suspend fun readScopeHookHealth(): ScopeHealthSnapshot {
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
            "if [ -r \"/data/user_de/0/com.miui.home/files/hyper_enhanced_hook_status.json\" ]; then",
            "  read_status \"$PKG_MIUI_HOME\" \"/data/user_de/0/com.miui.home/files/hyper_enhanced_hook_status.json\"",
            "else",
            "  read_status \"$PKG_MIUI_HOME\" \"/data/data/com.miui.home/files/hyper_enhanced_hook_status.json\"",
            "fi",
            "read_status \"com.xiaomi.scanner\" \"/data/data/com.xiaomi.scanner/files/hyper_enhanced_hook_status.json\"",
            "if [ -r \"/data/user_de/0/com.android.settings/files/hyper_enhanced_settings_status.json\" ]; then",
            "  read_status \"$KEY_SETTINGS_HEALTH\" \"/data/user_de/0/com.android.settings/files/hyper_enhanced_settings_status.json\"",
            "else",
            "  read_status \"$KEY_SETTINGS_HEALTH\" \"/data/data/com.android.settings/files/hyper_enhanced_settings_status.json\"",
            "fi",
            "if [ -r \"/data/user_de/0/com.miui.securitycenter/files/hyper_enhanced_sec_traffic_status.json\" ]; then",
            "  read_status \"$KEY_SECURITY_CENTER_TRAFFIC_HEALTH\" \"/data/user_de/0/com.miui.securitycenter/files/hyper_enhanced_sec_traffic_status.json\"",
            "else",
            "  read_status \"$KEY_SECURITY_CENTER_TRAFFIC_HEALTH\" \"/data/data/com.miui.securitycenter/files/hyper_enhanced_sec_traffic_status.json\"",
            "fi",
            "read_status \"$KEY_SUPERLYRIC_SYSTEM_HEALTH\" \"/data/system/hyper_enhanced/superlyric_status.json\"",
            "read_status \"$KEY_SYSTEM_MEDIA_VOLUME_HEALTH\" \"/data/system/hyper_enhanced/media_volume_steps_status.json\"",
            "if [ -r \"/data/user_de/0/com.android.systemui/files/hyper_enhanced_media_volume_status.json\" ]; then",
            "  read_status \"$KEY_SYSTEMUI_MEDIA_VOLUME_HEALTH\" \"/data/user_de/0/com.android.systemui/files/hyper_enhanced_media_volume_status.json\"",
            "else",
            "  read_status \"$KEY_SYSTEMUI_MEDIA_VOLUME_HEALTH\" \"/data/data/com.android.systemui/files/hyper_enhanced_media_volume_status.json\"",
            "fi",
            "read_status \"com.dragon.read\" \"/data/data/com.dragon.read/files/hyper_enhanced_hook_status.json\"",
            *SUPERLYRIC_MUSIC_PACKAGES.map { pkg ->
                "read_status \"$pkg\" \"/data/data/$pkg/files/hyper_enhanced_hook_status.json\""
            }.toTypedArray()
        ).joinToString("\n")
        val res = RootShell.exec(script)
        if (!res.isSuccess && res.stdout.isEmpty()) return ScopeHealthSnapshot()
        val okRegex = Regex(""""ok"\s*:\s*(true|false)""")
        val healthOut = LinkedHashMap<String, Boolean>()
        val partialOut = LinkedHashMap<String, Boolean>()
        val errorOut = LinkedHashMap<String, String>()
        for (line in res.stdout) {
            val eqIdx = line.indexOf('=')
            if (eqIdx <= 0) continue
            val key = line.substring(0, eqIdx).trim()
            val payload = line.substring(eqIdx + 1).trim()
            val parsedJson = runCatching { JSONObject(payload) }.getOrNull()
            if (parsedJson != null && parsedJson.has("ok")) {
                val ok = parsedJson.optBoolean("ok", true)
                val isPartial = parsedJson.optBoolean("partial", false)
                healthOut[key] = ok
                if (isPartial) {
                    partialOut[key] = true
                }
                if (!ok || isPartial) {
                    val err = parsedJson.optString("error").trim()
                    if (err.isNotEmpty()) {
                        errorOut[key] = err
                    }
                }
            } else {
                val m = okRegex.find(payload) ?: continue
                healthOut[key] = m.groupValues[1].toBooleanStrict()
            }
        }
        return ScopeHealthSnapshot(healthOut, partialOut, errorOut)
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
