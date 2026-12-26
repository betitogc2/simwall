package com.simguard.app.telecom

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallStateCoordinatorTest {

    @Test
    fun antiVoicemailPendingCall_isNotConsumedByFallbackPathAndIsConsumedOnce() {
        val coordinator = CallStateCoordinator(null)
        val pending = PendingScreenedCall(
            phoneNumber = "+525594201333",
            isPrivate = false,
            contactName = null,
            isInContacts = false,
            timestampElapsedMs = 10_000L,
            needsFallbackDecision = false,
            forceAntiVoicemailForSubId = 2,
            antiVoicemailReason = "No está en agenda"
        )
        coordinator.setPendingCall(pending)

        // Fallback consumer must NOT accidentally consume an Anti-Voicemail pending call
        assertNull(coordinator.consumeFallbackCallIfFresh(nowElapsedMs = 10_050L))

        // Anti-Voicemail consumer gets the exact target eSIM subId (2) even if Slot 1 fires first
        val consumed = coordinator.consumeAntiVoicemailCallIfFresh(nowElapsedMs = 10_060L)
        assertNotNull(consumed)
        assertEquals(2, consumed?.forceAntiVoicemailForSubId)

        // Second ringing callback (from the other SIM) gets null — no double hangup/logging
        assertNull(coordinator.consumeAntiVoicemailCallIfFresh(nowElapsedMs = 10_065L))
    }

    @Test
    fun fallbackPendingCall_isNotConsumedByAntiVoicemailAndExpiresProperly() {
        val coordinator = CallStateCoordinator(null)
        val pending = PendingScreenedCall(
            phoneNumber = "+525594201333",
            isPrivate = false,
            contactName = null,
            isInContacts = false,
            timestampElapsedMs = 10_000L,
            needsFallbackDecision = true
        )
        coordinator.setPendingCall(pending)

        assertNull(coordinator.consumeAntiVoicemailCallIfFresh(nowElapsedMs = 10_100L))
        // Still intact for fallback consumer
        assertNotNull(coordinator.consumeFallbackCallIfFresh(nowElapsedMs = 10_150L))
        // Consumed once
        assertNull(coordinator.consumeFallbackCallIfFresh(nowElapsedMs = 10_160L))

        // Expired pending call returns null
        coordinator.setPendingCall(pending)
        assertNull(coordinator.consumeFallbackCallIfFresh(nowElapsedMs = 20_000L))
    }

    @Test
    fun callDeduplication_matchesMexicanPrefixAndLocal10Digits() {
        val coordinator = CallStateCoordinator(null)
        assertTrue(coordinator.markCallHandledIfNew("+52 55 9420 1333", isPrivate = false, nowElapsedMs = 1_000L))
        assertFalse(coordinator.markCallHandledIfNew("5594201333", isPrivate = false, nowElapsedMs = 2_500L))
        assertTrue(coordinator.wasRecentlyHandled("55-9420-1333", isPrivate = false, nowElapsedMs = 3_000L))

        // After deduplication window expires, a new call from the same number is processed again
        assertTrue(coordinator.markCallHandledIfNew("+525594201333", isPrivate = false, nowElapsedMs = 8_000L))
    }

    @Test
    fun persistedAntiVoicemail_answersAndHangsUpExactlyOnce() {
        val coordinator = CallStateCoordinator(null)
        val ts = 500_000L
        coordinator.persistAntiVoicemailCall(
            PersistedAntiVoicemailCall(
                rawNumber = "+525594201333",
                normalizedDigits = "525594201333",
                isPrivate = false,
                contactName = null,
                subscriptionId = 2,
                simLabel = "Telcel (eSIM)",
                isEmbedded = true,
                reason = "No está en agenda",
                timestampMs = ts
            )
        )

        val fetched = coordinator.getPersistedAntiVoicemailIfFresh(
            incomingNumber = "5594201333",
            nowWallMs = ts + 500L
        )
        assertNotNull(fetched)
        assertEquals(2, fetched?.subscriptionId)

        // First component (CallStateReceiver) claims answer; second (DualSimMonitorService) does NOT double-answer
        assertTrue(coordinator.tryMarkAntiVoicemailAnswered(ts))
        assertFalse(coordinator.tryMarkAntiVoicemailAnswered(ts))

        // OFFHOOK claims hangup once and clears persisted state
        assertTrue(coordinator.consumeAntiVoicemailHangupIfPending(ts))
        assertFalse(coordinator.consumeAntiVoicemailHangupIfPending(ts))
        assertNull(coordinator.getPersistedAntiVoicemailIfFresh(nowWallMs = ts + 900L))
    }
}
