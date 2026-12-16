package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.theme.LedgeKitDesign

import com.ledgekit.app.data.Money

import com.ledgekit.app.ui.theme.D3Colors

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.io.FileOutputStream
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.OrderVaultStore
import com.ledgekit.app.data.VaultOrder
import com.ledgekit.app.data.VaultPlatform
import com.ledgekit.app.ui.components.formatCompactINR
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.formatDateWithYear
import com.ledgekit.app.data.DateTimeFormatters
import java.time.Instant
import java.time.ZoneId
import java.util.*
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt


@Composable
internal fun InsightsSearchBar(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(placeholder, color = Color(0xFF64748B), fontSize = 13.sp) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = LedgeKitDesign.colors.textSecondary, modifier = Modifier.size(18.dp)) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Default.Close, contentDescription = "Clear", tint = LedgeKitDesign.colors.textSecondary, modifier = Modifier.size(16.dp))
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = D3Colors.DarkTextPrimary,
            unfocusedTextColor = D3Colors.DarkTextPrimary,
            focusedContainerColor = D3Colors.DarkBgCard,
            unfocusedContainerColor = D3Colors.DarkBgCard,
            focusedBorderColor = D3Colors.SignalPrimary,
            unfocusedBorderColor = D3Colors.DarkBorderStrong,
            cursorColor = D3Colors.SignalBright
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
internal fun CompactMetricBadge(label: String, accent: Color? = null) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = accent?.copy(alpha = 0.16f) ?: D3Colors.DarkBgElevated
    ) {
        Text(
            text = label,
            color = accent ?: LedgeKitDesign.colors.textSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
internal fun YearlyStatsDrillDownCard(
    title: String,
    orders: List<VaultOrder>,
    onClose: () -> Unit
) {
    var selectedYear by remember(orders) { mutableStateOf<Int?>(null) }
    var showAllOrders by remember(orders, selectedYear) { mutableStateOf(false) }

    val yearly = remember(orders) { buildYearlyStats(orders) }
    val filteredOrders = remember(orders, selectedYear) {
        val sorted = orders.sortedByDescending { it.dateMillis }
        if (selectedYear == null) {
            sorted
        } else {
            sorted.filter { o ->
                Instant.ofEpochMilli(o.dateMillis).atZone(ZoneId.systemDefault()).year == selectedYear
            }
        }
    }

    val total = remember(filteredOrders) { Money.fromPaise(filteredOrders.sumOf { Money.toPaise(it.amount) }) }
    val avg = if (filteredOrders.isNotEmpty()) total / filteredOrders.size else 0.0
    val maxAmt = remember(filteredOrders) { filteredOrders.maxOfOrNull { it.amount } ?: 0.0 }
    val minAmt = remember(filteredOrders) { filteredOrders.minOfOrNull { it.amount } ?: 0.0 }
    val peakMonth = remember(filteredOrders) {
        filteredOrders
            .filter { it.dateMillis > 0L }
            .groupBy { DateTimeFormatters.formatMonthYear(it.dateMillis) }
            .maxByOrNull { it.value.sumOf { o -> Money.toPaise(o.amount) } }
            ?.let { "${it.key} (${formatCompactINR(Money.fromPaise(it.value.sumOf { o -> Money.toPaise(o.amount) }))})" } ?: "—"
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = D3Colors.DarkBgWindow,
        border = BorderStroke(0.9.dp, D3Colors.DarkBorderStrong),
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = LedgeKitDesign.colors.textInfo, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = onClose, modifier = Modifier.size(22.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = LedgeKitDesign.colors.textSecondary, modifier = Modifier.size(14.dp))
                }
            }

            // Quick Stats Strip (updates live when a year is selected)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatMiniPill("Orders", "${filteredOrders.size}", Modifier.weight(1f))
                StatMiniPill("Avg", formatCompactINR(avg), Modifier.weight(1f))
                StatMiniPill("Max", formatCompactINR(maxAmt), Modifier.weight(1f))
                StatMiniPill("Min", formatCompactINR(minAmt), Modifier.weight(1f))
            }
            Text("Peak Month: $peakMonth", color = LedgeKitDesign.colors.textSecondary, fontSize = 11.sp)

            // Interactive Yearly Count + Spend Bars (tap any year to filter records!)
            if (yearly.isNotEmpty()) {
                if (yearly.size > 1) {
                    Text("Tap a year to filter orders:", color = Color(0xFF64748B), fontSize = 10.sp)
                }
                val maxYr = yearly.maxOfOrNull { it.total }?.coerceAtLeast(1.0) ?: 1.0
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    yearly.forEach { yb ->
                        val isSelectedYr = selectedYear == yb.year
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = if (isSelectedYr) D3Colors.SignalPrimary.copy(alpha = 0.18f) else Color.Transparent,
                            border = if (isSelectedYr) BorderStroke(1.dp, D3Colors.SignalPrimary) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(9.dp))
                                .clickable {
                                    selectedYear = if (isSelectedYr) null else yb.year
                                }
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        "${yb.year} • ${yb.count} orders",
                                        color = if (isSelectedYr) D3Colors.DarkTextPrimary else D3Colors.DarkTextSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelectedYr) FontWeight.Bold else FontWeight.SemiBold
                                    )
                                    Text(
                                        "${formatINR(yb.total)} (avg ${formatCompactINR(yb.avg)})",
                                        color = LedgeKitDesign.colors.textSuccess,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)).background(D3Colors.DarkBorderStrong)) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth((yb.total / maxYr).toFloat().coerceIn(0.04f, 1f))
                                            .fillMaxHeight()
                                            .background(if (isSelectedYr) D3Colors.SignalBright else D3Colors.SignalPrimary)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Active Year Filter Indicator
            if (selectedYear != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Showing $selectedYear (${filteredOrders.size} orders)",
                        color = LedgeKitDesign.colors.textInfo,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = D3Colors.DarkBgElevated,
                        modifier = Modifier.clickable { selectedYear = null }
                    ) {
                        Text(
                            "Show All",
                            color = D3Colors.DarkTextPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Matching Order Records (expandable instead of capped at 6!)
            val displayedOrders = if (showAllOrders) filteredOrders else filteredOrders.take(6)
            displayedOrders.forEach { o ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(D3Colors.DarkBgCard)
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            o.restaurant.ifBlank { o.platform },
                            color = D3Colors.DarkTextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${o.platform} • " + if (o.hasValidDate) formatDateWithYear(o.dateMillis) else "Date unknown",
                            color = LedgeKitDesign.colors.textSecondary,
                            fontSize = 10.sp
                        )
                        if (o.itemsSummary.isNotBlank()) {
                            Text(
                                o.itemsSummary,
                                color = Color(0xFF64748B),
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(formatINR(o.amount), color = Color(0xFFFF6B6B), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (filteredOrders.size > 6) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = D3Colors.DarkBgElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAllOrders = !showAllOrders }
                ) {
                    Text(
                        text = if (showAllOrders) {
                            "Show fewer orders"
                        } else {
                            "Show +${filteredOrders.size - 6} more orders (all ${filteredOrders.size})"
                        },
                        color = LedgeKitDesign.colors.textInfo,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .padding(vertical = 7.dp)
                            .wrapContentWidth(Alignment.CenterHorizontally)
                    )
                }
            }
        }
    }
}

