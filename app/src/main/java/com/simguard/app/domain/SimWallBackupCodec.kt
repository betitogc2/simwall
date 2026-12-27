package com.simguard.app.domain

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class SimWallBackupData(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val masterEnabled: Boolean = true,
    val notifyOnBlocked: Boolean = true,
    val dualSimFallbackEnabled: Boolean = true,
    val skipSystemCallLog: Boolean = false,
    val allowRecentDialed: Boolean = false,
    val allowRepeatedCalls: Boolean = false,
    val simRules: List<SimRule> = emptyList(),
    val numberRules: List<NumberRule> = emptyList()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

sealed class BackupParseResult {
    data class Success(val data: SimWallBackupData) : BackupParseResult()
    data class Error(val message: String) : BackupParseResult()
}

/**
 * Pure-Kotlin JSON backup serializer/parser and RFC 4180 CSV exporter for SimWall.
 * Zero Android runtime dependencies so it is 100% unit-testable on the JVM.
 */
object SimWallBackupCodec {

    fun encodeBackupJson(data: SimWallBackupData): String {
        val sb = StringBuilder(2048)
        sb.append("{\n")
        sb.append("  \"app\": \"SimWall\",\n")
        sb.append("  \"schemaVersion\": ").append(data.schemaVersion).append(",\n")
        sb.append("  \"exportedAtMs\": ").append(data.exportedAtMs).append(",\n")
        sb.append("  \"settings\": {\n")
        sb.append("    \"masterEnabled\": ").append(data.masterEnabled).append(",\n")
        sb.append("    \"notifyOnBlocked\": ").append(data.notifyOnBlocked).append(",\n")
        sb.append("    \"dualSimFallbackEnabled\": ").append(data.dualSimFallbackEnabled).append(",\n")
        sb.append("    \"skipSystemCallLog\": ").append(data.skipSystemCallLog).append(",\n")
        sb.append("    \"allowRecentDialed\": ").append(data.allowRecentDialed).append(",\n")
        sb.append("    \"allowRepeatedCalls\": ").append(data.allowRepeatedCalls).append("\n")
        sb.append("  },\n")

        sb.append("  \"simRules\": [\n")
        data.simRules.forEachIndexed { idx, rule ->
            sb.append("    {\n")
            sb.append("      \"subscriptionId\": ").append(rule.subscriptionId).append(",\n")
            sb.append("      \"mode\": ").append(quoteJson(rule.mode.name)).append(",\n")
            sb.append("      \"blockPrivateNumbers\": ").append(rule.blockPrivateNumbers).append(",\n")
            sb.append("      \"blockAction\": ").append(quoteJson(rule.blockAction.name)).append(",\n")
            sb.append("      \"schedule\": {\n")
            sb.append("        \"enabled\": ").append(rule.schedule.enabled).append(",\n")
            sb.append("        \"activeDays\": [").append(rule.schedule.activeDays.sorted().joinToString(",")).append("],\n")
            sb.append("        \"startHour\": ").append(rule.schedule.startHour).append(",\n")
            sb.append("        \"startMinute\": ").append(rule.schedule.startMinute).append(",\n")
            sb.append("        \"endHour\": ").append(rule.schedule.endHour).append(",\n")
            sb.append("        \"endMinute\": ").append(rule.schedule.endMinute).append(",\n")
            sb.append("        \"outsideScheduleMode\": ").append(quoteJson(rule.schedule.outsideScheduleMode.name)).append("\n")
            sb.append("      }\n")
            sb.append("    }")
            if (idx < data.simRules.lastIndex) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ],\n")

        sb.append("  \"numberRules\": [\n")
        data.numberRules.forEachIndexed { idx, rule ->
            sb.append("    {\n")
            sb.append("      \"id\": ").append(quoteJson(rule.id)).append(",\n")
            sb.append("      \"rawNumber\": ").append(quoteJson(rule.rawNumber)).append(",\n")
            sb.append("      \"normalizedDigits\": ").append(quoteJson(rule.normalizedDigits)).append(",\n")
            sb.append("      \"label\": ").append(quoteJson(rule.label)).append(",\n")
            sb.append("      \"type\": ").append(quoteJson(rule.type.name)).append(",\n")
            sb.append("      \"subscriptionId\": ").append(rule.subscriptionId?.toString() ?: "null").append("\n")
            sb.append("    }")
            if (idx < data.numberRules.lastIndex) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ]\n")
        sb.append("}\n")
        return sb.toString()
    }

    @Suppress("UNCHECKED_CAST")
    fun decodeBackupJson(rawJson: String): BackupParseResult {
        if (rawJson.isBlank()) {
            return BackupParseResult.Error("Empty backup file")
        }
        val parsed = try {
            MiniJsonParser(rawJson).parseValue()
        } catch (e: Exception) {
            return BackupParseResult.Error(e.message ?: "Invalid JSON")
        }

        val root = parsed as? Map<String, Any?>
            ?: return BackupParseResult.Error("Root must be a JSON object")

        val appName = root["app"] as? String
        if (appName != null && appName != "SimWall") {
            return BackupParseResult.Error("Backup file is not from SimWall")
        }
        if (!root.containsKey("simRules") && !root.containsKey("numberRules") && !root.containsKey("settings")) {
            return BackupParseResult.Error("Missing SimWall backup fields")
        }

        val settings = root["settings"] as? Map<String, Any?> ?: emptyMap()
        val simRulesRaw = root["simRules"] as? List<Any?> ?: emptyList()
        val numberRulesRaw = root["numberRules"] as? List<Any?> ?: emptyList()

        val simRules = simRulesRaw.mapNotNull { item ->
            val obj = item as? Map<String, Any?> ?: return@mapNotNull null
            val subId = obj.optInt("subscriptionId") ?: return@mapNotNull null
            val mode = runCatching {
                FilterMode.valueOf(obj.optString("mode", FilterMode.CONTACTS_ONLY.name))
            }.getOrDefault(FilterMode.CONTACTS_ONLY)
            val blockAction = runCatching {
                BlockAction.valueOf(obj.optString("blockAction", BlockAction.REJECT.name))
            }.getOrDefault(BlockAction.REJECT)
            val schedObj = obj["schedule"] as? Map<String, Any?>
            val schedule = if (schedObj != null) {
                val daysList = (schedObj["activeDays"] as? List<Any?>)
                    ?.mapNotNull { (it as? Number)?.toInt() }
                    ?.filter { it in 1..7 }
                    ?.toSet()
                    ?: setOf(1, 2, 3, 4, 5)
                SimSchedule(
                    enabled = schedObj.optBoolean("enabled", false),
                    activeDays = daysList,
                    startHour = (schedObj.optInt("startHour") ?: 8).coerceIn(0, 23),
                    startMinute = (schedObj.optInt("startMinute") ?: 0).coerceIn(0, 59),
                    endHour = (schedObj.optInt("endHour") ?: 19).coerceIn(0, 23),
                    endMinute = (schedObj.optInt("endMinute") ?: 0).coerceIn(0, 59),
                    outsideScheduleMode = runCatching {
                        FilterMode.valueOf(schedObj.optString("outsideScheduleMode", FilterMode.BLOCK_ALL.name))
                    }.getOrDefault(FilterMode.BLOCK_ALL)
                )
            } else {
                SimSchedule()
            }
            SimRule(
                subscriptionId = subId,
                mode = mode,
                blockPrivateNumbers = obj.optBoolean("blockPrivateNumbers", true),
                blockAction = blockAction,
                schedule = schedule
            )
        }

        val numberRules = numberRulesRaw.mapNotNull { item ->
            val obj = item as? Map<String, Any?> ?: return@mapNotNull null
            val rawNumber = obj.optString("rawNumber", "").trim()
            if (rawNumber.isBlank()) return@mapNotNull null
            val normalized = obj.optString("normalizedDigits", "").ifBlank {
                PhoneNumberMatcher.normalizeDigits(rawNumber)
            }
            if (normalized.length < 3) return@mapNotNull null
            val type = runCatching {
                NumberRuleType.valueOf(obj.optString("type", NumberRuleType.WHITELIST.name))
            }.getOrDefault(NumberRuleType.WHITELIST)
            NumberRule(
                id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() },
                rawNumber = rawNumber,
                normalizedDigits = normalized,
                label = obj.optString("label", "").trim(),
                type = type,
                subscriptionId = obj.optInt("subscriptionId")
            )
        }

        return BackupParseResult.Success(
            SimWallBackupData(
                schemaVersion = root.optInt("schemaVersion") ?: SimWallBackupData.CURRENT_SCHEMA_VERSION,
                exportedAtMs = root.optLong("exportedAtMs") ?: System.currentTimeMillis(),
                masterEnabled = settings.optBoolean("masterEnabled", true),
                notifyOnBlocked = settings.optBoolean("notifyOnBlocked", true),
                dualSimFallbackEnabled = settings.optBoolean("dualSimFallbackEnabled", true),
                skipSystemCallLog = settings.optBoolean("skipSystemCallLog", false),
                allowRecentDialed = settings.optBoolean("allowRecentDialed", false),
                allowRepeatedCalls = settings.optBoolean("allowRepeatedCalls", false),
                simRules = simRules,
                numberRules = numberRules
            )
        )
    }

    /**
     * Exports call history as UTF-8 CSV (with BOM for Excel compatibility).
     */
    fun exportHistoryCsv(
        entries: List<CallLogEntry>,
        headers: List<String> = listOf("Date", "Number", "Contact", "Line", "Outcome", "Reason", "Method"),
        outcomeLabel: (CallOutcome) -> String = { it.name },
        locale: Locale = Locale.US
    ): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", locale)
        val sb = StringBuilder(entries.size * 96 + 128)
        // UTF-8 BOM so Microsoft Excel / Sheets render Spanish accents cleanly
        sb.append('\uFEFF')
        sb.append(headers.joinToString(",") { escapeCsv(it) }).append("\r\n")
        for (entry in entries) {
            val row = listOf(
                formatter.format(Date(entry.timestampMs)),
                entry.phoneNumber,
                entry.contactName.orEmpty(),
                entry.simLabel,
                outcomeLabel(entry.outcome),
                entry.reason,
                entry.detectionMethod
            )
            sb.append(row.joinToString(",") { escapeCsv(it) }).append("\r\n")
        }
        return sb.toString()
    }

    internal fun escapeCsv(field: String): String {
        val needsQuoting = field.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuoting) {
            "\"${field.replace("\"", "\"\"")}\""
        } else {
            field
        }
    }

    private fun quoteJson(value: String): String {
        val sb = StringBuilder(value.length + 2)
        sb.append('"')
        for (c in value) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (c < ' ') {
                    sb.append(String.format(Locale.US, "\\u%04x", c.code))
                } else {
                    sb.append(c)
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }

    private fun Map<String, Any?>.optString(key: String, default: String): String =
        (this[key] as? String) ?: default

    private fun Map<String, Any?>.optBoolean(key: String, default: Boolean): Boolean =
        (this[key] as? Boolean) ?: default

    private fun Map<String, Any?>.optInt(key: String): Int? =
        (this[key] as? Number)?.toInt()

    private fun Map<String, Any?>.optLong(key: String): Long? =
        (this[key] as? Number)?.toLong()
}

