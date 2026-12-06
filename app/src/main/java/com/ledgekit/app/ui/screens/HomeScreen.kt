package com.ledgekit.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.CategoryEmojiHelper
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.viewmodel.FinanceUiState
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun HomeScreen(
    state: FinanceUiState,
    onSelectWallet: (Long?) -> Unit,
    onMarkPaid: (TransactionEntity) -> Unit,
    onEditTx: (TransactionEntity) -> Unit,
    onDeleteTx: (TransactionEntity) -> Unit,
    onImportCashewSql: () -> Unit,
    onViewAllTransactions: () -> Unit = {}
) {
    var dialPage by remember { mutableIntStateOf(0) }
    var selectedCategoryFilterId by remember { mutableStateOf<Long?>(null) }
    var searchVisible by remember { mutableStateOf(false) }
    var quickSearch by remember { mutableStateOf("") }

    val dayHeaderFmt = remember { SimpleDateFormat("EEEE, d MMMM", Locale.US) }
    val dayKeyFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }

    val topCategories = remember(state.categories) {
        state.categories.filter { it.parentCategoryId == null && !it.isIncome }
    }
    val pagedCategories = remember(topCategories, dialPage) {
        if (topCategories.isEmpty()) emptyList()
        else {
            val start = (dialPage * 4) % topCategories.size
            (0 until minOf(4, topCategories.size)).map { idx ->
                topCategories[(start + idx) % topCategories.size]
            }
        }
    }

    val filteredList = remember(state.filteredTransactions, state.categories, selectedCategoryFilterId, quickSearch) {
        val catMap = state.categories.associateBy { it.id }
        val q = quickSearch.trim().lowercase()
        state.filteredTransactions.filter { tx ->
            val catMatch = if (selectedCategoryFilterId == null) true else {
                val c = catMap[tx.categoryId]
                tx.categoryId == selectedCategoryFilterId || c?.parentCategoryId == selectedCategoryFilterId
            }
            val searchMatch = if (q.isEmpty()) true else {
                val c = catMap[tx.categoryId]
                tx.title.lowercase().contains(q) ||
                    tx.note.lowercase().contains(q) ||
                    (c?.name ?: "").lowercase().contains(q)
            }
            catMatch && searchMatch
        }
    }

    val groupedByDay = remember(filteredList) {
        val map = linkedMapOf<String, MutableList<TransactionEntity>>()
        for (tx in filteredList) {
            val k = dayKeyFmt.format(Date(tx.dateMillis))
            map.getOrPut(k) { mutableListOf() }.add(tx)
        }
        map.entries.toList()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0D0F14)),
        contentPadding = PaddingValues(bottom = 84.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Top Radial Category Dial Header matching the reference UI
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF161922))
                    .height(196.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width * 0.56f, size.height * 0.14f)
                    val radii = listOf(190.dp.toPx(), 145.dp.toPx(), 102.dp.toPx(), 62.dp.toPx())
                    val ringColors = listOf(
                        Color(0xFF232838),
                        Color(0xFF2D2542),
                        Color(0xFF25324B),
                        Color(0xFF1A1E2B)
                    )
                    radii.forEachIndexed { i, r ->
                        drawCircle(
                            color = ringColors[i],
                            radius = r,
                            center = center,
                            style = Stroke(width = 24.dp.toPx())
                        )
                    }
                }

                // 4 orbiting category medallions
                val positions = listOf(
                    Alignment.TopCenter to PaddingValues(start = 18.dp, top = 22.dp),
                    Alignment.TopEnd to PaddingValues(end = 92.dp, top = 74.dp),
                    Alignment.BottomStart to PaddingValues(start = 112.dp, bottom = 30.dp),
                    Alignment.CenterEnd to PaddingValues(end = 26.dp, top = 12.dp)
                )

                pagedCategories.forEachIndexed { idx, cat ->
                    val (align, pad) = positions[idx % positions.size]
                    val isSelected = selectedCategoryFilterId == cat.id
                    val em = CategoryEmojiHelper.emojiFor(cat.name, null, cat.isIncome)
                    Surface(
                        shape = CircleShape,
                        color = if (isSelected) Color(0xFF6366F1) else Color(0xFF1F2433),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .align(align)
                            .padding(pad)
                            .size(46.dp)
                            .clickable {
                                selectedCategoryFilterId = if (isSelected) null else cat.id
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(em, fontSize = 20.sp)
                        }
                    }
                }

                // Search toggle on top-left
                IconButton(
                    onClick = {
                        searchVisible = !searchVisible
                        if (!searchVisible) quickSearch = ""
                    },
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                ) {
                    Icon(Icons.Default.Search, contentDescription = "Search", tint = Color(0xFF94A3B8))
                }

                // Cycle dial page button on right
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF22283A),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 10.dp)
                        .clickable { dialPage = (dialPage + 1) % 4 }
                ) {
                    Text(
                        text = "›‹",
                        color = Color(0xFFCBD5E1),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }

                // Pagination dots at bottom center
                Row(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(0, 1).forEach { p ->
                        Box(
                            modifier = Modifier
                                .size(if (dialPage % 2 == p) 7.dp else 5.dp)
                                .clip(CircleShape)
                                .background(if (dialPage % 2 == p) Color(0xFF818CF8) else Color(0xFF475569))
                        )
                    }
                }
            }

            if (searchVisible || selectedCategoryFilterId != null) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (selectedCategoryFilterId != null) {
                        val activeCat = state.categories.firstOrNull { it.id == selectedCategoryFilterId }
                        FilterChip(
                            selected = true,
                            onClick = { selectedCategoryFilterId = null },
                            label = { Text("Category: ${activeCat?.name ?: ""}  ✕") }
                        )
                    }
                    if (searchVisible) {
                        OutlinedTextField(
                            value = quickSearch,
                            onValueChange = { quickSearch = it },
                            placeholder = { Text("Search Tea, Petrol, Biryani...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        if (groupedByDay.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF161922)),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "No transactions in this view. Import your Cashew .sql backup or tap + to add an entry.",
                            color = Color(0xFFE2E8F0),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(onClick = onImportCashewSql, modifier = Modifier.fillMaxWidth()) {
                            Text("Import Cashew .sql Backup")
                        }
