package com.ledgekit.app.ui.screens

import androidx.compose.ui.res.stringResource
import com.ledgekit.app.R

import com.ledgekit.app.ui.theme.D3Colors

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.app.DatePickerDialog
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.ledgekit.app.data.WeightPersonProfile
import com.ledgekit.app.data.WeightTrackerSnapshot
import com.ledgekit.app.data.WeightTrackerStore
import com.ledgekit.app.ui.components.FeatureWalkthroughDialog
import com.ledgekit.app.ui.components.TactileFloatingPillBadge
import androidx.compose.animation.animateContentSize
import com.ledgekit.app.ui.components.TactileCircularProgressRing
import com.ledgekit.app.ui.theme.D3SpringPreset
import com.ledgekit.app.ui.theme.D3Springs
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.components.WalkthroughPrefs
import com.ledgekit.app.ui.components.WalkthroughStep
import com.ledgekit.app.data.DateTimeFormatters
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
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
    var showLogDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<WeightEntry?>(null) }
    var showAddPersonDialog by remember { mutableStateOf(false) }
    var showEditPersonDialog by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(false) }
    var shadowSavedAt by remember { mutableLongStateOf(0L) }
    var dailyDriveEnabled by remember { mutableStateOf(false) }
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
    }

    val selectedProfile = remember(snapshot.profiles, selectedPerson) {
        snapshot.profiles.firstOrNull { it.name.equals(selectedPerson, ignoreCase = true) }
            ?: WeightPersonProfile(name = selectedPerson)
    }


    val filteredEntries = remember(snapshot.entries, selectedPerson, rangeDays) {
        val forPerson = snapshot.entries.filter { it.personName.equals(selectedPerson, ignoreCase = true) }
        if (rangeDays <= 0) forPerson
        else {
            val cutoff = System.currentTimeMillis() - rangeDays * 86_400_000L
            forPerson.filter { it.dateMillis >= cutoff }
        }
    }
    val analytics = remember(filteredEntries, selectedPerson, selectedProfile.heightCm) {
        WeightTrackerStore.computeAnalytics(selectedPerson, filteredEntries, selectedProfile.heightCm)
    }
    val entriesDesc = remember(analytics) { analytics.entriesAsc.reversed() }

    val cs = LedgeKitDesign.colors
    Scaffold(
        containerColor = cs.background,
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
                            tint = LedgeKitDesign.colors.textInfo,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.screen_weight_tracker),
                            color = D3Colors.DarkTextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = D3Colors.DarkTextPrimary)
                    }
                },
                actions = {
                    IconButton(onClick = { showGuide = true }) {
                        Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = "Guide", tint = D3Colors.SignalBright)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = D3Colors.DarkBgWindow)
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingEntry = null
                    showLogDialog = true
                },
                containerColor = TactileVelocityTokens.royalBlueCta,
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
                .background(cs.background),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Multi-Person Switcher Strip (single-tap to switch, double-tap to edit profile & height)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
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
                                color = if (sel) TactileVelocityTokens.royalBlueCta else cs.surfacePrimary,
                                border = BorderStroke(
                                    1.dp,
                                    if (sel) TactileVelocityTokens.royalBlueCta else cs.borderPrimary
                                ),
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
                                Row(
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = null,
                                        tint = if (sel) Color.White else cs.textSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = profile.name,
                                        color = if (sel) Color.White else cs.textSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                        AssistChip(
                            onClick = { showAddPersonDialog = true },
                            leadingIcon = { Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(14.dp)) },
                            label = { Text("Add Person", fontSize = 12.sp) }
                        )
                    }
                    Text(
                        text = "Double-tap a person's name to edit height, goal & profile",
                        color = Color(0xFF64748B),
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                }
            }

            // Current Weight + Change Sky-Blue Velocity Hero Card
            item {
                val heroInk = TactileVelocityTokens.skyHeroInk()
                val heroMuted = TactileVelocityTokens.skyHeroMutedInk()
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, TactileVelocityTokens.skyHeroBorder()),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(TactileVelocityTokens.skyHeroBrush())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("${selectedPerson.uppercase()} • CURRENT WEIGHT", color = heroMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = analytics.currentWeightKg?.let { String.format(Locale.US, "%.1f kg", it) } ?: "— kg",
                                    color = heroInk,
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                if (selectedProfile.goalWeightKg > 0.0 && analytics.currentWeightKg != null) {
                                    val toGoal = analytics.currentWeightKg - selectedProfile.goalWeightKg
                                    val goalText = when {
                                        abs(toGoal) < 0.2 -> "🎯 Goal reached (${String.format(Locale.US, "%.1f", selectedProfile.goalWeightKg)} kg)"
                                        toGoal > 0.0 -> "🎯 ${String.format(Locale.US, "%.1f", toGoal)} kg to goal (${String.format(Locale.US, "%.1f", selectedProfile.goalWeightKg)} kg)"
                                        else -> "🎯 ${String.format(Locale.US, "%.1f", abs(toGoal))} kg below goal (${String.format(Locale.US, "%.1f", selectedProfile.goalWeightKg)} kg)"
                                    }
                                    Text(goalText, color = LedgeKitDesign.colors.textInfo, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            val startW = analytics.startWeightKg
                            val curW = analytics.currentWeightKg
                            val goalW = selectedProfile.goalWeightKg
                            val goalProgress = if (startW != null && curW != null && goalW > 0.0 && abs(startW - goalW) > 0.1) {
                                ((startW - curW) / (startW - goalW)).toFloat().coerceIn(0f, 1f)
                            } else {
                                (analytics.entryCount / 10f).coerceIn(0.1f, 1f)
                            }
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.animateContentSize(D3Springs.spec(D3SpringPreset.SETTLE))
                            ) {
                                TactileCircularProgressRing(
                                    progress = goalProgress,
                                    size = 58.dp,
                                    strokeWidth = 5.5.dp,
                                    activeColor = if (goalProgress >= 0.99f) Color(0xFF10B981) else TactileVelocityTokens.royalBlueCta,
                                    trackColor = TactileVelocityTokens.limeMeterTrack(),
                                    labelColor = heroInk
                                )
                                analytics.totalChangeKg?.let { chg ->
                                    if (analytics.entryCount >= 2) {
                                        val sign = if (chg > 0.0) "+" else ""
                                        Text(
                                            text = String.format(Locale.US, "%s%.1f kg", sign, chg),
                                            color = heroMuted,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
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

            // BMI Analytics Card
            item {
                val bmi = analytics.bmiResult
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = D3Colors.DarkBgCard,
                    border = BorderStroke(1.dp, D3Colors.DarkBorderSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showEditPersonDialog = true }
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("BMI & HEALTHY RANGE", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                            Text(
                                text = if (selectedProfile.heightCm > 0.0) {
                                    String.format(Locale.US, "Height: %.0f cm • Edit", selectedProfile.heightCm)
                                } else {
                                    "Set Height →"
                                },
                                color = D3Colors.SignalBright,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (selectedProfile.heightCm < 50.0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Add $selectedPerson's height (cm or ft/in) to calculate BMI and healthy weight range.",
                                    color = LedgeKitDesign.colors.textSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = { showEditPersonDialog = true },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Text("Add Height", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        } else if (bmi == null) {
                            Text(
                                text = "Log your first weight entry to see your live BMI score.",
                                color = LedgeKitDesign.colors.textSecondary,
                                fontSize = 12.sp
                            )
                        } else {
                            val bmiColor = when (bmi.category) {
                                "Underweight" -> Color(0xFF38BDF8)
                                "Normal" -> Color(0xFF34D399)
                                "Overweight" -> Color(0xFFFBBF24)
                                else -> Color(0xFFFB7185)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.Bottom,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = String.format(Locale.US, "%.1f", bmi.bmi),
                                        color = D3Colors.DarkTextPrimary,
                                        fontSize = 28.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(99.dp),
                                        color = bmiColor.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = bmi.category,
                                            color = bmiColor,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Healthy range", color = Color(0xFF64748B), fontSize = 10.sp)
                                    Text(
                                        text = String.format(Locale.US, "%.1f – %.1f kg", bmi.healthyMinKg, bmi.healthyMaxKg),
                                        color = LedgeKitDesign.colors.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            // 4-Zone Visual BMI Bar (14.0 to 36.0 scale)
                            val clampedFrac = ((bmi.bmi - 14.0) / (36.0 - 14.0)).toFloat().coerceIn(0.02f, 0.98f)
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(16.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(99.dp))
                                ) {
                                    Box(Modifier.weight(4.5f).fillMaxHeight().background(Color(0xFF38BDF8)))
                                    Box(Modifier.weight(6.5f).fillMaxHeight().background(Color(0xFF34D399)))
                                    Box(Modifier.weight(5.0f).fillMaxHeight().background(Color(0xFFFBBF24)))
                                    Box(Modifier.weight(6.0f).fillMaxHeight().background(Color(0xFFFB7185)))
                                }
                                Box(
                                    modifier = Modifier
                                        .offset(x = (maxWidth - 14.dp) * clampedFrac)
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(D3Colors.DarkTextPrimary)
                                )
                            }

                            val adviceLine = when {
                                abs(bmi.deltaToHealthyKg) < 0.1 -> "You are within the healthy BMI range (18.5 – 24.9)."
                                bmi.deltaToHealthyKg < 0.0 -> String.format(Locale.US, "~%.1f kg above the healthy range upper limit.", abs(bmi.deltaToHealthyKg))
                                else -> String.format(Locale.US, "~%.1f kg below the healthy range lower limit.", bmi.deltaToHealthyKg)
                            }
                            Text(adviceLine, color = LedgeKitDesign.colors.textSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }

            // Local Atomic Shadow Mirror + Daily Drive Backup Status Bar
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = D3Colors.DarkBgElevated,
                    border = BorderStroke(1.dp, D3Colors.DarkBorderSubtle),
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
                                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = LedgeKitDesign.colors.textSuccess, modifier = Modifier.size(16.dp))
                                Text(
                                    text = if (shadowSavedAt > 0L) {
                                        "Local mirror protected • ${DateTimeFormatters.formatTime12Hour(shadowSavedAt)}"
                                    } else {
                                        "Auto local mirror active on every save"
                                    },
                                    color = LedgeKitDesign.colors.textPrimary,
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
                                color = LedgeKitDesign.colors.textSecondary,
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
                            color = if (sel) TactileVelocityTokens.royalBlueCta else LedgeKitDesign.colors.surfacePrimary,
                            border = BorderStroke(1.dp, if (sel) Color(0xFFA78BFA) else D3Colors.DarkBorderSubtle),
                            modifier = Modifier.clickable { rangeDays = days }
                        ) {
                            Text(
                                text = label,
                                color = if (sel) Color.White else LedgeKitDesign.colors.textSecondary,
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
                    color = D3Colors.DarkBgCard,
                    border = BorderStroke(1.dp, D3Colors.DarkBorderStrong),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("WEIGHT TREND", color = LedgeKitDesign.colors.textInfo, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        if (analytics.entriesAsc.size < 2) {
                            Text(
                                text = "Log at least 2 entries for $selectedPerson to see the progress curve.",
                                color = LedgeKitDesign.colors.textSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(vertical = 18.dp)
                            )
                        } else {
                            val pts = analytics.entriesAsc
                            val minVal = (pts.minOf { it.weightKg } - 1.0).coerceAtLeast(0.0)
                            val maxVal = pts.maxOf { it.weightKg } + 1.0
                            val span = (maxVal - minVal).coerceAtLeast(1.0)

                            val chartDotBg = D3Colors.DarkBgApp
                            val chartGridColor = D3Colors.DarkBorderSubtle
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
                                        color = chartGridColor,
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
                                            TactileVelocityTokens.royalBlueCta.copy(alpha = 0.28f),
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
                                    color = TactileVelocityTokens.royalBlueCta,
                                    style = Stroke(width = 5f, cap = StrokeCap.Round)
                                )

                                coords.forEach { pt ->
                                    drawCircle(color = chartDotBg, radius = 8f, center = pt)
                                    drawCircle(color = Color(0xFFC4B5FD), radius = 5f, center = pt)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(DateTimeFormatters.formatDayMonth(pts.first().dateMillis), color = Color(0xFF64748B), fontSize = 11.sp)
                                Text("${pts.size} entries", color = Color(0xFF64748B), fontSize = 11.sp)
                                Text(DateTimeFormatters.formatDayMonth(pts.last().dateMillis), color = Color(0xFF64748B), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // History Header
            item {
                Text(
                    text = "LOG HISTORY (${entriesDesc.size})",
                    color = LedgeKitDesign.colors.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            if (entriesDesc.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = D3Colors.DarkBgCard,
                        border = BorderStroke(1.dp, D3Colors.DarkBorderStrong),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.MonitorWeight, contentDescription = null, tint = LedgeKitDesign.colors.textInfo, modifier = Modifier.size(36.dp))
                            Text("No weight entries for $selectedPerson", color = D3Colors.DarkTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "Tap '+ Log Weight' anytime, pick a date from the calendar, and enter weight in kg.",
                                color = LedgeKitDesign.colors.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(entriesDesc, key = { _, e -> e.id }) { idx, entry ->
                    val prevOlder = entriesDesc.getOrNull(idx + 1)
                    val delta = prevOlder?.let { entry.weightKg - it.weightKg }
                    val entryBmi = WeightTrackerStore.computeBmi(entry.weightKg, selectedProfile.heightCm)

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = D3Colors.DarkBgCard,
                        border = BorderStroke(1.dp, D3Colors.DarkBorderStrong),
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
                                    text = DateTimeFormatters.formatDayMonthYear(entry.dateMillis),
                                    color = D3Colors.DarkTextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                val subText = buildString {
                                    if (entryBmi != null) {
                                        append(String.format(Locale.US, "BMI %.1f (%s)", entryBmi.bmi, entryBmi.category))
                                    }
                                    if (entry.note.isNotBlank()) {
                                        if (isNotEmpty()) append(" • ")
                                        append(entry.note)
                                    }
                                }
                                if (subText.isNotBlank()) {
                                    Text(subText, color = LedgeKitDesign.colors.textSecondary, fontSize = 11.sp)
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = String.format(Locale.US, "%.1f kg", entry.weightKg),
                                        color = D3Colors.DarkTextPrimary,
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
                                        scope.launch {
                                            snapshot = WeightTrackerStore.deleteEntrySuspend(context, entry.id)
                                            shadowSavedAt = withContext(Dispatchers.IO) { WeightTrackerStore.lastShadowBackupMillis(context) }
                                            Toast.makeText(context, "Entry deleted", Toast.LENGTH_SHORT).show()
                                        }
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
        val liveW = weightText.toDoubleOrNull()
        val liveBmi = WeightTrackerStore.computeBmi(liveW, selectedProfile.heightCm)

        AlertDialog(
            onDismissRequest = {
                showLogDialog = false
                editingEntry = null
            },
            containerColor = D3Colors.DarkBgCard,
            titleContentColor = D3Colors.DarkTextPrimary,
            textContentColor = D3Colors.DarkTextSecondary,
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

                    if (liveBmi != null) {
                        Text(
                            text = String.format(Locale.US, "BMI: %.1f (%s)", liveBmi.bmi, liveBmi.category),
                            color = LedgeKitDesign.colors.textSuccess,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = D3Colors.DarkBgElevated,
                        border = BorderStroke(1.dp, D3Colors.DarkBorderStrong),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val zone = ZoneId.systemDefault()
                                val current = Instant.ofEpochMilli(pickedDateMillis).atZone(zone).toLocalDate()
                                DatePickerDialog(
                                    context,
                                    { _, y, m, d ->
                                        pickedDateMillis = LocalDate.of(y, m + 1, d)
                                            .atTime(8, 0)
                                            .atZone(zone)
                                            .toInstant()
                                            .toEpochMilli()
                                    },
                                    current.year,
                                    current.monthValue - 1,
                                    current.dayOfMonth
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
                                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = LedgeKitDesign.colors.textInfo, modifier = Modifier.size(18.dp))
                                Text("Date", color = LedgeKitDesign.colors.textSecondary, fontSize = 13.sp)
                            }
                            Text(DateTimeFormatters.formatDayMonthYear(pickedDateMillis), color = D3Colors.DarkTextPrimary, fontWeight = FontWeight.Bold)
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
                        if (!w.isFinite() || w <= 0.0 || w > 400.0) {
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
                        scope.launch {
                            snapshot = WeightTrackerStore.upsertEntrySuspend(context, item)
                            shadowSavedAt = withContext(Dispatchers.IO) { WeightTrackerStore.lastShadowBackupMillis(context) }
                            Toast.makeText(context, "Saved ${String.format(Locale.US, "%.1f", w)} kg & mirrored locally", Toast.LENGTH_SHORT).show()
                        }
                        showLogDialog = false
                        editingEntry = null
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

    // Add Person Profile Dialog (Name + Height cm or ft/in + optional Goal/Age/Gender)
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

    // Edit Person Profile & Height Dialog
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
            screenPurpose = "A clean, multi-person weight and BMI tracker where you can log weight on any calendar date, monitor BMI and healthy weight ranges, and stay protected with automatic local shadow backups and daily Google Drive sync.",
            steps = listOf(
                WalkthroughStep(
                    title = "Multi-Person Profiles & Height",
                    badge = "Profiles",
                    whyItExists = "Tracks each family member separately with their own height (cm or ft/in), optional goal weight, and BMI curve.",
                    howToUse = "Tap 'Profile & Height' to set height and goal weight for BMI, or 'Add Person' to add another person.",
                    icon = Icons.Default.People,
                    accent = Color(0xFF38BDF8)
                ),
                WalkthroughStep(
                    title = "Live BMI & Healthy Weight Range",
                    badge = "BMI",
                    whyItExists = "Calculates your BMI automatically from height and latest weight, shows your zone on the color bar, and tells you the healthy weight range for your height.",
                    howToUse = "Enter height once in 'Profile & Height'—BMI updates automatically on every new log.",
                    icon = Icons.Default.MonitorWeight,
                    accent = Color(0xFF34D399)
                ),
                WalkthroughStep(
                    title = "Auto Local Mirror & Daily Drive Sync",
                    badge = "Zero Data Loss",
                    whyItExists = "Every save writes a verified shadow copy locally (rotating & cleaning up old files automatically) and syncs daily to Google Drive when enabled.",
                    howToUse = "Toggle 'Daily Google Drive Auto-Backup' ON or tap 'Sync Drive' anytime when signed in with Google.",
                    icon = Icons.Default.VerifiedUser,
                    accent = Color(0xFF10B981)
                ),
                WalkthroughStep(
                    title = "+ Log Weight & Calendar Picker",
                    badge = "Log",
                    whyItExists = "Lets you log weight anytime—for today or any past calendar date—without forcing weekly or monthly schedules.",
                    howToUse = "Tap '+ Log Weight', enter kg, pick any date from the calendar, and tap Save.",
                    icon = Icons.Default.CalendarMonth,
                    accent = Color(0xFFA78BFA)
                )
            ),
            onDismiss = {
                scope.launch { WalkthroughPrefs.markSeenSuspend(context, "weight_tracker") }
                showGuide = false
            }
        )
    }
}
