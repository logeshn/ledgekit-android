package com.ledgekit.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.BillCycle
import com.ledgekit.app.data.BillTag
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.RecurringBill
import com.ledgekit.app.ui.theme.D3Colors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.pow

enum class EmiCalcMode(val label: String, val amountLabel: String, val hint: String) {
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

data class EmiInstallmentRow(
    val month: Int,
    val principalPaise: Long,
    val interestPaise: Long,
    val gstOnInterestPaise: Long,
    val emiPaise: Long,
    val feeWithGstPaise: Long,
    val totalPaise: Long,
    val closingBalancePaise: Long
)

data class EmiCalculationResult(
    val mode: EmiCalcMode,
    val enteredAmountPaise: Long,
    val principalPaise: Long,
    val impliedDiscountPaise: Long,
    val emiPaise: Long,
    val totalInterestPaise: Long,
    val totalGstOnInterestPaise: Long,
    val processingFeePaise: Long,
    val gstOnFeePaise: Long,
    val grandTotalPaise: Long,
    val extraOverEnteredPaise: Long,
    val month1TotalPaise: Long,
    val rows: List<EmiInstallmentRow>
)

private fun roundPaise(value: Double): Long {
    if (!value.isFinite()) return 0L
    return BigDecimal.valueOf(value)
        .setScale(2, RoundingMode.HALF_UP)
        .movePointRight(2)
        .longValueExact()
}

private fun roundPaisePercent(basePaise: Long, percent: Double): Long {
    if (basePaise == 0L || !percent.isFinite() || percent == 0.0) return 0L
    return BigDecimal.valueOf(basePaise)
        .multiply(BigDecimal.valueOf(percent))
        .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP)
        .longValueExact()
}

