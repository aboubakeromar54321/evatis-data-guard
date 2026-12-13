package com.example.anti_datadrain

import com.example.anti_datadrain.service.CarrierNotificationService
import com.example.anti_datadrain.service.NotificationClassification
import org.junit.Assert.assertTrue
import org.junit.Test

class CarrierNotificationParserTest {

    private val defaultSmsPkg = "com.google.android.apps.messaging"

    @Test
    fun testHardCutOffDepletion() {
        val sender = "EVATIS"
        val body = "Your Decouverte bundle is now 100% épuisé. Future traffic will be deducted from your main account."
        val result = CarrierNotificationService.classifyCarrierMessage(sender, body, defaultSmsPkg, defaultSmsPkg)

        assertTrue("Expected HardCutOff classification", result is NotificationClassification.HardCutOff)
    }

    @Test
    fun testThresholdWarning() {
        val sender = "123"
        val body = "Vous avez consommé 75% de votre forfait Decouverte. Il vous reste 250MB."
        val result = CarrierNotificationService.classifyCarrierMessage(sender, body, defaultSmsPkg, defaultSmsPkg)

        assertTrue("Expected ThresholdWarning classification", result is NotificationClassification.ThresholdWarning)
    }

    @Test
    fun testActivationExclusionIgnored() {
        val sender = "EVATIS"
        val body = "Félicitations! Votre forfait Decouverte a été activé avec succès. Profitez de 1GB."
        val result = CarrierNotificationService.classifyCarrierMessage(sender, body, defaultSmsPkg, defaultSmsPkg)

        assertTrue("Expected Ignored due to activation keyword", result is NotificationClassification.Ignored)
    }

    @Test
    fun testNonSmsAppIgnored() {
        val sender = "Friend"
        val body = "Hey, did you consume 75% of your data?"
        val result = CarrierNotificationService.classifyCarrierMessage(sender, body, "com.whatsapp", defaultSmsPkg)

        assertTrue("Expected Ignored due to non-SMS package", result is NotificationClassification.Ignored)
    }
}
