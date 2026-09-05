package com.cardify.app.ui.security

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.cardify.app.R

sealed interface BiometricResult {
    data object Success : BiometricResult
    data class Error(val errorString: String) : BiometricResult
    data object HardwareUnavailable : BiometricResult
    data object FeatureUnavailable : BiometricResult
}

class BiometricPromptManager(private val activity: FragmentActivity) {

    fun canAuthenticate(): Boolean {
        val biometricManager = BiometricManager.from(activity)
        return biometricManager.canAuthenticate(BIOMETRIC_STRONG or DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun showBiometricPrompt(
        title: String? = null,
        subtitle: String? = null,
        onResult: (BiometricResult) -> Unit
    ) {
        val resolvedTitle = title ?: activity.getString(R.string.biometric_prompt_title)
        val resolvedSubtitle = subtitle ?: activity.getString(R.string.biometric_prompt_subtitle)
        val executor = ContextCompat.getMainExecutor(activity)
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(resolvedTitle)
            .setSubtitle(resolvedSubtitle)
            .setAllowedAuthenticators(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)
            .build()

        val biometricPrompt = BiometricPrompt(activity, executor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onResult(BiometricResult.Success)
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                onResult(BiometricResult.Error(errString.toString()))
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                onResult(BiometricResult.Error(activity.getString(R.string.biometric_not_recognized)))
            }
        })

        biometricPrompt.authenticate(promptInfo)
    }
}
