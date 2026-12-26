package com.simguard.app.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.telecom.Call
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.simguard.app.domain.PhoneNumberMatcher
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
    private val telecomManager =
        context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager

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
        // 1. Official SubscriptionManager.getPhoneNumber (API 33+) or SubscriptionInfo.number (API 29-32)
        try {
            val num = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                subscriptionManager.getPhoneNumber(info.subscriptionId)
            } else {
                @Suppress("DEPRECATION")
                info.number
            }
            if (!num.isNullOrBlank()) return num.trim()
        } catch (_: Exception) {
            // Continue with fallbacks
        }

        // 2. Per-subscription TelephonyManager.line1Number (often populated on Samsung / OEM builds)
        try {
            @Suppress("DEPRECATION")
            val line1 = telephonyManager.createForSubscriptionId(info.subscriptionId).line1Number
            if (!line1.isNullOrBlank()) return line1.trim()
        } catch (_: Exception) {
            // Continue with TelecomManager fallback
        }

        // 3. TelecomManager PhoneAccount address matched by subscriptionId (API 30+)
        try {
            val handles = telecomManager.callCapablePhoneAccounts
            for (handle in handles) {
                val matchedSubId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    try {
                        telephonyManager.getSubscriptionId(handle)
                    } catch (_: Exception) {
                        SubscriptionManager.INVALID_SUBSCRIPTION_ID
                    }
                } else {
                    SubscriptionManager.INVALID_SUBSCRIPTION_ID
                }
                if (matchedSubId == info.subscriptionId || handle.id == info.subscriptionId.toString()) {
                    val addr = telecomManager.getPhoneAccount(handle)?.address?.schemeSpecificPart
                    if (!addr.isNullOrBlank()) return addr.trim()
                }
            }
        } catch (_: Exception) {
            // Ignore
        }

        return null
    }

    /**
     * Multi-layer SIM resolver for incoming calls during CallScreeningService:
     * 1) Direct Call.Details.accountHandle -> TelephonyManager.getSubscriptionId / PhoneAccount label, address, slot
     * 2) Call.Details.extras (OEM-specific subscription/slot keys on Samsung/Qualcomm/MTK)
     * 3) Single-SIM shortcut when only one active SIM is present
     * 4) Recent unique per-SIM ringing cache from DualSimMonitorService (broadcast extras or unique callback)
     * 5) Live per-SIM TelephonyManager.createForSubscriptionId(subId).callStateForSubscription (API 31+)
     */
    @SuppressLint("MissingPermission")
    fun resolveIncomingSim(
        callDetails: Call.Details,
        activeSims: List<SimInfoUi>,
        recentRingingSubId: Int?,
        recentRingingAgeMs: Long
    ): ResolvedSim {
        if (activeSims.isEmpty()) {
            return ResolvedSim(null, context.getString(com.simguard.app.R.string.method_no_perms_sims))
        }

        // Layer 1: Direct PhoneAccountHandle from Call.Details
        val accountHandle: PhoneAccountHandle? = callDetails.accountHandle
        if (accountHandle != null) {
            resolveSimFromHandle(accountHandle, activeSims)?.let { return it }
        }

        // Layer 2: OEM extras inside Call.Details.extras (e.g. Samsung / Qualcomm / MediaTek)
        callDetails.extras?.let { extras ->
            resolveSimFromBundle(extras, activeSims, source = "CallDetails.extras")?.let { return it }
        }

        // Single active SIM shortcut
        if (activeSims.size == 1) {
            return ResolvedSim(activeSims.first(), context.getString(com.simguard.app.R.string.method_single_sim))
        }

        // Layer 3: Recent unique ringing SIM reported by DualSimMonitorService
        if (recentRingingSubId != null && recentRingingAgeMs in 0..2500L) {
            val matched = activeSims.firstOrNull { it.subscriptionId == recentRingingSubId }
            if (matched != null) {
                return ResolvedSim(matched, context.getString(com.simguard.app.R.string.method_per_sim_monitor))
            }
        }

        // Layer 4: Query live per-SIM call state (API 31+) with brief polling window (<= 140ms)
        findUniqueRingingSimByCallState(activeSims, attempts = 4, delayMs = 35L)?.let { sim ->
            return ResolvedSim(sim, "callStateForSub")
        }

        return ResolvedSim(null, context.getString(com.simguard.app.R.string.method_deferred_monitor))
    }

    /**
     * Queries each active SIM's live callStateForSubscription (API 31+).
     * Only returns a match when EXACTLY ONE SIM reports CALL_STATE_RINGING
     * (protects against OEMs that report RINGING on all SIMs simultaneously).
     */
    @SuppressLint("MissingPermission")
    fun findUniqueRingingSimByCallState(
        activeSims: List<SimInfoUi>,
        attempts: Int = 3,
        delayMs: Long = 40L
    ): SimInfoUi? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !hasPhoneStatePermission()) return null
        repeat(attempts) { attempt ->
            val ringingSims = activeSims.filter { sim ->
                try {
                    telephonyManager.createForSubscriptionId(sim.subscriptionId)
                        .callStateForSubscription == TelephonyManager.CALL_STATE_RINGING
                } catch (_: Exception) {
                    false
                }
            }
            if (ringingSims.size == 1) {
                return ringingSims.first()
            }
            if (attempt < attempts - 1 && delayMs > 0L) {
                try {
                    Thread.sleep(delayMs)
                } catch (_: InterruptedException) {
                    return null
                }
            }
        }
        return null
    }

    /**
     * Extracts the ringing SIM from Samsung/Android ACTION_PHONE_STATE_CHANGED broadcast extras.
     */
    fun resolveSimFromPhoneStateIntent(
        intent: Intent,
        activeSims: List<SimInfoUi>
    ): ResolvedSim? {
        val extras = intent.extras ?: return null
        return resolveSimFromBundle(extras, activeSims, source = "PHONE_STATE")
    }

    @SuppressLint("MissingPermission")
    private fun resolveSimFromHandle(
        handle: PhoneAccountHandle,
        activeSims: List<SimInfoUi>
    ): ResolvedSim? {
        // 1a. Official API 30+ TelephonyManager.getSubscriptionId(handle)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasPhoneStatePermission()) {
            try {
                val subId = telephonyManager.getSubscriptionId(handle)
                if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                    activeSims.firstOrNull { it.subscriptionId == subId }?.let {
                        return ResolvedSim(it, "accountHandle(subId)")
                    }
                }
            } catch (_: Exception) {
                // Continue with fallbacks
            }
        }

        // 1b. PhoneAccount metadata (label, shortDescription, address/phoneNumber, extras)
        val phoneAccount: PhoneAccount? = try {
            telecomManager.getPhoneAccount(handle)
        } catch (_: Exception) {
            null
        }
        if (phoneAccount != null) {
            phoneAccount.extras?.let { extras ->
                resolveSimFromBundle(extras, activeSims, source = "PhoneAccount.extras")?.let { return it }
            }

            // Match by SIM's own phone number
            val accountAddress = phoneAccount.address?.schemeSpecificPart
            if (!accountAddress.isNullOrBlank()) {
                val addrDigits = PhoneNumberMatcher.normalizeDigits(accountAddress)
                if (addrDigits.length >= 7) {
                    activeSims.firstOrNull { sim ->
                        !sim.phoneNumber.isNullOrBlank() &&
                            PhoneNumberMatcher.matches(sim.phoneNumber, addrDigits)
                    }?.let { return ResolvedSim(it, context.getString(com.simguard.app.R.string.method_phone_account_number)) }
                }
            }

            // Match by unique label / carrier name (e.g. "Telcel" vs "AT&T")
            val labelText = listOfNotNull(
                phoneAccount.label?.toString(),
                phoneAccount.shortDescription?.toString()
            ).joinToString(" ").trim()
            if (labelText.isNotBlank()) {
                val labelMatches = activeSims.filter { sim ->
                    (sim.displayName.isNotBlank() && labelText.contains(sim.displayName, ignoreCase = true)) ||
                        (sim.carrierName.isNotBlank() && labelText.contains(sim.carrierName, ignoreCase = true))
                }
                if (labelMatches.size == 1) {
                    return ResolvedSim(labelMatches.first(), context.getString(com.simguard.app.R.string.method_phone_account_label))
                }
            }
        }

        // 1c. Raw handle.id matching (subscriptionId, iccId, or callCapablePhoneAccounts index)
        val handleId = handle.id.orEmpty().trim()
        if (handleId.isNotBlank()) {
            activeSims.firstOrNull { it.subscriptionId.toString() == handleId }?.let {
                return ResolvedSim(it, "accountHandle(id)")
            }

            try {
                val infos = subscriptionManager.activeSubscriptionInfoList.orEmpty()
                infos.firstOrNull { info ->
                    val icc = info.iccId
                    !icc.isNullOrBlank() && (handleId.equals(icc, ignoreCase = true) || handleId.contains(icc, ignoreCase = true))
                }?.let { info ->
                    activeSims.firstOrNull { it.subscriptionId == info.subscriptionId }?.let {
                        return ResolvedSim(it, "accountHandle(iccId)")
                    }
                }
            } catch (_: Exception) {
                // Ignore
            }

            // Match against TelecomManager.callCapablePhoneAccounts order (matches slot order on many OEMs)
            if (hasPhoneStatePermission()) {
                try {
                    val accounts = telecomManager.callCapablePhoneAccounts
                    val handleIdx = accounts.indexOfFirst { it == handle || it.id == handleId }
                    if (handleIdx >= 0 && accounts.size == activeSims.size) {
                        val simsBySlot = activeSims.sortedBy { it.slotIndex }
                        return ResolvedSim(simsBySlot[handleIdx], "PhoneAccount(slotIndex)")
                    }
                } catch (_: Exception) {
                    // Ignore
                }
            }
        }

        return null
    }

    private fun resolveSimFromBundle(
        extras: Bundle,
        activeSims: List<SimInfoUi>,
        source: String
    ): ResolvedSim? {
        // Check nested PhoneAccountHandle first
        @Suppress("DEPRECATION")
        val nestedHandle = extras.getParcelable<PhoneAccountHandle>("android.telecom.extra.PHONE_ACCOUNT_HANDLE")
        if (nestedHandle != null) {
            resolveSimFromHandle(nestedHandle, activeSims)?.let { return it }
        }

        // Check known Android / Samsung / Qualcomm / MediaTek subscriptionId extra keys
        val subIdKeys = listOf(
            "android.telephony.extra.SUBSCRIPTION_INDEX",
            "subscription",
            "subId",
            "sub_id",
            "subscription_id",
            "com.android.phone.extra.subId",
            "sec_sub_id"
        )
        for (key in subIdKeys) {
            val subId = readIntExtra(extras, key)
            if (subId != null && subId > 0) {
                activeSims.firstOrNull { it.subscriptionId == subId }?.let {
                    return ResolvedSim(it, "$source($key=$subId)")
                }
            }
        }

        // Check known SIM slot index keys (0 = Slot 1, 1 = Slot 2)
        val slotKeys = listOf(
            "android.telephony.extra.SLOT_INDEX",
            "slot",
            "simSlot",
            "sim_slot",
            "phone",
            "simId",
            "com.android.phone.extra.slot",
            "sim_id"
        )
        for (key in slotKeys) {
            val slot = readIntExtra(extras, key)
            if (slot != null && slot >= 0) {
                activeSims.firstOrNull { it.slotIndex == slot }?.let {
                    return ResolvedSim(it, "$source($key=$slot)")
                }
            }
        }

        return null
    }

    private fun readIntExtra(extras: Bundle, key: String): Int? {
        if (!extras.containsKey(key)) return null
        @Suppress("DEPRECATION")
        val value = extras.get(key) ?: return null
        return when (value) {
            is Int -> value
            is Long -> value.toInt()
            is String -> value.toIntOrNull()
            else -> null
        }
    }
}
