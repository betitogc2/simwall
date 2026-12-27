package com.simguard.app.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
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
import com.simguard.app.domain.DecisionReasonStrings
import com.simguard.app.domain.PhoneNumberMatcher
import com.simguard.app.domain.SimInfoUi
import com.simguard.app.ui.fromContext
import com.simguard.app.ui.localizedLabel
import com.simguard.app.ui.localizedTitle
import com.simguard.app.ui.localizedTypeBadge
import java.util.UUID

/**
 * Lightweight foreground service that combines:
 * 1) Dynamic ACTION_PHONE_STATE_CHANGED receiver (reads Samsung/OEM slot/subId extras + incoming number)
 * 2) Per-SIM TelephonyCallback (or PhoneStateListener) with a brief debounce window so OEMs that fire
 *    CALL_STATE_RINGING on both SIMs simultaneously cannot let Slot 1 steal Slot 2's call
 * 3) Reliable Anti-Voicemail (answer -> wait for OFFHOOK -> hangup, with safety fallback to endCall)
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

    // Per-ringing-session state (main thread only)
    private val ringingCallbackSubIds = linkedSetOf<Int>()
    private var authoritativeBroadcastSim: ResolvedSim? = null
    private var broadcastIncomingNumber: String? = null
    private var broadcastSawRinging: Boolean = false
    private var fallbackEvalScheduled: Boolean = false

    // Anti-voicemail state machine (main thread only)
    private var awaitingHangupAfterAnswer: Boolean = false
    private var hangupDispatchedForCurrentCall: Boolean = false

    private val fallbackEvaluationRunnable = Runnable {
        fallbackEvalScheduled = false
        evaluateFallbackRinging()
    }

    private val antiVoicemailSafetyTimeoutRunnable = Runnable {
        if (awaitingHangupAfterAnswer && !hangupDispatchedForCurrentCall) {
            awaitingHangupAfterAnswer = false
            hangupDispatchedForCurrentCall = true
            executeEndCallWithRetry()
        }
    }

    private val subscriptionsChangedListener = object : SubscriptionManager.OnSubscriptionsChangedListener() {
        override fun onSubscriptionsChanged() {
            registerPerSimListeners()
        }
    }

    private val phoneStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
            val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
            when (state) {
                TelephonyManager.EXTRA_STATE_RINGING -> {
                    broadcastSawRinging = true
                    @Suppress("DEPRECATION")
                    val numberExtra = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
                    if (!numberExtra.isNullOrBlank()) {
                        broadcastIncomingNumber = numberExtra
                    }

                    val sims = app.simInspector.getActiveSims()
                    app.simInspector.resolveSimFromPhoneStateIntent(intent, sims)?.let { resolved ->
                        authoritativeBroadcastSim = resolved
                        resolved.sim?.let { app.callStateCoordinator.recordRingingSub(it.subscriptionId) }
                    }

                    if (!handleAntiVoicemailIfPending(sims)) {
                        scheduleFallbackEvaluation()
                    }
                }

                TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                    onCallOffhook()
                }

                TelephonyManager.EXTRA_STATE_IDLE -> {
                    resetRingingSession()
                }
            }
        }
    }

    private var phoneStateReceiverRegistered = false

    override fun onCreate() {
        super.onCreate()
        app = application as SimGuardApp
        telephonyManager = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        subscriptionManager = getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as SubscriptionManager
        telecomManager = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        createNotificationChannel()
        app.callStateCoordinator.setMonitorRunning(true)

        registerPhoneStateBroadcastReceiver()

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
        mainHandler.removeCallbacksAndMessages(null)
        unregisterPhoneStateBroadcastReceiver()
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

    private fun registerPhoneStateBroadcastReceiver() {
        if (phoneStateReceiverRegistered) return
        try {
            val filter = IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED)
            ContextCompat.registerReceiver(
                this,
                phoneStateReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
            phoneStateReceiverRegistered = true
        } catch (_: Exception) {
            // Ignore
        }
    }

    private fun unregisterPhoneStateBroadcastReceiver() {
        if (!phoneStateReceiverRegistered) return
        try {
            unregisterReceiver(phoneStateReceiver)
        } catch (_: Exception) {
            // Ignore
        }
        phoneStateReceiverRegistered = false
    }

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
                        when (state) {
                            TelephonyManager.CALL_STATE_RINGING -> onSimCallbackRinging(sim)
                            TelephonyManager.CALL_STATE_OFFHOOK -> onCallOffhook()
                            TelephonyManager.CALL_STATE_IDLE -> onSimCallbackIdle(sim.subscriptionId)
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
                        when (state) {
                            TelephonyManager.CALL_STATE_RINGING -> {
                                if (!phoneNumber.isNullOrBlank()) {
                                    broadcastIncomingNumber = phoneNumber
                                }
                                onSimCallbackRinging(sim)
                            }
                            TelephonyManager.CALL_STATE_OFFHOOK -> onCallOffhook()
                            TelephonyManager.CALL_STATE_IDLE -> onSimCallbackIdle(sim.subscriptionId)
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

    private fun onSimCallbackRinging(sim: SimInfoUi) {
        ringingCallbackSubIds.add(sim.subscriptionId)
        if (ringingCallbackSubIds.size == 1 && authoritativeBroadcastSim == null) {
            app.callStateCoordinator.recordRingingSub(sim.subscriptionId)
        }

        if (!app.repository.masterEnabled.value) return

        val sims = app.simInspector.getActiveSims()
        if (handleAntiVoicemailIfPending(sims)) return

        scheduleFallbackEvaluation()
    }

    private fun onSimCallbackIdle(subscriptionId: Int) {
        ringingCallbackSubIds.remove(subscriptionId)
        if (ringingCallbackSubIds.isEmpty()) {
            resetRingingSession()
        }
    }

    private fun onCallOffhook() {
        if (awaitingHangupAfterAnswer && !hangupDispatchedForCurrentCall) {
            awaitingHangupAfterAnswer = false
            hangupDispatchedForCurrentCall = true
            mainHandler.removeCallbacks(antiVoicemailSafetyTimeoutRunnable)
            // Wait ~900ms so carrier VoLTE registers the answered call and skips voicemail
            mainHandler.postDelayed({
                executeEndCallWithRetry()
            }, 900L)
        }
    }

    private fun resetRingingSession() {
        mainHandler.removeCallbacks(fallbackEvaluationRunnable)
        mainHandler.removeCallbacks(antiVoicemailSafetyTimeoutRunnable)
        fallbackEvalScheduled = false
        ringingCallbackSubIds.clear()
        authoritativeBroadcastSim = null
        broadcastIncomingNumber = null
        broadcastSawRinging = false
        awaitingHangupAfterAnswer = false
        hangupDispatchedForCurrentCall = false
    }

    private fun scheduleFallbackEvaluation(delayMs: Long = FALLBACK_DEBOUNCE_MS) {
        if (fallbackEvalScheduled) return
        fallbackEvalScheduled = true
        mainHandler.postDelayed(fallbackEvaluationRunnable, delayMs)
    }

    /**
     * Handles an Anti-Voicemail decision already made by CallScreeningService for a known SIM.
     * Coordinates atomically with static [CallStateReceiver] so only one component answers/hangs up.
     */
    private fun handleAntiVoicemailIfPending(activeSims: List<SimInfoUi>): Boolean {
        val pending = app.callStateCoordinator.consumeAntiVoicemailCallIfFresh() ?: return false
        val targetSubId = pending.forceAntiVoicemailForSubId ?: return false

        // If static CallStateReceiver already answered this persisted call, avoid double-answering
        val persisted = app.callStateCoordinator.getPersistedAntiVoicemailIfFresh(pending.phoneNumber)
        if (persisted != null && !app.callStateCoordinator.tryMarkAntiVoicemailAnswered(persisted.timestampMs)) {
            return true
        }

        if (!app.callStateCoordinator.markCallHandledIfNew(pending.phoneNumber, pending.isPrivate)) {
            return true
        }

        executeAnswerAndHangup()

        val targetSim = activeSims.firstOrNull { it.subscriptionId == targetSubId }
        val simLabel = targetSim?.localizedTitle(this) ?: getString(R.string.sim_id_fallback, targetSubId)
        val displayCaller = if (pending.isPrivate) {
            getString(R.string.caller_private)
        } else {
            pending.phoneNumber ?: getString(R.string.caller_unknown)
        }
        val reason = pending.antiVoicemailReason ?: getString(R.string.reason_blocked_on_sim, simLabel)

        app.repository.recordCall(
            CallLogEntry(
                id = UUID.randomUUID().toString(),
                timestampMs = System.currentTimeMillis(),
                phoneNumber = displayCaller,
                contactName = pending.contactName,
                subscriptionId = targetSubId,
                simLabel = simLabel,
                isEmbedded = targetSim?.isEmbedded,
                outcome = CallOutcome.BLOCKED_ANTI_VOICEMAIL,
                reason = reason,
                detectionMethod = getString(R.string.method_av_monitor)
            )
        )

        if (app.repository.notifyOnBlocked.value) {
            app.callStateCoordinator.showBlockedCallNotification(
                displayCaller = pending.contactName ?: displayCaller,
                simLabel = simLabel,
                reason = reason,
                outcome = CallOutcome.BLOCKED_ANTI_VOICEMAIL
            )
        }
        return true
    }

    @SuppressLint("MissingPermission")
    private fun evaluateFallbackRinging() {
        if (!app.repository.isProtectionActive()) return

        val activeSims = app.simInspector.getActiveSims()
        if (activeSims.isEmpty()) return

        if (handleAntiVoicemailIfPending(activeSims)) return

        // Prefer the pending call passed by CallScreeningService; otherwise synthesize one
        // from ACTION_PHONE_STATE_CHANGED in case an OEM skipped CallScreeningService.
        val pending = app.callStateCoordinator.consumeFallbackCallIfFresh() ?: run {
            if (!broadcastSawRinging && ringingCallbackSubIds.isEmpty()) return
            val rawNumber = broadcastIncomingNumber
            val isPrivate = rawNumber != null && PhoneNumberMatcher.isPrivateNumber(rawNumber)
            if (rawNumber == null && !broadcastSawRinging) return
            if (app.callStateCoordinator.wasRecentlyHandled(rawNumber, isPrivate)) return
            val contactMatch = if (rawNumber.isNullOrBlank() || isPrivate) {
                ContactMatch(false, null)
            } else {
                app.contactsLookupHelper.lookup(rawNumber)
            }
            PendingScreenedCall(
                phoneNumber = rawNumber,
                isPrivate = isPrivate,
                contactName = contactMatch.displayName,
                isInContacts = contactMatch.isContact,
                timestampElapsedMs = SystemClock.elapsedRealtime(),
                needsFallbackDecision = true
            )
        }

        if (!app.callStateCoordinator.markCallHandledIfNew(pending.phoneNumber, pending.isPrivate)) {
            return
        }

        val displayCaller = if (pending.isPrivate) {
            getString(R.string.caller_private)
        } else {
            pending.phoneNumber ?: getString(R.string.caller_unknown)
        }

        val isEmergency = app.repository.isWithinEmergencyCallbackWindow() ||
            (!pending.phoneNumber.isNullOrBlank() && isEmergencyNumber(pending.phoneNumber))
        val isRecentlyDialed = !pending.isPrivate &&
            app.repository.allowRecentDialed.value &&
            app.callLogLookupHelper.wasDialedRecently(pending.phoneNumber)
        val isRepeatedCall = !pending.isPrivate &&
            app.repository.allowRepeatedCalls.value &&
            app.callLogLookupHelper.hasRecentIncomingAttempt(pending.phoneNumber, app.repository.callHistory.value)
        val decisionStrings = DecisionReasonStrings.fromContext(this)

        val resolvedSim = resolveRingingSimFromSignals(activeSims)
        val sim = resolvedSim.sim

        if (sim == null) {
            // OEM reported ringing on multiple SIMs without exposing slot/subId extras.
            // Only block if EVERY active SIM's rule would block this caller; otherwise allow safely
            // and log the exact diagnostic reason in History.
            val allDecisions = activeSims.map { candidate ->
                val rule = app.repository.getOrCreateRule(candidate)
                candidate to CallDecisionEngine.evaluate(
                    incomingNumber = pending.phoneNumber,
                    isPrivateNumber = pending.isPrivate,
                    isInContacts = pending.isInContacts,
                    subscriptionId = candidate.subscriptionId,
                    simRule = rule,
                    numberRules = app.repository.numberRules.value,
                    isEmergency = isEmergency,
                    isRecentlyDialed = isRecentlyDialed,
                    isRepeatedCall = isRepeatedCall,
                    strings = decisionStrings
                )
            }
            val unanimousBlock = allDecisions.isNotEmpty() && allDecisions.all { it.second.shouldBlock }
            if (unanimousBlock) {
                val chosen = allDecisions.first().second
                val canAnswer = hasAnswerPhoneCallsPermission()
                val useAntiVoicemail = chosen.blockAction == BlockAction.ANSWER_AND_HANGUP && !isInVoipOrActiveCall()
                if (canAnswer) {
                    if (useAntiVoicemail) {
                        executeAnswerAndHangup()
                    } else {
                        executeEndCallWithRetry()
                    }
                }
                val resolvedOutcome = when {
                    !canAnswer -> CallOutcome.ALLOWED
                    useAntiVoicemail -> CallOutcome.BLOCKED_ANTI_VOICEMAIL
                    else -> CallOutcome.BLOCKED_REJECT
                }
                app.repository.recordCall(
                    CallLogEntry(
                        id = UUID.randomUUID().toString(),
                        timestampMs = System.currentTimeMillis(),
                        phoneNumber = displayCaller,
                        contactName = pending.contactName,
                        subscriptionId = null,
                        simLabel = getString(R.string.all_lines),
                        isEmbedded = null,
                        outcome = resolvedOutcome,
                        reason = if (canAnswer) chosen.reason else getString(R.string.reason_missing_answer_perm),
                        detectionMethod = resolvedSim.method
                    )
                )
            } else {
                app.repository.recordCall(
                    CallLogEntry(
                        id = UUID.randomUUID().toString(),
                        timestampMs = System.currentTimeMillis(),
                        phoneNumber = displayCaller,
                        contactName = pending.contactName,
                        subscriptionId = null,
                        simLabel = getString(R.string.sim_undistinguished),
                        isEmbedded = null,
                        outcome = CallOutcome.ALLOWED,
                        reason = if (isEmergency) {
                            getString(R.string.reason_emergency)
                        } else {
                            getString(R.string.reason_allowed_safety_no_sim)
                        },
                        detectionMethod = resolvedSim.method
                    )
                )
            }
            return
        }

        val simLabel = sim.localizedTitle(this)
        val simRule = app.repository.getOrCreateRule(sim)
        val decision = CallDecisionEngine.evaluate(
            incomingNumber = pending.phoneNumber,
            isPrivateNumber = pending.isPrivate,
            isInContacts = pending.isInContacts,
            subscriptionId = sim.subscriptionId,
            simRule = simRule,
            numberRules = app.repository.numberRules.value,
            isEmergency = isEmergency,
            isRecentlyDialed = isRecentlyDialed,
            isRepeatedCall = isRepeatedCall,
            strings = decisionStrings
        )

        if (!decision.shouldBlock) {
            app.repository.recordCall(
                CallLogEntry(
                    id = UUID.randomUUID().toString(),
                    timestampMs = System.currentTimeMillis(),
                    phoneNumber = displayCaller,
                    contactName = pending.contactName,
                    subscriptionId = sim.subscriptionId,
                    simLabel = simLabel,
                    isEmbedded = sim.isEmbedded,
                    outcome = CallOutcome.ALLOWED,
                    reason = decision.reason,
                    detectionMethod = resolvedSim.method
                )
            )
            return
        }

        val canAnswerCalls = hasAnswerPhoneCallsPermission()
        val useAntiVoicemail = decision.blockAction == BlockAction.ANSWER_AND_HANGUP && !isInVoipOrActiveCall()
        if (canAnswerCalls) {
            if (useAntiVoicemail) {
                executeAnswerAndHangup()
            } else {
                executeEndCallWithRetry()
            }
        }

        val finalOutcome = when {
            !canAnswerCalls -> CallOutcome.ALLOWED
            useAntiVoicemail -> CallOutcome.BLOCKED_ANTI_VOICEMAIL
            else -> CallOutcome.BLOCKED_REJECT
        }
        val finalReason = if (canAnswerCalls) {
            decision.reason
        } else {
            getString(R.string.reason_missing_answer_perm)
        }

        app.repository.recordCall(
            CallLogEntry(
                id = UUID.randomUUID().toString(),
                timestampMs = System.currentTimeMillis(),
                phoneNumber = displayCaller,
                contactName = pending.contactName,
                subscriptionId = sim.subscriptionId,
                simLabel = simLabel,
                isEmbedded = sim.isEmbedded,
                outcome = finalOutcome,
                reason = finalReason,
                detectionMethod = resolvedSim.method
            )
        )

        if (canAnswerCalls && app.repository.notifyOnBlocked.value) {
            app.callStateCoordinator.showBlockedCallNotification(
                displayCaller = pending.contactName ?: displayCaller,
                simLabel = simLabel,
                reason = decision.reason,
                outcome = finalOutcome
            )
        }
    }

    private fun resolveRingingSimFromSignals(activeSims: List<SimInfoUi>): ResolvedSim {
        // 1. Authoritative SIM extracted from ACTION_PHONE_STATE_CHANGED broadcast extras (Samsung/OEM)
        authoritativeBroadcastSim?.let { resolved ->
            if (resolved.sim != null) return resolved
        }

        // 2. Single active SIM shortcut
        if (activeSims.size == 1) {
            return ResolvedSim(activeSims.first(), getString(R.string.method_single_sim))
        }

        // 3. Unique per-SIM TelephonyCallback ringing signal
        if (ringingCallbackSubIds.size == 1) {
            val onlySubId = ringingCallbackSubIds.first()
            activeSims.firstOrNull { it.subscriptionId == onlySubId }?.let {
                return ResolvedSim(it, getString(R.string.method_callback_unique))
            }
        }

        // 4. Live API 31+ per-SIM callStateForSubscription (only accepts when strictly 1 SIM is RINGING)
        app.simInspector.findUniqueRingingSimByCallState(activeSims, attempts = 2, delayMs = 40L)?.let {
            return ResolvedSim(it, getString(R.string.method_callstate_unique))
        }

        val diag = if (ringingCallbackSubIds.size > 1) {
            getString(R.string.method_multiple_ringing)
        } else {
            getString(R.string.method_no_slot_signal)
        }
        return ResolvedSim(null, diag)
    }

    private fun isEmergencyNumber(rawNumber: String): Boolean {
        val digits = PhoneNumberMatcher.normalizeDigits(rawNumber)
        if (digits in setOf("911", "112", "066", "065", "060")) return true
        return try {
            telephonyManager.isEmergencyNumber(rawNumber)
        } catch (_: Exception) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun isInVoipOrActiveCall(): Boolean {
        try {
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (audioManager.mode == AudioManager.MODE_IN_CALL ||
                audioManager.mode == AudioManager.MODE_IN_COMMUNICATION
            ) {
                return true
            }
        } catch (_: Exception) {
            // Continue
        }
        return try {
            telecomManager.isInCall
        } catch (_: Exception) {
            false
        }
    }

    private fun hasAnswerPhoneCallsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ANSWER_PHONE_CALLS
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    private fun executeEndCallWithRetry() {
        val ended = try {
            @Suppress("DEPRECATION")
            telecomManager.endCall()
        } catch (_: Exception) {
            false
        }
        if (!ended) {
            mainHandler.postDelayed({
                try {
                    @Suppress("DEPRECATION")
                    telecomManager.endCall()
                } catch (_: Exception) {
                    // Ignore
                }
            }, 300L)
        }
    }

    @SuppressLint("MissingPermission")
    private fun executeAnswerAndHangup() {
        awaitingHangupAfterAnswer = true
        hangupDispatchedForCurrentCall = false
        mainHandler.removeCallbacks(antiVoicemailSafetyTimeoutRunnable)
        try {
            @Suppress("DEPRECATION")
            telecomManager.acceptRingingCall()
            // Wait for CALL_STATE_OFFHOOK to hang up cleanly; safety fallback fires at 750ms
            // if the OEM/VoLTE doesn't deliver OFFHOOK or ignores acceptRingingCall().
            mainHandler.postDelayed(antiVoicemailSafetyTimeoutRunnable, 750L)
        } catch (_: Exception) {
            awaitingHangupAfterAnswer = false
            hangupDispatchedForCurrentCall = true
            executeEndCallWithRetry()
        }
    }

    private fun createNotificationChannel() {
        ensureMonitorChannel(this)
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
            getString(R.string.notif_monitor_waiting_perms)
        } else {
            sims.joinToString(" • ") { sim ->
                val rule = app.repository.getOrCreateRule(sim)
                "${sim.localizedTypeBadge(this)}: ${rule.mode.localizedLabel(this)}"
            }
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_shield_notif)
            .setContentTitle(getString(R.string.notif_monitor_title))
            .setContentText(summary)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .addAction(0, getString(R.string.notif_monitor_stop), stopPending)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "simguard_monitor_channel"
        private const val NOTIFICATION_ID = 2001
        private const val FALLBACK_DEBOUNCE_MS = 160L
        const val ACTION_START = "com.simwall.callfilter.action.START"
        const val ACTION_STOP = "com.simwall.callfilter.action.STOP"

        fun ensureMonitorChannel(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.channel_monitor_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.channel_monitor_desc)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }

        fun isMonitorNotificationHidden(context: Context): Boolean {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
            if (!nm.areNotificationsEnabled()) return true
            val channel = nm.getNotificationChannel(CHANNEL_ID) ?: return false
            return channel.importance == NotificationManager.IMPORTANCE_NONE
        }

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
