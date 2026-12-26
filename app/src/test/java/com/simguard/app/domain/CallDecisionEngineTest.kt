package com.simguard.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class CallDecisionEngineTest {

    private val personalPhysicalSim = SimInfoUi(
        subscriptionId = 1,
        slotIndex = 0,
        displayName = "Telcel",
        carrierName = "Telcel",
        phoneNumber = null,
        isEmbedded = false
    )

    private val workEsim = SimInfoUi(
        subscriptionId = 2,
        slotIndex = 1,
        displayName = "AT&T Trabajo",
        carrierName = "AT&T",
        phoneNumber = null,
        isEmbedded = true
    )

    @Test
    fun smartDefaultsMatchPhysicalPersonalAndWorkEsim() {
        val personalRule = SimRule.smartDefault(personalPhysicalSim)
        val workRule = SimRule.smartDefault(workEsim)

        assertEquals(FilterMode.CONTACTS_ONLY, personalRule.mode)
        assertTrue(personalRule.blockPrivateNumbers)

        assertEquals(FilterMode.ALLOW_ALL, workRule.mode)
        assertFalse(workRule.blockPrivateNumbers)
    }

    @Test
    fun personalSimBlocksUnknownAndPrivateWhileWorkEsimAllowsBoth() {
        val personalRule = SimRule.smartDefault(personalPhysicalSim)
            .copy(blockAction = BlockAction.ANSWER_AND_HANGUP)
        val workRule = SimRule.smartDefault(workEsim)

        // Unknown caller on personal SIM -> blocked with anti-voicemail
        val personalUnknown = CallDecisionEngine.evaluate(
            incomingNumber = "+525599998888",
            isPrivateNumber = false,
            isInContacts = false,
            subscriptionId = 1,
            simRule = personalRule,
            numberRules = emptyList()
        )
        assertTrue(personalUnknown.shouldBlock)
        assertEquals(CallOutcome.BLOCKED_ANTI_VOICEMAIL, personalUnknown.outcome)

        // Saved contact on personal SIM -> allowed
        val personalContact = CallDecisionEngine.evaluate(
            incomingNumber = "+525511112222",
            isPrivateNumber = false,
            isInContacts = true,
            subscriptionId = 1,
            simRule = personalRule,
            numberRules = emptyList()
        )
        assertFalse(personalContact.shouldBlock)

        // Private caller on personal SIM -> blocked
        val personalPrivate = CallDecisionEngine.evaluate(
            incomingNumber = null,
            isPrivateNumber = true,
            isInContacts = false,
            subscriptionId = 1,
            simRule = personalRule,
            numberRules = emptyList()
        )
        assertTrue(personalPrivate.shouldBlock)

        // Same unknown caller on work eSIM -> allowed
        val workUnknown = CallDecisionEngine.evaluate(
            incomingNumber = "+525599998888",
            isPrivateNumber = false,
            isInContacts = false,
            subscriptionId = 2,
            simRule = workRule,
            numberRules = emptyList()
        )
        assertFalse(workUnknown.shouldBlock)

        // Private caller on work eSIM -> allowed
        val workPrivate = CallDecisionEngine.evaluate(
            incomingNumber = null,
            isPrivateNumber = true,
            isInContacts = false,
            subscriptionId = 2,
            simRule = workRule,
            numberRules = emptyList()
        )
        assertFalse(workPrivate.shouldBlock)
    }

    @Test
    fun whitelistAndBlacklistRespectMexicanPrefixesAndSimScope() {
        val personalRule = SimRule.smartDefault(personalPhysicalSim)
        val workRule = SimRule.smartDefault(workEsim)

        val rules = listOf(
            NumberRule(
                id = "w1",
                rawNumber = "55 1234 5678",
                normalizedDigits = "5512345678",
                label = "Paquetería",
                type = NumberRuleType.WHITELIST,
                subscriptionId = 1 // Only for personal SIM
            ),
            NumberRule(
                id = "b1",
                rawNumber = "+52 55 8888 7777",
                normalizedDigits = "525588887777",
                label = "Spam",
                type = NumberRuleType.BLACKLIST,
                subscriptionId = null // Global
            )
        )

        // +52 format matches local 10-digit whitelist entry on personal SIM
        val whitelistedCall = CallDecisionEngine.evaluate(
            incomingNumber = "+525512345678",
            isPrivateNumber = false,
            isInContacts = false,
            subscriptionId = 1,
            simRule = personalRule,
            numberRules = rules
        )
        assertFalse(whitelistedCall.shouldBlock)

        // Global blacklist blocks even on ALLOW_ALL work eSIM
        val blacklistedOnWork = CallDecisionEngine.evaluate(
            incomingNumber = "5588887777",
            isPrivateNumber = false,
            isInContacts = false,
            subscriptionId = 2,
            simRule = workRule,
            numberRules = rules
        )
        assertTrue(blacklistedOnWork.shouldBlock)
    }

    @Test
    fun workEsimScheduleBlocksAfterHoursAndWeekends() {
        val workRule = SimRule.smartDefault(workEsim).copy(
            schedule = SimSchedule(
                enabled = true,
                activeDays = setOf(1, 2, 3, 4, 5), // Mon-Fri
                startHour = 8,
                startMinute = 0,
                endHour = 19,
                endMinute = 0,
                outsideScheduleMode = FilterMode.BLOCK_ALL
            )
        )

        // Wednesday 10:30 -> inside work hours -> ALLOW_ALL
        val wednesdayMorning = LocalDateTime.of(2026, 12, 23, 10, 30)
        val inHours = CallDecisionEngine.evaluate(
            incomingNumber = "+525544443333",
            isPrivateNumber = false,
            isInContacts = false,
            subscriptionId = 2,
            simRule = workRule,
            numberRules = emptyList(),
            now = wednesdayMorning
        )
        assertFalse(inHours.shouldBlock)

        // Wednesday 21:00 -> outside work hours -> BLOCK_ALL
        val wednesdayNight = LocalDateTime.of(2026, 12, 23, 21, 0)
        val afterHours = CallDecisionEngine.evaluate(
            incomingNumber = "+525544443333",
            isPrivateNumber = false,
            isInContacts = false,
            subscriptionId = 2,
            simRule = workRule,
            numberRules = emptyList(),
            now = wednesdayNight
        )
        assertTrue(afterHours.shouldBlock)

        // Sunday 12:00 -> weekend -> BLOCK_ALL
        val sundayNoon = LocalDateTime.of(2026, 12, 27, 12, 0)
        val weekend = CallDecisionEngine.evaluate(
            incomingNumber = "+525544443333",
            isPrivateNumber = false,
            isInContacts = false,
            subscriptionId = 2,
            simRule = workRule,
            numberRules = emptyList(),
            now = sundayNoon
        )
        assertTrue(weekend.shouldBlock)
    }

    @Test
    fun overnightScheduleHandlesMidnightWrapAround() {
        val nightSchedule = SimSchedule(
            enabled = true,
            activeDays = setOf(5), // Friday night 22:00 -> Saturday 06:00
            startHour = 22,
            startMinute = 0,
            endHour = 6,
            endMinute = 0,
            outsideScheduleMode = FilterMode.BLOCK_ALL
        )

        val friday2300 = LocalDateTime.of(2026, 12, 25, 23, 0) // Friday
        val saturday0300 = LocalDateTime.of(2026, 12, 26, 3, 0) // Saturday early morning
        val saturday0700 = LocalDateTime.of(2026, 12, 26, 7, 0) // Past 06:00

        assertTrue(CallDecisionEngine.isWithinSchedule(nightSchedule, friday2300))
        assertTrue(CallDecisionEngine.isWithinSchedule(nightSchedule, saturday0300))
        assertFalse(CallDecisionEngine.isWithinSchedule(nightSchedule, saturday0700))
    }

    @Test
    fun emergencyCallsAlwaysPassEvenUnderBlockAllAndBlacklist() {
        val strictRule = SimRule(
            subscriptionId = 1,
            mode = FilterMode.BLOCK_ALL,
            blockPrivateNumbers = true,
            blockAction = BlockAction.ANSWER_AND_HANGUP
        )
        val blacklist = listOf(
            NumberRule("b1", "911", "911", "Bloqueado", NumberRuleType.BLACKLIST, null)
        )

        val decision = CallDecisionEngine.evaluate(
            incomingNumber = "911",
            isPrivateNumber = false,
            isInContacts = false,
            subscriptionId = 1,
            simRule = strictRule,
            numberRules = blacklist,
            isEmergency = true
        )
        assertFalse(decision.shouldBlock)
        assertEquals(CallOutcome.ALLOWED, decision.outcome)
    }

    @Test
    fun recentlyDialedAndRepeatedCallsAllowOnContactsOnlyButBlacklistStillWins() {
        val personalRule = SimRule.smartDefault(personalPhysicalSim) // CONTACTS_ONLY
        val blacklist = listOf(
            NumberRule("b1", "+52 55 9420 1333", "525594201333", "Spam", NumberRuleType.BLACKLIST, null)
        )

        // Recently dialed unknown doctor -> ALLOWED on CONTACTS_ONLY
        val dialedDecision = CallDecisionEngine.evaluate(
            incomingNumber = "+525511223344",
            isPrivateNumber = false,
            isInContacts = false,
            subscriptionId = 1,
            simRule = personalRule,
            numberRules = blacklist,
            isRecentlyDialed = true
        )
        assertFalse(dialedDecision.shouldBlock)

        // Repeated call (2nd attempt in 5 min) -> ALLOWED on CONTACTS_ONLY
        val repeatedDecision = CallDecisionEngine.evaluate(
            incomingNumber = "+525566778899",
            isPrivateNumber = false,
            isInContacts = false,
            subscriptionId = 1,
            simRule = personalRule,
            numberRules = blacklist,
            isRepeatedCall = true
        )
        assertFalse(repeatedDecision.shouldBlock)

        // Explicitly blacklisted spammer calling twice -> STILL BLOCKED
        val blacklistedRepeated = CallDecisionEngine.evaluate(
            incomingNumber = "5594201333",
            isPrivateNumber = false,
            isInContacts = false,
            subscriptionId = 1,
            simRule = personalRule,
            numberRules = blacklist,
            isRepeatedCall = true,
            isRecentlyDialed = true
        )
        assertTrue(blacklistedRepeated.shouldBlock)
    }
}
