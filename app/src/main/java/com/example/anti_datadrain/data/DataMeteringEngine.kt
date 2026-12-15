package com.example.anti_datadrain.data

import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.TrafficStats
import android.util.Log

data class DataUsageSummary(
    val usedBytes: Long,
    val usedMb: Float,
    val packageSizeMb: Float,
    val usedPercentage: Float,
    val isThresholdBreached: Boolean,
    val warningThresholdPercent: Int,
    val isBypassActive: Boolean,
)

object DataMeteringEngine {
    private const val TAG = "DataMeteringEngine"

    fun queryMobileDataUsage(context: Context): DataUsageSummary {
        val prefs = DataUsagePreferences(context)
        val startTime = prefs.cycleStartTimeMs
        val endTime = System.currentTimeMillis()
        val packageSizeMb = prefs.packageSizeMb
        val thresholdPercent = prefs.warningThresholdPercent
        val baselineBytes = prefs.baselineMobileBytes
        val bypassActive = prefs.isBypassActive

        var rawBytes = 0L

        try {
            val networkStatsManager = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
            if (networkStatsManager != null) {
                val bucket = networkStatsManager.querySummaryForDevice(
                    ConnectivityManager.TYPE_MOBILE,
                    null,
                    startTime,
                    endTime,
                )
                rawBytes = bucket.rxBytes + bucket.txBytes
            } else {
                rawBytes = getTrafficStatsFallback()
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "PACKAGE_USAGE_STATS permission not granted. Falling back to TrafficStats.", e)
            rawBytes = getTrafficStatsFallback()
        } catch (e: Exception) {
            Log.e(TAG, "Error querying NetworkStatsManager", e)
            rawBytes = getTrafficStatsFallback()
        }

        val netBytesUsed = (rawBytes - baselineBytes).coerceAtLeast(0L)
        val usedMb = netBytesUsed / (1024f * 1024f)
        val usedPercentage = if (packageSizeMb > 0) (usedMb / packageSizeMb) * 100f else 0f
        val isThresholdBreached = !bypassActive && (usedPercentage >= thresholdPercent)

        return DataUsageSummary(
            usedBytes = netBytesUsed,
            usedMb = usedMb,
            packageSizeMb = packageSizeMb,
            usedPercentage = usedPercentage.coerceIn(0f, 100f),
            isThresholdBreached = isThresholdBreached,
            warningThresholdPercent = thresholdPercent,
            isBypassActive = bypassActive,
        )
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
        } catch (_: Throwable) {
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
