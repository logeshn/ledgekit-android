package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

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

    @Test
    fun pruneOrphanReceiptsInDir_respectsGraceWindowAndReferencedFiles() {
        val tempDir = Files.createTempDirectory("rcpt_gc_test").toFile()
        try {
            val now = 1_700_000_000_000L
            val grace = ReceiptAttachmentStore.DEFAULT_ORPHAN_GRACE_MILLIS
            val referencedFile = tempDir.resolve("rcpt_referenced.enc").apply {
                writeText("ref")
                setLastModified(now - grace - 60_000L)
            }
            val freshOrphan = tempDir.resolve("rcpt_fresh_unsaved.enc").apply {
                writeText("fresh")
                setLastModified(now - 60_000L)
            }
            val staleOrphan = tempDir.resolve("rcpt_stale_orphan.enc").apply {
                writeText("stale")
                setLastModified(now - grace - 1_000L)
            }

            val deleted = ReceiptAttachmentStore.pruneOrphanReceiptsInDir(
                dir = tempDir,
                activeNotes = listOf("Bill [receipt:rcpt_referenced.enc]"),
                minAgeMillis = grace,
                nowMillis = now
            )

            assertEquals(1, deleted)
            assertTrue(referencedFile.exists())
            assertTrue(freshOrphan.exists())
            assertFalse(staleOrphan.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
