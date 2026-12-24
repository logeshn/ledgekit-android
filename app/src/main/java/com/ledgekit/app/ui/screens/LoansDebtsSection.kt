package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.components.LedgeKitInputShape
import com.ledgekit.app.ui.components.ledgeKitOutlinedTextFieldColors

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Handshake
import com.ledgekit.app.ui.components.LedgeKitModalDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.BudgetEntity
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.CategorySubLimitProgress
import com.ledgekit.app.data.LoanDebtEngine
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.PersonLoanSummary
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.ui.components.LedgeKitCard
import com.ledgekit.app.data.CategoryEmojiHelper
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.formatShortDate
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.viewmodel.FinanceUiState
import com.ledgekit.app.ui.components.ledgeKitOutlinedButtonColors
import com.ledgekit.app.ui.components.ledgeKitPrimaryButtonColors
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape

@Composable
internal fun LoansDebtsOverviewSection(
    state: FinanceUiState,
    onRecordSettlement: (TransactionEntity) -> Unit
) {
    val cs = LedgeKitDesign.colors
    val overview = remember(state.transactions, state.categories) {
        LoanDebtEngine.compute(state.transactions, state.categories)
    }
    var showSettled by remember { mutableStateOf(false) }
    var repayTarget by remember { mutableStateOf<PersonLoanSummary?>(null) }

    val visiblePeople = remember(overview.people, showSettled) {
        if (showSettled) overview.people else overview.people.filter { !it.isSettled }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Default.Handshake,
                    contentDescription = null,
                    tint = TactileVelocityTokens.royalBlueCta,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    "People Loans & Debts",
                    color = cs.textPrimary,
                    fontSize = LedgeKitTextStyles.Title2.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (overview.settledCount > 0) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (showSettled) cs.surfaceInverted else cs.surfaceSecondary,
                    modifier = Modifier.clickable { showSettled = !showSettled }
                ) {
                    Text(
                        text = if (showSettled) "Hide Settled" else "Show Settled (${overview.settledCount})",
                        color = if (showSettled) cs.textInverted else cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Summary Row: Owed to you vs You owe
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = TactileVelocityTokens.pastelGreenBg(),
                border = BorderStroke(1.dp, LedgeKitDesign.colors.borderSuccess.copy(alpha = 0.25f)),
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "Owed to You",
                        color = TactileVelocityTokens.pastelGreenText(),
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        formatINR(Money.fromPaise(overview.totalTheyOweYouPaise), state.totalBalanceCurrencySymbol),
                        color = LedgeKitDesign.colors.textSuccess,
                        fontSize = LedgeKitTextStyles.Body3.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = LedgeKitDesign.colors.surfaceErrorSubtle,
                border = BorderStroke(1.dp, LedgeKitDesign.colors.borderError.copy(alpha = 0.25f)),
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "You Owe",
                        color = LedgeKitDesign.colors.textError,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        formatINR(Money.fromPaise(overview.totalYouOweThemPaise), state.totalBalanceCurrencySymbol),
                        color = LedgeKitDesign.colors.textError,
                        fontSize = LedgeKitTextStyles.Body3.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (visiblePeople.isEmpty()) {
            LedgeKitCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (overview.people.isEmpty()) {
                        "No people-based loans yet. Mark a transaction as Lent or Borrowed (or import Cashew loans) to track balances here."
                    } else {
                        "All ${overview.settledCount} loan accounts are settled!"
                    },
                    color = cs.textSecondary,
                    fontSize = LedgeKitTextStyles.Body6.fontSize
                )
            }
        } else {
            visiblePeople.forEach { person ->
                PersonLoanCard(
                    person = person,
                    currencySymbol = state.totalBalanceCurrencySymbol,
                    onRepayClick = { repayTarget = person }
                )
            }
        }
    }

    repayTarget?.let { target ->
        val defaultWalletId = state.selectedWalletId ?: state.wallets.firstOrNull()?.id ?: 1L
        val defaultCategoryId = target.transactions.firstOrNull()?.categoryId
            ?: state.categories.firstOrNull()?.id
            ?: 1L
        LoanRepaymentDialog(
            person = target,
            currencySymbol = state.totalBalanceCurrencySymbol,
            onDismiss = { repayTarget = null },
            onConfirm = { amountPaise, note ->
                val tx = LoanDebtEngine.buildSettlementTransaction(
                    summary = target,
                    repaymentPaise = amountPaise,
                    walletId = defaultWalletId,
                    categoryId = defaultCategoryId,
                    note = note
                )
                onRecordSettlement(tx)
                repayTarget = null
            }
        )
    }
}

