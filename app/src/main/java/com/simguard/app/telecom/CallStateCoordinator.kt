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
 */
class CallStateCoordinator(private val context: Context) {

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

    fun setMonitorRunning(running: Boolean) {
        _isMonitorRunning.value = running
    }

    fun recordRingingSub(subscriptionId: Int) {
        lastRingingSubId = subscriptionId
        lastRingingElapsedMs = SystemClock.elapsedRealtime()
    }

    fun recentRingingAgeMs(): Long {
        if (lastRingingElapsedMs == 0L) return Long.MAX_VALUE
        return SystemClock.elapsedRealtime() - lastRingingElapsedMs
    }

    fun setPendingCall(call: PendingScreenedCall) {
        pendingCall = call
    }

    fun consumePendingCallIfFresh(maxAgeMs: Long = 4_000L): PendingScreenedCall? {
        val current = pendingCall ?: return null
        val age = SystemClock.elapsedRealtime() - current.timestampElapsedMs
        return if (age in 0..maxAgeMs) {
            pendingCall = null
            current
        } else {
            pendingCall = null
            null
        }
    }

    fun showBlockedCallNotification(
        displayCaller: String,
        simLabel: String,
        reason: String,
        outcome: CallOutcome
    ) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            BLOCKED_CHANNEL_ID,
            context.getString(R.string.channel_blocked_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.channel_blocked_desc)
        }
        manager.createNotificationChannel(channel)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            2001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (outcome == CallOutcome.BLOCKED_ANTI_VOICEMAIL) {
            "Llamada colgada (anti-buzón): $displayCaller"
        } else {
            "Llamada bloqueada: $displayCaller"
        }

        val notification = NotificationCompat.Builder(context, BLOCKED_CHANNEL_ID)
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
