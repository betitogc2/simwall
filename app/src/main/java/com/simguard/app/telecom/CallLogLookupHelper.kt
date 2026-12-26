package com.simguard.app.telecom

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import androidx.core.content.ContextCompat
import com.simguard.app.domain.CallLogEntry
import com.simguard.app.domain.PhoneNumberMatcher

/**
 * Queries recent system CallLog entries (and SimWall's own in-app history) to power:
 * 1) Allow numbers the user recently dialed (last 7 days)
 * 2) Allow repeated urgent calls (2nd attempt within 5 minutes, even if 1st was hidden from system call log)
 */
class CallLogLookupHelper(private val context: Context) {

    fun hasCallLogPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Returns true if the user placed an outgoing call to [rawNumber] within the last [withinDays] days.
     */
    fun wasDialedRecently(
        rawNumber: String?,
        withinDays: Int = DEFAULT_DIALED_DAYS,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val targetDigits = PhoneNumberMatcher.normalizeDigits(rawNumber)
        if (targetDigits.length < 7 || !hasCallLogPermission()) return false

        val cutoffMs = nowMs - withinDays.toLong() * 24L * 60L * 60L * 1000L
        return try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.NUMBER),
                "${CallLog.Calls.TYPE} = ? AND ${CallLog.Calls.DATE} >= ?",
                arrayOf(CallLog.Calls.OUTGOING_TYPE.toString(), cutoffMs.toString()),
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                val numIdx = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                if (numIdx < 0) return false
                var scanned = 0
                while (cursor.moveToNext() && scanned < 250) {
                    scanned++
                    val logged = cursor.getString(numIdx)
                    if (PhoneNumberMatcher.matches(logged, targetDigits)) {
                        return true
                    }
                }
                false
            } ?: false
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Returns true if [rawNumber] already attempted to call within the last [withinMinutes] minutes
     * (and at least [minGapSeconds] seconds ago to avoid double-counting the same call event).
     * Checks both SimWall's local history (works even when skipSystemCallLog is enabled!) and
     * Android's system CallLog.
     */
    fun hasRecentIncomingAttempt(
        rawNumber: String?,
        inAppHistory: List<CallLogEntry>,
        withinMinutes: Int = DEFAULT_REPEATED_MINUTES,
        minGapSeconds: Int = 5,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val targetDigits = PhoneNumberMatcher.normalizeDigits(rawNumber)
        if (targetDigits.length < 7) return false

        val cutoffMs = nowMs - withinMinutes.toLong() * 60L * 1000L
        val latestAllowedMs = nowMs - minGapSeconds.toLong() * 1000L

        // 1. Check SimWall's own history first (works even when skipSystemCallLog = true)
        val matchedInApp = inAppHistory.any { entry ->
            entry.timestampMs in cutoffMs..latestAllowedMs &&
                PhoneNumberMatcher.matches(entry.phoneNumber, targetDigits)
        }
        if (matchedInApp) return true

        // 2. Also check system CallLog (incoming / missed / rejected / blocked)
        if (!hasCallLogPermission()) return false
        return try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE),
                "${CallLog.Calls.DATE} >= ? AND ${CallLog.Calls.DATE} <= ?",
                arrayOf(cutoffMs.toString(), latestAllowedMs.toString()),
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                val numIdx = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                val typeIdx = cursor.getColumnIndex(CallLog.Calls.TYPE)
                if (numIdx < 0 || typeIdx < 0) return false
                var scanned = 0
                while (cursor.moveToNext() && scanned < 60) {
                    scanned++
                    val type = cursor.getInt(typeIdx)
                    if (type == CallLog.Calls.OUTGOING_TYPE) continue
                    val logged = cursor.getString(numIdx)
                    if (PhoneNumberMatcher.matches(logged, targetDigits)) {
                        return true
                    }
                }
                false
            } ?: false
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        const val DEFAULT_DIALED_DAYS = 7
        const val DEFAULT_REPEATED_MINUTES = 5
    }
}
