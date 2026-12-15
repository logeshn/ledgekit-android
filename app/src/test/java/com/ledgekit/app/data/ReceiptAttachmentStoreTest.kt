package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ReceiptAttachmentStoreTest {
    @Test
    fun extractReceiptFileNames_parsesMultipleTagsSafelyAndStripsPaths() {
        val note = "Lunch [receipt:rcpt_20260101_abcd1234.enc] extra [receipt:../escape/rcpt_2.jpg]"
        val extracted = ReceiptAttachmentStore.extractReceiptFileNames(note)
        assertEquals(listOf("rcpt_20260101_abcd1234.enc", "rcpt_2.jpg"), extracted)
    }

    @Test
    fun extractReceiptFileNames_emptyWhenNoTag() {
        assertEquals(emptyList<String>(), ReceiptAttachmentStore.extractReceiptFileNames("Normal note"))
    }
}
