package com.hyper.enhanced

import android.app.Application
import com.hyper.enhanced.reminder.ClassReminderScheduler
import com.hyper.enhanced.reminder.ReminderNotifier
import com.hyper.enhanced.root.RootShell
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class HyperEnhancedApp : Application() {

    override fun onCreate() {
        super.onCreate()
        RootShell.init()
        ReminderNotifier.ensureChannel(this)
        ClassReminderScheduler.rescheduleNext(this)

        runCatching {
            XposedServiceHelper.registerListener(object : XposedServiceHelper.OnServiceListener {
                override fun onServiceBind(service: XposedService) {
                    _lsposedActive.value = true
                    _lsposedFramework.value = "${service.frameworkName} ${service.frameworkVersion}"
                }

                override fun onServiceDied(service: XposedService) {
                    _lsposedActive.value = false
                }
            })
        }
    }

    companion object {
        private val _lsposedActive = MutableStateFlow(false)
        val lsposedActive: StateFlow<Boolean> = _lsposedActive

        private val _lsposedFramework = MutableStateFlow("")
        val lsposedFramework: StateFlow<String> = _lsposedFramework
    }
}
