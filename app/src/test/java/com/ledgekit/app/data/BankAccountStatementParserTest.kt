package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class BankAccountStatementParserTest {

    private val zone = ZoneId.of("Asia/Kolkata")

    @Test
    fun parsesSbiLayoutEmailStatementWithCreditsDebitsAndAtm() {
        val statement = """
            Account Summary
            STATEMENT OF ACCOUNT
            State Bank of India
            Account Number      : 20520417648
            IFSC Code           : SBIN0018111
            Statement From       : 01-12-2026 to 19-12-2026

                                                                      Balance
                                 DEP TFR
            04/12/2026      04/12/2026   UPI/CR/633813209105/JEEVITHA/I          -             -            5,000.00         5,04,652.17
                                 OBA/priyajeevi/UPI
                                 0097736162097 AT 18111 ACB
                                 GANDHI GRAMAM - KARUR
                                 WDL TFR
            04/12/2026      04/12/2026   UPI/DR/221538640142/LAKSHMA             -           400.00            -             5,04,252.17
                                 N/UTIB/pinelabs.1/NO R
                                 0097694162092 AT 18111 ACB
                                 GANDHI GRAMAM - KARUR
                                 ATM WDL ATM CASH
            06/12/2026      06/12/2026   1691614238                            -      11,000.00       -       4,93,102.17
                                 RAMAGOUNDANOOR         KARUR
                                 DEP TFR
            07/12/2026      07/12/2026   UPI/CR/140490966176/Mr                -          -       60,000.00   4,92,562.17
                                 Raghu/MAHB/XX1112@axl/Paym
                                 0097732162091 AT 18111 ACB
                                 GANDHI GRAMAM - KARUR
            Page no. 1
            Statement Summary : 01-12-2026 To 19-12-2026
            Brought Forward Dr Count Cr Count Total Debits Total Credits Closing Balance
            4,99,652.17CR 2 2 11,400.00 65,000.00 5,53,252.17CR
        """.trimIndent()

        val result = StatementImportParser.parseStatementText(
            rawText = statement,
            fileName = "unlocked_Email_Statement.pdf",
            zoneId = zone
        )

        assertEquals(4, result.entries.size)

        val first = result.entries[0]
        assertEquals(TxType.INCOME, first.type)
        assertEquals(500_000L, first.amountPaise)
        assertEquals("Jeevitha", first.title)
        assertEquals("633813209105", first.referenceId)
        assertEquals("State Bank of India XXXXXX7648", first.accountHint)
        assertTrue(first.rawDetails.contains("priyajeevi@ioba"))

        val second = result.entries[1]
        assertEquals(TxType.EXPENSE, second.type)
        assertEquals(40_000L, second.amountPaise)
        assertEquals("Lakshman", second.title)
        assertEquals("221538640142", second.referenceId)
        assertTrue(second.rawDetails.contains("pinelabs.1@utib"))

        val third = result.entries[2]
        assertEquals(TxType.EXPENSE, third.type)
        assertEquals(1_100_000L, third.amountPaise)
        assertEquals("1691614238", third.referenceId)
        assertTrue(third.title.startsWith("ATM Cash"))

        val fourth = result.entries[3]
        assertEquals(TxType.INCOME, fourth.type)
        assertEquals(6_000_000L, fourth.amountPaise)
        assertEquals("Mr Raghu", fourth.title)
        assertEquals("140490966176", fourth.referenceId)
        assertTrue(fourth.rawDetails.contains("XX1112@axl"))
    }

    @Test
    fun parsesSbiStackedTextStatementAndStopsBeforeSummary() {
        val statement = """
            Account Summary
            :CIF Number
            :Account Number
            :IFSC Code
            91394875501
            20520417648
            SBIN0018111
            State Bank of India
            Balance
            05/12/2026 05/12/2026
            WDL TFR
            UPI/DR/191407303770/MANONMA
            N/CNRB/ksivaksiva/NO R
            0097695162091 AT 18111 ACB
            GANDHI GRAMAM - KARUR
            - 150.00 - 5,04,102.17
            1Page no.
            Balance
            11/12/2026 11/12/2026
            DEP TFR
            UPI/CR/104686349854/NPCI
            BHIM/HDFC/bhimcashba/BHI
            0097736162097 AT 18111 ACB
            GANDHI GRAMAM - KARUR
            - - 19.43 5,52,336.60
            Statement Summary : 01-12-2026 To 19-12-2026
            4,99,652.17CR 150.00 19.43 5,52,336.60CR
        """.trimIndent()

        val result = StatementImportParser.parseStatementText(
            rawText = statement,
            fileName = "sbi_email.pdf",
            zoneId = zone
        )

        assertEquals(2, result.entries.size)
        assertEquals(TxType.EXPENSE, result.entries[0].type)
        assertEquals(15_000L, result.entries[0].amountPaise)
        assertEquals("Manonman", result.entries[0].title)
        assertEquals("191407303770", result.entries[0].referenceId)
        assertEquals("State Bank of India XXXXXX7648", result.entries[0].accountHint)

        assertEquals(TxType.INCOME, result.entries[1].type)
        assertEquals(1_943L, result.entries[1].amountPaise)
        assertEquals("104686349854", result.entries[1].referenceId)
    }
}
