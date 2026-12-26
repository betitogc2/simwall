package com.simguard.app.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.simguard.app.SimGuardApp
import com.simguard.app.domain.CallLogEntry
import com.simguard.app.domain.CallOutcome
import com.simguard.app.domain.PhoneNumberMatcher
import java.util.UUID

/**
 * Static manifest-registered BroadcastReceiver for android.intent.action.PHONE_STATE.
 *
 * Pattern battle-tested in open-source Android call blockers (e.g. SpamBlocker on Samsung One UI):
 * Because this receiver is declared in AndroidManifest.xml and reads pending Anti-Voicemail state
 * persisted in SharedPreferences, Android wakes it even if Doze/battery saver paused the foreground
 * monitor service between CallScreeningService and RINGING/OFFHOOK.
 */
class CallStateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return

        val app = context.applicationContext as? SimGuardApp ?: return
        val coordinator = app.callStateCoordinator

        @Suppress("DEPRECATION")
        val rawNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)

        when (state) {
            TelephonyManager.EXTRA_STATE_RINGING -> {
                val pending = coordinator.getPersistedAntiVoicemailIfFresh(rawNumber) ?: return
                if (!hasAnswerPermission(context)) return

                // Prevent double-answering if DualSimMonitorService already triggered it
                if (!coordinator.tryMarkAntiVoicemailAnswered(pending.timestampMs)) return

                val telecom = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
                answerCallSafely(telecom)

                // Record in history if not already logged
                if (coordinator.markCallHandledIfNew(pending.rawNumber, pending.isPrivate)) {
                    val privateLabel = context.getString(com.simguard.app.R.string.caller_private)
                    val unknownLabel = context.getString(com.simguard.app.R.string.caller_unknown)
                    val displayNumber = if (pending.isPrivate) privateLabel else pending.rawNumber.ifBlank { unknownLabel }
                    app.repository.recordCall(
                        CallLogEntry(
                            id = UUID.randomUUID().toString(),
                            timestampMs = System.currentTimeMillis(),
                            phoneNumber = displayNumber,
                            contactName = pending.contactName,
                            subscriptionId = pending.subscriptionId,
                            simLabel = pending.simLabel,
                            isEmbedded = pending.isEmbedded,
                            outcome = CallOutcome.BLOCKED_ANTI_VOICEMAIL,
                            reason = pending.reason,
                            detectionMethod = context.getString(com.simguard.app.R.string.method_av_receiver)
                        )
                    )
                    if (app.repository.notifyOnBlocked.value) {
                        coordinator.showBlockedCallNotification(
                            displayCaller = pending.contactName ?: displayNumber,
                            simLabel = pending.simLabel,
                            reason = pending.reason,
                            outcome = CallOutcome.BLOCKED_ANTI_VOICEMAIL
                        )
                    }
                }

                // Safety net: if carrier VoLTE never delivers OFFHOOK within 1.4s, hang up directly
                mainHandler.postDelayed({
                    if (coordinator.consumeAntiVoicemailHangupIfPending(pending.timestampMs)) {
                        endCallWithRetry(telecom)
                    }
                }, 1_400L)
            }

            TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                val pending = coordinator.getPersistedAntiVoicemailIfFresh(rawNumber) ?: return
                if (!hasAnswerPermission(context)) return
                if (!coordinator.consumeAntiVoicemailHangupIfPending(pending.timestampMs)) return

                val telecom = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
                // Wait ~900ms after OFFHOOK so carrier VoLTE registers the answered call and skips voicemail
                mainHandler.postDelayed({
                    endCallWithRetry(telecom)
                }, HANGUP_DELAY_AFTER_OFFHOOK_MS)
            }

            TelephonyManager.EXTRA_STATE_IDLE -> {
                mainHandler.removeCallbacksAndMessages(null)
            }
        }
    }

    private fun hasAnswerPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ANSWER_PHONE_CALLS
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    private fun answerCallSafely(telecom: TelecomManager) {
        try {
            @Suppress("DEPRECATION")
            telecom.acceptRingingCall()
        } catch (_: Exception) {
            // Fallback to endCall if OEM refuses acceptRingingCall
            endCallWithRetry(telecom)
        }
    }

    @SuppressLint("MissingPermission")
    private fun endCallWithRetry(telecom: TelecomManager) {
        val ended = try {
            @Suppress("DEPRECATION")
            telecom.endCall()
        } catch (_: Exception) {
            false
        }
        if (!ended) {
            mainHandler.postDelayed({
                try {
                    @Suppress("DEPRECATION")
                    telecom.endCall()
                } catch (_: Exception) {
                    // Ignore
                }
            }, 350L)
        }
    }

    companion object {
        private const val HANGUP_DELAY_AFTER_OFFHOOK_MS = 900L
        private val mainHandler = Handler(Looper.getMainLooper())
    }
}

data class PersistedAntiVoicemailCall(
    val rawNumber: String,
    val normalizedDigits: String,
    val isPrivate: Boolean,
    val contactName: String?,
    val subscriptionId: Int,
    val simLabel: String,
    val isEmbedded: Boolean,
    val reason: String,
    val timestampMs: Long
) {
    fun matchesIncoming(incomingNumber: String?): Boolean {
        if (incomingNumber.isNullOrBlank()) return true
        if (isPrivate) return PhoneNumberMatcher.isPrivateNumber(incomingNumber)
        if (normalizedDigits.isBlank()) return true
        return PhoneNumberMatcher.matches(incomingNumber, normalizedDigits)
    }
}
