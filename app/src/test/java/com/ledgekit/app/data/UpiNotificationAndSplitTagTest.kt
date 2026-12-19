package com.ledgekit.app.data

import com.ledgekit.app.ui.screens.StatementExportOptions
import com.ledgekit.app.ui.screens.filterTransactionsForStatementExport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

class UpiNotificationAndSplitTagTest {

    @Test
    fun ignoresPromotionalCashbackAndCollectRequestNotifications() {
        val bhimPromo = UpiNotificationCaptureStore.parseNotificationPayload(
            packageName = "in.org.npci.upiapp",
            title = "₹250 Cashback Is Yours to Unlock!🔓",
            body = "Pay above ₹750 on Blinkit, Zepto, Instamart or bigbasket using RuPay Credit Card on BHIM & get up to ₹250 instant cashback. Offer valid this weekend only."
        )
        assertNull("BHIM cashback promo must be ignored", bhimPromo)

        val paytmPromo = UpiNotificationCaptureStore.parseNotificationPayload(
            packageName = "net.one97.paytm",
            title = "Unlock ₹5 Cashback Today!🎁",
            body = "Use code DATADEAL on your mobile recharge for the IND vs SL ODI. Recharge Now."
        )
        assertNull("Paytm cashback promo must be ignored", paytmPromo)

        val jioPromo = UpiNotificationCaptureStore.parseNotificationPayload(
            packageName = "com.google.android.apps.messaging",
            title = "JM620016",
            body = "Plan expired! Recharge your Jio no. 8610212742 with Rs:249 plan to get 2GB/day & 20% upto Rs.200 cashback from JioMart. Click https://amz.run/4znp"
        )
        assertNull("Jio promo SMS must be ignored", jioPromo)

        val bhimCollect = UpiNotificationCaptureStore.parseNotificationPayload(
            packageName = "com.google.android.apps.messaging",
            title = "AD-BHIMAP-S",
            body = "STATE TRANSPORT CORPORATION has requested money from you on your BHIM app. On approving the request, INR 705.00 will be debited from your account. NPCI"
        )
        assertNull("BHIM collect request must be ignored", bhimCollect)

        val iciciDue = UpiNotificationCaptureStore.parseNotificationPayload(
            packageName = "com.google.android.apps.messaging",
            title = "AX-ICICIT-S",
            body = "Pay Total Due of Rs 7,886.87 or Minimum Due Rs 1,898.00 by 30-Nov-25 for ICICI Bank Credit Card XX3003."
        )
        assertNull("Credit card due reminder must be ignored", iciciDue)
    }

