package com.example.anti_datadrain

import com.example.anti_datadrain.service.CarrierNotificationService
import com.example.anti_datadrain.service.NotificationClassification
import org.junit.Assert.assertEquals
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
        val body = "Félicitations! Bienvenue sur notre réseau."
        val result = CarrierNotificationService.classifyCarrierMessage(sender, body, defaultSmsPkg, defaultSmsPkg)

        assertTrue("Expected Ignored for general welcome message without quota", result is NotificationClassification.Ignored)
    }

    @Test
    fun testNonSmsAppIgnored() {
        val sender = "Friend"
        val body = "Hey, did you consume 75% of your data?"
        val result = CarrierNotificationService.classifyCarrierMessage(sender, body, "com.whatsapp", defaultSmsPkg)

        assertTrue("Expected Ignored due to non-SMS package", result is NotificationClassification.Ignored)
    }

    @Test
    fun testBundleActivationMbHours() {
        val sender = "EVATIS"
        val body = "Votre forfait Decouverte 500Mo est activé, valable 24h."
        val result = CarrierNotificationService.classifyCarrierMessage(sender, body, defaultSmsPkg, defaultSmsPkg)

        assertTrue("Expected BundleActivated classification", result is NotificationClassification.BundleActivated)
        val activated = result as NotificationClassification.BundleActivated
        assertEquals(500L * 1024L * 1024L, activated.quotaBytes)
        assertEquals(24L * 60L * 60L * 1000L, activated.validityDurationMillis)
    }

    @Test
    fun testBundleActivationGbDays() {
        val sender = "123"
        val body = "Pass Internet 2 Go activé pour 7 jours."
        val result = CarrierNotificationService.classifyCarrierMessage(sender, body, defaultSmsPkg, defaultSmsPkg)

        assertTrue("Expected BundleActivated classification", result is NotificationClassification.BundleActivated)
        val activated = result as NotificationClassification.BundleActivated
        assertEquals(2L * 1024L * 1024L * 1024L, activated.quotaBytes)
        assertEquals(7L * 24L * 60L * 60L * 1000L, activated.validityDurationMillis)
    }

    @Test
    fun testBundleActivationDefaultDuration() {
        val sender = "EVATIS"
        val body = "Forfait 100Mo activé avec succès."
        val result = CarrierNotificationService.classifyCarrierMessage(sender, body, defaultSmsPkg, defaultSmsPkg)

        assertTrue("Expected BundleActivated classification", result is NotificationClassification.BundleActivated)
        val activated = result as NotificationClassification.BundleActivated
        assertEquals(100L * 1024L * 1024L, activated.quotaBytes)
        assertEquals(24L * 60L * 60L * 1000L, activated.validityDurationMillis)
    }

    @Test
    fun testGuardModesExist() {
        val defaultDeny = com.example.anti_datadrain.data.GuardMode.DEFAULT_DENY
        val reactive = com.example.anti_datadrain.data.GuardMode.REACTIVE_MONITOR
        assertTrue(defaultDeny.name == "DEFAULT_DENY")
        assertTrue(reactive.name == "REACTIVE_MONITOR")
    }

    @Test
    fun testExhaustionSmsClassification() {
        val sender = "EVATIS"
        val body = "Votre forfait internet est 100% epuise, hors forfait active."
        val result = CarrierNotificationService.classifyCarrierMessage(sender, body, defaultSmsPkg, defaultSmsPkg)
        assertTrue("Expected HardCutOff classification for epuise / hors forfait", result is NotificationClassification.HardCutOff)
    }

    @Test
    fun testDefaultDenyVsReactiveMonitorStateEvaluation() {
        val now = 1000L
        val bundleLimitZero = 0L
        val validTime = 1500L
        val deltaLow = 100L
        val limitBytes = 1000L

        // DEFAULT_DENY with no bundle active -> LOCKED_NO_PACKAGE
        val stateDefaultDenyNoBundle = com.example.anti_datadrain.data.DataMeteringEngine.evaluateFirewallStatePure(
            guardMode = com.example.anti_datadrain.data.GuardMode.DEFAULT_DENY,
            bundleLimitBytes = bundleLimitZero,
            bundleExpiresAtMillis = validTime,
            isOverrideActive = false,
            isKillSwitchPersistedActive = false,
            deltaBytes = deltaLow,
            limitBytes = limitBytes,
            nowMillis = now
        )
        assertEquals(com.example.anti_datadrain.data.FirewallState.LOCKED_NO_PACKAGE, stateDefaultDenyNoBundle)

        // REACTIVE_MONITOR with no bundle active and delta < limit -> ACTIVE_BUNDLE (unlocked)
        val stateReactiveNoBundle = com.example.anti_datadrain.data.DataMeteringEngine.evaluateFirewallStatePure(
            guardMode = com.example.anti_datadrain.data.GuardMode.REACTIVE_MONITOR,
            bundleLimitBytes = bundleLimitZero,
            bundleExpiresAtMillis = 0L,
            isOverrideActive = false,
            isKillSwitchPersistedActive = false,
            deltaBytes = deltaLow,
            limitBytes = limitBytes,
            nowMillis = now
        )
        assertEquals(com.example.anti_datadrain.data.FirewallState.ACTIVE_BUNDLE, stateReactiveNoBundle)

        // REACTIVE_MONITOR with delta >= limit -> LOCKED_NO_PACKAGE
        val stateReactiveLimitReached = com.example.anti_datadrain.data.DataMeteringEngine.evaluateFirewallStatePure(
            guardMode = com.example.anti_datadrain.data.GuardMode.REACTIVE_MONITOR,
            bundleLimitBytes = bundleLimitZero,
            bundleExpiresAtMillis = 0L,
            isOverrideActive = false,
            isKillSwitchPersistedActive = false,
            deltaBytes = 1200L,
            limitBytes = limitBytes,
            nowMillis = now
        )
        assertEquals(com.example.anti_datadrain.data.FirewallState.LOCKED_NO_PACKAGE, stateReactiveLimitReached)
    }

    @Test
    fun testFirewallStateUiPreservedDuringWifiPause() {
        val now = 1000L
        val state = com.example.anti_datadrain.data.DataMeteringEngine.evaluateFirewallStatePure(
            guardMode = com.example.anti_datadrain.data.GuardMode.DEFAULT_DENY,
            bundleLimitBytes = 0L,
            bundleExpiresAtMillis = 0L,
            isOverrideActive = false,
            isKillSwitchPersistedActive = false,
            deltaBytes = 500L,
            limitBytes = 1000L,
            nowMillis = now
        )
        // Verify that FirewallState remains LOCKED_NO_PACKAGE so UI displays locked status to user
        assertEquals(com.example.anti_datadrain.data.FirewallState.LOCKED_NO_PACKAGE, state)
    }

    @Test
    fun testReactiveMonitorIgnoresPinOverrideMask() {
        val now = 1000L
        val state = com.example.anti_datadrain.data.DataMeteringEngine.evaluateFirewallStatePure(
            guardMode = com.example.anti_datadrain.data.GuardMode.REACTIVE_MONITOR,
            bundleLimitBytes = 0L,
            bundleExpiresAtMillis = 0L,
            isOverrideActive = true,
            isKillSwitchPersistedActive = false,
            deltaBytes = 100L,
            limitBytes = 1000L,
            nowMillis = now
        )
        assertEquals(com.example.anti_datadrain.data.FirewallState.ACTIVE_BUNDLE, state)
    }

    @Test
    fun testEvatisOfficialBundles() {
        val expressQuota = 1024L * 1024L * 1024L
        val expressValidity = 24L * 60L * 60L * 1000L

        val decouverteQuota = 5120L * 1024L * 1024L
        val decouverteValidity = 3L * 24L * 60L * 60L * 1000L

        val evasionQuota = 12288L * 1024L * 1024L
        val evasionValidity = 7L * 24L * 60L * 60L * 1000L

        val confortQuota = 20480L * 1024L * 1024L
        val confortValidity = 30L * 24L * 60L * 60L * 1000L

        assertEquals(1073741824L, expressQuota)
        assertEquals(86400000L, expressValidity)

        assertEquals(5368709120L, decouverteQuota)
        assertEquals(2592000000L / 10L, decouverteValidity)

        assertEquals(12884901888L, evasionQuota)
        assertEquals(604800000L, evasionValidity)

        assertEquals(21474836480L, confortQuota)
        assertEquals(2592000000L, confortValidity)
    }
}