fun calculateEmiSchedule(
    mode: EmiCalcMode,
    enteredAmountRupees: Double,
    annualRatePercent: Double,
    tenureMonths: Int,
    includeFeesAndGst: Boolean,
    processingFeeRupees: Double,
    gstRatePercent: Double
): EmiCalculationResult? {
    if (!enteredAmountRupees.isFinite() || enteredAmountRupees <= 0.0 || tenureMonths <= 0) {
        return null
    }
    val safeAnnualRate = if (annualRatePercent.isFinite() && annualRatePercent >= 0.0) annualRatePercent else 0.0
    val safeFee = if (includeFeesAndGst && processingFeeRupees.isFinite() && processingFeeRupees > 0.0) processingFeeRupees else 0.0
    val safeGst = if (includeFeesAndGst && gstRatePercent.isFinite() && gstRatePercent >= 0.0) gstRatePercent else 0.0

    val enteredPaise = roundPaise(enteredAmountRupees)
    val monthlyRate = safeAnnualRate / 12.0 / 100.0
    val emiFactor = if (monthlyRate == 0.0) {
        1.0 / tenureMonths.toDouble()
    } else {
        val compound = (1.0 + monthlyRate).pow(tenureMonths.toDouble())
        (monthlyRate * compound) / (compound - 1.0)
    }

    val principalPaise = when (mode) {
        EmiCalcMode.NO_COST -> {
            if (monthlyRate == 0.0) enteredPaise
            else roundPaise(enteredAmountRupees / (tenureMonths.toDouble() * emiFactor))
        }
        EmiCalcMode.STANDARD, EmiCalcMode.APP_CHARGE -> enteredPaise
    }
    val impliedDiscountPaise = (enteredPaise - principalPaise).coerceAtLeast(0L)

    val emiPaise = if (monthlyRate == 0.0) {
        BigDecimal.valueOf(principalPaise)
            .divide(BigDecimal.valueOf(tenureMonths.toLong()), 0, RoundingMode.HALF_UP)
            .longValueExact()
    } else {
        roundPaise(Money.fromPaise(principalPaise) * emiFactor)
    }

    val feePaise = roundPaise(safeFee)
    val gstOnFeePaise = roundPaisePercent(feePaise, safeGst)
    val feeWithGstPaise = feePaise + gstOnFeePaise

    var remainingPaise = principalPaise
    var totalInterestPaise = 0L
    var totalGstOnInterestPaise = 0L
    val rows = ArrayList<EmiInstallmentRow>(tenureMonths)

    for (month in 1..tenureMonths) {
        val isLastMonth = month == tenureMonths
        val monthPrincipalPaise: Long
        val monthInterestPaise: Long
        val monthEmiPaise: Long

        if (monthlyRate == 0.0) {
            monthPrincipalPaise = if (isLastMonth) remainingPaise else emiPaise.coerceAtMost(remainingPaise)
            monthInterestPaise = 0L
            monthEmiPaise = monthPrincipalPaise
        } else if (isLastMonth) {
            monthPrincipalPaise = remainingPaise
            monthInterestPaise = (emiPaise - monthPrincipalPaise).coerceAtLeast(0L)
            monthEmiPaise = monthPrincipalPaise + monthInterestPaise
        } else {
            monthInterestPaise = BigDecimal.valueOf(remainingPaise)
                .multiply(BigDecimal.valueOf(monthlyRate))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
            monthPrincipalPaise = (emiPaise - monthInterestPaise).coerceAtMost(remainingPaise)
            monthEmiPaise = monthPrincipalPaise + monthInterestPaise
        }

        remainingPaise = (remainingPaise - monthPrincipalPaise).coerceAtLeast(0L)
        val monthGstPaise = if (includeFeesAndGst) roundPaisePercent(monthInterestPaise, safeGst) else 0L
        val monthFeeTotalPaise = if (month == 1) feeWithGstPaise else 0L
        val monthTotalPaise = monthEmiPaise + monthGstPaise + monthFeeTotalPaise

        totalInterestPaise += monthInterestPaise
        totalGstOnInterestPaise += monthGstPaise

        rows.add(
            EmiInstallmentRow(
                month = month,
                principalPaise = monthPrincipalPaise,
                interestPaise = monthInterestPaise,
                gstOnInterestPaise = monthGstPaise,
                emiPaise = monthEmiPaise,
                feeWithGstPaise = monthFeeTotalPaise,
                totalPaise = monthTotalPaise,
                closingBalancePaise = remainingPaise
            )
        )
    }

    val grandTotalPaise = principalPaise + totalInterestPaise + totalGstOnInterestPaise + feeWithGstPaise
    val extraOverEnteredPaise = grandTotalPaise - enteredPaise
    val month1TotalPaise = rows.firstOrNull()?.totalPaise ?: emiPaise

    return EmiCalculationResult(
        mode = mode,
        enteredAmountPaise = enteredPaise,
        principalPaise = principalPaise,
        impliedDiscountPaise = impliedDiscountPaise,
        emiPaise = emiPaise,
        totalInterestPaise = totalInterestPaise,
        totalGstOnInterestPaise = totalGstOnInterestPaise,
        processingFeePaise = feePaise,
        gstOnFeePaise = gstOnFeePaise,
        grandTotalPaise = grandTotalPaise,
        extraOverEnteredPaise = extraOverEnteredPaise,
        month1TotalPaise = month1TotalPaise,
        rows = rows
    )
}

