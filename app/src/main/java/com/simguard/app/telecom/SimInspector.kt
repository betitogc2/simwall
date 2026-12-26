package com.simguard.app.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telecom.Call
import android.telecom.PhoneAccountHandle
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.simguard.app.domain.SimInfoUi

data class ResolvedSim(
    val sim: SimInfoUi?,
    val method: String
)

class SimInspector(private val context: Context) {

    private val subscriptionManager =
        context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as SubscriptionManager
    private val telephonyManager =
        context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager

    fun hasPhoneStatePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun getActiveSims(): List<SimInfoUi> {
        if (!hasPhoneStatePermission()) return emptyList()
        return try {
            val list: List<SubscriptionInfo> = subscriptionManager.activeSubscriptionInfoList.orEmpty()
            list.map { info ->
                val phoneNum = readPhoneNumberSafely(info)
                SimInfoUi(
                    subscriptionId = info.subscriptionId,
                    slotIndex = info.simSlotIndex,
                    displayName = info.displayName?.toString().orEmpty(),
                    carrierName = info.carrierName?.toString().orEmpty(),
                    phoneNumber = phoneNum,
                    isEmbedded = info.isEmbedded
                )
            }.sortedWith(compareBy<SimInfoUi> { it.isEmbedded }.thenBy { it.slotIndex })
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    @SuppressLint("MissingPermission")
    private fun readPhoneNumberSafely(info: SubscriptionInfo): String? {
        return try {
            val num = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                subscriptionManager.getPhoneNumber(info.subscriptionId)
            } else {
                @Suppress("DEPRECATION")
                info.number
            }
            num?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Multi-layer SIM resolver for incoming calls during CallScreeningService:
     * 1) Direct Call.Details.accountHandle -> TelephonyManager.getSubscriptionId(handle)
     * 2) Recent per-SIM TelephonyCallback RINGING cache from DualSimMonitorService
     * 3) Live per-SIM TelephonyManager.createForSubscriptionId(subId).callStateForSubscription (API 31+)
     * 4) Single-SIM shortcut when only one active SIM is present on the phone
     */
    @SuppressLint("MissingPermission")
    fun resolveIncomingSim(
        callDetails: Call.Details,
        activeSims: List<SimInfoUi>,
        recentRingingSubId: Int?,
        recentRingingAgeMs: Long
    ): ResolvedSim {
        if (activeSims.isEmpty()) {
            return ResolvedSim(null, "Sin permisos/SIMs")
        }

        // Layer 1: Direct PhoneAccountHandle from Call.Details
        val accountHandle: PhoneAccountHandle? = callDetails.accountHandle
        if (accountHandle != null) {
            val subIdFromHandle = resolveSubscriptionIdFromHandle(accountHandle, activeSims)
            if (subIdFromHandle != null) {
                val matched = activeSims.firstOrNull { it.subscriptionId == subIdFromHandle }
                if (matched != null) {
                    return ResolvedSim(matched, "accountHandle")
                }
            }
        }

        // Single active SIM shortcut
        if (activeSims.size == 1) {
            return ResolvedSim(activeSims.first(), "SIM única activa")
        }

        // Layer 2: Recent per-SIM TelephonyCallback RINGING event
        if (recentRingingSubId != null && recentRingingAgeMs in 0..2500L) {
            val matched = activeSims.firstOrNull { it.subscriptionId == recentRingingSubId }
            if (matched != null) {
                return ResolvedSim(matched, "TelephonyCallback")
            }
        }

        // Layer 3: Query live per-SIM call state (API 31+) with brief polling window (<= 140ms)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hasPhoneStatePermission()) {
            repeat(4) { attempt ->
                val ringingSims = activeSims.filter { sim ->
                    try {
                        telephonyManager.createForSubscriptionId(sim.subscriptionId)
                            .callStateForSubscription == TelephonyManager.CALL_STATE_RINGING
                    } catch (_: Exception) {
                        false
                    }
                }
                if (ringingSims.size == 1) {
                    return ResolvedSim(ringingSims.first(), "callStateForSub")
                }
                if (attempt < 3) {
                    try {
                        Thread.sleep(35L)
                    } catch (_: InterruptedException) {
                        return@repeat
                    }
                }
            }
        }

        return ResolvedSim(null, "Diferido a monitor por SIM")
    }

    @SuppressLint("MissingPermission")
    private fun resolveSubscriptionIdFromHandle(
        handle: PhoneAccountHandle,
        activeSims: List<SimInfoUi>
    ): Int? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasPhoneStatePermission()) {
            try {
                val subId = telephonyManager.getSubscriptionId(handle)
                if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                    return subId
                }
            } catch (_: Exception) {
                // Fall back to ID string matching
            }
        }

        val handleId = handle.id.orEmpty()
        if (handleId.isNotBlank()) {
            // Exact subscriptionId string match
            activeSims.firstOrNull { it.subscriptionId.toString() == handleId }?.let {
                return it.subscriptionId
            }
            // Match against SubscriptionInfo.iccId if available
            try {
                val infos = subscriptionManager.activeSubscriptionInfoList.orEmpty()
                infos.firstOrNull { info ->
                    val icc = info.iccId
                    !icc.isNullOrBlank() && (handleId.equals(icc, ignoreCase = true) || handleId.contains(icc, ignoreCase = true))
                }?.let { return it.subscriptionId }
            } catch (_: Exception) {
                // Ignore
            }
        }

        return null
    }
}
