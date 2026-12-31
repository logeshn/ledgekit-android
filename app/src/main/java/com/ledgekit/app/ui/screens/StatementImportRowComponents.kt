package com.ledgekit.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VisibilityOff
import com.ledgekit.app.ui.components.LedgeKitModalDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.ParsedStatementEntry
import com.ledgekit.app.data.ReviewableStatementItem
import com.ledgekit.app.data.SmsTimeRange
import com.ledgekit.app.data.StatementMatchStatus
import com.ledgekit.app.data.TransactionTagEngine
import com.ledgekit.app.data.TxType
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape
import com.ledgekit.app.ui.components.ledgeKitCheckboxColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StatementImportEmptyView(
    modifier: Modifier = Modifier,
    warnings: List<String>,
    loadedFileName: String? = null,
    onDismissWarnings: () -> Unit = {},
    selectedSmsRange: SmsTimeRange,
    onSelectSmsRange: (SmsTimeRange) -> Unit,
    onScanSms: () -> Unit,
    onPickFile: () -> Unit,
    onPickScreenshots: () -> Unit = {},
    onPasteText: () -> Unit,
    onScanGmail: () -> Unit,
    onLoadLiveCaptured: (List<ParsedStatementEntry>, Set<String>) -> Unit
) {
    val cs = LedgeKitDesign.colors
    val formats = remember { listOf("PDF", "CSV", "XLSX", "PNG / JPG", "HTML") }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (warnings.isNotEmpty()) {
            StatementParseErrorBanner(
                warnings = warnings,
                loadedFileName = loadedFileName,
                onDismiss = onDismissWarnings,
                onPasteText = onPasteText,
                onPickFile = onPickFile
            )
        }

        // Editorial Statement Upload Card (aligned with LedgeKitDesign tokens)
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = cs.surfacePrimary,
            border = BorderStroke(1.dp, cs.borderPrimary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.actionPrimary.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, cs.actionPrimary.copy(alpha = 0.24f)),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.UploadFile,
                                contentDescription = null,
                                tint = cs.actionPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Import a statement",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.textPrimary
                        )
                        Text(
                            text = "Bank, card, UPI, or Pluxee exports",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.textSecondary
                        )
                    }
                }

                Text(
                    text = "Duplicates are flagged automatically, and every entry waits for your review before entering the ledger.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.textSecondary
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    formats.forEach { label ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = cs.surfaceSecondary,
                            border = BorderStroke(1.dp, cs.borderPrimary)
                        ) {
                            Text(
                                text = label,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.textSecondary,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Button(
                    onClick = onPickFile,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.actionPrimary,
                        contentColor = CoreColors.Grayscale00
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Icon(
                        Icons.Default.UploadFile,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Choose statement file",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = LedgeKitTextStyles.Body6.fontSize
                    )
                }

                OutlinedButton(
                    onClick = onPickScreenshots,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, cs.borderPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(
                        Icons.Default.Image,
                        contentDescription = null,
                        tint = cs.actionPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Import screenshots (PNG / JPG)",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        color = cs.textPrimary
                    )
                }

                Text(
                    text = "Works with SBI, HDFC, ICICI, Pluxee, Google Pay, PhonePe, Paytm & CRED",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.textTertiary
                )
            }
        }

        // Secondary Channels: 2-Column Quick Import Grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            QuickImportSourceCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.Email,
                iconTint = cs.textSuccess,
                iconBg = cs.surfaceSuccessSubtle,
                title = "Scan Gmail",
                subtitle = "Bank, Pluxee & order receipts",
                onClick = onScanGmail
            )
            QuickImportSourceCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.ContentPaste,
                iconTint = cs.actionPrimary,
                iconBg = cs.actionPrimary.copy(alpha = 0.12f),
                title = "Paste text",
                subtitle = "Copied SMS, email or rows",
                onClick = onPasteText
            )
        }

        // Historical SMS Inbox Scanner
        SmsInboxScannerCard(
            selectedRange = selectedSmsRange,
            onSelectRange = onSelectSmsRange,
            onScanSms = onScanSms
        )

        // Live UPI & Bank Capture Strip
        UpiNotificationCaptureBanner(onLoadPendingEntries = onLoadLiveCaptured)

        // Quiet Privacy Footer
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(top = 2.dp, bottom = 10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = LedgeKitDesign.colors.textSecondary.copy(alpha = 0.75f),
                modifier = Modifier.size(13.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Parsed offline on your device. Never auto-adds.",
                style = MaterialTheme.typography.labelSmall,
                color = LedgeKitDesign.colors.textSecondary.copy(alpha = 0.8f)
            )
        }
    }
}

