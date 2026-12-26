package com.simguard.app.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.telecom.TelecomManager
import android.telephony.PhoneStateListener
import android.telephony.SubscriptionManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.simguard.app.MainActivity
import com.simguard.app.R
import com.simguard.app.SimGuardApp
import com.simguard.app.domain.BlockAction
import com.simguard.app.domain.CallDecisionEngine
import com.simguard.app.domain.CallLogEntry
import com.simguard.app.domain.CallOutcome
import com.simguard.app.domain.SimInfoUi
import java.util.UUID

/**
 * Lightweight foreground service that registers one TelephonyCallback (or PhoneStateListener)
 * per active SIM / eSIM subscriptionId.
 *
 * This guarantees reliable Dual-SIM / eSIM identification even on OEMs that strip
 * Call.Details.accountHandle inside CallScreeningService, and executes instant hangup
 * or Anti-Voicemail (answer & hangup) when required.
 */
class DualSimMonitorService : Service() {

    private lateinit var app: SimGuardApp
    private lateinit var telephonyManager: TelephonyManager
    private lateinit var subscriptionManager: SubscriptionManager
    private lateinit var telecomManager: TelecomManager
    private lateinit var notificationManager: NotificationManager

    private val mainHandler = Handler(Looper.getMainLooper())
    private val registeredCallbacksApi31 = mutableListOf<Pair<TelephonyManager, TelephonyCallback>>()

    @Suppress("DEPRECATION")
    private val registeredListenersLegacy = mutableListOf<Pair<TelephonyManager, PhoneStateListener>>()

    private val subscriptionsChangedListener = object : SubscriptionManager.OnSubscriptionsChangedListener() {
        override fun onSubscriptionsChanged() {
            registerPerSimListeners()
        }
    }

