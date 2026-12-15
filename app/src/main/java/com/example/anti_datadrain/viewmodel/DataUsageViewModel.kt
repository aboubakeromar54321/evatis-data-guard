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
import com.example.anti_datadrain.service.DataKillSwitchService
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

    fun toggleAutoKillSwitch(enabled: Boolean, context: Context) {
        val prefs = DataUsagePreferences(context)
        prefs.autoKillSwitchEnabled = enabled
        autoKillSwitchEnabled = enabled
    }
}
