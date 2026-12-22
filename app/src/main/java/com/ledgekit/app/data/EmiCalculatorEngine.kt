package com.ledgekit.app.data

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

enum class EmiMode(
    val label: String,
    val amountLabel: String,
    val hint: String
) {
    STANDARD(
        label = "Standard",
        amountLabel = "Loan Amount",
        hint = "Reducing-balance loan or credit card EMI schedule."
    ),
    APP_CHARGE(
        label = "App Charge",
        amountLabel = "App / Card Charge",
        hint = "Enter the exact discounted card charge to see total cost at tenure end."
    ),
    NO_COST(
        label = "No-Cost",
        amountLabel = "Sticker / Product Price",
        hint = "Solves the implied upfront merchant discount and reveals GST & fee extras."
    )
}

data class EmiScheduleRow(
    val month: Int,
    val principalPaise: Long,
    val interestPaise: Long,
    val gstPaise: Long,
    val emiPaise: Long,
    val feePlusGstPaise: Long,
    val totalPaise: Long
)

data class EmiCalculationResult(
    val mode: EmiMode,
    val enteredPaise: Long,
    val principalPaise: Long,
    val emiPaise: Long,
    val totalInterestPaise: Long,
    val totalGstOnInterestPaise: Long,
    val feePaise: Long,
    val gstOnFeePaise: Long,
    val grandTotalPaise: Long,
    val rows: List<EmiScheduleRow>
) {
    val impliedUpfrontDiscountPaise: Long
        get() = if (mode == EmiMode.NO_COST && enteredPaise > principalPaise) {
            enteredPaise - principalPaise
        } else {
            0L
        }

    val totalEmiSumPaise: Long
        get() = rows.sumOf { it.emiPaise }

    val totalFeeAndGstPaise: Long
        get() = totalGstOnInterestPaise + feePaise + gstOnFeePaise

    val extraOverEnteredPaise: Long
        get() = grandTotalPaise - enteredPaise

    val month1TotalPaise: Long
        get() = rows.firstOrNull()?.totalPaise ?: 0L
}

object EmiCalculatorEngine {

    val PRESET_TENURES: List<Int> = listOf(3, 6, 9, 12, 18, 24, 36)

    fun calculate(
        mode: EmiMode,
        amount: Double,
        annualRatePercent: Double,
        tenureMonths: Int,
        includeFeeAndGst: Boolean,
        processingFee: Double,
        gstPercent: Double
    ): EmiCalculationResult? {
        if (amount.isNaN() || amount.isInfinite() || amount <= 0.0 || tenureMonths <= 0) {
            return null
        }
        val enteredPaise = (amount * 100.0).roundToLong()
        if (enteredPaise <= 0L) return null

        val safeRate = if (annualRatePercent.isFinite()) max(annualRatePercent, 0.0) else 0.0
        val monthlyRate = safeRate / 1200.0
        val n = tenureMonths

        val factor = if (monthlyRate == 0.0) {
            1.0 / n.toDouble()
        } else {
            val growth = (1.0 + monthlyRate).pow(n.toDouble())
            (monthlyRate * growth) / (growth - 1.0)
        }

        val principalPaise = if (mode == EmiMode.NO_COST && monthlyRate != 0.0) {
            ((amount / (n.toDouble() * factor)) * 100.0).roundToLong()
        } else {
            enteredPaise
        }

        val emiPaise = if (monthlyRate == 0.0) {
            (principalPaise.toDouble() / n.toDouble()).roundToLong()
        } else {
            (principalPaise.toDouble() * factor).roundToLong()
        }

        val safeFee = if (includeFeeAndGst && processingFee.isFinite() && processingFee > 0.0) {
            (processingFee * 100.0).roundToLong()
        } else {
            0L
        }
        val safeGst = if (includeFeeAndGst && gstPercent.isFinite() && gstPercent >= 0.0) {
            gstPercent
        } else {
            0.0
        }
        val gstOnFeePaise = (safeFee.toDouble() * safeGst / 100.0).roundToLong()

        var remainingPaise = principalPaise
        var totalInterestPaise = 0L
        var totalGstOnInterestPaise = 0L
        val rows = ArrayList<EmiScheduleRow>(n)

        for (m in 1..n) {
            val isLast = m == n
            val principalComponent: Long
            val interestComponent: Long
            if (monthlyRate == 0.0) {
                principalComponent = if (isLast) remainingPaise else min(emiPaise, remainingPaise)
                interestComponent = 0L
            } else if (isLast) {
                principalComponent = remainingPaise
                interestComponent = max(emiPaise - principalComponent, 0L)
            } else {
                interestComponent = (remainingPaise.toDouble() * monthlyRate).roundToLong()
                principalComponent = min(max(emiPaise - interestComponent, 0L), remainingPaise)
            }

            remainingPaise = max(remainingPaise - principalComponent, 0L)
            val gstOnInterestMonth = (interestComponent.toDouble() * safeGst / 100.0).roundToLong()
            val feePlusGstMonth = if (m == 1) safeFee + gstOnFeePaise else 0L
            val monthEmi = principalComponent + interestComponent
            val monthTotal = monthEmi + gstOnInterestMonth + feePlusGstMonth

            totalInterestPaise += interestComponent
            totalGstOnInterestPaise += gstOnInterestMonth

            rows.add(
                EmiScheduleRow(
                    month = m,
                    principalPaise = principalComponent,
                    interestPaise = interestComponent,
                    gstPaise = gstOnInterestMonth,
                    emiPaise = monthEmi,
                    feePlusGstPaise = feePlusGstMonth,
                    totalPaise = monthTotal
                )
            )
        }

        val grandTotalPaise = principalPaise + totalInterestPaise + totalGstOnInterestPaise + safeFee + gstOnFeePaise
        return EmiCalculationResult(
            mode = mode,
            enteredPaise = enteredPaise,
            principalPaise = principalPaise,
            emiPaise = emiPaise,
            totalInterestPaise = totalInterestPaise,
            totalGstOnInterestPaise = totalGstOnInterestPaise,
            feePaise = safeFee,
            gstOnFeePaise = gstOnFeePaise,
            grandTotalPaise = grandTotalPaise,
            rows = rows
        )
    }

    fun formatMoneyPaise(paise: Long, symbol: String = "₹"): String {
        val formatter = NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
            isGroupingUsed = true
        }
        val sign = if (paise < 0L) "-" else ""
        val absValue = kotlin.math.abs(paise) / 100.0
        return "$sign$symbol${formatter.format(absValue)}"
    }

    fun formatCellPaise(paise: Long): String {
        val formatter = NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
            isGroupingUsed = true
        }
        return formatter.format(paise / 100.0)
    }
}
