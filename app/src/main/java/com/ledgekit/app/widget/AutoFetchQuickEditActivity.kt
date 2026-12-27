package com.ledgekit.app.widget

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.AppDatabase
import com.ledgekit.app.data.AssociatedTitleEntity
import com.ledgekit.app.data.CategoryEmojiHelper
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.PendingCapturedNotification
import com.ledgekit.app.data.StatementImportReconciler
import com.ledgekit.app.data.TitleSuggestionSearch
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.UpiNotificationCaptureStore
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.components.LedgeKitInputShape
import com.ledgekit.app.ui.components.ledgeKitOutlinedTextFieldColors
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.ui.theme.LedgeKitTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal data class QuickEditSavePayload(
    val title: String,
    val amountPaise: Long,
    val txType: String,
    val categoryId: Long?,
    val walletId: Long?,
    val note: String,
    val dateMillis: Long
)

private data class QuickEditLoadedData(
    val wallets: List<WalletEntity>,
    val categories: List<CategoryEntity>,
    val transactions: List<TransactionEntity>,
    val associatedTitles: List<AssociatedTitleEntity>
)

/**
 * Lightweight translucent floating dialog launched directly over the home-screen wallpaper
 * when tapping Edit on an Auto-Fetch Inbox Widget row — never launches MainActivity.
 */
class AutoFetchQuickEditActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val itemId = intent.getStringExtra(AutoFetchInboxWidgetProvider.EXTRA_ITEM_ID).orEmpty()
        val item = UpiNotificationCaptureStore.queueFlow(applicationContext).value
            .firstOrNull { it.id == itemId }

        if (item == null) {
            Toast.makeText(this, "Alert already handled", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        setContent {
            LedgeKitTheme(darkTheme = isSystemInDarkTheme()) {
                AutoFetchQuickEditOverlay(
                    item = item,
                    onDismiss = { finish() },
                    onSaveAndAdd = { payload ->
                        val ctx = applicationContext
                        val res = AutoFetchWidgetCommitHelper.commitPendingItems(
                            context = ctx,
                            items = listOf(item),
                            overrideTitle = payload.title,
                            overrideAmountPaise = payload.amountPaise,
                            overrideTxType = payload.txType,
                            overrideCategoryId = payload.categoryId,
                            overrideWalletId = payload.walletId,
                            overrideNote = payload.note,
                            overrideDateMillis = payload.dateMillis
                        )
                        withContext(Dispatchers.Main) {
                            if (res.committedCount > 0) {
                                val amt = AutoFetchWidgetCommitHelper.formatAmount(
                                    res.lastAmountPaise,
                                    res.currencySymbol
                                )
                                Toast.makeText(ctx, "Added ${res.lastTitle} ($amt)", Toast.LENGTH_SHORT).show()
                            }
                            finish()
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun AutoFetchQuickEditOverlay(
    item: PendingCapturedNotification,
    onDismiss: () -> Unit,
    onSaveAndAdd: suspend (QuickEditSavePayload) -> Unit
) {
    val context = LocalContext.current
    var loaded by remember {
        mutableStateOf(
            QuickEditLoadedData(
                wallets = emptyList(),
                categories = emptyList(),
                transactions = emptyList(),
                associatedTitles = emptyList()
            )
        )
    }

    LaunchedEffect(Unit) {
        loaded = withContext(Dispatchers.IO) {
            val dao = AppDatabase.getInstance(context.applicationContext).dao()
            QuickEditLoadedData(
                wallets = dao.getWalletsOnce(),
                categories = dao.getCategoriesOnce(),
                transactions = dao.getTransactionsOnce(),
                associatedTitles = dao.getAssociatedTitlesOnce()
            )
        }
    }

    AutoFetchQuickEditContent(
        item = item,
        wallets = loaded.wallets,
        categories = loaded.categories,
        transactions = loaded.transactions,
        associatedTitles = loaded.associatedTitles,
        onDismiss = onDismiss,
        onSaveAndAdd = onSaveAndAdd
    )
}

@Composable
internal fun AutoFetchQuickEditContent(
    item: PendingCapturedNotification,
    wallets: List<WalletEntity>,
    categories: List<CategoryEntity>,
    transactions: List<TransactionEntity>,
    associatedTitles: List<AssociatedTitleEntity>,
    onDismiss: () -> Unit,
    onSaveAndAdd: suspend (QuickEditSavePayload) -> Unit
) {
    val cs = LedgeKitDesign.colors
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var title by remember(item.id) { mutableStateOf(item.merchant) }
    var amountText by remember(item.id) {
        mutableStateOf(Money.formatEditablePaise(item.amountPaise))
    }
    var txType by remember(item.id) { mutableStateOf(item.txType) }
    var dateMillis by remember(item.id) { mutableLongStateOf(item.timestampMillis) }
    var note by remember(item.id) {
        mutableStateOf(
            buildString {
                append("Auto-fetched via ")
                append(item.appLabel)
                if (item.referenceId.isNotBlank()) {
                    append(" · Ref ")
                    append(item.referenceId)
                }
            }
        )
    }
    var selectedWalletId by remember(item.id) { mutableStateOf<Long?>(null) }
    var selectedCategoryId by remember(item.id) { mutableStateOf<Long?>(null) }
    var categoryManuallyChosen by remember(item.id) { mutableStateOf(false) }
    var isSaving by remember(item.id) { mutableStateOf(false) }

    val wantIncome = txType == TxType.INCOME
    val categoryById = remember(categories) { categories.associateBy { it.id } }

    val allTitleSuggestions = remember(transactions, associatedTitles, categories, wantIncome) {
        StatementImportReconciler.buildTitleSuggestions(
            isIncome = wantIncome,
            categories = categories,
            associatedTitles = associatedTitles,
            existingTransactions = transactions
        )
    }

    val filteredSuggestions = remember(title, allTitleSuggestions, categoryById) {
        TitleSuggestionSearch.filterAndRank(
            query = title,
            suggestions = allTitleSuggestions,
            titleOf = { it.title },
            categoryNameOf = { categoryById[it.categoryId]?.name.orEmpty() },
            countOf = { it.count },
            limit = 8
        )
    }

    LaunchedEffect(wallets, categories, allTitleSuggestions) {
        if (selectedWalletId == null && wallets.isNotEmpty()) {
            selectedWalletId = AutoFetchWidgetCommitHelper.pickBestWalletId(item, wallets)
        }
        if (selectedCategoryId == null && categories.isNotEmpty()) {
            val matchedByTitle = TitleSuggestionSearch.findBestAutoCategoryId(
                query = title,
                suggestions = allTitleSuggestions,
                titleOf = { it.title },
                categoryIdOf = { it.categoryId }
            )
            selectedCategoryId = matchedByTitle ?: AutoFetchWidgetCommitHelper.pickBestCategoryId(
                merchant = item.merchant,
                rawText = item.rawText,
                txType = item.txType,
                categories = categories
            )
        }
    }

    val filteredCategories = remember(categories, wantIncome) {
        categories.filter { it.isIncome == wantIncome }.ifEmpty { categories }
    }
    val parentCategories = remember(filteredCategories) {
        filteredCategories.filter { it.parentCategoryId == null }.ifEmpty { filteredCategories }
    }
    val subCategoriesByParent = remember(filteredCategories) {
        filteredCategories.filter { it.parentCategoryId != null }.groupBy { it.parentCategoryId }
    }

    val activeSelectedCat = selectedCategoryId?.let { categoryById[it] }
    val activeParentId = activeSelectedCat?.parentCategoryId ?: activeSelectedCat?.id
    val activeSubCategories = remember(activeParentId, subCategoriesByParent) {
        activeParentId?.let { subCategoriesByParent[it] }.orEmpty()
    }

    val dateFormatter = remember { SimpleDateFormat("dd MMM yyyy", Locale.US) }
    val timeFormatter = remember { SimpleDateFormat("hh:mm a", Locale.US) }

    fun openDatePicker() {
        val cal = Calendar.getInstance().apply { timeInMillis = dateMillis }
        DatePickerDialog(
            context,
            { _, year, month, day ->
                val updated = Calendar.getInstance().apply {
                    timeInMillis = dateMillis
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, day)
                }
                dateMillis = updated.timeInMillis
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    fun openTimePicker() {
        val cal = Calendar.getInstance().apply { timeInMillis = dateMillis }
        TimePickerDialog(
            context,
            { _, hour, minute ->
                val updated = Calendar.getInstance().apply {
                    timeInMillis = dateMillis
                    set(Calendar.HOUR_OF_DAY, hour)
                    set(Calendar.MINUTE, minute)
                }
                dateMillis = updated.timeInMillis
            },
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE),
            false
        ).show()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .clickable(onClick = onDismiss)
            .padding(horizontal = 14.dp, vertical = 18.dp)
            .imePadding(),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = false) { },
            shape = RoundedCornerShape(24.dp),
            color = cs.surfacePrimary,
            border = BorderStroke(1.dp, cs.borderPrimary),
            shadowElevation = 18.dp
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Quick Edit Capture",
                            color = cs.textPrimary,
                            fontSize = LedgeKitTextStyles.Body3.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${item.appLabel} · ${AutoFetchWidgetCommitHelper.formatRelativeTime(item.timestampMillis)}",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = cs.actionPrimary.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = AutoFetchWidgetCommitHelper.shortSourceLabel(item.appLabel),
                            color = cs.textInfo,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                // Type selector pills
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        TxType.EXPENSE to "Expense",
                        TxType.INCOME to "Income",
                        TxType.TRANSFER to "Transfer"
                    ).forEach { (typeKey, label) ->
                        val selected = txType == typeKey
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    txType = typeKey
                                    categoryManuallyChosen = false
                                },
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) cs.actionPrimary else cs.surfaceSecondary,
                            border = BorderStroke(
                                1.dp,
                                if (selected) cs.borderActionPrimary else cs.borderPrimary
                            )
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) CoreColors.Grayscale00 else cs.textPrimary,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                val fieldColors = ledgeKitOutlinedTextFieldColors()

                // Amount + Title row
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Amount (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = fieldColors,
                        shape = LedgeKitInputShape,
                        modifier = Modifier.weight(0.9f)
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = { nextTitle ->
                            title = nextTitle
                            if (!categoryManuallyChosen && txType != TxType.TRANSFER) {
                                val matchedCatId = TitleSuggestionSearch.findBestAutoCategoryId(
                                    query = nextTitle,
                                    suggestions = allTitleSuggestions,
                                    titleOf = { it.title },
                                    categoryIdOf = { it.categoryId }
                                )
                                if (matchedCatId != null) {
                                    selectedCategoryId = matchedCatId
                                }
                            }
                        },
                        label = { Text("Title") },
                        singleLine = true,
                        trailingIcon = if (title.isNotEmpty()) {
                            {
                                IconButton(
                                    onClick = { title = "" },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Clear title",
                                        tint = cs.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        } else null,
                        colors = fieldColors,
                        shape = LedgeKitInputShape,
                        modifier = Modifier.weight(1.4f)
                    )
                }

                // Title suggestions (powered by TitleSuggestionSearch + 3D category icons)
                if (txType != TxType.TRANSFER && filteredSuggestions.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = if (title.isBlank()) "Recent Titles" else "Matching Titles",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            filteredSuggestions.forEach { sug ->
                                val sugCat = categoryById[sug.categoryId]
                                val sugParentName = sugCat?.parentCategoryId?.let { categoryById[it]?.name }
                                val isCurrentTitle = title.trim().equals(sug.title, ignoreCase = true)
                                Surface(
                                    modifier = Modifier.clickable {
                                        title = sug.title
                                        selectedCategoryId = sug.categoryId
                                        categoryManuallyChosen = true
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isCurrentTitle) {
                                        cs.actionPrimary.copy(alpha = 0.14f)
                                    } else {
                                        cs.surfaceSecondary
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (isCurrentTitle) cs.borderActionPrimary else cs.borderPrimary
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (sugCat != null) {
                                            CategoryIconBadge(
                                                iconKey = sugCat.iconKey,
                                                fallbackEmoji = CategoryEmojiHelper.emojiFor(sugCat, sugParentName),
                                                categoryName = sugCat.name,
                                                parentName = sugParentName,
                                                isIncome = sugCat.isIncome,
                                                size = 18.dp,
                                                emojiFontSize = LedgeKitTextStyles.Caption5.fontSize
                                            )
                                        }
                                        val chipLabel = if (sugCat != null) {
                                            "${sug.title} • ${sugCat.name}"
                                        } else {
                                            sug.title
                                        }
                                        Text(
                                            text = chipLabel,
                                            color = cs.textPrimary,
                                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Category chips with 3D icons
                if (txType != TxType.TRANSFER && parentCategories.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = "Category",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            parentCategories.forEach { cat ->
                                val selected = activeParentId == cat.id
                                Surface(
                                    modifier = Modifier.clickable {
                                        selectedCategoryId = cat.id
                                        categoryManuallyChosen = true
                                    },
                                    shape = RoundedCornerShape(99.dp),
                                    color = if (selected) cs.actionPrimary else cs.surfaceSecondary,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) cs.borderActionPrimary else cs.borderPrimary
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        CategoryIconBadge(
                                            iconKey = cat.iconKey,
                                            fallbackEmoji = CategoryEmojiHelper.emojiFor(cat, null),
                                            categoryName = cat.name,
                                            parentName = null,
                                            isIncome = cat.isIncome,
                                            size = 18.dp,
                                            emojiFontSize = LedgeKitTextStyles.Caption5.fontSize
                                        )
                                        Text(
                                            text = cat.name,
                                            color = if (selected) CoreColors.Grayscale00 else cs.textPrimary,
                                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Subcategory chips when selected parent has children
                if (txType != TxType.TRANSFER && activeSubCategories.isNotEmpty()) {
                    val parentName = activeParentId?.let { categoryById[it]?.name }
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = "Subcategory",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            activeSubCategories.forEach { sub ->
                                val selected = selectedCategoryId == sub.id
                                Surface(
                                    modifier = Modifier.clickable {
                                        selectedCategoryId = sub.id
                                        categoryManuallyChosen = true
                                    },
                                    shape = RoundedCornerShape(99.dp),
                                    color = if (selected) {
                                        cs.actionPrimary.copy(alpha = 0.16f)
                                    } else {
                                        cs.surfaceSecondary
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) cs.borderActionPrimary else cs.borderPrimary
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        CategoryIconBadge(
                                            iconKey = sub.iconKey,
                                            fallbackEmoji = CategoryEmojiHelper.emojiFor(sub, parentName),
                                            categoryName = sub.name,
                                            parentName = parentName,
                                            isIncome = sub.isIncome,
                                            size = 16.dp,
                                            emojiFontSize = LedgeKitTextStyles.Micro.fontSize
                                        )
                                        Text(
                                            text = sub.name,
                                            color = if (selected) cs.textInfo else cs.textPrimary,
                                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Account chips
                if (wallets.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = "Account",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            wallets.forEach { wallet ->
                                val selected = selectedWalletId == wallet.id
                                Surface(
                                    modifier = Modifier.clickable { selectedWalletId = wallet.id },
                                    shape = RoundedCornerShape(99.dp),
                                    color = if (selected) cs.textSuccess else cs.surfaceSecondary,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) cs.borderSuccess else cs.borderPrimary
                                    )
                                ) {
                                    Text(
                                        text = wallet.name,
                                        color = if (selected) CoreColors.Grayscale00 else cs.textPrimary,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Date & Time chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { openDatePicker() },
                        shape = RoundedCornerShape(10.dp),
                        color = cs.surfaceSecondary,
                        border = BorderStroke(1.dp, cs.borderPrimary)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.CalendarMonth,
                                contentDescription = "Pick date",
                                tint = cs.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = dateFormatter.format(Date(dateMillis)),
                                color = cs.textPrimary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { openTimePicker() },
                        shape = RoundedCornerShape(10.dp),
                        color = cs.surfaceSecondary,
                        border = BorderStroke(1.dp, cs.borderPrimary)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.Schedule,
                                contentDescription = "Pick time",
                                tint = cs.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = timeFormatter.format(Date(dateMillis)),
                                color = cs.textPrimary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note") },
                    singleLine = true,
                    colors = fieldColors,
                    shape = LedgeKitInputShape,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isSaving,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, cs.borderPrimary),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = cs.textPrimary),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            val parsed = amountText.replace(",", "").trim().toDoubleOrNull()
                            if (parsed == null || parsed <= 0.0) {
                                Toast.makeText(context, "Enter a valid amount", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            isSaving = true
                            scope.launch {
                                onSaveAndAdd(
                                    QuickEditSavePayload(
                                        title = title.trim().ifBlank { item.merchant },
                                        amountPaise = Money.toPaise(parsed),
                                        txType = txType,
                                        categoryId = selectedCategoryId,
                                        walletId = selectedWalletId,
                                        note = note.trim(),
                                        dateMillis = dateMillis
                                    )
                                )
                            }
                        },
                        enabled = !isSaving,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = cs.textSuccess,
                            contentColor = CoreColors.Grayscale00
                        ),
                        modifier = Modifier.weight(1.3f)
                    ) {
                        Text(
                            text = if (isSaving) "Saving…" else "Save & Add",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
