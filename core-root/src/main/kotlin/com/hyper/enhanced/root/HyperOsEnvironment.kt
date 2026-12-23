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
    val deskClockVersion: String = ""
)

object HyperOsEnvironment {

    const val PKG_XIAOAI = "com.miui.voiceassist"
    const val PKG_CALENDAR = "com.android.calendar"
    const val PKG_DESKCLOCK = "com.android.deskclock"

    suspend fun probe(context: Context, lsposedActive: Boolean): EnvironmentStatus {
        val rootGranted = RootShell.isRootGranted()
        val hyperOs = readSystemProp("ro.mi.os.version.name")
            ?: if (rootGranted) {
                RootShell.exec("getprop ro.mi.os.version.name").stdout.firstOrNull()?.takeIf { it.isNotBlank() }
            } else {
                null
            }
            ?: "HyperOS"
        val pm = context.packageManager
        val xiaoAiVer = getVersionLabel(pm, PKG_XIAOAI)
        val calVer = getVersionLabel(pm, PKG_CALENDAR)
        val clockVer = getVersionLabel(pm, PKG_DESKCLOCK)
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
            deskClockVersion = clockVer
        )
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
