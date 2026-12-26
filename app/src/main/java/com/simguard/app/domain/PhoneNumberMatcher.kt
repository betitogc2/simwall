package com.simguard.app.domain

object PhoneNumberMatcher {

    /**
     * Extracts only ASCII digits from a phone number string.
     */
    fun normalizeDigits(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            if (ch in '0'..'9') sb.append(ch)
        }
        return sb.toString()
    }

    /**
     * Checks whether the caller ID is hidden, private, restricted, or empty.
     */
    fun isPrivateNumber(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return true
        val cleaned = raw.trim().lowercase()
        if (cleaned in setOf("private", "unknown", "restricted", "anonymous", "desconocido", "privado")) {
            return true
        }
        return normalizeDigits(raw).isEmpty()
    }

    /**
     * Compares an incoming phone number against a saved rule's digits.
     * Supports exact normalized match as well as last-10-digits comparison so
     * country prefixes (+52, 52, +1, etc.) match local 10-digit entries seamlessly.
     */
    fun matches(incomingRaw: String?, ruleDigits: String): Boolean {
        val incomingDigits = normalizeDigits(incomingRaw)
        val targetDigits = normalizeDigits(ruleDigits)
        if (incomingDigits.isEmpty() || targetDigits.isEmpty()) return false
        if (incomingDigits == targetDigits) return true

        if (incomingDigits.length >= 10 && targetDigits.length >= 10) {
            return incomingDigits.takeLast(10) == targetDigits.takeLast(10)
        }
        return false
    }
}
