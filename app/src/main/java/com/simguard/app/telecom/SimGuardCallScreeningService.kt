package com.simguard.app.telecom

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.TelecomManager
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
 * Evaluates incoming calls per SIM / eSIM before the phone rings whenever the SIM can be resolved,
 * and hands off safely to [DualSimMonitorService] when an OEM hides the SIM handle until ringing
 * starts or when Anti-Voicemail (answer & hangup) is enabled.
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

        val rawNumber = callDetails.handle?.schemeSpecificPart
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

        // Anti-voicemail mode (Answer & Hangup) requires ANSWER_PHONE_CALLS + active monitor service
        val canUseAntiVoicemail = decision.blockAction == BlockAction.ANSWER_AND_HANGUP &&
            app.callStateCoordinator.isMonitorRunning.value &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ANSWER_PHONE_CALLS
            ) == PackageManager.PERMISSION_GRANTED

        if (canUseAntiVoicemail) {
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
            // Let Telecom proceed silenced so DualSimMonitorService immediately answers & hangs up
            val response = CallResponse.Builder()
                .setDisallowCall(false)
                .setSilenceCall(true)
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

    private fun respondAllow(callDetails: Call.Details) {
        val response = CallResponse.Builder()
            .setDisallowCall(false)
            .setRejectCall(false)
            .build()
        respondToCall(callDetails, response)
    }
}
