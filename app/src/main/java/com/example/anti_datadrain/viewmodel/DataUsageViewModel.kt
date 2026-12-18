package com.example.anti_datadrain.viewmodel

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.anti_datadrain.data.DataMeteringEngine
import com.example.anti_datadrain.data.DataUsagePreferences
import com.example.anti_datadrain.data.DataUsageSummary
import com.example.anti_datadrain.data.FirewallState
import com.example.anti_datadrain.data.GuardMode
import com.example.anti_datadrain.service.DataKillSwitchService
import com.example.anti_datadrain.worker.BundleExpiryWorker
import com.example.anti_datadrain.worker.DataMeteringWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DataUsageViewModel : ViewModel() {

    var usageSummary by mutableStateOf(
        DataUsageSummary(
            usedBytes = 0L,
            usedMb = 0f,
            packageSizeMb = 1000f,
            usedPercentage = 0f,
            isThresholdBreached = false,
            warningThresholdPercent = 90,
            isBypassActive = false,
            firewallState = FirewallState.LOCKED_NO_PACKAGE,
        ),
    )
        private set

    var autoKillSwitchEnabled by mutableStateOf(true)
        private set

    fun initialize(context: Context) {
        val prefs = DataUsagePreferences(context)
        autoKillSwitchEnabled = prefs.autoKillSwitchEnabled
        refreshUsage(context)
        DataMeteringWorker.schedulePeriodicMonitoring(context)
    }

    fun refreshUsage(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            val summary = DataMeteringEngine.queryMobileDataUsage(context)
            viewModelScope.launch(Dispatchers.Main) {
                usageSummary = summary
            }
        }
    }

    fun updatePackageSize(sizeMb: Float, context: Context) {
        val prefs = DataUsagePreferences(context)
        prefs.packageSizeMb = sizeMb
        refreshUsage(context)
    }

    fun updateThreshold(threshold: Int, context: Context) {
        val prefs = DataUsagePreferences(context)
        prefs.warningThresholdPercent = threshold
        refreshUsage(context)
    }

    fun resetCycle(context: Context) {
        val prefs = DataUsagePreferences(context)
        prefs.resetCycleStartTime()
        refreshUsage(context)
    }

    fun resetBundleBaseline(newLimitMb: Float? = null, context: Context) {
        val prefs = DataUsagePreferences(context)
        prefs.resetBundleBaseline(context, newLimitMb)
        DataKillSwitchService.stopKillSwitch(context)
        refreshUsage(context)
    }

    fun startTemporaryBypass(context: Context, durationMillis: Long = 5 * 60 * 1000L) {
        val prefs = DataUsagePreferences(context)
        prefs.startTemporaryBypass(durationMillis)
        DataKillSwitchService.stopKillSwitch(context)
        refreshUsage(context)
    }

    fun activateManualBundle(quotaBytes: Long, validityDurationMillis: Long, context: Context) {
        val prefs = DataUsagePreferences(context)
        DataMeteringEngine.activateBundle(context, quotaBytes, validityDurationMillis)
        BundleExpiryWorker.scheduleExpiry(context, prefs.bundleExpiresAtMillis)
        DataKillSwitchService.stopKillSwitch(context)
        refreshUsage(context)
    }

    fun grantPinOverride(context: Context, durationMillis: Long = 5 * 60 * 1000L) {
        val prefs = DataUsagePreferences(context)
        prefs.firewallState = FirewallState.PIN_OVERRIDE
        prefs.overrideExpiresAtMillis = System.currentTimeMillis() + durationMillis
        prefs.isKillSwitchPersistedActive = false
        DataKillSwitchService.stopKillSwitch(context)
        usageSummary = usageSummary.copy(
            firewallState = FirewallState.PIN_OVERRIDE,
            overrideExpiresAtMillis = prefs.overrideExpiresAtMillis,
            isKillSwitchActive = false,
        )
        refreshUsage(context)
    }

    fun lockNow(context: Context) {
        DataMeteringEngine.lockNow(context)
        refreshUsage(context)
    }

    fun toggleAutoKillSwitch(enabled: Boolean, context: Context) {
        val prefs = DataUsagePreferences(context)
        prefs.autoKillSwitchEnabled = enabled
        autoKillSwitchEnabled = enabled
    }

    fun setGuardMode(mode: GuardMode, context: Context) {
        DataMeteringEngine.setGuardMode(context, mode)
        refreshUsage(context)
    }
}
