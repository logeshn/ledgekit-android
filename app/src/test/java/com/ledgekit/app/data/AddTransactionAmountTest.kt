package com.ledgekit.app.data

import org.junit.Assert.*
import org.junit.Test

class AddTransactionAmountTest {

    @Test
    fun evaluateCalcExpression_validInputsAndOperators() {
        assertEquals(1500.0, AmountInputHelper.evaluateCalcExpression("1,500")!!, 0.001)
        assertEquals(2265.0, AmountInputHelper.evaluateCalcExpression("₹2,265")!!, 0.001)
        assertEquals(195.0, AmountInputHelper.evaluateCalcExpression("150+45")!!, 0.001)
        assertEquals(150.0, AmountInputHelper.evaluateCalcExpression("300/2")!!, 0.001)
        assertEquals(360.0, AmountInputHelper.evaluateCalcExpression("120×3")!!, 0.001)
        assertEquals(8.0, AmountInputHelper.evaluateCalcExpression("5--3")!!, 0.001)
        assertEquals(11.0, AmountInputHelper.evaluateCalcExpression("5+2×3")!!, 0.001)
        assertEquals(0.5, AmountInputHelper.evaluateCalcExpression("0.5")!!, 0.001)
    }

    @Test
    fun evaluateCalcExpression_invalidInputsReturnNull() {
        assertNull(AmountInputHelper.evaluateCalcExpression("5..3"))
        assertNull(AmountInputHelper.evaluateCalcExpression("10/0"))
        assertNull(AmountInputHelper.evaluateCalcExpression("10÷0"))
        assertNull(AmountInputHelper.evaluateCalcExpression("2+"))
        assertNull(AmountInputHelper.evaluateCalcExpression("12abc"))
        assertNull(AmountInputHelper.evaluateCalcExpression(""))
        assertNull(AmountInputHelper.evaluateCalcExpression("."))
    }

    @Test
    fun appendKey_enforcesDecimalAndLeadingZeroHygiene() {
        // Reject second decimal in same number
        assertEquals("12.3", AmountInputHelper.appendKey("12.3", "."))
        // Allow decimal in a second operand
        assertEquals("12.3+4.", AmountInputHelper.appendKey("12.3+4", "."))
        // Reject more than 2 decimal digits
        assertEquals("12.34", AmountInputHelper.appendKey("12.34", "5"))
        // Strip leading zeros (007 -> 7) while allowing 0.5
        var s = ""
        s = AmountInputHelper.appendKey(s, "0")
        s = AmountInputHelper.appendKey(s, "0")
        s = AmountInputHelper.appendKey(s, "7")
        assertEquals("7", s)

        var dec = ""
        dec = AmountInputHelper.appendKey(dec, "0")
        dec = AmountInputHelper.appendKey(dec, ".")
        dec = AmountInputHelper.appendKey(dec, "5")
        assertEquals("0.5", dec)
    }

    @Test
    fun appendKey_enforcesOperatorRulesAndLengthCap() {
        // Block operators as first char except '-'
        assertEquals("", AmountInputHelper.appendKey("", "+"))
        assertEquals("", AmountInputHelper.appendKey("", "×"))
        assertEquals("", AmountInputHelper.appendKey("", "÷"))
        assertEquals("-", AmountInputHelper.appendKey("", "-"))

        // Replace previous operator on consecutive operator press
        assertEquals("150-", AmountInputHelper.appendKey("150+", "-"))
        assertEquals("150×", AmountInputHelper.appendKey("150-", "×"))

        // Cap length at 12 chars
        assertEquals("123456789012", AmountInputHelper.appendKey("123456789012", "3"))
        assertEquals("123456789012", AmountInputHelper.appendKey("123456789012", "+"))

        // Backspace & trailing operator stripping
        assertEquals("15", AmountInputHelper.appendKey("150", "⌫"))
        assertEquals("150", AmountInputHelper.stripTrailingOperator("150+"))
    }

    @Test
    fun formatGroupedExpression_formatsOperandsAndOperators() {
        assertEquals("2,265 + 150", AmountInputHelper.formatGroupedExpression("2265+150", "₹"))
        assertEquals("1,23,456.78 × 2", AmountInputHelper.formatGroupedExpression("123456.78×2", "₹"))
    }
}
