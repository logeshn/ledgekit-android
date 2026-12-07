package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.CategoryEmojiHelper
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.ui.components.formatCompactINR
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.formatShortDate
import com.ledgekit.app.viewmodel.FinanceUiState
import java.util.*

private enum class InsightRange(val label: String, val days: Int?) {
    DAYS_7("7D", 7),
    DAYS_30("30D", 30),
    DAYS_90("90D", 90),
    YEAR_1("1Y", 365),
    ALL("All Time", null)
}

private data class InsightBucket(
    val id: String,
    val title: String,
    val subtitle: String,
    val emoji: String,
    val amount: Double,
    val sharePct: Float,
    val accent: Color,
    val txs: List<TransactionEntity>
)

@Composable
fun AnalyticsScreen(state: FinanceUiState) {
    var selectedRange by remember { mutableStateOf(InsightRange.DAYS_30) }
    var activeTab by remember { mutableIntStateOf(0) } // 0=Overview, 1=Categories, 2=Subcategories, 3=Habits & Titles
    var expandedTileId by remember { mutableStateOf<String?>(null) }

    val rangeTxs = remember(state.filteredTransactions, selectedRange) {
        val d = selectedRange.days
        if (d == null) state.filteredTransactions
        else {
            val cutoff = System.currentTimeMillis() - d.toLong() * 86_400_000L
            state.filteredTransactions.filter { it.dateMillis >= cutoff }
        }
    }

    val expenseTxs = remember(rangeTxs) { rangeTxs.filter { it.type == TxType.EXPENSE } }
    val incomeTxs = remember(rangeTxs) { rangeTxs.filter { it.type == TxType.INCOME } }
    val totalExpense = remember(expenseTxs) { expenseTxs.sumOf { it.amount } }
    val totalIncome = remember(incomeTxs) { incomeTxs.sumOf { it.amount } }
    val netFlow = totalIncome - totalExpense
    val savingsRate = if (totalIncome > 0) ((netFlow / totalIncome) * 100.0).toInt() else 0

    val activeDays = remember(expenseTxs) {
        expenseTxs.map {
            val c = Calendar.getInstance().apply { timeInMillis = it.dateMillis }
            "${c.get(Calendar.YEAR)}-${c.get(Calendar.DAY_OF_YEAR)}"
        }.distinct().size.coerceAtLeast(1)
    }
    val avgPerActiveDay = totalExpense / activeDays
    val largestTx = remember(expenseTxs) { expenseTxs.maxByOrNull { it.amount } }
    val weekendTxs = remember(expenseTxs) {
        expenseTxs.filter {
            val dow = Calendar.getInstance().apply { timeInMillis = it.dateMillis }.get(Calendar.DAY_OF_WEEK)
            dow == Calendar.SATURDAY || dow == Calendar.SUNDAY
        }
    }
    val weekdayTxs = remember(expenseTxs) {
        expenseTxs.filter {
            val dow = Calendar.getInstance().apply { timeInMillis = it.dateMillis }.get(Calendar.DAY_OF_WEEK)
            dow != Calendar.SATURDAY && dow != Calendar.SUNDAY
        }
    }

    val catMap = remember(state.categories) { state.categories.associateBy { it.id } }

    // Parent Category Buckets
    val categoryBuckets = remember(expenseTxs, catMap, totalExpense) {
        val grouped = expenseTxs.groupBy { tx ->
            val c = catMap[tx.categoryId]
            c?.parentCategoryId ?: tx.categoryId
        }
        grouped.map { (parentId, list) ->
            val pCat = catMap[parentId]
            val name = pCat?.name ?: "Other"
            val sum = list.sumOf { it.amount }
            val pct = if (totalExpense > 0) (sum / totalExpense).toFloat() else 0f
            InsightBucket(
                id = "cat_$parentId",
                title = name,
                subtitle = "${list.size} txns • Avg ${formatINR(sum / list.size.coerceAtLeast(1))}",
                emoji = CategoryEmojiHelper.emojiFor(name, null, false),
                amount = sum,
                sharePct = pct,
                accent = Color(pCat?.colorHex ?: 0xFF6366F1),
                txs = list.sortedByDescending { it.dateMillis }
            )
        }.sortedByDescending { it.amount }
    }

    // Subcategory Buckets (explicitly breaks down every subcategory with its parent!)
    val subcategoryBuckets = remember(expenseTxs, catMap, totalExpense) {
        val grouped = expenseTxs.groupBy { it.categoryId }
        grouped.map { (catId, list) ->
            val c = catMap[catId]
            val parent = c?.parentCategoryId?.let { catMap[it] }
            val subName = c?.name ?: "General"
            val parentName = parent?.name
            val displayTitle = if (parentName != null) "$parentName › $subName" else "$subName (Direct)"
            val sum = list.sumOf { it.amount }
            val pct = if (totalExpense > 0) (sum / totalExpense).toFloat() else 0f
            InsightBucket(
                id = "sub_$catId",
                title = displayTitle,
                subtitle = "${list.size} txns • ${(pct * 100).toInt()}% of spend • Avg ${formatINR(sum / list.size.coerceAtLeast(1))}",
                emoji = CategoryEmojiHelper.emojiFor(subName, parentName, false),
                amount = sum,
                sharePct = pct,
                accent = Color(c?.colorHex ?: parent?.colorHex ?: 0xFF38BDF8),
                txs = list.sortedByDescending { it.dateMillis }
            )
        }.sortedByDescending { it.amount }
    }

    // Top Titles / Merchants Buckets
    val titleBuckets = remember(expenseTxs, catMap, totalExpense) {
        expenseTxs
            .filter { it.title.isNotBlank() }
            .groupBy { it.title.trim() }
            .map { (t, list) ->
                val sum = list.sumOf { it.amount }
                val sampleCat = catMap[list.first().categoryId]
                val parent = sampleCat?.parentCategoryId?.let { catMap[it] }
                val pct = if (totalExpense > 0) (sum / totalExpense).toFloat() else 0f
                InsightBucket(
                    id = "title_$t",
                    title = t,
                    subtitle = "${list.size}× • Avg ${formatINR(sum / list.size.coerceAtLeast(1))} • ${sampleCat?.name ?: "Other"}",
                    emoji = CategoryEmojiHelper.emojiFor(sampleCat?.name ?: t, parent?.name, false),
                    amount = sum,
                    sharePct = pct,
                    accent = Color(0xFFF59E0B),
                    txs = list.sortedByDescending { it.dateMillis }
                )
            }
            .sortedByDescending { it.amount }
            .take(15)
    }

    // Time of Day Buckets (Morning, Afternoon, Evening, Night)
    val timeOfDayBuckets = remember(expenseTxs, totalExpense) {
        val slots = listOf(
            Triple("tod_morning", "Morning (5 AM – 12 PM)", "🌅") to (5..11),
            Triple("tod_afternoon", "Afternoon (12 PM – 5 PM)", "☀️") to (12..16),
            Triple("tod_evening", "Evening (5 PM – 9 PM)", "🌆") to (17..20),
            Triple("tod_night", "Night (9 PM – 5 AM)", "🌙") to null
        )
        slots.map { (meta, range) ->
            val list = expenseTxs.filter { tx ->
                val hr = Calendar.getInstance().apply { timeInMillis = tx.dateMillis }.get(Calendar.HOUR_OF_DAY)
                if (range != null) hr in range else (hr >= 21 || hr < 5)
            }
            val sum = list.sumOf { it.amount }
            val pct = if (totalExpense > 0) (sum / totalExpense).toFloat() else 0f
            InsightBucket(
                id = meta.first,
                title = meta.second,
                subtitle = "${list.size} txns • ${(pct * 100).toInt()}% of spend",
                emoji = meta.third,
                amount = sum,
                sharePct = pct,
                accent = Color(0xFFA78BFA),
                txs = list.sortedByDescending { it.dateMillis }
            )
        }
    }

    // Day of Week Buckets
    val weekdayBuckets = remember(expenseTxs, totalExpense) {
        val days = listOf(
            Calendar.MONDAY to "Monday",
            Calendar.TUESDAY to "Tuesday",
            Calendar.WEDNESDAY to "Wednesday",
            Calendar.THURSDAY to "Thursday",
            Calendar.FRIDAY to "Friday",
            Calendar.SATURDAY to "Saturday",
            Calendar.SUNDAY to "Sunday"
        )
        days.map { (dow, name) ->
            val list = expenseTxs.filter {
                Calendar.getInstance().apply { timeInMillis = it.dateMillis }.get(Calendar.DAY_OF_WEEK) == dow
            }
            val sum = list.sumOf { it.amount }
            val pct = if (totalExpense > 0) (sum / totalExpense).toFloat() else 0f
            InsightBucket(
                id = "dow_$dow",
                title = name,
                subtitle = "${list.size} txns • Avg ${formatINR(sum / list.size.coerceAtLeast(1))}",
                emoji = if (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) "🎉" else "📅",
                amount = sum,
                sharePct = pct,
                accent = Color(0xFF34D399),
                txs = list.sortedByDescending { it.dateMillis }
            )
        }
    }

    // KPI Tiles for Overview (all clickable to load transactions right underneath)
    val kpiBuckets = remember(expenseTxs, incomeTxs, weekendTxs, weekdayTxs, largestTx, totalExpense, totalIncome, netFlow, avgPerActiveDay, savingsRate) {
        listOf(
            InsightBucket(
                id = "kpi_expense",
                title = "Total Spend",
                subtitle = "${expenseTxs.size} expenses • Avg ${formatINR(avgPerActiveDay)}/active day",
                emoji = "💸",
                amount = totalExpense,
                sharePct = 1f,
                accent = Color(0xFFFF5A5F),
                txs = expenseTxs.sortedByDescending { it.dateMillis }
            ),
            InsightBucket(
                id = "kpi_income",
                title = "Total Income",
                subtitle = "${incomeTxs.size} entries • Savings rate $savingsRate%",
                emoji = "💰",
                amount = totalIncome,
                sharePct = 1f,
                accent = Color(0xFF22C55E),
                txs = incomeTxs.sortedByDescending { it.dateMillis }
            ),
            InsightBucket(
                id = "kpi_largest",
                title = "Largest Expense",
                subtitle = largestTx?.title?.ifBlank { "Single transaction" } ?: "No expenses",
                emoji = "🔥",
                amount = largestTx?.amount ?: 0.0,
                sharePct = if (totalExpense > 0 && largestTx != null) (largestTx.amount / totalExpense).toFloat() else 0f,
                accent = Color(0xFFF97316),
                txs = listOfNotNull(largestTx)
            ),
            InsightBucket(
                id = "kpi_weekend",
                title = "Weekend Spend",
                subtitle = "${weekendTxs.size} txns vs ${weekdayTxs.size} weekday txns",
                emoji = "🗓️",
                amount = weekendTxs.sumOf { it.amount },
                sharePct = if (totalExpense > 0) (weekendTxs.sumOf { it.amount } / totalExpense).toFloat() else 0f,
                accent = Color(0xFF818CF8),
                txs = weekendTxs.sortedByDescending { it.dateMillis }
            )
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0D12)),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Detailed Insights",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    "Tap any tile below to inspect its transactions right underneath.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF94A3B8)
                )

                // Range Filter Chips
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(InsightRange.entries) { r ->
                        FilterChip(
                            selected = selectedRange == r,
                            onClick = {
                                selectedRange = r
                                expandedTileId = null
                            },
                            label = { Text(r.label, fontSize = 12.sp) }
                        )
                    }
                }

                // Insight Section Tabs
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val tabs = listOf("Overview", "Categories", "Subcategories", "Habits & Titles")
                    items(tabs.indices.toList()) { idx ->
                        FilterChip(
                            selected = activeTab == idx,
                            onClick = {
                                activeTab = idx
                                expandedTileId = null
                            },
                            label = { Text(tabs[idx], fontSize = 12.sp, fontWeight = if (activeTab == idx) FontWeight.Bold else FontWeight.Normal) }
                        )
                    }
                }
            }
        }

        when (activeTab) {
            0 -> {
                // Overview: KPIs + Top 5 Subcategories + Top 5 Categories
                item {
                    SectionLabel("Key Metrics (tap to view transactions)")
                }
                items(kpiBuckets, key = { it.id }) { bucket ->
                    ExpandableInsightTile(
                        bucket = bucket,
                        isExpanded = expandedTileId == bucket.id,
                        onToggle = { expandedTileId = if (expandedTileId == bucket.id) null else bucket.id },
                        state = state
                    )
                }

                item {
                    Spacer(Modifier.height(4.dp))
                    SectionLabel("Top Subcategories (${subcategoryBuckets.size})")
                }
                items(subcategoryBuckets.take(5), key = { "ov_${it.id}" }) { bucket ->
                    val keyId = "ov_${bucket.id}"
                    ExpandableInsightTile(
                        bucket = bucket,
                        isExpanded = expandedTileId == keyId,
                        onToggle = { expandedTileId = if (expandedTileId == keyId) null else keyId },
                        state = state
                    )
                }
            }
            1 -> {
                item {
                    SectionLabel("All Categories (${categoryBuckets.size})")
                }
                if (categoryBuckets.isEmpty()) {
                    item { EmptyInsightCard() }
                } else {
                    items(categoryBuckets, key = { it.id }) { bucket ->
                        ExpandableInsightTile(
                            bucket = bucket,
                            isExpanded = expandedTileId == bucket.id,
                            onToggle = { expandedTileId = if (expandedTileId == bucket.id) null else bucket.id },
                            state = state
                        )
                    }
                }
            }
            2 -> {
                item {
                    SectionLabel("Subcategory Breakdown (${subcategoryBuckets.size})")
                }
                if (subcategoryBuckets.isEmpty()) {
                    item { EmptyInsightCard() }
                } else {
                    items(subcategoryBuckets, key = { it.id }) { bucket ->
                        ExpandableInsightTile(
                            bucket = bucket,
                            isExpanded = expandedTileId == bucket.id,
                            onToggle = { expandedTileId = if (expandedTileId == bucket.id) null else bucket.id },
                            state = state
                        )
                    }
                }
            }
            3 -> {
                item { SectionLabel("Top Titles & Merchants") }
                items(titleBuckets, key = { it.id }) { bucket ->
                    ExpandableInsightTile(
                        bucket = bucket,
                        isExpanded = expandedTileId == bucket.id,
                        onToggle = { expandedTileId = if (expandedTileId == bucket.id) null else bucket.id },
                        state = state
                    )
                }

                item {
                    Spacer(Modifier.height(6.dp))
                    SectionLabel("Spend by Time of Day")
                }
                items(timeOfDayBuckets, key = { it.id }) { bucket ->
                    ExpandableInsightTile(
                        bucket = bucket,
                        isExpanded = expandedTileId == bucket.id,
                        onToggle = { expandedTileId = if (expandedTileId == bucket.id) null else bucket.id },
                        state = state
                    )
                }

                item {
                    Spacer(Modifier.height(6.dp))
                    SectionLabel("Spend by Day of Week")
                }
                items(weekdayBuckets, key = { it.id }) { bucket ->
                    ExpandableInsightTile(
                        bucket = bucket,
                        isExpanded = expandedTileId == bucket.id,
                        onToggle = { expandedTileId = if (expandedTileId == bucket.id) null else bucket.id },
                        state = state
                    )
                }
            }
        }

        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = Color(0xFF94A3B8),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
    )
}

