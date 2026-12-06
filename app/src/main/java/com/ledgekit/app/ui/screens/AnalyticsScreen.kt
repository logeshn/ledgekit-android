package com.ledgekit.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.InsightsEngine
import com.ledgekit.app.data.TxType
import com.ledgekit.app.ui.components.*
import com.ledgekit.app.viewmodel.FinanceUiState
import kotlin.math.abs

@Composable
fun AnalyticsScreen(state: FinanceUiState) {
    var selectedRangeDays by remember { mutableStateOf<Int?>(null) } // null = All Time
    var excludeFixed by remember { mutableStateOf(false) }
    var subTab by remember { mutableIntStateOf(0) } // 0=Overview, 1=Food & Online, 2=Habits & Sim, 3=Forecast

    // Simulator sliders
    var cutOnlinePct by remember { mutableFloatStateOf(30f) }
    var cutSnacksPct by remember { mutableFloatStateOf(20f) }
    var cutShopPct by remember { mutableFloatStateOf(15f) }

    val intel = remember(state.filteredTransactions, state.categories, selectedRangeDays, excludeFixed) {
        InsightsEngine.compute(state.filteredTransactions, state.categories, selectedRangeDays, excludeFixed)
    }

    val catMap = state.categories.associateBy { it.id }
    val cutoff = if (selectedRangeDays != null) System.currentTimeMillis() - selectedRangeDays!!.toLong() * 86_400_000L else 0L
    val donutSlices = remember(state.filteredTransactions, state.categories, selectedRangeDays, excludeFixed) {
        state.filteredTransactions
            .filter { it.isPaid && it.type == TxType.EXPENSE && it.dateMillis >= cutoff }
            .groupBy { tx ->
                val c = catMap[tx.categoryId]
                c?.parentCategoryId ?: c?.id ?: -1L
            }
            .mapNotNull { (pid, list) ->
                val p = catMap[pid]
                val name = p?.name ?: "Other"
                if (excludeFixed && (name.contains("rent", true) || name.contains("business", true))) null
                else DonutSlice(name, list.sumOf { it.amount }, Color(p?.colorHex ?: 0xFF6366F1))
            }
            .sortedByDescending { it.value }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header + Range Pills
        item {
            Text("Expense Intelligence", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val ranges = listOf(null to "All Time", 30 to "30 Days", 90 to "3 Months", 180 to "6 Months", 365 to "1 Year")
                items(ranges) { (days, lbl) ->
                    FilterChip(
                        selected = selectedRangeDays == days,
                        onClick = { selectedRangeDays = days },
                        label = { Text(lbl) }
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Exclude Rent & Business", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Switch(checked = excludeFixed, onCheckedChange = { excludeFixed = it })
            }
        }

        // Sub-Tab Switcher
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val tabs = listOf(0 to "Overview", 1 to "Food & Online", 2 to "Habits & Sim", 3 to "Forecast")
                items(tabs) { (idx, title) ->
                    FilterChip(
                        selected = subTab == idx,
                        onClick = { subTab = idx },
                        label = { Text(title, fontWeight = if (subTab == idx) FontWeight.Bold else FontWeight.Normal) }
                    )
                }
            }
        }

        // Smart Insights Strip (Always visible)
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MiniInsightCard(
                    label = "Latest vs Prior",
                    value = if (intel.momPct != null) "${if (intel.momPct >= 0) "↑" else "↓"} ${abs(intel.momPct).toInt()}%" else intel.momLatestLabel,
                    sub = intel.momLatestLabel,
                    accent = if ((intel.momPct ?: 0.0) > 0) Color(0xFFEF4444) else Color(0xFF10B981),
                    modifier = Modifier.weight(1f)
                )
                MiniInsightCard(
                    label = "Online Cadence",
                    value = intel.onlineCadenceText.substringBefore(" ·"),
                    sub = intel.onlineCadenceText.substringAfter(" · ", ""),
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MiniInsightCard(
                    label = "Peak Spend Day",
                    value = intel.peakDayLabel.substringAfter("· ", "—"),
                    sub = intel.peakDayLabel.substringBefore(" ·", ""),
                    accent = Color(0xFFF59E0B),
                    modifier = Modifier.weight(1f)
                )
                MiniInsightCard(
                    label = "Wknd vs Wkday",
                    value = "${formatCompactINR(intel.weekendAvg)} / ${formatCompactINR(intel.weekdayAvg)}",
                    sub = "avg per active day",
                    accent = Color(0xFF0EA5E9),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        when (subTab) {
            // ================= 0: OVERVIEW =================
            0 -> {
                item {
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Monthly Spend Trend", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Normal spend (slate) vs Online Food (indigo)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            val last6 = intel.monthlyBars.takeLast(6)
                            if (last6.isNotEmpty()) {
                                StackedBarChart(
                                    labels = last6.map { it.monthKey.takeLast(5) },
                                    baseValues = last6.map { it.normal },
                                    topValues = last6.map { it.online },
                                    baseColor = Color(0xFF64748B),
                                    topColor = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Text("No monthly data yet.", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                item {
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Category Breakdown", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("${intel.txCount} tx", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            CategoryDonutChart(slices = donutSlices, centerLabel = "Total Spent", centerAmount = formatCompactINR(intel.totalSpend))
                            donutSlices.take(6).forEach { s ->
                                val pct = if (intel.totalSpend > 0) (s.value / intel.totalSpend).toFloat() else 0f
                                HorizontalBarRow(
                                    label = s.label,
                                    valueText = "${formatINR(s.value)} (${(pct * 100).toInt()}%)",
                                    fraction = pct,
                                    color = s.color
                                )
                            }
                        }
                    }
                }

                item {
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("City Split (Karur vs Chennai)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            val maxC = maxOf(intel.karurSpend, intel.chennaiSpend, intel.otherCitySpend, 1.0)
                            HorizontalBarRow("Karur", formatINR(intel.karurSpend), (intel.karurSpend / maxC).toFloat(), Color(0xFF10B981))
                            HorizontalBarRow("Chennai", formatINR(intel.chennaiSpend), (intel.chennaiSpend / maxC).toFloat(), Color(0xFF6366F1))
                            HorizontalBarRow("Other / Unspecified", formatINR(intel.otherCitySpend), (intel.otherCitySpend / maxC).toFloat(), Color(0xFF94A3B8))
                        }
                    }
                }

                item {
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Day of Week Pattern", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            StackedBarChart(
                                labels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"),
                                baseValues = intel.dowTotals,
                                topValues = List(7) { 0.0 },
                                baseColor = MaterialTheme.colorScheme.primary,
                                topColor = Color.Transparent
                            )
                        }
                    }
                }
            }

            // ================= 1: FOOD & ONLINE ORDERS =================
            1 -> {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MiniInsightCard("Online Food", formatINR(intel.onlineSpend), "${intel.onlineCount} orders", Color(0xFF6366F1), Modifier.weight(1f))
                        MiniInsightCard("Normal Food", formatINR(intel.normalFoodSpend), "${intel.normalFoodCount} tx", Color(0xFF10B981), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MiniInsightCard("Swiggy", formatINR(intel.swiggySpend), "${intel.swiggyCount} orders", Color(0xFFFC8019), Modifier.weight(1f))
                        MiniInsightCard("Zomato", formatINR(intel.zomatoSpend), "${intel.zomatoCount} orders", Color(0xFFE23744), Modifier.weight(1f))
                    }
                }

                item {
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Top Restaurants Ordered From", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            if (intel.topRestaurants.isEmpty()) {
                                Text("No pipe-formatted online order notes found in this range.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                intel.topRestaurants.forEachIndexed { idx, r ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${idx + 1}. ${r.name}", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${r.platform} · ${r.orders} orders · ${formatINR(r.total / r.orders)} avg", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Text(formatINR(r.total), fontWeight = FontWeight.Bold)
                                    }
                                    if (idx < intel.topRestaurants.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            // ================= 2: HABITS & WHAT-IF SIMULATOR =================
            2 -> {
                // What-If Savings Simulator Card
                item {
                    val saveOn = intel.avgMonthlyOnline * (cutOnlinePct / 100f)
                    val saveSn = intel.avgMonthlySnacksTea * (cutSnacksPct / 100f)
                    val saveSh = intel.avgMonthlyShopEnt * (cutShopPct / 100f)
                    val annualSave = (saveOn + saveSn + saveSh) * 12.0

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(Brush.linearGradient(listOf(Color(0xFF1E1B4B), Color(0xFF0F172A), Color(0xFF1E1B4B))))
                            .padding(18.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("WHAT-IF SAVINGS SIMULATOR", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFA5B4FC))
                            Text("${formatINR(annualSave)} / yr", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = Color(0xFF34D399))
                            Text("Projected annual savings based on your monthly averages", style = MaterialTheme.typography.labelSmall, color = Color(0xFFCBD5E1))

                            SimSliderRow("Cut Online Food", cutOnlinePct, saveOn) { cutOnlinePct = it }
                            SimSliderRow("Cut Snacks & Tea", cutSnacksPct, saveSn) { cutSnacksPct = it }
                            SimSliderRow("Cut Shopping & Ent.", cutShopPct, saveSh) { cutShopPct = it }
                        }
                    }
                }

                // Time of Day
                item {
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Spending by Time of Day", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            StackedBarChart(
                                labels = listOf("Morning", "Afternoon", "Evening", "Night"),
                                baseValues = intel.todNormal,
                                topValues = intel.todOnline,
                                baseColor = Color(0xFF64748B),
                                topColor = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // Ticket Size Distribution
                item {
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Transaction Size Distribution", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            val labels = listOf("< ₹50", "₹50–150", "₹150–500", "₹500–2K", "₹2K+")
                            val colors = listOf(Color(0xFF10B981), Color(0xFF0EA5E9), Color(0xFF6366F1), Color(0xFFF59E0B), Color(0xFFEF4444))
                            val maxB = (intel.ticketBucketSums.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
                            labels.forEachIndexed { i, lbl ->
                                HorizontalBarRow(
                                    label = "$lbl (${intel.ticketBucketCounts[i]} tx)",
                                    valueText = formatINR(intel.ticketBucketSums[i]),
                                    fraction = (intel.ticketBucketSums[i] / maxB).toFloat(),
                                    color = colors[i]
                                )
                            }
                        }
                    }
                }

                // Most Frequent Habits
                item {
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Most Frequent Habits", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            intel.topHabits.forEach { h ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(h.title, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                    Text("${h.count}× · ${formatINR(h.total)}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }

            // ================= 3: FORECAST & MOMENTUM =================
            3 -> {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MiniInsightCard("3-Mo Lifestyle", "${formatCompactINR(intel.lifestyleRunRateMo)}/mo", "${formatCompactINR(intel.lifestyleRunRateMo * 12)}/yr", Color(0xFF6366F1), Modifier.weight(1f))
                        MiniInsightCard("3-Mo Total", "${formatCompactINR(intel.totalRunRateMo)}/mo", "${formatCompactINR(intel.totalRunRateMo * 12)}/yr", Color(0xFF0EA5E9), Modifier.weight(1f))
                    }
                }

                item {
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Spend DNA (Essential vs Discretionary)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            val tot = (intel.essentialSpend + intel.discretionarySpend).coerceAtLeast(1.0)
                            val essPct = (intel.essentialSpend / tot).toFloat()
                            val discPct = (intel.discretionarySpend / tot).toFloat()
                            HorizontalBarRow("Essentials (Rent, Bills, Groceries, Transport)", "${formatINR(intel.essentialSpend)} (${(essPct * 100).toInt()}%)", essPct, Color(0xFF10B981))
                            HorizontalBarRow("Discretionary (Dining, Snacks, Shopping, Trips)", "${formatINR(intel.discretionarySpend)} (${(discPct * 100).toInt()}%)", discPct, Color(0xFFF59E0B))
                        }
                    }
                }

                item {
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Category Momentum (Last 3m vs Prior 3m)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            if (intel.momentum.isEmpty()) {
                                Text("Need at least 4 months of data to compute 3-month momentum.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                intel.momentum.forEach { m ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(m.category, fontWeight = FontWeight.SemiBold)
                                            Text("${formatCompactINR(m.priorAvg)}/mo → ${formatCompactINR(m.recentAvg)}/mo", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        val isUp = m.changePct > 0
                                        Text(
                                            "${if (isUp) "↑" else "↓"} ${abs(m.changePct).toInt()}%",
                                            fontWeight = FontWeight.Bold,
                                            color = if (isUp) Color(0xFFEF4444) else Color(0xFF10B981)
                                        )
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                                }
                            }
                        }
                    }
                }

                item {
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Top Largest Single Expenses", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            intel.largestExpenses.take(8).forEach { e ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(e.tx.title.ifBlank { e.parentCategory }, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${e.dateKey} · ${e.parentCategory}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(formatINR(e.tx.amount), fontWeight = FontWeight.Bold, color = Color(0xFFEF4444))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniInsightCard(label: String, value: String, sub: String, accent: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotBlank()) {
                Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SimSliderRow(label: String, pct: Float, monthlySave: Double, onChange: (Float) -> Unit) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White)
            Text("${pct.toInt()}% (Saves ${formatINR(monthlySave)}/mo)", style = MaterialTheme.typography.labelSmall, color = Color(0xFF34D399), fontWeight = FontWeight.Bold)
        }
        Slider(value = pct, onValueChange = onChange, valueRange = 0f..100f, steps = 19)
    }
}
