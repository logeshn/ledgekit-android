package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.theme.CoreColors

import com.ledgekit.app.ui.theme.LedgeKitLetterSpacing
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.BillCycle
import com.ledgekit.app.data.BillTag
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.RecurringBill
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.LedgeKitDatePickerDialog
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AddOrEditBillSheet(
    initialBill: RecurringBill?,
    wallets: List<WalletEntity>,
    defaultWalletId: Long,
    defaultCategoryId: Long,
    onDismiss: () -> Unit,
    onSave: (RecurringBill) -> Unit,
    onDelete: (String) -> Unit
) {
    val context = LocalContext.current
    val p = rememberRecurringBillsPalette()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEdit = initialBill != null

    var name by remember { mutableStateOf(initialBill?.name ?: "") }
    var amountText by remember {
        mutableStateOf(
            initialBill?.amount?.let { if (it > 0) String.format(Locale.US, "%.0f", it) else "" } ?: ""
        )
    }
    var cycle by remember { mutableStateOf(initialBill?.cycle ?: BillCycle.MONTHLY) }
    var tag by remember { mutableStateOf(initialBill?.tag ?: BillTag.EMI) }
    var nextDueMillis by remember { mutableLongStateOf(initialBill?.nextDueMillis ?: System.currentTimeMillis()) }
    var showDueDatePicker by remember { mutableStateOf(false) }
    var remindDays by remember { mutableIntStateOf(initialBill?.remindDaysBefore ?: 2) }
    var autoLog by remember { mutableStateOf(initialBill?.autoLogToLedger ?: false) }
    var isActive by remember { mutableStateOf(initialBill?.isActive ?: true) }
    var walletId by remember { mutableLongStateOf(initialBill?.walletId ?: defaultWalletId) }
    var note by remember { mutableStateOf(initialBill?.note ?: "") }
    var errorMessage by remember { mutableStateOf("") }

    val dialogSym = wallets.firstOrNull { it.id == walletId }?.currencySymbol?.ifBlank { null } ?: "₹"
    val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
    val monthlyEqLabel = remember(parsedAmount, cycle, dialogSym) {
        if (parsedAmount <= 0.0) {
            "Enter bill amount"
        } else if (cycle == BillCycle.MONTHLY) {
            "${formatINR(parsedAmount, dialogSym)} every month"
        } else {
            val monthly = (parsedAmount * cycle.monthlyFactor).roundToLong().toDouble()
            "≈ ${formatINR(monthly, dialogSym)} / month"
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = p.bgPage,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .size(width = 38.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(p.dragHandle)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isEdit) "Edit Recurring Bill" else "Add Recurring Bill",
                    color = p.inkPrimary,
                    fontSize = LedgeKitTextStyles.Title1.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = LedgeKitLetterSpacing.Snug
                )
                Surface(
                    shape = CircleShape,
                    color = p.pillBg,
                    modifier = Modifier
                        .size(44.dp)
                        .clickable { onDismiss() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = p.inkMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Scrollable Cards
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Card 1: Tag Icon + Amount + Monthly Pill + Wrapping Tag Chips + Bill Name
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
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(p.royalBlueTint),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = billTagVectorIcon(tag),
                                contentDescription = tag.label,
                                tint = p.royalBlueDark,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        // Large Amount Input
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = dialogSym,
                                color = p.inkSubtle,
                                fontSize = LedgeKitTextStyles.Heading3.fontSize,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                BasicTextField(
                                    value = amountText,
                                    onValueChange = {
                                        amountText = it.filter { ch -> ch.isDigit() || ch == '.' }
                                        errorMessage = ""
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    cursorBrush = SolidColor(p.royalBlue),
                                    textStyle = TextStyle(
                                        color = p.inkPrimary,
                                        fontSize = LedgeKitTextStyles.Heading2.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = LedgeKitLetterSpacing.Tighter,
                                        textAlign = TextAlign.Center,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    modifier = Modifier.widthIn(min = 120.dp, max = 200.dp),
                                    decorationBox = { inner ->
                                        Box(contentAlignment = Alignment.Center) {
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
                                Box(
                                    modifier = Modifier
                                        .width(200.dp)
                                        .height(1.5.dp)
                                        .background(p.borderInput)
                                )
                            }
                        }

                        // Monthly Equivalent Pill
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = p.royalBlueTint
                        ) {
                            Text(
                                text = monthlyEqLabel,
                                color = p.royalBlueDark,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }

                        // Wrapping Tag Chips
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BillTag.entries.forEach { t ->
                                val selected = tag == t
                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = if (selected) p.royalBlueTint else p.pillBg,
                                    border = BorderStroke(
                                        1.5.dp,
                                        if (selected) p.royalBlue else p.pillBg
                                    ),
                                    modifier = Modifier
                                        .height(44.dp)
                                        .clickable {
                                            val wasPresetName = name.isBlank() || BillTag.entries.any { it.label == name }
                                            tag = t
                                            if (wasPresetName) name = t.label
                                            errorMessage = ""
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 10.dp, end = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = billTagVectorIcon(t),
                                            contentDescription = null,
                                            tint = if (selected) p.royalBlueDark else p.inkPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = t.label,
                                            color = if (selected) p.royalBlueDark else p.inkPrimary,
                                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        // Bill Name Field
                        PrototypeOutlinedInput(
                            value = name,
                            onValueChange = {
                                name = it
                                errorMessage = ""
                            },
                            placeholder = "Bill name (e.g., Home Rent, Netflix)",
                            palette = p
                        )
                    }
                }

                // Card 2: Billing Cycle + Next Due Date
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
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "BILLING CYCLE",
                            color = p.inkMuted,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = LedgeKitLetterSpacing.Wide
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BillCycle.entries.forEach { c ->
                                val selected = cycle == c
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(if (selected) p.royalBlue else p.pillBg)
                                        .clickable { cycle = c },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = c.label,
                                        color = if (selected) CoreColors.Grayscale00 else p.inkPrimary,
                                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (showDueDatePicker) {
                            LedgeKitDatePickerDialog(
                                initialMillis = nextDueMillis,
                                title = "Select Next Due Date",
                                onSelectDate = { y, m1, d ->
                                    val zone = ZoneId.systemDefault()
                                    nextDueMillis = LocalDate.of(y, m1, d)
                                        .atTime(9, 0)
                                        .atZone(zone)
                                        .toInstant()
                                        .toEpochMilli()
                                    showDueDatePicker = false
                                },
                                onDismiss = { showDueDatePicker = false }
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = p.bgCard,
                            border = BorderStroke(1.5.dp, p.borderInput),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .clickable { showDueDatePicker = true }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Next due date",
                                    color = p.inkMuted,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize
                                )
                                Text(
                                    text = DateTimeFormatters.formatDayMonthYear(nextDueMillis),
                                    color = p.inkPrimary,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Card 3: Pay From Wallet + Due Alert Lead Time + Switches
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
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (wallets.isNotEmpty()) {
                            Text(
                                text = "PAY FROM WALLET",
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
                                wallets.forEach { w ->
                                    val selected = walletId == w.id
                                    Surface(
                                        shape = RoundedCornerShape(24.dp),
                                        color = if (selected) p.royalBlueTint else p.pillBg,
                                        border = BorderStroke(
                                            1.5.dp,
                                            if (selected) p.royalBlue else p.pillBg
                                        ),
                                        modifier = Modifier
                                            .height(44.dp)
                                            .clickable { walletId = w.id }
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = w.name,
                                                color = if (selected) p.royalBlueDark else p.inkPrimary,
                                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Text(
                            text = "DUE ALERT LEAD TIME",
                            color = p.inkMuted,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = LedgeKitLetterSpacing.Wide
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0, 1, 2, 3, 5).forEach { d ->
                                val selected = remindDays == d
                                Box(
                                    modifier = Modifier
                                        .weight(if (d == 0) 1.6f else 1f)
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(if (selected) p.royalBlue else p.pillBg)
                                        .clickable { remindDays = d },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (d == 0) "Same day" else "${d}d",
                                        color = if (selected) CoreColors.Grayscale00 else p.inkPrimary,
                                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        HorizontalDivider(thickness = 1.dp, color = p.divider)

                        // Auto-log switch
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
                                    text = "Auto-log on due date",
                                    color = p.inkPrimary,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Automatically adds expense to ledger when due",
                                    color = p.inkMuted,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize
                                )
                            }
                            PrototypePillSwitch(
                                checked = autoLog,
                                onCheckedChange = { autoLog = it },
                                palette = p
                            )
                        }

                        // Bill active switch (edit mode only)
                        if (isEdit) {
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
                                        text = "Bill active",
                                        color = p.inkPrimary,
                                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Pause reminders without deleting this bill",
                                        color = p.inkMuted,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize
                                    )
                                }
                                PrototypePillSwitch(
                                    checked = isActive,
                                    onCheckedChange = { isActive = it },
                                    palette = p
                                )
                            }
                        }
                    }
                }

                // Card 4: Note (optional)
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
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "NOTE (OPTIONAL)",
                            color = p.inkMuted,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = LedgeKitLetterSpacing.Wide
                        )
                        PrototypeOutlinedInput(
                            value = note,
                            onValueChange = { note = it },
                            placeholder = "Consumer ID, UPI autopay note…",
                            palette = p
                        )
                    }
                }
            }

            // Inline validation error banner
            if (errorMessage.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = p.toastBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = errorMessage,
                        color = p.toastFg,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }

            // Sticky Footer CTA Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(p.bgPage)
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = if (isEdit) p.dangerBg else p.pillBg,
                    modifier = Modifier
                        .height(56.dp)
                        .clickable {
                            if (initialBill != null) {
                                onDelete(initialBill.id)
                            } else {
                                onDismiss()
                            }
                        }
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 22.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isEdit) "Delete" else "Cancel",
                            color = if (isEdit) p.dangerFg else p.inkMuted,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Button(
                    onClick = {
                        val amt = amountText.toDoubleOrNull() ?: 0.0
                        if (name.isBlank() || !Money.isValidAmount(amt)) {
                            errorMessage = "Enter a bill name and valid amount"
                            return@Button
                        }
                        onSave(
                            (initialBill ?: RecurringBill(
                                name = name.trim(),
                                amount = amt,
                                nextDueMillis = nextDueMillis
                            )).copy(
                                name = name.trim(),
                                amount = amt,
                                cycle = cycle,
                                tag = tag,
                                nextDueMillis = nextDueMillis,
                                remindDaysBefore = remindDays,
                                autoLogToLedger = autoLog,
                                walletId = walletId,
                                categoryId = initialBill?.categoryId ?: defaultCategoryId,
                                note = note.trim(),
                                isActive = isActive
                            )
                        )
                    },
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = p.royalBlue,
                        contentColor = CoreColors.Grayscale00
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isEdit) "Update Bill" else "Save Bill",
                        fontSize = LedgeKitTextStyles.Body3.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun PrototypeOutlinedInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    palette: RecurringBillsPalette
) {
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
