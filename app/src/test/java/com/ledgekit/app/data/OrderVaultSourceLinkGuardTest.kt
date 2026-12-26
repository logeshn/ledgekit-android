package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrderVaultSourceLinkGuardTest {

    @Test
    fun hasOrderVaultLink_ignoresNonOrderVaultNamespaces() {
        assertFalse(OrderVaultStore.hasOrderVaultLink(null))
        assertFalse(OrderVaultStore.hasOrderVaultLink(""))
        assertFalse(OrderVaultStore.hasOrderVaultLink("stmt:ref:225837679283"))
        assertFalse(OrderVaultStore.hasOrderVaultLink("stmt:fp:2026-12-25|3500|abc"))
        assertFalse(OrderVaultStore.hasOrderVaultLink("fuel:42"))
        assertFalse(OrderVaultStore.hasOrderVaultLink("autofetch_abc123"))
        assertFalse(OrderVaultStore.hasOrderVaultLink("CSV_98765"))
    }

    @Test
    fun hasOrderVaultLink_detectsDirectAndMergedOrderVaultIds() {
        assertTrue(OrderVaultStore.hasOrderVaultLink("ZOMATO_12345"))
        assertTrue(OrderVaultStore.hasOrderVaultLink("MERGED:ZOMATO_12345"))
        assertTrue(OrderVaultStore.hasOrderVaultLink("MERGED:stmt:ref:225837679283,ZOMATO_12345"))
    }

    @Test
    fun stripOrderVaultIds_preservesNonOrderVaultProvenance() {
        assertNull(OrderVaultStore.stripOrderVaultIds(null))
        assertNull(OrderVaultStore.stripOrderVaultIds("MERGED:ZOMATO_12345"))
        assertEquals(
            "stmt:ref:225837679283",
            OrderVaultStore.stripOrderVaultIds("MERGED:stmt:ref:225837679283,ZOMATO_12345")
        )
        assertEquals(
            "fuel:42",
            OrderVaultStore.stripOrderVaultIds("fuel:42")
        )
    }

    @Test
    fun iciciPosSms_stripsCallAndSmsBlockBoilerplate() {
        val body = "INR 1,148.00 spent using ICICI Bank Card XX7009 on 25-Dec-26 on V MART. Call 1800 2662/SMS BLOCK 7009 to 9215676766."
        val parsed = UpiNotificationCaptureStore.parseNotificationPayload(
            packageName = "com.google.android.apps.messaging",
            title = "AX-ICICIB-S",
            body = body,
            timestampMillis = 1766640000000L
        )
        assertNotNull(parsed)
        assertEquals("V MART", parsed!!.merchant)
        assertFalse(parsed.merchant.contains("1800"))
        assertFalse(parsed.merchant.contains("BLOCK", ignoreCase = true))
    }
}
