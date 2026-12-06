package com.ledgekit.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

fun formatINR(amount: Double, symbol: String = "₹"): String {
    val nf = NumberFormat.getNumberInstance(Locale("en", "IN")).apply {
        maximumFractionDigits = 2
        minimumFractionDigits = 0
    }
    val sign = if (amount < 0) "-" else ""
    return "$sign$symbol${nf.format(kotlin.math.abs(amount))}"
}

fun formatCompactINR(amount: Double): String {
    val a = kotlin.math.abs(amount)
    return when {
        a >= 100000 -> "₹${String.format(Locale.US, "%.1f", a / 100000)}L"
        a >= 1000 -> "₹${String.format(Locale.US, "%.1f", a / 1000)}k"
        else -> "₹${a.toInt()}"
    }
}

fun formatShortDate(millis: Long): String {
    return SimpleDateFormat("dd MMM, hh:mm a", Locale.US).format(Date(millis))
}

data class DonutSlice(val label: String, val value: Double, val color: Color)

@Composable
fun CategoryDonutChart(
    slices: List<DonutSlice>,
    centerLabel: String,
    centerAmount: String,
    modifier: Modifier = Modifier.size(190.dp)
) {
    val total = slices.sumOf { it.value }.coerceAtLeast(1.0)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
            val strokeW = 24.dp.toPx()
            if (slices.isEmpty()) {
                drawArc(trackColor, 0f, 360f, false, style = Stroke(width = strokeW))
            } else {
                var startAngle = -90f
                for (slice in slices) {
                    val sweep = ((slice.value / total) * 360.0).toFloat()
                    drawArc(
                        color = slice.color,
                        startAngle = startAngle,
                        sweepAngle = (sweep - 2f).coerceAtLeast(1f),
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
            Text(centerLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
            Text(centerAmount, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}
