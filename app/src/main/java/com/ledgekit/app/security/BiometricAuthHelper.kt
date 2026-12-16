package com.ledgekit.app.security

import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Encapsulates Android BiometricPrompt + Keystore CryptoObject authentication
 * with graceful fallback to device screen lock credentials.
 */
object BiometricAuthHelper {

    fun allowedAuthenticators(sdkInt: Int = Build.VERSION.SDK_INT): Int {
        return if (sdkInt >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        }
    }

    /**
     * Authenticator bitmask used when the user explicitly requests Screen Lock
     * (PIN/Pattern/Password) fallback from the Strong Biometric prompt.
     * On API 30+, [BiometricManager.Authenticators.DEVICE_CREDENTIAL] alone opens
     * the device credential screen directly instead of re-prompting biometrics.
     * On API 26–29, AndroidX Biometric requires combining with BIOMETRIC_WEAK.
     */
    internal fun deviceCredentialFallbackAuthenticators(sdkInt: Int = Build.VERSION.SDK_INT): Int {
        return if (sdkInt >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        }
    }

    fun canUseBiometricAuth(activity: FragmentActivity): Boolean {
        val status = BiometricManager.from(activity).canAuthenticate(allowedAuthenticators())
        return status == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun launchDeviceCredentialFallbackPrompt(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
        preferDeviceCredentialOnly: Boolean = false
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    onError(errString.toString())
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    onError("Authentication failed. Try again.")
                }
            }
        )
        val authenticators = if (preferDeviceCredentialOnly) {
            val credentialOnly = deviceCredentialFallbackAuthenticators()
            val manager = BiometricManager.from(activity)
            if (manager.canAuthenticate(credentialOnly) == BiometricManager.BIOMETRIC_SUCCESS) {
                credentialOnly
            } else {
                allowedAuthenticators()
            }
        } else {
            allowedAuthenticators()
        }
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(promptInfo)
    }

    fun launchBiometricPrompt(
        activity: FragmentActivity,
        title: String = "Unlock LedgeKit",
        subtitle: String = "Use your fingerprint or device screen lock to continue",
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (!canUseBiometricAuth(activity)) {
            onError("No fingerprint or screen lock is set up on this device.")
            return
        }
        val strongAvailable = BiometricManager.from(activity)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
        val cryptoCipher = if (strongAvailable) {
            LedgeKitKeystoreManager.createBiometricCryptoCipher()
        } else {
            null
        }
        if (cryptoCipher != null) {
            val executor = ContextCompat.getMainExecutor(activity)
            val prompt = BiometricPrompt(
                activity,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        super.onAuthenticationSucceeded(result)
                        val verified = runCatching {
                            val cipher = result.cryptoObject?.cipher ?: error("Missing authenticated cipher")
                            cipher.doFinal("ledgekit_unlock".toByteArray(Charsets.UTF_8))
                            true
                        }.getOrDefault(false)
                        if (verified) {
                            onSuccess()
                        } else {
                            onError("Biometric cryptographic verification failed. Try again.")
                        }
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        super.onAuthenticationError(errorCode, errString)
                        if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON) {
                            launchDeviceCredentialFallbackPrompt(
                                activity = activity,
                                title = title,
                                subtitle = subtitle,
                                onSuccess = onSuccess,
                                onError = onError,
                                preferDeviceCredentialOnly = true
                            )
                        } else {
                            onError(errString.toString())
                        }
                    }

                    override fun onAuthenticationFailed() {
                        super.onAuthenticationFailed()
                        onError("Fingerprint not recognized. Try again.")
                    }
                }
            )
            val promptInfo = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButtonText("Use Screen Lock")
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
                .build()
            val started = runCatching {
                prompt.authenticate(promptInfo, BiometricPrompt.CryptoObject(cryptoCipher))
                true
            }.getOrDefault(false)
            if (started) return
        }
        launchDeviceCredentialFallbackPrompt(
            activity = activity,
            title = title,
            subtitle = subtitle,
            onSuccess = onSuccess,
            onError = onError,
            preferDeviceCredentialOnly = false
        )
    }
}
