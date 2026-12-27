package com.simguard.app.data

import android.content.Context
import android.content.SharedPreferences
import com.simguard.app.domain.BlockAction
import com.simguard.app.domain.CallLogEntry
import com.simguard.app.domain.CallOutcome
import com.simguard.app.domain.FilterMode
import com.simguard.app.domain.NumberRule
import com.simguard.app.domain.NumberRuleType
import com.simguard.app.domain.PhoneNumberMatcher
import com.simguard.app.domain.SimInfoUi
import com.simguard.app.domain.SimRule
import com.simguard.app.domain.SimSchedule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class SimGuardRepository(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _masterEnabled = MutableStateFlow(prefs.getBoolean(KEY_MASTER_ENABLED, true))
    val masterEnabled: StateFlow<Boolean> = _masterEnabled.asStateFlow()

    private val _notifyOnBlocked = MutableStateFlow(prefs.getBoolean(KEY_NOTIFY_BLOCKED, true))
    val notifyOnBlocked: StateFlow<Boolean> = _notifyOnBlocked.asStateFlow()

    private val _dualSimFallbackEnabled = MutableStateFlow(prefs.getBoolean(KEY_FALLBACK_ENABLED, true))
    val dualSimFallbackEnabled: StateFlow<Boolean> = _dualSimFallbackEnabled.asStateFlow()

    private val _skipSystemCallLog = MutableStateFlow(prefs.getBoolean(KEY_SKIP_SYSTEM_CALL_LOG, false))
    val skipSystemCallLog: StateFlow<Boolean> = _skipSystemCallLog.asStateFlow()

    private val _allowRecentDialed = MutableStateFlow(prefs.getBoolean(KEY_ALLOW_RECENT_DIALED, false))
    val allowRecentDialed: StateFlow<Boolean> = _allowRecentDialed.asStateFlow()

    private val _allowRepeatedCalls = MutableStateFlow(prefs.getBoolean(KEY_ALLOW_REPEATED_CALLS, false))
    val allowRepeatedCalls: StateFlow<Boolean> = _allowRepeatedCalls.asStateFlow()

    private val _simRules = MutableStateFlow(loadSimRules())
    val simRules: StateFlow<Map<Int, SimRule>> = _simRules.asStateFlow()

    private val _numberRules = MutableStateFlow(loadNumberRules())
    val numberRules: StateFlow<List<NumberRule>> = _numberRules.asStateFlow()

    private val _callHistory = MutableStateFlow(loadCallHistory())
    val callHistory: StateFlow<List<CallLogEntry>> = _callHistory.asStateFlow()

    fun setMasterEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MASTER_ENABLED, enabled).apply()
        _masterEnabled.value = enabled
    }

    fun setNotifyOnBlocked(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_BLOCKED, enabled).apply()
        _notifyOnBlocked.value = enabled
    }

    fun setDualSimFallbackEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FALLBACK_ENABLED, enabled).apply()
        _dualSimFallbackEnabled.value = enabled
    }

    fun setSkipSystemCallLog(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SKIP_SYSTEM_CALL_LOG, enabled).apply()
        _skipSystemCallLog.value = enabled
    }

    fun setAllowRecentDialed(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ALLOW_RECENT_DIALED, enabled).apply()
        _allowRecentDialed.value = enabled
    }

    fun setAllowRepeatedCalls(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ALLOW_REPEATED_CALLS, enabled).apply()
        _allowRepeatedCalls.value = enabled
    }

    fun recordEmergencyCallTimestamp(nowMs: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(KEY_LAST_EMERGENCY_CALL_MS, nowMs).apply()
    }

    fun isWithinEmergencyCallbackWindow(nowMs: Long = System.currentTimeMillis()): Boolean {
        val lastMs = prefs.getLong(KEY_LAST_EMERGENCY_CALL_MS, 0L)
        if (lastMs <= 0L) return false
        return (nowMs - lastMs) in 0..EMERGENCY_CALLBACK_WINDOW_MS
    }

    fun ensureDefaultRulesForSims(sims: List<SimInfoUi>) {
        if (sims.isEmpty()) return
        val current = _simRules.value.toMutableMap()
        var changed = false
        for (sim in sims) {
            if (!current.containsKey(sim.subscriptionId)) {
                current[sim.subscriptionId] = SimRule.smartDefault(sim)
                changed = true
            }
        }
        if (changed) {
            saveSimRules(current)
            _simRules.value = current
        }
    }

    fun getOrCreateRule(sim: SimInfoUi): SimRule {
        val existing = _simRules.value[sim.subscriptionId]
        if (existing != null) return existing
        val created = SimRule.smartDefault(sim)
        updateSimRule(created)
        return created
    }

    fun getRuleForSubscription(subscriptionId: Int): SimRule? {
        return _simRules.value[subscriptionId]
    }

    fun updateSimRule(rule: SimRule) {
        val updated = _simRules.value.toMutableMap()
        updated[rule.subscriptionId] = rule
        saveSimRules(updated)
        _simRules.value = updated
    }

    fun addNumberRule(
        rawNumber: String,
        label: String,
        type: NumberRuleType,
        subscriptionId: Int?
    ): Boolean {
        val normalized = PhoneNumberMatcher.normalizeDigits(rawNumber)
        if (normalized.length < 3) return false

        val rule = NumberRule(
            id = UUID.randomUUID().toString(),
            rawNumber = rawNumber.trim(),
            normalizedDigits = normalized,
            label = label.trim(),
            type = type,
            subscriptionId = subscriptionId
        )
        // Avoid duplicates for same digits + scope; replace with new rule
        val filtered = _numberRules.value.filterNot {
            it.normalizedDigits == normalized && it.subscriptionId == subscriptionId
        }
        val updated = listOf(rule) + filtered
        saveNumberRules(updated)
        _numberRules.value = updated
        return true
    }

    fun removeNumberRule(ruleId: String) {
        val updated = _numberRules.value.filterNot { it.id == ruleId }
        saveNumberRules(updated)
        _numberRules.value = updated
    }

    fun recordCall(entry: CallLogEntry) {
        val updated = (listOf(entry) + _callHistory.value).take(MAX_HISTORY_ITEMS)
        saveCallHistory(updated)
        _callHistory.value = updated
    }

    fun removeCallHistoryEntry(entryId: String) {
        val updated = _callHistory.value.filterNot { it.id == entryId }
        saveCallHistory(updated)
        _callHistory.value = updated
    }

    fun clearCallHistory() {
        prefs.edit().remove(KEY_CALL_HISTORY).apply()
        _callHistory.value = emptyList()
    }

    private fun saveSimRules(rules: Map<Int, SimRule>) {
        val array = JSONArray()
        rules.values.forEach { rule ->
            val daysArray = JSONArray()
            rule.schedule.activeDays.sorted().forEach { daysArray.put(it) }
            val scheduleObj = JSONObject().apply {
                put("enabled", rule.schedule.enabled)
                put("activeDays", daysArray)
                put("startHour", rule.schedule.startHour)
                put("startMinute", rule.schedule.startMinute)
                put("endHour", rule.schedule.endHour)
                put("endMinute", rule.schedule.endMinute)
                put("outsideScheduleMode", rule.schedule.outsideScheduleMode.name)
            }
            val obj = JSONObject().apply {
                put("subscriptionId", rule.subscriptionId)
                put("mode", rule.mode.name)
                put("blockPrivateNumbers", rule.blockPrivateNumbers)
                put("blockAction", rule.blockAction.name)
                put("schedule", scheduleObj)
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_SIM_RULES, array.toString()).apply()
    }

    private fun loadSimRules(): Map<Int, SimRule> {
        val raw = prefs.getString(KEY_SIM_RULES, null) ?: return emptyMap()
        return try {
            val array = JSONArray(raw)
            val result = mutableMapOf<Int, SimRule>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val subId = obj.getInt("subscriptionId")
                val mode = runCatching { FilterMode.valueOf(obj.getString("mode")) }
                    .getOrDefault(FilterMode.ALLOW_ALL)
                val action = runCatching { BlockAction.valueOf(obj.optString("blockAction", BlockAction.REJECT.name)) }
                    .getOrDefault(BlockAction.REJECT)
                val schedObj = obj.optJSONObject("schedule")
                val schedule = if (schedObj != null) {
                    val daysJson = schedObj.optJSONArray("activeDays")
                    val days = mutableSetOf<Int>()
                    if (daysJson != null) {
                        for (d in 0 until daysJson.length()) {
                            days.add(daysJson.getInt(d))
                        }
                    }
                    SimSchedule(
                        enabled = schedObj.optBoolean("enabled", false),
                        activeDays = days.ifEmpty { setOf(1, 2, 3, 4, 5) },
                        startHour = schedObj.optInt("startHour", 8),
                        startMinute = schedObj.optInt("startMinute", 0),
                        endHour = schedObj.optInt("endHour", 19),
                        endMinute = schedObj.optInt("endMinute", 0),
                        outsideScheduleMode = runCatching {
                            FilterMode.valueOf(schedObj.optString("outsideScheduleMode", FilterMode.BLOCK_ALL.name))
                        }.getOrDefault(FilterMode.BLOCK_ALL)
                    )
                } else {
                    SimSchedule()
                }
                result[subId] = SimRule(
                    subscriptionId = subId,
                    mode = mode,
                    blockPrivateNumbers = obj.optBoolean("blockPrivateNumbers", false),
                    blockAction = action,
                    schedule = schedule
                )
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun saveNumberRules(rules: List<NumberRule>) {
        val array = JSONArray()
        rules.forEach { rule ->
            val obj = JSONObject().apply {
                put("id", rule.id)
                put("rawNumber", rule.rawNumber)
                put("normalizedDigits", rule.normalizedDigits)
                put("label", rule.label)
                put("type", rule.type.name)
                if (rule.subscriptionId != null) {
                    put("subscriptionId", rule.subscriptionId)
                }
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_NUMBER_RULES, array.toString()).apply()
    }

    private fun loadNumberRules(): List<NumberRule> {
        val raw = prefs.getString(KEY_NUMBER_RULES, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        NumberRule(
                            id = obj.getString("id"),
                            rawNumber = obj.getString("rawNumber"),
                            normalizedDigits = obj.getString("normalizedDigits"),
                            label = obj.optString("label", ""),
                            type = runCatching { NumberRuleType.valueOf(obj.getString("type")) }
                                .getOrDefault(NumberRuleType.WHITELIST),
                            subscriptionId = if (obj.has("subscriptionId") && !obj.isNull("subscriptionId")) {
                                obj.getInt("subscriptionId")
                            } else {
                                null
                            }
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveCallHistory(entries: List<CallLogEntry>) {
        val array = JSONArray()
        entries.forEach { entry ->
            val obj = JSONObject().apply {
                put("id", entry.id)
                put("timestampMs", entry.timestampMs)
                put("phoneNumber", entry.phoneNumber)
                if (entry.contactName != null) put("contactName", entry.contactName)
                if (entry.subscriptionId != null) put("subscriptionId", entry.subscriptionId)
                put("simLabel", entry.simLabel)
                if (entry.isEmbedded != null) put("isEmbedded", entry.isEmbedded)
                put("outcome", entry.outcome.name)
                put("reason", entry.reason)
                put("detectionMethod", entry.detectionMethod)
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_CALL_HISTORY, array.toString()).apply()
    }

    private fun loadCallHistory(): List<CallLogEntry> {
        val raw = prefs.getString(KEY_CALL_HISTORY, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        CallLogEntry(
                            id = obj.getString("id"),
                            timestampMs = obj.getLong("timestampMs"),
                            phoneNumber = obj.getString("phoneNumber"),
                            contactName = if (obj.has("contactName") && !obj.isNull("contactName")) {
                                obj.getString("contactName")
                            } else null,
                            subscriptionId = if (obj.has("subscriptionId") && !obj.isNull("subscriptionId")) {
                                obj.getInt("subscriptionId")
                            } else null,
                            simLabel = obj.optString("simLabel", "Línea desconocida"),
                            isEmbedded = if (obj.has("isEmbedded") && !obj.isNull("isEmbedded")) {
                                obj.getBoolean("isEmbedded")
                            } else null,
                            outcome = runCatching { CallOutcome.valueOf(obj.getString("outcome")) }
                                .getOrDefault(CallOutcome.ALLOWED),
                            reason = obj.optString("reason", ""),
                            detectionMethod = obj.optString("detectionMethod", "")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        private const val PREFS_NAME = "simguard_prefs"
        private const val KEY_MASTER_ENABLED = "master_enabled"
        private const val KEY_NOTIFY_BLOCKED = "notify_on_blocked"
        private const val KEY_FALLBACK_ENABLED = "dual_sim_fallback_enabled"
        private const val KEY_SKIP_SYSTEM_CALL_LOG = "skip_system_call_log"
        private const val KEY_ALLOW_RECENT_DIALED = "allow_recent_dialed"
        private const val KEY_ALLOW_REPEATED_CALLS = "allow_repeated_calls"
        private const val KEY_LAST_EMERGENCY_CALL_MS = "last_emergency_call_ms"
        private const val KEY_SIM_RULES = "sim_rules_json"
        private const val KEY_NUMBER_RULES = "number_rules_json"
        private const val KEY_CALL_HISTORY = "call_history_json"
        private const val MAX_HISTORY_ITEMS = 200
        private const val EMERGENCY_CALLBACK_WINDOW_MS = 60L * 60L * 1000L // 60 minutes
    }
}
