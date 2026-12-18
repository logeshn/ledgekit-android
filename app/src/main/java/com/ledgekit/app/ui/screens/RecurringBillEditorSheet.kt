package com.ledgekit.app.ui.screens

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.BillCycle
import com.ledgekit.app.data.BillTag
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.RecurringBill
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.LedgeKitDesign
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToLong

private fun billTagIconKey(tag: BillTag): String = when (tag) {
    BillTag.EMI -> "pack:emi_calendar"
    BillTag.RENT -> "pack:rent"
    BillTag.BROADBAND -> "pack:wifi_router"
    BillTag.OTT -> "pack:ott_streaming"
    BillTag.MOBILE -> "pack:mobile_recharge"
    BillTag.ELECTRICITY -> "pack:electricity"
    BillTag.INSURANCE -> "pack:insurance"
    BillTag.OTHER -> "pack:bills"
}

@OptIn(ExperimentalMaterial3Api::class)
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
    val cs = LedgeKitDesign.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember { mutableStateOf(initialBill?.name ?: "") }
    var amountText by remember {
        mutableStateOf(
            initialBill?.amount?.let { if (it > 0) String.format(Locale.US, "%.0f", it) else "" } ?: ""
        )
    }
    var cycle by remember { mutableStateOf(initialBill?.cycle ?: BillCycle.MONTHLY) }
    var tag by remember { mutableStateOf(initialBill?.tag ?: BillTag.EMI) }
    var nextDueMillis by remember { mutableLongStateOf(initialBill?.nextDueMillis ?: System.currentTimeMillis()) }
    var remindDays by remember { mutableIntStateOf(initialBill?.remindDaysBefore ?: 2) }
    var autoLog by remember { mutableStateOf(initialBill?.autoLogToLedger ?: false) }
    var isActive by remember { mutableStateOf(initialBill?.isActive ?: true) }
    var walletId by remember { mutableLongStateOf(initialBill?.walletId ?: defaultWalletId) }
    var note by remember { mutableStateOf(initialBill?.note ?: "") }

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
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = cs.background,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .size(width = 38.dp, height = 4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(cs.borderPrimary)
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
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (initialBill == null) "Add Recurring Bill" else "Edit Recurring Bill",
                    color = cs.textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cs.surfaceSecondary,
                    modifier = Modifier.size(36.dp)
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = cs.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Scrollable Cards
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Card 1: Hero 3D Icon + Amount + Preset Pills + Bill Name
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = cs.surfacePrimary,
                    border = BorderStroke(1.dp, cs.borderPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(cs.surfaceSecondary),
                                contentAlignment = Alignment.Center
                            ) {
                                CategoryIconBadge(
                                    iconKey = billTagIconKey(tag),
                                    fallbackEmoji = tag.emoji,
                                    size = 42.dp,
                                    emojiFontSize = 24.sp,
                                    categoryName = tag.label
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = dialogSym,
                                    color = cs.textSecondary,
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                BasicTextField(
                                    value = amountText,
                                    onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    cursorBrush = SolidColor(TactileVelocityTokens.royalBlueCta),
                                    textStyle = TextStyle(
                                        color = cs.textPrimary,
                                        fontSize = 36.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    modifier = Modifier.widthIn(min = 96.dp, max = 210.dp),
                                    decorationBox = { inner ->
                                        Box(contentAlignment = Alignment.Center) {
                                            if (amountText.isEmpty()) {
                                                Text(
                                                    text = "0",
                                                    color = cs.borderPrimary,
                                                    fontSize = 36.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            inner()
                                        }
                                    }
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = TactileVelocityTokens.pastelBlueBg()
                            ) {
                                Text(
                                    text = monthlyEqLabel,
                                    color = TactileVelocityTokens.pastelBlueText(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // 3D Icon Preset Pills
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BillTag.entries.forEach { t ->
                                val sel = tag == t
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (sel) TactileVelocityTokens.royalBlueCta else cs.surfaceSecondary,
                                    modifier = Modifier.clickable {
                                        val wasPresetName = name.isBlank() || BillTag.entries.any { it.label == name }
                                        tag = t
                                        if (wasPresetName) name = t.label
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (sel) Color.White.copy(alpha = 0.92f) else cs.surfacePrimary),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CategoryIconBadge(
                                                iconKey = billTagIconKey(t),
                                                fallbackEmoji = t.emoji,
                                                size = 20.dp,
                                                emojiFontSize = 13.sp,
                                                categoryName = t.label
                                            )
                                        }
                                        Text(
                                            text = t.label,
                                            color = if (sel) Color.White else cs.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            placeholder = { Text("Bill name (e.g., Home Rent, Netflix)", color = cs.textTertiary, fontSize = 14.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = cs.surfacePrimary,
                                unfocusedContainerColor = cs.surfaceSecondary,
                                focusedBorderColor = TactileVelocityTokens.royalBlueCta,
                                unfocusedBorderColor = Color.Transparent,
                                cursorColor = TactileVelocityTokens.royalBlueCta
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Card 2: Schedule (4-way Segmented Billing Cycle + Next Due Date)
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = cs.surfacePrimary,
                    border = BorderStroke(1.dp, cs.borderPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Billing cycle",
                            color = cs.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = cs.surfaceSecondary,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                BillCycle.entries.forEach { c ->
                                    val sel = cycle == c
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (sel) cs.surfacePrimary else Color.Transparent,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { cycle = c }
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = c.label,
                                                color = if (sel) TactileVelocityTokens.pastelBlueText() else cs.textSecondary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = cs.surfaceSecondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val zone = ZoneId.systemDefault()
                                    val current = Instant.ofEpochMilli(nextDueMillis).atZone(zone).toLocalDate()
                                    DatePickerDialog(
                                        context,
                                        { _, y, m, d ->
                                            nextDueMillis = LocalDate.of(y, m + 1, d)
                                                .atTime(9, 0)
                                                .atZone(zone)
                                                .toInstant()
                                                .toEpochMilli()
                                        },
                                        current.year,
                                        current.monthValue - 1,
                                        current.dayOfMonth
                                    ).show()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CalendarMonth,
                                        contentDescription = null,
                                        tint = cs.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text("Next due date", color = cs.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                }
                                Text(
                                    text = DateTimeFormatters.formatDayMonthYear(nextDueMillis),
                                    color = cs.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Card 3: Wallet + Stacked 5-Column Lead Time + Auto-Log & Active Switches
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = cs.surfacePrimary,
                    border = BorderStroke(1.dp, cs.borderPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (wallets.isNotEmpty()) {
                            Text(
                                text = "Pay from wallet",
                                color = cs.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                wallets.forEach { w ->
                                    val sel = walletId == w.id
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (sel) TactileVelocityTokens.pastelBlueBg() else cs.surfaceSecondary,
                                        modifier = Modifier.clickable { walletId = w.id }
                                    ) {
                                        Text(
                                            text = w.name,
                                            color = if (sel) TactileVelocityTokens.pastelBlueText() else cs.textSecondary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = "Due alert lead time",
                            color = cs.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0, 1, 2, 3, 5).forEach { d ->
                                val sel = remindDays == d
                                Surface(
                                    shape = RoundedCornerShape(11.dp),
                                    color = if (sel) TactileVelocityTokens.royalBlueCta else cs.surfaceSecondary,
                                    modifier = Modifier
                                        .weight(if (d == 0) 1.45f else 1f)
                                        .clickable { remindDays = d }
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 9.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (d == 0) "Same day" else "${d}d",
                                            color = if (sel) Color.White else cs.textSecondary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-log on due date",
                                    color = cs.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Automatically adds expense to ledger when due",
                                    color = cs.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            Switch(
                                checked = autoLog,
                                onCheckedChange = { autoLog = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = TactileVelocityTokens.royalBlueCta
                                )
                            )
                        }

                        if (initialBill != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Bill active",
                                        color = cs.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Pause reminders without deleting this bill",
                                        color = cs.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                Switch(
                                    checked = isActive,
                                    onCheckedChange = { isActive = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = TactileVelocityTokens.royalBlueCta
                                    )
                                )
                            }
                        }
                    }
                }

                // Card 4: Note (optional)
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = cs.surfacePrimary,
                    border = BorderStroke(1.dp, cs.borderPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Note (optional)",
                            color = cs.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it },
                            placeholder = { Text("Consumer ID, UPI autopay note…", color = cs.textTertiary, fontSize = 14.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = cs.surfacePrimary,
                                unfocusedContainerColor = cs.surfaceSecondary,
                                focusedBorderColor = TactileVelocityTokens.royalBlueCta,
                                unfocusedBorderColor = Color.Transparent,
                                cursorColor = TactileVelocityTokens.royalBlueCta
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Sticky Footer CTA Bar
            HorizontalDivider(color = cs.borderPrimary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(cs.surfacePrimary)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (initialBill != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cs.textError.copy(alpha = 0.12f),
                        modifier = Modifier
                            .height(48.dp)
                            .clickable { onDelete(initialBill.id) }
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Delete",
                                color = cs.textError,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cs.surfaceSecondary,
                        modifier = Modifier
                            .height(48.dp)
                            .clickable { onDismiss() }
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Cancel",
                                color = cs.textSecondary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        val amt = amountText.toDoubleOrNull() ?: 0.0
                        if (name.isBlank() || !Money.isValidAmount(amt)) {
                            Toast.makeText(context, "Enter a bill name and valid amount", Toast.LENGTH_SHORT).show()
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
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TactileVelocityTokens.royalBlueCta,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text(
                        text = if (initialBill == null) "Save Bill" else "Update Bill",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
