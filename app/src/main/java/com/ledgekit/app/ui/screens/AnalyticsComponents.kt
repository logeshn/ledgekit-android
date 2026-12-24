package com.ledgekit.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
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
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.effectiveAmountPaise
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.formatShortDate
import com.ledgekit.app.ui.theme.D3Colors
import com.ledgekit.app.ui.theme.D3SpringPreset
import com.ledgekit.app.ui.theme.D3Springs
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.viewmodel.FinanceUiState
import kotlin.math.roundToInt
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape

enum class InsightRange(val label: String, val days: Int?) {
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
            Text(label, color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.Medium)
            Text("${pct.roundToInt()}% (Saves ${formatINR(monthlySave, currencySymbol)}/mo)", color = LedgeKitDesign.colors.textInfo, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
        }
        Slider(value = pct, onValueChange = onChange, valueRange = 0f..100f, steps = 19)
    }
}

@Composable
internal fun MiniStatCard(title: String, value: String, badge: String, badgeColor: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = LedgeKitDesign.colors.surfacePrimary,
        border = BorderStroke(0.7.dp, LedgeKitDesign.colors.borderPrimary),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.MicroSm.fontSize, fontWeight = FontWeight.SemiBold)
                Text(badge, color = badgeColor, fontSize = LedgeKitTextStyles.MicroSm.fontSize, fontWeight = FontWeight.SemiBold)
            }
            Text(value, color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            Text(title, color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.Medium)
            Text(value, color = accent, fontSize = LedgeKitTextStyles.Body3.fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = LedgeKitDesign.colors.textTertiary, fontSize = LedgeKitTextStyles.MicroSm.fontSize, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun CategoryTreeSection(
    node: CategoryTreeNode,
    expandedTileId: String?,
    onToggleTile: (String) -> Unit,
    state: FinanceUiState,
    currencySymbol: String = "₹",
    accentColor: Color = LedgeKitDesign.colors.actionPrimary
) {
    val cs = LedgeKitDesign.colors
    val treeLineColor = if (cs.isDark) CoreColors.Grayscale700 else CoreColors.Grayscale200
    val isParentExpanded = expandedTileId == node.id
    var ringRevealed by remember(node.id) { mutableStateOf(false) }
    LaunchedEffect(node.id) { ringRevealed = true }
    val animatedRing by animateFloatAsState(
        targetValue = if (ringRevealed) node.ringFraction else 0f,
        animationSpec = D3Springs.spec(D3SpringPreset.SETTLE),
        label = "catRing_${node.id}"
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(D3Springs.spec(D3SpringPreset.SETTLE))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onToggleTile(node.id) }
                    .padding(vertical = 4.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(modifier = Modifier.size(50.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeW = 3.dp.toPx()
                        val inset = strokeW / 2f
                        val arcSize = Size(size.width - strokeW, size.height - strokeW)
                        drawArc(cs.borderPrimary, -90f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(strokeW))
                        drawArc(accentColor, -90f, 360f * animatedRing, false, Offset(inset, inset), arcSize, style = Stroke(strokeW, cap = StrokeCap.Round))
                    }
                    Surface(
                        shape = CircleShape,
                        color = cs.surfaceSecondary,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            CategoryIconBadge(
                                iconKey = node.iconKey,
                                fallbackEmoji = node.emoji,
                                categoryName = node.name,
                                size = 30.dp,
                                emojiFontSize = LedgeKitTextStyles.Title2.fontSize
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = node.name,
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Body3.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${node.pctOfOutgoing}% of outgoing",
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize
                    )
                }

                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "▾ ${formatINR(node.amount, currencySymbol)}",
                        color = cs.textError,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${node.txCount} transactions",
                        color = cs.textTertiary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize
                    )
                }
            }

            if (isParentExpanded) {
                InlineTxDrillDown("${node.name} Transactions (${node.txs.size})", node.txs, state, currencySymbol) { onToggleTile(node.id) }
            }

            if (node.subcategories.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
            }

            node.subcategories.forEachIndexed { idx, sub ->
                val isLast = idx == node.subcategories.lastIndex
                val isSubExpanded = expandedTileId == sub.id

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Canvas(modifier = Modifier.width(34.dp).fillMaxHeight()) {
                            val lineX = 15.dp.toPx()
                            val midY = size.height * 0.5f
                            val strokeW = 1.8.dp.toPx()
                            val curveR = 9.dp.toPx()
                            drawLine(
                                color = treeLineColor,
                                start = Offset(lineX, 0f),
                                end = Offset(lineX, if (isLast) (midY - curveR).coerceAtLeast(0f) else size.height),
                                strokeWidth = strokeW
                            )
                            val path = Path().apply {
                                moveTo(lineX, (midY - curveR).coerceAtLeast(0f))
                                quadraticTo(lineX, midY, lineX + curveR, midY)
                                lineTo(size.width - 2.dp.toPx(), midY)
                            }
                            drawPath(path, treeLineColor, style = Stroke(strokeW, cap = StrokeCap.Round))
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = cs.surfaceSecondary,
                            border = BorderStroke(1.dp, cs.borderPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onToggleTile(sub.id) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = cs.surfacePrimary,
                                    border = BorderStroke(1.dp, cs.borderPrimary),
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        CategoryIconBadge(
                                            iconKey = sub.iconKey,
                                            fallbackEmoji = sub.emoji,
                                            categoryName = sub.name,
                                            parentName = node.name,
                                            size = 18.dp,
                                            emojiFontSize = LedgeKitTextStyles.Body6.fontSize
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = sub.name,
                                            color = cs.textPrimary,
                                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = cs.surfacePrimary,
                                            border = BorderStroke(0.8.dp, cs.borderPrimary)
                                        ) {
                                            Text(
                                                text = "${sub.pctOfCategory}%",
                                                color = cs.textSecondary,
                                                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(3.5.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(cs.borderPrimary)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth((sub.pctOfCategory / 100f).coerceIn(0.04f, 1f))
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(accentColor)
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "▾ ${formatINR(sub.amount, currencySymbol)}",
                                        color = cs.textError,
                                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${sub.txCount} tx ›",
                                        color = cs.textTertiary,
                                        fontSize = LedgeKitTextStyles.Micro.fontSize
                                    )
                                }
                            }
                        }
                    }

                    if (isSubExpanded) {
                        Box(modifier = Modifier.padding(start = 34.dp, bottom = 6.dp)) {
                            InlineTxDrillDown("${sub.name} (${sub.txs.size})", sub.txs, state, currencySymbol) { onToggleTile(sub.id) }
                        }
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
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = cs.textSecondary, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = onHide, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp), modifier = Modifier.height(24.dp), colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) {
                    Icon(Icons.Default.Close, contentDescription = "Hide", tint = cs.textSecondary, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Hide", fontSize = LedgeKitTextStyles.Micro.fontSize, color = cs.textSecondary)
                }
            }
            txs.take(25).forEach { tx ->
                val catName = state.categoryDisplayName(tx.categoryId)
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(cs.surfaceSecondary).padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(tx.title.ifBlank { catName }, color = cs.textPrimary, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("$catName • ${formatShortDate(tx.dateMillis)}", color = cs.textSecondary, fontSize = LedgeKitTextStyles.Micro.fontSize, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (tx.note.isNotBlank()) Text(tx.note, color = cs.textTertiary, fontSize = LedgeKitTextStyles.MicroSm.fontSize, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(formatINR(Money.fromPaise(tx.effectiveAmountPaise), currencySymbol), color = if (tx.type == TxType.INCOME) cs.textSuccess else cs.textError, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                }
            }
            if (txs.size > 25) {
                Text("+ ${txs.size - 25} more transactions", fontSize = LedgeKitTextStyles.Micro.fontSize, color = D3Colors.SignalBright, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }
}

@Composable
internal fun SectionLabel(text: String) {
    Text(text = text, color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp, bottom = 2.dp))
}

@Composable
internal fun EmptyInsightCard(msg: String = "No expense data in this range.") {
    Surface(shape = RoundedCornerShape(16.dp), color = LedgeKitDesign.colors.surfacePrimary, border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary), modifier = Modifier.fillMaxWidth()) {
        Text(msg, color = LedgeKitDesign.colors.textSecondary, modifier = Modifier.padding(16.dp))
    }
}
