package com.hyper.enhanced

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.res.Configuration
import com.hyper.enhanced.reminder.ClassReminderScheduler
import com.hyper.enhanced.reminder.ReminderNotifier
import com.hyper.enhanced.root.RootRouter
import com.hyper.enhanced.ui.clearAppIconMemoryCache
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HyperEnhancedApp : Application() {

    override fun onCreate() {
        super.onCreate()
        RootRouter.init()
        appScope.launch {
            ReminderNotifier.ensureChannel(this@HyperEnhancedApp)
            ClassReminderScheduler.rescheduleNext(this@HyperEnhancedApp)
        }

        runCatching {
            XposedServiceHelper.registerListener(object : XposedServiceHelper.OnServiceListener {
                override fun onServiceBind(service: XposedService) {
                    boundService = service
                    _lsposedActive.value = true
                    _lsposedFramework.value = "${service.frameworkName} ${service.frameworkVersion}"
                    _lsposedScopes.value = runCatching { service.scope.toSet() }.getOrNull()
                }

                override fun onServiceDied(service: XposedService) {
                    boundService = null
                    _lsposedActive.value = false
                    _lsposedFramework.value = ""
                    _lsposedScopes.value = null
                }
            })
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            clearAppIconMemoryCache()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        clearAppIconMemoryCache()
    }

    companion object {
        val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        @Volatile
        private var boundService: XposedService? = null

        private val _lsposedActive = MutableStateFlow(false)
        val lsposedActive: StateFlow<Boolean> = _lsposedActive

        private val _lsposedFramework = MutableStateFlow("")
        val lsposedFramework: StateFlow<String> = _lsposedFramework

        private val _lsposedScopes = MutableStateFlow<Set<String>?>(null)
        val lsposedScopes: StateFlow<Set<String>?> = _lsposedScopes

        suspend fun refreshLsposedScopes(): Set<String>? = withContext(Dispatchers.IO) {
            val svc = boundService ?: return@withContext null
            val latest = runCatching { svc.scope.toSet() }.getOrNull()
            _lsposedScopes.value = latest
            latest
        }
    }
}
