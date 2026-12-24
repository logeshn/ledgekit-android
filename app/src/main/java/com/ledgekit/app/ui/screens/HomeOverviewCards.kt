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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import com.ledgekit.app.data.FeatureFlagsStore
import com.ledgekit.app.data.LedgerQueries
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.effectiveAmountPaise
import com.ledgekit.app.ui.components.LedgeKitAnimatedAmount
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.components.d3SpringPress
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.LedgeKitLetterSpacing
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
internal fun homePalette(isDark: Boolean): HomePalette {
    val cs = LedgeKitDesign.colors
    return HomePalette(
        bgCanvas = cs.background,
        s1 = cs.surfacePrimary,
        s2 = cs.surfaceSecondary,
        trk = cs.surfaceSecondarySubtle,
        bd = cs.borderPrimary,
        bd2 = cs.borderSecondary,
        dv = cs.borderSecondary,
        txPrimary = cs.textPrimary,
        txSecondary = cs.textSecondary,
        ac = cs.actionPrimary,
        act = if (isDark) CoreColors.Primary200 else CoreColors.Primary700,
        acs = cs.actionPrimary.copy(alpha = if (isDark) 0.24f else 0.14f),
        ok = cs.textSuccess,
        okBg = cs.surfaceSuccessSubtle,
        warn = cs.textWarning,
        warnBg = cs.surfaceWarningSubtle,
        er = cs.textError,
        erBg = cs.surfaceErrorSubtle,
        inv = cs.surfaceInverted,
        onInv = cs.textInverted
    )
}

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
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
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
                            fontSize = LedgeKitTextStyles.Title2.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = LedgeKitLetterSpacing.Tight
                        )
                    )
                    Text(
                        text = if (incomeEnabled) "${state.transactions.size} entries" else "Total spent (expense-only)",
                        color = palette.txSecondary,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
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
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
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
                            fontSize = LedgeKitTextStyles.Title2.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = LedgeKitLetterSpacing.Tight
                        )
                    )
                    Text(
                        text = if (wHasLoans) "$wTxCount tx • loans" else "$wTxCount entries",
                        color = palette.txSecondary,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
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
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(shape = RoundedCornerShape(999.dp), color = palette.okBg) {
                        Text(
                            text = if (lentCount > 0) "To receive · $lentCount" else "To receive",
                            color = palette.ok,
                            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = formatINR(lentTotal, currencySymbol),
                    color = palette.ok,
                    fontSize = LedgeKitTextStyles.Title2.fontSize,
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
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(shape = RoundedCornerShape(999.dp), color = palette.erBg) {
                        Text(
                            text = if (borrowedCount > 0) "To pay · $borrowedCount" else "To pay",
                            color = palette.er,
                            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = formatINR(borrowedTotal, currencySymbol),
                    color = palette.er,
                    fontSize = LedgeKitTextStyles.Title2.fontSize,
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
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = formatINR(activeBalanceValue, activeBalanceSym),
                    color = palette.txPrimary,
                    fontSize = LedgeKitTextStyles.Title2.fontSize,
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
