package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.BmiResult
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.WeightEntry
import com.ledgekit.app.data.WeightPersonProfile
import com.ledgekit.app.data.WeightTrackerStore
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import java.util.Locale
import kotlin.math.abs
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape
import com.ledgekit.app.ui.components.ledgeKitSwitchColors

@Composable
internal fun WeightTrendChart(
    entriesAsc: List<WeightEntry>,
    goalWeightKg: Double,
    selectedPerson: String,
    accent: Color
) {
    val cs = LedgeKitDesign.colors
    if (entriesAsc.size < 2) {
        Text(
            text = "Log at least 2 entries for $selectedPerson to see your trend curve.",
            color = cs.textSecondary,
            fontSize = LedgeKitTextStyles.Caption5.fontSize,
            modifier = Modifier.padding(vertical = 12.dp)
        )
        return
    }

    val allVals = entriesAsc.map { it.weightKg } + if (goalWeightKg > 0.0) listOf(goalWeightKg) else emptyList()
    val minVal = (allVals.minOrNull()?.minus(1.0) ?: 0.0).coerceAtLeast(0.0)
    val maxVal = (allVals.maxOrNull()?.plus(1.0) ?: 100.0)
    val span = (maxVal - minVal).coerceAtLeast(1.0)
    val gridColor = cs.borderPrimary
    val dotCenter = cs.surfacePrimary

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .padding(vertical = 4.dp)
        ) {
            val w = size.width
            val h = size.height
            val padX = 10f
            val padY = 12f
            val usableW = (w - padX * 2).coerceAtLeast(1f)
            val usableH = (h - padY * 2).coerceAtLeast(1f)

            for (i in 0..2) {
                val gy = padY + usableH * (i / 2f)
                drawLine(
                    color = gridColor,
                    start = Offset(padX, gy),
                    end = Offset(w - padX, gy),
                    strokeWidth = 1.5f
                )
            }

            if (goalWeightKg > 0.0) {
                val goalNorm = ((goalWeightKg - minVal) / span).toFloat().coerceIn(0f, 1f)
                val goalY = padY + (1f - goalNorm) * usableH
                drawLine(
                    color = accent.copy(alpha = 0.45f),
                    start = Offset(padX, goalY),
                    end = Offset(w - padX, goalY),
                    strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                )
            }

            val coords = entriesAsc.mapIndexed { idx, entry ->
                val x = padX + (idx.toFloat() / (entriesAsc.size - 1).coerceAtLeast(1)) * usableW
                val norm = ((entry.weightKg - minVal) / span).toFloat().coerceIn(0f, 1f)
                val y = padY + (1f - norm) * usableH
                Offset(x, y)
            }

            val fillPath = Path().apply {
                moveTo(coords.first().x, h - padY)
                coords.forEach { lineTo(it.x, it.y) }
                lineTo(coords.last().x, h - padY)
                close()
            }
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(accent.copy(alpha = 0.22f), Color.Transparent)
                )
            )

            val strokePath = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                for (i in 1 until coords.size) {
                    lineTo(coords[i].x, coords[i].y)
                }
            }
            drawPath(
                path = strokePath,
                color = accent,
                style = Stroke(width = 5f, cap = StrokeCap.Round)
            )

            coords.forEachIndexed { idx, pt ->
                val isLast = idx == coords.lastIndex
                drawCircle(color = dotCenter, radius = if (isLast) 9f else 6.5f, center = pt)
                drawCircle(color = accent, radius = if (isLast) 6f else 4f, center = pt)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(DateTimeFormatters.formatDayMonth(entriesAsc.first().dateMillis), color = cs.textTertiary, fontSize = LedgeKitTextStyles.Micro.fontSize)
            Text(
                text = if (goalWeightKg > 0.0) {
                    String.format(Locale.US, "Goal %.1f kg • %d logs", goalWeightKg, entriesAsc.size)
                } else {
                    "${entriesAsc.size} logs"
                },
                color = cs.textTertiary,
                fontSize = LedgeKitTextStyles.Micro.fontSize
            )
            Text(DateTimeFormatters.formatDayMonth(entriesAsc.last().dateMillis), color = cs.textTertiary, fontSize = LedgeKitTextStyles.Micro.fontSize)
        }
    }
}

