package com.ledgekit.app.data

import com.ledgekit.app.ui.screens.isTrustedVaultOrigin
import com.ledgekit.app.ui.screens.platformDomains
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class PluxeeIntegrationTest {

    @Test
    fun pluxeeVaultPlatform_hasTrustedDomainsAndParsesJsonTransactions() {
        assertTrue(isTrustedVaultOrigin("https://www.pluxee.in/login/"))
        assertTrue(isTrustedVaultOrigin("https://consumer.pluxee.in/transactions"))
        assertTrue(isTrustedVaultOrigin("https://portal.zeta.in/transactions"))
        assertTrue(platformDomains(VaultPlatform.PLUXEE).contains("pluxee.in"))

        val payload = """
            {
              "transactions": [
                {
                  "transactionId": "PLX-2026-001",
                  "merchantName": "Zomato",
                  "amount": 485.0,
                  "transactionType": "DEBIT",
                  "benefitName": "Meal Card",
                  "status": "SUCCESS",
                  "transactionDate": "2026-12-19T14:30:00Z"
                },
                {
                  "transactionId": "PLX-2026-002",
                  "merchantName": "Employer Meal Reload",
                  "amount": 2200.0,
                  "transactionType": "CREDIT",
                  "benefitName": "Meal Card",
                  "status": "SUCCESS",
                  "transactionDate": "2026-12-01T09:00:00Z"
                }
              ]
            }
        """.trimIndent()

        val orders = OrderVaultJsonParser.extractOrdersFromJson(
            platform = VaultPlatform.PLUXEE,
            rawJson = payload,
            sourceUrl = "https://consumer.pluxee.in/api/transactions"
        )
        assertEquals(1, orders.size)
        assertEquals("Pluxee", orders[0].platform)
        assertEquals("Zomato", orders[0].restaurant)
        assertEquals(485.0, orders[0].amount, 0.01)
    }

    @Test
    fun pluxeeStatementParser_parsesCsvAndSkipsDeclinedRows() {
        val csv = """
            Pluxee India Consumer Transaction Statement
            Date,Merchant Name,Benefit,Type,Amount,Status,Transaction ID
            19-Dec-2026,Zomato Online,Meal Card,Debit,485.00,Success,PLX99881
            18-Dec-2026,Swiggy Instamart,Meal Card,Debit,640.50,Success,PLX99882
            17-Dec-2026,A2B Adyar,Meal Card,Debit,310.00,Declined,PLX99883
            01-Dec-2026,Monthly Meal Credit,Meal Card,Credit,2200.00,Success,PLX99884
        """.trimIndent()

        val entries = PluxeeStatementParser.parse(csv, "Pluxee_Statement_Dec2026.csv", ZoneId.of("Asia/Kolkata"))
        assertEquals(3, entries.size)
        assertEquals("Zomato Online", entries[0].title)
        assertEquals(48500L, entries[0].amountPaise)
        assertEquals(TxType.EXPENSE, entries[0].type)
        assertEquals("Pluxee • Meal Card", entries[0].accountHint)
        assertEquals(TxType.INCOME, entries[2].type)
        assertEquals(220000L, entries[2].amountPaise)
    }

    @Test
    fun pluxeeLiveNotification_capturesAppPushAndSmsAlerts() {
        assertTrue(UpiNotificationCaptureStore.SUPPORTED_PACKAGES.containsKey("in.zeta.android"))

        val appNotif = UpiNotificationCaptureStore.parseNotificationPayload(
            packageName = "in.zeta.android",
            title = "Pluxee Meal Card",
            body = "Rs. 485.00 spent from Pluxee Meal Card wallet at Zomato. Avl Bal Rs. 1,715.00",
            timestampMillis = 1_766_140_000_000L
        )
        assertNotNull(appNotif)
        assertEquals("Pluxee", appNotif?.appLabel)
        assertEquals(48500L, appNotif?.amountPaise)
        assertEquals("EXPENSE", appNotif?.txType)
        assertTrue(appNotif?.merchant?.contains("Zomato", ignoreCase = true) == true)

        val query = GmailTransactionReader.buildSearchQuery(30)
        assertTrue(query.contains("Pluxee"))
        assertFalse(query.isBlank())
    }
}
