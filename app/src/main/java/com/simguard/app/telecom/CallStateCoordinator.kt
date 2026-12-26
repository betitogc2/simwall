package com.simguard.app.telecom

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.simguard.app.MainActivity
import com.simguard.app.R
import com.simguard.app.domain.CallOutcome
import com.simguard.app.domain.PhoneNumberMatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PendingScreenedCall(
    val phoneNumber: String?,
    val isPrivate: Boolean,
    val contactName: String?,
    val isInContacts: Boolean,
    val timestampElapsedMs: Long,
    val needsFallbackDecision: Boolean,
    val forceAntiVoicemailForSubId: Int? = null,
    val antiVoicemailReason: String? = null
)

/**
 * Shared coordinator bridging [SimGuardCallScreeningService] and [DualSimMonitorService].
 * Thread-safe and resilient against Samsung/OEM Dual-SIM callback races where both SIMs
 * fire CALL_STATE_RINGING within milliseconds.
 */
class CallStateCoordinator(private val context: Context?) {

    private val lock = Any()

    private val _isMonitorRunning = MutableStateFlow(false)
    val isMonitorRunning: StateFlow<Boolean> = _isMonitorRunning.asStateFlow()

    @Volatile
    var lastRingingSubId: Int? = null
        private set

    @Volatile
    var lastRingingElapsedMs: Long = 0L
        private set

    @Volatile
    private var pendingCall: PendingScreenedCall? = null

    private var lastHandledKey: String? = null
    private var lastHandledElapsedMs: Long = 0L

    fun setMonitorRunning(running: Boolean) {
        _isMonitorRunning.value = running
    }

    fun recordRingingSub(subscriptionId: Int, nowElapsedMs: Long = SystemClock.elapsedRealtime()) {
        synchronized(lock) {
            lastRingingSubId = subscriptionId
            lastRingingElapsedMs = nowElapsedMs
        }
    }

    fun recentRingingAgeMs(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Long {
        val last = lastRingingElapsedMs
        if (last == 0L) return Long.MAX_VALUE
        return nowElapsedMs - last
    }

    fun setPendingCall(call: PendingScreenedCall) {
        synchronized(lock) {
            pendingCall = call
        }
    }

    fun peekPendingCallIfFresh(
        maxAgeMs: Long = 5_000L,
        nowElapsedMs: Long = SystemClock.elapsedRealtime()
    ): PendingScreenedCall? {
        synchronized(lock) {
            val current = pendingCall ?: return null
            val age = nowElapsedMs - current.timestampElapsedMs
            return if (age in 0..maxAgeMs) {
                current
            } else {
                pendingCall = null
                null
            }
        }
    }

    /**
     * Atomically consumes a pending Anti-Voicemail decision regardless of which SIM's
     * TelephonyCallback fires first on Dual-SIM OEMs (the target SIM is already locked in
     * [PendingScreenedCall.forceAntiVoicemailForSubId]).
     */
    fun consumeAntiVoicemailCallIfFresh(
        maxAgeMs: Long = 5_000L,
        nowElapsedMs: Long = SystemClock.elapsedRealtime()
    ): PendingScreenedCall? {
        synchronized(lock) {
            val current = pendingCall ?: return null
            val age = nowElapsedMs - current.timestampElapsedMs
            if (age !in 0..maxAgeMs) {
                pendingCall = null
                return null
            }
            if (current.forceAntiVoicemailForSubId != null) {
                pendingCall = null
                return current
            }
            return null
        }
    }

    fun consumeFallbackCallIfFresh(
        maxAgeMs: Long = 5_000L,
        nowElapsedMs: Long = SystemClock.elapsedRealtime()
    ): PendingScreenedCall? {
        synchronized(lock) {
            val current = pendingCall ?: return null
            val age = nowElapsedMs - current.timestampElapsedMs
            if (age !in 0..maxAgeMs) {
                pendingCall = null
                return null
            }
            if (current.needsFallbackDecision) {
                pendingCall = null
                return current
            }
            return null
        }
    }

    /**
     * Marks an incoming call as handled to prevent duplicate evaluation/logging when
     * CallScreeningService, PHONE_STATE broadcast, and per-SIM TelephonyCallbacks overlap.
     * Returns true if this is a NEW call that should be processed; false if already handled.
     */
    fun markCallHandledIfNew(
        phoneNumber: String?,
        isPrivate: Boolean,
        windowMs: Long = 5_000L,
        nowElapsedMs: Long = SystemClock.elapsedRealtime()
    ): Boolean {
        val key = buildCallKey(phoneNumber, isPrivate)
        synchronized(lock) {
            if (lastHandledKey == key && (nowElapsedMs - lastHandledElapsedMs) in 0..windowMs) {
                return false
            }
            lastHandledKey = key
            lastHandledElapsedMs = nowElapsedMs
            return true
        }
    }

    fun wasRecentlyHandled(
        phoneNumber: String?,
        isPrivate: Boolean,
        windowMs: Long = 5_000L,
        nowElapsedMs: Long = SystemClock.elapsedRealtime()
    ): Boolean {
        val key = buildCallKey(phoneNumber, isPrivate)
        synchronized(lock) {
            return lastHandledKey == key && (nowElapsedMs - lastHandledElapsedMs) in 0..windowMs
        }
    }

    private fun buildCallKey(phoneNumber: String?, isPrivate: Boolean): String {
        if (isPrivate) return "PRIVATE"
        val digits = PhoneNumberMatcher.normalizeDigits(phoneNumber)
        return if (digits.length >= 10) digits.takeLast(10) else digits.ifBlank { "UNKNOWN" }
    }

    fun showBlockedCallNotification(
        displayCaller: String,
        simLabel: String,
        reason: String,
        outcome: CallOutcome
    ) {
        val ctx = context ?: return
        val manager = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            BLOCKED_CHANNEL_ID,
            ctx.getString(R.string.channel_blocked_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = ctx.getString(R.string.channel_blocked_desc)
        }
        manager.createNotificationChannel(channel)

        val openIntent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            ctx,
            2001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (outcome == CallOutcome.BLOCKED_ANTI_VOICEMAIL) {
            "Llamada colgada (anti-buzón): $displayCaller"
        } else {
            "Llamada bloqueada: $displayCaller"
        }

        val notification = NotificationCompat.Builder(ctx, BLOCKED_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_shield_notif)
            .setContentTitle(title)
            .setContentText("$simLabel • $reason")
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        val notifId = (System.currentTimeMillis() % 100_000).toInt() + 5000
        manager.notify(notifId, notification)
    }

    companion object {
        private const val BLOCKED_CHANNEL_ID = "simguard_blocked_calls"
    }
}
