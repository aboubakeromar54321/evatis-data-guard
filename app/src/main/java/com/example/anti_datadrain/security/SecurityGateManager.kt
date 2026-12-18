package com.example.anti_datadrain.security

import android.text.InputType
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.anti_datadrain.data.DataUsagePreferences
import java.security.MessageDigest

object SecurityGateManager {

    fun hashPin(pin: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(pin.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun isPinSet(activity: FragmentActivity): Boolean {
        return DataUsagePreferences(activity).overridePinHash != null
    }

    fun setPin(activity: FragmentActivity, pin: String) {
        DataUsagePreferences(activity).overridePinHash = hashPin(pin)
    }

    fun verifyPin(activity: FragmentActivity, pin: String): Boolean {
        val prefs = DataUsagePreferences(activity)
        val savedHash = prefs.overridePinHash ?: return false
        return savedHash == hashPin(pin)
    }

    fun authenticateOverride(
        activity: FragmentActivity,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val prefs = DataUsagePreferences(activity)
        if (prefs.overridePinHash == null) {
            showSetPinDialog(activity, onSuccess)
            return
        }

        val biometricManager = BiometricManager.from(activity)
        val canAuth = biometricManager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            showPinVerificationDialog(activity, onSuccess, onError)
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val biometricPrompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    showPinVerificationDialog(activity, onSuccess, onError)
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                }
            },
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("EVATIS Data Guard Security Gate")
            .setSubtitle("Authenticate to authorize temporary override or PIN change")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            )
            .build()

        try {
            biometricPrompt.authenticate(promptInfo)
        } catch (e: Throwable) {
            showPinVerificationDialog(activity, onSuccess, onError)
        }
    }

    fun showSetPinDialog(activity: FragmentActivity, onSuccess: () -> Unit) {
        val input = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_TEXT_VARIATION_PASSWORD
            hint = "Enter 4-digit Guard PIN"
        }
        AlertDialog.Builder(activity)
            .setTitle("Set Guard PIN")
            .setMessage("Create a 4-digit PIN to secure emergency overrides and settings.")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val pinText = input.text.toString().trim()
                if (pinText.length >= 4) {
                    setPin(activity, pinText)
                    onSuccess()
                } else {
                    showSetPinDialog(activity, onSuccess)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showPinVerificationDialog(
        activity: FragmentActivity,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val input = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_TEXT_VARIATION_PASSWORD
            hint = "Enter 4-digit Guard PIN"
        }
        AlertDialog.Builder(activity)
            .setTitle("Guard PIN Verification")
            .setMessage("Biometric unavailable. Enter your 4-digit Guard PIN to proceed.")
            .setView(input)
            .setPositiveButton("Verify") { _, _ ->
                val pinText = input.text.toString().trim()
                if (verifyPin(activity, pinText)) {
                    onSuccess()
                } else {
                    onError("Incorrect Guard PIN.")
                }
            }
            .setNegativeButton("Cancel") { _, _ ->
                onError("Authentication canceled.")
            }
            .show()
    }
}
