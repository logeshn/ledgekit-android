package com.ledgekit.app.widget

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.AppDatabase
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.PendingCapturedNotification
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.UpiNotificationCaptureStore
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.components.LedgeKitInputShape
import com.ledgekit.app.ui.components.ledgeKitOutlinedTextFieldColors
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.ui.theme.LedgeKitTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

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
                    onSaveAndAdd = { title, amountPaise, txType, categoryId, walletId, note ->
                        val ctx = applicationContext
                        val res = AutoFetchWidgetCommitHelper.commitPendingItems(
                            context = ctx,
                            items = listOf(item),
                            overrideTitle = title,
                            overrideAmountPaise = amountPaise,
                            overrideTxType = txType,
                            overrideCategoryId = categoryId,
                            overrideWalletId = walletId,
                            overrideNote = note
                        )
                        withContext(Dispatchers.Main) {
                            if (res.committedCount > 0) {
                                val amt = AutoFetchWidgetCommitHelper.formatAmount(res.lastAmountPaise, res.currencySymbol)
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
    onSaveAndAdd: suspend (String, Long, String, Long?, Long?, String) -> Unit
) {
    val cs = LedgeKitDesign.colors
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var title by remember { mutableStateOf(item.merchant) }
    var amountText by remember {
        val rupees = item.amountPaise / 100.0
        val initial = if (item.amountPaise % 100L == 0L) {
            String.format(Locale.US, "%.0f", rupees)
        } else {
            String.format(Locale.US, "%.2f", rupees)
        }
        mutableStateOf(initial)
    }
    var txType by remember { mutableStateOf(item.txType) }
    var note by remember {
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
    var wallets by remember { mutableStateOf<List<WalletEntity>>(emptyList()) }
    var categories by remember { mutableStateOf<List<CategoryEntity>>(emptyList()) }
    var selectedWalletId by remember { mutableStateOf<Long?>(null) }
    var selectedCategoryId by remember { mutableStateOf<Long?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            val dao = AppDatabase.getInstance(context.applicationContext).dao()
            Pair(dao.getWalletsOnce(), dao.getCategoriesOnce())
        }
        wallets = loaded.first
        categories = loaded.second
        selectedWalletId = AutoFetchWidgetCommitHelper.pickBestWalletId(item, wallets)
        selectedCategoryId = AutoFetchWidgetCommitHelper.pickBestCategoryId(
            merchant = item.merchant,
            rawText = item.rawText,
            txType = item.txType,
            categories = categories
        )
    }

    val filteredCategories = remember(categories, txType) {
        val wantIncome = txType == TxType.INCOME
        categories.filter { it.isIncome == wantIncome }.ifEmpty { categories }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .clickable(onClick = onDismiss)
            .padding(horizontal = 16.dp, vertical = 20.dp)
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
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                                .clickable { txType = typeKey },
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

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Amount (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = fieldColors,
                        shape = LedgeKitInputShape,
                        modifier = Modifier.weight(0.95f)
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Merchant") },
                        singleLine = true,
                        colors = fieldColors,
                        shape = LedgeKitInputShape,
                        modifier = Modifier.weight(1.35f)
                    )
                }

                // Category chips
                if (filteredCategories.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            "Category",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            filteredCategories.take(12).forEach { cat ->
                                val selected = selectedCategoryId == cat.id
                                Surface(
                                    modifier = Modifier.clickable { selectedCategoryId = cat.id },
                                    shape = RoundedCornerShape(99.dp),
                                    color = if (selected) cs.actionPrimary else cs.surfaceSecondary,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) cs.borderActionPrimary else cs.borderPrimary
                                    )
                                ) {
                                    Text(
                                        text = cat.name,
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

                // Wallet chips
                if (wallets.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            "Account",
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
                            scope.launch(Dispatchers.IO) {
                                onSaveAndAdd(
                                    title.trim().ifBlank { item.merchant },
                                    Money.toPaise(parsed),
                                    txType,
                                    selectedCategoryId,
                                    selectedWalletId,
                                    note
                                )
                            }
                        },
                        enabled = !isSaving,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CoreColors.Green700,
                            contentColor = CoreColors.Grayscale00
                        ),
                        modifier = Modifier.weight(1.4f)
                    ) {
                        Text(
                            if (isSaving) "Saving..." else "Save & Add",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
