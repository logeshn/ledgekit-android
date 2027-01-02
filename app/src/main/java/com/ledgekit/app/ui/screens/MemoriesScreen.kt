package com.ledgekit.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.HolidayStore
import com.ledgekit.app.data.MemoriesStore
import com.ledgekit.app.data.MemoryCategory
import com.ledgekit.app.data.MemoryEntry
import com.ledgekit.app.data.UpcomingBirthday
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import java.time.LocalDate
import java.time.YearMonth

private enum class MemoriesViewMode { LIST, CALENDAR, HOLIDAYS }

private const val SWIPE_THRESHOLD_PX = 72f
private const val MAX_SWIPE_PREVIEW_PX = 84f
private const val DAYS_IN_WEEK = 7
private const val MAX_DOTS_PER_DAY = 3

@Composable
fun MemoriesScreen(
    onBack: () -> Unit
) {
    val ctx = LocalContext.current
    val c = LedgeKitDesign.colors
    val today = remember { LocalDate.now() }

    var entries by remember { mutableStateOf(MemoriesStore.loadMemories(ctx)) }
    var holidayState by remember { mutableStateOf(HolidayStore.loadState(ctx)) }
    var selectedCategory by remember { mutableStateOf<MemoryCategory?>(null) }
    var viewMode by remember { mutableStateOf(MemoriesViewMode.LIST) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var visibleMonth by remember { mutableStateOf(YearMonth.from(today)) }
    var selectedCalDate by remember { mutableStateOf(today) }

    var showEditor by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<MemoryEntry?>(null) }
    var editorDefaultDate by remember { mutableStateOf(today) }

    val filteredEntries = remember(entries, selectedCategory, searchQuery) {
        MemoriesStore.filterMemories(entries, selectedCategory, searchQuery)
    }
    val upcomingBirthdays = remember(entries, today) {
        MemoriesStore.upcomingBirthdays(entries, today = today, withinDays = 60)
    }

    val groupedByMonth = remember(filteredEntries) {
        filteredEntries.groupBy { entry ->
            val ld = MemoriesStore.parseLocalDate(entry.dateIso)
            if (ld != null) MemoriesStore.formatMonthYear(ld) else "Other"
        }
    }

    Scaffold(
        containerColor = c.background,
        topBar = {
            MemoriesTopHeader(
                viewMode = viewMode,
                showSearch = showSearch,
                searchQuery = searchQuery,
                selectedCategory = selectedCategory,
                onBack = onBack,
                onToggleSearch = {
                    showSearch = !showSearch
                    if (!showSearch) searchQuery = ""
                },
                onSearchChange = { searchQuery = it },
                onViewModeChange = { viewMode = it },
                onSelectCategory = { selectedCategory = it }
            )
        },
        floatingActionButton = {
            if (viewMode != MemoriesViewMode.HOLIDAYS) {
            ExtendedFloatingActionButton(
                onClick = {
                    editingEntry = null
                    editorDefaultDate = if (viewMode == MemoriesViewMode.CALENDAR) selectedCalDate else today
                    showEditor = true
                },
                containerColor = c.actionPrimary,
                contentColor = Color.White,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.navigationBarsPadding()
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Add memory",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = LedgeKitTextStyles.Body4.fontSize
                )
            }
            }
        }
    ) { innerPadding ->
        if (viewMode == MemoriesViewMode.HOLIDAYS) {
            HolidayPlannerSection(
                plannerState = holidayState,
                initialYear = today.year,
                initialMonth = today.monthValue - 1,
                initialDay = today.dayOfMonth,
                onAddOrUpdateHoliday = { entry ->
                    holidayState = HolidayStore.addOrUpdateHoliday(ctx, entry)
                },
                onImportHolidays = { imported ->
                    holidayState = HolidayStore.importHolidays(ctx, imported)
                },
                onDeleteHoliday = { id ->
                    holidayState = HolidayStore.deleteHoliday(ctx, id)
                },
                onSetLeaveBalance = { bal ->
                    holidayState = HolidayStore.setLeaveBalance(ctx, bal)
                },
                onToggleBoost = { id ->
                    holidayState = HolidayStore.toggleAppliedBoost(ctx, id)
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            )
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 4-Stat Summary Row
            item(key = "stats_row") {
                MemoriesStatsRow(
                    entries = entries,
                    selectedCategory = selectedCategory,
                    onSelectCategory = { cat ->
                        selectedCategory = if (selectedCategory == cat) null else cat
                    }
                )
            }

            // Upcoming Birthdays Strip
            if (upcomingBirthdays.isNotEmpty() &&
                (selectedCategory == null || selectedCategory == MemoryCategory.BIRTHDAY) &&
                searchQuery.isBlank()
            ) {
                item(key = "upcoming_birthdays") {
                    UpcomingBirthdaysCard(
                        birthdays = upcomingBirthdays,
                        onClickEntry = { entry ->
                            editingEntry = entry
                            showEditor = true
                        }
                    )
                }
            }

            if (viewMode == MemoriesViewMode.CALENDAR) {
                item(key = "calendar_panel") {
                    MemoriesSwipeableCalendar(
                        visibleMonth = visibleMonth,
                        selectedDate = selectedCalDate,
                        today = today,
                        entries = filteredEntries,
                        onMonthChange = { visibleMonth = it },
                        onSelectDate = { selectedCalDate = it }
                    )
                }

                val dayEntries = MemoriesStore.entriesForDate(filteredEntries, selectedCalDate)
                item(key = "selected_day_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = MemoriesStore.formatFullDate(MemoriesStore.formatIsoDate(selectedCalDate)),
                            color = c.textPrimary,
                            fontSize = LedgeKitTextStyles.Body4.fontSize,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    editingEntry = null
                                    editorDefaultDate = selectedCalDate
                                    showEditor = true
                                },
                            shape = RoundedCornerShape(999.dp),
                            color = c.actionPrimary.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "+ Add on this day",
                                color = c.actionPrimary,
                                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                if (dayEntries.isEmpty()) {
                    item(key = "day_empty") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = c.surfacePrimary,
                            border = BorderStroke(1.dp, c.borderPrimary)
                        ) {
                            Text(
                                text = "No memories logged for this date yet.",
                                color = c.textSecondary,
                                fontSize = LedgeKitTextStyles.Caption4.fontSize,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(dayEntries, key = { "cal_${it.id}" }) { entry ->
                        MemoryTimelineCard(
                            entry = entry,
                            onClick = {
                                editingEntry = entry
                                showEditor = true
                            }
                        )
                    }
                }
            } else {
                // Timeline List View
                if (filteredEntries.isEmpty()) {
                    item(key = "empty_list") {
                        MemoriesEmptyState(
                            hasAnyEntries = entries.isNotEmpty(),
                            onAddClick = {
                                editingEntry = null
                                editorDefaultDate = today
                                showEditor = true
                            }
                        )
                    }
                } else {
                    groupedByMonth.forEach { (monthLabel, monthEntries) ->
                        item(key = "hdr_$monthLabel") {
                            Text(
                                text = monthLabel,
                                color = c.textSecondary,
                                fontSize = LedgeKitTextStyles.Caption4.fontSize,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                            )
                        }
                        items(monthEntries, key = { it.id }) { entry ->
                            MemoryTimelineCard(
                                entry = entry,
                                onClick = {
                                    editingEntry = entry
                                    showEditor = true
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        MemoryEditorSheet(
            initialEntry = editingEntry,
            defaultDate = editorDefaultDate,
            defaultCategory = selectedCategory,
            onDismiss = {
                showEditor = false
                editingEntry = null
            },
            onSave = { saved ->
                entries = MemoriesStore.saveMemory(ctx, saved)
                showEditor = false
                editingEntry = null
            },
            onDelete = { deleteId ->
                entries = MemoriesStore.deleteMemory(ctx, deleteId)
                showEditor = false
                editingEntry = null
            }
        )
    }
}

@Composable
private fun MemoriesTopHeader(
    viewMode: MemoriesViewMode,
    showSearch: Boolean,
    searchQuery: String,
    selectedCategory: MemoryCategory?,
    onBack: () -> Unit,
    onToggleSearch: () -> Unit,
    onSearchChange: (String) -> Unit,
    onViewModeChange: (MemoriesViewMode) -> Unit,
    onSelectCategory: (MemoryCategory?) -> Unit
) {
    val c = LedgeKitDesign.colors
    Surface(
        color = c.surfacePrimary,
        border = BorderStroke(0.dp, Color.Transparent),
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onBack),
                        shape = RoundedCornerShape(10.dp),
                        color = c.surfacePrimarySubtle,
                        border = BorderStroke(1.dp, c.borderPrimary)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = c.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Memories & Holiday Planner",
                            color = c.textPrimary,
                            fontSize = LedgeKitTextStyles.Title2.fontSize,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = "Movies · Places · Birthdays · Holidays",
                            color = c.textSecondary,
                            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onToggleSearch),
                        shape = RoundedCornerShape(10.dp),
                        color = if (showSearch) c.actionPrimary.copy(alpha = 0.14f) else c.surfacePrimarySubtle,
                        border = BorderStroke(1.dp, if (showSearch) c.actionPrimary else c.borderPrimary)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (showSearch) Icons.Default.Close else Icons.Default.Search,
                                contentDescription = "Search",
                                tint = if (showSearch) c.actionPrimary else c.textPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }

                }
            }

            // List / Calendar / Holidays segmented toggle
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = c.surfacePrimarySubtle,
                border = BorderStroke(1.dp, c.borderPrimary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        ViewModePill(
                            label = "List",
                            selected = viewMode == MemoriesViewMode.LIST,
                            onClick = { onViewModeChange(MemoriesViewMode.LIST) }
                        )
                    }
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        ViewModePill(
                            label = "Calendar",
                            selected = viewMode == MemoriesViewMode.CALENDAR,
                            onClick = { onViewModeChange(MemoriesViewMode.CALENDAR) }
                        )
                    }
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        ViewModePill(
                            label = "Holidays",
                            selected = viewMode == MemoriesViewMode.HOLIDAYS,
                            onClick = { onViewModeChange(MemoriesViewMode.HOLIDAYS) }
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showSearch && viewMode != MemoriesViewMode.HOLIDAYS) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search movies, places, friends, notes...", color = c.textTertiary) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.actionPrimary,
                        unfocusedBorderColor = c.borderPrimary,
                        focusedContainerColor = c.surfacePrimarySubtle,
                        unfocusedContainerColor = c.surfacePrimarySubtle,
                        focusedTextColor = c.textPrimary,
                        unfocusedTextColor = c.textPrimary
                    )
                )
            }

            // Category filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CategoryFilterChip(
                    label = "All",
                    selected = selectedCategory == null,
                    onClick = { onSelectCategory(null) }
                )
                MemoryCategory.entries.forEach { cat ->
                    CategoryFilterChip(
                        label = "${cat.emoji} ${cat.pluralLabel}",
                        selected = selectedCategory == cat,
                        onClick = { onSelectCategory(if (selectedCategory == cat) null else cat) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ViewModePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val c = LedgeKitDesign.colors
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) c.surfacePrimary else Color.Transparent
    ) {
        Text(
            text = label,
            color = if (selected) c.actionPrimary else c.textSecondary,
            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun CategoryFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val c = LedgeKitDesign.colors
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = if (selected) c.actionPrimary else c.surfacePrimarySubtle,
        border = BorderStroke(1.dp, if (selected) c.actionPrimary else c.borderPrimary)
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else c.textSecondary,
            fontSize = LedgeKitTextStyles.Caption4.fontSize,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun MemoriesStatsRow(
    entries: List<MemoryEntry>,
    selectedCategory: MemoryCategory?,
    onSelectCategory: (MemoryCategory) -> Unit
) {
    val c = LedgeKitDesign.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MemoryCategory.entries.forEach { cat ->
            val count = entries.count { it.category == cat }
            val accent = memoryCategoryAccent(cat, c.isDark)
            val isSelected = selectedCategory == cat
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelectCategory(cat) },
                shape = RoundedCornerShape(14.dp),
                color = c.surfacePrimary,
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) accent else c.borderPrimary
                )
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = count.toString(),
                        color = accent,
                        fontSize = LedgeKitTextStyles.Title2.fontSize,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = cat.pluralLabel,
                        color = c.textSecondary,
                        fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun UpcomingBirthdaysCard(
    birthdays: List<UpcomingBirthday>,
    onClickEntry: (MemoryEntry) -> Unit
) {
    val c = LedgeKitDesign.colors
    val bdayAccent = memoryCategoryAccent(MemoryCategory.BIRTHDAY, c.isDark)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = c.surfacePrimary,
        border = BorderStroke(1.dp, c.borderPrimary)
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
                Text(
                    text = "Upcoming Birthdays",
                    color = c.textPrimary,
                    fontSize = LedgeKitTextStyles.Caption4.fontSize,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${birthdays.size} soon",
                    color = c.actionPrimary,
                    fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                birthdays.forEach { item ->
                    val countdownText = when (item.daysUntil) {
                        0 -> "Today!"
                        1 -> "Tomorrow"
                        else -> "In ${item.daysUntil}d · ${MemoriesStore.formatShortDate(item.entry.dateIso)}"
                    }
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onClickEntry(item.entry) },
                        shape = RoundedCornerShape(12.dp),
                        color = bdayAccent.copy(alpha = if (c.isDark) 0.14f else 0.08f),
                        border = BorderStroke(1.dp, bdayAccent.copy(alpha = 0.28f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(text = "🎂", fontSize = 18.sp)
                            Column {
                                Text(
                                    text = item.entry.title,
                                    color = c.textPrimary,
                                    fontSize = LedgeKitTextStyles.Caption4.fontSize,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                                Text(
                                    text = countdownText,
                                    color = bdayAccent,
                                    fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryTimelineCard(
    entry: MemoryEntry,
    onClick: () -> Unit
) {
    val c = LedgeKitDesign.colors
    val accent = memoryCategoryAccent(entry.category, c.isDark)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = c.surfacePrimary,
        border = BorderStroke(1.dp, c.borderPrimary)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = if (c.isDark) 0.16f else 0.10f)),
                contentAlignment = Alignment.Center
            ) {
                Text(text = entry.category.emoji, fontSize = 18.sp)
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = entry.title,
                        color = c.textPrimary,
                        fontSize = LedgeKitTextStyles.Body4.fontSize,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = MemoriesStore.formatShortDate(entry.dateIso),
                        color = c.textTertiary,
                        fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Meta badges row
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (entry.subtitle.isNotBlank()) {
                        Text(
                            text = entry.subtitle,
                            color = c.textSecondary,
                            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (entry.repeatYearly) {
                        MemoryMetaBadge(
                            text = "Yearly",
                            color = memoryCategoryAccent(MemoryCategory.BIRTHDAY, c.isDark)
                        )
                    }
                    if (entry.category == MemoryCategory.MOVIE && entry.rating > 0) {
                        MemoryMetaBadge(
                            text = "★ ${entry.rating}/5",
                            color = if (c.isDark) CoreColors.Red400 else CoreColors.Red500
                        )
                    }
                    if (entry.costInr != null && entry.costInr > 0) {
                        MemoryMetaBadge(
                            text = "₹${entry.costInr}",
                            color = c.actionPrimary
                        )
                    }
                }

                if (entry.notes.isNotBlank()) {
                    Text(
                        text = entry.notes,
                        color = c.textSecondary,
                        fontSize = LedgeKitTextStyles.Caption4.fontSize,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun MemoryMetaBadge(text: String, color: Color) {
    val c = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = if (c.isDark) 0.18f else 0.11f)
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun MemoriesSwipeableCalendar(
    visibleMonth: YearMonth,
    selectedDate: LocalDate,
    today: LocalDate,
    entries: List<MemoryEntry>,
    onMonthChange: (YearMonth) -> Unit,
    onSelectDate: (LocalDate) -> Unit
) {
    val c = LedgeKitDesign.colors
    val monthEntriesByDay = remember(entries, visibleMonth) {
        MemoriesStore.entriesForMonth(entries, visibleMonth.year, visibleMonth.monthValue)
    }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }

    val firstDayOfMonth = visibleMonth.atDay(1)
    // Sunday = 0, Monday = 1, ..., Saturday = 6
    val leadingBlanks = firstDayOfMonth.dayOfWeek.value % DAYS_IN_WEEK
    val daysInMonth = visibleMonth.lengthOfMonth()
    val totalCells = ((leadingBlanks + daysInMonth + DAYS_IN_WEEK - 1) / DAYS_IN_WEEK) * DAYS_IN_WEEK

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(visibleMonth) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { _, dragAmount ->
                        dragOffsetPx = (dragOffsetPx + dragAmount)
                            .coerceIn(-MAX_SWIPE_PREVIEW_PX, MAX_SWIPE_PREVIEW_PX)
                    },
                    onDragEnd = {
                        when {
                            dragOffsetPx <= -SWIPE_THRESHOLD_PX -> onMonthChange(visibleMonth.plusMonths(1))
                            dragOffsetPx >= SWIPE_THRESHOLD_PX -> onMonthChange(visibleMonth.minusMonths(1))
                        }
                        dragOffsetPx = 0f
                    },
                    onDragCancel = { dragOffsetPx = 0f }
                )
            },
        shape = RoundedCornerShape(18.dp),
        color = c.surfacePrimary,
        border = BorderStroke(1.dp, c.borderPrimary)
    ) {
        Column(
            modifier = Modifier
                .padding(12.dp)
                .graphicsLayer { translationX = dragOffsetPx * 0.28f },
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { onMonthChange(visibleMonth.minusMonths(1)) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Previous month", tint = c.textPrimary)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = MemoriesStore.formatMonthYear(firstDayOfMonth),
                        color = c.textPrimary,
                        fontSize = LedgeKitTextStyles.Body4.fontSize,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Swipe left or right to change month",
                        color = c.textTertiary,
                        fontSize = 10.sp
                    )
                }
                IconButton(
                    onClick = { onMonthChange(visibleMonth.plusMonths(1)) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "Next month", tint = c.textPrimary)
                }
            }

            // Weekday labels
            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("S", "M", "T", "W", "T", "F", "S").forEach { wd ->
                    Text(
                        text = wd,
                        color = c.textTertiary,
                        fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Calendar grid
            val rowCount = totalCells / DAYS_IN_WEEK
            for (r in 0 until rowCount) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    for (col in 0 until DAYS_IN_WEEK) {
                        val cellIndex = r * DAYS_IN_WEEK + col
                        val dayNum = cellIndex - leadingBlanks + 1
                        if (dayNum !in 1..daysInMonth) {
                            Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                        } else {
                            val cellDate = visibleMonth.atDay(dayNum)
                            val isSelected = cellDate == selectedDate
                            val isToday = cellDate == today
                            val dayMemories = monthEntriesByDay[dayNum].orEmpty()

                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectDate(cellDate) },
                                shape = RoundedCornerShape(10.dp),
                                color = when {
                                    isSelected -> c.actionPrimary
                                    isToday -> c.actionPrimary.copy(alpha = 0.12f)
                                    else -> Color.Transparent
                                },
                                border = if (isToday && !isSelected) {
                                    BorderStroke(1.dp, c.actionPrimary.copy(alpha = 0.4f))
                                } else {
                                    null
                                }
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = dayNum.toString(),
                                        color = when {
                                            isSelected -> Color.White
                                            isToday -> c.actionPrimary
                                            else -> c.textPrimary
                                        },
                                        fontSize = LedgeKitTextStyles.Caption4.fontSize,
                                        fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium
                                    )
                                    if (dayMemories.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            dayMemories
                                                .map { it.category }
                                                .distinct()
                                                .take(MAX_DOTS_PER_DAY)
                                                .forEach { cat ->
                                                    Box(
                                                        modifier = Modifier
                                                            .size(4.dp)
                                                            .clip(CircleShape)
                                                            .background(
                                                                if (isSelected) {
                                                                    Color.White
                                                                } else {
                                                                    memoryCategoryAccent(cat, c.isDark)
                                                                }
                                                            )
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
        }
    }
}

@Composable
private fun MemoriesEmptyState(
    hasAnyEntries: Boolean,
    onAddClick: () -> Unit
) {
    val c = LedgeKitDesign.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = c.surfacePrimary,
        border = BorderStroke(1.dp, c.borderPrimary)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(text = "🎬  📍  🎂  ✨", fontSize = 24.sp)
            Text(
                text = if (hasAnyEntries) "No matching memories" else "Capture your everyday memories",
                color = c.textPrimary,
                fontSize = LedgeKitTextStyles.Title2.fontSize,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (hasAnyEntries) {
                    "Try clearing your search or switching the category filter."
                } else {
                    "Log movies you watched, places you visited, friends' birthdays, and simple moments by date."
                },
                color = c.textSecondary,
                fontSize = LedgeKitTextStyles.Caption4.fontSize,
                textAlign = TextAlign.Center
            )
            if (!hasAnyEntries) {
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onAddClick,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.actionPrimary,
                        contentColor = Color.White
                    )
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add your first memory", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
