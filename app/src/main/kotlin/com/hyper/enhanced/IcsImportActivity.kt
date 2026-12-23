package com.hyper.enhanced

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.hyper.enhanced.data.CombinedImportReport
import com.hyper.enhanced.data.HyperEnhancedRepository
import com.hyper.enhanced.ics.CourseScheduleModel
import com.hyper.enhanced.ui.ImportPreviewScreen
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

class IcsImportActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        window.isStatusBarContrastEnforced = false
        window.isNavigationBarContrastEnforced = false
        val incomingUri = extractIncomingUri(intent)
        if (incomingUri == null) {
            Toast.makeText(this, "未收到有效的 .ics 文件", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val repo = HyperEnhancedRepository(applicationContext)

        setContent {
            val themeController = remember { ThemeController(ColorSchemeMode.MonetSystem) }
            val scope = rememberCoroutineScope()
            val prefs = remember { repo.loadPreferences() }
            var schedule by remember { mutableStateOf<CourseScheduleModel?>(null) }
            var errorMsg by remember { mutableStateOf<String?>(null) }
            var importing by remember { mutableStateOf(false) }
            var report by remember { mutableStateOf<CombinedImportReport?>(null) }
            var pendingActionAfterPermission by remember { mutableStateOf<(() -> Unit)?>(null) }

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { results ->
                val granted = results.values.count { it }
                Toast.makeText(
                    this@IcsImportActivity,
                    "已授予 $granted/${results.size} 项系统权限",
                    Toast.LENGTH_SHORT
                ).show()
                val action = pendingActionAfterPermission
                pendingActionAfterPermission = null
                action?.invoke()
            }

            fun ensurePermissionsThen(
                needCalendar: Boolean,
                needNotifications: Boolean,
                onReady: () -> Unit
            ) {
                val needed = buildList {
                    if (needCalendar) {
                        add(Manifest.permission.READ_CALENDAR)
                        add(Manifest.permission.WRITE_CALENDAR)
                    }
                    if (needNotifications) {
                        add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
                if (needed.isEmpty()) {
                    onReady()
                    return
                }
                scope.launch {
                    val rootOk = repo.grantAllPermissionsViaRoot()
                    if (rootOk) {
                        onReady()
                    } else {
                        pendingActionAfterPermission = onReady
                        permissionLauncher.launch(needed.toTypedArray())
                    }
                }
            }

            LaunchedEffect(incomingUri) {
                repo.parseUri(incomingUri)
                    .onSuccess { schedule = it }
                    .onFailure { errorMsg = it.message ?: "无法解析 .ics 文件" }
            }

            MiuixTheme(controller = themeController) {
                val parsed = schedule
                when {
                    parsed != null -> {
                        ImportPreviewScreen(
                            schedule = parsed,
                            initialPrefs = prefs,
                            importing = importing,
                            report = report,
                            onBack = { finish() },
                            onConfirmImport = { toCal, toXiaoAi, enableRem, leadMin, dedup ->
                                ensurePermissionsThen(
                                    needCalendar = toCal,
                                    needNotifications = enableRem
                                ) {
                                    importing = true
                                    scope.launch {
                                        report = repo.executeImport(
                                            schedule = parsed,
                                            toCalendar = toCal,
                                            toXiaoAi = toXiaoAi,
                                            enableReminder = enableRem,
                                            leadMinutes = leadMin,
                                            dedupMode = dedup
                                        )
                                        importing = false
                                        Toast.makeText(
                                            this@IcsImportActivity,
                                            "导入已完成",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }
                        )
                    }
                    errorMsg != null -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(text = "解析失败：$errorMsg")
                        }
                    }
                    else -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(text = "正在解析 .ics 课表...")
                        }
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun extractIncomingUri(intent: Intent?): Uri? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                } ?: intent.data
            }
            else -> intent.data
        }
    }
}
