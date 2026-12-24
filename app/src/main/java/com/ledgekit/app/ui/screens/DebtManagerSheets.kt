package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.theme.LedgeKitDesign

import com.ledgekit.app.ui.theme.CoreColors

import com.ledgekit.app.ui.theme.LedgeKitLetterSpacing
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.DebtEntryKind
import com.ledgekit.app.data.DebtManagerStore
import com.ledgekit.app.data.DebtPerson
import com.ledgekit.app.data.Money
import com.ledgekit.app.ui.components.formatINR

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DebtSettingsSheet(
    includeInExpenseTracker: Boolean,
    palette: DebtPalette,
    onToggleInclude: (Boolean) -> Unit,
    onExportAll: () -> Unit,
    onImport: (replaceAll: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var replaceMode by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = palette.surface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = LedgeKitDesign.colors.borderTertiary) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Text(
                text = "Debt settings",
                fontSize = LedgeKitTextStyles.Heading5.fontSize,
                fontWeight = FontWeight.SemiBold,
                color = palette.ink
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Include in Expense Tracker",
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (includeInExpenseTracker) {
                            "On · Entries count toward monthly balance and Home"
                        } else {
                            "Off · Kept separate from monthly balance and Home"
                        },
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        lineHeight = LedgeKitTextStyles.Body6.lineHeight,
                        color = palette.textSecondary
                    )
                }
                Switch(
                    checked = includeInExpenseTracker,
                    onCheckedChange = onToggleInclude,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.btnText,
                        checkedTrackColor = palette.accent,
                        uncheckedThumbColor = palette.surface,
                        uncheckedTrackColor = palette.borderStrong
                    )
                )
            }

            HorizontalDivider(color = palette.divider)

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "BACKUP",
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = LedgeKitLetterSpacing.Wider,
                    color = palette.textSecondary
                )
                OutlinedButton(
                    onClick = onExportAll,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.5.dp, palette.borderStrong),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.ink),
                    contentPadding = PaddingValues(horizontal = 18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(20.dp))
                        Text("Export all debts", fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "IMPORT",
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = LedgeKitLetterSpacing.Wider,
                    color = palette.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val mergeActive = !replaceMode
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (mergeActive) palette.okSurface else palette.surface,
                        border = BorderStroke(1.5.dp, if (mergeActive) palette.ok else palette.borderSubtle),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { replaceMode = false }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Merge",
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                color = if (mergeActive) palette.ok else palette.textSecondary
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (replaceMode) palette.errSurface else palette.surface,
                        border = BorderStroke(1.5.dp, if (replaceMode) palette.err else palette.borderSubtle),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { replaceMode = true }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Replace all",
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                color = if (replaceMode) palette.err else palette.textSecondary
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        Icons.Default.WarningAmber,
                        contentDescription = null,
                        tint = if (replaceMode) palette.err else palette.textSecondary,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(18.dp)
                    )
                    Text(
                        text = if (replaceMode) {
                            "Deletes all current debt records and replaces them with the file. This cannot be undone. Export first."
                        } else {
                            "Adds records from the file and keeps everything you already have. Duplicates are skipped."
                        },
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        lineHeight = LedgeKitTextStyles.Body6.lineHeight,
                        color = if (replaceMode) palette.err else palette.textSecondary
                    )
                }

                if (replaceMode) {
                    OutlinedButton(
                        onClick = { onImport(true) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.5.dp, palette.err),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = palette.errSurface,
                            contentColor = palette.err
                        )
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Replace everything", fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Button(
                        onClick = { onImport(false) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.btn,
                            contentColor = palette.btnText
                        )
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Import and merge", fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.5.dp, palette.borderStrong),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.ink)
            ) {
                Text("Close", fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DebtPersonHistorySheet(
    person: DebtPerson,
    currencySymbol: String,
    palette: DebtPalette,
    onDismiss: () -> Unit,
    onSettle: () -> Unit,
    onAddMore: () -> Unit,
    onDeleteEntry: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val stats = remember(person) { DebtManagerStore.computePersonStats(person) }
    val isSettled = stats.netPaise == 0L
    val isOweMe = stats.netPaise > 0L
    val sortedEntries = remember(person) { person.entries.sortedByDescending { it.dateMillis } }
    val recCount = sortedEntries.size
    val recText = if (recCount == 1) "1 record" else "$recCount records"
    val subtitle = "${person.phone.ifBlank { "Manual entry" }} · $recText"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = palette.surface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = LedgeKitDesign.colors.borderTertiary) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(debtAvatarColorFor(person)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = debtInitialsFor(person.name),
                        fontSize = LedgeKitTextStyles.Body3.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = CoreColors.Grayscale00
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = person.name,
                        fontSize = LedgeKitTextStyles.Heading5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        color = palette.textSecondary
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = when {
                    isSettled -> palette.neutral
                    isOweMe -> palette.okSurface
                    else -> palette.errSurface
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = when {
                            isSettled -> "All settled"
                            isOweMe -> "Remaining to receive"
                            else -> "Remaining to pay"
                        },
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = when {
                            isSettled -> palette.textSecondary
                            isOweMe -> palette.ok
                            else -> palette.err
                        }
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isSettled) "${currencySymbol}0" else formatINR(Money.fromPaise(stats.remainingPaise), currencySymbol),
                        fontSize = LedgeKitTextStyles.Heading4.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { stats.progressPct / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = if (isSettled || isOweMe) palette.ok else palette.err,
                        trackColor = palette.surface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Settled ${formatINR(Money.fromPaise(stats.settledPaise), currencySymbol)} of ${formatINR(Money.fromPaise(stats.principalPaise), currencySymbol)}",
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        color = palette.textSecondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!isSettled) {
                    Button(
                        onClick = onSettle,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.btn,
                            contentColor = palette.btnText
                        )
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Settle", fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                    }
                }
                OutlinedButton(
                    onClick = onAddMore,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.5.dp, palette.borderStrong),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.ink)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add entry", fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "ENTRIES",
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = LedgeKitLetterSpacing.Wider,
                    color = palette.textSecondary
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(sortedEntries, key = { it.id }) { entry ->
                        val isPositive = entry.kind == DebtEntryKind.GAVE ||
                            entry.kind == DebtEntryKind.SETTLE_RECEIVED
                        val kindLabel = when (entry.kind) {
                            DebtEntryKind.GAVE -> "You gave"
                            DebtEntryKind.BORROWED -> "You borrowed"
                            DebtEntryKind.SETTLE_RECEIVED -> "Received"
                            DebtEntryKind.SETTLE_PAID -> "Paid back"
                        }
                        val dateStr = DateTimeFormatters.formatShortDate(entry.dateMillis)
                        val meta = if (entry.note.isNotBlank()) "$dateStr · ${entry.note}" else dateStr
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = palette.neutral,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = kindLabel,
                                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isPositive) palette.ok else palette.err
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = meta,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        color = palette.textSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = formatINR(Money.fromPaise(entry.amountPaise), currencySymbol),
                                    fontSize = LedgeKitTextStyles.Body3.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.ink
                                )
                                IconButton(onClick = { onDeleteEntry(entry.id) }) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "Delete entry",
                                        tint = palette.textSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.5.dp, palette.borderStrong),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.ink)
            ) {
                Text("Close", fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
