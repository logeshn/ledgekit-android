package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import com.ledgekit.app.data.FeatureFlagsStore
import com.ledgekit.app.data.LedgerQueries
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.effectiveAmountPaise
import com.ledgekit.app.ui.components.LedgeKitAnimatedAmount
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.components.d3SpringPress
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.viewmodel.FinanceUiState

internal data class HomePalette(
    val bgCanvas: Color,
    val s1: Color,
    val s2: Color,
    val trk: Color,
    val bd: Color,
    val bd2: Color,
    val dv: Color,
    val txPrimary: Color,
    val txSecondary: Color,
    val ac: Color,
    val act: Color,
    val acs: Color,
    val ok: Color,
    val okBg: Color,
    val warn: Color,
    val warnBg: Color,
    val er: Color,
    val erBg: Color,
    val inv: Color,
    val onInv: Color
)

@Composable
internal fun homePalette(isDark: Boolean): HomePalette = HomePalette(
    bgCanvas = if (isDark) Color(0xFF0E1020) else Color(0xFFF5F6FB),
    s1 = if (isDark) Color(0xFF181B33) else Color(0xFFFFFFFF),
    s2 = if (isDark) Color(0xFF232748) else Color(0xFFEEF0FA),
    trk = if (isDark) Color(0xFF14172B) else Color(0xFFECEEF6),
    bd = if (isDark) Color(0xFF262B4E) else Color(0xFFE8EBF5),
    bd2 = if (isDark) Color(0xFF3A416E) else Color(0xFFD8DCEB),
    dv = if (isDark) Color(0xFF24294A) else Color(0xFFECEEF6),
    txPrimary = if (isDark) Color(0xFFF2F3FA) else Color(0xFF11142B),
    txSecondary = if (isDark) Color(0xFFA7ACC6) else Color(0xFF5B6075),
    ac = LedgeKitDesign.colors.actionPrimary,
    act = if (isDark) Color(0xFF8EA0FF) else Color(0xFF2A3FB8),
    acs = if (isDark) Color(0xFF26306B) else Color(0xFFDDE3FF),
    ok = if (isDark) Color(0xFF3DD68C) else Color(0xFF17795A),
    okBg = if (isDark) Color(0x243DD68C) else Color(0xFFE6F6F0),
    warn = if (isDark) Color(0xFFFBBF24) else Color(0xFFB45309),
    warnBg = if (isDark) Color(0x26FBBF24) else Color(0xFFFEF3C7),
    er = if (isDark) Color(0xFFFF8A8A) else Color(0xFFC23636),
    erBg = if (isDark) Color(0x24FF8A8A) else Color(0xFFFDECEC),
    inv = if (isDark) Color(0xFFF2F3FA) else Color(0xFF11142B),
    onInv = if (isDark) Color(0xFF0E1020) else Color(0xFFFFFFFF)
)

