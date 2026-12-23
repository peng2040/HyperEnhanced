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
                    _lsposedActive.value = true
                    _lsposedFramework.value = "${service.frameworkName} ${service.frameworkVersion}"
                }

                override fun onServiceDied(service: XposedService) {
                    _lsposedActive.value = false
                    _lsposedFramework.value = ""
                }
            })
        }
    }

    companion object {
        val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        private val _lsposedActive = MutableStateFlow(false)
        val lsposedActive: StateFlow<Boolean> = _lsposedActive

        private val _lsposedFramework = MutableStateFlow("")
        val lsposedFramework: StateFlow<String> = _lsposedFramework
    }
}