@Composable
private fun QuickImportSourceCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = iconBg,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = LedgeKitDesign.colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun StatementParseErrorBanner(
    warnings: List<String>,
    loadedFileName: String?,
    onDismiss: () -> Unit,
    onPasteText: () -> Unit,
    onPickFile: () -> Unit
) {
    val errColor = LedgeKitDesign.colors.textError
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = errColor.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, errColor.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = errColor.copy(alpha = 0.14f),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = errColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Couldn't read transactions",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = errColor
                    )
                    if (!loadedFileName.isNullOrBlank()) {
                        Text(
                            text = loadedFileName,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = errColor.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    warnings.forEach { warn ->
                        Text(
                            text = warn,
                            style = MaterialTheme.typography.bodySmall,
                            color = errColor.copy(alpha = 0.9f)
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss warning",
                        tint = errColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onPasteText,
                    shape = RoundedCornerShape(12.dp),
                    color = LedgeKitDesign.colors.surfacePrimary,
                    border = BorderStroke(1.dp, errColor.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "Paste text instead",
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = errColor,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
                TextButton(onClick = onPickFile, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) {
                    Text(
                        text = "Choose another file",
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = errColor
                    )
                }
            }
        }
    }
}

@Composable
internal fun SummaryStatPill(label: String, tint: Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(0.8.dp, tint.copy(alpha = 0.45f))
    ) {
        Text(
            text = label,
            fontSize = LedgeKitTextStyles.Micro.fontSize,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
internal fun StatementCandidateRow(
    item: ReviewableStatementItem,
    walletName: String,
    currencySymbol: String,
    categoryDisplay: String,
    onToggleSelect: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onSplit: () -> Unit,
    onReviewMatch: () -> Unit = {},
    onDiscard: (() -> Unit)? = null
) {
    val amountColor = when (item.selectedType) {
        TxType.INCOME -> LedgeKitDesign.colors.textSuccess
        TxType.TRANSFER -> LedgeKitDesign.colors.textInfo
        else -> LedgeKitDesign.colors.textError
    }
    val amountPrefix = when (item.selectedType) {
        TxType.INCOME -> "+"
        TxType.TRANSFER -> "⇄ "
        else -> "-"
    }
    val statusColor = when (item.matchStatus) {
        StatementMatchStatus.NEW -> LedgeKitDesign.colors.textSuccess
        StatementMatchStatus.DUPLICATE_REFERENCE -> LedgeKitDesign.colors.textWarning
        StatementMatchStatus.POSSIBLE_DUPLICATE -> LedgeKitDesign.colors.textWarning
        StatementMatchStatus.SKIPPED_STATUS -> LedgeKitDesign.colors.textError
    }
    val cardContainer by animateColorAsState(
        targetValue = if (item.isSelected) {
            LedgeKitDesign.colors.surfacePrimary
        } else {
            LedgeKitDesign.colors.surfaceSecondary.copy(alpha = 0.55f)
        },
        animationSpec = tween(180),
        label = "rowBg"
    )
    val cardBorder by animateColorAsState(
        targetValue = if (item.isSelected) {
            LedgeKitDesign.colors.actionPrimary.copy(alpha = 0.55f)
        } else {
            LedgeKitDesign.colors.borderPrimary.copy(alpha = 0.5f)
        },
        animationSpec = tween(180),
        label = "rowBorder"
    )

    val isReviewOrDup = item.matchStatus == StatementMatchStatus.POSSIBLE_DUPLICATE ||
        item.matchStatus == StatementMatchStatus.DUPLICATE_REFERENCE
    val canReviewMatch = isReviewOrDup && item.matchedExistingTransaction != null

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardContainer),
        border = BorderStroke(width = if (item.isSelected) 1.2.dp else 0.7.dp, color = cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                when {
                    canReviewMatch -> onReviewMatch()
                    isReviewOrDup && !item.isSelected -> onEdit()
                    else -> onToggleSelect(!item.isSelected)
                }
            }
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Checkbox(
                    checked = item.isSelected,
                    onCheckedChange = onToggleSelect,
                    modifier = Modifier.size(24.dp),
                    colors = ledgeKitCheckboxColors()
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.editedTitle,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = DateTimeFormatters.formatDateWithYear(item.entry.dateMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = LedgeKitDesign.colors.textSecondary
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "$amountPrefix${Money.format(Money.fromPaise(item.entry.amountPaise), currencySymbol)}",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        color = amountColor
                    )
                    Text(
                        text = item.selectedType.lowercase().replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.labelSmall,
                        color = amountColor
                    )
                }
            }

            HorizontalDivider(color = LedgeKitDesign.colors.borderPrimary.copy(alpha = 0.35f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onEdit() },
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnimatedContent(
                        targetState = "$walletName • $categoryDisplay",
                        transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) },
                        label = "rowCategoryAnim"
                    ) { labelText ->
                        Text(
                            text = labelText,
                            style = MaterialTheme.typography.labelSmall,
                            color = LedgeKitDesign.colors.actionPrimary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isReviewOrDup) {
                        Surface(
                            onClick = if (canReviewMatch) onReviewMatch else onEdit,
                            shape = RoundedCornerShape(8.dp),
                            color = statusColor.copy(alpha = 0.16f),
                            border = BorderStroke(0.9.dp, statusColor.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = if (canReviewMatch) "Review" else item.matchStatus.label,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                color = statusColor,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .background(statusColor.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = item.matchStatus.label,
                                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                color = statusColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    if (item.entry.amountPaise >= 2L) {
                        IconButton(onClick = onSplit, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.CallSplit, contentDescription = "Split bill", modifier = Modifier.size(16.dp))
                        }
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit entry", modifier = Modifier.size(16.dp))
                    }
                    if (onDiscard != null) {
                        Surface(
                            onClick = onDiscard,
                            shape = RoundedCornerShape(8.dp),
                            color = LedgeKitDesign.colors.textError.copy(alpha = 0.12f),
                            modifier = Modifier.size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.VisibilityOff,
                                    contentDescription = "Discard entry",
                                    tint = LedgeKitDesign.colors.textError,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }

            val itemTags = remember(item.editedNote) { TransactionTagEngine.extractTags(item.editedNote) }
            if (itemTags.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    itemTags.forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = LedgeKitDesign.colors.actionPrimary.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "#$tag",
                                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                color = LedgeKitDesign.colors.actionPrimary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
            val metaParts = buildList {
                if (!item.upiId.isNullOrBlank()) add("UPI: ${item.upiId}")
                if (!item.entry.referenceId.isNullOrBlank()) add("Ref: ${item.entry.referenceId}")
                if (!item.entry.accountHint.isNullOrBlank()) add(item.entry.accountHint)
                if (!item.matchReason.isNullOrBlank()) add(item.matchReason)
            }
            if (metaParts.isNotEmpty()) {
                Text(
                    text = metaParts.joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = LedgeKitDesign.colors.textSecondary.copy(alpha = 0.8f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}


@Composable
internal fun GmailScanDialog(
    onDismiss: () -> Unit,
    onStartScan: (Int) -> Unit
) {
    val cs = LedgeKitDesign.colors
    var selectedDays by remember { mutableIntStateOf(30) }
    val options = listOf(7 to "7 days", 30 to "30 days", 90 to "90 days")

    LedgeKitModalDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = cs.surfacePrimary,
        titleContentColor = cs.textPrimary,
        textContentColor = cs.textSecondary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.surfaceSuccessSubtle,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Email,
                            contentDescription = null,
                            tint = cs.textSuccess,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Text(
                    text = "Scan Gmail Transactions",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.textPrimary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Reads bank, credit card, UPI, Pluxee, and order receipt emails on your device using read-only Gmail access.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.textSecondary
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.surfaceSecondary,
                    border = BorderStroke(1.dp, cs.borderPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Nothing is added automatically — you review, split, tag, and approve every entry first.",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.textPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    options.forEach { (days, label) ->
                        val isSelected = selectedDays == days
                        Surface(
                            onClick = { selectedDays = days },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) cs.actionPrimary else cs.surfaceSecondary,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isSelected) cs.actionPrimary else cs.borderPrimary
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)
                            ) {
                                Text(
                                    text = label,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isSelected) CoreColors.Grayscale00 else cs.textSecondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onStartScan(selectedDays) },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = cs.actionPrimary,
                    contentColor = CoreColors.Grayscale00
                )
            ) {
                Text("Scan Gmail", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) {
                Text("Cancel", color = cs.textSecondary, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}
