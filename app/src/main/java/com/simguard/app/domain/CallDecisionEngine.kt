package com.simguard.app.domain

import java.time.LocalDateTime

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
        isRepeatedCall: Boolean = false
    ): CallDecision {
        // 0. Emergency calls and post-911 callback window ALWAYS pass (highest safety priority)
        if (isEmergency) {
            return CallDecision(
                shouldBlock = false,
                blockAction = simRule.blockAction,
                outcome = CallOutcome.ALLOWED,
                reason = "Llamada de emergencia"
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
                val tag = whitelisted.label.ifBlank { "Lista blanca" }
                return CallDecision(
                    shouldBlock = false,
                    blockAction = simRule.blockAction,
                    outcome = CallOutcome.ALLOWED,
                    reason = "Permitido ($tag)"
                )
            }

            // Blacklist blocks even if in contacts, recently dialed, repeated, or line is ALLOW_ALL
            val blacklisted = applicableRules.firstOrNull { rule ->
                rule.type == NumberRuleType.BLACKLIST &&
                    PhoneNumberMatcher.matches(incomingNumber, rule.normalizedDigits)
            }
            if (blacklisted != null) {
                val tag = blacklisted.label.ifBlank { "Lista negra" }
                return blockDecision(simRule.blockAction, "Bloqueado ($tag)")
            }
        }

        // 2. Determine active mode taking optional schedule into account
        val outsideSchedule = simRule.schedule.enabled && !isWithinSchedule(simRule.schedule, now)
        val effectiveMode = if (outsideSchedule) {
            simRule.schedule.outsideScheduleMode
        } else {
            simRule.mode
        }
        val scheduleSuffix = if (outsideSchedule) " (fuera de horario)" else ""

        // 3. Handle private / hidden numbers
        if (isPrivateNumber) {
            return if (effectiveMode == FilterMode.BLOCK_ALL || simRule.blockPrivateNumbers) {
                blockDecision(simRule.blockAction, "Número privado bloqueado$scheduleSuffix")
            } else {
                CallDecision(
                    shouldBlock = false,
                    blockAction = simRule.blockAction,
                    outcome = CallOutcome.ALLOWED,
                    reason = "Número privado permitido$scheduleSuffix"
                )
            }
        }

        // 4. Evaluate effective filter mode + smart exceptions for CONTACTS_ONLY
        return when (effectiveMode) {
            FilterMode.ALLOW_ALL -> CallDecision(
                shouldBlock = false,
                blockAction = simRule.blockAction,
                outcome = CallOutcome.ALLOWED,
                reason = "Línea sin bloqueo"
            )

            FilterMode.CONTACTS_ONLY -> {
                when {
                    isInContacts -> CallDecision(
                        shouldBlock = false,
                        blockAction = simRule.blockAction,
                        outcome = CallOutcome.ALLOWED,
                        reason = "Contacto en agenda$scheduleSuffix"
                    )

                    isRecentlyDialed -> CallDecision(
                        shouldBlock = false,
                        blockAction = simRule.blockAction,
                        outcome = CallOutcome.ALLOWED,
                        reason = "Le marcaste recientemente$scheduleSuffix"
                    )

                    isRepeatedCall -> CallDecision(
                        shouldBlock = false,
                        blockAction = simRule.blockAction,
                        outcome = CallOutcome.ALLOWED,
                        reason = "Llamada repetida (urgencia)$scheduleSuffix"
                    )

                    else -> blockDecision(simRule.blockAction, "No está en agenda$scheduleSuffix")
                }
            }

            FilterMode.BLOCK_ALL -> {
                blockDecision(
                    simRule.blockAction,
                    if (outsideSchedule) "Bloqueado fuera de horario" else "Bloqueo total en esta línea"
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
