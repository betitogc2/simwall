package com.simguard.app.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.simguard.app.data.SimGuardRepository

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_LOCKED_BOOT_COMPLETED) {
            val repo = SimGuardRepository(context)
            if (repo.masterEnabled.value && repo.dualSimFallbackEnabled.value) {
                DualSimMonitorService.start(context)
            }
        }
    }
}
