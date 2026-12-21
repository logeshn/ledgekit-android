package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterAltOff
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.SmsTimeRange
import com.ledgekit.app.ui.theme.LedgeKitDesign

@Composable
internal fun SmsInboxScannerCard(
    selectedRange: SmsTimeRange,
    onSelectRange: (SmsTimeRange) -> Unit,
    onScanSms: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Default.Sms,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Scan SMS Inbox",
                        color = cs.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Review past ICICI, Pluxee, SBI, HDFC, Axis & UPI alerts • Detects duplicates",
                        color = cs.textSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SmsTimeRange.entries.forEach { range ->
                    FilterChip(
                        selected = selectedRange == range,
                        onClick = { onSelectRange(range) },
                        label = { Text(range.shortLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                    )
                }
            }

            Button(
                onClick = onScanSms,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Scan ${selectedRange.displayLabel} SMS",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
internal fun SmsTimeRangeFilterRow(
    selectedRange: SmsTimeRange,
    isSmsMode: Boolean,
    onSelectRange: (SmsTimeRange) -> Unit,
    onRescanRange: (SmsTimeRange) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = if (isSmsMode) "SMS Time Window (tap to filter or re-scan)" else "Date Range",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SmsTimeRange.entries.forEach { range ->
                FilterChip(
                    selected = selectedRange == range,
                    onClick = {
                        onSelectRange(range)
                        if (isSmsMode) onRescanRange(range)
                    },
                    label = {
                        Text(
                            text = range.shortLabel,
                            fontSize = 12.sp,
                            fontWeight = if (selectedRange == range) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                )
            }
        }
    }
}

@Composable
internal fun SourceAppFilterRow(
    appCounts: List<Pair<String, Int>>,
    selectedApp: String?,
    onSelectApp: (String?) -> Unit
) {
    if (appCounts.size <= 1) return
    val total = appCounts.sumOf { it.second }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "Filter by Bank / App",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = selectedApp == null,
                onClick = { onSelectApp(null) },
                label = { Text("All Apps ($total)", fontSize = 12.sp) }
            )
            appCounts.forEach { (appName, count) ->
                FilterChip(
                    selected = selectedApp == appName,
                    onClick = { onSelectApp(if (selectedApp == appName) null else appName) },
                    label = { Text("$appName ($count)", fontSize = 12.sp) }
                )
            }
        }
    }
}

@Composable
internal fun DuplicateNoticeBanner(
    duplicateCount: Int,
    onReviewDuplicates: () -> Unit,
    onSkipDuplicates: () -> Unit
) {
    if (duplicateCount <= 0) return
    val warning = LedgeKitDesign.colors.textWarning
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = warning.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, warning.copy(alpha = 0.38f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = warning,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "$duplicateCount duplicate(s) detected & unchecked",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = warning
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                TextButton(onClick = onReviewDuplicates) {
                    Text("Review", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = warning)
                }
                TextButton(onClick = onSkipDuplicates) {
                    Text("Skip", fontSize = 12.sp, color = warning)
                }
            }
        }
    }
}

@Composable
internal fun FilteredEmptyCard(onResetFilters: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Default.FilterAltOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = "No transactions match your current filters",
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp
            )
            Text(
                text = "Try switching the time range, bank/app filter, or clearing type toggles.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(onClick = onResetFilters) {
                Text("Reset Filters", fontSize = 12.sp)
            }
        }
    }
}
