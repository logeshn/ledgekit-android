package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.components.ledgeKitOutlinedTextFieldColors

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.BudgetEnhancementsStore
import com.ledgekit.app.data.ReceiptAttachmentStore
import com.ledgekit.app.data.TransactionTagEngine
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitBrandColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitLetterSpacing
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

@Composable
private fun SectionUpperLabel(text: String) {
    val cs = LedgeKitDesign.colors
    val muted = if (cs.isDark) cs.textSecondary else EditSheetPalette.MutedLight
    Text(
        text = text.uppercase(),
        color = muted,
        fontSize = LedgeKitTextStyles.Caption5.fontSize,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = LedgeKitLetterSpacing.Wide
    )
}

@Composable
internal fun SegmentedOptionBar(
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit
) {
    val cs = LedgeKitDesign.colors
    val trackBg = if (cs.isDark) cs.surfaceSecondary else EditSheetPalette.InnerTrackLight
    val activeBg = if (cs.isDark) cs.surfacePrimary else CoreColors.Grayscale00
    val activeFg = if (cs.isDark) CoreColors.Primary350 else EditSheetPalette.CobaltDeep
    val inactiveFg = if (cs.isDark) cs.textSecondary else EditSheetPalette.MutedLight

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = trackBg,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { (key, label) ->
                val isSelected = key == selectedKey
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSelected) activeBg else Color.Transparent,
                    shadowElevation = if (isSelected && !cs.isDark) 2.dp else 0.dp,
                    border = if (isSelected && cs.isDark) BorderStroke(1.dp, cs.borderPrimary) else null,
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .clickable { onSelect(key) }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            color = if (isSelected) activeFg else inactiveFg,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun AddTransactionDetailsCard(
    title: String,
    onTitleChange: (String) -> Unit,
    titleSuggestions: List<Pair<String, Long>>,
    onPickTitleSuggestion: (String, Long) -> Unit,
    isOnlineOrder: Boolean,
    onToggleOnlineOrder: () -> Unit,
    note: String,
    onNoteChange: (String) -> Unit,
    isScanningReceipt: Boolean,
    onScanReceiptClick: () -> Unit,
    attachedReceipts: List<String>,
    onViewReceiptClick: (String) -> Unit,
    orderPlatform: String,
    onOrderPlatformChange: (String) -> Unit,
    orderMerchant: String,
    onOrderMerchantChange: (String) -> Unit,
    orderLocation: String,
    onOrderLocationChange: (String) -> Unit,
    orderItems: String,
    onOrderItemsChange: (String) -> Unit
) {
    val cs = LedgeKitDesign.colors
    val cardBg = if (cs.isDark) cs.surfacePrimary else CoreColors.Grayscale00
    val cardBorder = if (cs.isDark) BorderStroke(1.dp, cs.borderPrimary) else null
    val fieldBorder = if (cs.isDark) cs.borderPrimary else EditSheetPalette.BorderLight
    val fieldBg = if (cs.isDark) cs.surfaceSecondary else CoreColors.Grayscale00
    val ink = if (cs.isDark) cs.textPrimary else EditSheetPalette.InkLight
    val muted = if (cs.isDark) cs.textSecondary else EditSheetPalette.MutedLight
    val softPillBg = if (cs.isDark) EditSheetPalette.Cobalt.copy(alpha = 0.18f) else EditSheetPalette.CobaltSoftLight
    val softPillFg = if (cs.isDark) CoreColors.Primary200 else EditSheetPalette.CobaltDeep

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = cardBorder,
        shadowElevation = if (cs.isDark) 0.dp else 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Title field + Recent suggestion pills
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                SectionUpperLabel("Title")
                OutlinedTextField(
                    value = title,
                    onValueChange = onTitleChange,
                    placeholder = { Text("Add a title", color = muted) },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontSize = LedgeKitTextStyles.Body3.fontSize,
                        fontWeight = FontWeight.Medium,
                        color = ink
                    ),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = fieldBg,
                        unfocusedContainerColor = fieldBg,
                        focusedBorderColor = EditSheetPalette.Cobalt,
                        unfocusedBorderColor = fieldBorder,
                        focusedTextColor = ink,
                        unfocusedTextColor = ink
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                if (titleSuggestions.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item(key = "rec_lbl") {
                            Text("Recent", color = muted, fontSize = LedgeKitTextStyles.Caption5.fontSize)
                        }
                        items(titleSuggestions, key = { "ts_${it.first}" }) { (sugTitle, sugCatId) ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (cs.isDark) cs.surfaceSecondary else EditSheetPalette.CobaltSoftLight,
                                modifier = Modifier
                                    .height(26.dp)
                                    .clip(RoundedCornerShape(13.dp))
                                    .clickable { onPickTitleSuggestion(sugTitle, sugCatId) }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                ) {
                                    Text(
                                        text = sugTitle,
                                        color = ink,
                                        fontSize = LedgeKitTextStyles.Body6.fontSize,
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

            // Notes or Online Order Template
            if (!isOnlineOrder) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    SectionUpperLabel("Notes")

                    val pipeParts = note.trim().takeIf { it.contains("|") }
                        ?.split("|")
                        ?.map { it.trim() }
                        ?.filter { it.isNotEmpty() }
                        .orEmpty()
                    if (pipeParts.size >= 2) {
                        val platformBadge = pipeParts[0]
                        val merchantName = pipeParts[1].takeUnless { it.startsWith("Items:", ignoreCase = true) }
                        if (merchantName != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = LedgeKitBrandColors.SwiggyOrangeAlt.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = platformBadge,
                                        color = LedgeKitBrandColors.SwiggyOrangeDeep,
                                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = merchantName,
                                    color = ink,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = note,
                        onValueChange = onNoteChange,
                        placeholder = { Text("Add a note", color = muted) },
                        minLines = 1,
                        maxLines = 4,
                        textStyle = TextStyle(fontSize = LedgeKitTextStyles.Body6.fontSize, color = ink),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = fieldBg,
                            unfocusedContainerColor = fieldBg,
                            focusedBorderColor = EditSheetPalette.Cobalt,
                            unfocusedBorderColor = fieldBorder,
                            focusedTextColor = ink,
                            unfocusedTextColor = ink
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionUpperLabel("Online order template")
                        Text(
                            text = "Raw note",
                            color = EditSheetPalette.Cobalt,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onToggleOnlineOrder)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("Swiggy", "Zomato", "Zepto", "Blinkit", "Instamart")) { p ->
                            CashewPillChip(
                                label = p,
                                selected = orderPlatform == p,
                                onClick = { onOrderPlatformChange(p) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = orderMerchant,
                            onValueChange = onOrderMerchantChange,
                            label = { Text("Store") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            colors = ledgeKitOutlinedTextFieldColors()
                        )
                        OutlinedTextField(
                            value = orderLocation,
                            onValueChange = onOrderLocationChange,
                            label = { Text("City") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            colors = ledgeKitOutlinedTextFieldColors()
                        )
                    }
                    OutlinedTextField(
                        value = orderItems,
                        onValueChange = onOrderItemsChange,
                        label = { Text("Items (e.g. Chicken Biryani x1)") },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = ledgeKitOutlinedTextFieldColors()
                    )
                }
            }

            // Action Buttons: Scan receipt (+ View receipt if attached) | Template
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = softPillBg,
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onScanReceiptClick)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    ) {
                        Icon(
                            Icons.Default.DocumentScanner,
                            contentDescription = "Scan receipt",
                            tint = softPillFg,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isScanningReceipt) "Scanning..." else "Scan receipt",
                            color = softPillFg,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier.padding(start = 7.dp)
                        )
                    }
                }

                if (attachedReceipts.isNotEmpty()) {
                    val targetReceipt = attachedReceipts.last()
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (cs.isDark) cs.surfaceSecondary else EditSheetPalette.InnerTrackLight,
                        modifier = Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onViewReceiptClick(targetReceipt) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Icon(
                                Icons.Default.Image,
                                contentDescription = "View receipt",
                                tint = ink,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isOnlineOrder) EditSheetPalette.Cobalt else softPillBg,
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onToggleOnlineOrder)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ReceiptLong,
                            contentDescription = "Template",
                            tint = if (isOnlineOrder) CoreColors.Grayscale00 else softPillFg,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Template",
                            color = if (isOnlineOrder) CoreColors.Grayscale00 else softPillFg,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier.padding(start = 7.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AddTransactionOrganiseCard(
    wallets: List<WalletEntity>,
    fromWalletId: Long,
    onSelectFromWallet: (Long) -> Unit,
    toWalletId: Long,
    onSelectToWallet: (Long) -> Unit,
    transferInvalid: Boolean,
    txType: String,
    note: String,
    onNoteChange: (String) -> Unit,
    availableTags: List<String>
) {
    val cs = LedgeKitDesign.colors
    val cardBg = if (cs.isDark) cs.surfacePrimary else CoreColors.Grayscale00
    val cardBorder = if (cs.isDark) BorderStroke(1.dp, cs.borderPrimary) else null
    val dividerColor = if (cs.isDark) cs.borderPrimary else CoreColors.Grayscale50
    val ink = if (cs.isDark) cs.textPrimary else EditSheetPalette.InkLight
    val muted = if (cs.isDark) cs.textSecondary else EditSheetPalette.MutedLight
    val softTagBg = if (cs.isDark) cs.surfaceSecondary else EditSheetPalette.CobaltSoftLight
    val accentFg = if (cs.isDark) CoreColors.Primary200 else EditSheetPalette.CobaltDeep

    val excludedFromBudget = BudgetEnhancementsStore.isExcludedFromBudget(note)
    val activeTags = remember(note) {
        TransactionTagEngine.extractTags(note)
            .filterNot { it == BudgetEnhancementsStore.NO_BUDGET_TAG }
    }
    val activeTagSet = remember(activeTags) { activeTags.toSet() }
    val suggestedTags = remember(availableTags, activeTagSet) {
        (availableTags + listOf("online_order", "work", "kulfi", "personal"))
            .filterNot { it == BudgetEnhancementsStore.NO_BUDGET_TAG || it in activeTagSet }
            .distinct()
            .take(6)
    }
    var showAddTagRow by remember { mutableStateOf(false) }
    var customTagInput by remember { mutableStateOf("") }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = cardBorder,
        shadowElevation = if (cs.isDark) 0.dp else 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Book / Account selector
            if (wallets.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionUpperLabel(if (txType == TxType.TRANSFER) "From book" else "Book")
                    if (wallets.size <= 2) {
                        SegmentedOptionBar(
                            options = wallets.map { it.id.toString() to it.name },
                            selectedKey = fromWalletId.toString(),
                            onSelect = { idStr -> idStr.toLongOrNull()?.let(onSelectFromWallet) }
                        )
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(wallets, key = { "bk_${it.id}" }) { w ->
                                CashewPillChip(
                                    label = w.name,
                                    selected = fromWalletId == w.id,
                                    onClick = { onSelectFromWallet(w.id) }
                                )
                            }
                        }
                    }
                }
            }

            // Transfer destination book
            if (txType == TxType.TRANSFER) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionUpperLabel("To book")
                    val destWallets = wallets.filter { it.id != fromWalletId }
                    if (destWallets.size <= 2 && destWallets.isNotEmpty()) {
                        SegmentedOptionBar(
                            options = destWallets.map { it.id.toString() to it.name },
                            selectedKey = toWalletId.toString(),
                            onSelect = { idStr -> idStr.toLongOrNull()?.let(onSelectToWallet) }
                        )
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(destWallets, key = { "to_${it.id}" }) { w ->
                                CashewPillChip(
                                    label = w.name,
                                    selected = toWalletId == w.id,
                                    onClick = { onSelectToWallet(w.id) }
                                )
                            }
                        }
                    }
                    if (transferInvalid) {
                        Text(
                            text = "Select two different accounts for a transfer.",
                            color = if (cs.isDark) EditSheetPalette.ExpenseRedDark else EditSheetPalette.ExpenseRed,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize
                        )
                    }
                }
            }

            HorizontalDivider(color = dividerColor, thickness = 1.dp)

            // Tags section (active tags removable + suggested/custom Add)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionUpperLabel("Tags")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    activeTags.forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = EditSheetPalette.Cobalt.copy(alpha = if (cs.isDark) 0.28f else 0.14f),
                            border = BorderStroke(1.dp, EditSheetPalette.Cobalt.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .height(28.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onNoteChange(TransactionTagEngine.removeTag(note, tag)) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Text(
                                    text = "#$tag",
                                    color = accentFg,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Remove #$tag",
                                    tint = accentFg,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }

                    suggestedTags.take(if (activeTags.isEmpty()) 3 else 2).forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = softTagBg,
                            modifier = Modifier
                                .height(28.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onNoteChange(TransactionTagEngine.appendTag(note, tag)) }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Text(
                                    text = "#$tag",
                                    color = ink,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.5.dp, if (cs.isDark) cs.borderPrimary else CoreColors.Grayscale300),
                        modifier = Modifier
                            .height(28.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { showAddTagRow = !showAddTagRow }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = "Add tag",
                                tint = accentFg,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Add",
                                color = accentFg,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                if (showAddTagRow) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = customTagInput,
                            onValueChange = { customTagInput = it },
                            placeholder = { Text("Enter tag name", color = muted, fontSize = LedgeKitTextStyles.Body6.fontSize) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    val cleaned = customTagInput.trim().removePrefix("#").replace(" ", "_")
                                    if (cleaned.isNotBlank()) {
                                        onNoteChange(TransactionTagEngine.appendTag(note, cleaned))
                                        customTagInput = ""
                                        showAddTagRow = false
                                    }
                                }
                            ),
                            modifier = Modifier.weight(1f),
                            colors = ledgeKitOutlinedTextFieldColors()
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = EditSheetPalette.Cobalt,
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    val cleaned = customTagInput.trim().removePrefix("#").replace(" ", "_")
                                    if (cleaned.isNotBlank()) {
                                        onNoteChange(TransactionTagEngine.appendTag(note, cleaned))
                                        customTagInput = ""
                                        showAddTagRow = false
                                    }
                                }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            ) {
                                Text("Add", color = CoreColors.Grayscale00, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // Exclude from budget switch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNoteChange(BudgetEnhancementsStore.toggleBudgetExcluded(note)) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = "Exclude from budget",
                        color = ink,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Won't count toward monthly limits",
                        color = muted,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize
                    )
                }
                Switch(
                    checked = excludedFromBudget,
                    onCheckedChange = { onNoteChange(BudgetEnhancementsStore.toggleBudgetExcluded(note)) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = CoreColors.Grayscale00,
                        checkedTrackColor = EditSheetPalette.Cobalt,
                        uncheckedThumbColor = CoreColors.Grayscale00,
                        uncheckedTrackColor = if (cs.isDark) cs.surfaceSecondary else CoreColors.Grayscale300,
                        uncheckedBorderColor = Color.Transparent
                    )
                )
            }
        }
    }
}

