package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtractDiscardedStoreTest {

    private fun sampleEntry(
        id: String = "sms_101",
        title: String = "Credit Bureaus. Ignore if paid",
        amountPaise: Long = 1055227L,
        type: String = TxType.EXPENSE,
        dateMillis: Long = 1798612200000L,
        referenceId: String? = null,
        accountHint: String? = "ICICI Bank Credit Card XX3003"
    ) = ParsedStatementEntry(
        id = id,
        title = title,
        rawDetails = "Due reminder",
        amountPaise = amountPaise,
        type = type,
        dateMillis = dateMillis,
        hasTimeComponent = true,
        referenceId = referenceId,
        accountHint = accountHint,
        sourceApp = "SMS • ICICI"
    )

    @Test
    fun fingerprintIsStableAcrossDifferentSmsIds() {
        val first = sampleEntry(id = "sms_101")
        val second = sampleEntry(id = "sms_999")
        assertEquals(
            ExtractDiscardedStore.fingerprintFor(first),
            ExtractDiscardedStore.fingerprintFor(second)
        )
    }

    @Test
    fun fingerprintUsesReferenceIdWhenPresentAndNormalizesCase() {
        val a = sampleEntry(title = "PAZHAMUD", referenceId = "CITIN26778874176")
        val b = sampleEntry(title = "Different Title", referenceId = "  citin26778874176 ")
        assertEquals(
            ExtractDiscardedStore.fingerprintFor(a),
            ExtractDiscardedStore.fingerprintFor(b)
        )
    }

    @Test
    fun fingerprintDiffersForDistinctAmountsOrCards() {
        val card1 = sampleEntry(accountHint = "ICICI Bank Credit Card XX3003")
        val card2 = sampleEntry(accountHint = "ICICI Bank Credit Card XX7009")
        assertNotEquals(
            ExtractDiscardedStore.fingerprintFor(card1),
            ExtractDiscardedStore.fingerprintFor(card2)
        )
    }

    @Test
    fun serializeAndDeserializeRoundTripsAllFields() {
        val e1 = ExtractDiscardedStore.fromParsedEntry(
            entry = sampleEntry(referenceId = "125221137484"),
            discardedAtMillis = 1798620000000L
        )
        val e2 = ExtractDiscardedStore.fromParsedEntry(
            entry = sampleEntry(title = "Bill Reminder", amountPaise = 1635111L, referenceId = null),
            discardedAtMillis = 1798625000000L
        )
        val json = ExtractDiscardedStore.serialize(listOf(e1, e2))
        val restored = ExtractDiscardedStore.deserialize(json)

        assertEquals(2, restored.size)
        // Sorted newest discarded first
        assertEquals(e2.fingerprint, restored[0].fingerprint)
        assertEquals(e1.fingerprint, restored[1].fingerprint)
        assertEquals("125221137484", restored[1].referenceId)
        assertEquals(1055227L, restored[1].amountPaise)
        assertEquals("SMS • ICICI", restored[1].sourceApp)
    }

    @Test
    fun filterOutDiscardedHidesMatchingEntriesAndRestoreRebuildsEntry() {
        val junk = sampleEntry(id = "sms_1", title = "Credit Bureaus. Ignore if paid")
        val valid = sampleEntry(id = "sms_2", title = "PAZHAMUD", amountPaise = 6500L, referenceId = "125221137484")
        val discarded = ExtractDiscardedStore.fromParsedEntry(junk)

        val remaining = ExtractDiscardedStore.filterOutDiscarded(
            entries = listOf(junk, valid),
            discardedFingerprints = setOf(discarded.fingerprint)
        )
        assertEquals(1, remaining.size)
        assertEquals("PAZHAMUD", remaining.first().title)

        val rebuilt = ExtractDiscardedStore.toParsedStatementEntry(discarded)
        assertEquals(junk.title, rebuilt.title)
        assertEquals(junk.amountPaise, rebuilt.amountPaise)
        assertEquals(discarded.fingerprint, ExtractDiscardedStore.fingerprintFor(rebuilt))
        assertTrue(rebuilt.id.startsWith("restored_"))
    }
}
