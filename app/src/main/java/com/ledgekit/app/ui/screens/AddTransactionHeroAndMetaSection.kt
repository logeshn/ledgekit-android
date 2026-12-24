package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.DateTimeFormatters
import androidx.compose.ui.platform.LocalContext
import com.ledgekit.app.data.FeatureFlagsStore
import com.ledgekit.app.data.TxType
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.components.formatDateOnly
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitLetterSpacing
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape

internal object EditSheetPalette {
    val Cobalt = CoreColors.Primary500
    val CobaltDeep = CoreColors.Primary700
    val CobaltSoftLight = CoreColors.Primary50
    val CobaltBadgeLight = CoreColors.Primary150
    val CanvasLight = CoreColors.Grayscale50
    val TrackLight = CoreColors.Grayscale100
    val InnerTrackLight = CoreColors.Grayscale50
    val BorderLight = CoreColors.Grayscale150
    val InkLight = CoreColors.Grayscale900
    val MutedLight = CoreColors.Grayscale500
    val ExpenseRed = CoreColors.Red700
    val ExpenseRedDark = CoreColors.Red400
    val IncomeGreen = CoreColors.Green700
    val IncomeGreenDark = CoreColors.Green400
}

@Composable
internal fun AddTransactionTopBar(
    isEditing: Boolean,
    showQuickFlow: Boolean,
    canDelete: Boolean,
    onBack: () -> Unit,
    onQuickFlow: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    val ink = if (cs.isDark) cs.textPrimary else EditSheetPalette.InkLight
    val deleteTint = if (cs.isDark) EditSheetPalette.ExpenseRedDark else EditSheetPalette.ExpenseRed

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.size(44.dp).clip(CircleShape)
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = ink
            )
        }
        Text(
            text = if (isEditing) "Edit transaction" else "Add transaction",
            color = ink,
            fontSize = LedgeKitTextStyles.Title1.fontSize,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = LedgeKitLetterSpacing.Snug,
            modifier = Modifier.weight(1f)
        )
        when {
            isEditing && canDelete -> {
                IconButton(
                    onClick = onRequestDelete,
                    modifier = Modifier.size(44.dp).clip(CircleShape)
                ) {
                    Icon(
                        Icons.Default.DeleteOutline,
                        contentDescription = "Delete transaction",
                        tint = deleteTint
                    )
                }
            }
            showQuickFlow -> {
                TextButton(onClick = onQuickFlow, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) {
                    Text(
                        "Quick",
                        color = EditSheetPalette.Cobalt,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            else -> Spacer(Modifier.size(44.dp))
        }
    }
}

@Composable
internal fun AddTransactionTypeSwitch(
    txType: String,
    onSelectType: (String) -> Unit
) {
    val cs = LedgeKitDesign.colors
    val primaryType = when (txType) {
        TxType.INCOME -> TxType.INCOME
        TxType.TRANSFER -> TxType.TRANSFER
        else -> TxType.EXPENSE
    }
    val trackBg = if (cs.isDark) cs.surfacePrimary else EditSheetPalette.TrackLight
    val activeBg = if (cs.isDark) cs.surfaceInverted else EditSheetPalette.InkLight
    val activeFg = if (cs.isDark) cs.textInverted else CoreColors.Grayscale00
    val inactiveFg = cs.textSecondary

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = trackBg,
        border = if (cs.isDark) BorderStroke(1.dp, cs.borderPrimary) else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val incomeEnabled = FeatureFlagsStore.isIncomeTrackingEnabled(LocalContext.current)
            val tabs = buildList {
                add(TxType.EXPENSE to "Expense")
                if (incomeEnabled) add(TxType.INCOME to "Income")
                add(TxType.TRANSFER to "Transfer")
            }
            tabs.forEach { (typeKey, label) ->
                val selected = primaryType == typeKey
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) activeBg else Color.Transparent)
                        .clickable { onSelectType(typeKey) }
                ) {
                    Text(
                        text = label,
                        color = if (selected) activeFg else inactiveFg,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
internal fun AddTransactionHeroCard(
    txType: String,
    currencySymbol: String,
    formattedNumberOnly: String,
    categorySelected: Boolean,
    selCat: CategoryEntity?,
    selParentName: String?,
    fallbackEmoji: String,
    onTapAmount: () -> Unit,
    onTapCategory: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    val cardBg = if (cs.isDark) cs.surfacePrimary else CoreColors.Grayscale00
    val cardBorder = if (cs.isDark) BorderStroke(1.dp, cs.borderPrimary) else null
    val rowBg = if (cs.isDark) cs.surfaceSecondary else EditSheetPalette.CanvasLight
    val badgeBg = if (cs.isDark) EditSheetPalette.Cobalt.copy(alpha = 0.22f) else EditSheetPalette.CobaltBadgeLight
    val ink = if (cs.isDark) cs.textPrimary else EditSheetPalette.InkLight
    val muted = if (cs.isDark) cs.textSecondary else EditSheetPalette.MutedLight
    val typeLabel = when (txType) {
        TxType.INCOME -> "Income amount"
        TxType.TRANSFER -> "Transfer amount"
        TxType.BORROWED -> "Borrowed amount"
        TxType.LENT -> "Lent amount"
        else -> "Expense amount"
    }
    val typeColor = when (txType) {
        TxType.INCOME -> if (cs.isDark) EditSheetPalette.IncomeGreenDark else EditSheetPalette.IncomeGreen
        TxType.TRANSFER -> EditSheetPalette.Cobalt
        else -> if (cs.isDark) EditSheetPalette.ExpenseRedDark else EditSheetPalette.ExpenseRed
    }
    val amountSize = when {
        formattedNumberOnly.length <= 6 -> LedgeKitTextStyles.Heading2.fontSize
        formattedNumberOnly.length <= 9 -> LedgeKitTextStyles.Heading2.fontSize
        else -> LedgeKitTextStyles.Heading4.fontSize
    }
    val currencySize = when {
        formattedNumberOnly.length <= 6 -> LedgeKitTextStyles.Heading4.fontSize
        formattedNumberOnly.length <= 9 -> LedgeKitTextStyles.Heading5.fontSize
        else -> LedgeKitTextStyles.Heading5.fontSize
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = cardBg,
        border = cardBorder,
        shadowElevation = if (cs.isDark) 0.dp else 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onTapAmount)
                    .padding(horizontal = 14.dp, vertical = 4.dp)
            ) {
                Text(
                    text = typeLabel,
                    color = typeColor,
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = currencySymbol,
                        color = muted,
                        fontSize = currencySize,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(bottom = 5.dp)
                    )
                    Text(
                        text = formattedNumberOnly,
                        color = ink,
                        fontSize = amountSize,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = LedgeKitLetterSpacing.Tighter,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }

            // Embedded Category Selector Row
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = rowBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(enabled = txType != TxType.TRANSFER, onClick = onTapCategory)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(badgeBg)
                    ) {
                        when {
                            txType == TxType.TRANSFER -> Text("🔁", fontSize = LedgeKitTextStyles.Heading5.fontSize)
                            categorySelected && selCat != null -> {
                                CategoryIconBadge(
                                    iconKey = selCat.iconKey,
                                    fallbackEmoji = fallbackEmoji,
                                    size = 34.dp,
                                    emojiFontSize = LedgeKitTextStyles.Heading5.fontSize,
                                    categoryName = selCat.name,
                                    parentName = selParentName,
                                    isIncome = selCat.isIncome
                                )
                            }
                            else -> Text("🏷️", fontSize = LedgeKitTextStyles.Heading5.fontSize)
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        val topSubLabel = when {
                            txType == TxType.TRANSFER -> "Transfer"
                            categorySelected && selCat != null -> selParentName ?: "Category"
                            else -> "Select"
                        }
                        val mainCatLabel = when {
                            txType == TxType.TRANSFER -> "Wallet Transfer"
                            categorySelected && selCat != null -> selCat.name
                            else -> "Category"
                        }
                        Text(
                            text = topSubLabel,
                            color = muted,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = mainCatLabel,
                            color = ink,
                            fontSize = LedgeKitTextStyles.Body3.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (txType != TxType.TRANSFER) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Change",
                                color = EditSheetPalette.Cobalt,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Change category",
                                tint = EditSheetPalette.Cobalt,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AddTransactionDateTimeRow(
    txDateMillis: Long,
    onOpenDatePicker: () -> Unit,
    onOpenTimePicker: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    val cardBg = if (cs.isDark) cs.surfacePrimary else CoreColors.Grayscale00
    val cardBorder = if (cs.isDark) BorderStroke(1.dp, cs.borderPrimary) else null
    val ink = if (cs.isDark) cs.textPrimary else EditSheetPalette.InkLight
    val muted = if (cs.isDark) cs.textSecondary else EditSheetPalette.MutedLight
    val dateLabel = formatDateOnly(txDateMillis)
    val hourMin = "${DateTimeFormatters.formatHour12(txDateMillis)}:${DateTimeFormatters.formatMinutePadded(txDateMillis)}"
    val amPm = DateTimeFormatters.formatAmPm(txDateMillis)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = cardBg,
            border = cardBorder,
            shadowElevation = if (cs.isDark) 0.dp else 1.dp,
            modifier = Modifier
                .weight(1f)
                .height(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onOpenDatePicker)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    Icons.Default.CalendarMonth,
                    contentDescription = "Pick date",
                    tint = EditSheetPalette.Cobalt,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = dateLabel,
                    color = ink,
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = cardBg,
            border = cardBorder,
            shadowElevation = if (cs.isDark) 0.dp else 1.dp,
            modifier = Modifier
                .width(136.dp)
                .height(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onOpenTimePicker)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Default.Schedule,
                    contentDescription = "Pick time",
                    tint = EditSheetPalette.Cobalt,
                    modifier = Modifier.size(20.dp)
                )
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = hourMin,
                        color = ink,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = amPm,
                        color = muted,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
