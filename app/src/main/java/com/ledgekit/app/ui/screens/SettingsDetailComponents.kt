package com.ledgekit.app.ui.screens

import com.ledgekit.app.data.Money
import com.ledgekit.app.ui.theme.D3Colors

import com.ledgekit.app.ui.theme.D3Radii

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
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.ClipData
import android.content.ClipboardManager
import android.app.Activity
import android.content.Context
import android.view.WindowManager
import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.MonthlyReportPdfGenerator
import java.time.YearMonth
import java.util.Date
import java.util.Locale
import com.ledgekit.app.data.*
import com.ledgekit.app.ui.components.TactileFloatingPillBadge
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.components.d3SpringPress
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.components.formatShortDate
import com.ledgekit.app.viewmodel.FinanceUiState


@Composable
internal fun MoreHubTile(
    icon: ImageVector,
    label: String,
    badge: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = modifier.height(60.dp).d3SpringPress(pressedScale = 0.97f, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = TactileVelocityTokens.royalBlueCta, modifier = Modifier.size(20.dp))
            Text(label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = cs.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (!badge.isNullOrBlank() && badge != "0") {
                TactileFloatingPillBadge(
                    text = badge,
                    containerColor = TactileVelocityTokens.pastelBlueBg(),
                    contentColor = TactileVelocityTokens.pastelBlueText()
                )
            }
        }
    }
}

@Composable
internal fun EditDataGridTile(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = modifier.height(104.dp).d3SpringPress(pressedScale = 0.97f, onClick = onClick)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
            Spacer(Modifier.height(8.dp))
            Text(label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 2)
        }
    }
}

