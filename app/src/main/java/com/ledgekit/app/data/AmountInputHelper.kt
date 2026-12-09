package com.ledgekit.app.data

import kotlin.math.abs

/**
 * Pure-Kotlin amount expression parser, keypad input hygiene, and grouped formatter.
 * Kept free of Android/Compose imports so unit tests run directly on the JVM.
 */
object AmountInputHelper {
    const val MAX_INPUT_LENGTH = 12

    private val OPERATORS = setOf('+', '-', '×', '÷', '*', '/')

    /**
     * Strict arithmetic evaluator supporting `+`, `-`, `*`, `/`, `×`, `÷`, unary minus (`5--3`),
     * commas (`1,500`), and currency symbols (`₹2,265`).
     * Returns `null` on any unexpected character, malformed decimal (`5..3`), trailing operator (`2+`),
     * or division by zero (`10/0`).
     */
    fun evaluateCalcExpression(raw: String): Double? {
        val cleaned = raw
            .replace(" ", "")
            .replace(",", "")
            .replace("₹", "")
            .replace("$", "")
            .replace("€", "")
            .replace("£", "")
            .replace("¥", "")
            .replace("×", "*")
            .replace("÷", "/")
            .replace("−", "-")
        if (cleaned.isBlank()) return null

        val nums = mutableListOf<Double>()
        val ops = mutableListOf<Char>()
        var i = 0
        var expectNumber = true

        while (i < cleaned.length) {
            val ch = cleaned[i]
            if (expectNumber) {
                var sign = 1.0
                if (ch == '-' || ch == '+') {
                    if (ch == '-') sign = -1.0
                    i++
                    if (i >= cleaned.length) return null
                }
                val start = i
                var dotCount = 0
                while (i < cleaned.length && (cleaned[i].isDigit() || cleaned[i] == '.')) {
                    if (cleaned[i] == '.') dotCount++
                    i++
                }
                if (i == start || dotCount > 1) return null
                val numStr = cleaned.substring(start, i)
                if (numStr == ".") return null
                val value = numStr.toDoubleOrNull() ?: return null
                nums.add(sign * value)
                expectNumber = false
            } else {
                if (ch in "+-*/") {
                    ops.add(ch)
                    i++
                    expectNumber = true
                } else {
                    // Unexpected character (e.g. "12abc", "5..3")
                    return null
                }
            }
        }

        if (expectNumber || nums.isEmpty() || nums.size != ops.size + 1) return null

        // Precedence pass 1: * and /
        var idx = 0
        while (idx < ops.size) {
            val op = ops[idx]
            if (op == '*' || op == '/') {
                val lhs = nums[idx]
                val rhs = nums[idx + 1]
                if (op == '/' && abs(rhs) < 1e-12) return null
                val res = if (op == '*') lhs * rhs else lhs / rhs
                if (res.isNaN() || res.isInfinite()) return null
                nums[idx] = res
                nums.removeAt(idx + 1)
                ops.removeAt(idx)
            } else {
                idx++
            }
        }

        // Precedence pass 2: + and -
        var acc = nums[0]
        for (j in ops.indices) {
            acc = if (ops[j] == '+') acc + nums[j + 1] else acc - nums[j + 1]
            if (acc.isNaN() || acc.isInfinite()) return null
        }
        return acc
    }

    /** Strips trailing operators/spaces before evaluating on "Set Amount" (e.g. `150+` -> `150`). */
    fun stripTrailingOperator(raw: String): String {
        var s = raw.trimEnd()
        while (s.isNotEmpty() && s.last() in OPERATORS) {
            s = s.dropLast(1).trimEnd()
        }
        return s
    }

