package com.example.anti_datadrain.data

import android.content.Context
import android.content.SharedPreferences

class DataUsagePreferences(appContext: Context) {

    private val appContext: Context = appContext.applicationContext
    private val prefs: SharedPreferences = this.appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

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

    var baselineMobileBytes: Long
        get() {
            val saved = prefs.getLong(KEY_BASELINE_MOBILE_BYTES, -1L)
            if (saved == -1L) {
                val initialRaw = try {
                    DataMeteringEngine.queryRawMobileBytes(this.appContext)
                } catch (_: Throwable) {
                    0L
                }
                prefs.edit().putLong(KEY_BASELINE_MOBILE_BYTES, initialRaw).apply()
                return initialRaw
            }
            return saved
        }
        set(value) = prefs.edit().putLong(KEY_BASELINE_MOBILE_BYTES, value).apply()

    var bypassUntilTimestamp: Long
        get() = prefs.getLong(KEY_BYPASS_UNTIL_TIMESTAMP, 0L)
        set(value) = prefs.edit().putLong(KEY_BYPASS_UNTIL_TIMESTAMP, value).apply()

    val isBypassActive: Boolean
        get() = System.currentTimeMillis() < bypassUntilTimestamp

    var firewallState: FirewallState
        get() {
            val name = prefs.getString(KEY_FIREWALL_STATE, FirewallState.LOCKED_NO_PACKAGE.name)
            return try {
                FirewallState.valueOf(name ?: FirewallState.LOCKED_NO_PACKAGE.name)
            } catch (_: Throwable) {
                FirewallState.LOCKED_NO_PACKAGE
            }
        }
        set(value) = prefs.edit().putString(KEY_FIREWALL_STATE, value.name).apply()

    var bundleLimitBytes: Long
        get() = prefs.getLong(KEY_BUNDLE_LIMIT_BYTES, 0L)
        set(value) = prefs.edit().putLong(KEY_BUNDLE_LIMIT_BYTES, value).apply()

    var bundleExpiresAtMillis: Long
        get() = prefs.getLong(KEY_BUNDLE_EXPIRES_AT, 0L)
        set(value) = prefs.edit().putLong(KEY_BUNDLE_EXPIRES_AT, value).apply()

    var overrideExpiresAtMillis: Long
        get() = prefs.getLong(KEY_OVERRIDE_EXPIRES_AT, 0L)
        set(value) = prefs.edit().putLong(KEY_OVERRIDE_EXPIRES_AT, value).apply()

    var warning75Sent: Boolean
        get() = prefs.getBoolean(KEY_WARNING_75_SENT, false)
        set(value) = prefs.edit().putBoolean(KEY_WARNING_75_SENT, value).apply()

    var overridePinHash: String?
        get() = prefs.getString(KEY_OVERRIDE_PIN_HASH, null)
        set(value) = prefs.edit().putString(KEY_OVERRIDE_PIN_HASH, value).apply()

    var guardMode: GuardMode
        get() {
            val name = prefs.getString(KEY_GUARD_MODE, GuardMode.DEFAULT_DENY.name)
            return try {
                GuardMode.valueOf(name ?: GuardMode.DEFAULT_DENY.name)
            } catch (_: Throwable) {
                GuardMode.DEFAULT_DENY
            }
        }
        set(value) = prefs.edit().putString(KEY_GUARD_MODE, value.name).apply()

    var isVpnPermissionRevoked: Boolean
        get() = prefs.getBoolean(KEY_VPN_PERMISSION_REVOKED, false)
        set(value) = prefs.edit().putBoolean(KEY_VPN_PERMISSION_REVOKED, value).apply()

    fun resetCycleStartTime() {
        cycleStartTimeMs = System.currentTimeMillis()
    }

    fun resetBundleBaseline(ctx: Context, newLimitMb: Float? = null) {
        val currentRawBytes = DataMeteringEngine.queryRawMobileBytes(ctx)
        baselineMobileBytes = currentRawBytes
        cycleStartTimeMs = System.currentTimeMillis()
        isKillSwitchPersistedActive = false
        bypassUntilTimestamp = 0L
        if (newLimitMb != null) {
            packageSizeMb = newLimitMb
        }
    }

    fun startTemporaryBypass(durationMillis: Long = 5 * 60 * 1000L) {
        bypassUntilTimestamp = System.currentTimeMillis() + durationMillis
        isKillSwitchPersistedActive = false
    }

    companion object {
        private const val PREFS_NAME = "evatis_data_metering_prefs"
        private const val KEY_PACKAGE_SIZE_MB = "package_size_mb"
        private const val KEY_WARNING_THRESHOLD_PERCENT = "warning_threshold_percent"
        private const val KEY_CYCLE_START_TIME_MS = "cycle_start_time_ms"
        private const val KEY_AUTO_KILL_SWITCH = "auto_kill_switch"
        private const val KEY_KILL_SWITCH_PERSISTED = "kill_switch_persisted"
        private const val KEY_BASELINE_MOBILE_BYTES = "baseline_mobile_bytes"
        private const val KEY_BYPASS_UNTIL_TIMESTAMP = "bypass_until_timestamp"
        private const val KEY_FIREWALL_STATE = "firewall_state"
        private const val KEY_BUNDLE_LIMIT_BYTES = "bundle_limit_bytes"
        private const val KEY_BUNDLE_EXPIRES_AT = "bundle_expires_at"
        private const val KEY_OVERRIDE_EXPIRES_AT = "override_expires_at"
        private const val KEY_WARNING_75_SENT = "warning_75_sent"
        private const val KEY_OVERRIDE_PIN_HASH = "override_pin_hash"
        private const val KEY_GUARD_MODE = "guard_mode"
        private const val KEY_VPN_PERMISSION_REVOKED = "vpn_permission_revoked"

        const val DEFAULT_PACKAGE_SIZE_MB = 1000.0f // Default 1GB
        const val DEFAULT_WARNING_THRESHOLD_PERCENT = 90 // Default 90% threshold
    }
}