@Composable
internal fun StatMiniPill(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(8.dp), color = D3Colors.DarkBgCard, modifier = modifier) {
        Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = D3Colors.DarkTextSecondary, fontSize = 9.sp)
            Text(value, color = D3Colors.DarkTextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}


@Composable
internal fun WrappedStatRow(label: String, value: String, subtitle: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = D3Colors.DarkBgElevated,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, color = D3Colors.DarkTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Text(value, color = D3Colors.DarkTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = D3Colors.DarkTextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

internal fun saveWrappedCardPng(
    context: Context,
    periodLabel: String,
    persona: String,
    totalSpend: String,
    orderCount: Int,
    avgOrder: String,
    topShop: String,
    topShopSub: String,
    topDish: String,
    topDishSub: String,
    peakHour: String,
    topCity: String,
    topPlatform: String
): Boolean {
    return runCatching {
        val w = 1080
        val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = AndroidCanvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(0xFF1E1B4B.toInt(), 0xFF0F172A.toInt(), 0xFF064E3B.toInt()),
                null,
                Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x1AFFFFFF
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 64f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF6EE7B7.toInt()
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF94A3B8.toInt()
            textSize = 28f
        }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 42f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFCBD5E1.toInt()
            textSize = 28f
        }

        c.drawText("LEDGEKIT ORDERVAULT", 72f, 110f, tagPaint)
        c.drawText(periodLabel, 72f, 185f, titlePaint)
        c.drawText("Persona: $persona", 72f, 238f, subPaint)

        // Total Spend & Orders side-by-side cards
        c.drawRoundRect(RectF(72f, 285f, 610f, 475f), 28f, 28f, cardPaint)
        c.drawText("TOTAL SPENT", 104f, 340f, labelPaint)
        c.drawText(totalSpend, 104f, 405f, valPaint)
        c.drawText("Avg $avgOrder / order", 104f, 448f, subPaint)

        c.drawRoundRect(RectF(640f, 285f, 1008f, 475f), 28f, 28f, cardPaint)
        c.drawText("ORDERS", 672f, 340f, labelPaint)
        c.drawText("$orderCount", 672f, 405f, valPaint)
        c.drawText(topPlatform.take(20), 672f, 448f, subPaint)

        fun drawStatCard(topY: Float, label: String, value: String, sub: String) {
            c.drawRoundRect(RectF(72f, topY, 1008f, topY + 155f), 26f, 26f, cardPaint)
            c.drawText(label, 104f, topY + 48f, labelPaint)
            c.drawText(value.take(32), 104f, topY + 100f, valPaint)
            if (sub.isNotBlank()) c.drawText(sub.take(44), 104f, topY + 136f, subPaint)
        }

        drawStatCard(515f, "#1 RESTAURANT", topShop, topShopSub)
        drawStatCard(695f, "MOST ORDERED DISH", topDish, topDishSub)
        drawStatCard(875f, "PEAK ORDERING HOUR", peakHour, persona)
        drawStatCard(1055f, "TOP CITY", topCity, "Generated privately on-device by LedgeKit")

        val fileName = "LedgeKit_${periodLabel.replace(" ", "_")}_${System.currentTimeMillis()}.png"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/LedgeKit")
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@runCatching false
            context.contentResolver.openOutputStream(uri)?.use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "LedgeKit")
            dir.mkdirs()
            FileOutputStream(File(dir, fileName)).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        }
        bmp.recycle()
        true
    }.getOrDefault(false)
}