    /**
     * Pure keypad input hygiene:
     * - Rejects a second `.` in the same number and > 2 decimal digits.
     * - Strips leading zeros (`007` -> `7`, while allowing `0.5`).
     * - Blocks an operator as the first character except `-`.
     * - Replaces the previous operator if two operators are pressed consecutively.
     * - Caps total length at [MAX_INPUT_LENGTH] (12) characters.
     */
    fun appendKey(current: String, key: String): String {
        if (key == "⌫") return if (current.isNotEmpty()) current.dropLast(1) else current
        if (key == "C") return ""
        if (key.length != 1) return current

        val ch = key[0]
        val lastOpIdx = current.indexOfLast { it in OPERATORS }
        val currentSegment = if (lastOpIdx >= 0) current.substring(lastOpIdx + 1) else current

        // Operator handling
        if (ch in OPERATORS) {
            if (current.isEmpty()) {
                return if (ch == '-') "-" else current
            }
            if (current == "-") {
                return current
            }
            if (current.last() in OPERATORS) {
                return current.dropLast(1) + ch
            }
            val base = if (current.last() == '.') current.dropLast(1) else current
            if (base.isEmpty() || base.length >= MAX_INPUT_LENGTH) return current
            return base + ch
        }

        // Decimal point handling
        if (ch == '.') {
            if (currentSegment.contains('.')) return current
            if (currentSegment.isEmpty()) {
                return if (current.length + 2 <= MAX_INPUT_LENGTH) current + "0." else current
            }
            return if (current.length < MAX_INPUT_LENGTH) current + '.' else current
        }

        // Digit handling
        if (ch.isDigit()) {
            val dotIdx = currentSegment.indexOf('.')
            if (dotIdx >= 0) {
                val decimals = currentSegment.length - dotIdx - 1
                if (decimals >= 2) return current
            }
            // Strip leading zero on current number segment (allow "0" -> "0." above, replace "0" + "7" -> "7")
            if (currentSegment == "0") {
                if (ch == '0') return current
                return current.dropLast(1) + ch
            }
            if (current.length >= MAX_INPUT_LENGTH) return current
            return current + ch
        }

        return current
    }

    private fun groupDigits(digits: String, indianGrouping: Boolean): String {
        if (digits.length <= 3) return digits
        return if (indianGrouping) {
            val lastThree = digits.takeLast(3)
            val rest = digits.dropLast(3)
            val groupedRest = rest.reversed().chunked(2).joinToString(",").reversed()
            "$groupedRest,$lastThree"
        } else {
            digits.reversed().chunked(3).joinToString(",").reversed()
        }
    }

    /**
     * Formats an expression with grouped operands and spaced operators, e.g.:
     * `"2265+150"` -> `"2,265 + 150"`, `"123456.78×2"` -> `"1,23,456.78 × 2"`.
     */
    fun formatGroupedExpression(raw: String, symbol: String = "₹"): String {
        if (raw.isBlank()) return ""
        val indianGrouping = symbol == "₹"

        val out = StringBuilder()
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            when {
                ch.isDigit() || ch == '.' -> {
                    val start = i
                    while (i < raw.length && (raw[i].isDigit() || raw[i] == '.')) i++
                    val token = raw.substring(start, i)
                    val dotPos = token.indexOf('.')
                    val intPart = if (dotPos >= 0) token.substring(0, dotPos) else token
                    val fracPart = if (dotPos >= 0) token.substring(dotPos) else ""
                    val groupedInt = if (intPart.isNotEmpty() && intPart.all { it.isDigit() }) {
                        groupDigits(intPart, indianGrouping)
                    } else intPart
                    out.append(groupedInt).append(fracPart)
                }
                ch in OPERATORS -> {
                    val displayOp = when (ch) {
                        '*' -> '×'
                        '/' -> '÷'
                        else -> ch
                    }
                    if (out.isEmpty()) {
                        out.append(displayOp)
                    } else {
                        out.append(' ').append(displayOp).append(' ')
                    }
                    i++
                }
                ch.isWhitespace() -> i++
                else -> {
                    out.append(ch)
                    i++
                }
            }
        }
        return out.toString().trimEnd()
    }
}
