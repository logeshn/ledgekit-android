package com.ledgekit.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import com.ledgekit.app.ui.theme.D3SpringPreset
import com.ledgekit.app.ui.theme.D3Springs
import com.ledgekit.app.ui.theme.D3Colors
import com.ledgekit.app.ui.theme.LedgeKitDesign

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.effectiveAmountPaise
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.formatShortDate
import com.ledgekit.app.viewmodel.FinanceUiState
import kotlin.math.roundToInt

internal enum class InsightRange(val label: String, val days: Int?) {
    THIS_MONTH("This Month", null),
    DAYS_7("Last 7 days", 7),
    DAYS_30("Last 30 days", 30),
    DAYS_90("Last 90 days", 90),
    YEAR_1("Last 365 days", 365),
    ALL("All Time", null)
}

internal data class SubcategoryTreeNode(
    val id: String,
    val name: String,
    val emoji: String,
    val iconKey: String? = null,
    val amount: Double,
    val pctOfCategory: Int,
    val txCount: Int,
    val txs: List<TransactionEntity>
)

internal data class CategoryTreeNode(
    val id: String,
    val name: String,
    val emoji: String,
    val iconKey: String? = null,
    val amount: Double,
    val pctOfOutgoing: Int,
    val ringFraction: Float,
    val txCount: Int,
    val txs: List<TransactionEntity>,
    val subcategories: List<SubcategoryTreeNode>
)


@Composable
internal fun SimSliderRow(label: String, pct: Float, monthlySave: Double, currencySymbol: String = "₹", onChange: (Float) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = LedgeKitDesign.colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text("${pct.roundToInt()}% (Saves ${formatINR(monthlySave, currencySymbol)}/mo)", color = LedgeKitDesign.colors.textInfo, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Slider(value = pct, onValueChange = onChange, valueRange = 0f..100f, steps = 19)
    }
}

