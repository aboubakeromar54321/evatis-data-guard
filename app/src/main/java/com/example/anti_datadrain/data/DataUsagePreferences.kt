package com.example.anti_datadrain.data

import android.content.Context
import android.content.SharedPreferences

class DataUsagePreferences(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var packageSizeMb: Float
        get() = prefs.getFloat(KEY_PACKAGE_SIZE_MB, DEFAULT_PACKAGE_SIZE_MB)
        set(value) = prefs.edit().putFloat(KEY_PACKAGE_SIZE_MB, value).apply()

    var warningThresholdPercent: Int
        get() = prefs.getInt(KEY_WARNING_THRESHOLD_PERCENT, DEFAULT_WARNING_THRESHOLD_PERCENT)
        set(value) = prefs.edit().putInt(KEY_WARNING_THRESHOLD_PERCENT, value).apply()

    var cycleStartTimeMs: Long
        get() = prefs.getLong(KEY_CYCLE_START_TIME_MS, System.currentTimeMillis())
        set(value) = prefs.edit().putLong(KEY_CYCLE_START_TIME_MS, value).apply()

    var autoKillSwitchEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_KILL_SWITCH, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_KILL_SWITCH, value).apply()

    var isKillSwitchPersistedActive: Boolean
        get() = prefs.getBoolean(KEY_KILL_SWITCH_PERSISTED, false)
        set(value) = prefs.edit().putBoolean(KEY_KILL_SWITCH_PERSISTED, value).apply()

    fun resetCycleStartTime() {
        cycleStartTimeMs = System.currentTimeMillis()
    }

    companion object {
        private const val PREFS_NAME = "evatis_data_metering_prefs"
        private const val KEY_PACKAGE_SIZE_MB = "package_size_mb"
        private const val KEY_WARNING_THRESHOLD_PERCENT = "warning_threshold_percent"
        private const val KEY_CYCLE_START_TIME_MS = "cycle_start_time_ms"
        private const val KEY_AUTO_KILL_SWITCH = "auto_kill_switch"
        private const val KEY_KILL_SWITCH_PERSISTED = "kill_switch_persisted"

        const val DEFAULT_PACKAGE_SIZE_MB = 1000.0f // Default 1GB
        const val DEFAULT_WARNING_THRESHOLD_PERCENT = 90 // Default 90% threshold
    }
}
