package com.hyper.enhanced

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hyper.enhanced.data.HyperEnhancedRepository
import com.hyper.enhanced.root.EnvironmentStatus
import com.hyper.enhanced.ui.HyperEnhancedRoot
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        window.isStatusBarContrastEnforced = false
        window.isNavigationBarContrastEnforced = false
        val repo = HyperEnhancedRepository(applicationContext)

        setContent {
            val scope = rememberCoroutineScope()
            val lsposedActive by HyperEnhancedApp.lsposedActive.collectAsStateWithLifecycle()
            val lsposedFramework by HyperEnhancedApp.lsposedFramework.collectAsStateWithLifecycle()

            var env by remember { mutableStateOf<EnvironmentStatus?>(null) }
            var prefs by remember { mutableStateOf(repo.loadPreferences()) }

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { results ->
                val granted = results.values.count { it }
                Toast.makeText(
                    this@MainActivity,
                    "已授予 $granted/${results.size} 项系统权限",
                    Toast.LENGTH_SHORT
                ).show()
            }

            fun requestMissingStandardPermissions() {
                val needed = listOf(
                    Manifest.permission.READ_CALENDAR,
                    Manifest.permission.WRITE_CALENDAR,
                    Manifest.permission.POST_NOTIFICATIONS
                ).filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
                if (needed.isNotEmpty()) {
                    permissionLauncher.launch(needed.toTypedArray())
                } else {
                    Toast.makeText(this@MainActivity, "日历与通知权限已全部授予", Toast.LENGTH_SHORT).show()
                }
            }

            LaunchedEffect(lsposedActive) {
                env = repo.probeEnvironment(lsposedActive)
                repo.syncHookConfigToHosts(prefs)
            }

            HyperEnhancedRoot(
                env = env,
                lsposedFramework = lsposedFramework,
                prefs = prefs,
                onRefreshEnv = {
                    scope.launch {
                        env = repo.probeEnvironment(lsposedActive)
                        repo.syncHookConfigToHosts(prefs)
                    }
                },
                onGrantPermissionsRoot = {
                    scope.launch {
                        val ok = repo.grantAllPermissionsViaRoot()
                        if (ok) {
                            Toast.makeText(
                                this@MainActivity,
                                "已通过 KernelSU 补齐日历 / 通知 / 精准闹钟权限",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            requestMissingStandardPermissions()
                        }
                        env = repo.probeEnvironment(lsposedActive)
                    }
                },
                onUpdatePrefs = { updated ->
                    prefs = updated
                    repo.savePreferences(updated)
                    scope.launch {
                        repo.syncHookConfigToHosts(updated)
                    }
                },
                onRestartHostApp = { pkg, appName ->
                    scope.launch {
                        val ok = repo.restartHostPackage(pkg)
                        val msg = if (ok) "已重启$appName，设置已生效" else "未获取 Root 权限，请手动重启$appName"
                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }
    }
}
