package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.theme.LedgeKitLetterSpacing
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

import com.ledgekit.app.ui.theme.CoreColors

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.EmiCalculationResult
import com.ledgekit.app.data.EmiCalculatorEngine
import com.ledgekit.app.data.EmiMode
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmiCalculatorScreen(
    currencySymbol: String = "₹",
    initialMode: EmiMode = EmiMode.STANDARD,
    onBack: () -> Unit,
    onAddToBills: (billName: String, monthlyAmount: Double, note: String) -> Unit
) {
    BackHandler { onBack() }
    val p = rememberRecurringBillsPalette()

    var mode by remember { mutableStateOf(initialMode) }
    var amountText by remember { mutableStateOf("") }
    var billName by remember { mutableStateOf("") }
    var rateText by remember { mutableStateOf("") }
    var tenureMonths by remember { mutableIntStateOf(6) }
    var includeFeeAndGst by remember { mutableStateOf(initialMode != EmiMode.STANDARD) }
    var processingFeeText by remember { mutableStateOf("") }
    var gstText by remember { mutableStateOf("18") }
    var addedToBills by remember { mutableStateOf(false) }

    val parsedAmount = amountText.replace(",", "").toDoubleOrNull() ?: 0.0
    val parsedRate = rateText.replace(",", "").toDoubleOrNull() ?: 0.0
    val parsedFee = processingFeeText.replace(",", "").toDoubleOrNull() ?: 0.0
    val parsedGst = gstText.replace(",", "").toDoubleOrNull() ?: 0.0

    val result = remember(mode, parsedAmount, parsedRate, tenureMonths, includeFeeAndGst, parsedFee, parsedGst) {
        EmiCalculatorEngine.calculate(
            mode = mode,
            amount = parsedAmount,
            annualRatePercent = parsedRate,
            tenureMonths = tenureMonths,
            includeFeeAndGst = includeFeeAndGst,
            processingFee = parsedFee,
            gstPercent = parsedGst
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.bgPage)
            .statusBarsPadding()
            .imePadding()
    ) {
        // Scrollable body
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = p.bgCard,
                    modifier = Modifier
                        .size(44.dp)
                        .clickable { onBack() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = p.inkPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Text(
                    text = "EMI Calculator",
                    color = p.inkPrimary,
                    fontSize = LedgeKitTextStyles.Title1.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = LedgeKitLetterSpacing.Snug
                )
            }

            // 3-Way Mode Segmented Control
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = p.trackBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EmiMode.entries.forEach { m ->
                        val selected = mode == m
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) p.selectedDarkPillBg else Color.Transparent)
                                .clickable {
                                    mode = m
                                    includeFeeAndGst = m != EmiMode.STANDARD
                                    addedToBills = false
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = m.label,
                                color = if (selected) p.selectedDarkPillFg else p.inkMuted,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Main Input Card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = p.bgCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = 2.dp,
                        shape = RoundedCornerShape(24.dp),
                        ambientColor = p.inkPrimary.copy(alpha = 0.08f),
                        spotColor = p.inkPrimary.copy(alpha = 0.08f)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${mode.amountLabel.uppercase(Locale.US)} ($currencySymbol)",
                        color = p.inkMuted,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = LedgeKitLetterSpacing.Wide
                    )

                    // Big underlined amount field
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = currencySymbol,
                                color = p.inkSubtle,
                                fontSize = LedgeKitTextStyles.Heading3.fontSize,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.width(8.dp))
                            BasicTextField(
                                value = amountText,
                                onValueChange = {
                                    amountText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }
                                    addedToBills = false
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                cursorBrush = SolidColor(p.royalBlue),
                                textStyle = TextStyle(
                                    color = p.inkPrimary,
                                    fontSize = LedgeKitTextStyles.Heading2.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = LedgeKitLetterSpacing.Tighter,
                                    fontFeatureSettings = "tnum"
                                ),
                                modifier = Modifier
                                    .widthIn(min = 120.dp, max = 240.dp)
                                    .padding(vertical = 4.dp),
                                decorationBox = { inner ->
                                    Box(contentAlignment = Alignment.CenterStart) {
                                        if (amountText.isEmpty()) {
                                            Text(
                                                text = "0",
                                                color = p.inkSubtle,
                                                fontSize = LedgeKitTextStyles.Heading2.fontSize,
                                                fontWeight = FontWeight.SemiBold,
                                                letterSpacing = LedgeKitLetterSpacing.Tighter
                                            )
                                        }
                                        inner()
                                    }
                                }
                            )
                        }
                        HorizontalDivider(thickness = 1.5.dp, color = p.borderInput)
                    }

                    Text(
                        text = mode.hint,
                        color = p.inkMuted,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        lineHeight = LedgeKitTextStyles.Body6.lineHeight,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp)
                    )

                    HorizontalDivider(
                        thickness = 1.dp,
                        color = p.divider,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )

                    // Form fields section
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Bill Name + Rate % P.A.
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            EmiLabeledInput(
                                label = "BILL NAME (OPTIONAL)",
                                value = billName,
                                onValueChange = {
                                    billName = it
                                    addedToBills = false
                                },
                                placeholder = "e.g., Laptop EMI",
                                keyboardType = KeyboardType.Text,
                                palette = p,
                                modifier = Modifier.weight(1.7f)
                            )
                            EmiLabeledInput(
                                label = "RATE % P.A.",
                                value = rateText,
                                onValueChange = {
                                    rateText = it.filter { ch -> ch.isDigit() || ch == '.' }
                                    addedToBills = false
                                },
                                placeholder = "0.00",
                                keyboardType = KeyboardType.Decimal,
                                palette = p,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Tenure (Months)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "TENURE (MONTHS)",
                                color = p.inkMuted,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = LedgeKitLetterSpacing.Wide
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                EmiCalculatorEngine.PRESET_TENURES.forEach { m ->
                                    val selected = tenureMonths == m
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(if (selected) p.royalBlue else p.pillBg)
                                            .clickable {
                                                tenureMonths = m
                                                addedToBills = false
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${m}m",
                                            color = if (selected) CoreColors.Grayscale00 else p.inkPrimary,
                                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(thickness = 1.dp, color = p.divider)

                        // Processing Fee & GST toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Include Processing Fee & GST",
                                    color = p.inkPrimary,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Applies GST on monthly interest and fee in Month 1",
                                    color = p.inkMuted,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    lineHeight = LedgeKitTextStyles.Caption5.lineHeight
                                )
                            }
                            PrototypePillSwitch(
                                checked = includeFeeAndGst,
                                onCheckedChange = {
                                    includeFeeAndGst = it
                                    addedToBills = false
                                },
                                palette = p
                            )
                        }

                        if (includeFeeAndGst) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                EmiLabeledInput(
                                    label = "PROCESSING FEE ($currencySymbol)",
                                    value = processingFeeText,
                                    onValueChange = {
                                        processingFeeText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }
                                        addedToBills = false
                                    },
                                    placeholder = "0",
                                    keyboardType = KeyboardType.Decimal,
                                    palette = p,
                                    modifier = Modifier.weight(1.7f)
                                )
                                EmiLabeledInput(
                                    label = "GST %",
                                    value = gstText,
                                    onValueChange = {
                                        gstText = it.filter { ch -> ch.isDigit() || ch == '.' }
                                        addedToBills = false
                                    },
                                    placeholder = "18",
                                    keyboardType = KeyboardType.Decimal,
                                    palette = p,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // Results or Ready Card
            if (result == null) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = p.bgCard,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Ready to calculate",
                            color = p.inkPrimary,
                            fontSize = LedgeKitTextStyles.Body3.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Enter an amount and bank interest rate above to see the full monthly statement schedule.",
                            color = p.inkMuted,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            lineHeight = LedgeKitTextStyles.Caption5.lineHeight,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                EmiHeroResultCard(
                    result = result,
                    mode = mode,
                    currencySymbol = currencySymbol,
                    palette = p
                )
                EmiBreakdownCard(
                    result = result,
                    includeFeeAndGst = includeFeeAndGst,
                    currencySymbol = currencySymbol,
                    palette = p
                )
                EmiMonthlyScheduleCard(
                    result = result,
                    currencySymbol = currencySymbol,
                    palette = p
                )
            }
        }

        // Sticky Bottom Bar
        if (result != null) {
            Surface(
                color = p.bgPage,
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Month 1 bill",
                            color = p.inkMuted,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize
                        )
                        Text(
                            text = EmiCalculatorEngine.formatMoneyPaise(result.month1TotalPaise, currencySymbol),
                            color = p.inkPrimary,
                            fontSize = LedgeKitTextStyles.Title1.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                    Button(
                        onClick = {
                            if (!addedToBills) {
                                val resolvedName = billName.trim().ifBlank {
                                    when (mode) {
                                        EmiMode.STANDARD -> "EMI (${tenureMonths}m)"
                                        EmiMode.APP_CHARGE -> "App EMI (${tenureMonths}m)"
                                        EmiMode.NO_COST -> "No-Cost EMI (${tenureMonths}m)"
                                    }
                                }
                                val monthlyRupees = result.emiPaise / 100.0
                                val summaryNote = buildString {
                                    append("${mode.label} • ${tenureMonths}m")
                                    if (parsedRate > 0.0) {
                                        append(" @ ${String.format(Locale.US, "%.2f", parsedRate)}%")
                                    }
                                    append(" • Total ${EmiCalculatorEngine.formatMoneyPaise(result.grandTotalPaise, currencySymbol)}")
                                }
                                onAddToBills(resolvedName, monthlyRupees, summaryNote)
                                addedToBills = true
                            }
                        },
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (addedToBills) p.okFg else p.royalBlue,
                            contentColor = CoreColors.Grayscale00
                        ),
                        modifier = Modifier.height(56.dp)
                    ) {
                        Text(
                            text = if (addedToBills) "Added" else "+ Add to Bills",
                            fontSize = LedgeKitTextStyles.Body3.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmiLabeledInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType,
    palette: RecurringBillsPalette,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            color = palette.inkMuted,
            fontSize = LedgeKitTextStyles.Caption5.fontSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = palette.bgCard,
            border = BorderStroke(1.5.dp, palette.borderInput),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    cursorBrush = SolidColor(palette.royalBlue),
                    textStyle = TextStyle(
                        color = palette.inkPrimary,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.Normal
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        if (value.isEmpty()) {
                            Text(
                                text = placeholder,
                                color = palette.inkSubtle,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        inner()
                    }
                )
            }
        }
    }
}