    @Test
    fun parsesRealIndianBankSmsWithoutDisputeBoilerplateLeak() {
        val iciciUpi = UpiNotificationCaptureStore.parseNotificationPayload(
            packageName = "com.google.android.apps.messaging",
            title = "AX-ICICIT-S",
            body = "ICICI Bank Credit Card XX0009 debited for INR 30.00 on 19-Dec-26 for UPI-124726571249-SUMATHY. To dispute call 18001080/SMS BLOCK 0009 to 9215676766"
        )
        assertNotNull(iciciUpi)
        assertEquals("SUMATHY", iciciUpi?.merchant)
        assertEquals(3_000L, iciciUpi?.amountPaise)
        assertEquals("124726571249", iciciUpi?.referenceId)
        assertEquals(TxType.EXPENSE, iciciUpi?.txType)
        assertTrue(iciciUpi?.accountHint?.contains("XX0009") == true)

        val iciciPos = UpiNotificationCaptureStore.parseNotificationPayload(
            packageName = "com.google.android.apps.messaging",
            title = "JD-ICICIT-S",
            body = "INR 3,319.00 spent using ICICI Bank Card XX0009 on 21-Jun-25 on M S SAMCO MULTI. Avl Limit: INR 3,91,259.40. If not you, call 1800 2662/SMS BLOCK 0009 to 9215676766."
        )
        assertNotNull(iciciPos)
        assertEquals("M S SAMCO MULTI", iciciPos?.merchant)
        assertEquals(331_900L, iciciPos?.amountPaise)

        val pluxee = UpiNotificationCaptureStore.parseNotificationPayload(
            packageName = "com.google.android.apps.messaging",
            title = "VM-Pluxee-S",
            body = "Rs. 122.80 spent from Pluxee Meal Card wallet, card no.xx9082 on 31-05-2025 20:46:35 at ZOMATO . Avl bal Rs.2844.22. Not you call 18002106919"
        )
        assertNotNull(pluxee)
        assertEquals("ZOMATO", pluxee?.merchant)
        assertEquals(12_280L, pluxee?.amountPaise)

        val sbiBareAmount = UpiNotificationCaptureStore.parseNotificationPayload(
            packageName = "com.google.android.apps.messaging",
            title = "JK-SBIUPI-S",
            body = "Dear UPI user A/C X7648 debited by 200.00 on date 18Dec26 trf to PUMP 1 SHRI SELV Refno 132822107702 If not u? call-1800111109 for other services-18001234-SBI"
        )
        assertNotNull(sbiBareAmount)
        assertEquals("PUMP 1 SHRI SELV", sbiBareAmount?.merchant)
        assertEquals(20_000L, sbiBareAmount?.amountPaise)
        assertEquals("132822107702", sbiBareAmount?.referenceId)

        val indianBank = UpiNotificationCaptureStore.parseNotificationPayload(
            packageName = "com.google.android.apps.messaging",
            title = "BT-INDBNK-S",
            body = "A/c *7622 debited Rs. 5250.00 on 20-05-25 to CRED Club. UPI:550621678678. Not you? SMS BLOCK to 9231000001, Dial 1930 for Cyber Fraud - Indian Bank"
        )
        assertNotNull(indianBank)
        assertEquals("CRED Club", indianBank?.merchant)
        assertEquals(525_000L, indianBank?.amountPaise)
        assertEquals("550621678678", indianBank?.referenceId)

        val axisUpi = UpiNotificationCaptureStore.parseNotificationPayload(
            packageName = "com.google.android.apps.messaging",
            title = "JDAxisBk",
            body = "Debit INR 1300.00 A/c no. XX0020 02-11-21 11:27:03 UPI/P2A/130648191165/VINOTHKUM/ICICI Ban Bal INR 43656.83 SMS BLOCKUPI Cust ID to 8691000002, if not you-Axis Bank"
        )
        assertNotNull(axisUpi)
        assertEquals("VINOTHKUM", axisUpi?.merchant)
        assertEquals(130_000L, axisUpi?.amountPaise)
        assertEquals("130648191165", axisUpi?.referenceId)

        val ccPayment = UpiNotificationCaptureStore.parseNotificationPayload(
            packageName = "com.google.android.apps.messaging",
            title = "JX-ICICIT-S",
            body = "Payment of Rs 6,000.00 has been received on your ICICI Bank Credit Card XX0009 through Bharat Bill Payment System on 23-JUN-25."
        )
        assertNotNull(ccPayment)
        assertEquals(TxType.TRANSFER, ccPayment?.txType)
        assertEquals(600_000L, ccPayment?.amountPaise)
    }

    @Test
    fun deserializeQueuePurgesPreviouslyCapturedPromotionalNoise() {
        val raw = UpiNotificationCaptureStore.serializeQueue(
            listOf(
                PendingCapturedNotification(
                    id = "promo1",
                    packageName = "in.org.npci.upiapp",
                    appLabel = "BHIM UPI",
                    merchant = "Cashback Is Yours Unlock!",
                    amountPaise = 25_000L,
                    txType = TxType.INCOME,
                    rawText = "₹250 Cashback Is Yours to Unlock! Offer valid this weekend only."
                ),
                PendingCapturedNotification(
                    id = "real1",
                    packageName = "com.google.android.apps.messaging",
                    appLabel = "SMS",
                    merchant = "dispute call 18001080",
                    amountPaise = 3_000L,
                    txType = TxType.EXPENSE,
                    rawText = "AX-ICICIT-S - ICICI Bank Credit Card XX0009 debited for INR 30.00 on 19-Dec-26 for UPI-124726571249-SUMATHY. To dispute call 18001080/SMS BLOCK 0009 to 9215676766"
                )
            )
        )
        val loaded = UpiNotificationCaptureStore.deserializeQueue(raw)
        assertEquals(1, loaded.size)
        assertEquals("real1", loaded.first().id)
        assertEquals("SUMATHY", loaded.first().merchant)
        assertEquals("124726571249", loaded.first().referenceId)
    }