@Composable
private fun EmptyInsightCard() {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF151922),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            "No expense data in this range.",
            color = Color(0xFF94A3B8),
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
private fun ExpandableInsightTile(
    bucket: InsightBucket,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    state: FinanceUiState
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF151922),
        border = BorderStroke(
            width = if (isExpanded) 1.5.dp else 0.7.dp,
            color = if (isExpanded) bucket.accent else Color(0xFF23293A)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle() }
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = bucket.accent.copy(alpha = 0.2f),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(bucket.emoji, fontSize = 19.sp)
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = bucket.title,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = bucket.subtitle,
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatINR(bucket.amount),
                        color = bucket.accent,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (isExpanded) "Collapse" else "Expand",
                        tint = Color(0xFF94A3B8),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Share progress bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(Color(0xFF23293A))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(bucket.sharePct.coerceIn(0.02f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(99.dp))
                        .background(bucket.accent)
                )
            }

            // Inline Drill-Down Data loaded directly next to / below the clicked tile
            if (isExpanded) {
                HorizontalDivider(color = Color(0xFF23293A), thickness = 1.dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Matching Transactions (${bucket.txs.size})",
                        color = Color(0xFFCBD5E1),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(
                        onClick = onToggle,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.height(24.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF94A3B8), modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Hide", fontSize = 11.sp, color = Color(0xFF94A3B8))
                    }
                }

                if (bucket.txs.isEmpty()) {
                    Text("No transactions in this bucket.", fontSize = 12.sp, color = Color(0xFF64748B))
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        bucket.txs.take(25).forEach { tx ->
                            val catName = state.categoryDisplayName(tx.categoryId)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF1D2230))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = tx.title.ifBlank { catName },
                                        color = Color(0xFFF1F5F9),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$catName • ${formatShortDate(tx.dateMillis)}",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (tx.note.isNotBlank()) {
                                        Text(
                                            text = tx.note,
                                            color = Color(0xFF64748B),
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = formatINR(tx.amount),
                                    color = if (tx.type == TxType.INCOME) Color(0xFF22C55E) else Color(0xFFFF6B6B),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (bucket.txs.size > 25) {
                            Text(
                                text = "+ ${bucket.txs.size - 25} more transactions",
                                fontSize = 11.sp,
                                color = Color(0xFF818CF8),
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            )
                        }
                    }
                }
            }
        }
    }
}