@Composable
private fun EmiHeroResultCard(
    result: EmiCalculationResult,
    mode: EmiMode,
    currencySymbol: String,
    palette: RecurringBillsPalette
) {
    val headLabel = when (mode) {
        EmiMode.STANDARD -> "MONTHLY EMI (P + I)"
        EmiMode.APP_CHARGE -> "APP / CARD CHARGE"
        EmiMode.NO_COST -> "STICKER PRICE"
    }
    val headPaise = if (mode == EmiMode.STANDARD) result.emiPaise else result.enteredPaise
    val grand = result.grandTotalPaise.coerceAtLeast(1L)
    val principalFrac = (result.principalPaise.toFloat() / grand.toFloat()).coerceIn(0f, 1f)
    val interestFrac = (result.totalInterestPaise.toFloat() / grand.toFloat()).coerceIn(0f, 1f)
    val feesFrac = (result.totalFeeAndGstPaise.toFloat() / grand.toFloat()).coerceIn(0f, 1f)

    val pPct = String.format(Locale.US, "%.1f%%", principalFrac * 100f)
    val iPct = String.format(Locale.US, "%.1f%%", interestFrac * 100f)
    val fPct = String.format(Locale.US, "%.1f%%", feesFrac * 100f)
    val splitLabel = "Principal $pPct · Interest $iPct · Fee & GST $fPct"

    val extraLabel = when (mode) {
        EmiMode.NO_COST -> "Hidden extra (GST + Fee)"
        EmiMode.STANDARD -> "Extra over principal"
        EmiMode.APP_CHARGE -> "Extra over app price"
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = palette.royalBlue,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column {
                Text(
                    text = headLabel,
                    color = CoreColors.Grayscale00,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = LedgeKitLetterSpacing.Wide
                )
                Text(
                    text = EmiCalculatorEngine.formatMoneyPaise(headPaise, currencySymbol),
                    color = CoreColors.Grayscale00,
                    fontSize = LedgeKitTextStyles.Heading3.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = LedgeKitLetterSpacing.Tighter,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }

            // 3-Segment Horizontal Split Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(4.dp)),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (principalFrac > 0.001f) {
                    Box(
                        modifier = Modifier
                            .weight(principalFrac)
                            .fillMaxHeight()
                            .background(CoreColors.Grayscale00)
                    )
                }
                if (interestFrac > 0.001f) {
                    Box(
                        modifier = Modifier
                            .weight(interestFrac)
                            .fillMaxHeight()
                            .background(palette.barInterest)
                    )
                }
                if (feesFrac > 0.001f) {
                    Box(
                        modifier = Modifier
                            .weight(feesFrac)
                            .fillMaxHeight()
                            .background(CoreColors.Grayscale900)
                    )
                }
            }

            Text(
                text = splitLabel,
                color = CoreColors.Grayscale00,
                fontSize = LedgeKitTextStyles.Caption5.fontSize
            )

            HorizontalDivider(thickness = 1.dp, color = palette.heroTrack)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TOTAL AT TENURE END",
                    color = CoreColors.Grayscale00,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = EmiCalculatorEngine.formatMoneyPaise(result.grandTotalPaise, currencySymbol),
                    color = CoreColors.Grayscale00,
                    fontSize = LedgeKitTextStyles.Heading5.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }

            if (result.extraOverEnteredPaise > 0L) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CoreColors.Grayscale00,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = extraLabel,
                            color = CoreColors.Primary700,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "+${EmiCalculatorEngine.formatMoneyPaise(result.extraOverEnteredPaise, currencySymbol)}",
                            color = CoreColors.Primary700,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmiBreakdownCard(
    result: EmiCalculationResult,
    includeFeeAndGst: Boolean,
    currencySymbol: String,
    palette: RecurringBillsPalette
) {
    val rows = remember(result, includeFeeAndGst, currencySymbol) {
        buildList {
            add("Principal billed" to EmiCalculatorEngine.formatMoneyPaise(result.principalPaise, currencySymbol))
            if (result.impliedUpfrontDiscountPaise > 0L) {
                add(
                    "Implied upfront discount" to
                        "-${EmiCalculatorEngine.formatMoneyPaise(result.impliedUpfrontDiscountPaise, currencySymbol)}"
                )
            }
            add("Monthly EMI (P + I)" to EmiCalculatorEngine.formatMoneyPaise(result.emiPaise, currencySymbol))
            add("Total interest" to EmiCalculatorEngine.formatMoneyPaise(result.totalInterestPaise, currencySymbol))
            if (includeFeeAndGst) {
                add("GST on interest" to EmiCalculatorEngine.formatMoneyPaise(result.totalGstOnInterestPaise, currencySymbol))
                add("Processing fee" to EmiCalculatorEngine.formatMoneyPaise(result.feePaise, currencySymbol))
                add("GST on processing fee" to EmiCalculatorEngine.formatMoneyPaise(result.gstOnFeePaise, currencySymbol))
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = palette.bgCard,
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 2.dp,
                shape = RoundedCornerShape(24.dp),
                ambientColor = palette.inkPrimary.copy(alpha = 0.08f),
                spotColor = palette.inkPrimary.copy(alpha = 0.08f)
            )
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Breakdown",
                color = palette.inkPrimary,
                fontSize = LedgeKitTextStyles.Body3.fontSize,
                fontWeight = FontWeight.SemiBold
            )

            rows.forEach { (label, value) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label,
                        color = palette.inkMuted,
                        fontSize = LedgeKitTextStyles.Body6.fontSize
                    )
                    Text(
                        text = value,
                        color = palette.inkPrimary,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = palette.divider)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Grand total",
                    color = palette.inkPrimary,
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = EmiCalculatorEngine.formatMoneyPaise(result.grandTotalPaise, currencySymbol),
                    color = palette.royalBlueDark,
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
        }
    }
}

