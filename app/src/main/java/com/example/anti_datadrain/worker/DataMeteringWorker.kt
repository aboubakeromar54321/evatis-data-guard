package com.example.anti_datadrain.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.anti_datadrain.R
import com.example.anti_datadrain.data.DataMeteringEngine
import com.example.anti_datadrain.data.DataUsagePreferences
import com.example.anti_datadrain.service.DataKillSwitchService
import java.util.concurrent.TimeUnit

class DataMeteringWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        Log.d(TAG, "DataMeteringWorker checking mobile data usage...")
        val prefs = DataUsagePreferences(applicationContext)
        val usageSummary = DataMeteringEngine.queryMobileDataUsage(applicationContext)

        if (usageSummary.isThresholdBreached && prefs.autoKillSwitchEnabled) {
            Log.w(
                TAG,
                "Mobile data threshold reached: ${usageSummary.usedPercentage}% of ${usageSummary.packageSizeMb}MB. Triggering Kill-Switch.",
            )

            // Trigger the VPN Kill-Switch
            DataKillSwitchService.startKillSwitch(applicationContext)

            // Send notification
            sendThresholdWarningNotification(
                usedMb = usageSummary.usedMb,
                packageSizeMb = usageSummary.packageSizeMb,
                thresholdPercent = usageSummary.warningThresholdPercent,
            )
        }

        return Result.success()
    }

    private fun sendThresholdWarningNotification(
        usedMb: Float,
        packageSizeMb: Float,
        thresholdPercent: Int,
    ) {
        val notificationManager =
            applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "EVATIS Threshold Alerts",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Notifications when cellular data package threshold is breached"
            }
            notificationManager.createNotificationChannel(channel)
        }

        val notificationText = String.format(
            java.util.Locale.US,
            "You have used %.1f MB (%.0f%% threshold) of your %.0f MB package. Cellular data packet drop activated.",
            usedMb,
            thresholdPercent.toFloat(),
            packageSizeMb,
        )

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setContentTitle("EVATIS Data Guard: Limit Reached")
            .setContentText(notificationText)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        private const val TAG = "DataMeteringWorker"
        private const val WORK_NAME = "evatis_data_metering_worker"
        private const val CHANNEL_ID = "evatis_threshold_alerts_channel"
        private const val NOTIFICATION_ID = 2002

        fun schedulePeriodicMonitoring(context: Context) {
            val workRequest = PeriodicWorkRequestBuilder<DataMeteringWorker>(
                15,
                TimeUnit.MINUTES,
            ).build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                workRequest,
            )
        }
    }
}
