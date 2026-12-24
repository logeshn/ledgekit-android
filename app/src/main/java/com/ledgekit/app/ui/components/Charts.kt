package com.ledgekit.app.ui.components

import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.Money
import java.util.*

fun formatINR(amount: Double, symbol: String = "₹"): String = Money.format(amount, symbol)

fun formatCompactINR(amount: Double, symbol: String = "₹"): String = Money.formatCompact(amount, symbol)

fun formatShortDate(millis: Long): String = DateTimeFormatters.formatShortDate(millis)

fun formatDateWithYear(millis: Long): String = DateTimeFormatters.formatDateWithYear(millis)

fun formatDateOnly(millis: Long, nowMillis: Long = System.currentTimeMillis()): String =
    DateTimeFormatters.formatRelativeDateOnly(millis, nowMillis)

data class DonutSlice(val label: String, val value: Double, val color: Color)

@Composable
fun CategoryDonutChart(
    slices: List<DonutSlice>,
    centerLabel: String,
    centerAmount: String,
    modifier: Modifier = Modifier.size(185.dp)
) {
    val total = slices.sumOf { it.value }.coerceAtLeast(1.0)
    val trackColor = LedgeKitDesign.colors.surfaceSecondary

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
            val strokeW = 22.dp.toPx()
            if (slices.isEmpty()) {
                drawArc(trackColor, 0f, 360f, false, style = Stroke(width = strokeW))
            } else {
                var startAngle = -90f
                for (slice in slices) {
                    val sweep = ((slice.value / total) * 360.0).toFloat()
                    drawArc(
                        color = slice.color,
                        startAngle = startAngle,
                        sweepAngle = (sweep - 2.5f).coerceAtLeast(1f),
                        useCenter = false,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                        topLeft = Offset.Zero,
                        size = Size(size.width, size.height)
                    )
                    startAngle += sweep
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(centerLabel, style = MaterialTheme.typography.labelSmall, color = LedgeKitDesign.colors.textSecondary)
            Text(centerAmount, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun StackedBarChart(
    labels: List<String>,
    baseValues: List<Double>,
    topValues: List<Double>,
    baseColor: Color,
    topColor: Color,
    modifier: Modifier = Modifier.fillMaxWidth().height(170.dp)
) {
    val totals = labels.indices.map { (baseValues.getOrElse(it) { 0.0 }) + (topValues.getOrElse(it) { 0.0 }) }
    val maxVal = (totals.maxOrNull() ?: 1.0).coerceAtLeast(1.0)

    Column(modifier = modifier, verticalArrangement = Arrangement.Bottom) {
        Canvas(modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 4.dp, vertical = 6.dp)) {
            val count = labels.size.coerceAtLeast(1)
            val slotW = size.width / count
            val barW = (slotW * 0.56f).coerceIn(8.dp.toPx(), 26.dp.toPx())
            val radius = CornerRadius(5.dp.toPx(), 5.dp.toPx())

            for (i in labels.indices) {
                val bVal = baseValues.getOrElse(i) { 0.0 }
                val tVal = topValues.getOrElse(i) { 0.0 }
                val bH = ((bVal / maxVal) * size.height).toFloat()
                val tH = ((tVal / maxVal) * size.height).toFloat()
                val x = i * slotW + (slotW - barW) / 2f

                if (bH > 0f) {
                    drawRoundRect(
                        color = baseColor,
                        topLeft = Offset(x, size.height - bH),
                        size = Size(barW, bH),
                        cornerRadius = radius
                    )
                }
                if (tH > 0f) {
                    drawRoundRect(
                        color = topColor,
                        topLeft = Offset(x, (size.height - bH - tH - 2f).coerceAtLeast(0f)),
                        size = Size(barW, tH),
                        cornerRadius = radius
                    )
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            labels.forEach { lbl ->
                Text(
                    text = lbl,
                    fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                    color = LedgeKitDesign.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Clip
                )
            }
        }
    }
}

@Composable
fun HorizontalBarRow(
    label: String,
    valueText: String,
    fraction: Float,
    color: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Text(valueText, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(LedgeKitDesign.colors.surfaceSecondary)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(99.dp))
                    .background(color)
            )
        }
    }
}