private class MiniJsonParser(private val src: String) {
    private var pos = 0

    fun parseValue(): Any? {
        skipWs()
        if (pos >= src.length) throw IllegalArgumentException("Unexpected end of JSON")
        return when (src[pos]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> parseLiteral("true", true)
            'f' -> parseLiteral("false", false)
            'n' -> parseLiteral("null", null)
            '-', in '0'..'9' -> parseNumber()
            else -> throw IllegalArgumentException("Unexpected character '${src[pos]}' at $pos")
        }
    }

    private fun parseObject(): Map<String, Any?> {
        pos++ // '{'
        skipWs()
        val map = LinkedHashMap<String, Any?>()
        if (peek() == '}') {
            pos++
            return map
        }
        while (true) {
            skipWs()
            if (peek() != '"') throw IllegalArgumentException("Expected string key at $pos")
            val key = parseString()
            skipWs()
            if (peek() != ':') throw IllegalArgumentException("Expected ':' at $pos")
            pos++
            val value = parseValue()
            map[key] = value
            skipWs()
            when (peek()) {
                ',' -> pos++
                '}' -> {
                    pos++
                    return map
                }
                else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
            }
        }
    }

    private fun parseArray(): List<Any?> {
        pos++ // '['
        skipWs()
        val list = mutableListOf<Any?>()
        if (peek() == ']') {
            pos++
            return list
        }
        while (true) {
            list.add(parseValue())
            skipWs()
            when (peek()) {
                ',' -> pos++
                ']' -> {
                    pos++
                    return list
                }
                else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
            }
        }
    }

