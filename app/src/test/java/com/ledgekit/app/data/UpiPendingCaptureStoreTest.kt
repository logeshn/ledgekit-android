package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UpiPendingCaptureStoreTest {

    @Test
    fun deduplicatesByReferenceIdAndTimeWindow() {
        val first = PendingUpiCapture(
            id = "1",
            amountPaise = 24_550L,
            type = TxType.EXPENSE,
            merchant = "Swiggy",
            referenceId = "435198201234",
            sourceApp = "GPay",
            capturedAtMillis = 1_000_000L
        )
        val sameRef = first.copy(id = "2", capturedAtMillis = 2_000_000L)
        assertNull(UpiPendingCaptureStore.mergeIfNotDuplicate(listOf(first), sameRef))

        val fuzzyDup = first.copy(id = "3", referenceId = null, capturedAtMillis = 1_050_000L)
        assertNull(UpiPendingCaptureStore.mergeIfNotDuplicate(listOf(first), fuzzyDup))

        val distinct = first.copy(id = "4", referenceId = "999999999999", amountPaise = 50_000L)
        val merged = UpiPendingCaptureStore.mergeIfNotDuplicate(listOf(first), distinct)
        assertNotNull(merged)
        assertEquals(2, merged?.size)
        assertEquals("4", merged?.first()?.id)
    }

    @Test
    fun encodesAndDecodesPendingListRoundTrip() {
        val list = listOf(
            PendingUpiCapture(
                id = "cap-1",
                amountPaise = 150_000L,
                type = TxType.INCOME,
                merchant = "Kulfi Wholesale",
                referenceId = "UTR987654321",
                sourceApp = "HDFC",
                capturedAtMillis = 1_700_000_000_000L
            )
        )
        val encoded = UpiPendingCaptureStore.encodeList(list)
        val decoded = UpiPendingCaptureStore.decodeList(encoded)
        assertEquals(1, decoded.size)
        assertEquals("cap-1", decoded[0].id)
        assertEquals(150_000L, decoded[0].amountPaise)
        assertEquals(TxType.INCOME, decoded[0].type)
        assertEquals("Kulfi Wholesale", decoded[0].merchant)
        assertEquals("UTR987654321", decoded[0].referenceId)
    }
}
