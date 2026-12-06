package com.ledgekit.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.TxType
import com.ledgekit.app.ui.components.CategoryDonutChart
import com.ledgekit.app.ui.components.DonutSlice
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.viewmodel.FinanceUiState

@Composable
fun AnalyticsScreen(state: FinanceUiState) {
    val catMap = state.categories.associateBy { it.id }
    val expenses = state.filteredTransactions.filter { it.isPaid && it.type == TxType.EXPENSE }
    val totalExp = expenses.sumOf { it.amount }

    // Roll up subcategories into their parent category for clean Donut Chart
    val byParent = expenses
        .groupBy { tx ->
            val cat = catMap[tx.categoryId]
            cat?.parentCategoryId ?: cat?.id ?: -1L
        }
        .map { (parentId, list) ->
            val parent = catMap[parentId]
            DonutSlice(
                label = parent?.name ?: "Other",
                value = list.sumOf { it.amount },
                color = Color(parent?.colorHex ?: 0xFF64748B)
            )
        }
        .sortedByDescending { it.value }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { Text("Spending Analytics", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }

        item {
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                    CategoryDonutChart(slices = byParent, centerLabel = "Total Spent", centerAmount = formatINR(totalExp))
                }
            }
        }

        item { Text("By Parent Category", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }

        items(byParent) { slice ->
            val pct = if (totalExp > 0) ((slice.value / totalExp) * 100).toInt() else 0
            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(slice.color))
                        Text(slice.label, fontWeight = FontWeight.SemiBold)
                    }
                    Text("${formatINR(slice.value)} ($pct%)", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
