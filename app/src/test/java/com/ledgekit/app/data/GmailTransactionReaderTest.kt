package com.ledgekit.app.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.Base64

class GmailTransactionReaderTest {

    @Test
    fun `parses ICICI credit card UPI debit email with boilerplate and website URL`() {
        val entry = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_icici_1",
            fromHeader = "ICICI Bank <credit_cards@icicibank.com>",
            subject = "Transaction alert for your ICICI Bank Credit Card",
            body = "Dear Customer, Your ICICI Bank Credit Card XX0009 has been debited for INR 30.00 on 19-Dec-26 for UPI-124726571249-SUMATHY. To dispute call 18001080 or visit https://www.icicibank.com. Warm Regards, ICICI Bank.",
            dateMillis = 1_797_664_620_000L
        )
        assertNotNull(entry)
        assertEquals("gmail_msg_icici_1", entry?.id)
        assertEquals("SUMATHY", entry?.title)
        assertEquals(3000L, entry?.amountPaise)
        assertEquals(TxType.EXPENSE, entry?.type)
        assertEquals("124726571249", entry?.referenceId)
        assertTrue(entry?.accountHint?.contains("0009") == true)
        assertEquals("Gmail • ICICI Bank", entry?.sourceApp)
    }

    @Test
    fun `parses ICICI credit card alert containing never share OTP disclaimer`() {
        val entry = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_icici_otp_footer",
            fromHeader = "credit_cards@icici.bank.in",
            subject = "Transaction alert for your ICICI Bank Credit Card",
            body = "Dear Customer, Your ICICI Bank Credit Card XX1234 has been used for a transaction of INR 35.00 on Dec 30, 2026 at 04:15:09. Info: UPI-673080640226-SAMPLE SHOP. The Available Credit Limit on your card is INR 4,50,000.00. Never share your OTP, URN, CVV or passwords with anyone. Sincerely, Team ICICI Bank",
            dateMillis = 1_798_627_521_000L
        )
        assertNotNull(entry)
        assertEquals("SAMPLE SHOP", entry?.title)
        assertEquals(3500L, entry?.amountPaise)
        assertEquals(TxType.EXPENSE, entry?.type)
        assertEquals("673080640226", entry?.referenceId)
        assertEquals("Gmail • ICICI Bank", entry?.sourceApp)
    }

    @Test
    fun `parses ICICI credit card reversal as INCOME`() {
        val entry = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_icici_rev",
            fromHeader = "credit_cards@icici.bank.in",
            subject = "Reversal processed on your ICICI Bank Credit Card XX1234",
            body = "Greetings from ICICI Bank. We wish to inform you that the reversal of INR 15 has been done on your ICICI Bank Credit Card XX1234 on December 13, 2026. Never share your Card Number, CVV, PIN, OTP with anyone.",
            dateMillis = 1_797_156_385_000L
        )
        assertNotNull(entry)
        assertEquals(TxType.INCOME, entry?.type)
        assertEquals(1500L, entry?.amountPaise)
        assertEquals("ICICI Bank Reversal", entry?.title)
    }

    @Test
    fun `rejects ICICI declined alert lacking declined in subject`() {
        val entry = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_icici_declined",
            fromHeader = "credit_cards@icici.bank.in",
            subject = "Transaction alert for your ICICI Bank Credit Card",
            body = "Dear Customer, Transaction of Rs 7,630.00 using your ICICI Bank Credit Card XX1234 at SAMPLE RESTAURANT on Dec 23, 2026 could not be completed due Incorrect ATM-PIN entered.",
            dateMillis = 1_798_017_972_000L
        )
        assertNull(entry)
    }

    @Test
    fun `parses Axis Bank Debit INR email alert`() {
        val entry = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_axis_1",
            fromHeader = "alerts@axis.bank.in",
            subject = "INR 3900.00 was debited from your A/c no. XX4321.",
            body = "Dear Customer, Amount Debited: INR 3900.00 Account Number: XX4321 Date & Time: 11-12-26, 13:26:49 IST Transaction Info: UPI/P2A/987654321012/SAMPLE PAYEE If this transaction was not initiated by you: Please do not share OTP.",
            dateMillis = 1_796_975_811_000L
        )
        assertNotNull(entry)
        assertEquals("SAMPLE PAYEE", entry?.title)
        assertEquals(390_000L, entry?.amountPaise)
        assertEquals(TxType.EXPENSE, entry?.type)
        assertEquals("987654321012", entry?.referenceId)
        assertEquals("Gmail • Axis Bank", entry?.sourceApp)
    }

    @Test
    fun `parses SBI ATM debit card table email`() {
        val entry = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_sbi_atm",
            fromHeader = "donotreply.sbiatm@alerts.sbi.co.in",
            subject = "Transaction alert for your State Bank of India Debit Card",
            body = "The below transaction has been done using your SBI debit card. | Description | Value | | Transaction Number | 123456789012 | | Amount (INR) | 2000.00 | | Last 4 Digit of Account | X1234 | | Transaction Type | CASH WITHDRAWAL | | Channel | ATM |",
            dateMillis = 1_798_507_977_000L
        )
        assertNotNull(entry)
        assertEquals("ATM Cash Withdrawal", entry?.title)
        assertEquals(200_000L, entry?.amountPaise)
        assertEquals(TxType.EXPENSE, entry?.type)
        assertEquals("123456789012", entry?.referenceId)
        assertTrue(entry?.accountHint?.contains("1234") == true)
    }

    @Test
    fun `parses SBI CBS credit email as INCOME`() {
        val entry = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_sbi_cbs",
            fromHeader = "cbsalerts.sbi@alerts.sbi.bank.in",
            subject = "CBSSBI ALERT",
            body = "Greetings from SBI ! Your A/C XXXXX123456 has credit for BY SAMPLE REF of Rs 21,525.00 on 28/12/26. Avl Bal Rs 23,458.43.-SBI",
            dateMillis = 1_798_421_035_000L
        )
        assertNotNull(entry)
        assertEquals(TxType.INCOME, entry?.type)
        assertEquals(2_152_500L, entry?.amountPaise)
        assertEquals("BY SAMPLE REF", entry?.title)
    }

    @Test
    fun `parses Swiggy email picking Paid Via amount instead of coupon savings`() {
        val entry = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_swiggy_savings",
            fromHeader = "Swiggy <noreply@swiggy.in>",
            subject = "Your Swiggy order was delivered on time",
            body = "Delivery in 26 mins! ₹148 saved on this order. Order ID: 998877665544. Paid Via Credit/Debit card | | ₹234. Disclaimer: Attached is the invoice.",
            dateMillis = 1_797_602_062_000L
        )
        assertNotNull(entry)
        assertEquals("Swiggy", entry?.title)
        assertEquals(23_400L, entry?.amountPaise)
        assertEquals(TxType.EXPENSE, entry?.type)
        assertEquals("998877665544", entry?.referenceId)
    }

    @Test
    fun `parses Zomato delivery email with OTP warning footer`() {
        val entry = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_zomato_1",
            fromHeader = "Zomato Order <noreply@zomato.com>",
            subject = "Your Zomato order from Sample Kitchen",
            body = "Your order from Sample Kitchen was delivered in just 20 minutes. ORDER ID: 9001122334. Total paid - ₹307.69. Eternal employees or representatives will NEVER ask you for your OTP etc.",
            dateMillis = 1_798_293_972_000L
        )
        assertNotNull(entry)
        assertEquals("Zomato - Sample Kitchen", entry?.title)
        assertEquals(30_769L, entry?.amountPaise)
        assertEquals(TxType.EXPENSE, entry?.type)
        assertEquals("9001122334", entry?.referenceId)
    }

    @Test
    fun `parses HDFC Bank credit email as INCOME`() {
        val entry = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_hdfc_credit",
            fromHeader = "HDFC Bank InstaAlerts <alerts@hdfcbank.net>",
            subject = "Rs. 25,000.00 credited to your HDFC Bank Account",
            body = "Dear Customer, INR 25,000.00 has been credited to your HDFC Bank A/c XX8899 on 19-Dec-26. Ref No: NEFT99887766.",
            dateMillis = 1_797_664_620_000L
        )
        assertNotNull(entry)
        assertEquals(2_500_000L, entry?.amountPaise)
        assertEquals(TxType.INCOME, entry?.type)
        assertEquals("NEFT99887766", entry?.referenceId)
    }

    @Test
    fun `parses credit card bill payment confirmation as TRANSFER`() {
        val entry = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_cc_bill",
            fromHeader = "ICICI Bank <cards@icicibank.com>",
            subject = "Payment received for your ICICI Bank Credit Card",
            body = "Dear Customer, payment of INR 12,450.00 towards your ICICI Bank Credit Card XX0009 has been received on 19-Dec-26. Ref: BILL20261219.",
            dateMillis = 1_797_664_620_000L
        )
        assertNotNull(entry)
        assertEquals(1_245_000L, entry?.amountPaise)
        assertEquals(TxType.TRANSFER, entry?.type)
    }

    @Test
    fun `decodes Base64URL HTML-only Swiggy receipt email`() {
        val html = """
            <html><head><style>body{color:#222;}</style></head>
            <body>
              <div>Order confirmed! Thank you for ordering from <b>Swiggy</b>.</div>
              <p>Payment of &#8377;289.00 was successful for Order ID: SWG88991122.</p>
            </body></html>
        """.trimIndent()
        val encoded = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(html.toByteArray(StandardCharsets.UTF_8))

        val msgJson = JSONObject().apply {
            put("id", "html_swiggy_1")
            put("internalDate", "1797664620000")
            put(
                "payload",
                JSONObject().apply {
                    put("mimeType", "multipart/alternative")
                    put(
                        "headers",
                        JSONArray().apply {
                            put(JSONObject().put("name", "From").put("value", "Swiggy <noreply@swiggy.in>"))
                            put(JSONObject().put("name", "Subject").put("value", "Your Swiggy order is confirmed"))
                        }
                    )
                    put(
                        "parts",
                        JSONArray().apply {
                            put(
                                JSONObject().apply {
                                    put("mimeType", "text/html")
                                    put("body", JSONObject().put("data", encoded))
                                }
                            )
                        }
                    )
                }
            )
        }

        val entry = GmailTransactionReader.parseGmailMessageJson(msgJson)
        assertNotNull(entry)
        assertEquals("Swiggy", entry?.title)
        assertEquals(28_900L, entry?.amountPaise)
        assertEquals(TxType.EXPENSE, entry?.type)
        assertEquals("SWG88991122", entry?.referenceId)
    }

    @Test
    fun `rejects OTP, promo cashback, payment reminders, and statement due emails`() {
        assertNull(
            GmailTransactionReader.parseEmailTransaction(
                messageId = "otp_1",
                fromHeader = "ICICI Bank <alerts@icicibank.com>",
                subject = "OTP for your transaction",
                body = "Your OTP is 482910 for a transaction of INR 500.00 on your ICICI Bank Card.",
                dateMillis = 1_797_664_620_000L
            )
        )
        assertNull(
            GmailTransactionReader.parseEmailTransaction(
                messageId = "promo_1",
                fromHeader = "Paytm <offers@paytm.com>",
                subject = "Unlock ₹250 Cashback Today!",
                body = "Pay above ₹750 and get up to ₹250 cashback on your next order. Use code SAVE250.",
                dateMillis = 1_797_664_620_000L
            )
        )
        assertNull(
            GmailTransactionReader.parseEmailTransaction(
                messageId = "stmt_1",
                fromHeader = "HDFC Bank <statements@hdfcbank.net>",
                subject = "Your HDFC Bank Credit Card Monthly Statement is ready",
                body = "Total Due: INR 18,200.00. Minimum Due: INR 910.00. Payment due on 05-Jan-27.",
                dateMillis = 1_797_664_620_000L
            )
        )
        assertNull(
            GmailTransactionReader.parseEmailTransaction(
                messageId = "rem_1",
                fromHeader = "Amazon Pay India <no-reply@amazonpay.in>",
                subject = "Payment Reminder",
                body = "Your Amazon Pay ICICI Bank Credit Card bill payment is due on 30 Dec 2026. Earn up to ₹10 back.",
                dateMillis = 1_798_625_731_000L
            )
        )
    }

    @Test
    fun `keeps valid bank alert even when footer has promo text and avoids service boilerplate title`() {
        val entry = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_icici_footer_promo",
            fromHeader = "ICICI Bank <alerts@icicibank.com>",
            subject = "Transaction alert for your ICICI Bank Credit Card",
            body = "Dear Customer, Your ICICI Bank Credit Card XX6529 has been debited for INR 1,250.00 on 24-Dec-26 Info: ZOMATO. Warm Regards, We look forward to be of service to you. Check your pre-approved loan offer and get 10% off on credit limit upgrade. Always report failed transaction.",
            dateMillis = 1_797_664_620_000L
        )
        assertNotNull(entry)
        assertEquals("ZOMATO", entry?.title)
        assertEquals(125_000L, entry?.amountPaise)
        assertEquals(TxType.EXPENSE, entry?.type)
    }

    @Test
    fun `labels credit card bill payment cleanly instead of footer service text`() {
        val entry = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_icici_bill_footer",
            fromHeader = "ICICI Bank <cards@icicibank.com>",
            subject = "Payment received for your ICICI Bank Credit Card",
            body = "Dear Customer, payment of INR 10,557.27 towards your ICICI Bank Credit Card account 6529 has been received on 24-Dec-26. We are happy to be of service to you.",
            dateMillis = 1_797_664_620_000L
        )
        assertNotNull(entry)
        assertEquals(TxType.TRANSFER, entry?.type)
        assertEquals("ICICI Bank Card Payment", entry?.title)
        assertEquals(1_055_727L, entry?.amountPaise)
    }

    @Test
    fun `parses Instamart delivered email picking Grand Total`() {
        val entry = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_instamart_1",
            fromHeader = "noreply@instamart.in",
            subject = "Your Instamart order was successfully delivered",
            body = "Greetings from Instamart. Your Instamart order id: 123456789012345 was successfully delivered. Item Bill | ₹166.00 | Handling Fee | ₹12.00 | Grand Total | ₹178.00",
            dateMillis = 1_798_107_229_000L
        )
        assertNotNull(entry)
        assertEquals("Instamart", entry?.title)
        assertEquals(17_800L, entry?.amountPaise)
        assertEquals(TxType.EXPENSE, entry?.type)
        assertEquals("123456789012345", entry?.referenceId)
    }

    @Test
    fun `parses Swiggy One membership email with GST parenthetical`() {
        val entry = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_swiggy_one",
            fromHeader = "no-reply@swiggy.in",
            subject = "You are now a Swiggy One member!",
            body = "| Amount Paid (including GST) | ₹ 1/- | Transaction Id | 254100000000001 |",
            dateMillis = 1_795_196_510_000L
        )
        assertNotNull(entry)
        assertEquals("Swiggy", entry?.title)
        assertEquals(100L, entry?.amountPaise)
        assertEquals(TxType.EXPENSE, entry?.type)
        assertEquals("254100000000001", entry?.referenceId)
    }

    @Test
    fun `parses Axis Bank UPI credit and BNA deposit as INCOME`() {
        val upiCredit = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_axis_cr",
            fromHeader = "Axis Bank Alerts <alerts@axis.bank.in>",
            subject = "INR 1600.00 was credited to your A/c.",
            body = "Dear Customer, Amount Credited: INR 1600.00 Account Number: XX0020 Transaction Info: UPI/P2A/111122223333/SAMPLE SENDER /IOBA/UPI Please do not share OTP.",
            dateMillis = 1_795_623_938_000L
        )
        assertNotNull(upiCredit)
        assertEquals(TxType.INCOME, upiCredit?.type)
        assertEquals(160_000L, upiCredit?.amountPaise)
        assertEquals("SAMPLE SENDER", upiCredit?.title)
        assertEquals("111122223333", upiCredit?.referenceId)

        val bna = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_axis_bna",
            fromHeader = "Axis Bank Alerts <alerts@axis.bank.in>",
            subject = "Notification from Axis Bank",
            body = "INR 6200.00 credited to Axis Bank A/c no. XX050020 on 19-10-2026 14:43:15. Info- BNA-DEPOSIT/AXIS BANK LIMITED/ENET/3870. Avl Bal INR 11353.49.",
            dateMillis = 1_792_401_197_000L
        )
        assertNotNull(bna)
        assertEquals(TxType.INCOME, bna?.type)
        assertEquals(620_000L, bna?.amountPaise)
        assertEquals("ATM / BNA Cash Deposit", bna?.title)
    }

    @Test
    fun `parses SBI NEFT credit email with sender name and UTR`() {
        val entry = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_sbi_neft",
            fromHeader = "neftinfo.itps@alerts.sbi.bank.in",
            subject = "NEFT Transaction",
            body = "Your account has been credited for NEFT received Credited to Your A/c: XX1234 Amount: INR 1,49,616.00 UTR No.: CITIN26000000001 Date: 25/11/2026 Sent by: SAMPLE CORP INDIA PVT LTD Sender Bank IFSC: CITI0100000",
            dateMillis = 1_795_685_507_000L
        )
        assertNotNull(entry)
        assertEquals(TxType.INCOME, entry?.type)
        assertEquals(14_961_600L, entry?.amountPaise)
        assertEquals("SAMPLE CORP INDIA PVT LTD", entry?.title)
        assertEquals("CITIN26000000001", entry?.referenceId)
    }

    @Test
    fun `parses SBI debit card online purchase email with terminal owner and card last 4`() {
        val entry = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_sbi_ecom",
            fromHeader = "donotreply.sbionline@alerts.sbi.co.in",
            subject = "Transaction alert for your State Bank of India Debit Card",
            body = "The below transaction has been done using your SBI debit card. | Terminal Owner Name | FLIPKART INTERNET PRIV | Terminal Id | 70028859 | Transaction Number | 630600000001 | Amount (INR) | 86777.00 | Last 4 Digit of Card | X1234 | Transaction Type | PURCHASE | Channel | POS / ECOM |",
            dateMillis = 1_793_610_195_000L
        )
        assertNotNull(entry)
        assertEquals(TxType.EXPENSE, entry?.type)
        assertEquals(8_677_700L, entry?.amountPaise)
        assertEquals("FLIPKART INTERNET PRIV", entry?.title)
        assertEquals("630600000001", entry?.referenceId)
        assertTrue(entry?.accountHint?.contains("1234") == true)
    }

    @Test
    fun `parses Rapido trip and invoice emails`() {
        val trip = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_rapido_trip",
            fromHeader = "No-Reply-invoices@rapido.bike",
            subject = "Your trip with Rapido",
            body = "Booking History Ride ID RD100000000000001 Selected Price ₹ 37",
            dateMillis = 1_796_013_367_000L
        )
        assertNotNull(trip)
        assertEquals("Rapido", trip?.title)
        assertEquals(3_700L, trip?.amountPaise)
        assertEquals("RD100000000000001", trip?.referenceId)

        val invoice = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_rapido_inv",
            fromHeader = "No-Reply-invoices@rapido.bike",
            subject = "Rapido Invoice",
            body = "Payment Summary Ride ID RD200000000000002 Total ₹ 49.00 Ride Charge ₹ 46.05 Total Amount ₹ 49.00 You Paid Using Cash ₹ 49.00",
            dateMillis = 1_794_406_136_000L
        )
        assertNotNull(invoice)
        assertEquals("Rapido", invoice?.title)
        assertEquals(4_900L, invoice?.amountPaise)
        assertEquals("RD200000000000002", invoice?.referenceId)
    }

    @Test
    fun `parses Razorpay, BookMyShow, IRCTC booking and cancel, and Amazon suffix INR`() {
        val razorpay = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_rzp",
            fromHeader = "Payments <no-reply@razorpay.com>",
            subject = "Payment successful for Makemytrip (India) Private Limited",
            body = "Makemytrip (India) Private Limited | ₹417.24 Paid Successfully | Payment Id pay_Test12345678 Method upi",
            dateMillis = 1_790_743_253_000L
        )
        assertNotNull(razorpay)
        assertEquals("Makemytrip (India) Private Limited", razorpay?.title)
        assertEquals(41_724L, razorpay?.amountPaise)
        assertEquals("pay_Test12345678", razorpay?.referenceId)

        val bms = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_bms",
            fromHeader = "BookMyShow <tickets@bookmyshow.com>",
            subject = "Your Tickets",
            body = "Your booking is confirmed! Booking ID ABC1234 ORDER SUMMARY TICKET AMOUNT | Rs.735.20 | AMOUNT PAID | Rs.872.08",
            dateMillis = 1_791_087_694_000L
        )
        assertNotNull(bms)
        assertEquals("BookMyShow", bms?.title)
        assertEquals(87_208L, bms?.amountPaise)
        assertEquals("ABC1234", bms?.referenceId)

        val irctcBook = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_irctc_book",
            fromHeader = "ticketadmin@irctc.co.in",
            subject = "Booking Confirmation on IRCTC, Train: 16159, 12-Jan-2027, SL, MS - ED",
            body = "Ticket Confirmation PNR No. : | 4000000001 | Transaction ID : | 100000000000001 | Fare Details | *Ticket Fare* | *Convenience Fee* | *Total Fare* |\n| Rs. 300.00 | Rs. 11.80 | Rs. 311.80 * |",
            dateMillis = 1_794_541_252_000L
        )
        assertNotNull(irctcBook)
        assertEquals("IRCTC", irctcBook?.title)
        assertEquals(31_180L, irctcBook?.amountPaise)
        assertEquals(TxType.EXPENSE, irctcBook?.type)

        val irctcCancel = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_irctc_cancel",
            fromHeader = "ticketadmin@irctc.co.in",
            subject = "Cancel Ticket",
            body = "We wish to inform you that your ticket against PNR Number: *4000000002* has been cancelled successfully as per your request. Please collect *Rs. 210.0* from agent.",
            dateMillis = 1_790_699_340_000L
        )
        assertNotNull(irctcCancel)
        assertEquals("IRCTC Refund", irctcCancel?.title)
        assertEquals(21_000L, irctcCancel?.amountPaise)
        assertEquals(TxType.INCOME, irctcCancel?.type)

        val amazon = GmailTransactionReader.parseEmailTransaction(
            messageId = "msg_amazon_1",
            fromHeader = "Amazon.in <auto-confirm@amazon.in>",
            subject = "Ordered: \"Sample T-Shirts Pack of 3...\"",
            body = "Thanks for your order! Order # 171-0000000-0000001 Quantity: 1 413 INR Total 397.35 INR",
            dateMillis = 1_793_545_591_000L
        )
        assertNotNull(amazon)
        assertEquals("Amazon", amazon?.title)
        assertEquals(39_735L, amazon?.amountPaise)
        assertEquals(TxType.EXPENSE, amazon?.type)
        assertEquals("171-0000000-0000001", amazon?.referenceId)
    }

    @Test
    fun `ignores bill reminders, failed Jio payments, SBI rewardz e-statements, and Axis charge updates`() {
        assertNull(
            GmailTransactionReader.parseEmailTransaction(
                messageId = "gpay_bill",
                fromHeader = "Google Pay <google-pay-noreply@google.com>",
                subject = "New bill from Tamil Nadu Power (TNPDCL). Pay now on Google Pay",
                body = "New bill from Tamil Nadu Power (TNPDCL) Bill Amount: Rs. 1305.00 Due Date: Dec 7, 2026",
                dateMillis = 1_794_925_279_000L
            )
        )
        assertNull(
            GmailTransactionReader.parseEmailTransaction(
                messageId = "jio_fail",
                fromHeader = "Notification@jio.com",
                subject = "Last payment attempt unsuccessful for Jio Number 0000000000",
                body = "Your last payment attempt of Rs. 706.82 was unsuccessful. Please try again.",
                dateMillis = 1_795_788_302_000L
            )
        )
        assertNull(
            GmailTransactionReader.parseEmailTransaction(
                messageId = "sbi_rwz",
                fromHeader = "SBI Rewardz <no-reply@alerts.sbi.bank.in>",
                subject = "E-statement: You have 230 Points worth Rs.58 as on 31, October 2026",
                body = "Here is your Reward Point E-Statement. Spend Rs.200 to earn 2 points.",
                dateMillis = 1_795_159_513_000L
            )
        )
        assertNull(
            GmailTransactionReader.parseEmailTransaction(
                messageId = "axis_chg",
                fromHeader = "Axis Bank Alerts <alerts@axis.bank.in>",
                subject = "Update on applicable charges for your Axis Bank EASY ACCESS Savings Account",
                body = "Revised charges effective 01-12-2026. Daily ATM withdrawal limit of ₹50,000 and purchase limit of ₹5 lakh.",
                dateMillis = 1_793_272_490_000L
            )
        )
    }
}
