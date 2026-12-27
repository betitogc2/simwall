package com.simguard.app

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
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
import com.simguard.app.ui.fromContext
import com.simguard.app.ui.localizedTitle
import com.simguard.app.ui.theme.SimGuardTheme

class MainActivity : ComponentActivity() {

    private lateinit var app: SimGuardApp

    private var detectedSims by mutableStateOf<List<SimInfoUi>>(emptyList())
    private var hasCallScreeningRole by mutableStateOf(false)
    private var hasRequiredPermissions by mutableStateOf(false)
    private var isIgnoringBatteryOptimizations by mutableStateOf(true)
    private var isMonitorNotificationHidden by mutableStateOf(false)
    private var askedPermissionsOnce = false

    private val roleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        refreshSystemState()
    }

    private val permissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        refreshSystemState()
        syncMonitorService()
        val anyCoreDeniedPermanently = corePermissions().any { perm ->
            results[perm] == false &&
                ContextCompat.checkSelfPermission(this, perm) != PackageManager.PERMISSION_GRANTED &&
                !shouldShowRequestPermissionRationale(perm)
        }
        if (anyCoreDeniedPermanently && askedPermissionsOnce) {
            openAppDetailsSettings()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Automatic edge-to-edge adapts status & navigation bar icon contrast to light/dark system theme
        enableEdgeToEdge()
        // Allow our Material 3 NavigationBar surface color to extend cleanly behind the navigation bar
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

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
                val skipSystemCallLog by app.repository.skipSystemCallLog.collectAsState()
                val allowRecentDialed by app.repository.allowRecentDialed.collectAsState()
                val allowRepeatedCalls by app.repository.allowRepeatedCalls.collectAsState()
                val isMonitorRunning by app.callStateCoordinator.isMonitorRunning.collectAsState()

                SimGuardScreen(
                    sims = detectedSims,
                    simRules = simRules,
                    numberRules = numberRules,
                    callHistory = callHistory,
                    masterEnabled = masterEnabled,
                    notifyOnBlocked = notifyOnBlocked,
                    dualSimFallbackEnabled = dualSimFallbackEnabled,
                    skipSystemCallLog = skipSystemCallLog,
                    allowRecentDialed = allowRecentDialed,
                    allowRepeatedCalls = allowRepeatedCalls,
                    isMonitorRunning = isMonitorRunning,
                    isMonitorNotificationHidden = isMonitorNotificationHidden,
                    hasCallScreeningRole = hasCallScreeningRole,
                    hasRequiredPermissions = hasRequiredPermissions,
                    isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
                    onRequestCallScreeningRole = { requestCallScreeningRole() },
                    onRequestPermissions = { requestAllPermissions() },
                    onOpenBatterySettings = { openBatterySettings() },
                    onOpenMonitorNotificationSettings = { openMonitorNotificationSettings() },
                    onRefreshSims = { refreshSystemState() },
                    onToggleMaster = { enabled ->
                        app.repository.setMasterEnabled(enabled)
                        syncMonitorService()
                    },
                    onToggleNotifyOnBlocked = { enabled ->
                        app.repository.setNotifyOnBlocked(enabled)
                        if (!enabled) {
                            app.callStateCoordinator.cancelBlockedCallNotifications()
                        }
                    },
                    onToggleDualSimFallback = { enabled ->
                        app.repository.setDualSimFallbackEnabled(enabled)
                        syncMonitorService()
                    },
                    onToggleSkipSystemCallLog = { enabled ->
                        app.repository.setSkipSystemCallLog(enabled)
                    },
                    onToggleAllowRecentDialed = { enabled ->
                        app.repository.setAllowRecentDialed(enabled)
                    },
                    onToggleAllowRepeatedCalls = { enabled ->
                        app.repository.setAllowRepeatedCalls(enabled)
                    },
                    onUpdateSimRule = { updatedRule ->
                        app.repository.updateSimRule(updatedRule)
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
                    onRemoveHistoryEntry = { id ->
                        app.repository.removeCallHistoryEntry(id)
                    },
                    onClearHistory = {
                        app.repository.clearCallHistory()
                    },
                    onSimulateCall = { sim, rawNumber, isPrivate ->
                        val contactMatch = if (isPrivate) {
                            com.simguard.app.telecom.ContactMatch(false, null)
                        } else {
                            app.contactsLookupHelper.lookup(rawNumber)
                        }
                        val isRecentlyDialed = !isPrivate &&
                            app.repository.allowRecentDialed.value &&
                            app.callLogLookupHelper.wasDialedRecently(rawNumber)
                        val isRepeatedCall = !isPrivate &&
                            app.repository.allowRepeatedCalls.value &&
                            app.callLogLookupHelper.hasRecentIncomingAttempt(rawNumber, app.repository.callHistory.value)
                        val digits = com.simguard.app.domain.PhoneNumberMatcher.normalizeDigits(rawNumber)
                        val isEmergency = !isPrivate && digits in setOf("911", "112", "066", "065", "060")
                        val rule = app.repository.getOrCreateRule(sim)
                        val decision = com.simguard.app.domain.CallDecisionEngine.evaluate(
                            incomingNumber = if (isPrivate) null else rawNumber,
                            isPrivateNumber = isPrivate,
                            isInContacts = contactMatch.isContact,
                            subscriptionId = sim.subscriptionId,
                            simRule = rule,
                            numberRules = app.repository.numberRules.value,
                            isEmergency = isEmergency,
                            isRecentlyDialed = isRecentlyDialed,
                            isRepeatedCall = isRepeatedCall,
                            strings = com.simguard.app.domain.DecisionReasonStrings.fromContext(this)
                        )
                        com.simguard.app.ui.SimulatedCallResult(
                            simTitle = sim.localizedTitle(this),
                            displayNumber = if (isPrivate) getString(R.string.caller_private) else rawNumber,
                            contactName = contactMatch.displayName,
                            isInContacts = contactMatch.isContact,
                            decision = decision
                        )
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshSystemState()
    }

    private fun corePermissions(): List<String> = listOf(
        Manifest.permission.READ_PHONE_STATE,
        Manifest.permission.READ_PHONE_NUMBERS,
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.ANSWER_PHONE_CALLS
    )

    private fun requiredPermissions(): Array<String> {
        val perms = mutableListOf(
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_PHONE_NUMBERS,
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

        hasRequiredPermissions = corePermissions().all { perm ->
            ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED
        }

        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        isIgnoringBatteryOptimizations = powerManager.isIgnoringBatteryOptimizations(packageName)
        isMonitorNotificationHidden = DualSimMonitorService.isMonitorNotificationHidden(this)

        val sims = app.simInspector.getActiveSims()
        app.repository.ensureDefaultRulesForSims(sims)
        detectedSims = sims
    }

    private fun openMonitorNotificationSettings() {
        DualSimMonitorService.ensureMonitorChannel(this)
        val channelIntent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            putExtra(Settings.EXTRA_CHANNEL_ID, DualSimMonitorService.CHANNEL_ID)
        }
        val appNotifIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        }
        when {
            channelIntent.resolveActivity(packageManager) != null -> startActivity(channelIntent)
            appNotifIntent.resolveActivity(packageManager) != null -> startActivity(appNotifIntent)
            else -> openAppDetailsSettings()
        }
    }

    private fun openAppDetailsSettings() {
        val appDetailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
        }
        if (appDetailsIntent.resolveActivity(packageManager) != null) {
            startActivity(appDetailsIntent)
        } else {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun openBatterySettings() {
        val appDetailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
        }
        val batteryListIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)

        when {
            appDetailsIntent.resolveActivity(packageManager) != null -> startActivity(appDetailsIntent)
            batteryListIntent.resolveActivity(packageManager) != null -> startActivity(batteryListIntent)
            else -> startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun requestCallScreeningRole() {
        val roleManager = getSystemService(Context.ROLE_SERVICE) as RoleManager
        if (roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
            val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
            roleLauncher.launch(intent)
        }
    }

    private fun requestAllPermissions() {
        val missing = requiredPermissions().filter { perm ->
            ContextCompat.checkSelfPermission(this, perm) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            refreshSystemState()
            return
        }
        val allPermanentlyDenied = askedPermissionsOnce && missing.none { shouldShowRequestPermissionRationale(it) }
        if (allPermanentlyDenied) {
            openAppDetailsSettings()
        } else {
            askedPermissionsOnce = true
            permissionsLauncher.launch(missing.toTypedArray())
        }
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
