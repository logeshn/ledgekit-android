package com.ledgekit.app.data

import com.ledgekit.app.security.LedgeKitKeystoreManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleDriveAuthManagerTest {

    @Test
    fun passphraseEnvelopeRoundTripsAndRejectsWrongPassphrase() {
        val plain = """{"app":"LedgeKit","transactions":[{"id":1,"amountPaise":10000}]}"""
        val enc = LedgeKitKeystoreManager.encryptBackupWithPassphrase(plain, "strong-pass-123")
        assertTrue(LedgeKitKeystoreManager.isPassphraseEncryptedBackup(enc))
        val dec = LedgeKitKeystoreManager.decryptBackupWithPassphrase(enc, "strong-pass-123")
        assertEquals(plain, dec)

        val wrongFailed = runCatching {
            LedgeKitKeystoreManager.decryptBackupWithPassphrase(enc, "wrong-pass")
        }.isFailure
        assertTrue(wrongFailed)
    }

    @Test
    fun driveRevisionConflictExceptionPreservesMessage() {
        val ex = GoogleDriveAuthManager.DriveRevisionConflictException("Remote changed")
        assertEquals("Remote changed", ex.message)
    }
}