@Composable
internal fun HomeWalletStrip(
    state: FinanceUiState,
    palette: HomePalette,
    onSelectWallet: (Long?) -> Unit
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "all_wallets_card") {
            val incomeEnabled by FeatureFlagsStore.incomeTrackingFlow(LocalContext.current).collectAsState()
            val debtInTracker by FeatureFlagsStore.debtInExpenseTrackerFlow(LocalContext.current).collectAsState()
            val allSelected = state.selectedWalletId == null
            val allBalWithConfig = if (debtInTracker) {
                state.totalBalance
            } else {
                val balMap = LedgerQueries.walletBalancesPaise(
                    wallets = state.wallets,
                    transactions = state.transactions,
                    includeDebt = false
                )
                val primarySym = state.totalBalanceCurrencySymbol
                state.wallets
                    .filter { it.currencySymbol.ifBlank { primarySym } == primarySym }
                    .sumOf { balMap[it.id] ?: it.initialBalancePaise } / 100.0
            }
            val allDisplayAmt = if (incomeEnabled) allBalWithConfig else (LedgerQueries.expensePaise(state.transactions) / 100.0)
            val allNeg = incomeEnabled && allDisplayAmt < 0.0
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.s1,
                border = BorderStroke(
                    width = if (allSelected) 1.5.dp else 1.dp,
                    color = if (allSelected) palette.ac else palette.bd
                ),
                modifier = Modifier
                    .width(168.dp)
                    .d3SpringPress(pressedScale = 0.97f) { onSelectWallet(null) }
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "All Wallets",
                            color = if (allSelected) palette.act else palette.txSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (allSelected) palette.ac else palette.bd2)
                        )
                    }
                    LedgeKitAnimatedAmount(
                        amount = allDisplayAmt,
                        prefix = "",
                        formatter = { formatINR(it, state.totalBalanceCurrencySymbol) },
                        color = if (incomeEnabled && allNeg) palette.er else palette.txPrimary,
                        style = LedgeKitTextStyles.Body1.copy(
                            fontSize = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.4).sp
                        )
                    )
                    Text(
                        text = if (incomeEnabled) "${state.transactions.size} entries" else "Total spent (expense-only)",
                        color = palette.txSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        items(state.wallets, key = { it.id }) { w ->
            val isSelected = state.selectedWalletId == w.id
            val incomeEnabled by FeatureFlagsStore.incomeTrackingFlow(LocalContext.current).collectAsState()
            val debtInTracker by FeatureFlagsStore.debtInExpenseTrackerFlow(LocalContext.current).collectAsState()
            val wTxCount = state.transactions.count {
                (it.walletId == w.id || it.toWalletId == w.id) &&
                    (debtInTracker || (it.type != TxType.LENT && it.type != TxType.BORROWED))
            }
            val wHasLoans = debtInTracker && state.transactions.any {
                it.walletId == w.id &&
                    LedgerQueries.isCounted(it) &&
                    (it.type == TxType.LENT || it.type == TxType.BORROWED)
            }
            val wBal = if (incomeEnabled) {
                val balMap = LedgerQueries.walletBalancesPaise(
                    wallets = listOf(w),
                    transactions = state.transactions,
                    includeDebt = debtInTracker
                )
                (balMap[w.id] ?: w.initialBalancePaise) / 100.0
            } else {
                LedgerQueries.expensePaise(state.transactions.filter { it.walletId == w.id }) / 100.0
            }
            val isNeg = incomeEnabled && wBal < 0.0
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.s1,
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) palette.ac else palette.bd
                ),
                modifier = Modifier
                    .width(168.dp)
                    .d3SpringPress(pressedScale = 0.97f) {
                        onSelectWallet(if (isSelected) null else w.id)
                    }
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = w.name,
                            color = if (isSelected) palette.act else palette.txSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) palette.ac else palette.bd2)
                        )
                    }
                    LedgeKitAnimatedAmount(
                        amount = wBal,
                        prefix = "",
                        formatter = { formatINR(it, w.currencySymbol.ifBlank { "₹" }) },
                        color = if (isNeg) palette.er else palette.txPrimary,
                        style = LedgeKitTextStyles.Body1.copy(
                            fontSize = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.4).sp
                        )
                    )
                    Text(
                        text = if (wHasLoans) "$wTxCount tx • loans" else "$wTxCount entries",
                        color = palette.txSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun HomeLentBorrowedRow(
    lentTotal: Double,
    lentCount: Int,
    borrowedTotal: Double,
    borrowedCount: Int,
    currencySymbol: String,
    palette: HomePalette
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = palette.s1,
            border = BorderStroke(1.dp, palette.bd),
            modifier = Modifier.weight(1f)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Lent",
                        color = palette.txSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(shape = RoundedCornerShape(999.dp), color = palette.okBg) {
                        Text(
                            text = if (lentCount > 0) "To receive · $lentCount" else "To receive",
                            color = palette.ok,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = formatINR(lentTotal, currencySymbol),
                    color = palette.ok,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = palette.s1,
            border = BorderStroke(1.dp, palette.bd),
            modifier = Modifier.weight(1f)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Borrowed",
                        color = palette.txSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(shape = RoundedCornerShape(999.dp), color = palette.erBg) {
                        Text(
                            text = if (borrowedCount > 0) "To pay · $borrowedCount" else "To pay",
                            color = palette.er,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = formatINR(borrowedTotal, currencySymbol),
                    color = palette.er,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun HomeNetTrendCard(
    state: FinanceUiState,
    endOfTodayMillis: Long,
    palette: HomePalette
) {
    val activeWallet = state.wallets.firstOrNull { it.id == state.selectedWalletId }
    val incomeEnabled by FeatureFlagsStore.incomeTrackingFlow(LocalContext.current).collectAsState()
    val activeBalanceValue = if (incomeEnabled) {
        activeWallet?.let { state.walletBalance(it) } ?: state.totalBalance
    } else {
        val scoped = activeWallet?.let { w -> state.transactions.filter { it.walletId == w.id } } ?: state.transactions
        LedgerQueries.expensePaise(scoped) / 100.0
    }
    val activeBalanceSym = activeWallet?.currencySymbol?.ifBlank { "₹" } ?: state.totalBalanceCurrencySymbol
    val points = remember(state.filteredTransactions, state.selectedWalletId, endOfTodayMillis) {
        val recent = state.filteredTransactions
            .filter { it.isPaid && it.dateMillis <= endOfTodayMillis }
            .sortedByDescending { it.dateMillis }
            .take(16)
            .reversed()
        if (recent.size < 2) {
            listOf(100.0, 80.0, 65.0, 40.0, 20.0)
        } else {
            var runningPaise = 0L
            recent.map { tx ->
                val amt = tx.effectiveAmountPaise
                runningPaise += when (tx.type) {
                    TxType.INCOME, TxType.BORROWED -> amt
                    TxType.EXPENSE, TxType.LENT -> -amt
                    TxType.TRANSFER -> when {
                        state.selectedWalletId == null -> 0L
                        tx.walletId == state.selectedWalletId -> -amt
                        tx.toWalletId == state.selectedWalletId -> amt
                        else -> 0L
                    }
                    else -> 0L
                }
                Money.fromPaise(runningPaise)
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = palette.s1,
        border = BorderStroke(1.dp, palette.bd),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = activeWallet?.name ?: "Net balance",
                    color = palette.txSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = formatINR(activeBalanceValue, activeBalanceSym),
                    color = palette.txPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                val pad = 6.dp.toPx()
                val minV = points.minOrNull() ?: 0.0
                val maxV = points.maxOrNull() ?: 1.0
                val span = (maxV - minV).coerceAtLeast(1.0)
                val coords = points.mapIndexed { idx, v ->
                    val x = if (points.size == 1) pad else pad + (idx.toFloat() / (points.size - 1)) * (size.width - pad * 2f)
                    val y = pad + (1f - ((v - minV) / span).toFloat()) * (size.height - pad * 2f)
                    Offset(x, y)
                }
                val linePath = Path().apply {
                    coords.forEachIndexed { i, pt ->
                        if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                    }
                }
                val areaPath = Path().apply {
                    addPath(linePath)
                    lineTo(coords.last().x, size.height)
                    lineTo(coords.first().x, size.height)
                    close()
                }
                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(palette.ac.copy(alpha = 0.22f), Color.Transparent)
                    )
                )
                drawPath(
                    path = linePath,
                    color = palette.ac,
                    style = Stroke(
                        width = 2.4.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
                val lastPt = coords.last()
                drawCircle(color = palette.s1, radius = 4.5.dp.toPx(), center = lastPt)
                drawCircle(
                    color = palette.ac,
                    radius = 4.5.dp.toPx(),
                    center = lastPt,
                    style = Stroke(width = 2.4.dp.toPx())
                )
            }
        }
    }
}