@Composable
private fun EmiMonthlyScheduleCard(
    result: EmiCalculationResult,
    currencySymbol: String,
    palette: RecurringBillsPalette
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = palette.bgCard,
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 2.dp,
                shape = RoundedCornerShape(24.dp),
                ambientColor = palette.inkPrimary.copy(alpha = 0.08f),
                spotColor = palette.inkPrimary.copy(alpha = 0.08f)
            )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp)
        ) {
            Text(
                text = "Monthly Statement Schedule",
                color = palette.inkPrimary,
                fontSize = LedgeKitTextStyles.Body3.fontSize,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Rounded to the nearest paisa; final month adjusts closing balance to zero.",
                color = palette.inkMuted,
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                lineHeight = LedgeKitTextStyles.Caption5.lineHeight,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
            )
            Text(
                text = "Amounts in $currencySymbol",
                color = palette.inkMuted,
                fontSize = LedgeKitTextStyles.Micro.fontSize,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(4.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                // Header Row
                ScheduleTableRow(
                    mo = "Mo",
                    interest = "Interest",
                    gst = "GST",
                    emi = "EMI Amt",
                    fee = "Fee+GST",
                    total = "Total",
                    bg = Color.Transparent,
                    moColor = palette.inkMuted,
                    interestColor = palette.inkMuted,
                    gstColor = palette.inkMuted,
                    emiColor = palette.inkMuted,
                    feeColor = palette.inkMuted,
                    totalColor = palette.inkPrimary,
                    isHeaderOrSum = true
                )

                // Month Rows
                result.rows.forEach { row ->
                    HorizontalDivider(thickness = 1.dp, color = palette.divider)
                    ScheduleTableRow(
                        mo = "M${row.month}",
                        interest = EmiCalculatorEngine.formatCellPaise(row.interestPaise),
                        gst = EmiCalculatorEngine.formatCellPaise(row.gstPaise),
                        emi = EmiCalculatorEngine.formatCellPaise(row.emiPaise),
                        fee = if (row.feePlusGstPaise > 0L) EmiCalculatorEngine.formatCellPaise(row.feePlusGstPaise) else "—",
                        total = EmiCalculatorEngine.formatCellPaise(row.totalPaise),
                        bg = Color.Transparent,
                        moColor = palette.inkMuted,
                        interestColor = palette.inkPrimary,
                        gstColor = palette.inkMuted,
                        emiColor = palette.inkPrimary,
                        feeColor = palette.inkMuted,
                        totalColor = palette.inkPrimary,
                        isHeaderOrSum = false
                    )
                }

                // Sum Row
                HorizontalDivider(thickness = 1.dp, color = palette.divider)
                ScheduleTableRow(
                    mo = "Sum",
                    interest = EmiCalculatorEngine.formatCellPaise(result.totalInterestPaise),
                    gst = EmiCalculatorEngine.formatCellPaise(result.totalGstOnInterestPaise),
                    emi = EmiCalculatorEngine.formatCellPaise(result.totalEmiSumPaise),
                    fee = EmiCalculatorEngine.formatCellPaise(result.feePaise + result.gstOnFeePaise),
                    total = EmiCalculatorEngine.formatCellPaise(result.grandTotalPaise),
                    bg = palette.pillBg,
                    moColor = palette.inkPrimary,
                    interestColor = palette.inkPrimary,
                    gstColor = palette.inkPrimary,
                    emiColor = palette.inkPrimary,
                    feeColor = palette.inkPrimary,
                    totalColor = palette.royalBlueDark,
                    isHeaderOrSum = true
                )
            }
        }
    }
}

