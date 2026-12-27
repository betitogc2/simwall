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
 * Shared coordinator bridging [SimGuardCallScreeningService], [CallStateReceiver],
 * and [DualSimMonitorService].
 * Thread-safe, persisted in SharedPreferences for process-restart resilience, and
 * immune to Samsung/OEM Dual-SIM callback races.
 */
class CallStateCoordinator(private val context: Context?) {

    private val lock = Any()
    private val prefs = context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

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

    @Volatile
    private var inMemoryAntiVoicemail: PersistedAntiVoicemailCall? = null

    private var answeredTimestampMs: Long = 0L
    private var hungUpTimestampMs: Long = 0L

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

    /**
     * Persists an Anti-Voicemail decision so static [CallStateReceiver] can execute
     * answer-and-hangup reliably even if the process restarts or Doze pauses background services.
     */
    fun persistAntiVoicemailCall(call: PersistedAntiVoicemailCall) {
        synchronized(lock) {
            inMemoryAntiVoicemail = call
            prefs?.edit()
                ?.putString(KEY_AV_RAW_NUMBER, call.rawNumber)
                ?.putString(KEY_AV_DIGITS, call.normalizedDigits)
                ?.putBoolean(KEY_AV_PRIVATE, call.isPrivate)
                ?.putString(KEY_AV_CONTACT, call.contactName ?: "")
                ?.putInt(KEY_AV_SUB_ID, call.subscriptionId)
                ?.putString(KEY_AV_SIM_LABEL, call.simLabel)
                ?.putBoolean(KEY_AV_EMBEDDED, call.isEmbedded)
                ?.putString(KEY_AV_REASON, call.reason)
                ?.putLong(KEY_AV_TIMESTAMP, call.timestampMs)
                ?.commit()
        }
    }

    fun getPersistedAntiVoicemailIfFresh(
        incomingNumber: String? = null,
        maxAgeMs: Long = 6_000L,
        nowWallMs: Long = System.currentTimeMillis()
    ): PersistedAntiVoicemailCall? {
        synchronized(lock) {
            val candidate = inMemoryAntiVoicemail ?: loadPersistedAntiVoicemail() ?: return null
            val age = nowWallMs - candidate.timestampMs
            if (age !in 0..maxAgeMs) {
                clearPersistedAntiVoicemailLocked()
                return null
            }
            return if (candidate.matchesIncoming(incomingNumber)) candidate else null
        }
    }

    fun tryMarkAntiVoicemailAnswered(timestampMs: Long): Boolean {
        synchronized(lock) {
            if (answeredTimestampMs == timestampMs) return false
            answeredTimestampMs = timestampMs
            return true
        }
    }

    fun consumeAntiVoicemailHangupIfPending(timestampMs: Long): Boolean {
        synchronized(lock) {
            if (hungUpTimestampMs == timestampMs) return false
            hungUpTimestampMs = timestampMs
            clearPersistedAntiVoicemailLocked()
            return true
        }
    }

    private fun loadPersistedAntiVoicemail(): PersistedAntiVoicemailCall? {
        val p = prefs ?: return null
        val ts = p.getLong(KEY_AV_TIMESTAMP, 0L)
        if (ts == 0L) return null
        return PersistedAntiVoicemailCall(
            rawNumber = p.getString(KEY_AV_RAW_NUMBER, "").orEmpty(),
            normalizedDigits = p.getString(KEY_AV_DIGITS, "").orEmpty(),
            isPrivate = p.getBoolean(KEY_AV_PRIVATE, false),
            contactName = p.getString(KEY_AV_CONTACT, "").orEmpty().ifBlank { null },
            subscriptionId = p.getInt(KEY_AV_SUB_ID, -1),
            simLabel = p.getString(KEY_AV_SIM_LABEL, "SIM").orEmpty(),
            isEmbedded = p.getBoolean(KEY_AV_EMBEDDED, false),
            reason = p.getString(KEY_AV_REASON, "").orEmpty(),
            timestampMs = ts
        )
    }

    private fun clearPersistedAntiVoicemailLocked() {
        inMemoryAntiVoicemail = null
        prefs?.edit()?.clear()?.apply()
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
     * CallScreeningService, CallStateReceiver, and per-SIM TelephonyCallbacks overlap.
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
            ctx.getString(R.string.notif_blocked_anti_voicemail_title, displayCaller)
        } else {
            ctx.getString(R.string.notif_blocked_title, displayCaller)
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

    fun cancelBlockedCallNotifications() {
        val ctx = context ?: return
        val manager = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching {
            manager.activeNotifications
                .filter { it.notification.channelId == BLOCKED_CHANNEL_ID }
                .forEach { manager.cancel(it.id) }
        }
    }

    companion object {
        private const val BLOCKED_CHANNEL_ID = "simguard_blocked_calls"
        private const val PREFS_NAME = "simguard_temp_call_state"
        private const val KEY_AV_RAW_NUMBER = "av_raw_number"
        private const val KEY_AV_DIGITS = "av_digits"
        private const val KEY_AV_PRIVATE = "av_private"
        private const val KEY_AV_CONTACT = "av_contact"
        private const val KEY_AV_SUB_ID = "av_sub_id"
        private const val KEY_AV_SIM_LABEL = "av_sim_label"
        private const val KEY_AV_EMBEDDED = "av_embedded"
        private const val KEY_AV_REASON = "av_reason"
        private const val KEY_AV_TIMESTAMP = "av_timestamp"
    }
}
