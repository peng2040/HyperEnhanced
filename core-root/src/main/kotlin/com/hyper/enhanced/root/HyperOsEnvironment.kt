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
    val calendarInstalled: Boolean
)

object HyperOsEnvironment {

    const val PKG_XIAOAI = "com.miui.voiceassist"
    const val PKG_CALENDAR = "com.android.calendar"

    suspend fun probe(context: Context, lsposedActive: Boolean): EnvironmentStatus {
        val rootGranted = RootShell.isRootGranted()
        val hyperOs = if (rootGranted) {
            RootShell.exec("getprop ro.mi.os.version.name").stdout.firstOrNull()?.takeIf { it.isNotBlank() }
                ?: "HyperOS"
        } else {
            "HyperOS"
        }
        val pm = context.packageManager
        return EnvironmentStatus(
            androidVersion = Build.VERSION.RELEASE ?: "",
            sdkInt = Build.VERSION.SDK_INT,
            hyperOsVersion = hyperOs,
            kernelSuRootGranted = rootGranted,
            lsposedActive = lsposedActive,
            xiaoAiInstalled = isInstalled(pm, PKG_XIAOAI),
            calendarInstalled = isInstalled(pm, PKG_CALENDAR)
        )
    }

    private fun isInstalled(pm: PackageManager, pkg: String): Boolean {
        return runCatching {
            pm.getPackageInfo(pkg, 0)
            true
        }.getOrDefault(false)
    }
}
