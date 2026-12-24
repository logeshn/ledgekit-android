package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import java.util.Locale

internal data class MoreShortcutItem(
    val id: String,
    val icon: ImageVector,
    val label: String,
    val badge: String?,
    val onClick: () -> Unit
)

internal data class MoreListRowItem(
    val id: String,
    val icon: ImageVector,
    val accentColor: Color,
    val title: String,
    val subtitle: String,
    val searchKeywords: String,
    val onClick: () -> Unit
)

@Composable
internal fun MoreHubTopBar(
    securityScore: Int,
    isDark: Boolean,
    onOpenSecurity: () -> Unit,
    onToggleTheme: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    val okColor = LedgeKitDesign.colors.textSuccess
    val okBg = LedgeKitDesign.colors.surfaceSuccessSubtle

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "More",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            color = cs.textPrimary
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = okBg,
                border = BorderStroke(1.dp, okColor.copy(alpha = 0.28f)),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onOpenSecurity)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = "Vault protection",
                        tint = okColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "$securityScore/3 Protected",
                        color = okColor,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = cs.surfacePrimary,
                border = BorderStroke(1.dp, cs.borderPrimary),
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleTheme)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isDark) Icons.Default.LightMode else Icons.Default.DarkMode,
                        contentDescription = "Toggle theme",
                        tint = cs.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun MoreHubSearchBar(
    query: String,
    onQueryChange: (String) -> Unit
) {
    val cs = LedgeKitDesign.colors
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = {
            Text(
                text = "Search tools, backup, currency, vault…",
                fontSize = LedgeKitTextStyles.Body6.fontSize,
                color = cs.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = cs.textTertiary,
                modifier = Modifier.size(18.dp)
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear search",
                        tint = cs.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = cs.surfacePrimary,
            unfocusedContainerColor = cs.surfacePrimary,
            focusedBorderColor = LedgeKitDesign.colors.actionPrimary,
            unfocusedBorderColor = cs.borderPrimary
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
internal fun MoreSpendingHeroCard(
    isEncrypted: Boolean,
    driveStatusText: String,
    isExportingPdf: Boolean,
    onOpenSummary: () -> Unit,
    onImportStatement: () -> Unit,
    onExportMonthlyPdf: () -> Unit
) {
    val isDark = LedgeKitDesign.colors.isDark
    val heroBg = if (isDark) CoreColors.Grayscale870 else LedgeKitDesign.colors.surfaceInverted
    val heroInk = CoreColors.Grayscale50
    val heroSub = CoreColors.Grayscale400
    val pillBg = CoreColors.Grayscale00.copy(alpha = 0.12f)
    val accent = LedgeKitDesign.colors.actionPrimary
    val statusGreen = CoreColors.Green400

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = heroBg,
        border = BorderStroke(1.dp, CoreColors.Grayscale00.copy(alpha = 0.09f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "All Spending Summary",
                        color = heroInk,
                        fontSize = LedgeKitTextStyles.Body3.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Your spending statistics all in one place",
                        color = heroSub,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = accent,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onOpenSummary)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Open",
                            color = CoreColors.Grayscale00,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = CoreColors.Grayscale00,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = pillBg,
                    border = BorderStroke(1.dp, CoreColors.Grayscale00.copy(alpha = 0.10f)),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onImportStatement)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.UploadFile,
                            contentDescription = null,
                            tint = heroInk,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Import Statement",
                            color = heroInk,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = pillBg,
                    border = BorderStroke(1.dp, CoreColors.Grayscale00.copy(alpha = 0.10f)),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !isExportingPdf, onClick = onExportMonthlyPdf)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.BarChart,
                            contentDescription = null,
                            tint = heroInk,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isExportingPdf) "Exporting…" else "Monthly PDF",
                            color = heroInk,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = CoreColors.Grayscale00.copy(alpha = 0.08f))
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isEncrypted) statusGreen else LedgeKitDesign.colors.textWarning)
                    )
                    Text(
                        text = if (isEncrypted) "SQLCipher AES-256" else "Encryption fallback",
                        color = if (isEncrypted) statusGreen else LedgeKitDesign.colors.textWarning,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = driveStatusText,
                    color = heroSub,
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun MoreSectionHeader(
    title: String,
    hint: String? = null
) {
    val cs = LedgeKitDesign.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            color = cs.textPrimary,
            fontSize = LedgeKitTextStyles.Body6.fontSize,
            fontWeight = FontWeight.SemiBold
        )
        if (!hint.isNullOrBlank()) {
            Text(
                text = hint,
                color = cs.textTertiary,
                fontSize = LedgeKitTextStyles.Caption5.fontSize
            )
        }
    }
}

@Composable
internal fun MoreShortcutDock(items: List<MoreShortcutItem>) {
    val cs = LedgeKitDesign.colors
    val primary = LedgeKitDesign.colors.actionPrimary
    val rows = items.chunked(4)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowItems.forEach { item ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cs.surfacePrimary,
                        border = BorderStroke(1.dp, cs.borderPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(onClick = item.onClick)
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 11.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(primary.copy(alpha = if (cs.isDark) 0.20f else 0.11f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = null,
                                        tint = primary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Text(
                                    text = item.label,
                                    color = cs.textPrimary,
                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                            val rawBadge = item.badge?.trim().orEmpty()
                            val displayBadge = rawBadge.toIntOrNull()?.let { count ->
                                when {
                                    count >= 10_000 -> "${count / 1000}k"
                                    count >= 1_000 -> String.format(Locale.US, "%.1fk", count / 1000.0)
                                        .replace(".0k", "k")
                                    else -> count.toString()
                                }
                            } ?: rawBadge
                            if (displayBadge.isNotBlank() && displayBadge != "0") {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 5.dp, end = 5.dp)
                                        .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                                        .clip(CircleShape)
                                        .background(cs.textPrimary)
                                        .padding(horizontal = 5.dp, vertical = 2.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = displayBadge,
                                        color = cs.background,
                                        fontSize = LedgeKitTextStyles.MicroXs.fontSize,
                                        lineHeight = LedgeKitTextStyles.MicroXs.lineHeight,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
                repeat(4 - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
internal fun MoreGroupedListCard(rows: List<MoreListRowItem>) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            rows.forEachIndexed { idx, row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = row.onClick)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(row.accentColor.copy(alpha = if (cs.isDark) 0.20f else 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = row.icon,
                            contentDescription = null,
                            tint = row.accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = row.title,
                            color = cs.textPrimary,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = row.subtitle,
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = cs.textTertiary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (idx < rows.lastIndex) {
                    HorizontalDivider(
                        color = cs.borderPrimary.copy(alpha = 0.65f),
                        modifier = Modifier.padding(start = 66.dp)
                    )
                }
            }
        }
    }
}
