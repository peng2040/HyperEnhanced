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
    val contactsVersion: String = "",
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
    val scopeHookErrors: Map<String, String> = emptyMap(),
    val hyperOsRustRuntimeActive: Boolean = false,
    val hyperOsRustRuntimeVersion: String = "",
    val hyosSpawnerPresent: Boolean = false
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
    const val PKG_CONTACTS = "com.android.contacts"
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
    const val KEY_CONTACTS_OFFLINE_HEALTH = "contacts:offline"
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
        val rootGranted = RootRouter.isRootGranted(RootCaller.APP_ENVIRONMENT)
        val hyperOs = readSystemProp("ro.mi.os.version.name")
            ?: if (rootGranted) {
                RootRouter.dispatch(
                    RootAction.ReadWhitelistedProp("ro.mi.os.version.name"),
                    RootCaller.APP_ENVIRONMENT
                ).stdout.firstOrNull()?.takeIf { it.isNotBlank() }
            } else {
                null
            }
            ?: "HyperOS"
        val rustActiveRaw = readSystemProp("rust.runtime_active")
            ?: if (rootGranted) {
                RootRouter.dispatch(
                    RootAction.ReadWhitelistedProp("rust.runtime_active"),
                    RootCaller.APP_ENVIRONMENT
                ).stdout.firstOrNull()?.takeIf { it.isNotBlank() }
            } else {
                null
            }
            ?: ""
        val rustVersion = readSystemProp("rust.runtime_version")
            ?: if (rootGranted) {
                RootRouter.dispatch(
                    RootAction.ReadWhitelistedProp("rust.runtime_version"),
                    RootCaller.APP_ENVIRONMENT
                ).stdout.firstOrNull()?.takeIf { it.isNotBlank() }
            } else {
                null
            }
            ?: ""
        val hyosSpawnerExists = runCatching {
            java.io.File("/system_ext/bin/hyos_spawner").exists()
        }.getOrDefault(false)
        val rustRuntimeActive = rustActiveRaw == "1" || rustActiveRaw.equals("true", ignoreCase = true)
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
        val contactsVer = getVersionLabel(pm, PKG_CONTACTS)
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
            contactsVersion = contactsVer,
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
            scopeHookErrors = healthSnapshot.errors,
            hyperOsRustRuntimeActive = rustRuntimeActive,
            hyperOsRustRuntimeVersion = rustVersion,
            hyosSpawnerPresent = hyosSpawnerExists
        )
    }

    private suspend fun readScopeHookHealth(): ScopeHealthSnapshot {
        val res = RootRouter.dispatch(
            RootAction.ReadScopeHookHealth,
            RootCaller.APP_ENVIRONMENT
        )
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
