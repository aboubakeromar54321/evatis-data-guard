package com.example.anti_datadrain.service

import android.app.Notification
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

class CarrierNotificationService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn == null) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString() ?: ""

        val combinedText = "$title $text $subText"

        if (combinedText.isNotBlank()) {
            evaluateNotificationText(sbn.packageName, combinedText)
        }
    }

    private fun evaluateNotificationText(packageName: String, content: String) {
        val lowerContent = content.lowercase()
        val matchedKeyword = DEFAULT_TRIGGER_KEYWORDS.firstOrNull { keyword ->
            lowerContent.contains(keyword.lowercase())
        }

        if (matchedKeyword != null) {
            Log.w(TAG, "Carrier depletion warning detected from [$packageName] matching keyword '$matchedKeyword': \"$content\"")

            // Broadcast carrier warning event
            val warningIntent = Intent(ACTION_CARRIER_WARNING_DETECTED).apply {
                putExtra(EXTRA_PACKAGE_NAME, packageName)
                putExtra(EXTRA_CONTENT, content)
                putExtra(EXTRA_MATCHED_KEYWORD, matchedKeyword)
                putExtra(EXTRA_TIMESTAMP, System.currentTimeMillis())
            }
            sendBroadcast(warningIntent)

            // Trigger the Data Kill-Switch immediately to prevent out-of-bundle charges
            DataKillSwitchService.startKillSwitch(applicationContext)
        }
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
        const val EXTRA_TIMESTAMP = "extra_timestamp"

        val DEFAULT_TRIGGER_KEYWORDS = listOf(
            "75%",
            "90%",
            "100%",
            "out of stock",
            "épuisé",
            "epuise",
            "decouverte",
            "découverte",
            "solde",
            "depleted",
            "consumed",
            "forfait",
            "data package",
            "hors forfait",
        )
    }
}
