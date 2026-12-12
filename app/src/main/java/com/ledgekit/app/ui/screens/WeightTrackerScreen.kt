package com.ledgekit.app.ui.screens

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.AutoBackupFrequency
import com.ledgekit.app.data.SpendAlertManager
import com.ledgekit.app.data.WeightEntry
import com.ledgekit.app.data.WeightTrackerStore
import com.ledgekit.app.ui.components.FeatureWalkthroughDialog
import com.ledgekit.app.ui.components.WalkthroughPrefs
import com.ledgekit.app.ui.components.WalkthroughStep
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeightTrackerScreen(
    isDriveConnected: Boolean = false,
    onBack: () -> Unit,
    onBackupDriveNow: () -> Unit = {}
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    var snapshot by remember { mutableStateOf(WeightTrackerStore.loadSnapshot(context)) }
    var selectedPerson by rememberSaveable { mutableStateOf(snapshot.persons.firstOrNull() ?: "Me") }
    var rangeDays by remember { mutableIntStateOf(0) } // 0=All, 30, 90, 365
    var showLogDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<WeightEntry?>(null) }
    var showAddPersonDialog by remember { mutableStateOf(false) }
    var showEditPersonDialog by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(!WalkthroughPrefs.hasSeen(context, "weight_tracker")) }
    var shadowSavedAt by remember { mutableLongStateOf(WeightTrackerStore.lastShadowBackupMillis(context)) }
    var dailyDriveEnabled by remember {
        mutableStateOf(SpendAlertManager.getAutoBackupFrequency(context) == AutoBackupFrequency.DAILY)
    }

    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
    val shortDateFmt = remember { SimpleDateFormat("dd MMM", Locale.getDefault()) }
    val timeFmt = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }

    val filteredEntries = remember(snapshot.entries, selectedPerson, rangeDays) {
        val forPerson = snapshot.entries.filter { it.personName.equals(selectedPerson, ignoreCase = true) }
        if (rangeDays <= 0) forPerson
        else {
            val cutoff = System.currentTimeMillis() - rangeDays * 86_400_000L
            forPerson.filter { it.dateMillis >= cutoff }
        }
    }
    val analytics = remember(filteredEntries, selectedPerson) {
        WeightTrackerStore.computeAnalytics(selectedPerson, filteredEntries)
    }
    val entriesDesc = remember(analytics) { analytics.entriesAsc.reversed() }

    Scaffold(
        containerColor = Color(0xFF0B0D12),
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MonitorWeight,
                            contentDescription = null,
                            tint = Color(0xFFA78BFA),
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Weight Tracker",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(onClick = { showGuide = true }) {
                        Icon(Icons.Default.HelpOutline, contentDescription = "Guide", tint = Color(0xFF818CF8))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF10131C))
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingEntry = null
                    showLogDialog = true
                },
                containerColor = Color(0xFF8B5CF6),
                contentColor = Color.White
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Log Weight", fontWeight = FontWeight.Bold)
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .background(Color(0xFF0B0D12)),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Multi-Person Switcher Strip
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    snapshot.persons.forEach { person ->
                        val sel = person.equals(selectedPerson, ignoreCase = true)
                        FilterChip(
                            selected = sel,
                            onClick = { selectedPerson = person },
                            leadingIcon = {
                                Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(15.dp))
                            },
                            label = { Text(person, fontSize = 12.sp) }
                        )
                    }
                    AssistChip(
                        onClick = { showEditPersonDialog = true },
                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        label = { Text("Rename", fontSize = 12.sp) }
                    )
                    AssistChip(
                        onClick = { showAddPersonDialog = true },
                        leadingIcon = { Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        label = { Text("Add Person", fontSize = 12.sp) }
                    )
                }
            }

            // Local Atomic Shadow Mirror + Daily Drive Backup Status Bar
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF121A24),
                    border = BorderStroke(1.dp, Color(0xFF1E3A5F)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(16.dp))
                                Text(
                                    text = if (shadowSavedAt > 0L) {
                                        "Local mirror protected • ${timeFmt.format(Date(shadowSavedAt))}"
                                    } else {
                                        "Auto local mirror active on every save"
                                    },
                                    color = Color(0xFFCBD5E1),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            if (isDriveConnected) {
                                TextButton(
                                    onClick = onBackupDriveNow,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Icon(Icons.Default.CloudUpload, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Sync Drive", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isDriveConnected) "Daily Google Drive Auto-Backup" else "Sign in with Google in More to enable Daily Drive Backup",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp,
                                modifier = Modifier.weight(1f)
                            )
                            if (isDriveConnected) {
                                Switch(
                                    checked = dailyDriveEnabled,
                                    onCheckedChange = { enabled ->
                                        dailyDriveEnabled = enabled
                                        SpendAlertManager.setAutoBackupFrequency(
                                            context,
                                            if (enabled) AutoBackupFrequency.DAILY else AutoBackupFrequency.OFF
                                        )
                                        Toast.makeText(
                                            context,
                                            if (enabled) "Daily Google Drive backup enabled" else "Daily Drive auto-backup paused",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Current Weight + Change Hero Card
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF151922),
                    border = BorderStroke(1.dp, Color(0xFF262D40)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("${selectedPerson.uppercase()} • CURRENT WEIGHT", color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = analytics.currentWeightKg?.let { String.format(Locale.US, "%.1f kg", it) } ?: "— kg",
                                    color = Color.White,
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            analytics.totalChangeKg?.let { chg ->
                                if (analytics.entryCount >= 2) {
                                    val sign = if (chg > 0.0) "+" else ""
                                    val badgeColor = when {
                                        chg < -0.05 -> Color(0xFF34D399)
                                        chg > 0.05 -> Color(0xFFFBBF24)
                                        else -> Color(0xFF94A3B8)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(99.dp),
                                        color = badgeColor.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = String.format(Locale.US, "%s%.1f kg overall", sign, chg),
                                            color = badgeColor,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WeightStatChip("Start", analytics.startWeightKg, Modifier.weight(1f))
                            WeightStatChip("Lowest", analytics.lowestWeightKg, Modifier.weight(1f))
                            WeightStatChip("Highest", analytics.highestWeightKg, Modifier.weight(1f))
                            WeightStatChip("Avg", analytics.averageWeightKg, Modifier.weight(1f))
                        }
                    }
                }
            }

            // Time Range Filter Pills
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("All" to 0, "30D" to 30, "90D" to 90, "1Y" to 365).forEach { (label, days) ->
                        val sel = rangeDays == days
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = if (sel) Color(0xFF8B5CF6) else Color(0xFF151922),
                            border = BorderStroke(1.dp, if (sel) Color(0xFFA78BFA) else Color(0xFF262D40)),
                            modifier = Modifier.clickable { rangeDays = days }
                        ) {
                            Text(
                                text = label,
                                color = if (sel) Color.White else Color(0xFF94A3B8),
                                fontSize = 12.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // Progress Trend Chart
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF151922),
                    border = BorderStroke(1.dp, Color(0xFF23293A)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("WEIGHT TREND", color = Color(0xFFA78BFA), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        if (analytics.entriesAsc.size < 2) {
                            Text(
                                text = "Log at least 2 entries for $selectedPerson to see the progress curve.",
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp,
                                modifier = Modifier.padding(vertical = 18.dp)
                            )
                        } else {
                            val pts = analytics.entriesAsc
                            val minVal = (pts.minOf { it.weightKg } - 1.0).coerceAtLeast(0.0)
                            val maxVal = pts.maxOf { it.weightKg } + 1.0
                            val span = (maxVal - minVal).coerceAtLeast(1.0)

                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(165.dp)
                                    .padding(vertical = 6.dp)
                            ) {
                                val w = size.width
                                val h = size.height
                                val padX = 12f
                                val padY = 12f
                                val usableW = (w - padX * 2).coerceAtLeast(1f)
                                val usableH = (h - padY * 2).coerceAtLeast(1f)

                                for (i in 0..2) {
                                    val gy = padY + usableH * (i / 2f)
                                    drawLine(
                                        color = Color(0xFF262D40),
                                        start = Offset(padX, gy),
                                        end = Offset(w - padX, gy),
                                        strokeWidth = 1.5f
                                    )
                                }

                                val coords = pts.mapIndexed { idx, e ->
                                    val x = padX + (idx.toFloat() / (pts.size - 1).coerceAtLeast(1)) * usableW
                                    val norm = ((e.weightKg - minVal) / span).toFloat().coerceIn(0f, 1f)
                                    val y = padY + (1f - norm) * usableH
                                    Offset(x, y)
                                }

                                val fillPath = Path().apply {
                                    moveTo(coords.first().x, h - padY)
                                    coords.forEach { lineTo(it.x, it.y) }
                                    lineTo(coords.last().x, h - padY)
                                    close()
                                }
                                drawPath(
                                    path = fillPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            Color(0xFF8B5CF6).copy(alpha = 0.32f),
                                            Color.Transparent
                                        )
                                    )
                                )

                                val strokePath = Path().apply {
                                    moveTo(coords.first().x, coords.first().y)
                                    for (i in 1 until coords.size) {
                                        lineTo(coords[i].x, coords[i].y)
                                    }
                                }
                                drawPath(
                                    path = strokePath,
                                    color = Color(0xFFA78BFA),
                                    style = Stroke(width = 5f, cap = StrokeCap.Round)
                                )

                                coords.forEach { pt ->
                                    drawCircle(color = Color(0xFF0B0D12), radius = 8f, center = pt)
                                    drawCircle(color = Color(0xFFC4B5FD), radius = 5f, center = pt)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(shortDateFmt.format(Date(pts.first().dateMillis)), color = Color(0xFF64748B), fontSize = 11.sp)
                                Text("${pts.size} entries", color = Color(0xFF64748B), fontSize = 11.sp)
                                Text(shortDateFmt.format(Date(pts.last().dateMillis)), color = Color(0xFF64748B), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // History Header
            item {
                Text(
                    text = "LOG HISTORY (${entriesDesc.size})",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            if (entriesDesc.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF151922),
                        border = BorderStroke(1.dp, Color(0xFF23293A)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.MonitorWeight, contentDescription = null, tint = Color(0xFFA78BFA), modifier = Modifier.size(36.dp))
                            Text("No weight entries for $selectedPerson", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "Tap '+ Log Weight' anytime, pick a date from the calendar, and enter weight in kg.",
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(entriesDesc, key = { _, e -> e.id }) { idx, entry ->
                    val prevOlder = entriesDesc.getOrNull(idx + 1)
                    val delta = prevOlder?.let { entry.weightKg - it.weightKg }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF151922),
                        border = BorderStroke(1.dp, Color(0xFF23293A)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                editingEntry = entry
                                showLogDialog = true
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = dateFmt.format(Date(entry.dateMillis)),
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (entry.note.isNotBlank()) {
                                    Text(entry.note, color = Color(0xFF94A3B8), fontSize = 11.sp)
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = String.format(Locale.US, "%.1f kg", entry.weightKg),
                                        color = Color.White,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    if (delta != null) {
                                        val sign = if (delta > 0.0) "+" else ""
                                        val dCol = when {
                                            delta < -0.05 -> Color(0xFF34D399)
                                            delta > 0.05 -> Color(0xFFFBBF24)
                                            else -> Color(0xFF64748B)
                                        }
                                        Text(
                                            text = String.format(Locale.US, "%s%.1f kg", sign, delta),
                                            color = dCol,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        snapshot = WeightTrackerStore.deleteEntry(context, entry.id)
                                        shadowSavedAt = WeightTrackerStore.lastShadowBackupMillis(context)
                                        Toast.makeText(context, "Entry deleted", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = Color(0xFF64748B), modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Log / Edit Weight Dialog (with Calendar Date Picker)
    if (showLogDialog) {
        var weightText by remember(editingEntry) {
            mutableStateOf(editingEntry?.weightKg?.let { String.format(Locale.US, "%.1f", it) } ?: "")
        }
        var pickedDateMillis by remember(editingEntry) {
            mutableLongStateOf(editingEntry?.dateMillis ?: System.currentTimeMillis())
        }
        var noteText by remember(editingEntry) { mutableStateOf(editingEntry?.note ?: "") }

        AlertDialog(
            onDismissRequest = {
                showLogDialog = false
                editingEntry = null
            },
            containerColor = Color(0xFF151922),
            titleContentColor = Color.White,
            textContentColor = Color(0xFFE2E8F0),
            title = {
                Text(
                    text = if (editingEntry == null) "Log Weight ($selectedPerson)" else "Edit Entry ($selectedPerson)",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = weightText,
                        onValueChange = { weightText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Weight (kg)") },
                        placeholder = { Text("e.g., 72.5") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF1E2433),
                        border = BorderStroke(1.dp, Color(0xFF334155)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val cal = Calendar.getInstance().apply { timeInMillis = pickedDateMillis }
                                DatePickerDialog(
                                    context,
                                    { _, y, m, d ->
                                        val picked = Calendar.getInstance().apply {
                                            set(y, m, d, 8, 0, 0)
                                            set(Calendar.MILLISECOND, 0)
                                        }
                                        pickedDateMillis = picked.timeInMillis
                                    },
                                    cal.get(Calendar.YEAR),
                                    cal.get(Calendar.MONTH),
                                    cal.get(Calendar.DAY_OF_MONTH)
                                ).show()
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = Color(0xFFA78BFA), modifier = Modifier.size(18.dp))
                                Text("Date", color = Color(0xFF94A3B8), fontSize = 13.sp)
                            }
                            Text(dateFmt.format(Date(pickedDateMillis)), color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }

                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text("Note (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val w = weightText.toDoubleOrNull() ?: 0.0
                        if (w <= 0.0 || w > 400.0) {
                            Toast.makeText(context, "Enter a valid weight in kg", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val item = (editingEntry ?: WeightEntry(
                            personName = selectedPerson,
                            dateMillis = pickedDateMillis,
                            weightKg = w
                        )).copy(
                            personName = selectedPerson,
                            dateMillis = pickedDateMillis,
                            weightKg = w,
                            note = noteText.trim()
                        )
                        snapshot = WeightTrackerStore.upsertEntry(context, item)
                        shadowSavedAt = WeightTrackerStore.lastShadowBackupMillis(context)
                        showLogDialog = false
                        editingEntry = null
                        Toast.makeText(context, "Saved ${String.format(Locale.US, "%.1f", w)} kg & mirrored locally", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showLogDialog = false
                        editingEntry = null
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Add Person Dialog
    if (showAddPersonDialog) {
        var newPersonName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddPersonDialog = false },
            containerColor = Color(0xFF151922),
            titleContentColor = Color.White,
            textContentColor = Color(0xFFE2E8F0),
            title = { Text("Add Person", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newPersonName,
                    onValueChange = { newPersonName = it },
                    label = { Text("Name (e.g., Spouse, Mom, Dad)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = newPersonName.trim()
                        if (clean.isNotBlank()) {
                            snapshot = WeightTrackerStore.addPerson(context, clean)
                            selectedPerson = clean
                            shadowSavedAt = WeightTrackerStore.lastShadowBackupMillis(context)
                            showAddPersonDialog = false
                        }
                    }
                ) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddPersonDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Rename / Delete Person Dialog
    if (showEditPersonDialog) {
        var editName by remember(selectedPerson) { mutableStateOf(selectedPerson) }
        AlertDialog(
            onDismissRequest = { showEditPersonDialog = false },
            containerColor = Color(0xFF151922),
            titleContentColor = Color.White,
            textContentColor = Color(0xFFE2E8F0),
            title = { Text("Rename Person", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = editName,
                    onValueChange = { editName = it },
                    label = { Text("Person Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = editName.trim()
                        if (clean.isNotBlank()) {
                            snapshot = WeightTrackerStore.renamePerson(context, selectedPerson, clean)
                            selectedPerson = clean
                            shadowSavedAt = WeightTrackerStore.lastShadowBackupMillis(context)
                            showEditPersonDialog = false
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (snapshot.persons.size > 1) {
                        TextButton(
                            onClick = {
                                snapshot = WeightTrackerStore.deletePerson(context, selectedPerson)
                                selectedPerson = snapshot.persons.first()
                                shadowSavedAt = WeightTrackerStore.lastShadowBackupMillis(context)
                                showEditPersonDialog = false
                            }
                        ) {
                            Text("Delete", color = Color(0xFFFB7185))
                        }
                    }
                    TextButton(onClick = { showEditPersonDialog = false }) { Text("Cancel") }
                }
            }
        )
    }

    if (showGuide) {
        FeatureWalkthroughDialog(
            screenTitle = "Weight Tracker",
            screenPurpose = "A clean, multi-person weight tracker where you can log weight on any calendar date, track progress curves per person, and stay protected with automatic local shadow backups and daily Google Drive sync.",
            steps = listOf(
                WalkthroughStep(
                    title = "Multi-Person Switcher",
                    badge = "Profiles",
                    whyItExists = "Lets you track weight separately for yourself and family members in one place.",
                    howToUse = "Tap 'Add Person' to add profiles, switch chips to view each person's chart, or tap 'Rename' to edit a name.",
                    icon = Icons.Default.People,
                    accent = Color(0xFF38BDF8)
                ),
                WalkthroughStep(
                    title = "Auto Local Shadow Mirror & Daily Drive Backup",
                    badge = "Zero Data Loss",
                    whyItExists = "Every save writes an atomic, verified copy to a separate local vault (automatically rotating and cleaning up older copies) so corrupted data self-heals. Also syncs daily to Google Drive when enabled.",
                    howToUse = "Toggle 'Daily Google Drive Auto-Backup' ON or tap 'Sync Drive' anytime when signed in with Google.",
                    icon = Icons.Default.VerifiedUser,
                    accent = Color(0xFF34D399)
                ),
                WalkthroughStep(
                    title = "+ Log Weight & Calendar Picker",
                    badge = "Log",
                    whyItExists = "Lets you log weight anytime—for today or any past calendar date—without forcing weekly or monthly schedules.",
                    howToUse = "Tap '+ Log Weight', enter kg, tap the Date row to pick any calendar date, and tap Save. Tap any past entry to edit it.",
                    icon = Icons.Default.CalendarMonth,
                    accent = Color(0xFFA78BFA)
                )
            ),
            onDismiss = {
                WalkthroughPrefs.markSeen(context, "weight_tracker")
                showGuide = false
            }
        )
    }
}

@Composable
private fun WeightStatChip(
    label: String,
    valueKg: Double?,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF0E121B),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, color = Color(0xFF64748B), fontSize = 10.sp)
            Spacer(Modifier.height(2.dp))
            Text(
                text = valueKg?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
