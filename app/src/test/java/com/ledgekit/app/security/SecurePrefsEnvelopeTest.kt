package com.ledgekit.app.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurePrefsEnvelopeTest {

    @Test
    fun `envelope formatting and parsing round-trips cleanly`() {
        val formatted = SecurePrefsHelper.formatEnvelope("YWJjMTIzNDU2Nzg5", "Y2lwaGVydGV4dA==")
        assertTrue(SecurePrefsHelper.isEncryptedEnvelope(formatted))
        val parts = SecurePrefsHelper.parseEnvelopeParts(formatted)
        assertEquals("YWJjMTIzNDU2Nzg5" to "Y2lwaGVydGV4dA==", parts)
    }

    @Test
    fun `legacy plaintext json passes through decryptFromPrefs unchanged`() {
        val legacyJson = """[{"id":"1","name":"Rent"}]"""
        assertFalse(SecurePrefsHelper.isEncryptedEnvelope(legacyJson))
        assertEquals(legacyJson, SecurePrefsHelper.decryptFromPrefs(legacyJson))
        assertNull(SecurePrefsHelper.decryptFromPrefs(null))
    }

    @Test
    fun `malformed encrypted envelopes are rejected safely`() {
        assertNull(SecurePrefsHelper.parseEnvelopeParts("plain_text"))
        assertNull(SecurePrefsHelper.parseEnvelopeParts("lk_enc_v1:"))
        assertNull(SecurePrefsHelper.parseEnvelopeParts("lk_enc_v1:onlyiv"))
        assertNull(SecurePrefsHelper.parseEnvelopeParts("lk_enc_v1::ct"))
        assertNull(SecurePrefsHelper.parseEnvelopeParts("lk_enc_v1:iv:"))
        assertNull(SecurePrefsHelper.parseEnvelopeParts("lk_enc_v1:iv:ct:extra"))
    }
}