@Composable
private fun PersonLoanCard(
    person: PersonLoanSummary,
    currencySymbol: String,
    onRepayClick: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    val statusColor = when {
        person.isSettled -> LedgeKitDesign.colors.textSecondary
        person.theyOweYou -> LedgeKitDesign.colors.textSuccess
        else -> LedgeKitDesign.colors.textError
    }
    val statusLabel = when {
        person.isSettled -> "Settled"
        person.theyOweYou -> "Owes you"
        else -> "You owe"
    }

    LedgeKitCard(modifier = Modifier.fillMaxWidth().animateContentSize()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = person.displayName,
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${person.transactionCount} entries • Last ${formatShortDate(person.lastDateMillis)}",
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Micro.fontSize
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatINR(Money.fromPaise(person.absNetBalancePaise), currencySymbol),
                        color = statusColor,
                        fontSize = LedgeKitTextStyles.Body3.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = statusLabel,
                        color = statusColor,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            if (!person.isSettled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onRepayClick,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ledgeKitOutlinedButtonColors()
                    ) {
                        Text("Record Payment", fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = onRepayClick,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ledgeKitPrimaryButtonColors()
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Settle", fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun LoanRepaymentDialog(
    person: PersonLoanSummary,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onConfirm: (Long, String) -> Unit
) {
    val fullMajor = Money.fromPaise(person.absNetBalancePaise)
    var amountText by remember(person.personKey) {
        mutableStateOf(
            if (person.absNetBalancePaise % 100L == 0L) (person.absNetBalancePaise / 100L).toString()
            else String.format(java.util.Locale.US, "%.2f", fullMajor)
        )
    }
    var noteText by remember(person.personKey) { mutableStateOf("") }

    LedgeKitModalDialog(
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (person.theyOweYou) "Payment from ${person.displayName}"
                else "Repay ${person.displayName}",
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Outstanding balance: ${formatINR(fullMajor, currencySymbol)}. Enter a partial amount or keep the full balance to mark settled.",
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    color = LedgeKitDesign.colors.textSecondary
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Amount ($currencySymbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = LedgeKitInputShape,
                    colors = ledgeKitOutlinedTextFieldColors()
                )
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = LedgeKitInputShape,
                    colors = ledgeKitOutlinedTextFieldColors()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val paise = amountText.toDoubleOrNull()?.let { Money.toPaise(it) } ?: 0L
                    if (paise > 0L) onConfirm(paise, noteText)
                },
                colors = ledgeKitPrimaryButtonColors(),
                shape = LedgeKitButtonShape
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel") }
        }
    )
}

@Composable
internal fun BudgetSubLimitsSection(
    subLimitProgress: List<CategorySubLimitProgress>,
    currencySymbol: String,
    onAddSubLimitClick: () -> Unit,
    onRemoveSubLimit: (Long) -> Unit
) {
    val cs = LedgeKitDesign.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (subLimitProgress.isEmpty()) "Category Sub-Limits" else "Category Sub-Limits (${subLimitProgress.size})",
                color = cs.textSecondary,
                fontSize = LedgeKitTextStyles.Micro.fontSize,
                fontWeight = FontWeight.SemiBold
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = cs.surfaceSecondary,
                modifier = Modifier.clickable { onAddSubLimitClick() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(13.dp), tint = cs.textPrimary)
                    Text("Sub-Limit", fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold, color = cs.textPrimary)
                }
            }
        }

        subLimitProgress.forEach { item ->
            val barColor = if (item.isOver) LedgeKitDesign.colors.textError else TactileVelocityTokens.royalBlueCta
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = cs.surfaceSecondary.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CategoryIconBadge(
                                iconKey = null,
                                fallbackEmoji = item.categoryEmoji,
                                categoryName = item.categoryName,
                                size = 18.dp,
                                emojiFontSize = LedgeKitTextStyles.Body6.fontSize
                            )
                            Text(
                                text = item.categoryName,
                                color = cs.textPrimary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "${formatINR(Money.fromPaise(item.spentPaise), currencySymbol)} / ${formatINR(Money.fromPaise(item.subLimit.limitPaise), currencySymbol)}",
                            color = if (item.isOver) cs.textError else cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        IconButton(
                            onClick = { onRemoveSubLimit(item.subLimit.categoryId) },
                            modifier = Modifier.size(22.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Remove sub-limit",
                                tint = cs.textTertiary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { item.ratio },
                        color = barColor,
                        trackColor = cs.borderPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                }
            }
        }
    }
}

@Composable
internal fun AddBudgetSubLimitDialog(
    budget: BudgetEntity,
    categories: List<CategoryEntity>,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (Long, Long) -> Unit
) {
    val expenseParents = remember(categories) {
        categories.filter { !it.isIncome && it.parentCategoryId == null }.sortedBy { it.name.lowercase() }
    }
    var selectedCatId by remember(expenseParents) { mutableStateOf(expenseParents.firstOrNull()?.id) }
    var limitText by remember { mutableStateOf("") }

    LedgeKitModalDialog(
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        onDismissRequest = onDismiss,
        title = { Text("Add Category Sub-Limit", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Set a monthly spending cap for a specific category inside \"${budget.name}\".",
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    color = LedgeKitDesign.colors.textSecondary
                )
                OutlinedTextField(
                    value = limitText,
                    onValueChange = { limitText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Category Limit ($currencySymbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = LedgeKitInputShape,
                    colors = ledgeKitOutlinedTextFieldColors()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(expenseParents, key = { "subcat_${it.id}" }) { cat ->
                        val isSel = selectedCatId == cat.id
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSel) TactileVelocityTokens.royalBlueCta.copy(alpha = 0.14f) else LedgeKitDesign.colors.surfaceSecondary,
                            border = BorderStroke(
                                1.dp,
                                if (isSel) TactileVelocityTokens.royalBlueCta else LedgeKitDesign.colors.borderPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedCatId = cat.id }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CategoryIconBadge(
                                    iconKey = cat.iconKey,
                                    fallbackEmoji = CategoryEmojiHelper.emojiFor(cat),
                                    categoryName = cat.name,
                                    isIncome = cat.isIncome,
                                    size = 20.dp,
                                    emojiFontSize = LedgeKitTextStyles.Body6.fontSize
                                )
                                Text(
                                    text = cat.name,
                                    color = LedgeKitDesign.colors.textPrimary,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val catId = selectedCatId ?: return@Button
                    val paise = limitText.toDoubleOrNull()?.let { Money.toPaise(it) } ?: 0L
                    if (paise > 0L) onSave(catId, paise)
                },
                colors = ledgeKitPrimaryButtonColors(),
                shape = LedgeKitButtonShape
            ) {
                Text("Save Sub-Limit")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel") }
        }
    )
}