@Composable
private fun ScheduleTableRow(
    mo: String,
    interest: String,
    gst: String,
    emi: String,
    fee: String,
    total: String,
    bg: Color,
    moColor: Color,
    interestColor: Color,
    gstColor: Color,
    emiColor: Color,
    feeColor: Color,
    totalColor: Color,
    isHeaderOrSum: Boolean
) {
    val weight = if (isHeaderOrSum) FontWeight.SemiBold else FontWeight.Normal
    val totalWeight = FontWeight.SemiBold
    val cellStyle = TextStyle(fontSize = LedgeKitTextStyles.Micro.fontSize, fontFeatureSettings = "tnum")

    Row(
        modifier = Modifier
            .background(bg)
            .padding(vertical = if (isHeaderOrSum) 8.dp else 10.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = mo,
            color = moColor,
            fontWeight = weight,
            style = cellStyle,
            modifier = Modifier.width(30.dp),
            maxLines = 1
        )
        Text(
            text = interest,
            color = interestColor,
            fontWeight = weight,
            style = cellStyle,
            textAlign = TextAlign.End,
            modifier = Modifier.width(62.dp),
            maxLines = 1
        )
        Text(
            text = gst,
            color = gstColor,
            fontWeight = weight,
            style = cellStyle,
            textAlign = TextAlign.End,
            modifier = Modifier.width(50.dp),
            maxLines = 1
        )
        Text(
            text = emi,
            color = emiColor,
            fontWeight = weight,
            style = cellStyle,
            textAlign = TextAlign.End,
            modifier = Modifier.width(68.dp),
            maxLines = 1
        )
        Text(
            text = fee,
            color = feeColor,
            fontWeight = weight,
            style = cellStyle,
            textAlign = TextAlign.End,
            modifier = Modifier.width(56.dp),
            maxLines = 1
        )
        Text(
            text = total,
            color = totalColor,
            fontWeight = totalWeight,
            style = cellStyle,
            textAlign = TextAlign.End,
            modifier = Modifier.width(72.dp),
            maxLines = 1
        )
    }
}
