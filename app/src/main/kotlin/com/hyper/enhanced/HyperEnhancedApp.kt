package com.hyper.enhanced

import android.app.Application
import com.hyper.enhanced.reminder.ClassReminderScheduler
import com.hyper.enhanced.reminder.ReminderNotifier
import com.hyper.enhanced.root.RootShell
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class HyperEnhancedApp : Application() {

    override fun onCreate() {
        super.onCreate()
        RootShell.init()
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
                    _lsposedScopes.value = runCatching { service.scope.toSet() }.getOrDefault(emptySet())
                }

                override fun onServiceDied(service: XposedService) {
                    boundService = null
                    _lsposedActive.value = false
                    _lsposedFramework.value = ""
                    _lsposedScopes.value = emptySet()
                }
            })
        }
    }

    companion object {
        val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        @Volatile
        private var boundService: XposedService? = null

        private val _lsposedActive = MutableStateFlow(false)
        val lsposedActive: StateFlow<Boolean> = _lsposedActive

        private val _lsposedFramework = MutableStateFlow("")
        val lsposedFramework: StateFlow<String> = _lsposedFramework

        private val _lsposedScopes = MutableStateFlow<Set<String>>(emptySet())
        val lsposedScopes: StateFlow<Set<String>> = _lsposedScopes

        fun refreshLsposedScopes(): Set<String> {
            val svc = boundService ?: return _lsposedScopes.value
            val latest = runCatching { svc.scope.toSet() }.getOrDefault(_lsposedScopes.value)
            _lsposedScopes.value = latest
            return latest
        }
    }
}
