package com.simguard.app.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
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
import java.util.UUID

/**
 * Primary zero-ring CallScreeningService for SimWall.
 * Incorporates battle-tested Android 12-16 Dual-SIM patterns (full number extraction,
 * active-call guard before Anti-Voicemail, and persisted SharedPreferences handoff to static
 * [CallStateReceiver] + [DualSimMonitorService]).
 */
class SimGuardCallScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        // Only screen incoming calls
        if (callDetails.callDirection != Call.Details.DIRECTION_INCOMING) {
            respondAllow(callDetails)
            return
        }

        val app = application as SimGuardApp
        val repo = app.repository
        if (!repo.masterEnabled.value) {
            respondAllow(callDetails)
            return
        }

        val rawNumber = extractRawNumber(callDetails)
        val presentation = callDetails.handlePresentation
        val isPrivate = presentation == TelecomManager.PRESENTATION_RESTRICTED ||
            presentation == TelecomManager.PRESENTATION_UNKNOWN ||
            PhoneNumberMatcher.isPrivateNumber(rawNumber)

        val displayCaller = if (isPrivate) "Número privado" else (rawNumber ?: "Desconocido")
        val contactMatch = if (isPrivate) {
            ContactMatch(false, null)
        } else {
            app.contactsLookupHelper.lookup(rawNumber)
        }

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
                        simLabel = "SIM no identificada",
                        isEmbedded = null,
                        outcome = CallOutcome.ALLOWED,
                        reason = "Permitida por seguridad (activa el Monitor Dual-SIM)",
                        detectionMethod = resolved.method
                    )
                )
            }
            respondAllow(callDetails)
            return
        }

        val simRule = repo.getOrCreateRule(sim)
        val decision = CallDecisionEngine.evaluate(
            incomingNumber = rawNumber,
            isPrivateNumber = isPrivate,
            isInContacts = contactMatch.isContact,
            subscriptionId = sim.subscriptionId,
            simRule = simRule,
            numberRules = repo.numberRules.value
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
                    simLabel = sim.formattedTitle,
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
        // - NEVER answer-and-hangup if the user is already in an active call (would put them on hold!)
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
                    simLabel = sim.formattedTitle,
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

        // Standard instant reject / hangup without ringing
        app.callStateCoordinator.markCallHandledIfNew(rawNumber, isPrivate)
        val rejectResponse = CallResponse.Builder()
            .setDisallowCall(true)
            .setRejectCall(true)
            .setSkipCallLog(false)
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
                simLabel = sim.formattedTitle,
                isEmbedded = sim.isEmbedded,
                outcome = CallOutcome.BLOCKED_REJECT,
                reason = decision.reason,
                detectionMethod = resolved.method
            )
        )

        if (repo.notifyOnBlocked.value) {
            app.callStateCoordinator.showBlockedCallNotification(
                displayCaller = contactMatch.displayName ?: displayCaller,
                simLabel = sim.formattedTitle,
                reason = decision.reason,
                outcome = CallOutcome.BLOCKED_REJECT
            )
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

    @SuppressLint("MissingPermission")
    private fun isUserAlreadyInCall(): Boolean {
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
