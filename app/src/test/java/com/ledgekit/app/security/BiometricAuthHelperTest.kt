package com.ledgekit.app.security

import android.os.Build
import androidx.biometric.BiometricManager
import org.junit.Assert.assertEquals
import org.junit.Test

class BiometricAuthHelperTest {

    @Test
    fun deviceCredentialFallbackUsesDeviceCredentialOnlyOnApi30AndAbove() {
        val authenticators = BiometricAuthHelper.deviceCredentialFallbackAuthenticators(
            sdkInt = Build.VERSION_CODES.R
        )
        assertEquals(BiometricManager.Authenticators.DEVICE_CREDENTIAL, authenticators)
    }

    @Test
    fun deviceCredentialFallbackIncludesWeakBiometricOnPreApi30() {
        val authenticators = BiometricAuthHelper.deviceCredentialFallbackAuthenticators(
            sdkInt = Build.VERSION_CODES.Q
        )
        assertEquals(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            authenticators
        )
    }

    @Test
    fun allowedAuthenticatorsIncludesStrongWeakAndDeviceCredentialOnApi30Plus() {
        val authenticators = BiometricAuthHelper.allowedAuthenticators(
            sdkInt = Build.VERSION_CODES.R
        )
        assertEquals(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            authenticators
        )
    }
}