    override fun onCreate() {
        super.onCreate()
        app = application as SimGuardApp
        telephonyManager = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        subscriptionManager = getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as SubscriptionManager
        telecomManager = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        createNotificationChannel()
        app.callStateCoordinator.setMonitorRunning(true)

        if (app.simInspector.hasPhoneStatePermission()) {
            subscriptionManager.addOnSubscriptionsChangedListener(mainExecutor, subscriptionsChangedListener)
            registerPerSimListeners()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            app.repository.setDualSimFallbackEnabled(false)
            stopSelf()
            return START_NOT_STICKY
        }

        val sims = app.simInspector.getActiveSims()
        app.repository.ensureDefaultRulesForSims(sims)
        if (registeredCallbacksApi31.isEmpty() && registeredListenersLegacy.isEmpty()) {
            registerPerSimListeners()
        }

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }

        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(sims),
            fgsType
        )
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterAllListeners()
        try {
            subscriptionManager.removeOnSubscriptionsChangedListener(subscriptionsChangedListener)
        } catch (_: Exception) {
            // Ignore
        }
        app.callStateCoordinator.setMonitorRunning(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("MissingPermission")
    private fun registerPerSimListeners() {
        unregisterAllListeners()
        if (!app.simInspector.hasPhoneStatePermission()) return

        val sims = app.simInspector.getActiveSims()
        app.repository.ensureDefaultRulesForSims(sims)

        for (sim in sims) {
            val subTelephony = telephonyManager.createForSubscriptionId(sim.subscriptionId)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val callback = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                    override fun onCallStateChanged(state: Int) {
                        if (state == TelephonyManager.CALL_STATE_RINGING) {
                            onSimRinging(sim)
                        }
                    }
                }
                try {
                    subTelephony.registerTelephonyCallback(mainExecutor, callback)
                    registeredCallbacksApi31.add(subTelephony to callback)
                } catch (_: Exception) {
                    // Ignore OEM restriction
                }
            } else {
                @Suppress("DEPRECATION")
                val listener = object : PhoneStateListener() {
                    @Deprecated("Deprecated in Java")
                    override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                        if (state == TelephonyManager.CALL_STATE_RINGING) {
                            onSimRinging(sim)
                        }
                    }
                }
                try {
                    @Suppress("DEPRECATION")
                    subTelephony.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
                    registeredListenersLegacy.add(subTelephony to listener)
                } catch (_: Exception) {
                    // Ignore
                }
            }
        }

        notificationManager.notify(NOTIFICATION_ID, buildNotification(sims))
    }

    private fun unregisterAllListeners() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            for ((tm, cb) in registeredCallbacksApi31) {
                try {
                    tm.unregisterTelephonyCallback(cb)
                } catch (_: Exception) {
                    // Ignore
                }
            }
            registeredCallbacksApi31.clear()
        }
        @Suppress("DEPRECATION")
        for ((tm, listener) in registeredListenersLegacy) {
            try {
                tm.listen(listener, PhoneStateListener.LISTEN_NONE)
            } catch (_: Exception) {
                // Ignore
            }
        }
        registeredListenersLegacy.clear()
    }

    @SuppressLint("MissingPermission")
    private fun onSimRinging(sim: SimInfoUi) {
        // Record which subscriptionId is ringing right now so CallScreeningService can also use it
        app.callStateCoordinator.recordRingingSub(sim.subscriptionId)

        if (!app.repository.masterEnabled.value) return

        val pending = app.callStateCoordinator.consumePendingCallIfFresh() ?: return
        val displayCaller = if (pending.isPrivate) {
            "Número privado"
        } else {
            pending.phoneNumber ?: "Desconocido"
        }

        // Case A: CallScreeningService already decided to block using Anti-Voicemail mode
        if (pending.forceAntiVoicemailForSubId == sim.subscriptionId) {
            executeAnswerAndHangup()
            val reason = pending.antiVoicemailReason ?: "Bloqueado en ${sim.formattedTitle}"
            app.repository.recordCall(
                CallLogEntry(
                    id = UUID.randomUUID().toString(),
                    timestampMs = System.currentTimeMillis(),
                    phoneNumber = displayCaller,
                    contactName = pending.contactName,
                    subscriptionId = sim.subscriptionId,
                    simLabel = sim.formattedTitle,
                    isEmbedded = sim.isEmbedded,
                    outcome = CallOutcome.BLOCKED_ANTI_VOICEMAIL,
                    reason = reason,
                    detectionMethod = "Anti-buzón (TelephonyCallback)"
                )
            )
            if (app.repository.notifyOnBlocked.value) {
                app.callStateCoordinator.showBlockedCallNotification(
                    displayCaller = pending.contactName ?: displayCaller,
                    simLabel = sim.formattedTitle,
                    reason = reason,
                    outcome = CallOutcome.BLOCKED_ANTI_VOICEMAIL
                )
            }
            return
        }

        // Case B: CallScreeningService couldn't see which SIM was ringing before ringing started
        if (!pending.needsFallbackDecision) return

        val simRule = app.repository.getOrCreateRule(sim)
        val decision = CallDecisionEngine.evaluate(
            incomingNumber = pending.phoneNumber,
            isPrivateNumber = pending.isPrivate,
            isInContacts = pending.isInContacts,
            subscriptionId = sim.subscriptionId,
            simRule = simRule,
            numberRules = app.repository.numberRules.value
        )

        if (!decision.shouldBlock) {
            app.repository.recordCall(
                CallLogEntry(
                    id = UUID.randomUUID().toString(),
                    timestampMs = System.currentTimeMillis(),
                    phoneNumber = displayCaller,
                    contactName = pending.contactName,
                    subscriptionId = sim.subscriptionId,
                    simLabel = sim.formattedTitle,
                    isEmbedded = sim.isEmbedded,
                    outcome = CallOutcome.ALLOWED,
                    reason = decision.reason,
                    detectionMethod = "TelephonyCallback (por SIM)"
                )
            )
            return
        }

        val canAnswerCalls = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ANSWER_PHONE_CALLS
        ) == PackageManager.PERMISSION_GRANTED

        if (canAnswerCalls) {
            if (decision.blockAction == BlockAction.ANSWER_AND_HANGUP) {
                executeAnswerAndHangup()
            } else {
                executeEndCall()
            }
        }

        val finalOutcome = if (canAnswerCalls) decision.outcome else CallOutcome.ALLOWED
        val finalReason = if (canAnswerCalls) {
            decision.reason
        } else {
            "Falta permiso Contestar llamadas para colgar en modo Dual-SIM"
        }

        app.repository.recordCall(
            CallLogEntry(
                id = UUID.randomUUID().toString(),
                timestampMs = System.currentTimeMillis(),
                phoneNumber = displayCaller,
                contactName = pending.contactName,
                subscriptionId = sim.subscriptionId,
                simLabel = sim.formattedTitle,
                isEmbedded = sim.isEmbedded,
                outcome = finalOutcome,
                reason = finalReason,
                detectionMethod = "TelephonyCallback (por SIM)"
            )
        )

        if (canAnswerCalls && app.repository.notifyOnBlocked.value) {
            app.callStateCoordinator.showBlockedCallNotification(
                displayCaller = pending.contactName ?: displayCaller,
                simLabel = sim.formattedTitle,
                reason = decision.reason,
                outcome = finalOutcome
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun executeEndCall() {
        try {
            @Suppress("DEPRECATION")
            telecomManager.endCall()
        } catch (_: Exception) {
            // Ignore
        }
    }

    @SuppressLint("MissingPermission")
    private fun executeAnswerAndHangup() {
        try {
            @Suppress("DEPRECATION")
            telecomManager.acceptRingingCall()
            mainHandler.postDelayed({
                try {
                    @Suppress("DEPRECATION")
                    telecomManager.endCall()
                } catch (_: Exception) {
                    // Ignore
                }
            }, 350L)
        } catch (_: Exception) {
            executeEndCall()
        }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.channel_monitor_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.channel_monitor_desc)
            setShowBadge(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun buildNotification(sims: List<SimInfoUi>): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            1001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, DualSimMonitorService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1002,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val summary = if (sims.isEmpty()) {
            "Esperando permisos de teléfono para detectar tus SIMs"
        } else {
            sims.joinToString(" • ") { sim ->
                val rule = app.repository.getOrCreateRule(sim)
                "${sim.typeBadge}: ${rule.mode.label}"
            }
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_shield_notif)
            .setContentTitle("SimWall Dual-SIM activo")
            .setContentText(summary)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .addAction(0, "Detener", stopPending)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "simguard_monitor_channel"
        private const val NOTIFICATION_ID = 2001
        const val ACTION_START = "com.simwall.callfilter.action.START"
        const val ACTION_STOP = "com.simwall.callfilter.action.STOP"

        fun start(context: Context) {
            val intent = Intent(context, DualSimMonitorService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, DualSimMonitorService::class.java))
        }
    }
}