    private fun parseString(): String {
        pos++ // '"'
        val sb = StringBuilder()
        while (pos < src.length) {
            val c = src[pos++]
            when (c) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (pos >= src.length) throw IllegalArgumentException("Unterminated escape")
                    when (val esc = src[pos++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 > src.length) throw IllegalArgumentException("Invalid unicode escape")
                            val hex = src.substring(pos, pos + 4)
                            sb.append(hex.toInt(16).toChar())
                            pos += 4
                        }
                        else -> throw IllegalArgumentException("Invalid escape '\\$esc'")
                    }
                }
                else -> sb.append(c)
            }
        }
        throw IllegalArgumentException("Unterminated string")
    }

    private fun parseNumber(): Number {
        val start = pos
        if (peek() == '-') pos++
        while (pos < src.length && src[pos] in '0'..'9') pos++
        var isFloat = false
        if (peek() == '.') {
            isFloat = true
            pos++
            while (pos < src.length && src[pos] in '0'..'9') pos++
        }
        if (peek() == 'e' || peek() == 'E') {
            isFloat = true
            pos++
            if (peek() == '+' || peek() == '-') pos++
            while (pos < src.length && src[pos] in '0'..'9') pos++
        }
        val token = src.substring(start, pos)
        return if (isFloat) token.toDouble() else token.toLong()
    }

    private fun parseLiteral(expected: String, result: Any?): Any? {
        if (!src.startsWith(expected, pos)) {
            throw IllegalArgumentException("Expected '$expected' at $pos")
        }
        pos += expected.length
        return result
    }

    private fun skipWs() {
        while (pos < src.length && src[pos].isWhitespace()) pos++
    }

    private fun peek(): Char? = if (pos < src.length) src[pos] else null
}