private fun formatPaise(currencySymbol: String, paise: Long): String {
    val value = Money.fromPaise(paise)
    return "$currencySymbol${String.format(Locale.US, "%,.2f", value)}"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmiCalculatorScreen(
    defaultWalletId: Long,
    defaultCategoryId: Long,
    currencySymbol: String = "₹",
    onBack: () -> Unit,
    onAddRecurringBill: (RecurringBill) -> Unit
) {
    BackHandler { onBack() }
    val cs = LedgeKitDesign.colors

    var mode by remember { mutableStateOf(EmiCalcMode.STANDARD) }
    var billName by remember { mutableStateOf("") }
    var amountInput by remember { mutableStateOf("") }
    var annualRateInput by remember { mutableStateOf("") }
    var tenureMonths by remember { mutableIntStateOf(6) }
    var includeFeesAndGst by remember { mutableStateOf(false) }
    var processingFeeInput by remember { mutableStateOf("") }
    var gstRateInput by remember { mutableStateOf("18") }

    val parsedAmount = amountInput.replace(",", "").trim().toDoubleOrNull() ?: 0.0
    val parsedRate = annualRateInput.trim().toDoubleOrNull() ?: 0.0
    val parsedFee = processingFeeInput.replace(",", "").trim().toDoubleOrNull() ?: 0.0
    val parsedGst = gstRateInput.trim().toDoubleOrNull() ?: 0.0

    val result = remember(mode, parsedAmount, parsedRate, tenureMonths, includeFeesAndGst, parsedFee, parsedGst) {
        calculateEmiSchedule(
            mode = mode,
            enteredAmountRupees = parsedAmount,
            annualRatePercent = parsedRate,
            tenureMonths = tenureMonths,
            includeFeesAndGst = includeFeesAndGst,
            processingFeeRupees = parsedFee,
            gstRatePercent = parsedGst
        )
    }

    val tenureOptions = remember { listOf(3, 6, 9, 12, 18, 24, 36) }

    Scaffold(
        containerColor = cs.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Calculate,
                            contentDescription = null,
                            tint = D3Colors.SignalBright,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "EMI Calculator",
                                color = cs.textPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Standard • App Charge • No-Cost",
                                color = cs.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = cs.textPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.surfacePrimary)
            )
        },
        bottomBar = {
            if (result != null) {
                Surface(
                    color = cs.surfacePrimary,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, cs.borderPrimary)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Month 1 bill",
                                color = cs.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = formatPaise(currencySymbol, result.month1TotalPaise),
                                color = cs.textPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Button(
                            onClick = {
                                val resolvedName = billName.trim().ifBlank {
                                    when (mode) {
                                        EmiCalcMode.STANDARD -> "EMI ($tenureMonths mo)"
                                        EmiCalcMode.APP_CHARGE -> "Card EMI ($tenureMonths mo)"
                                        EmiCalcMode.NO_COST -> "No-Cost EMI ($tenureMonths mo)"
                                    }
                                }
                                val nextDueMillis = LocalDate.now()
                                    .plusMonths(1)
                                    .atStartOfDay(ZoneId.systemDefault())
                                    .toInstant()
                                    .toEpochMilli()
                                val noteSummary = buildString {
                                    append("${mode.label} • $tenureMonths months")
                                    if (parsedRate > 0.0) {
                                        append(" • ${String.format(Locale.US, "%.2f", parsedRate)}% p.a.")
                                    }
                                    append(" • Total ${formatPaise(currencySymbol, result.grandTotalPaise)}")
                                }
                                onAddRecurringBill(
                                    RecurringBill(
                                        name = resolvedName,
                                        amount = Money.fromPaise(result.month1TotalPaise),
                                        cycle = BillCycle.MONTHLY,
                                        tag = BillTag.EMI,
                                        nextDueMillis = nextDueMillis,
                                        remindDaysBefore = 3,
                                        autoLogToLedger = false,
                                        walletId = defaultWalletId,
                                        categoryId = defaultCategoryId,
                                        note = noteSummary,
                                        isActive = true
                                    )
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = D3Colors.SignalPrimary,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add to Bills", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .background(cs.background),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 3-mode Segmented Selector
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cs.surfacePrimary,
                    border = BorderStroke(1.dp, cs.borderPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        EmiCalcMode.entries.forEach { option ->
                            val selected = mode == option
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) D3Colors.SignalPrimary else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        mode = option
                                        includeFeesAndGst = option != EmiCalcMode.STANDARD
                                    }
                            ) {
                                Text(
                                    text = option.label,
                                    color = if (selected) Color.White else cs.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Inputs Card
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = cs.surfacePrimary,
                    border = BorderStroke(1.dp, cs.borderPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = mode.hint,
                            color = cs.textSecondary,
                            fontSize = 12.sp
                        )

                        OutlinedTextField(
                            value = billName,
                            onValueChange = { billName = it },
                            label = { Text("Bill Name (optional)") },
                            placeholder = { Text("e.g., Laptop EMI") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = amountInput,
                                onValueChange = { value ->
                                    if (value.all { it.isDigit() || it == '.' || it == ',' }) {
                                        amountInput = value
                                    }
                                },
                                label = { Text("${mode.amountLabel} ($currencySymbol)") },
                                placeholder = { Text("0") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1.3f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = annualRateInput,
                                onValueChange = { value ->
                                    if (value.all { it.isDigit() || it == '.' }) {
                                        annualRateInput = value
                                    }
                                },
                                label = { Text("Rate % p.a.") },
                                placeholder = { Text("0.00") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }

                        // Tenure Pills
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Tenure (months)",
                                color = cs.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                tenureOptions.forEach { months ->
                                    val selected = tenureMonths == months
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (selected) D3Colors.SignalPrimary else cs.background,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) D3Colors.SignalPrimary else cs.borderPrimary
                                        ),
                                        modifier = Modifier.clickable { tenureMonths = months }
                                    ) {
                                        Text(
                                            text = "${months}m",
                                            color = if (selected) Color.White else cs.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Optional Processing Fee & GST Switch
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Include Processing Fee & GST",
                                    color = cs.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Applies GST on monthly interest and fee in Month 1",
                                    color = cs.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            Switch(
                                checked = includeFeesAndGst,
                                onCheckedChange = { includeFeesAndGst = it }
                            )
                        }

                        if (includeFeesAndGst) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = processingFeeInput,
                                    onValueChange = { value ->
                                        if (value.all { it.isDigit() || it == '.' || it == ',' }) {
                                            processingFeeInput = value
                                        }
                                    },
                                    label = { Text("Processing Fee ($currencySymbol)") },
                                    placeholder = { Text("0") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1.3f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                OutlinedTextField(
                                    value = gstRateInput,
                                    onValueChange = { value ->
                                        if (value.all { it.isDigit() || it == '.' }) {
                                            gstRateInput = value
                                        }
                                    },
                                    label = { Text("GST %") },
                                    placeholder = { Text("18") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (result == null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = cs.surfacePrimary,
                        border = BorderStroke(1.dp, cs.borderPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Percent,
                                contentDescription = null,
                                tint = D3Colors.SignalBright,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = "Ready to calculate",
                                color = cs.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Enter an amount and bank interest rate above to see the full monthly statement schedule.",
                                color = cs.textSecondary,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                // Summary Breakdown Card
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = cs.surfacePrimary,
                        border = BorderStroke(1.dp, cs.borderPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = when (result.mode) {
                                            EmiCalcMode.STANDARD -> "MONTHLY EMI (P + I)"
                                            EmiCalcMode.APP_CHARGE -> "APP / CARD CHARGE"
                                            EmiCalcMode.NO_COST -> "STICKER PRICE"
                                        },
                                        color = cs.textSecondary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = formatPaise(
                                            currencySymbol,
                                            if (result.mode == EmiCalcMode.STANDARD) result.emiPaise else result.enteredAmountPaise
                                        ),
                                        color = cs.textPrimary,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "TOTAL AT TENURE END",
                                        color = cs.textSecondary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = formatPaise(currencySymbol, result.grandTotalPaise),
                                        color = D3Colors.SignalBright,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }

                            if (result.extraOverEnteredPaise > 0L) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = D3Colors.SignalPrimary.copy(alpha = 0.12f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (result.mode == EmiCalcMode.NO_COST) {
                                                "Hidden extra (GST + Fee)"
                                            } else {
                                                "Extra over ${if (result.mode == EmiCalcMode.APP_CHARGE) "app price" else "principal"}"
                                            },
                                            color = cs.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "+${formatPaise(currencySymbol, result.extraOverEnteredPaise)}",
                                            color = D3Colors.SignalBright,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = cs.borderPrimary)

                            SummaryMetricRow("Principal billed", formatPaise(currencySymbol, result.principalPaise))
                            if (result.mode == EmiCalcMode.NO_COST && result.impliedDiscountPaise > 0L) {
                                SummaryMetricRow(
                                    "Implied upfront discount",
                                    "-${formatPaise(currencySymbol, result.impliedDiscountPaise)}"
                                )
                            }
                            SummaryMetricRow("Monthly EMI (P + I)", formatPaise(currencySymbol, result.emiPaise))
                            SummaryMetricRow("Total interest", formatPaise(currencySymbol, result.totalInterestPaise))
                            if (includeFeesAndGst) {
                                SummaryMetricRow(
                                    "GST on interest",
                                    formatPaise(currencySymbol, result.totalGstOnInterestPaise)
                                )
                                SummaryMetricRow(
                                    "Processing fee",
                                    formatPaise(currencySymbol, result.processingFeePaise)
                                )
                                SummaryMetricRow(
                                    "GST on processing fee",
                                    formatPaise(currencySymbol, result.gstOnFeePaise)
                                )
                            }
                            HorizontalDivider(color = cs.borderPrimary)
                            SummaryMetricRow(
                                label = "Grand total",
                                value = formatPaise(currencySymbol, result.grandTotalPaise),
                                emphasize = true
                            )
                        }
                    }
                }

                // Monthly Statement Schedule Table
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = cs.surfacePrimary,
                        border = BorderStroke(1.dp, cs.borderPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "Monthly Statement Schedule",
                                color = cs.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Rounded to the nearest paisa; final month adjusts closing balance to zero.",
                                color = cs.textSecondary,
                                fontSize = 11.sp
                            )
                            Spacer(Modifier.height(10.dp))

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                ScheduleHeaderRow()
                                HorizontalDivider(color = cs.borderPrimary)
                                result.rows.forEach { row ->
                                    ScheduleDataRow(currencySymbol = currencySymbol, row = row)
                                    HorizontalDivider(color = cs.borderPrimary.copy(alpha = 0.5f))
                                }
                                ScheduleTotalRow(currencySymbol = currencySymbol, result = result)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryMetricRow(
    label: String,
    value: String,
    emphasize: Boolean = false
) {
    val cs = LedgeKitDesign.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = if (emphasize) cs.textPrimary else cs.textSecondary,
            fontSize = if (emphasize) 13.sp else 12.sp,
            fontWeight = if (emphasize) FontWeight.Bold else FontWeight.Normal
        )
        Text(
            text = value,
            color = if (emphasize) D3Colors.SignalBright else cs.textPrimary,
            fontSize = if (emphasize) 14.sp else 12.sp,
            fontWeight = if (emphasize) FontWeight.ExtraBold else FontWeight.SemiBold
        )
    }
}

@Composable
private fun ScheduleHeaderRow() {
    val cs = LedgeKitDesign.colors
    Row(
        modifier = Modifier.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TableCell("Mo", 38.dp, cs.textSecondary, TextAlign.Start, true)
        TableCell("Interest", 82.dp, cs.textSecondary, TextAlign.End, true)
        TableCell("GST", 72.dp, cs.textSecondary, TextAlign.End, true)
        TableCell("EMI Amt", 86.dp, cs.textSecondary, TextAlign.End, true)
        TableCell("Fee+GST", 78.dp, cs.textSecondary, TextAlign.End, true)
        TableCell("Total", 88.dp, cs.textPrimary, TextAlign.End, true)
    }
}

@Composable
private fun ScheduleDataRow(
    currencySymbol: String,
    row: EmiInstallmentRow
) {
    val cs = LedgeKitDesign.colors
    Row(
        modifier = Modifier.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TableCell("M${row.month}", 38.dp, cs.textSecondary, TextAlign.Start, false)
        TableCell(formatPaise(currencySymbol, row.interestPaise), 82.dp, cs.textPrimary, TextAlign.End, false)
        TableCell(formatPaise(currencySymbol, row.gstOnInterestPaise), 72.dp, cs.textSecondary, TextAlign.End, false)
        TableCell(formatPaise(currencySymbol, row.emiPaise), 86.dp, cs.textPrimary, TextAlign.End, false)
        TableCell(
            if (row.feeWithGstPaise > 0L) formatPaise(currencySymbol, row.feeWithGstPaise) else "—",
            78.dp,
            cs.textSecondary,
            TextAlign.End,
            false
        )
        TableCell(formatPaise(currencySymbol, row.totalPaise), 88.dp, cs.textPrimary, TextAlign.End, true)
    }
}

@Composable
private fun ScheduleTotalRow(
    currencySymbol: String,
    result: EmiCalculationResult
) {
    val cs = LedgeKitDesign.colors
    val totalEmiPaise = result.rows.sumOf { it.emiPaise }
    val totalFeeWithGstPaise = result.processingFeePaise + result.gstOnFeePaise
    Row(
        modifier = Modifier.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TableCell("Sum", 38.dp, cs.textPrimary, TextAlign.Start, true)
        TableCell(formatPaise(currencySymbol, result.totalInterestPaise), 82.dp, cs.textPrimary, TextAlign.End, true)
        TableCell(formatPaise(currencySymbol, result.totalGstOnInterestPaise), 72.dp, cs.textPrimary, TextAlign.End, true)
        TableCell(formatPaise(currencySymbol, totalEmiPaise), 86.dp, cs.textPrimary, TextAlign.End, true)
        TableCell(formatPaise(currencySymbol, totalFeeWithGstPaise), 78.dp, cs.textPrimary, TextAlign.End, true)
        TableCell(formatPaise(currencySymbol, result.grandTotalPaise), 88.dp, D3Colors.SignalBright, TextAlign.End, true)
    }
}

@Composable
private fun TableCell(
    text: String,
    width: androidx.compose.ui.unit.Dp,
    color: Color,
    align: TextAlign,
    bold: Boolean
) {
    Text(
        text = text,
        color = color,
        fontSize = 11.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        textAlign = align,
        maxLines = 1,
        modifier = Modifier
            .width(width)
            .padding(horizontal = 4.dp)
    )
}
