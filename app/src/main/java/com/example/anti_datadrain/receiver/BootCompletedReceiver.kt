package com.example.anti_datadrain.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.util.Log
import com.example.anti_datadrain.data.DataMeteringEngine
import com.example.anti_datadrain.data.DataUsagePreferences
import com.example.anti_datadrain.service.DataKillSwitchService
import com.example.anti_datadrain.worker.DataMeteringWorker

class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            Log.i(TAG, "Received system broadcast: $action. Restoring EVATIS Data Guard protection state...")

            val prefs = DataUsagePreferences(context)
            val usageSummary = DataMeteringEngine.queryMobileDataUsage(context)

            val shouldReengageKillSwitch = prefs.isKillSwitchPersistedActive || usageSummary.isThresholdBreached

            if (shouldReengageKillSwitch) {
                // Verify VPN permission is granted before starting VpnService
                val isVpnGranted = try {
                    VpnService.prepare(context) == null
                } catch (_: Throwable) {
                    false
                }

                if (isVpnGranted) {
                    Log.w(TAG, "Re-engaging DataKillSwitchService after device reboot or update.")
                    DataKillSwitchService.startKillSwitch(context)
                } else {
                    Log.w(TAG, "Cannot re-engage Kill-Switch post-boot: VPN permission not granted or revoked.")
                }
            }

            // Re-schedule background metering worker
            DataMeteringWorker.schedulePeriodicMonitoring(context)
        }
    }

    companion object {
        private const val TAG = "BootCompletedReceiver"
    }
}
