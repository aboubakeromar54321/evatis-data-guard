package com.example.anti_datadrain.data

import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.util.Log
import com.example.anti_datadrain.service.CarrierNotificationService
import com.example.anti_datadrain.service.DataKillSwitchService

data class DataUsageSummary(
    val usedBytes: Long,
    val usedMb: Float,
    val packageSizeMb: Float,
    val usedPercentage: Float,
    val isThresholdBreached: Boolean,
    val warningThresholdPercent: Int,
    val isBypassActive: Boolean,
    val firewallState: FirewallState,
    val bundleExpiresAtMillis: Long = 0L,
    val overrideExpiresAtMillis: Long = 0L,
    val isKillSwitchActive: Boolean = false,
    val guardMode: GuardMode = GuardMode.DEFAULT_DENY,
)

object DataMeteringEngine {
    private const val TAG = "DataMeteringEngine"

    fun queryMobileDataUsage(context: Context): DataUsageSummary {
        val prefs = DataUsagePreferences(context)
        val packageSizeMb = prefs.packageSizeMb
        val thresholdPercent = prefs.warningThresholdPercent
        val baselineBytes = prefs.baselineMobileBytes
        val bypassActive = prefs.isBypassActive

        val rawBytes = queryRawMobileBytes(context)
        val netBytesUsed = (rawBytes - baselineBytes).coerceAtLeast(0L)
        val usedMb = netBytesUsed / (1024f * 1024f)
        val usedPercentage = if (packageSizeMb > 0) (usedMb / packageSizeMb) * 100f else 0f

        val firewallState = evaluateFirewallState(context)
        val isKillSwitchActive = firewallState == FirewallState.LOCKED_NO_PACKAGE || prefs.isKillSwitchPersistedActive
        val isThresholdBreached = !bypassActive && (isKillSwitchActive || usedPercentage >= thresholdPercent)

        return DataUsageSummary(
            usedBytes = netBytesUsed,
            usedMb = usedMb,
            packageSizeMb = packageSizeMb,
            usedPercentage = usedPercentage.coerceIn(0f, 100f),
            isThresholdBreached = isThresholdBreached,
            warningThresholdPercent = thresholdPercent,
            isBypassActive = bypassActive,
            firewallState = firewallState,
            bundleExpiresAtMillis = prefs.bundleExpiresAtMillis,
            overrideExpiresAtMillis = prefs.overrideExpiresAtMillis,
            isKillSwitchActive = isKillSwitchActive,
            guardMode = prefs.guardMode,
        )
    }

    fun evaluateFirewallStatePure(
        guardMode: GuardMode,
        bundleLimitBytes: Long,
        bundleExpiresAtMillis: Long,
        isOverrideActive: Boolean,
        isKillSwitchPersistedActive: Boolean,
        deltaBytes: Long,
        limitBytes: Long,
        nowMillis: Long,
    ): FirewallState {
        // 1. Check PIN_OVERRIDE only when guardMode == DEFAULT_DENY
        if (guardMode == GuardMode.DEFAULT_DENY && isOverrideActive) {
            return FirewallState.PIN_OVERRIDE
        }

        // 2. Check GuardMode == REACTIVE_MONITOR
        if (guardMode == GuardMode.REACTIVE_MONITOR) {
            if (isKillSwitchPersistedActive) {
                return FirewallState.LOCKED_NO_PACKAGE
            }
            if (deltaBytes >= limitBytes) {
                return FirewallState.LOCKED_NO_PACKAGE
            }
            return FirewallState.ACTIVE_BUNDLE
        }

        // DEFAULT_DENY (Strict Default-Deny)
        if (bundleLimitBytes > 0L && nowMillis < bundleExpiresAtMillis && deltaBytes < bundleLimitBytes) {
            return FirewallState.ACTIVE_BUNDLE
        }

        return FirewallState.LOCKED_NO_PACKAGE
    }