@Composable
internal fun EditDataDetailContent(
    section: EditDataSection,
    state: FinanceUiState,
    onAddWallet: (String, Double, Long) -> Unit,
    onUpdateWallet: (WalletEntity) -> Unit,
    onDeleteWallet: (Long) -> Unit,
    onAddCategory: (String, Long?, Boolean, Long) -> Unit,
    onUpdateCategory: (CategoryEntity) -> Unit,
    onDeleteCategory: (Long) -> Unit,
    onOpenMergeDialog: () -> Unit,
    onAddAssociatedTitle: (String, Long, Boolean) -> Unit,
    onDeleteAssociatedTitle: (Long) -> Unit,
    onAddBudget: (String, Double, Long?, Long) -> Unit,
    onUpdateBudget: (BudgetEntity) -> Unit,
    onDeleteBudget: (BudgetEntity) -> Unit,
    onAddGoal: (String, Double, Double, Long) -> Unit,
    onUpdateGoal: (GoalEntity) -> Unit,
    onDeleteGoal: (GoalEntity) -> Unit,
    onEditTx: (TransactionEntity) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Manage ${section.label}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

        val displaySym = state.totalBalanceCurrencySymbol.ifBlank { "₹" }
        val walletCurrencyById = remember(state.wallets) {
            state.wallets.associate { it.id to it.currencySymbol.ifBlank { displaySym } }
        }
        when (section) {
            EditDataSection.ACCOUNTS -> {
                var newName by remember { mutableStateOf("") }
                var newBal by remember { mutableStateOf("0") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("Account Name") }, singleLine = true, modifier = Modifier.weight(1.4f))
                    OutlinedTextField(value = newBal, onValueChange = { newBal = it }, label = { Text("Init $displaySym") }, singleLine = true, modifier = Modifier.weight(0.8f))
                    Button(onClick = {
                        if (newName.isNotBlank()) {
                            val parsedBal = newBal.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0
                            onAddWallet(newName.trim(), parsedBal, 0xFF6366F1L)
                            newName = ""; newBal = "0"
                        }
                    }) { Text("Add") }
                }
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.wallets, key = { "w_${it.id}" }) { w ->
                        var editName by remember(w.id, w.name) { mutableStateOf(w.name) }
                        Card(shape = RoundedCornerShape(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = editName, onValueChange = { editName = it }, singleLine = true, modifier = Modifier.weight(1f))
                                TextButton(onClick = { if (editName.isNotBlank()) onUpdateWallet(w.copy(name = editName.trim())) }) { Text("Save") }
                                IconButton(onClick = { onDeleteWallet(w.id) }) { Icon(Icons.Default.DeleteOutline, contentDescription = "Delete") }
                            }
                        }
                    }
                }
            }
            EditDataSection.CATEGORIES -> {
                var newCat by remember { mutableStateOf("") }
                var isInc by remember { mutableStateOf(false) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = newCat, onValueChange = { newCat = it }, label = { Text("New Category") }, singleLine = true, modifier = Modifier.weight(1f))
                    FilterChip(selected = isInc, onClick = { isInc = !isInc }, label = { Text(if (isInc) "Income" else "Expense") })
                    Button(onClick = {
                        if (newCat.isNotBlank()) {
                            onAddCategory(newCat.trim(), null, isInc, 0xFF6366F1L)
                            newCat = ""
                        }
                    }) { Text("Add") }
                }
                OutlinedButton(onClick = onOpenMergeDialog, modifier = Modifier.fillMaxWidth()) { Text("Merge Duplicate Categories") }
                LazyColumn(modifier = Modifier.heightIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(state.categories, key = { "c_${it.id}" }) { c ->
                        Card(shape = RoundedCornerShape(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(state.categoryDisplayName(c.id), modifier = Modifier.weight(1f))
                                IconButton(onClick = { onDeleteCategory(c.id) }) { Icon(Icons.Default.DeleteOutline, contentDescription = "Delete") }
                            }
                        }
                    }
                }
            }
            EditDataSection.TITLES -> {
                var newTitle by remember { mutableStateOf("") }
                var selectedCatId by remember { mutableStateOf(state.categories.firstOrNull()?.id ?: 1L) }
                OutlinedTextField(value = newTitle, onValueChange = { newTitle = it }, label = { Text("Title keyword (e.g. Mani's Dum Biryani)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(state.categories, key = { "at_cat_${it.id}" }) { c ->
                        FilterChip(selected = selectedCatId == c.id, onClick = { selectedCatId = c.id }, label = { Text(c.name, fontSize = 11.sp) })
                    }
                }
                Button(onClick = {
                    if (newTitle.isNotBlank()) {
                        onAddAssociatedTitle(newTitle.trim(), selectedCatId, false)
                        newTitle = ""
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Save Auto-Title Rule") }
                LazyColumn(modifier = Modifier.heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(state.associatedTitles, key = { "at_${it.id}" }) { a ->
                        Card(shape = RoundedCornerShape(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(a.title, fontWeight = FontWeight.SemiBold)
                                    Text(state.categoryDisplayName(a.categoryId), style = MaterialTheme.typography.labelSmall)
                                }
                                IconButton(onClick = { onDeleteAssociatedTitle(a.id) }) { Icon(Icons.Default.DeleteOutline, contentDescription = "Delete") }
                            }
                        }
                    }
                }
            }
            EditDataSection.BUDGETS -> {
                var bName by remember { mutableStateOf("") }
                var bLimit by remember { mutableStateOf("") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = bName, onValueChange = { bName = it }, label = { Text("Budget Name") }, singleLine = true, modifier = Modifier.weight(1.2f))
                    OutlinedTextField(value = bLimit, onValueChange = { bLimit = it }, label = { Text("Limit $displaySym") }, singleLine = true, modifier = Modifier.weight(0.9f))
                    Button(onClick = {
                        val amt = bLimit.toDoubleOrNull() ?: 0.0
                        if (bName.isNotBlank() && Money.isValidAmount(amt)) {
                            onAddBudget(bName.trim(), amt, null, 0xFF10B981L)
                            bName = ""; bLimit = ""
                        }
                    }) { Text("Add") }
                }
                LazyColumn(modifier = Modifier.heightIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.budgets, key = { "eb_${it.id}" }) { b ->
                        Card(shape = RoundedCornerShape(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text(b.name, fontWeight = FontWeight.Bold)
                                    Text("Limit: ${formatINR(b.limitAmount, displaySym)}", style = MaterialTheme.typography.bodySmall)
                                }
                                IconButton(onClick = { onDeleteBudget(b) }) { Icon(Icons.Default.DeleteOutline, contentDescription = "Delete") }
                            }
                        }
                    }
                }
            }
            EditDataSection.GOALS -> {
                var gName by remember { mutableStateOf("") }
                var gTarget by remember { mutableStateOf("") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = gName, onValueChange = { gName = it }, label = { Text("Goal Name") }, singleLine = true, modifier = Modifier.weight(1.2f))
                    OutlinedTextField(value = gTarget, onValueChange = { gTarget = it }, label = { Text("Target $displaySym") }, singleLine = true, modifier = Modifier.weight(0.9f))
                    Button(onClick = {
                        val amt = gTarget.toDoubleOrNull() ?: 0.0
                        if (gName.isNotBlank() && Money.isValidAmount(amt)) {
                            onAddGoal(gName.trim(), amt, 0.0, 0xFF3B82F6L)
                            gName = ""; gTarget = ""
                        }
                    }) { Text("Add") }
                }
                LazyColumn(modifier = Modifier.heightIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.goals, key = { "eg_${it.id}" }) { g ->
                        Card(shape = RoundedCornerShape(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text(g.name, fontWeight = FontWeight.Bold)
                                    Text("${formatINR(g.savedAmount, displaySym)} / ${formatINR(g.targetAmount, displaySym)}", style = MaterialTheme.typography.bodySmall)
                                }
                                IconButton(onClick = { onDeleteGoal(g) }) { Icon(Icons.Default.DeleteOutline, contentDescription = "Delete") }
                            }
                        }
                    }
                }
            }
            EditDataSection.LOANS -> {
                val loans = state.transactions.filter { it.type == TxType.BORROWED || it.type == TxType.LENT }
                if (loans.isEmpty()) {
                    Text("No Borrowed or Lent transactions recorded yet.", style = MaterialTheme.typography.bodySmall)
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(loans, key = { "el_${it.id}" }) { tx ->
                            Card(shape = RoundedCornerShape(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable { onEditTx(tx) }.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(tx.title, fontWeight = FontWeight.SemiBold)
                                        Text("${tx.type} • ${formatShortDate(tx.dateMillis)}", style = MaterialTheme.typography.labelSmall)
                                    }
                                    Text(formatINR(tx.amount, walletCurrencyById[tx.walletId] ?: displaySym), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
            EditDataSection.NONE -> Unit
        }
        Spacer(Modifier.height(14.dp))
    }
}


@Composable
internal fun DeveloperTerminalDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val allLogs by AppLogger.logs.collectAsStateWithLifecycle()
    var lastCrash by remember { mutableStateOf(CrashReporter.readLastCrash(ctx)) }
    var levelFilter by remember { mutableStateOf(if (!lastCrash.isNullOrBlank()) "CRASH" else "ALL") }
    var search by remember { mutableStateOf("") }

    val filtered = remember(allLogs, levelFilter, search) {
        val q = search.trim().lowercase()
        allLogs.asReversed().filter { e ->
            val lvlOk = when (levelFilter) {
                "VAULT" -> e.tag == "VAULT" || e.level == "VLT"
                "WARN/ERR" -> e.level == "WRN" || e.level == "ERR"
                "INFO" -> e.level == "INF" || e.level == "DBG"
                else -> true
            }
            val qOk = q.isEmpty() || e.message.lowercase().contains(q) || e.tag.lowercase().contains(q)
            lvlOk && qOk
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF0A0D12)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = ">_ LedgeKit Terminal",
                            color = Color(0xFF22C55E),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Text(
                            text = "${filtered.size} / ${allLogs.size} log entries (newest first)",
                            color = LedgeKitDesign.colors.textSecondary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = {
                            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            if (levelFilter == "CRASH") {
                                val crashText = lastCrash?.ifBlank { null } ?: "(no saved crash)"
                                cm?.setPrimaryClip(ClipData.newPlainText("LedgeKit Last Crash", crashText))
                                Toast.makeText(ctx, "Copied last crash trace", Toast.LENGTH_SHORT).show()
                            } else {
                                val text = AppLogger.exportText().ifBlank { "(no logs yet)" }
                                cm?.setPrimaryClip(ClipData.newPlainText("LedgeKit Logs", text))
                                Toast.makeText(ctx, "Copied ${allLogs.size} log lines", Toast.LENGTH_SHORT).show()
                            }
                        }) {
                            Text("Copy", color = Color(0xFF38BDF8), fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                        }
                        TextButton(onClick = {
                            if (levelFilter == "CRASH") {
                                CrashReporter.clearLastCrash(ctx)
                                lastCrash = null
                                Toast.makeText(ctx, "Cleared saved crash", Toast.LENGTH_SHORT).show()
                            } else {
                                AppLogger.clear()
                            }
                        }) {
                            Text("Clear", color = Color(0xFFF59E0B), fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close Terminal", tint = LedgeKitDesign.colors.textPrimary)
                        }
                    }
                }

                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = {
                        Text(
                            "Filter logs (e.g. instamart, zepto, swiggy, keys)...",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = Color(0xFF64748B)
                        )
                    },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(
                        color = LedgeKitDesign.colors.textPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("ALL", "CRASH", "VAULT", "WARN/ERR", "INFO")) { f ->
                        val chipLabel = if (f == "CRASH" && !lastCrash.isNullOrBlank()) "CRASH •" else f
                        FilterChip(
                            selected = levelFilter == f,
                            onClick = {
                                if (f == "CRASH") lastCrash = CrashReporter.readLastCrash(ctx)
                                levelFilter = f
                            },
                            label = {
                                Text(
                                    chipLabel,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = if (f == "CRASH" && !lastCrash.isNullOrBlank()) Color(0xFFEF4444) else Color.Unspecified
                                )
                            }
                        )
                    }
                }

                HorizontalDivider(color = D3Colors.DarkBgElevated)

                if (levelFilter == "CRASH") {
                    val crashBody = lastCrash
                    if (crashBody.isNullOrBlank()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                "No unhandled crash recorded since last clear.",
                                color = Color(0xFF64748B),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(24.dp)
                            )
                        }
                    } else {
                        SelectionContainer(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                item {
                                    Text(
                                        text = crashBody,
                                        color = LedgeKitDesign.colors.textError,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color(0xFF1A1116), RoundedCornerShape(8.dp))
                                            .padding(10.dp)
                                    )
                                }
                            }
                        }
                    }
                } else if (filtered.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "No logs captured yet. Run OrderVault Fetch All or browse to see live logs here.",
                            color = Color(0xFF64748B),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                } else {
                    SelectionContainer(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(filtered, key = { it.id }) { entry ->
                                val lvlColor = when (entry.level) {
                                    "ERR" -> Color(0xFFEF4444)
                                    "WRN" -> Color(0xFFF59E0B)
                                    "VLT" -> Color(0xFF22C55E)
                                    "INF" -> Color(0xFF38BDF8)
                                    else -> Color(0xFF94A3B8)
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(D3Colors.DarkBgWindow, RoundedCornerShape(8.dp))
                                        .padding(8.dp)
                                ) {
                                    Text(
                                        text = "[${DateTimeFormatters.formatLogTime(entry.timestampMillis)}] [${entry.level}/${entry.tag}]",
                                        color = lvlColor,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    )
                                    Text(
                                        text = entry.message,
                                        color = LedgeKitDesign.colors.textPrimary,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
