package com.simguard.app

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.simguard.app.domain.SimInfoUi
import com.simguard.app.telecom.DualSimMonitorService
import com.simguard.app.ui.SimGuardScreen
import com.simguard.app.ui.theme.SimGuardTheme

class MainActivity : ComponentActivity() {

    private lateinit var app: SimGuardApp

    private var detectedSims by mutableStateOf<List<SimInfoUi>>(emptyList())
    private var hasCallScreeningRole by mutableStateOf(false)
    private var hasRequiredPermissions by mutableStateOf(false)

    private val roleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        refreshSystemState()
    }

    private val permissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshSystemState()
        syncMonitorService()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        app = application as SimGuardApp
        refreshSystemState()
        syncMonitorService()

        setContent {
            SimGuardTheme {
                val simRules by app.repository.simRules.collectAsState()
                val numberRules by app.repository.numberRules.collectAsState()
                val callHistory by app.repository.callHistory.collectAsState()
                val masterEnabled by app.repository.masterEnabled.collectAsState()
                val notifyOnBlocked by app.repository.notifyOnBlocked.collectAsState()
                val dualSimFallbackEnabled by app.repository.dualSimFallbackEnabled.collectAsState()
                val isMonitorRunning by app.callStateCoordinator.isMonitorRunning.collectAsState()

                SimGuardScreen(
                    sims = detectedSims,
                    simRules = simRules,
                    numberRules = numberRules,
                    callHistory = callHistory,
                    masterEnabled = masterEnabled,
                    notifyOnBlocked = notifyOnBlocked,
                    dualSimFallbackEnabled = dualSimFallbackEnabled,
                    isMonitorRunning = isMonitorRunning,
                    hasCallScreeningRole = hasCallScreeningRole,
                    hasRequiredPermissions = hasRequiredPermissions,
                    onRequestCallScreeningRole = { requestCallScreeningRole() },
                    onRequestPermissions = { requestAllPermissions() },
                    onRefreshSims = { refreshSystemState() },
                    onToggleMaster = { enabled ->
                        app.repository.setMasterEnabled(enabled)
                        syncMonitorService()
                    },
                    onToggleNotifyOnBlocked = { enabled ->
                        app.repository.setNotifyOnBlocked(enabled)
                    },
                    onToggleDualSimFallback = { enabled ->
                        app.repository.setDualSimFallbackEnabled(enabled)
                        syncMonitorService()
                    },
                    onUpdateSimRule = { updatedRule ->
                        app.repository.updateSimRule(updatedRule)
                        // Refresh notification summary if monitor service is active
                        if (app.callStateCoordinator.isMonitorRunning.value) {
                            DualSimMonitorService.start(this)
                        }
                    },
                    onAddNumberRule = { number, label, type, subId ->
                        app.repository.addNumberRule(number, label, type, subId)
                    },
                    onRemoveNumberRule = { id ->
                        app.repository.removeNumberRule(id)
                    },
                    onClearHistory = {
                        app.repository.clearCallHistory()
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshSystemState()
    }

    private fun requiredPermissions(): Array<String> {
        val perms = mutableListOf(
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.ANSWER_PHONE_CALLS,
            Manifest.permission.READ_CALL_LOG
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        return perms.toTypedArray()
    }

    private fun refreshSystemState() {
        val roleManager = getSystemService(Context.ROLE_SERVICE) as RoleManager
        hasCallScreeningRole = roleManager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)

        val corePermissions = listOf(
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.ANSWER_PHONE_CALLS
        )
        hasRequiredPermissions = corePermissions.all { perm ->
            ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED
        }

        val sims = app.simInspector.getActiveSims()
        app.repository.ensureDefaultRulesForSims(sims)
        detectedSims = sims
    }

    private fun requestCallScreeningRole() {
        val roleManager = getSystemService(Context.ROLE_SERVICE) as RoleManager
        if (roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
            val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
            roleLauncher.launch(intent)
        }
    }

    private fun requestAllPermissions() {
        permissionsLauncher.launch(requiredPermissions())
    }

    private fun syncMonitorService() {
        val shouldRun = app.repository.masterEnabled.value &&
            app.repository.dualSimFallbackEnabled.value &&
            app.simInspector.hasPhoneStatePermission()

        if (shouldRun) {
            DualSimMonitorService.start(this)
        } else {
            DualSimMonitorService.stop(this)
        }
    }
}