@Composable
internal fun WeightBmiCard(
    selectedPerson: String,
    selectedProfile: WeightPersonProfile,
    bmi: BmiResult?,
    accent: Color,
    accentSoft: Color,
    onEditProfile: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEditProfile)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CategoryIconBadge(
                        iconKey = "pack:heart_pulse",
                        fallbackEmoji = "❤️",
                        size = 36.dp
                    )
                    Column {
                        Text(
                            text = "BMI & healthy range",
                            color = cs.textPrimary,
                            fontSize = LedgeKitTextStyles.Body3.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (selectedProfile.heightCm > 0.0) {
                                String.format(Locale.US, "Height %.0f cm • Tap to edit", selectedProfile.heightCm)
                            } else {
                                "Tap to set height"
                            },
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize
                        )
                    }
                }
                if (bmi != null) {
                    val (catBg, catFg) = when (bmi.category) {
                        "Underweight" -> accentSoft to accent
                        "Normal" -> cs.surfaceSuccessSubtle to cs.textSuccess
                        "Overweight" -> cs.surfaceWarningSubtle to cs.textWarning
                        else -> cs.surfaceErrorSubtle to cs.textError
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = catBg
                    ) {
                        Text(
                            text = bmi.category,
                            color = catFg,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (selectedProfile.heightCm < 50.0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Add $selectedPerson's height (cm or ft/in) to calculate live BMI and healthy range.",
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = onEditProfile,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = CoreColors.Grayscale00),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text("Set Height", fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold)
                    }
                }
            } else if (bmi == null) {
                Text(
                    text = "Log your first weight entry to see your live BMI score.",
                    color = cs.textSecondary,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cs.surfaceSecondary,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text("BMI Score", color = cs.textSecondary, fontSize = LedgeKitTextStyles.Micro.fontSize)
                            Text(
                                text = String.format(Locale.US, "%.1f", bmi.bmi),
                                color = cs.textPrimary,
                                fontSize = LedgeKitTextStyles.Title1.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cs.surfaceSecondary,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text("Healthy range", color = cs.textSecondary, fontSize = LedgeKitTextStyles.Micro.fontSize)
                            Text(
                                text = String.format(Locale.US, "%.1f – %.1f kg", bmi.healthyMinKg, bmi.healthyMaxKg),
                                color = cs.textPrimary,
                                fontSize = LedgeKitTextStyles.Body3.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                val clampedFrac = ((bmi.bmi - 14.0) / (36.0 - 14.0)).toFloat().coerceIn(0.02f, 0.98f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(20.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Box(Modifier.weight(4.5f).fillMaxHeight().background(CoreColors.Primary400))
                            Box(Modifier.weight(6.5f).fillMaxHeight().background(CoreColors.Green500))
                            Box(Modifier.weight(5.0f).fillMaxHeight().background(CoreColors.Yellow500))
                            Box(Modifier.weight(6.0f).fillMaxHeight().background(CoreColors.Red500))
                        }
                        Box(
                            modifier = Modifier
                                .offset(x = (maxWidth - 20.dp) * clampedFrac)
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(accent)
                                .border(3.dp, cs.surfacePrimary, CircleShape)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        listOf("14", "18.5", "25", "30", "36").forEach { tick ->
                            Text(tick, color = cs.textTertiary, fontSize = LedgeKitTextStyles.MicroSm.fontSize)
                        }
                    }
                }

                val adviceLine = when {
                    abs(bmi.deltaToHealthyKg) < 0.1 -> "Within the healthy BMI range (18.5 – 24.9)."
                    bmi.deltaToHealthyKg < 0.0 -> String.format(Locale.US, "~%.1f kg above the healthy range upper limit.", abs(bmi.deltaToHealthyKg))
                    else -> String.format(Locale.US, "~%.1f kg below the healthy range lower limit.", bmi.deltaToHealthyKg)
                }
                Text(adviceLine, color = cs.textSecondary, fontSize = LedgeKitTextStyles.Caption5.fontSize)
            }
        }
    }
}