@Composable
internal fun AddTransactionMoreOptionsDrawer(
    showMoreOptions: Boolean,
    onToggleMoreOptions: () -> Unit,
    isPaid: Boolean,
    onIsPaidChange: (Boolean) -> Unit,
    isRecurring: Boolean,
    onIsRecurringChange: (Boolean) -> Unit,
    recurringDaysText: String,
    onRecurringDaysChange: (String) -> Unit,
    txType: String,
    onTxTypeChange: (String) -> Unit,
    splitCount: String,
    onSplitCountChange: (String) -> Unit,
    amtVal: Double,
    activeCurrencySymbol: String
) {
    val cs = LedgeKitDesign.colors
    val cardBg = if (cs.isDark) cs.surfacePrimary else CoreColors.Grayscale00
    val cardBorder = if (cs.isDark) BorderStroke(1.dp, cs.borderPrimary) else null
    val muted = if (cs.isDark) cs.textSecondary else EditSheetPalette.MutedLight

    val people = (splitCount.toIntOrNull() ?: 1).coerceAtLeast(1)
    val badges = buildList {
        if (isRecurring) add("Subscription")
        else if (!isPaid) add("Upcoming")
        if (txType == TxType.BORROWED) add("Borrowed")
        else if (txType == TxType.LENT) add("Lent")
        if (people > 1) add("Split ${people}x")
    }
    val headerLabel = if (badges.isEmpty()) "More options" else "More options · ${badges.joinToString(" · ")}"

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onToggleMoreOptions)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = headerLabel,
                    color = if (badges.isEmpty()) muted else EditSheetPalette.Cobalt,
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = if (showMoreOptions) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = "Toggle more options",
                    tint = if (badges.isEmpty()) muted else EditSheetPalette.Cobalt,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (showMoreOptions) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = cardBg,
                border = cardBorder,
                shadowElevation = if (cs.isDark) 0.dp else 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Status segmented bar
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionUpperLabel("Status")
                        val statusKey = when {
                            isRecurring -> "subscription"
                            !isPaid -> "upcoming"
                            else -> "paid"
                        }
                        SegmentedOptionBar(
                            options = listOf(
                                "paid" to "Paid",
                                "upcoming" to "Upcoming",
                                "subscription" to "Subscription"
                            ),
                            selectedKey = statusKey,
                            onSelect = { key ->
                                when (key) {
                                    "paid" -> {
                                        onIsPaidChange(true)
                                        onIsRecurringChange(false)
                                    }
                                    "upcoming" -> {
                                        onIsPaidChange(false)
                                        onIsRecurringChange(false)
                                    }
                                    "subscription" -> {
                                        onIsRecurringChange(true)
                                        onIsPaidChange(true)
                                    }
                                }
                            }
                        )
                    }

                    // Loan segmented bar (hidden for Transfer)
                    if (txType != TxType.TRANSFER) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionUpperLabel("Loan")
                            val loanKey = when (txType) {
                                TxType.BORROWED -> "borrowed"
                                TxType.LENT -> "lent"
                                else -> "none"
                            }
                            SegmentedOptionBar(
                                options = listOf(
                                    "none" to "No loan",
                                    "borrowed" to "Borrowed",
                                    "lent" to "Lent"
                                ),
                                selectedKey = loanKey,
                                onSelect = { key ->
                                    when (key) {
                                        "none" -> {
                                            if (txType == TxType.BORROWED || txType == TxType.LENT) {
                                                onTxTypeChange(TxType.EXPENSE)
                                            }
                                        }
                                        "borrowed" -> onTxTypeChange(TxType.BORROWED)
                                        "lent" -> onTxTypeChange(TxType.LENT)
                                    }
                                }
                            )
                        }
                    }

                    // Split ways & Repeat days
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = splitCount,
                            onValueChange = { onSplitCountChange(it.filter { ch -> ch.isDigit() }) },
                            label = { Text("Split ways") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            colors = ledgeKitOutlinedTextFieldColors()
                        )
                        if (isRecurring) {
                            OutlinedTextField(
                                value = recurringDaysText,
                                onValueChange = { onRecurringDaysChange(it.filter { ch -> ch.isDigit() }) },
                                label = { Text("Repeat days") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f),
                                colors = ledgeKitOutlinedTextFieldColors()
                            )
                        }
                    }

                    if (txType == TxType.EXPENSE && people > 1 && amtVal > 0.0) {
                        Text(
                            text = "Your 1/$people share: ${formatINR(amtVal / people, activeCurrencySymbol)} (1 entry created)",
                            color = EditSheetPalette.Cobalt,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

internal fun decodeReceiptPreviewBitmap(context: Context, receiptName: String): Bitmap? {
    val bytes = ReceiptAttachmentStore.readReceiptBytes(context, receiptName) ?: return null
    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
    var sample = 1
    val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
    while (maxDim / sample > 2048) {
        sample *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
}