    @Test
    fun reconcilerAvoidsAccessoriesFallbackAndSupportsSplitAndMultiTag() {
        val categories = listOf(
            CategoryEntity(id = 1L, name = "Accessories", isIncome = false),
            CategoryEntity(id = 2L, name = "Fuel", isIncome = false),
            CategoryEntity(id = 3L, name = "Food", isIncome = false),
            CategoryEntity(id = 4L, name = "Misc", isIncome = false)
        )
        val wallets = listOf(WalletEntity(id = 10L, name = "Expense Tracker"))
        val entries = listOf(
            ParsedStatementEntry(
                id = "e1",
                title = "SUMATHY",
                rawDetails = "UPI-124726571249-SUMATHY",
                amountPaise = 20_000L,
                type = TxType.EXPENSE,
                dateMillis = 1_766_140_000_000L,
                referenceId = "124726571249"
            ),
            ParsedStatementEntry(
                id = "e2",
                title = "PUMP 1 SHRI SELV",
                rawDetails = "trf to PUMP 1 SHRI SELV",
                amountPaise = 20_000L,
                type = TxType.EXPENSE,
                dateMillis = 1_766_140_100_000L,
                referenceId = "132822107702"
            )
        )
        val reviewed = StatementImportReconciler.reconcile(
            entries = entries,
            existingTransactions = emptyList(),
            wallets = wallets,
            categories = categories,
            defaultWalletId = 10L
        )
        assertEquals(4L, reviewed[0].selectedCategoryId) // Misc, NOT Accessories
        assertEquals(2L, reviewed[1].selectedCategoryId) // Fuel via PUMP heuristic

        val split = StatementImportReconciler.splitStatementItem(
            items = reviewed,
            targetItemId = "e1",
            parts = listOf(
                StatementSplitPart("Lunch", 12_000L, 3L, "#friends #karur"),
                StatementSplitPart("Puffs & Coffee", 8_000L, 4L, "#snacks")
            )
        )
        assertEquals(3, split.size)
        assertEquals("e1_split_1", split[0].entry.id)
        assertEquals("e1_split_2", split[1].entry.id)
        assertTrue(split[0].sourceOrderId.endsWith("#split1"))
        assertTrue(split[1].sourceOrderId.endsWith("#split2"))
        assertEquals(12_000L, split[0].entry.amountPaise)
        assertEquals(8_000L, split[1].entry.amountPaise)

        val tagged = StatementImportReconciler.applyTagsToItems(
            items = split,
            targetItemIds = setOf("e1_split_1", "e2"),
            rawTags = listOf("shared", "#reimbursable")
        )
        assertEquals(
            listOf("friends", "karur", "shared", "reimbursable"),
            TransactionTagEngine.extractTags(tagged[0].editedNote)
        )
        assertEquals(
            listOf("shared", "reimbursable"),
            TransactionTagEngine.extractTags(tagged[2].editedNote)
        )
    }

    @Test
    fun statementExportFilterHonorsWalletTagAndTransferToggle() {
        val txs = listOf(
            TransactionEntity(id = 1L, walletId = 1L, categoryId = 1L, title = "Coffee", note = "#karur #snacks", amount = 30.0, amountPaise = 3_000L, type = TxType.EXPENSE, dateMillis = 1L),
            TransactionEntity(id = 2L, walletId = 2L, categoryId = 1L, title = "Kulfi Stock", note = "#business", amount = 500.0, amountPaise = 50_000L, type = TxType.EXPENSE, dateMillis = 2L),
            TransactionEntity(id = 3L, walletId = 1L, toWalletId = 2L, categoryId = 1L, title = "Self Transfer", note = "#karur", amount = 100.0, amountPaise = 10_000L, type = TxType.TRANSFER, dateMillis = 3L)
        )
        val filtered = filterTransactionsForStatementExport(
            transactions = txs,
            options = StatementExportOptions(
                yearMonth = YearMonth.of(2026, 12),
                walletId = 1L,
                tagFilter = "karur",
                includeTransfers = false
            )
        )
        assertEquals(1, filtered.size)
        assertEquals(1L, filtered.first().id)
    }
}
