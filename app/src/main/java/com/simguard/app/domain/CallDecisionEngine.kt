package com.simguard.app.domain

import java.time.LocalDateTime

data class DecisionReasonStrings(
    val emergencyCall: String = "Emergency call",
    val whitelistDefault: String = "Allow list",
    val allowedTagFormat: String = "Allowed (%1\$s)",
    val blacklistDefault: String = "Block list",
    val blockedTagFormat: String = "Blocked (%1\$s)",
    val outsideScheduleSuffix: String = " (outside schedule)",
    val privateBlocked: String = "Private number blocked",
    val privateAllowed: String = "Private number allowed",
    val lineAllowAll: String = "Line allows all calls",
    val inContacts: String = "Saved contact",
    val recentlyDialed: String = "Recently dialed by you",
    val repeatedCall: String = "Repeated call (urgent)",
    val notInContacts: String = "Not in contacts",
    val blockedOutsideSchedule: String = "Blocked outside schedule",
    val blockAllOnLine: String = "All calls blocked on this line"
) {
    companion object
}

/**
 * Pure-Kotlin call filtering engine that evaluates emergency exemptions, per-SIM rules,
 * schedules, whitelist/blacklist exceptions, smart exceptions (recently dialed / repeated calls),
 * private caller settings, and contact status.
 */
object CallDecisionEngine {

    /**
     * Returns true when [now] falls inside the active schedule window.
     * Supports both same-day windows (e.g. 08:00–19:00) and overnight windows (e.g. 22:00–07:00).
     */
    fun isWithinSchedule(schedule: SimSchedule, now: LocalDateTime): Boolean {
        if (!schedule.enabled) return true
        if (schedule.activeDays.isEmpty()) return false

        val startMinutes = schedule.startHour * 60 + schedule.startMinute
        val endMinutes = schedule.endHour * 60 + schedule.endMinute
        val nowMinutes = now.hour * 60 + now.minute
        val todayIso = now.dayOfWeek.value // 1 = Monday .. 7 = Sunday

        return if (startMinutes <= endMinutes) {
            // Same-day range, e.g. 08:00 to 19:00
            todayIso in schedule.activeDays && nowMinutes in startMinutes until endMinutes
        } else {
            // Overnight range, e.g. 22:00 to 07:00
            val yesterdayIso = if (todayIso == 1) 7 else todayIso - 1
            (todayIso in schedule.activeDays && nowMinutes >= startMinutes) ||
                (yesterdayIso in schedule.activeDays && nowMinutes < endMinutes)
        }
    }

    fun evaluate(
        incomingNumber: String?,
        isPrivateNumber: Boolean,
        isInContacts: Boolean,
        subscriptionId: Int,
        simRule: SimRule,
        numberRules: List<NumberRule>,
        now: LocalDateTime = LocalDateTime.now(),
        isEmergency: Boolean = false,
        isRecentlyDialed: Boolean = false,
        isRepeatedCall: Boolean = false,
        strings: DecisionReasonStrings = DecisionReasonStrings()
    ): CallDecision {
        // 0. Emergency calls and post-911 callback window ALWAYS pass (highest safety priority)
        if (isEmergency) {
            return CallDecision(
                shouldBlock = false,
                blockAction = simRule.blockAction,
                outcome = CallOutcome.ALLOWED,
                reason = strings.emergencyCall
            )
        }

        // 1. Applicable manual number rules (either global or specifically for this SIM)
        val applicableRules = numberRules.filter { rule ->
            rule.subscriptionId == null || rule.subscriptionId == subscriptionId
        }

        if (!isPrivateNumber) {
            // Whitelist always wins
            val whitelisted = applicableRules.firstOrNull { rule ->
                rule.type == NumberRuleType.WHITELIST &&
                    PhoneNumberMatcher.matches(incomingNumber, rule.normalizedDigits)
            }
            if (whitelisted != null) {
                val tag = whitelisted.label.ifBlank { strings.whitelistDefault }
                return CallDecision(
                    shouldBlock = false,
                    blockAction = simRule.blockAction,
                    outcome = CallOutcome.ALLOWED,
                    reason = String.format(strings.allowedTagFormat, tag)
                )
            }

            // Blacklist blocks even if in contacts, recently dialed, repeated, or line is ALLOW_ALL
            val blacklisted = applicableRules.firstOrNull { rule ->
                rule.type == NumberRuleType.BLACKLIST &&
                    PhoneNumberMatcher.matches(incomingNumber, rule.normalizedDigits)
            }
            if (blacklisted != null) {
                val tag = blacklisted.label.ifBlank { strings.blacklistDefault }
                return blockDecision(simRule.blockAction, String.format(strings.blockedTagFormat, tag))
            }
        }

        // 2. Determine active mode taking optional schedule into account
        val outsideSchedule = simRule.schedule.enabled && !isWithinSchedule(simRule.schedule, now)
        val effectiveMode = if (outsideSchedule) {
            simRule.schedule.outsideScheduleMode
        } else {
            simRule.mode
        }
        val scheduleSuffix = if (outsideSchedule) strings.outsideScheduleSuffix else ""

        // 3. Handle private / hidden numbers
        if (isPrivateNumber) {
            return if (effectiveMode == FilterMode.BLOCK_ALL || simRule.blockPrivateNumbers) {
                blockDecision(simRule.blockAction, "${strings.privateBlocked}$scheduleSuffix")
            } else {
                CallDecision(
                    shouldBlock = false,
                    blockAction = simRule.blockAction,
                    outcome = CallOutcome.ALLOWED,
                    reason = "${strings.privateAllowed}$scheduleSuffix"
                )
            }
        }

        // 4. Evaluate effective filter mode + smart exceptions for CONTACTS_ONLY
        return when (effectiveMode) {
            FilterMode.ALLOW_ALL -> CallDecision(
                shouldBlock = false,
                blockAction = simRule.blockAction,
                outcome = CallOutcome.ALLOWED,
                reason = strings.lineAllowAll
            )

            FilterMode.CONTACTS_ONLY -> {
                when {
                    isInContacts -> CallDecision(
                        shouldBlock = false,
                        blockAction = simRule.blockAction,
                        outcome = CallOutcome.ALLOWED,
                        reason = "${strings.inContacts}$scheduleSuffix"
                    )

                    isRecentlyDialed -> CallDecision(
                        shouldBlock = false,
                        blockAction = simRule.blockAction,
                        outcome = CallOutcome.ALLOWED,
                        reason = "${strings.recentlyDialed}$scheduleSuffix"
                    )

                    isRepeatedCall -> CallDecision(
                        shouldBlock = false,
                        blockAction = simRule.blockAction,
                        outcome = CallOutcome.ALLOWED,
                        reason = "${strings.repeatedCall}$scheduleSuffix"
                    )

                    else -> blockDecision(simRule.blockAction, "${strings.notInContacts}$scheduleSuffix")
                }
            }

            FilterMode.BLOCK_ALL -> {
                blockDecision(
                    simRule.blockAction,
                    if (outsideSchedule) strings.blockedOutsideSchedule else strings.blockAllOnLine
                )
            }
        }
    }

    private fun blockDecision(action: BlockAction, reason: String): CallDecision {
        val outcome = when (action) {
            BlockAction.REJECT -> CallOutcome.BLOCKED_REJECT
            BlockAction.ANSWER_AND_HANGUP -> CallOutcome.BLOCKED_ANTI_VOICEMAIL
        }
        return CallDecision(
            shouldBlock = true,
            blockAction = action,
            outcome = outcome,
            reason = reason
        )
    }
}