@Composable
internal fun MiniStatCard(title: String, value: String, badge: String, badgeColor: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = LedgeKitDesign.colors.surfacePrimary,
        border = BorderStroke(0.7.dp, LedgeKitDesign.colors.borderPrimary),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = LedgeKitDesign.colors.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                Text(badge, color = badgeColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Text(value, color = LedgeKitDesign.colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun KpiCard(title: String, value: String, sub: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = LedgeKitDesign.colors.surfacePrimary,
        border = BorderStroke(0.8.dp, LedgeKitDesign.colors.borderPrimary),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = LedgeKitDesign.colors.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Text(value, color = accent, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = Color(0xFF64748B), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun CategoryTreeSection(
    node: CategoryTreeNode,
    expandedTileId: String?,
    onToggleTile: (String) -> Unit,
    state: FinanceUiState,
    currencySymbol: String = "₹"
) {
    val isParentExpanded = expandedTileId == node.id
    var ringRevealed by remember(node.id) { mutableStateOf(false) }
    LaunchedEffect(node.id) { ringRevealed = true }
    val animatedRing by animateFloatAsState(
        targetValue = if (ringRevealed) node.ringFraction else 0f,
        animationSpec = D3Springs.spec(D3SpringPreset.SETTLE),
        label = "catRing_${node.id}"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(D3Springs.spec(D3SpringPreset.SETTLE))
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { onToggleTile(node.id) }
                .padding(vertical = 6.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(modifier = Modifier.size(54.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeW = 3.dp.toPx()
                    val inset = strokeW / 2f
                    val arcSize = Size(size.width - strokeW, size.height - strokeW)
                    drawArc(Color(0xFF282E42), -90f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(strokeW))
                    drawArc(Color(0xFF94A3B8), -90f, 360f * animatedRing, false, Offset(inset, inset), arcSize, style = Stroke(strokeW, cap = StrokeCap.Round))
                }
                Surface(shape = CircleShape, color = Color(0xFF282E42), modifier = Modifier.size(44.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        CategoryIconBadge(
                            iconKey = node.iconKey,
                            fallbackEmoji = node.emoji,
                            categoryName = node.name,
                            size = 34.dp,
                            emojiFontSize = 21.sp
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(node.name, color = LedgeKitDesign.colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${node.pctOfOutgoing}% of outgoing", color = LedgeKitDesign.colors.textSecondary, fontSize = 12.sp)
            }

            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("▾ ${formatINR(node.amount, currencySymbol)}", color = Color(0xFFFF6B6B), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("${node.txCount} transactions", color = LedgeKitDesign.colors.textSecondary, fontSize = 12.sp)
            }
        }

        if (isParentExpanded) {
            InlineTxDrillDown("${node.name} Transactions (${node.txs.size})", node.txs, state, currencySymbol) { onToggleTile(node.id) }
        }

        node.subcategories.forEachIndexed { idx, sub ->
            val isLast = idx == node.subcategories.lastIndex
            val isSubExpanded = expandedTileId == sub.id

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min).clickable { onToggleTile(sub.id) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Canvas(modifier = Modifier.width(58.dp).fillMaxHeight()) {
                        val lineX = 27.dp.toPx()
                        val midY = size.height * 0.42f
                        val branchColor = Color(0xFF2E3446)
                        val strokeW = 2.dp.toPx()
                        drawLine(branchColor, Offset(lineX, 0f), Offset(lineX, if (isLast) midY - 6.dp.toPx() else size.height), strokeW)
                        val path = Path().apply {
                            moveTo(lineX, midY - 8.dp.toPx())
                            quadraticTo(lineX, midY, lineX + 10.dp.toPx(), midY)
                            lineTo(size.width - 4.dp.toPx(), midY)
                        }
                        drawPath(path, branchColor, style = Stroke(strokeW, cap = StrokeCap.Round))
                    }

                    Row(
                        modifier = Modifier.weight(1f).padding(vertical = 6.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFF202536)) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CategoryIconBadge(
                                        iconKey = sub.iconKey,
                                        fallbackEmoji = sub.emoji,
                                        categoryName = sub.name,
                                        parentName = node.name,
                                        size = 18.dp,
                                        emojiFontSize = 13.sp
                                    )
                                    Text(
                                        text = sub.name,
                                        color = LedgeKitDesign.colors.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text("${sub.pctOfCategory}% of category", color = LedgeKitDesign.colors.textSecondary, fontSize = 12.sp)
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("▾ ${formatINR(sub.amount, currencySymbol)}", color = Color(0xFFFF6B6B), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("${sub.txCount} transactions", color = LedgeKitDesign.colors.textSecondary, fontSize = 12.sp)
                        }
                    }
                }

                if (isSubExpanded) {
                    Box(modifier = Modifier.padding(start = 54.dp, bottom = 6.dp)) {
                        InlineTxDrillDown("${sub.name} (${sub.txs.size})", sub.txs, state, currencySymbol) { onToggleTile(sub.id) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun InlineTxDrillDown(
    title: String,
    txs: List<TransactionEntity>,
    state: FinanceUiState,
    currencySymbol: String = "₹",
    onHide: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = LedgeKitDesign.colors.surfacePrimary,
        border = BorderStroke(0.8.dp, Color(0xFF2B3245)),
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = LedgeKitDesign.colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = onHide, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp), modifier = Modifier.height(24.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Hide", tint = LedgeKitDesign.colors.textSecondary, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Hide", fontSize = 11.sp, color = LedgeKitDesign.colors.textSecondary)
                }
            }
            txs.take(25).forEach { tx ->
                val catName = state.categoryDisplayName(tx.categoryId)
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(LedgeKitDesign.colors.surfaceSecondary).padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(tx.title.ifBlank { catName }, color = LedgeKitDesign.colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("$catName • ${formatShortDate(tx.dateMillis)}", color = LedgeKitDesign.colors.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (tx.note.isNotBlank()) Text(tx.note, color = Color(0xFF64748B), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(formatINR(Money.fromPaise(tx.effectiveAmountPaise), currencySymbol), color = if (tx.type == TxType.INCOME) Color(0xFF22C55E) else Color(0xFFFF6B6B), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (txs.size > 25) {
                Text("+ ${txs.size - 25} more transactions", fontSize = 11.sp, color = D3Colors.SignalBright, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }
}

@Composable
internal fun SectionLabel(text: String) {
    Text(text = text, color = LedgeKitDesign.colors.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp, bottom = 2.dp))
}

@Composable
internal fun EmptyInsightCard(msg: String = "No expense data in this range.") {
    Surface(shape = RoundedCornerShape(16.dp), color = LedgeKitDesign.colors.surfacePrimary, modifier = Modifier.fillMaxWidth()) {
        Text(msg, color = LedgeKitDesign.colors.textSecondary, modifier = Modifier.padding(16.dp))
    }
}
