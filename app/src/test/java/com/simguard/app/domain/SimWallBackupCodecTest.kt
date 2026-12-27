package com.simguard.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SimWallBackupCodecTest {

    @Test
    fun backupJsonRoundTripPreservesSettingsSimRulesSchedulesAndNumberRules() {
        val original = SimWallBackupData(
            exportedAtMs = 1766800000000L,
            masterEnabled = true,
            notifyOnBlocked = false,
            dualSimFallbackEnabled = true,
            skipSystemCallLog = true,
            allowRecentDialed = true,
            allowRepeatedCalls = false,
            simRules = listOf(
                SimRule(
                    subscriptionId = 1,
                    mode = FilterMode.ALLOW_ALL,
                    blockPrivateNumbers = false,
                    blockAction = BlockAction.REJECT,
                    schedule = SimSchedule(
                        enabled = true,
                        activeDays = setOf(1, 2, 3, 4, 5),
                        startHour = 8,
                        startMinute = 30,
                        endHour = 18,
                        endMinute = 0,
                        outsideScheduleMode = FilterMode.BLOCK_ALL
                    )
                ),
                SimRule(
                    subscriptionId = 2,
                    mode = FilterMode.CONTACTS_ONLY,
                    blockPrivateNumbers = true,
                    blockAction = BlockAction.ANSWER_AND_HANGUP
                )
            ),
            numberRules = listOf(
                NumberRule(
                    id = "r1",
                    rawNumber = "+52 55 1234 5678",
                    normalizedDigits = "525512345678",
                    label = "Paquetería \"DHL\"",
                    type = NumberRuleType.WHITELIST,
                    subscriptionId = 2
                ),
                NumberRule(
                    id = "r2",
                    rawNumber = "5594201333",
                    normalizedDigits = "5594201333",
                    label = "Spam banco",
                    type = NumberRuleType.BLACKLIST,
                    subscriptionId = null
                )
            )
        )

        val json = SimWallBackupCodec.encodeBackupJson(original)
        val parsed = SimWallBackupCodec.decodeBackupJson(json)
        assertTrue(parsed is BackupParseResult.Success)
        val restored = (parsed as BackupParseResult.Success).data

        assertEquals(original.masterEnabled, restored.masterEnabled)
        assertEquals(original.notifyOnBlocked, restored.notifyOnBlocked)
        assertEquals(original.skipSystemCallLog, restored.skipSystemCallLog)
        assertEquals(original.allowRecentDialed, restored.allowRecentDialed)
        assertEquals(original.allowRepeatedCalls, restored.allowRepeatedCalls)
        assertEquals(2, restored.simRules.size)
        assertEquals(original.simRules[0], restored.simRules[0])
        assertEquals(original.simRules[1], restored.simRules[1])
        assertEquals(2, restored.numberRules.size)
        assertEquals("Paquetería \"DHL\"", restored.numberRules[0].label)
        assertEquals(2, restored.numberRules[0].subscriptionId)
        assertEquals(null, restored.numberRules[1].subscriptionId)
    }

    @Test
    fun decodeRejectsMalformedOrForeignJson() {
        assertTrue(SimWallBackupCodec.decodeBackupJson("") is BackupParseResult.Error)
        assertTrue(SimWallBackupCodec.decodeBackupJson("{not valid json") is BackupParseResult.Error)
        assertTrue(SimWallBackupCodec.decodeBackupJson("{\"app\":\"OtherApp\"}") is BackupParseResult.Error)
        assertTrue(SimWallBackupCodec.decodeBackupJson("{\"hello\":\"world\"}") is BackupParseResult.Error)
    }

    @Test
    fun exportHistoryCsvEscapesCommasQuotesAndIncludesUtf8Bom() {
        val entries = listOf(
            CallLogEntry(
                id = "c1",
                timestampMs = 1766800000000L,
                phoneNumber = "+52 55 9420 1333",
                contactName = "Banco, \"Ventas\"",
                subscriptionId = 2,
                simLabel = "Telcel (eSIM)",
                isEmbedded = true,
                outcome = CallOutcome.BLOCKED_REJECT,
                reason = "No está en agenda",
                detectionMethod = "accountHandle(subId)"
            )
        )

        val csv = SimWallBackupCodec.exportHistoryCsv(entries)
        assertTrue(csv.startsWith("\uFEFFDate,Number,Contact,Line,Outcome,Reason,Method\r\n"))
        assertTrue(csv.contains("\"Banco, \"\"Ventas\"\"\""))
        assertTrue(csv.contains("Telcel (eSIM)"))
        assertFalse(csv.contains("null"))
    }
}