    fun isWifiConnectedAndValidated(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        return try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                val activeNetwork = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            } else {
                val activeInfo = cm.activeNetworkInfo
                activeInfo != null && activeInfo.isConnected && activeInfo.type == ConnectivityManager.TYPE_WIFI
            }
        } catch (e: Exception) {
            false
        }
    }

    fun evaluateFirewallState(context: Context, nowMillis: Long = System.currentTimeMillis()): FirewallState {
        val prefs = DataUsagePreferences(context)

        if (prefs.guardMode == GuardMode.REACTIVE_MONITOR) {
            prefs.overrideExpiresAtMillis = 0L
        }

        val isOverrideActive = prefs.guardMode == GuardMode.DEFAULT_DENY &&
            prefs.firewallState == FirewallState.PIN_OVERRIDE &&
            nowMillis < prefs.overrideExpiresAtMillis

        if (prefs.overrideExpiresAtMillis > 0L && nowMillis >= prefs.overrideExpiresAtMillis) {
            prefs.overrideExpiresAtMillis = 0L
        }

        val rawBytes = queryRawMobileBytes(context)
        val baseline = prefs.baselineMobileBytes
        val deltaBytes = (rawBytes - baseline).coerceAtLeast(0L)

        val limitMb = if (prefs.packageSizeMb > 0f) prefs.packageSizeMb else 200f
        val reactiveLimitBytes = (limitMb * 1024f * 1024f).toLong()

        // Tier-1 warning check for reactive monitor
        if (prefs.guardMode == GuardMode.REACTIVE_MONITOR && !prefs.isKillSwitchPersistedActive) {
            val threshold75 = (reactiveLimitBytes * 0.75).toLong()
            if (deltaBytes >= threshold75 && !prefs.warning75Sent) {
                prefs.warning75Sent = true
                try {
                    CarrierNotificationService.handleSimulatedMessage(
                        context,
                        "EVATIS",
                        "Warning: You have consumed 75% of your reactive data allowance.",
                    )
                } catch (e: Throwable) {
                    Log.e(TAG, "Failed to post 75% warning notification", e)
                }
            }
        }

        // Tier-1 warning check for default deny bundle
        if (prefs.guardMode == GuardMode.DEFAULT_DENY && prefs.bundleLimitBytes > 0L && nowMillis < prefs.bundleExpiresAtMillis) {
            val threshold75 = (prefs.bundleLimitBytes * 0.75).toLong()
            if (deltaBytes >= threshold75 && !prefs.warning75Sent) {
                prefs.warning75Sent = true
                try {
                    CarrierNotificationService.handleSimulatedMessage(
                        context,
                        "EVATIS",
                        "Warning: You have consumed 75% of your active cellular data bundle.",
                    )
                } catch (e: Throwable) {
                    Log.e(TAG, "Failed to post 75% warning notification", e)
                }
            }
        }

        val state = evaluateFirewallStatePure(
            guardMode = prefs.guardMode,
            bundleLimitBytes = prefs.bundleLimitBytes,
            bundleExpiresAtMillis = prefs.bundleExpiresAtMillis,
            isOverrideActive = isOverrideActive,
            isKillSwitchPersistedActive = prefs.isKillSwitchPersistedActive,
            deltaBytes = deltaBytes,
            limitBytes = reactiveLimitBytes,
            nowMillis = nowMillis,
        )

        prefs.firewallState = state

        val isWifi = isWifiConnectedAndValidated(context)

        if (state == FirewallState.LOCKED_NO_PACKAGE) {
            if (prefs.guardMode == GuardMode.REACTIVE_MONITOR) {
                prefs.isKillSwitchPersistedActive = true
            }
            if (!isWifi) {
                if (!DataKillSwitchService.isActive) {
                    DataKillSwitchService.startKillSwitch(context)
                }
            } else {
                if (DataKillSwitchService.isActive) {
                    DataKillSwitchService.stopKillSwitch(context)
                }
            }
        } else {
            if (DataKillSwitchService.isActive) {
                DataKillSwitchService.stopKillSwitch(context)
            }
        }

        return state
    }

    fun setGuardMode(context: Context, mode: GuardMode) {
        val prefs = DataUsagePreferences(context)
        prefs.guardMode = mode
        prefs.overrideExpiresAtMillis = 0L
        if (prefs.firewallState == FirewallState.PIN_OVERRIDE) {
            prefs.firewallState = FirewallState.ACTIVE_BUNDLE
        }

        if (mode == GuardMode.REACTIVE_MONITOR) {
            prefs.warning75Sent = false
            prefs.isKillSwitchPersistedActive = false
            if (prefs.firewallState == FirewallState.LOCKED_NO_PACKAGE) {
                prefs.baselineMobileBytes = queryRawMobileBytes(context)
                prefs.firewallState = FirewallState.ACTIVE_BUNDLE
            }
            if (DataKillSwitchService.isActive) {
                DataKillSwitchService.stopKillSwitch(context)
            }
        } else {
            evaluateFirewallState(context)
        }
    }

    fun lockNow(context: Context) {
        val prefs = DataUsagePreferences(context)
        prefs.overrideExpiresAtMillis = 0L
        prefs.firewallState = FirewallState.LOCKED_NO_PACKAGE
        prefs.bundleLimitBytes = 0L
        prefs.bundleExpiresAtMillis = 0L
        prefs.warning75Sent = false
        prefs.isKillSwitchPersistedActive = true
        if (!isWifiConnectedAndValidated(context)) {
            if (!DataKillSwitchService.isActive) {
                DataKillSwitchService.startKillSwitch(context)
            }
        }
    }

    fun revokeBundleToLocked(context: Context) {
        lockNow(context)
    }

    fun activateBundle(context: Context, limitBytes: Long, validityDurationMillis: Long) {
        val prefs = DataUsagePreferences(context)
        val currentRaw = queryRawMobileBytes(context)
        prefs.baselineMobileBytes = currentRaw
        prefs.bundleLimitBytes = limitBytes
        prefs.packageSizeMb = limitBytes / (1024f * 1024f)
        prefs.bundleExpiresAtMillis = System.currentTimeMillis() + validityDurationMillis
        prefs.warning75Sent = false
        prefs.firewallState = FirewallState.ACTIVE_BUNDLE
        prefs.isKillSwitchPersistedActive = false
        prefs.bypassUntilTimestamp = 0L
    }

    fun queryRawMobileBytes(context: Context): Long {
        val startTime = 0L
        val endTime = System.currentTimeMillis()
        try {
            val networkStatsManager = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
            if (networkStatsManager != null) {
                val bucket = networkStatsManager.querySummaryForDevice(
                    ConnectivityManager.TYPE_MOBILE,
                    null,
                    startTime,
                    endTime,
                )
                return bucket.rxBytes + bucket.txBytes
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "PACKAGE_USAGE_STATS permission not granted. Falling back to TrafficStats.", e)
        } catch (e: Exception) {
            Log.e(TAG, "Error querying NetworkStatsManager for raw bytes", e)
        }
        return getTrafficStatsFallback()
    }

    private fun getTrafficStatsFallback(): Long {
        val rx = TrafficStats.getMobileRxBytes()
        val tx = TrafficStats.getMobileTxBytes()
        val total = (if (rx != -1L) rx else 0L) + (if (tx != -1L) tx else 0L)
        return total.coerceAtLeast(0L)
    }
}
