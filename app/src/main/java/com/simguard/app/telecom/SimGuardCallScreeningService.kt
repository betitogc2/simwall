package com.simguard.app.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.simguard.app.SimGuardApp
import com.simguard.app.domain.BlockAction
import com.simguard.app.domain.CallDecisionEngine
import com.simguard.app.domain.CallLogEntry
import com.simguard.app.domain.CallOutcome
import com.simguard.app.domain.PhoneNumberMatcher
import com.simguard.app.ui.fromContext
import com.simguard.app.ui.localizedTitle
import java.util.UUID

/**
 * Primary zero-ring CallScreeningService for SimWall.
 * Incorporates battle-tested Android 12-16 Dual-SIM patterns:
 * - Emergency call exemption & post-911 callback window (60 min)
 * - Active cellular + VoIP (WhatsApp/Teams/Meet) call guard via AudioManager + TelecomManager
 * - Optional system CallLog suppression (setSkipCallLog)
 * - Smart exceptions (recently dialed 7d, repeated urgent calls 2x/5m)
 * - Full VoLTE caller number extraction and persisted handoff to static [CallStateReceiver]
 */
class SimGuardCallScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        val app = application as SimGuardApp
        val repo = app.repository
        val rawNumber = extractRawNumber(callDetails)

        // Track outgoing emergency calls so return calls from emergency services always pass
        if (callDetails.callDirection == Call.Details.DIRECTION_OUTGOING) {
            if (!rawNumber.isNullOrBlank() && isEmergencyNumber(rawNumber)) {
                repo.recordEmergencyCallTimestamp()
            }
            respondAllow(callDetails)
            return
        }

        // Only screen incoming calls
        if (callDetails.callDirection != Call.Details.DIRECTION_INCOMING) {
            respondAllow(callDetails)
            return
        }

        if (!repo.isProtectionActive()) {
            respondAllow(callDetails)
            return
        }

        val presentation = callDetails.handlePresentation
        val isPrivate = presentation == TelecomManager.PRESENTATION_RESTRICTED ||
            presentation == TelecomManager.PRESENTATION_UNKNOWN ||
            PhoneNumberMatcher.isPrivateNumber(rawNumber)

        val displayCaller = if (isPrivate) {
            getString(com.simguard.app.R.string.caller_private)
        } else {
            rawNumber ?: getString(com.simguard.app.R.string.caller_unknown)
        }

        // Highest priority safety check: never block emergency calls or post-911 callbacks
        val isEmergency = isEmergencyCall(callDetails, rawNumber, repo.isWithinEmergencyCallbackWindow())
        if (isEmergency) {
            app.callStateCoordinator.markCallHandledIfNew(rawNumber, isPrivate)
            repo.recordCall(
                CallLogEntry(
                    id = UUID.randomUUID().toString(),
                    timestampMs = System.currentTimeMillis(),
                    phoneNumber = displayCaller,
                    contactName = null,
                    subscriptionId = null,
                    simLabel = getString(com.simguard.app.R.string.sim_emergency),
                    isEmbedded = null,
                    outcome = CallOutcome.ALLOWED,
                    reason = getString(com.simguard.app.R.string.reason_emergency),
                    detectionMethod = getString(com.simguard.app.R.string.method_emergency)
                )
            )
            respondAllow(callDetails)
            return
        }

        val contactMatch = if (isPrivate) {
            ContactMatch(false, null)
        } else {
            app.contactsLookupHelper.lookup(rawNumber)
        }

        val isRecentlyDialed = !isPrivate &&
            repo.allowRecentDialed.value &&
            app.callLogLookupHelper.wasDialedRecently(rawNumber)

        val isRepeatedCall = !isPrivate &&
            repo.allowRepeatedCalls.value &&
            app.callLogLookupHelper.hasRecentIncomingAttempt(rawNumber, repo.callHistory.value)

        val activeSims = app.simInspector.getActiveSims()
        repo.ensureDefaultRulesForSims(activeSims)

        val resolved = app.simInspector.resolveIncomingSim(
            callDetails = callDetails,
            activeSims = activeSims,
            recentRingingSubId = app.callStateCoordinator.lastRingingSubId,
            recentRingingAgeMs = app.callStateCoordinator.recentRingingAgeMs()
        )

        val sim = resolved.sim
        if (sim == null) {
            // Could not determine which SIM received this call before ringing.
            // Hand off to DualSimMonitorService (PHONE_STATE broadcast extras + debounced per-SIM callbacks).
            if (repo.dualSimFallbackEnabled.value && app.callStateCoordinator.isMonitorRunning.value) {
                app.callStateCoordinator.setPendingCall(
                    PendingScreenedCall(
                        phoneNumber = rawNumber,
                        isPrivate = isPrivate,
                        contactName = contactMatch.displayName,
                        isInContacts = contactMatch.isContact,
                        timestampElapsedMs = SystemClock.elapsedRealtime(),
                        needsFallbackDecision = true
                    )
                )
            } else {
                app.callStateCoordinator.markCallHandledIfNew(rawNumber, isPrivate)
                repo.recordCall(
                    CallLogEntry(
                        id = UUID.randomUUID().toString(),
                        timestampMs = System.currentTimeMillis(),
                        phoneNumber = displayCaller,
                        contactName = contactMatch.displayName,
                        subscriptionId = null,
                        simLabel = getString(com.simguard.app.R.string.sim_unidentified),
                        isEmbedded = null,
                        outcome = CallOutcome.ALLOWED,
                        reason = getString(com.simguard.app.R.string.reason_allowed_safety_enable_monitor),
                        detectionMethod = resolved.method
                    )
                )
            }
            respondAllow(callDetails)
            return
        }

        val simLabel = sim.localizedTitle(this)
        val simRule = repo.getOrCreateRule(sim)
        val decision = CallDecisionEngine.evaluate(
            incomingNumber = rawNumber,
            isPrivateNumber = isPrivate,
            isInContacts = contactMatch.isContact,
            subscriptionId = sim.subscriptionId,
            simRule = simRule,
            numberRules = repo.numberRules.value,
            isEmergency = false,
            isRecentlyDialed = isRecentlyDialed,
            isRepeatedCall = isRepeatedCall,
            strings = com.simguard.app.domain.DecisionReasonStrings.fromContext(this)
        )

        if (!decision.shouldBlock) {
            app.callStateCoordinator.markCallHandledIfNew(rawNumber, isPrivate)
            repo.recordCall(
                CallLogEntry(
                    id = UUID.randomUUID().toString(),
                    timestampMs = System.currentTimeMillis(),
                    phoneNumber = displayCaller,
                    contactName = contactMatch.displayName,
                    subscriptionId = sim.subscriptionId,
                    simLabel = simLabel,
                    isEmbedded = sim.isEmbedded,
                    outcome = CallOutcome.ALLOWED,
                    reason = decision.reason,
                    detectionMethod = resolved.method
                )
            )
            respondAllow(callDetails)
            return
        }

        // Anti-voicemail mode (Answer & Hangup):
        // - Requires ANSWER_PHONE_CALLS permission
        // - NEVER answer-and-hangup if the user is already in a cellular OR VoIP (WhatsApp/Teams/Meet) call!
        val hasAnswerPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ANSWER_PHONE_CALLS
        ) == PackageManager.PERMISSION_GRANTED

        val canUseAntiVoicemail = decision.blockAction == BlockAction.ANSWER_AND_HANGUP &&
            hasAnswerPerm &&
            !isUserAlreadyInCall()

        if (canUseAntiVoicemail) {
            val nowWallMs = System.currentTimeMillis()
            // 1. Persist to SharedPreferences for static CallStateReceiver (works even under Doze)
            app.callStateCoordinator.persistAntiVoicemailCall(
                PersistedAntiVoicemailCall(
                    rawNumber = rawNumber.orEmpty(),
                    normalizedDigits = PhoneNumberMatcher.normalizeDigits(rawNumber),
                    isPrivate = isPrivate,
                    contactName = contactMatch.displayName,
                    subscriptionId = sim.subscriptionId,
                    simLabel = simLabel,
                    isEmbedded = sim.isEmbedded,
                    reason = decision.reason,
                    timestampMs = nowWallMs
                )
            )
            // 2. Also populate in-memory coordinator for DualSimMonitorService
            app.callStateCoordinator.setPendingCall(
                PendingScreenedCall(
                    phoneNumber = rawNumber,
                    isPrivate = isPrivate,
                    contactName = contactMatch.displayName,
                    isInContacts = contactMatch.isContact,
                    timestampElapsedMs = SystemClock.elapsedRealtime(),
                    needsFallbackDecision = false,
                    forceAntiVoicemailForSubId = sim.subscriptionId,
                    antiVoicemailReason = decision.reason
                )
            )
            // Let Telecom proceed silenced so CallStateReceiver / DualSimMonitorService answers & hangs up
            val response = CallResponse.Builder()
                .setDisallowCall(false)
                .setSilenceCall(true)
                .setSkipCallLog(false)
                .build()
            respondToCall(callDetails, response)
            return
        }

        // Standard instant reject / hangup without ringing (honoring skipSystemCallLog preference)
        app.callStateCoordinator.markCallHandledIfNew(rawNumber, isPrivate)
        val rejectResponse = CallResponse.Builder()
            .setDisallowCall(true)
            .setRejectCall(true)
            .setSilenceCall(true)
            .setSkipCallLog(repo.skipSystemCallLog.value)
            .setSkipNotification(true)
            .build()
        respondToCall(callDetails, rejectResponse)

        repo.recordCall(
            CallLogEntry(
                id = UUID.randomUUID().toString(),
                timestampMs = System.currentTimeMillis(),
                phoneNumber = displayCaller,
                contactName = contactMatch.displayName,
                subscriptionId = sim.subscriptionId,
                simLabel = simLabel,
                isEmbedded = sim.isEmbedded,
                outcome = CallOutcome.BLOCKED_REJECT,
                reason = decision.reason,
                detectionMethod = resolved.method
            )
        )

        if (repo.notifyOnBlocked.value) {
            app.callStateCoordinator.showBlockedCallNotification(
                displayCaller = contactMatch.displayName ?: displayCaller,
                simLabel = simLabel,
                reason = decision.reason,
                outcome = CallOutcome.BLOCKED_REJECT
            )
        }
    }

    private fun isEmergencyCall(
        details: Call.Details,
        rawNumber: String?,
        withinCallbackWindow: Boolean
    ): Boolean {
        if (withinCallbackWindow) return true
        if (details.hasProperty(Call.Details.PROPERTY_EMERGENCY_CALLBACK_MODE)) return true
        if (details.hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL)) return true
        return !rawNumber.isNullOrBlank() && isEmergencyNumber(rawNumber)
    }

    private fun isEmergencyNumber(rawNumber: String): Boolean {
        val digits = PhoneNumberMatcher.normalizeDigits(rawNumber)
        if (digits in setOf("911", "112", "066", "065", "060")) return true
        return try {
            val tm = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            tm.isEmergencyNumber(rawNumber)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Extracts the caller number across handle, gatewayInfo, and intentExtras
     * (handles VoLTE / Wi-Fi Calling carriers where handle may be null).
     */
    private fun extractRawNumber(details: Call.Details): String? {
        details.handle?.schemeSpecificPart?.takeIf { it.isNotBlank() }?.let { return it }
        details.gatewayInfo?.originalAddress?.schemeSpecificPart?.takeIf { it.isNotBlank() }?.let { return it }
        val extras = details.intentExtras ?: return null
        @Suppress("DEPRECATION")
        val uri = extras.getParcelable<Uri>(TelecomManager.EXTRA_INCOMING_CALL_ADDRESS)
            ?: extras.getParcelable(TelephonyManager.EXTRA_INCOMING_NUMBER)
        return uri?.schemeSpecificPart?.takeIf { it.isNotBlank() }
    }

    /**
     * Detects both cellular calls AND VoIP calls (WhatsApp, Teams, Google Meet, Zoom)
     * using AudioManager.mode first (fast, permissionless), then TelecomManager.isInCall,
     * then per-SIM callStateForSubscription.
     */
    @SuppressLint("MissingPermission")
    private fun isUserAlreadyInCall(): Boolean {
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

        try {
            val telecomManager = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
            if (telecomManager.isInCall) return true
        } catch (_: Exception) {
            // Continue
        }

        return try {
            val tm = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val activeSims = (application as SimGuardApp).simInspector.getActiveSims()
                activeSims.any { sim ->
                    tm.createForSubscriptionId(sim.subscriptionId).callStateForSubscription == TelephonyManager.CALL_STATE_OFFHOOK
                }
            } else {
                @Suppress("DEPRECATION")
                tm.callState == TelephonyManager.CALL_STATE_OFFHOOK
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun respondAllow(callDetails: Call.Details) {
        val response = CallResponse.Builder()
            .setDisallowCall(false)
            .setRejectCall(false)
            .build()
        respondToCall(callDetails, response)
    }
}
