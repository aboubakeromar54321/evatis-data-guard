package com.example.anti_datadrain.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.anti_datadrain.data.DataMeteringEngine
import com.example.anti_datadrain.data.DataUsagePreferences
import java.util.concurrent.TimeUnit

class BundleExpiryWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        Log.d(TAG, "BundleExpiryWorker running... checking bundle expiration.")
        val prefs = DataUsagePreferences(applicationContext)
        val now = System.currentTimeMillis()
        if (prefs.bundleExpiresAtMillis > 0L && now >= prefs.bundleExpiresAtMillis) {
            Log.w(TAG, "Active bundle validity expired. Revoking bundle to LOCKED_NO_PACKAGE.")
            DataMeteringEngine.revokeBundleToLocked(applicationContext)
        }
        return Result.success()
    }

    companion object {
        private const val TAG = "BundleExpiryWorker"
        private const val WORK_NAME = "evatis_bundle_expiry_worker"

        fun scheduleExpiry(context: Context, expiresAtMillis: Long) {
            val delay = (expiresAtMillis - System.currentTimeMillis()).coerceAtLeast(0L)
            val workRequest = OneTimeWorkRequestBuilder<BundleExpiryWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                workRequest,
            )
        }
    }
}
