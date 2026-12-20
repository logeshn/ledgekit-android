package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class StatementImportParserTest {

    private val istZone: ZoneId = ZoneId.of("Asia/Kolkata")

    @Test
    fun parsesGooglePaySpacedPdfAndIgnoresHeaderTotals() {
        val gpayText = """
            Transaction statement
            9788178604, logeshkarur666@gmail.com
            Transaction statement period
            01 November 2026 - 30 November 2026
            Sent
            ₹71,130
            Received
            ₹75,016
            Date & time Transaction details Amount
            04 Nov, 2026
            09:07 AM
            Received from Jeevitha priya. R
            UPI Transaction ID: 667449302675
            Paid to State Bank of India 7648
            ₹5,014
            16 Nov, 2026
            08:40 AM
            Paid to Ajai
            UPI Transaction ID: 632055087327
            Paid by State Bank of India 7648
            ₹3,825
            25 Nov, 2026
            09:54 PM
            Self transfer to Axis Bank 0020
            UPI Transaction ID: 669530995643
            Paid by Indian Bank 7622
            ₹3,375
            30 Nov, 2026
            07:48 AM
            Received from Google Pay rewards
            UPI Transaction ID: 496306383346
            Paid to State Bank of India 7648
            ₹2
            Page 1 of 2
        """.trimIndent()

        val result = StatementImportParser.parseStatementText(gpayText, "gpay.pdf", istZone)
        assertEquals("Google Pay", result.sourceLabel)
        assertEquals(4, result.entries.size)

        val first = result.entries[0]
        assertEquals("Jeevitha priya. R", first.title)
        assertEquals(501_400L, first.amountPaise)
        assertEquals(TxType.INCOME, first.type)
        assertEquals("667449302675", first.referenceId)
        assertEquals("State Bank of India 7648", first.accountHint)

        val second = result.entries[1]
        assertEquals("Ajai", second.title)
        assertEquals(382_500L, second.amountPaise)
        assertEquals(TxType.EXPENSE, second.type)
        assertEquals("632055087327", second.referenceId)

        val third = result.entries[2]
        assertEquals(337_500L, third.amountPaise)
        assertEquals(TxType.TRANSFER, third.type)
        assertEquals("Indian Bank 7622", third.accountHint)
        assertEquals("Axis Bank 0020", third.toAccountHint)

        val fourth = result.entries[3]
        assertEquals("Google Pay rewards", fourth.title)
        assertEquals(200L, fourth.amountPaise)
        assertEquals(TxType.INCOME, fourth.type)
    }

    @Test
    fun parsesGooglePayCollapsedNoSpacePdfText() {
        val collapsedGpay = """
            Transactionstatement
            01November2026-30November2026
            Sent
            ₹71,130
            Date&time Transactiondetails Amount
            04Nov,2026
            09:07AM
            ReceivedfromJeevithapriya.R
            UPITransactionID:667449302675
            PaidtoStateBankofIndia7648
            ₹5,014
            22Nov,2026
            05:36AM
            PaidtoTamilNaduPower(TNPDCL)
            UPITransactionID:632699542605
            PaidbyStateBankofIndia7648
            ₹1,305
        """.trimIndent()

        val result = StatementImportParser.parseStatementText(collapsedGpay, "gpay.pdf", istZone)
        assertEquals(2, result.entries.size)
        assertEquals(TxType.INCOME, result.entries[0].type)
        assertEquals(501_400L, result.entries[0].amountPaise)
        assertEquals("667449302675", result.entries[0].referenceId)

        assertEquals(TxType.EXPENSE, result.entries[1].type)
        assertEquals(130_500L, result.entries[1].amountPaise)
        assertEquals("632699542605", result.entries[1].referenceId)
    }

    @Test
    fun parsesBhimTabularPdfRowsIncludingCreditsDebitsAndFailedStatus() {
        val bhimText = """
            Customer Mobile Number: +919788178604 Transaction History from 17/11/2026 to 17/12/2026
            Transaction History
            Date Time Bank Name Account Number Sender Receiver Payment ID/Reference Number Pay/Collect Amount (in Rs.) DR/CR Status
            17/12/2026 22:06:54 State Bank Of India XXXXXX7648 xxxxxxxhback@hdfcbank(NPCI BHIM) xxxxx78604@upi() 104728721956 PAY 8.00 CR SUCCESS
            13/12/2026 20:25:29 ICICI BANK RUPAY CREDIT CARD 652919XXXXXXXX09 xxxxx78604@upi(Logesh N) xYNTRA@axlN/A 202529127149 PAY 1144.00 DR SUCCESS
            03/12/2026 20:52:51 ICICI BANK RUPAY CREDIT CARD 652919XXXXXXXX09 xxxxx78604@upi(Logesh N) paytm.xx11lve@pty(Latha G) 205251269883 PAY 35.00 DR SUCCESS
            02/12/2026 10:00:00 AXIS BANK XXXX050020 xxxxx78604@upi(LOGESH N) xxxfiber-paytm@ptybl(xxxxxxxxTIED) 192628741942 PAY 500.00 DR FAILED
        """.trimIndent()

        val result = StatementImportParser.parseStatementText(bhimText, "bhim.pdf", istZone)
        assertEquals("BHIM UPI", result.sourceLabel)
        assertEquals(4, result.entries.size)

        assertEquals("NPCI BHIM", result.entries[0].title)
        assertEquals(TxType.INCOME, result.entries[0].type)
        assertEquals(800L, result.entries[0].amountPaise)
        assertEquals("104728721956", result.entries[0].referenceId)
        assertTrue(result.entries[0].isSuccessfulStatus)

        assertEquals("xYNTRA", result.entries[1].title)
        assertEquals(TxType.EXPENSE, result.entries[1].type)
        assertEquals(114_400L, result.entries[1].amountPaise)

        assertEquals("Latha G", result.entries[2].title)
        assertEquals(3_500L, result.entries[2].amountPaise)

        assertFalse(result.entries[3].isSuccessfulStatus)
        assertEquals("FAILED", result.entries[3].status)
    }

    @Test
    fun parsesPhonePeCsvWithPreambleAndDisclaimerFooter() {
        val csv = """
            Transaction Statement for 9788178604
            Duration,"17 Dec, 2025 - 17 Dec, 2026"

            Date,Time,Transaction Details,Transaction ID,UPI Ref No,Transaction Type,Credit/debit instrument,Amount
            "Mar 30, 2026","05:45 pm","Mobile recharged 9788179502","NB26033017454729067384732","101051670025","DEBIT","Paid by 652919XXXXXXXX09, Gift Card","355.33"
            "Feb 07, 2026","09:46 pm","Cashback from PhonePe","T2602072146495825471013","","CREDIT","Credited to Gift Card","50"
            "Feb 07, 2026","09:45 pm","Paid to Swiggy Limited","T2602072145140325103599","133153623008","DEBIT","Paid by 652919XXXXXXXX09","352"

            This is an automatically generated statement. Customer(s) are requested to immediately notify PhonePe.
        """.trimIndent()

        val result = StatementImportParser.parseStatementText(csv, "PhonePe_Statement.csv", istZone)
        assertEquals("PhonePe", result.sourceLabel)
        assertEquals(3, result.entries.size)

        assertEquals("Mobile recharged 9788179502", result.entries[0].title)
        assertEquals(35_533L, result.entries[0].amountPaise)
        assertEquals(TxType.EXPENSE, result.entries[0].type)
        assertEquals("101051670025", result.entries[0].referenceId)
        assertEquals("NB26033017454729067384732", result.entries[0].secondaryRefId)

        assertEquals("Cashback from PhonePe", result.entries[1].title)
        assertEquals(5_000L, result.entries[1].amountPaise)
        assertEquals(TxType.INCOME, result.entries[1].type)
        assertEquals("T2602072146495825471013", result.entries[1].referenceId)

        assertEquals("Swiggy Limited", result.entries[2].title)
        assertEquals(35_200L, result.entries[2].amountPaise)
    }

    @Test
    fun parsesPhonePePdfBothTextOrderingsAndIgnoresSplitSubAmounts() {
        val pdfText = """
            Transaction Statement for 9788178604
            17 Dec, 2025 - 17 Dec, 2026
            Date Transaction Details Type Amount
            Mar 30, 2026
            05:45 pm
            DEBIT ₹355.33Mobile recharged 9788179502
            Transaction ID NB26033017454729067384732
            UTR No. 101051670025
            Airtel Prepaid Reference ID 1982200232
            Paid by
             652919XXXXXXXX09 ₹ 305.33
             Gift Card ₹ 50
            Feb 07, 2026
            09:45 pm
            Paid to Swiggy Limited DEBIT ₹352
            Transaction ID T2602072145140325103599
            UTR No. 133153623008
            Paid by 652919XXXXXXXX09
            Page 1 of 3
        """.trimIndent()

        val result = StatementImportParser.parseStatementText(pdfText, "PhonePe_Statement.pdf", istZone)
        assertEquals(2, result.entries.size)
        assertEquals(35_533L, result.entries[0].amountPaise)
        assertEquals("101051670025", result.entries[0].referenceId)
        assertEquals(TxType.EXPENSE, result.entries[0].type)

        assertEquals("Swiggy Limited", result.entries[1].title)
        assertEquals(35_200L, result.entries[1].amountPaise)
        assertEquals("133153623008", result.entries[1].referenceId)
    }

    @Test
    fun parsesCredPdfWithoutCurrencyGlyphAndUuidTransactionIds() {
        val credText = """
            transaction statement for Logesh
            01 Apr 2026 - 31 Mar 2027
            date transaction details amount
            15 nov 2026
            11:28 AM
            ICICI AMAZON PAY 7009
            transaction id : 01M7EWHR53CYFM460VKMMNPTSM-1057946
            12598.04
            26 apr 2026
            01:21 AM
            Mr N Logesh
            transaction id : 691c816e-2384-4de5-b724-382199035e66
            100.00
            17 apr 2026
            09:39 PM
            Priyadharsini Srinieraju
            transaction id : 4736fc6a-7f9f-41de-9bfc-e5079f450372
            23.00
            page 1 of 3
        """.trimIndent()

        val result = StatementImportParser.parseStatementText(credText, "CRED_Transaction_Statement.pdf", istZone)
        assertEquals("CRED", result.sourceLabel)
        assertEquals(3, result.entries.size)
        assertEquals("ICICI AMAZON PAY 7009", result.entries[0].title)
        assertEquals(1_259_804L, result.entries[0].amountPaise)
        assertEquals("01M7EWHR53CYFM460VKMMNPTSM-1057946", result.entries[0].referenceId)
        assertEquals(TxType.EXPENSE, result.entries[0].type)

        assertEquals("Mr N Logesh", result.entries[1].title)
        assertEquals(10_000L, result.entries[1].amountPaise)
        assertEquals("691c816e-2384-4de5-b724-382199035e66", result.entries[1].referenceId)

        assertEquals("Priyadharsini Srinieraju", result.entries[2].title)
        assertEquals(2_300L, result.entries[2].amountPaise)
    }

    @Test
    fun parsesGenericBankCsvWithSeparateWithdrawalAndDepositColumns() {
        val bankCsv = """
            Account Statement
            Date,Narration,Chq./Ref.No.,Withdrawal Amt.,Deposit Amt.,Closing Balance
            12/12/2026,UPI/ZOMATO ORDER,634512345678,425.50,,15000.00
            13/12/2026,NEFT SALARY CREDIT,NEFT99887766,,55000.00,70000.00
        """.trimIndent()

        val result = StatementImportParser.parseStatementText(bankCsv, "hdfc_statement.csv", istZone)
        assertEquals(2, result.entries.size)
        assertEquals(TxType.EXPENSE, result.entries[0].type)
        assertEquals(42_550L, result.entries[0].amountPaise)
        assertEquals("634512345678", result.entries[0].referenceId)

        assertEquals(TxType.INCOME, result.entries[1].type)
        assertEquals(5_500_000L, result.entries[1].amountPaise)
    }

    @Test
    fun parsesXlsxWorkbookAndHtmlStatementCleanly() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("xl/sharedStrings.xml"))
            zos.write(
                """<sst><si><t>Date</t></si><si><t>Description</t></si><si><t>Type</t></si><si><t>Amount</t></si><si><t>14/12/2026</t></si><si><t>Paid to Coffee House</t></si><si><t>DEBIT</t></si></sst>"""
                    .toByteArray(Charsets.UTF_8)
            )
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            zos.write(
                """<worksheet><sheetData><row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c><c r="C1" t="s"><v>2</v></c><c r="D1" t="s"><v>3</v></c></row><row r="2"><c r="A2" t="s"><v>4</v></c><c r="B2" t="s"><v>5</v></c><c r="C2" t="s"><v>6</v></c><c r="D2"><v>180.50</v></c></row></sheetData></worksheet>"""
                    .toByteArray(Charsets.UTF_8)
            )
            zos.closeEntry()
        }

        val csv = StatementFileExtractor.parseXlsxBytesToCsv(baos.toByteArray())
        val parsed = StatementImportParser.parseStatementText(csv, "export.xlsx", istZone)
        assertEquals(1, parsed.entries.size)
        assertEquals("Coffee House", parsed.entries[0].title)
        assertEquals(18_050L, parsed.entries[0].amountPaise)

        val html = "<html><body><table><tr><th>Date</th><th>Description</th><th>Type</th><th>Amount</th></tr><tr><td>15/12/2026</td><td>Metro Card</td><td>DEBIT</td><td>200</td></tr></table></body></html>"
        val htmlText = StatementFileExtractor.stripHtmlToTabularText(html)
        val htmlParsed = StatementImportParser.parseStatementText(htmlText, "statement.html", istZone)
        assertEquals(1, htmlParsed.entries.size)
        assertEquals(20_000L, htmlParsed.entries[0].amountPaise)
    }

    @Test
    fun reconcilerDetectsDuplicatesMatchesWalletsAndBuildsExactPaiseTransactions() {
        val wallets = listOf(
            WalletEntity(id = 1L, name = "SBI 7648"),
            WalletEntity(id = 2L, name = "ICICI RuPay Credit Card"),
            WalletEntity(id = 3L, name = "Axis Bank 0020")
        )
        val categories = listOf(
            CategoryEntity(id = 10L, name = "Food", isIncome = false),
            CategoryEntity(id = 11L, name = "Electricity", isIncome = false),
            CategoryEntity(id = 12L, name = "Cashback", isIncome = true)
        )
        val dateMillis = StatementImportParser.parseDateTimeMillis("16 Nov, 2026", "08:40 AM", istZone)
        assertNotNull(dateMillis)
        val safeDate = dateMillis ?: 0L

        val existing = listOf(
            TransactionEntity(
                id = 100L,
                walletId = 1L,
                categoryId = 10L,
                title = "Existing Ref Tx",
                amount = 100.0,
                amountPaise = 10_000L,
                type = TxType.EXPENSE,
                dateMillis = safeDate,
                sourceOrderId = "stmt:ref:632055087327"
            ),
            TransactionEntity(
                id = 101L,
                walletId = 2L,
                categoryId = 10L,
                title = "Swiggy Lunch",
                amount = 352.0,
                amountPaise = 35_200L,
                type = TxType.EXPENSE,
                dateMillis = safeDate
            )
        )

        val candidates = listOf(
            ParsedStatementEntry(
                id = "1",
                title = "Ajai",
                rawDetails = "Paid to Ajai",
                amountPaise = 10_000L,
                type = TxType.EXPENSE,
                dateMillis = safeDate,
                referenceId = "632055087327",
                accountHint = "State Bank of India 7648"
            ),
            ParsedStatementEntry(
                id = "2",
                title = "Swiggy Limited",
                rawDetails = "Paid to Swiggy Limited",
                amountPaise = 35_200L,
                type = TxType.EXPENSE,
                dateMillis = safeDate + 60_000L,
                referenceId = "999888777666",
                accountHint = "ICICI BANK RUPAY CREDIT CARD"
            ),
            ParsedStatementEntry(
                id = "3",
                title = "Tamil Nadu Power (TNPDCL)",
                rawDetails = "Paid to Tamil Nadu Power (TNPDCL)",
                amountPaise = 130_500L,
                type = TxType.EXPENSE,
                dateMillis = safeDate + 86_400_000L,
                referenceId = "632699542605",
                accountHint = "State Bank of India 7648"
            )
        )

        val reviewed = StatementImportReconciler.reconcile(
            entries = candidates,
            existingTransactions = existing,
            wallets = wallets,
            categories = categories,
            defaultWalletId = 1L,
            zoneId = istZone
        )

        assertEquals(StatementMatchStatus.DUPLICATE_REFERENCE, reviewed[0].matchStatus)
        assertFalse(reviewed[0].isSelected)

        assertEquals(StatementMatchStatus.POSSIBLE_DUPLICATE, reviewed[1].matchStatus)
        assertFalse(reviewed[1].isSelected)
        assertEquals(2L, reviewed[1].selectedWalletId)

        assertEquals(StatementMatchStatus.NEW, reviewed[2].matchStatus)
        assertTrue(reviewed[2].isSelected)
        assertEquals(1L, reviewed[2].selectedWalletId)
        assertEquals(11L, reviewed[2].selectedCategoryId)

        val built = StatementImportReconciler.buildTransactionEntity(reviewed[2])
        assertEquals(130_500L, built.amountPaise)
        assertEquals("stmt:ref:632699542605", built.sourceOrderId)
    }

    @Test
    fun reconcilerDoesNotFlagNextDayOrDistinctRefPaymentsAsPossibleDuplicate() {
        val wallets = listOf(WalletEntity(id = 1L, name = "Expense Tracker"))
        val categories = listOf(CategoryEntity(id = 10L, name = "Snacks", isIncome = false))

        val dec19Morning = StatementImportParser.parseDateTimeMillis("19 Dec, 2026", "10:37 AM", istZone)!!
        val dec19Evening = StatementImportParser.parseDateTimeMillis("19 Dec, 2026", "06:15 PM", istZone)!!
        val dec20Afternoon = StatementImportParser.parseDateTimeMillis("20 Dec, 2026", "01:02 PM", istZone)!!

        val existing = listOf(
            TransactionEntity(
                id = 200L,
                walletId = 1L,
                categoryId = 10L,
                title = "Coffee - Karur",
                note = "Ref: 16073799",
                amount = 35.0,
                amountPaise = 3_500L,
                type = TxType.EXPENSE,
                dateMillis = dec19Morning
            ),
            TransactionEntity(
                id = 201L,
                walletId = 1L,
                categoryId = 10L,
                title = "Manual Tea",
                note = "",
                amount = 35.0,
                amountPaise = 3_500L,
                type = TxType.EXPENSE,
                dateMillis = dec19Morning
            )
        )

        val candidates = listOf(
            // Next day (> 26h later) with different ref -> must be NEW, not POSSIBLE_DUPLICATE
            ParsedStatementEntry(
                id = "next-day",
                title = "KONGU",
                rawDetails = "ICICI Bank Credit Card XX0009",
                amountPaise = 3_500L,
                type = TxType.EXPENSE,
                dateMillis = dec20Afternoon,
                referenceId = "130235786587",
                accountHint = "ICICI Bank Credit Card XX0009"
            ),
            // Same day, different ref, existing only has ref-bearing tx -> must be NEW
            ParsedStatementEntry(
                id = "same-day-distinct-ref",
                title = "KONGU",
                rawDetails = "ICICI Bank Credit Card XX0009",
                amountPaise = 3_500L,
                type = TxType.EXPENSE,
                dateMillis = dec19Evening,
                referenceId = "130235786588",
                accountHint = "ICICI Bank Credit Card XX0009"
            )
        )

        val reviewedWithManual = StatementImportReconciler.reconcile(
            entries = candidates,
            existingTransactions = existing,
            wallets = wallets,
            categories = categories,
            defaultWalletId = 1L,
            zoneId = istZone
        )
        // Next day is never flagged even when a manual ₹35 tx existed yesterday
        assertEquals(StatementMatchStatus.NEW, reviewedWithManual[0].matchStatus)
        assertTrue(reviewedWithManual[0].isSelected)
        // Same day with an existing ref-less manual tx IS still flagged as POSSIBLE_DUPLICATE
        assertEquals(StatementMatchStatus.POSSIBLE_DUPLICATE, reviewedWithManual[1].matchStatus)

        // When only the ref-bearing tx exists on the same day, a distinct ref is NOT a duplicate
        val reviewedOnlyRefExisting = StatementImportReconciler.reconcile(
            entries = listOf(candidates[1]),
            existingTransactions = listOf(existing[0]),
            wallets = wallets,
            categories = categories,
            defaultWalletId = 1L,
            zoneId = istZone
        )
        assertEquals(StatementMatchStatus.NEW, reviewedOnlyRefExisting[0].matchStatus)
        assertTrue(reviewedOnlyRefExisting[0].isSelected)
    }

    @Test
    fun reconcilerMatchesSameDayWithinTenRupeesAndMergesIntoExistingTransaction() {
        val wallets = listOf(WalletEntity(id = 1L, name = "Expense Tracker"))
        val categories = listOf(CategoryEntity(id = 10L, name = "Snacks", isIncome = false))

        val dec20Morning = StatementImportParser.parseDateTimeMillis("20 Dec, 2026", "10:00 AM", istZone)!!
        val dec20Noon = StatementImportParser.parseDateTimeMillis("20 Dec, 2026", "01:02 PM", istZone)!!

        val existing = listOf(
            TransactionEntity(
                id = 300L,
                walletId = 1L,
                categoryId = 10L,
                title = "Kongu Tea",
                note = "Manual entry",
                amount = 40.0,
                amountPaise = 4_000L,
                type = TxType.EXPENSE,
                dateMillis = dec20Morning
            )
        )

        val candidates = listOf(
            // Same day, ₹35 vs ₹40 (diff = -₹5, within ±₹10) -> POSSIBLE_DUPLICATE with matchedExistingTransaction
            ParsedStatementEntry(
                id = "near-minus-5",
                title = "KONGU",
                rawDetails = "ICICI Bank Credit Card XX0009",
                amountPaise = 3_500L,
                type = TxType.EXPENSE,
                dateMillis = dec20Noon,
                referenceId = "130235786587",
                accountHint = "ICICI Bank Credit Card XX0009"
            ),
            // Same day, ₹55 vs ₹40 (diff = +₹15, outside ±₹10) -> NEW
            ParsedStatementEntry(
                id = "outside-10",
                title = "KONGU",
                rawDetails = "ICICI Bank Credit Card XX0009",
                amountPaise = 5_500L,
                type = TxType.EXPENSE,
                dateMillis = dec20Noon,
                referenceId = "130235786599",
                accountHint = "ICICI Bank Credit Card XX0009"
            )
        )

        val reviewed = StatementImportReconciler.reconcile(
            entries = candidates,
            existingTransactions = existing,
            wallets = wallets,
            categories = categories,
            defaultWalletId = 1L,
            zoneId = istZone
        )

        assertEquals(StatementMatchStatus.POSSIBLE_DUPLICATE, reviewed[0].matchStatus)
        assertEquals(300L, reviewed[0].matchedExistingTransaction?.id)
        assertTrue(reviewed[0].matchReason.orEmpty().contains("Kongu Tea"))

        assertEquals(StatementMatchStatus.NEW, reviewed[1].matchStatus)
        assertEquals(null, reviewed[1].matchedExistingTransaction)

        val mergedKeepAmount = StatementImportReconciler.buildMergedTransaction(
            existing = existing[0],
            incoming = reviewed[0],
            useIncomingAmount = false
        )
        assertEquals(4_000L, mergedKeepAmount.amountPaise)
        assertEquals("stmt:ref:130235786587", mergedKeepAmount.sourceOrderId)
        assertTrue(mergedKeepAmount.note.contains("Manual entry"))
        assertTrue(mergedKeepAmount.note.contains("130235786587"))

        val mergedUpdateAmount = StatementImportReconciler.buildMergedTransaction(
            existing = existing[0],
            incoming = reviewed[0],
            useIncomingAmount = true
        )
        assertEquals(3_500L, mergedUpdateAmount.amountPaise)
    }

    @Test
    fun extractsUpiIdAndIgnoresEmailAddresses() {
        assertEquals(
            "paytm.xx11lve@pty",
            StatementImportReconciler.extractUpiId("paytm.xx11lve@pty")
        )
        assertEquals(
            "mab.xxxxxxxxxx30059@axisbank",
            StatementImportReconciler.extractUpiId("UPI/DR/12345/MAB.xxxxxxxxxx30059@AXISBANK/Note")
        )
        assertEquals(
            null,
            StatementImportReconciler.extractUpiId("logeshkarur666@gmail.com", "user@gmail")
        )
    }

    @Test
    fun applyCategoryEditDynamicallyUpdatesSameUpiIdAndAllowsIndividualOverride() {
        val wallets = listOf(WalletEntity(id = 1L, name = "SBI 7648"))
        val categories = listOf(
            CategoryEntity(id = 10L, name = "Food", isIncome = false),
            CategoryEntity(id = 11L, name = "Dining", parentCategoryId = 10L, isIncome = false),
            CategoryEntity(id = 12L, name = "Shopping", isIncome = false),
            CategoryEntity(id = 13L, name = "Cashback", isIncome = true)
        )
        val safeDate = StatementImportParser.parseDateTimeMillis("16 Nov, 2026", "08:40 AM", istZone) ?: 0L

        val entries = listOf(
            ParsedStatementEntry("e1", "Tea Shop", "paytm.xx11lve@pty", 6_000L, TxType.EXPENSE, safeDate, referenceId = "100000000001"),
            ParsedStatementEntry("e2", "Tea Shop", "paytm.xx11lve@pty", 12_000L, TxType.EXPENSE, safeDate + 3_600_000L, referenceId = "100000000002"),
            ParsedStatementEntry("e3", "Tea Refund", "paytm.xx11lve@pty", 6_000L, TxType.INCOME, safeDate + 7_200_000L, referenceId = "100000000003"),
            ParsedStatementEntry("e4", "Other Shop", "other@okaxis", 25_000L, TxType.EXPENSE, safeDate + 10_800_000L, referenceId = "100000000004")
        )

        val reviewed = StatementImportReconciler.reconcile(
            entries = entries,
            existingTransactions = emptyList(),
            wallets = wallets,
            categories = categories,
            defaultWalletId = 1L,
            zoneId = istZone
        )
        assertEquals("paytm.xx11lve@pty", reviewed[0].upiId)

        // Tag first item with Food > Dining (id=11) -> dynamically updates e2 (same UPI, expense) but NOT e3 (income) or e4 (different UPI)
        val (propagated, peerCount) = StatementImportReconciler.applyCategoryEdit(
            items = reviewed,
            updatedItem = reviewed[0].copy(selectedCategoryId = 11L),
            applyToSameUpiId = true
        )
        assertEquals(1, peerCount)
        assertEquals(11L, propagated[0].selectedCategoryId)
        assertEquals(11L, propagated[1].selectedCategoryId)
        assertEquals(13L, propagated[2].selectedCategoryId)
        assertTrue(propagated[3].selectedCategoryId != 11L)

        // Now edit e2 individually with applyToSameUpiId = false -> only e2 changes, e1 stays 11L
        val (overridden, overridePeers) = StatementImportReconciler.applyCategoryEdit(
            items = propagated,
            updatedItem = propagated[1].copy(selectedCategoryId = 12L),
            applyToSameUpiId = false
        )
        assertEquals(0, overridePeers)
        assertEquals(11L, overridden[0].selectedCategoryId)
        assertEquals(12L, overridden[1].selectedCategoryId)

        // Subcategory display formatting
        val catMap = categories.associateBy { it.id }
        assertTrue(StatementImportReconciler.formatCategoryDisplayName(11L, catMap).contains("Food › Dining"))
    }

    @Test
    fun reconcilerAutoAppliesSavedUpiCategoryRuleOnFutureStatements() {
        val wallets = listOf(WalletEntity(id = 1L, name = "SBI 7648"))
        val categories = listOf(
            CategoryEntity(id = 10L, name = "Food", isIncome = false),
            CategoryEntity(id = 11L, name = "Snacks", parentCategoryId = 10L, isIncome = false),
            CategoryEntity(id = 12L, name = "Other", isIncome = false)
        )
        val safeDate = StatementImportParser.parseDateTimeMillis("17 Nov, 2026", "09:00 AM", istZone) ?: 0L
        val entry = ParsedStatementEntry(
            id = "u1",
            title = "AN C (pty)",
            rawDetails = "paytm.xx11lve@pty",
            amountPaise = 6_000L,
            type = TxType.EXPENSE,
            dateMillis = safeDate,
            referenceId = "200000000001"
        )
        val savedRules = listOf(
            AssociatedTitleEntity(id = 1L, title = "paytm.xx11lve@pty", categoryId = 11L, isExactMatch = false)
        )

        val reviewed = StatementImportReconciler.reconcile(
            entries = listOf(entry),
            existingTransactions = emptyList(),
            wallets = wallets,
            categories = categories,
            associatedTitles = savedRules,
            defaultWalletId = 1L,
            zoneId = istZone
        )
        assertEquals(11L, reviewed[0].selectedCategoryId)
        val tx = StatementImportReconciler.buildTransactionEntity(reviewed[0])
        assertTrue(tx.note.contains("UPI: paytm.xx11lve@pty"))
    }

    @Test
    fun suggestCategoryIdForTitleLoadsMatchingCategoryAndSubcategory() {
        val categories = listOf(
            CategoryEntity(id = 10L, name = "Food", isIncome = false),
            CategoryEntity(id = 11L, name = "Coffee & Tea", parentCategoryId = 10L, isIncome = false),
            CategoryEntity(id = 12L, name = "Dining", parentCategoryId = 10L, isIncome = false),
            CategoryEntity(id = 20L, name = "Transport", isIncome = false),
            CategoryEntity(id = 21L, name = "Fuel", parentCategoryId = 20L, isIncome = false)
        )
        val associatedTitles = listOf(
            AssociatedTitleEntity(id = 1L, title = "A2B", categoryId = 12L, isExactMatch = false)
        )
        val history = listOf(
            TransactionEntity(
                id = 50L,
                walletId = 1L,
                categoryId = 11L,
                title = "Chai Kings",
                amount = 60.0,
                amountPaise = 6_000L,
                type = TxType.EXPENSE,
                dateMillis = 1_760_000_000_000L
            )
        )

        // 1. From AssociatedTitle -> subcategory Dining (12L)
        assertEquals(
            12L,
            StatementImportReconciler.suggestCategoryIdForTitle("A2B", false, categories, associatedTitles, history)
        )
        // 2. From existing transaction history -> subcategory Coffee & Tea (11L)
        assertEquals(
            11L,
            StatementImportReconciler.suggestCategoryIdForTitle("Chai Kings", false, categories, associatedTitles, history)
        )
        // 3. Direct subcategory name -> Fuel (21L)
        assertEquals(
            21L,
            StatementImportReconciler.suggestCategoryIdForTitle("Fuel", false, categories, associatedTitles, history)
        )
        // 4. Title suggestions include both associated titles and history
        val suggestions = StatementImportReconciler.buildTitleSuggestions(false, categories, associatedTitles, history)
        assertTrue(suggestions.any { it.title == "A2B" && it.categoryId == 12L })
        assertTrue(suggestions.any { it.title == "Chai Kings" && it.categoryId == 11L })
    }

    @Test
    fun transactionSubcategoryBeatsStaleParentOnlyAssociatedTitle() {
        val categories = listOf(
            CategoryEntity(id = 1L, name = "Bike", isIncome = false),
            CategoryEntity(id = 2L, name = "Accessories", isIncome = false),
            CategoryEntity(id = 3L, name = "Vehicle & Fuel", isIncome = false),
            CategoryEntity(id = 4L, name = "Bike Service", parentCategoryId = 3L, isIncome = false),
            CategoryEntity(id = 5L, name = "Bike Accessories", parentCategoryId = 3L, isIncome = false)
        )
        val staleAssoc = listOf(
            AssociatedTitleEntity(id = 1L, title = "Bike Service", categoryId = 1L, isExactMatch = false),
            AssociatedTitleEntity(id = 2L, title = "Bike Spares", categoryId = 2L, isExactMatch = false)
        )
        val history = listOf(
            TransactionEntity(
                id = 10L,
                walletId = 1L,
                categoryId = 4L,
                title = "Bike Service",
                amount = 2265.0,
                amountPaise = 226_500L,
                type = TxType.EXPENSE,
                dateMillis = 1_760_000_000_000L
            ),
            TransactionEntity(
                id = 11L,
                walletId = 1L,
                categoryId = 5L,
                title = "Bike Spares",
                amount = 55.0,
                amountPaise = 5_500L,
                type = TxType.EXPENSE,
                dateMillis = 1_760_000_100_000L
            )
        )

        assertEquals(
            4L,
            StatementImportReconciler.suggestCategoryIdForTitle("Bike Service", false, categories, staleAssoc, history)
        )
        assertEquals(
            5L,
            StatementImportReconciler.suggestCategoryIdForTitle("Bike Spares", false, categories, staleAssoc, history)
        )

        val suggestions = StatementImportReconciler.buildTitleSuggestions(false, categories, staleAssoc, history)
        assertEquals(4L, suggestions.first { it.title == "Bike Service" }.categoryId)
        assertEquals(5L, suggestions.first { it.title == "Bike Spares" }.categoryId)
    }

    @Test
    fun cashewEmojiIconAndTagHelpersRoundTripCleanly() {
        val emojiKey = CashewSqlImporter.resolveImportedCategoryIconKey("💉", null)
        assertTrue(emojiKey.startsWith(CategoryEmojiHelper.CUSTOM_EMOJI_PREFIX))
        val (iconOut1, emojiOut1) = CashewSqlExporter.splitCategoryIconForCashew(emojiKey)
        assertEquals(null, iconOut1)
        assertEquals("💉", emojiOut1)

        val pngKey = CashewSqlImporter.resolveImportedCategoryIconKey(null, "motor-bike(2).png")
        assertEquals("motor-bike(2).png", pngKey)
        val (iconOut2, emojiOut2) = CashewSqlExporter.splitCategoryIconForCashew(pngKey)
        assertEquals("motor-bike(2).png", iconOut2)
        assertEquals(null, emojiOut2)

        val portableTag = CashewSqlImporter.cashewTagToPortableTag("Karur Online Order")
        assertEquals("karur_online_order", portableTag)
        assertEquals("Karur Online Order", CashewSqlExporter.portableTagToDisplayName(portableTag))
    }

    @Test
    fun `parses ICICI CC PDF skipping summary headers and cleaning RuPay UPI narrations`() {
        val sample = """
            VIEW LAST STATEMENT
            Card Holder Name Logesh N Card Type primary
            Previous Balance INR 12146.59 Statement Date 13-12-2026
            Purchases and Other Charges INR 10566.27 Payment Due Date 30-12-2026
            Payments and Other Credits INR 12155.59 Total Credit Limit INR 480000
            Total Amount Due INR 10557.27 Available Credit Limit INR 464631.83
            Minimum Amount Due INR 530 Total Cash Limit INR 10
            Cash Advances INR 0 Statement Period 14-11-2026 TO 13-12-2026
            Transaction Details
            Transaction Date Details Amount (INR) Reward Points Reference Number
            12-12-2026 UPI-133827976607-
            UPIf86ae04bd9ed5b679fb5
            19a9686fabac_UPI-133827
            976607-SHRI SEL
            500 Dr. 0 14745015805
            10-12-2026 UPI-214842391268-
            UPI3e139d158df150c4acf3
            eedcd3b4e075_UPI-214842
            80 Dr. 1 14736698995
            391268-KONGU ME
            15-11-2026 BBPS Payment received 12146.59 Cr.
            0 14573069300
        """.trimIndent()

        val result = StatementImportParser.parseStatementText(sample, fileName = "CCLastStatement13-12-2026.pdf")
        assertEquals(3, result.entries.size)
        assertEquals("SHRI SEL", result.entries[0].title)
        assertEquals(50_000L, result.entries[0].amountPaise)
        assertEquals(TxType.EXPENSE, result.entries[0].type)
        assertEquals("133827976607", result.entries[0].referenceId)

        assertEquals("KONGU ME", result.entries[1].title)
        assertEquals(8_000L, result.entries[1].amountPaise)

        assertEquals("BBPS Payment received", result.entries[2].title)
        assertEquals(1_214_659L, result.entries[2].amountPaise)
        assertEquals(TxType.INCOME, result.entries[2].type)
    }

    @Test
    fun `parses ICICI CC CSV with decimal Dr Cr and skips summary headers`() {
        val csv = """
            Previous Balance,INR 12598.04,Statement Date,13-12-2026
            Total Amount Due,INR 16351.11,Available Credit Limit,INR 463232.59
            Transaction Date,Details,Amount (INR),Reward Points,Reference Number
            07-12-2026,PAZHAMUDIR               -KARUR        ,553 Dr.,5,14725567402
            27-11-2026,Principal Amount Amortization - <5/6>Flipkart Internet Priv,3970.73 Dr.,0,14654417557
            15-11-2026,BBPS Payment received,12598.04 Cr.,0,14573063302
        """.trimIndent()

        val result = StatementImportParser.parseStatementText(csv, fileName = "CCStatement_Past13-12-2026.xls")
        assertEquals(3, result.entries.size)
        assertEquals("PAZHAMUDIR - KARUR", result.entries[0].title)
        assertEquals(55_300L, result.entries[0].amountPaise)
        assertEquals(397_073L, result.entries[1].amountPaise)
        assertEquals(TxType.EXPENSE, result.entries[1].type)
        assertEquals(1_259_804L, result.entries[2].amountPaise)
        assertEquals(TxType.INCOME, result.entries[2].type)
    }
}
