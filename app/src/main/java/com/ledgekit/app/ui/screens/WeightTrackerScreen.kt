package com.ledgekit.app.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.R
import com.ledgekit.app.data.AutoBackupFrequency
import com.ledgekit.app.data.SpendAlertManager
import com.ledgekit.app.data.WeightEntry
import com.ledgekit.app.data.WeightPersonProfile
import com.ledgekit.app.data.WeightTrackerSnapshot
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.WeightImportMode
import com.ledgekit.app.data.WeightTrackerStore
import com.ledgekit.app.data.WeightTransferHelper
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.components.FeatureWalkthroughDialog
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.components.WalkthroughPrefs
import com.ledgekit.app.ui.components.WalkthroughStep
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun WeightTrackerScreen(
    isDriveConnected: Boolean = false,
    onBack: () -> Unit,
    onBackupDriveNow: () -> Unit = {}
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = LedgeKitDesign.colors
    val accent = TactileVelocityTokens.royalBlueCta
    val accentSoft = accent.copy(alpha = 0.12f)

    var snapshot by remember {
        mutableStateOf(
            WeightTrackerSnapshot(
                persons = listOf("Me"),
                profiles = listOf(WeightPersonProfile("Me")),
                entries = emptyList()
            )
        )
    }
    var selectedPerson by rememberSaveable { mutableStateOf("Me") }
    var rangeDays by remember { mutableIntStateOf(0) }
    var quickWeightText by remember { mutableStateOf("") }
    var showLogDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<WeightEntry?>(null) }
    var showAddPersonDialog by remember { mutableStateOf(false) }
    var showEditPersonDialog by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(false) }
    var shadowSavedAt by remember { mutableLongStateOf(0L) }
    var dailyDriveEnabled by remember { mutableStateOf(false) }
    var activeSection by rememberSaveable { mutableIntStateOf(0) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var importMode by remember { mutableStateOf(WeightImportMode.ADD) }
    var includeInBackup by remember { mutableStateOf(true) }

    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val fileName = context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
                    }.orEmpty().lowercase(Locale.US)
                    val mime = context.contentResolver.getType(uri).orEmpty().lowercase(Locale.US)
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Could not read selected file")
                    val parsed = when {
                        fileName.endsWith(".xlsx") || mime.contains("spreadsheetml") ->
                            WeightTransferHelper.parseXlsx(bytes, defaultPerson = selectedPerson)
                        fileName.endsWith(".json") || mime.contains("json") ->
                            WeightTransferHelper.parseJson(bytes.toString(Charsets.UTF_8), defaultPerson = selectedPerson)
                        else ->
                            WeightTransferHelper.parseCsv(bytes.toString(Charsets.UTF_8), defaultPerson = selectedPerson)
                    }
                    if (parsed.entries.isEmpty()) {
                        error("No valid weight rows found in file")
                    }
                    WeightTrackerStore.importEntriesSuspend(
                        context = context,
                        parsed = parsed,
                        mode = importMode,
                        targetPerson = selectedPerson
                    )
                }
            }
            result.onSuccess { (updatedSnap, stats) ->
                snapshot = updatedSnap
                shadowSavedAt = withContext(Dispatchers.IO) { WeightTrackerStore.lastShadowBackupMillis(context) }
                showSettingsSheet = false
                val msg = if (importMode == WeightImportMode.REPLACE) {
                    "Replaced ${stats.replacedCount} entries with ${stats.importedCount} imported"
                } else {
                    val dupNote = if (stats.skippedDuplicates > 0) " (${stats.skippedDuplicates} duplicates skipped)" else ""
                    "Added ${stats.importedCount} entries$dupNote"
                }
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Import failed", Toast.LENGTH_LONG).show()
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val csv = WeightTransferHelper.exportCsv(analytics.entriesAsc)
                    context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                        ?: error("Could not write CSV file")
                }
            }
            Toast.makeText(
                context,
                if (res.isSuccess) "Exported ${analytics.entryCount} entries as CSV" else "CSV export failed",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val exportExcelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = WeightTransferHelper.exportXlsxBytes(analytics.entriesAsc)
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: error("Could not write Excel file")
                }
            }
            Toast.makeText(
                context,
                if (res.isSuccess) "Exported ${analytics.entryCount} entries as Excel" else "Excel export failed",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val json = WeightTransferHelper.exportJson(snapshot)
                    context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                        ?: error("Could not write JSON file")
                }
            }
            Toast.makeText(
                context,
                if (res.isSuccess) "Exported My Weight JSON" else "JSON export failed",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    LaunchedEffect(Unit) {
        showGuide = !WalkthroughPrefs.hasSeenSuspend(context, "weight_tracker")
        val loaded = WeightTrackerStore.loadSnapshotSuspend(context)
        snapshot = loaded
        if (loaded.persons.none { it.equals(selectedPerson, ignoreCase = true) }) {
            selectedPerson = loaded.persons.firstOrNull() ?: "Me"
        }
        shadowSavedAt = withContext(Dispatchers.IO) { WeightTrackerStore.lastShadowBackupMillis(context) }
        dailyDriveEnabled = withContext(Dispatchers.IO) {
            SpendAlertManager.getAutoBackupFrequency(context) == AutoBackupFrequency.DAILY
        }
        includeInBackup = withContext(Dispatchers.IO) {
            WeightTrackerStore.isIncludedInBackup(context)
        }
    }

    val selectedProfile = remember(snapshot.profiles, selectedPerson) {
        snapshot.profiles.firstOrNull { it.name.equals(selectedPerson, ignoreCase = true) }
            ?: WeightPersonProfile(name = selectedPerson)
    }

    val filteredEntries = remember(snapshot.entries, selectedPerson, rangeDays) {
        val forPerson = snapshot.entries.filter { it.personName.equals(selectedPerson, ignoreCase = true) }
        if (rangeDays <= 0) {
            forPerson
        } else {
            val cutoff = System.currentTimeMillis() - rangeDays * 86_400_000L
            forPerson.filter { it.dateMillis >= cutoff }
        }
    }
    val analytics = remember(filteredEntries, selectedPerson, selectedProfile.heightCm) {
        WeightTrackerStore.computeAnalytics(selectedPerson, filteredEntries, selectedProfile.heightCm)
    }
    val entriesDesc = remember(analytics) { analytics.entriesAsc.reversed() }

    Scaffold(
        containerColor = cs.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.screen_weight_tracker),
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Title1.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = cs.textPrimary
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (isDriveConnected) {
                                onBackupDriveNow()
                            } else {
                                Toast.makeText(
                                    context,
                                    "Sign in with Google in More to enable Drive Sync",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudUpload,
                            contentDescription = "Sync to Google Drive",
                            tint = if (isDriveConnected) accent else cs.textTertiary
                        )
                    }
                    IconButton(onClick = { showSettingsSheet = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "My Weight Settings",
                            tint = cs.textPrimary
                        )
                    }
                    IconButton(onClick = { showGuide = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = "Guide",
                            tint = accent
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.background)
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingEntry = null
                    showLogDialog = true
                },
                shape = RoundedCornerShape(24.dp),
                containerColor = accent,
                contentColor = CoreColors.Grayscale00
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Log Weight", fontWeight = FontWeight.SemiBold)
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .background(cs.background),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    snapshot.profiles.forEach { profile ->
                        val sel = profile.name.equals(selectedPerson, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (sel) accent else cs.surfaceSecondary,
                            modifier = Modifier.combinedClickable(
                                onClick = { selectedPerson = profile.name },
                                onDoubleClick = {
                                    selectedPerson = profile.name
                                    showEditPersonDialog = true
                                },
                                onLongClick = {
                                    selectedPerson = profile.name
                                    showEditPersonDialog = true
                                }
                            )
                        ) {
                            Text(
                                text = profile.name,
                                color = if (sel) CoreColors.Grayscale00 else cs.textSecondary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = accentSoft,
                        modifier = Modifier.clickable { showAddPersonDialog = true }
                    ) {
                        Text(
                            text = "+ Add",
                            color = accent,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = cs.surfacePrimary,
                        border = BorderStroke(1.dp, cs.borderPrimary),
                        modifier = Modifier.clickable { showEditPersonDialog = true }
                    ) {
                        Text(
                            text = "Goal & Height",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cs.surfaceSecondary,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("Track" to 0, "Insights" to 1).forEach { (label, idx) ->
                            val sel = activeSection == idx
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (sel) accent else cs.surfaceSecondary,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clickable { activeSection = idx }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        color = if (sel) CoreColors.Grayscale00 else cs.textSecondary,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (activeSection == 1) {
                item {
                    WeightInsightsContent(
                        analytics = analytics,
                        selectedProfile = selectedProfile,
                        rangeDays = rangeDays,
                        onSelectRange = { rangeDays = it },
                        accent = accent,
                        accentSoft = accentSoft
                    )
                }
            } else {
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = cs.surfacePrimary,
                    border = BorderStroke(1.dp, cs.borderPrimary),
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CategoryIconBadge(
                                    iconKey = "pack:scale_weight",
                                    fallbackEmoji = "⚖️",
                                    size = 36.dp
                                )
                                Column {
                                    Text(
                                        text = "Current weight",
                                        color = cs.textPrimary,
                                        fontSize = LedgeKitTextStyles.Body3.fontSize,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = selectedPerson,
                                        color = cs.textSecondary,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize
                                    )
                                }
                            }
                            val curW = analytics.currentWeightKg
                            if (selectedProfile.goalWeightKg > 0.0 && curW != null) {
                                val toGoal = curW - selectedProfile.goalWeightKg
                                val goalPillText = when {
                                    abs(toGoal) < 0.2 -> "Goal reached"
                                    toGoal > 0.0 -> String.format(Locale.US, "%.1f kg to goal", toGoal)
                                    else -> String.format(Locale.US, "%.1f kg below", abs(toGoal))
                                }
                                Surface(shape = RoundedCornerShape(999.dp), color = accentSoft) {
                                    Text(
                                        text = goalPillText,
                                        color = accent,
                                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = analytics.currentWeightKg?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                                    color = cs.textPrimary,
                                    fontSize = LedgeKitTextStyles.Heading2.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    lineHeight = LedgeKitTextStyles.Heading2.lineHeight
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "kg",
                                    color = cs.textSecondary,
                                    fontSize = LedgeKitTextStyles.Body3.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(bottom = 5.dp)
                                )
                            }
                            analytics.totalChangeKg?.let { chg ->
                                if (analytics.entryCount >= 2) {
                                    val isLoss = chg <= 0.0
                                    val badgeBg = if (isLoss) cs.surfaceSuccessSubtle else cs.surfaceWarningSubtle
                                    val badgeFg = if (isLoss) cs.textSuccess else cs.textWarning
                                    val arrow = if (isLoss) "↓" else "↑"
                                    Surface(shape = RoundedCornerShape(999.dp), color = badgeBg) {
                                        Text(
                                            text = String.format(Locale.US, "%s %.1f kg", arrow, abs(chg)),
                                            color = badgeFg,
                                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("All" to 0, "30D" to 30, "90D" to 90, "1Y" to 365).forEach { (label, days) ->
                                val sel = rangeDays == days
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (sel) accentSoft else cs.surfaceSecondary,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(30.dp)
                                        .clickable { rangeDays = days }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = label,
                                            color = if (sel) accent else cs.textSecondary,
                                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        WeightTrendChart(
                            entriesAsc = analytics.entriesAsc,
                            goalWeightKg = selectedProfile.goalWeightKg,
                            selectedPerson = selectedPerson,
                            accent = accent
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = quickWeightText,
                                onValueChange = { quickWeightText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                placeholder = { Text("Quick log (kg)", color = cs.textTertiary, fontSize = LedgeKitTextStyles.Body6.fontSize) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = cs.surfacePrimary,
                                    unfocusedContainerColor = cs.surfaceSecondary,
                                    focusedBorderColor = accent,
                                    unfocusedBorderColor = Color.Transparent,
                                    focusedTextColor = cs.textPrimary,
                                    unfocusedTextColor = cs.textPrimary,
                                    cursorColor = accent
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    val w = quickWeightText.toDoubleOrNull() ?: 0.0
                                    if (!w.isFinite() || w <= 0.0 || w > 400.0) {
                                        Toast.makeText(context, "Enter weight in kg", Toast.LENGTH_SHORT).show()
                                        return@Button
                                    }
                                    val item = WeightEntry(
                                        personName = selectedPerson,
                                        dateMillis = System.currentTimeMillis(),
                                        weightKg = w
                                    )
                                    quickWeightText = ""
                                    scope.launch {
                                        snapshot = WeightTrackerStore.upsertEntrySuspend(context, item)
                                        shadowSavedAt = withContext(Dispatchers.IO) {
                                            WeightTrackerStore.lastShadowBackupMillis(context)
                                        }
                                        Toast.makeText(
                                            context,
                                            "Logged ${String.format(Locale.US, "%.1f", w)} kg",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = CoreColors.Grayscale00),
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                                modifier = Modifier.height(52.dp)
                            ) {
                                Text("Log", fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            item {
                WeightBmiCard(
                    selectedPerson = selectedPerson,
                    selectedProfile = selectedProfile,
                    bmi = analytics.bmiResult,
                    accent = accent,
                    accentSoft = accentSoft,
                    onEditProfile = { showEditPersonDialog = true }
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    WeightStatTile(
                        label = "Lowest",
                        valueText = analytics.lowestWeightKg?.let { String.format(Locale.US, "%.1f kg", it) } ?: "—",
                        modifier = Modifier.weight(1f)
                    )
                    WeightStatTile(
                        label = "Average",
                        valueText = analytics.averageWeightKg?.let { String.format(Locale.US, "%.1f kg", it) } ?: "—",
                        modifier = Modifier.weight(1f)
                    )
                    WeightStatTile(
                        label = "Entries",
                        valueText = analytics.entryCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                WeightBackupStatusCard(
                    shadowSavedAt = shadowSavedAt,
                    isDriveConnected = isDriveConnected,
                    dailyDriveEnabled = dailyDriveEnabled,
                    accent = accent,
                    onBackupDriveNow = onBackupDriveNow,
                    onToggleDailyDrive = { enabled ->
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

            item {
                WeightHistoryCard(
                    selectedPerson = selectedPerson,
                    selectedProfile = selectedProfile,
                    entriesDesc = entriesDesc,
                    onEditEntry = { entry ->
                        editingEntry = entry
                        showLogDialog = true
                    },
                    onDeleteEntry = { entry ->
                        scope.launch {
                            snapshot = WeightTrackerStore.deleteEntrySuspend(context, entry.id)
                            shadowSavedAt = withContext(Dispatchers.IO) {
                                WeightTrackerStore.lastShadowBackupMillis(context)
                            }
                            Toast.makeText(context, "Entry deleted", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
            }
        }
    }

    if (showLogDialog) {
        WeightLogEntryDialog(
            selectedPerson = selectedPerson,
            selectedProfile = selectedProfile,
            editingEntry = editingEntry,
            onSave = { item ->
                scope.launch {
                    snapshot = WeightTrackerStore.upsertEntrySuspend(context, item)
                    shadowSavedAt = withContext(Dispatchers.IO) { WeightTrackerStore.lastShadowBackupMillis(context) }
                    Toast.makeText(
                        context,
                        "Saved ${String.format(Locale.US, "%.1f", item.weightKg)} kg & mirrored locally",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                showLogDialog = false
                editingEntry = null
            },
            onDismiss = {
                showLogDialog = false
                editingEntry = null
            }
        )
    }

    if (showAddPersonDialog) {
        PersonProfileDialog(
            title = "Add Person",
            initialProfile = WeightPersonProfile(name = ""),
            canDelete = false,
            onDismiss = { showAddPersonDialog = false },
            onSave = { profile ->
                scope.launch {
                    snapshot = WeightTrackerStore.addPersonProfileSuspend(context, profile)
                    selectedPerson = profile.name
                    shadowSavedAt = withContext(Dispatchers.IO) { WeightTrackerStore.lastShadowBackupMillis(context) }
                }
                showAddPersonDialog = false
            },
            onDelete = {}
        )
    }

    if (showEditPersonDialog) {
        PersonProfileDialog(
            title = "Edit Profile & Height",
            initialProfile = selectedProfile,
            canDelete = snapshot.profiles.size > 1,
            onDismiss = { showEditPersonDialog = false },
            onSave = { updated ->
                val oldPersonName = selectedProfile.name
                scope.launch {
                    snapshot = WeightTrackerStore.updatePersonProfileSuspend(context, oldPersonName, updated)
                    selectedPerson = updated.name
                    shadowSavedAt = withContext(Dispatchers.IO) { WeightTrackerStore.lastShadowBackupMillis(context) }
                    Toast.makeText(context, "Updated ${updated.name}'s profile", Toast.LENGTH_SHORT).show()
                }
                showEditPersonDialog = false
            },
            onDelete = {
                val toDelete = selectedProfile.name
                scope.launch {
                    val updatedSnap = WeightTrackerStore.deletePersonSuspend(context, toDelete)
                    snapshot = updatedSnap
                    selectedPerson = updatedSnap.persons.first()
                    shadowSavedAt = withContext(Dispatchers.IO) { WeightTrackerStore.lastShadowBackupMillis(context) }
                }
                showEditPersonDialog = false
            }
        )
    }

    if (showGuide) {
        FeatureWalkthroughDialog(
            screenTitle = "Weight & BMI Tracker",
            screenPurpose = "Track weight across family profiles, monitor live BMI and healthy weight ranges, and keep every log safe with automatic local shadow backups and daily Google Drive sync.",
            steps = listOf(
                WalkthroughStep(
                    title = "Multi-Person Profiles & Height",
                    badge = "Profiles",
                    whyItExists = "Tracks each family member separately with their own height (cm or ft/in), goal weight, and BMI curve.",
                    howToUse = "Tap 'Goal & Height' or double-tap any name pill to update height and target weight.",
                    icon = Icons.Default.People,
                    accent = accent
                ),
                WalkthroughStep(
                    title = "Live BMI & Healthy Weight Range",
                    badge = "BMI",
                    whyItExists = "Calculates your BMI automatically from height and latest weight and maps it onto the 4-zone color bar.",
                    howToUse = "Enter height once in your profile—BMI updates automatically with every new log.",
                    icon = Icons.Default.MonitorWeight,
                    accent = CoreColors.Green500
                ),
                WalkthroughStep(
                    title = "Auto Local Mirror & Drive Sync",
                    badge = "Zero Data Loss",
                    whyItExists = "Every save writes a verified shadow copy locally and syncs to Google Drive when connected.",
                    howToUse = "Tap the Cloud Upload icon in the top bar anytime or enable Daily Auto-Backup below.",
                    icon = Icons.Default.VerifiedUser,
                    accent = CoreColors.Green500
                ),
                WalkthroughStep(
                    title = "Quick Log & Calendar Picker",
                    badge = "Log",
                    whyItExists = "Log today's weight in one tap right below the chart, or pick any past date with a note.",
                    howToUse = "Enter kg in Quick Log or tap '+ Log Weight' for date selection and notes.",
                    icon = Icons.Default.CalendarMonth,
                    accent = accent
                )
            ),
            onDismiss = {
                scope.launch { WalkthroughPrefs.markSeenSuspend(context, "weight_tracker") }
                showGuide = false
            }
        )
    }

    if (showSettingsSheet) {
        val personEntryCount = snapshot.entries.count {
            it.personName.equals(selectedPerson, ignoreCase = true)
        }
        WeightSettingsSheet(
            selectedPerson = selectedPerson,
            existingEntryCount = personEntryCount,
            importMode = importMode,
            includeInBackup = includeInBackup,
            accent = accent,
            onSelectImportMode = { importMode = it },
            onImportFileClick = {
                importFileLauncher.launch(
                    arrayOf(
                        "text/csv",
                        "text/comma-separated-values",
                        "text/plain",
                        "application/json",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "application/vnd.ms-excel",
                        "*/*"
                    )
                )
            },
            onExportCsvClick = {
                val stamp = DateTimeFormatters.formatCompactTimestamp(System.currentTimeMillis(), includeTime = false)
                exportCsvLauncher.launch("LedgeKit_Weight_${selectedPerson}_$stamp.csv")
            },
            onExportExcelClick = {
                val stamp = DateTimeFormatters.formatCompactTimestamp(System.currentTimeMillis(), includeTime = false)
                exportExcelLauncher.launch("LedgeKit_Weight_${selectedPerson}_$stamp.xlsx")
            },
            onExportJsonClick = {
                val stamp = DateTimeFormatters.formatCompactTimestamp(System.currentTimeMillis(), includeTime = false)
                exportJsonLauncher.launch("LedgeKit_Weight_$stamp.json")
            },
            onToggleIncludeInBackup = { enabled ->
                includeInBackup = enabled
                WeightTrackerStore.setIncludedInBackup(context, enabled)
                Toast.makeText(
                    context,
                    if (enabled) "My Weight included in LedgeKit data backups" else "My Weight excluded from LedgeKit backups",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDismiss = { showSettingsSheet = false }
        )
    }
}