@Composable
internal fun WeightBackupStatusCard(
    shadowSavedAt: Long,
    isDriveConnected: Boolean,
    dailyDriveEnabled: Boolean,
    accent: Color,
    onBackupDriveNow: () -> Unit,
    onToggleDailyDrive: (Boolean) -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = cs.textSuccess,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (shadowSavedAt > 0L) {
                            "Local mirror • ${DateTimeFormatters.formatTime12Hour(shadowSavedAt)}"
                        } else {
                            "Auto local mirror active"
                        },
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (isDriveConnected) {
                    TextButton(
                        onClick = onBackupDriveNow,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp),
                        colors = ledgeKitTextButtonColors(),
                        shape = LedgeKitButtonShape
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudUpload,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Sync Drive", color = accent, fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isDriveConnected) {
                        "Daily Google Drive Auto-Backup"
                    } else {
                        "Sign in with Google in More to enable Drive Backup"
                    },
                    color = cs.textSecondary,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    modifier = Modifier.weight(1f)
                )
                if (isDriveConnected) {
                    Switch(
                        checked = dailyDriveEnabled,
                        onCheckedChange = onToggleDailyDrive,
                        colors = ledgeKitSwitchColors()
                    )
                }
            }
        }
    }
}

@Composable
internal fun WeightHistoryCard(
    selectedPerson: String,
    selectedProfile: WeightPersonProfile,
    entriesDesc: List<WeightEntry>,
    onEditEntry: (WeightEntry) -> Unit,
    onDeleteEntry: (WeightEntry) -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "History",
                    color = cs.textPrimary,
                    fontSize = LedgeKitTextStyles.Body3.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${entriesDesc.size} logs",
                    color = cs.textSecondary,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize
                )
            }

            if (entriesDesc.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CategoryIconBadge(
                        iconKey = "pack:scale_weight",
                        fallbackEmoji = "⚖️",
                        size = 42.dp
                    )
                    Text(
                        text = "No weight entries for $selectedPerson",
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Use Quick Log above or tap '+ Log Weight' to record your first entry.",
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize
                    )
                }
            } else {
                entriesDesc.forEachIndexed { idx, entry ->
                    val prevOlder = entriesDesc.getOrNull(idx + 1)
                    val delta = prevOlder?.let { entry.weightKg - it.weightKg }
                    val entryBmi = WeightTrackerStore.computeBmi(entry.weightKg, selectedProfile.heightCm)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onEditEntry(entry) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CategoryIconBadge(
                            iconKey = "pack:scale_weight",
                            fallbackEmoji = "⚖️",
                            size = 36.dp
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = String.format(Locale.US, "%.1f kg", entry.weightKg),
                                    color = cs.textPrimary,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (delta != null && abs(delta) >= 0.05) {
                                    val isLoss = delta < 0.0
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (isLoss) cs.surfaceSuccessSubtle else cs.surfaceWarningSubtle
                                    ) {
                                        Text(
                                            text = String.format(
                                                Locale.US,
                                                "%s%.1f kg",
                                                if (delta > 0.0) "+" else "",
                                                delta
                                            ),
                                            color = if (isLoss) cs.textSuccess else cs.textWarning,
                                            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            val subText = buildString {
                                append(DateTimeFormatters.formatDayMonthYear(entry.dateMillis))
                                if (entryBmi != null) {
                                    append(String.format(Locale.US, " • BMI %.1f", entryBmi.bmi))
                                }
                                if (entry.note.isNotBlank()) {
                                    append(" • ")
                                    append(entry.note)
                                }
                            }
                            Text(
                                text = subText,
                                color = cs.textSecondary,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onDeleteEntry(entry) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Delete",
                                tint = cs.textTertiary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (idx < entriesDesc.lastIndex) {
                        HorizontalDivider(color = cs.borderPrimary.copy(alpha = 0.7f))
                    }
                }
            }
        }
    }
}
