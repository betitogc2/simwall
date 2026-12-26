package com.simguard.app.domain

enum class FilterMode(val label: String, val shortDescription: String) {
    ALLOW_ALL("Sin bloqueo", "Permite cualquier número"),
    CONTACTS_ONLY("Solo agenda", "Solo contactos guardados"),
    BLOCK_ALL("Bloquear todo", "Solo excepciones de lista blanca")
}

enum class BlockAction(val label: String, val description: String) {
    REJECT("Rechazar / colgar", "Cuelga al instante sin timbrar"),
    ANSWER_AND_HANGUP("Anti-buzón", "Contesta y cuelga para evitar buzón de voz")
}

enum class NumberRuleType(val label: String) {
    WHITELIST("Lista blanca"),
    BLACKLIST("Lista negra")
}

enum class CallOutcome(val label: String) {
    ALLOWED("Permitida"),
    BLOCKED_REJECT("Bloqueada"),
    BLOCKED_ANTI_VOICEMAIL("Colgada (anti-buzón)")
}

data class SimInfoUi(
    val subscriptionId: Int,
    val slotIndex: Int,
    val displayName: String,
    val carrierName: String,
    val phoneNumber: String?,
    val isEmbedded: Boolean
) {
    val typeBadge: String
        get() = if (isEmbedded) "eSIM" else "SIM física"

    val formattedTitle: String
        get() {
            val base = displayName.ifBlank { carrierName.ifBlank { "Línea ${slotIndex + 1}" } }
            return "$base ($typeBadge)"
        }
}

/**
 * Defines when the line's normal [SimRule.mode] applies.
 * Outside this schedule window, [outsideScheduleMode] takes effect automatically.
 */
data class SimSchedule(
    val enabled: Boolean = false,
    /** ISO days of week: 1 = Monday .. 7 = Sunday */
    val activeDays: Set<Int> = setOf(1, 2, 3, 4, 5),
    val startHour: Int = 8,
    val startMinute: Int = 0,
    val endHour: Int = 19,
    val endMinute: Int = 0,
    val outsideScheduleMode: FilterMode = FilterMode.BLOCK_ALL
)

data class SimRule(
    val subscriptionId: Int,
    val mode: FilterMode,
    val blockPrivateNumbers: Boolean,
    val blockAction: BlockAction = BlockAction.REJECT,
    val schedule: SimSchedule = SimSchedule()
) {
    companion object {
        fun smartDefault(sim: SimInfoUi): SimRule {
            // Smart default tailored for Physical Personal SIM + Work eSIM:
            // Physical SIM -> Contacts only + block private numbers
            // eSIM -> Allow all + allow private numbers
            return if (sim.isEmbedded) {
                SimRule(
                    subscriptionId = sim.subscriptionId,
                    mode = FilterMode.ALLOW_ALL,
                    blockPrivateNumbers = false,
                    blockAction = BlockAction.REJECT
                )
            } else {
                SimRule(
                    subscriptionId = sim.subscriptionId,
                    mode = FilterMode.CONTACTS_ONLY,
                    blockPrivateNumbers = true,
                    blockAction = BlockAction.REJECT
                )
            }
        }
    }
}

data class NumberRule(
    val id: String,
    val rawNumber: String,
    val normalizedDigits: String,
    val label: String,
    val type: NumberRuleType,
    /** null applies to all SIMs; otherwise applies only to this subscriptionId */
    val subscriptionId: Int? = null
)

data class CallLogEntry(
    val id: String,
    val timestampMs: Long,
    val phoneNumber: String,
    val contactName: String?,
    val subscriptionId: Int?,
    val simLabel: String,
    val isEmbedded: Boolean?,
    val outcome: CallOutcome,
    val reason: String,
    val detectionMethod: String
)

data class CallDecision(
    val shouldBlock: Boolean,
    val blockAction: BlockAction,
    val outcome: CallOutcome,
    val reason: String
)
