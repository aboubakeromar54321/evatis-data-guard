package com.example.anti_datadrain.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.anti_datadrain.R

sealed class NotificationClassification {
    data class HardCutOff(val matchedKeyword: String) : NotificationClassification()
    data class ThresholdWarning(val matchedKeyword: String) : NotificationClassification()
    object Ignored : NotificationClassification()
}

class CarrierNotificationService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn == null) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString() ?: ""

        val body = "$text $subText".trim()
        val packageName = sbn.packageName
        val defaultSmsPkg = try {
            Telephony.Sms.getDefaultSmsPackage(applicationContext)
        } catch (_: Throwable) {
            null
        }

        val classification = classifyCarrierMessage(
            sender = title,
            body = body,
            packageName = packageName,
            defaultSmsPackage = defaultSmsPkg,
        )

        when (classification) {
            is NotificationClassification.HardCutOff -> {
                Log.w(TAG, "HARD DEPLETION CUT-OFF detected from [$title / $packageName] matching '${classification.matchedKeyword}': \"$body\"")
                broadcastWarning(packageName, body, classification.matchedKeyword, isHardCutOff = true)
                DataKillSwitchService.startKillSwitch(applicationContext)
            }
            is NotificationClassification.ThresholdWarning -> {
                Log.i(TAG, "THRESHOLD WARNING detected from [$title / $packageName] matching '${classification.matchedKeyword}': \"$body\"")
                broadcastWarning(packageName, body, classification.matchedKeyword, isHardCutOff = false)
                postThresholdWarningNotification(applicationContext, body)
            }
            is NotificationClassification.Ignored -> {
                // Ignore personal messages, activations, or irrelevant notifications
            }
        }
    }

    private fun broadcastWarning(packageName: String, content: String, keyword: String, isHardCutOff: Boolean) {
        val warningIntent = Intent(ACTION_CARRIER_WARNING_DETECTED).apply {
            setPackage(packageName)
            putExtra(EXTRA_PACKAGE_NAME, packageName)
            putExtra(EXTRA_CONTENT, content)
            putExtra(EXTRA_MATCHED_KEYWORD, keyword)
            putExtra(EXTRA_IS_HARD_CUTOFF, isHardCutOff)
            putExtra(EXTRA_TIMESTAMP, System.currentTimeMillis())
        }
        sendBroadcast(warningIntent)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.i(TAG, "CarrierNotificationService connected and listening.")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Log.w(TAG, "CarrierNotificationService disconnected.")
    }

    companion object {
        private const val TAG = "CarrierNotification"

        const val ACTION_CARRIER_WARNING_DETECTED = "com.example.anti_datadrain.ACTION_CARRIER_WARNING_DETECTED"
        const val EXTRA_PACKAGE_NAME = "extra_package_name"
        const val EXTRA_CONTENT = "extra_content"
        const val EXTRA_MATCHED_KEYWORD = "extra_matched_keyword"
        const val EXTRA_IS_HARD_CUTOFF = "extra_is_hard_cutoff"
        const val EXTRA_TIMESTAMP = "extra_timestamp"

        private const val WARNING_CHANNEL_ID = "carrier_warnings"
        private const val WARNING_NOTIFICATION_ID = 3003

        fun handleSimulatedMessage(context: Context, sender: String, body: String) {
            val classification = classifyCarrierMessage(
                sender = sender,
                body = body,
                packageName = context.packageName,
                defaultSmsPackage = context.packageName,
            )
            when (classification) {
                is NotificationClassification.ThresholdWarning -> {
                    Log.i(TAG, "Simulated Threshold Warning: ${classification.matchedKeyword}")
                    postThresholdWarningNotification(context, body)
                }
                is NotificationClassification.HardCutOff -> {
                    Log.w(TAG, "Simulated Hard Cut-Off: ${classification.matchedKeyword}")
                    postThresholdWarningNotification(context, body)
                    DataKillSwitchService.startKillSwitch(context)
                }
                is NotificationClassification.Ignored -> {
                    Log.d(TAG, "Simulated message ignored.")
                }
            }
        }

        private fun postThresholdWarningNotification(context: Context, content: String) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channelId = WARNING_CHANNEL_ID

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    channelId,
                    "Carrier Warnings",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "High-priority alerts for carrier data consumption thresholds"
                }
                notificationManager.createNotificationChannel(channel)
            }

            val notification = NotificationCompat.Builder(context, channelId)
                .setContentTitle("EVATIS Data Guard: Warning")
                .setContentText(content)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()

            notificationManager.notify(WARNING_NOTIFICATION_ID, notification)
        }

        private val KNOWN_SMS_PACKAGES = setOf(
            "com.google.android.apps.messaging",
            "com.android.mms",
            "com.samsung.android.messaging",
            "com.android.providers.telephony",
            "com.google.android.talk",
        )

        private val CARRIER_SENDER_KEYWORDS = listOf(
            "evatis",
            "djibouti telecom",
            "djtelecom",
            "telecom",
            "123",
            "124",
        )

        private val ACTIVATION_EXCLUSION_KEYWORDS = listOf(
            "activé",
            "active",
            "souscrit",
            "souscription",
            "bienvenue",
            "rechargé",
            "recharge",
            "activated",
            "subscribed",
            "succès",
            "success",
        )

        private val HARD_CUTOFF_KEYWORDS = listOf(
            "100%",
            "épuisé",
            "epuise",
            "epuisé",
            "épuisée",
            "epuisee",
            "out of stock",
            "hors forfait",
            "forfait consommé",
            "forfait consomme",
            "deducted from your main account",
            "fin du forfait",
            "plus de credit",
            "plus de crédit",
        )

        private val THRESHOLD_WARNING_KEYWORDS = listOf(
            "75%",
            "80%",
            "90%",
            "reste",
            "consommé",
            "consomme",
            "a consomme",
            "75 pourcent",
            "90 pourcent",
            "75 %",
            "90 %",
        )

        /**
         * Pure, unit-testable classification function for incoming carrier SMS messages.
         */
        fun classifyCarrierMessage(
            sender: String,
            body: String,
            packageName: String,
            defaultSmsPackage: String?,
        ): NotificationClassification {
            val lowerPkg = packageName.lowercase()
            val lowerSender = sender.lowercase()
            val lowerBody = body.lowercase()

            // 1. Package & Sender Filtering
            val isSmsPackage = lowerPkg == defaultSmsPackage?.lowercase() ||
                KNOWN_SMS_PACKAGES.any { lowerPkg.contains(it) }

            val isCarrierSender = CARRIER_SENDER_KEYWORDS.any { lowerSender.contains(it) } ||
                lowerSender.toIntOrNull() != null && lowerSender.length <= 5 // Shortcodes like "123"

            if (!isSmsPackage && !isCarrierSender) {
                return NotificationClassification.Ignored
            }

            // 2. Activation / Confirmation Exclusion
            val hasExclusion = ACTIVATION_EXCLUSION_KEYWORDS.any {
                lowerBody.contains(it) || lowerSender.contains(it)
            }
            if (hasExclusion) {
                return NotificationClassification.Ignored
            }

            // 3. Two-Tier Classification
            // Tier 2: Hard Depletion Cut-Off
            val hardKeyword = HARD_CUTOFF_KEYWORDS.firstOrNull { lowerBody.contains(it) }
            if (hardKeyword != null) {
                return NotificationClassification.HardCutOff(hardKeyword)
            }

            // Tier 1: Threshold Warning
            val warningKeyword = THRESHOLD_WARNING_KEYWORDS.firstOrNull { lowerBody.contains(it) }
            if (warningKeyword != null) {
                return NotificationClassification.ThresholdWarning(warningKeyword)
            }

            return NotificationClassification.Ignored
        }
    }
}
