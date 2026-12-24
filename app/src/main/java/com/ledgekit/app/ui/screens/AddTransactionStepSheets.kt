package com.ledgekit.app.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.ledgekit.app.data.AmountInputHelper
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.TxType
import com.ledgekit.app.ui.theme.D3Colors
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.viewmodel.FinanceUiState
import java.util.Locale
import com.ledgekit.app.data.CategoryEmojiHelper
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape

internal data class TitleSuggestion(
    val title: String,
    val categoryId: Long,
    val count: Int,
    val sampleNote: String
)

internal enum class CashewAddStep {
    ENTER_TITLE,
    SELECT_CATEGORY,
    ENTER_AMOUNT,
    FULL_FORM
}

@Composable
internal fun AddTransactionReceiptPreviewDialog(
    isLoading: Boolean,
    bitmap: Bitmap?,
    onDismiss: () -> Unit
) {
    val sheetCs = LedgeKitDesign.colors
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = sheetCs.surfacePrimary,
            border = BorderStroke(1.dp, sheetCs.borderPrimary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Receipt Preview",
                        color = sheetCs.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = LedgeKitTextStyles.Body6.fontSize
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = sheetCs.textSecondary)
                    }
                }
                if (isLoading) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else {
                    bitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Attached receipt photo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 420.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun AddTransactionStepSheetsOverlay(
    step: CashewAddStep,
    onStepChange: (CashewAddStep) -> Unit,
    state: FinanceUiState,
    txType: String,
    title: String,
    onTitleChange: (String) -> Unit,
    filteredTitleSuggestions: List<TitleSuggestion>,
    categoryById: Map<Long, CategoryEntity>,
    parentCats: List<CategoryEntity>,
    filteredCats: List<CategoryEntity>,
    selectedCategoryId: Long,
    categorySelected: Boolean,
    onPickCategory: (categoryId: Long, manual: Boolean) -> Unit,
    onConfirmCategorySelected: () -> Unit,
    categorySearch: String,
    onCategorySearchChange: (String) -> Unit,
    amountText: String,
    onAmountTextChange: (String) -> Unit,
    amtVal: Double,
    activeCurrencySymbol: String,
    fromWalletId: Long,
    onFromWalletChange: (Long) -> Unit,
    onOpenDatePicker: () -> Unit
) {
    val sheetCs = LedgeKitDesign.colors
    val sheetDark = sheetCs.surfacePrimary
    val cardDark = sheetCs.surfaceSecondary
    val fieldDark = sheetCs.surfaceSecondary
    val pillAccent = CoreColors.Grayscale300
    val pillAccentText = CoreColors.Grayscale900

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CoreColors.Grayscale1000.copy(alpha = 0.58f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onStepChange(CashewAddStep.FULL_FORM) },
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = sheetDark,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
        ) {
            when (step) {
                CashewAddStep.ENTER_TITLE -> {
                    val focusRequester = remember { FocusRequester() }
                    LaunchedEffect(Unit) {
                        runCatching { focusRequester.requestFocus() }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Enter Title",
                                color = sheetCs.textPrimary,
                                fontSize = LedgeKitTextStyles.Heading5.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            IconButton(onClick = onOpenDatePicker) {
                                Icon(
                                    Icons.Default.CalendarMonth,
                                    contentDescription = "Pick Date",
                                    tint = sheetCs.textSecondary
                                )
                            }
                        }

                        OutlinedTextField(
                            value = title,
                            onValueChange = onTitleChange,
                            placeholder = { Text("Title", color = sheetCs.textTertiary) },
                            singleLine = true,
                            trailingIcon = {
                                if (title.isNotEmpty()) {
                                    IconButton(onClick = { onTitleChange("") }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear", tint = sheetCs.textSecondary)
                                    }
                                } else {
                                    Text("T", color = sheetCs.textSecondary, fontWeight = FontWeight.SemiBold, fontSize = LedgeKitTextStyles.Body3.fontSize)
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(
                                onNext = {
                                    onStepChange(
                                        if (txType == TxType.TRANSFER || categorySelected) CashewAddStep.ENTER_AMOUNT
                                        else CashewAddStep.SELECT_CATEGORY
                                    )
                                }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = fieldDark,
                                unfocusedContainerColor = fieldDark,
                                focusedBorderColor = pillAccent,
                                unfocusedBorderColor = Color.Transparent,
                                focusedTextColor = sheetCs.textPrimary,
                                unfocusedTextColor = sheetCs.textPrimary
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                        )

                        if (filteredTitleSuggestions.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(filteredTitleSuggestions, key = { "s1_${it.title}" }) { sug ->
                                    val catName = categoryById[sug.categoryId]?.name.orEmpty()
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = cardDark,
                                        border = BorderStroke(1.dp, sheetCs.borderPrimary),
                                        modifier = Modifier.clickable {
                                            onTitleChange(sug.title)
                                            onPickCategory(sug.categoryId, true)
                                            onStepChange(CashewAddStep.ENTER_AMOUNT)
                                        }
                                    ) {
                                        Text(
                                            text = if (catName.isNotBlank()) "${sug.title} • $catName" else sug.title,
                                            color = sheetCs.textPrimary,
                                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                        }

                        val nextLabel = when {
                            txType == TxType.TRANSFER -> "Enter Amount"
                            categorySelected -> "Next • ${state.categoryDisplayName(selectedCategoryId)}"
                            else -> "Select Category"
                        }
                        Button(
                            onClick = {
                                onStepChange(
                                    if (txType == TxType.TRANSFER || categorySelected) CashewAddStep.ENTER_AMOUNT
                                    else CashewAddStep.SELECT_CATEGORY
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = pillAccent,
                                contentColor = pillAccentText
                            ),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                        ) {
                            Text(
                                nextLabel,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                CashewAddStep.SELECT_CATEGORY -> {
                    val searchQ = categorySearch.trim()
                    val matchingParents = remember(parentCats, filteredCats, searchQ) {
                        if (searchQ.isBlank()) parentCats
                        else parentCats.filter { p ->
                            Money.relaxedSearchMatches(searchQ, p.name) ||
                                filteredCats.any { it.parentCategoryId == p.id && Money.relaxedSearchMatches(searchQ, p.name, it.name) }
                        }
                    }
                    val matchingSubs = remember(filteredCats, categoryById, searchQ) {
                        if (searchQ.isBlank()) emptyList()
                        else filteredCats.filter { sc ->
                            val pName = sc.parentCategoryId?.let { categoryById[it]?.name }.orEmpty()
                            sc.parentCategoryId != null && Money.relaxedSearchMatches(searchQ, pName, sc.name)
                        }
                    }
                    val activeParentId = categoryById[selectedCategoryId]?.parentCategoryId ?: selectedCategoryId
                    val activeParentName = categoryById[activeParentId]?.name.orEmpty()
                    val subCats = remember(filteredCats, activeParentId) {
                        filteredCats.filter { it.parentCategoryId == activeParentId }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 520.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Select Category", color = sheetCs.textPrimary, fontSize = LedgeKitTextStyles.Heading5.fontSize, fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = {
                                onStepChange(if (amtVal <= 0.0) CashewAddStep.ENTER_AMOUNT else CashewAddStep.FULL_FORM)
                            }, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) {
                                Text("Done", color = pillAccent, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        OutlinedTextField(
                            value = categorySearch,
                            onValueChange = onCategorySearchChange,
                            placeholder = { Text("Search category or subcategory", color = sheetCs.textTertiary) },
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = sheetCs.textTertiary) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = fieldDark,
                                unfocusedContainerColor = fieldDark,
                                focusedBorderColor = pillAccent,
                                unfocusedBorderColor = Color.Transparent,
                                focusedTextColor = sheetCs.textPrimary,
                                unfocusedTextColor = sheetCs.textPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (searchQ.isNotBlank() && matchingSubs.isNotEmpty()) {
                            Text("Matching Subcategories", color = sheetCs.textTertiary, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                matchingSubs.forEach { sc ->
                                    val pName = sc.parentCategoryId?.let { categoryById[it]?.name }.orEmpty()
                                    val label = if (pName.isNotBlank()) "$pName › ${sc.name}" else sc.name
                                    CashewPillChip(
                                        label = label,
                                        selected = selectedCategoryId == sc.id,
                                        leadingContent = {
                                            CategoryIconBadge(
                                                iconKey = sc.iconKey,
                                                fallbackEmoji = state.categoryEmoji(sc.id),
                                                categoryName = sc.name,
                                                parentName = pName.takeIf { it.isNotBlank() },
                                                isIncome = sc.isIncome,
                                                size = 18.dp,
                                                emojiFontSize = LedgeKitTextStyles.Body6.fontSize
                                            )
                                        },
                                        onClick = {
                                            onPickCategory(sc.id, true)
                                            onStepChange(if (amtVal <= 0.0) CashewAddStep.ENTER_AMOUNT else CashewAddStep.FULL_FORM)
                                        }
                                    )
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            matchingParents.forEach { p ->
                                val isSel = selectedCategoryId == p.id || categoryById[selectedCategoryId]?.parentCategoryId == p.id
                                val hasKids = filteredCats.any { it.parentCategoryId == p.id }
                                CashewPillChip(
                                    label = p.name,
                                    selected = isSel,
                                    leadingContent = {
                                        CategoryIconBadge(
                                            iconKey = p.iconKey,
                                            fallbackEmoji = CategoryEmojiHelper.emojiFor(p),
                                            categoryName = p.name,
                                            isIncome = p.isIncome,
                                            size = 18.dp,
                                            emojiFontSize = LedgeKitTextStyles.Body6.fontSize
                                        )
                                    },
                                    onClick = {
                                        onPickCategory(p.id, true)
                                        if (!hasKids) {
                                            onStepChange(if (amtVal <= 0.0) CashewAddStep.ENTER_AMOUNT else CashewAddStep.FULL_FORM)
                                        }
                                    }
                                )
                            }
                        }

                        if (subCats.isNotEmpty()) {
                            HorizontalDivider(color = sheetCs.borderPrimary)
                            Text(
                                text = if (activeParentName.isNotBlank()) "Subcategory of $activeParentName" else "Subcategory",
                                color = sheetCs.textTertiary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                CashewPillChip(
                                    label = "Parent only",
                                    selected = selectedCategoryId == activeParentId,
                                    onClick = {
                                        onPickCategory(activeParentId, true)
                                        onStepChange(if (amtVal <= 0.0) CashewAddStep.ENTER_AMOUNT else CashewAddStep.FULL_FORM)
                                    }
                                )
                                subCats.forEach { sc ->
                                    CashewPillChip(
                                        label = sc.name,
                                        selected = selectedCategoryId == sc.id,
                                        leadingContent = {
                                            CategoryIconBadge(
                                                iconKey = sc.iconKey,
                                                fallbackEmoji = state.categoryEmoji(sc.id),
                                                categoryName = sc.name,
                                                parentName = activeParentName.takeIf { it.isNotBlank() },
                                                isIncome = sc.isIncome,
                                                size = 18.dp,
                                                emojiFontSize = LedgeKitTextStyles.Body6.fontSize
                                            )
                                        },
                                        onClick = {
                                            onPickCategory(sc.id, true)
                                            onStepChange(if (amtVal <= 0.0) CashewAddStep.ENTER_AMOUNT else CashewAddStep.FULL_FORM)
                                        }
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = {
                                onConfirmCategorySelected()
                                onStepChange(if (amtVal <= 0.0) CashewAddStep.ENTER_AMOUNT else CashewAddStep.FULL_FORM)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = pillAccent,
                                contentColor = pillAccentText
                            ),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) {
                            Text(
                                if (amtVal <= 0.0) "Next • Enter Amount" else "Confirm Category",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                CashewAddStep.ENTER_AMOUNT -> {
                    var amountError by remember { mutableStateOf<String?>(null) }
                    val groupedExpr = remember(amountText, activeCurrencySymbol) {
                        AmountInputHelper.formatGroupedExpression(amountText, activeCurrencySymbol)
                    }
                    val evaluated = remember(amountText) {
                        val stripped = AmountInputHelper.stripTrailingOperator(amountText)
                        if (stripped.isBlank()) null else evaluateCalcExpression(stripped)
                    }
                    val liveResultText = when {
                        amountText.isBlank() -> "${activeCurrencySymbol}0"
                        evaluated != null && evaluated.isFinite() -> formatINR(evaluated, activeCurrencySymbol)
                        else -> "—"
                    }
                    val resultFontSize = when {
                        liveResultText.length <= 7 -> LedgeKitTextStyles.Heading3.fontSize
                        liveResultText.length <= 10 -> LedgeKitTextStyles.Heading4.fontSize
                        else -> LedgeKitTextStyles.Heading5.fontSize
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Enter Amount",
                                color = sheetCs.textPrimary,
                                fontSize = LedgeKitTextStyles.Heading5.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            TextButton(onClick = { onStepChange(CashewAddStep.ENTER_TITLE) }, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) {
                                Text(
                                    title.ifBlank { "Edit Title" },
                                    color = pillAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = groupedExpr.ifBlank { " " },
                                color = sheetCs.textTertiary,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = liveResultText,
                                color = if (liveResultText == "—") LedgeKitDesign.colors.textError else sheetCs.textPrimary,
                                fontSize = resultFontSize,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                modifier = Modifier.fillMaxWidth()
                            )
                            amountError?.let { errText ->
                                Text(
                                    text = errText,
                                    color = CoreColors.Red400,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.wallets, key = { "kw_${it.id}" }) { w ->
                                CashewPillChip(
                                    label = w.name,
                                    selected = fromWalletId == w.id,
                                    onClick = { onFromWalletChange(w.id) }
                                )
                            }
                        }

                        val rows = listOf(
                            listOf("1", "2", "3", "÷"),
                            listOf("4", "5", "6", "×"),
                            listOf("7", "8", "9", "-"),
                            listOf(".", "0", "⌫", "+")
                        )
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = cardDark,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rows.forEach { rowKeys ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowKeys.forEach { key ->
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(54.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .combinedClickable(
                                                        onClick = {
                                                            amountError = null
                                                            onAmountTextChange(AmountInputHelper.appendKey(amountText, key))
                                                        },
                                                        onLongClick = if (key == "⌫") {
                                                            {
                                                                amountError = null
                                                                onAmountTextChange("")
                                                            }
                                                        } else null
                                                    )
                                            ) {
                                                if (key == "⌫") {
                                                    Icon(
                                                        Icons.AutoMirrored.Filled.Backspace,
                                                        contentDescription = "Backspace (hold to clear)",
                                                        tint = sheetCs.textPrimary,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                } else {
                                                    Text(
                                                        key,
                                                        color = sheetCs.textPrimary,
                                                        fontSize = LedgeKitTextStyles.Heading5.fontSize,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = {
                                val cleaned = AmountInputHelper.stripTrailingOperator(amountText)
                                val res = evaluateCalcExpression(cleaned)
                                if (res != null && Money.isValidAmount(res)) {
                                    val clean = Money.sanitize(res)
                                    onAmountTextChange(
                                        if (clean % 1.0 == 0.0) clean.toLong().toString()
                                        else String.format(Locale.US, "%.2f", clean)
                                    )
                                    amountError = null
                                    onStepChange(CashewAddStep.FULL_FORM)
                                } else {
                                    amountError = if (cleaned.contains("/") || cleaned.contains("÷")) {
                                        "Invalid expression or division by zero"
                                    } else {
                                        "Enter a valid amount greater than 0"
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = pillAccent,
                                contentColor = pillAccentText
                            ),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                        ) {
                            Text("Set Amount", fontWeight = FontWeight.SemiBold, fontSize = LedgeKitTextStyles.Body6.fontSize)
                        }
                    }
                }

                CashewAddStep.FULL_FORM -> Unit
            }
        }
    }
}

@Composable
internal fun CashewPillChip(
    label: String,
    selected: Boolean,
    leadingContent: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) D3Colors.SignalPrimary.copy(alpha = 0.20f) else LedgeKitDesign.colors.surfaceSecondary,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) D3Colors.SignalPrimary else LedgeKitDesign.colors.borderPrimary
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            leadingContent?.invoke()
            Text(
                text = label,
                color = if (selected) LedgeKitDesign.colors.textPrimary else LedgeKitDesign.colors.textSecondary,
                fontSize = LedgeKitTextStyles.Body6.fontSize,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
