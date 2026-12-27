package com.simguard.app.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.simguard.app.R
import com.simguard.app.domain.BlockAction
import com.simguard.app.domain.CallOutcome
import com.simguard.app.domain.DecisionReasonStrings
import com.simguard.app.domain.FilterMode
import com.simguard.app.domain.NumberRuleType
import com.simguard.app.domain.SimInfoUi

fun FilterMode.localizedLabel(context: Context): String = when (this) {
    FilterMode.ALLOW_ALL -> context.getString(R.string.mode_allow_all)
    FilterMode.CONTACTS_ONLY -> context.getString(R.string.mode_contacts_only)
    FilterMode.BLOCK_ALL -> context.getString(R.string.mode_block_all)
}

@Composable
fun FilterMode.localizedLabel(): String = when (this) {
    FilterMode.ALLOW_ALL -> stringResource(R.string.mode_allow_all)
    FilterMode.CONTACTS_ONLY -> stringResource(R.string.mode_contacts_only)
    FilterMode.BLOCK_ALL -> stringResource(R.string.mode_block_all)
}

@Composable
fun FilterMode.localizedShortDescription(): String = when (this) {
    FilterMode.ALLOW_ALL -> stringResource(R.string.mode_allow_all_desc)
    FilterMode.CONTACTS_ONLY -> stringResource(R.string.mode_contacts_only_desc)
    FilterMode.BLOCK_ALL -> stringResource(R.string.mode_block_all_desc)
}

@Composable
fun BlockAction.localizedLabel(): String = when (this) {
    BlockAction.REJECT -> stringResource(R.string.action_reject)
    BlockAction.ANSWER_AND_HANGUP -> stringResource(R.string.action_anti_voicemail)
}

@Composable
fun BlockAction.localizedDescription(): String = when (this) {
    BlockAction.REJECT -> stringResource(R.string.action_reject_desc)
    BlockAction.ANSWER_AND_HANGUP -> stringResource(R.string.action_anti_voicemail_desc)
}

@Composable
fun NumberRuleType.localizedLabel(): String = when (this) {
    NumberRuleType.WHITELIST -> stringResource(R.string.rule_whitelist)
    NumberRuleType.BLACKLIST -> stringResource(R.string.rule_blacklist)
}

fun CallOutcome.localizedLabel(context: Context): String = when (this) {
    CallOutcome.ALLOWED -> context.getString(R.string.outcome_allowed)
    CallOutcome.BLOCKED_REJECT -> context.getString(R.string.outcome_blocked)
    CallOutcome.BLOCKED_ANTI_VOICEMAIL -> context.getString(R.string.outcome_anti_voicemail)
}

@Composable
fun CallOutcome.localizedLabel(): String = when (this) {
    CallOutcome.ALLOWED -> stringResource(R.string.outcome_allowed)
    CallOutcome.BLOCKED_REJECT -> stringResource(R.string.outcome_blocked)
    CallOutcome.BLOCKED_ANTI_VOICEMAIL -> stringResource(R.string.outcome_anti_voicemail)
}

fun SimInfoUi.localizedTypeBadge(context: Context): String =
    if (isEmbedded) context.getString(R.string.sim_type_esim) else context.getString(R.string.sim_type_physical)

@Composable
fun SimInfoUi.localizedTypeBadge(): String =
    if (isEmbedded) stringResource(R.string.sim_type_esim) else stringResource(R.string.sim_type_physical)

fun SimInfoUi.localizedTitle(context: Context): String {
    val base = displayName.ifBlank {
        carrierName.ifBlank { context.getString(R.string.sim_fallback_name, slotIndex + 1) }
    }
    return "$base (${localizedTypeBadge(context)})"
}

@Composable
fun SimInfoUi.localizedTitle(): String {
    val base = displayName.ifBlank {
        carrierName.ifBlank { stringResource(R.string.sim_fallback_name, slotIndex + 1) }
    }
    return "$base (${localizedTypeBadge()})"
}

fun DecisionReasonStrings.Companion.fromContext(context: Context): DecisionReasonStrings =
    DecisionReasonStrings(
        emergencyCall = context.getString(R.string.reason_emergency),
        whitelistDefault = context.getString(R.string.rule_whitelist),
        allowedTagFormat = context.getString(R.string.reason_allowed_tag),
        blacklistDefault = context.getString(R.string.rule_blacklist),
        blockedTagFormat = context.getString(R.string.reason_blocked_tag),
        outsideScheduleSuffix = context.getString(R.string.reason_outside_schedule_suffix),
        privateBlocked = context.getString(R.string.reason_private_blocked),
        privateAllowed = context.getString(R.string.reason_private_allowed),
        lineAllowAll = context.getString(R.string.reason_allow_all),
        inContacts = context.getString(R.string.reason_in_contacts),
        recentlyDialed = context.getString(R.string.reason_recently_dialed),
        repeatedCall = context.getString(R.string.reason_repeated_call),
        notInContacts = context.getString(R.string.reason_not_in_contacts),
        blockedOutsideSchedule = context.getString(R.string.reason_blocked_outside_schedule),
        blockAllOnLine = context.getString(R.string.reason_block_all)
    )
