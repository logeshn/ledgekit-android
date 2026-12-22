package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitLiveSyncClientTest {

    @Test
    fun aesGcmEncryptDecryptRoundTripPreservesJson() {
        val key = SplitLiveSyncClient.generateRandomBase64Url(32)
        val sampleJson = """{"name":"Ooty","members":["You","Loki"],"expenses":[{"title":"Hotel","amount":50000}]}"""

        val cipher1 = SplitLiveSyncClient.encryptJsonPayload(sampleJson, key)
        val cipher2 = SplitLiveSyncClient.encryptJsonPayload(sampleJson, key)

        // Random IV ensures identical plaintext produces different ciphertexts
        assertNotEquals(cipher1, cipher2)
        assertEquals(sampleJson, SplitLiveSyncClient.decryptJsonPayload(cipher1, key))
        assertEquals(sampleJson, SplitLiveSyncClient.decryptJsonPayload(cipher2, key))
    }

    @Test
    fun buildLiveShareUrlEncodesWorkerAndPlacesKeyInFragment() {
        val url = SplitLiveSyncClient.buildLiveShareUrl(
            viewerBaseUrl = "https://logeshn.github.io/ledgekit-android/split.html",
            liveId = "AbCdEf123456",
            workerBaseUrl = "https://ledgekit-split-live.example.workers.dev/",
            aesKeyB64Url = "SecretKey123"
        )
        assertTrue(url.startsWith("https://logeshn.github.io/ledgekit-android/split.html?id=AbCdEf123456&api="))
        assertTrue(url.endsWith("#k=SecretKey123"))
    }

    @Test
    fun buildLiveShareUrlOmitsApiParamForDefaultWorker() {
        val url = SplitLiveSyncClient.buildLiveShareUrl(
            viewerBaseUrl = "https://logeshn.github.io/ledgekit-android/split.html",
            liveId = "AbCdEf123456",
            workerBaseUrl = SplitLiveSyncClient.DEFAULT_WORKER_BASE_URL,
            aesKeyB64Url = "SecretKey123"
        )
        assertEquals(
            "https://logeshn.github.io/ledgekit-android/split.html?id=AbCdEf123456#k=SecretKey123",
            url
        )
    }
}
