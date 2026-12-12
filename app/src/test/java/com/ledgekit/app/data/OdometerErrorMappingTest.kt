package com.ledgekit.app.data

import org.junit.Assert.assertTrue
import org.junit.Test

class OdometerErrorMappingTest {

    @Test
    fun `play services unavailable maps to clear manual-entry guidance`() {
        val msg = OdometerParser.mapOcrErrorMessage(
            IllegalStateException("Google Play services is not available on this device (SERVICE_MISSING)")
        )
        assertTrue(msg.contains("Play services", ignoreCase = true))
        assertTrue(msg.contains("manually", ignoreCase = true))
    }

    @Test
    fun `optional model still downloading maps to clear retry or manual guidance`() {
        val msg = OdometerParser.mapOcrErrorMessage(
            RuntimeException("Waiting for the text optional module to be downloaded. Please wait.")
        )
        assertTrue(msg.contains("downloading", ignoreCase = true))
        assertTrue(msg.contains("manually", ignoreCase = true))
    }

    @Test
    fun `mlkit unavailable exception class maps to clear not-available message`() {
        val msg = OdometerParser.mapOcrErrorMessage(
            errorClassName = "com.google.mlkit.common.MlKitException",
            rawMessage = "Internal error has occurred when executing ML Kit tasks"
        )
        assertTrue(msg.contains("isn't available", ignoreCase = true))
        assertTrue(msg.contains("manually", ignoreCase = true))
    }

    @Test
    fun `generic throwable maps cleanly without exposing raw stack text`() {
        val msg = OdometerParser.mapOcrErrorMessage(UnsatisfiedLinkError("dlopen failed: libmlkit.so"))
        assertTrue(msg.contains("Enter the odometer manually", ignoreCase = true))
    }
}
