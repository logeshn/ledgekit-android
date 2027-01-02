package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.HolidayEntry
import com.ledgekit.app.data.HolidayPlannerState
import com.ledgekit.app.data.HolidayStore
import com.ledgekit.app.data.HolidayType
import com.ledgekit.app.data.LeaveBoostSuggestion
import com.ledgekit.app.ui.components.LedgeKitButtonShape
import com.ledgekit.app.ui.components.LedgeKitInputShape
import com.ledgekit.app.ui.components.TactileSegmentedDotRow
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.components.d3SpringPress
import com.ledgekit.app.ui.components.ledgeKitOutlinedTextFieldColors
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitLetterSpacing
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import java.time.LocalDate

private enum class HolidaySubTab(val label: String) {
    CALENDAR("Calendar"),
    BOOST("Leave Boost"),
    ALL("All")
}

private enum class HolidayListFilter(val label: String) {
    ALL("All"),
    OFFICIAL("Official"),
    OPTIONAL("Optional")
}

private val BridgeLeaveTint = Color(0xFF6D28D9)
private val BridgeLeaveBgLight = Color(0xFFF5F3FF)

@Composable
internal fun HolidayPlannerSection(
    plannerState: HolidayPlannerState,
    initialYear: Int,
    initialMonth: Int,
    initialDay: Int,
    onAddOrUpdateHoliday: (HolidayEntry) -> Unit,
    onImportHolidays: (List<HolidayEntry>) -> Unit,
    onDeleteHoliday: (String) -> Unit,
    onSetLeaveBalance: (Int) -> Unit,
    onToggleBoost: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var year by rememberSaveable { mutableIntStateOf(initialYear) }
    var month by rememberSaveable { mutableIntStateOf(initialMonth) }
    var selectedDay by rememberSaveable { mutableIntStateOf(initialDay) }
    var subTabName by rememberSaveable { mutableStateOf(HolidaySubTab.CALENDAR.name) }
    var listFilterName by rememberSaveable { mutableStateOf(HolidayListFilter.ALL.name) }
    var showPngImport by remember { mutableStateOf(false) }
    var showAddSheet by remember { mutableStateOf(false) }

    val subTab = HolidaySubTab.entries.firstOrNull { it.name == subTabName } ?: HolidaySubTab.CALENDAR
    val listFilter = HolidayListFilter.entries.firstOrNull { it.name == listFilterName } ?: HolidayListFilter.ALL

    val boosts = remember(plannerState.holidays) { HolidayStore.computeLeaveBoosts(plannerState.holidays) }
    val appliedLeaveMap = remember(plannerState.holidays, plannerState.appliedBoostIds) {
        HolidayStore.appliedLeaveDateMap(plannerState.holidays, plannerState.appliedBoostIds)
    }
    val usedLeaves = remember(boosts, plannerState.appliedBoostIds) {
        boosts.filter { it.id in plannerState.appliedBoostIds }.sumOf { it.leavesNeeded }
    }
    val totalUnlockedDays = remember(boosts, plannerState.appliedBoostIds) {
        boosts.filter { it.id in plannerState.appliedBoostIds }.sumOf { it.totalDaysOff }
    }
    val remainingLeaves = (plannerState.leaveBalance - usedLeaves).coerceAtLeast(0)
    val holidayByDate = remember(plannerState.holidays) { plannerState.holidays.associateBy { it.dateIso } }

    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .background(LedgeKitDesign.colors.background),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "holiday_hero") {
            HolidayHeroCard(
                monthTitle = HolidayStore.formatMonthYear(year, month),
                holidayCount = plannerState.holidays.size,
                remainingLeaves = remainingLeaves,
                boostCount = boosts.size,
                onOpenPngImport = { showPngImport = true },
                onOpenAdd = { showAddSheet = true }
            )
        }

        item(key = "holiday_subtabs") {
            HolidaySubTabBar(
                activeSubTab = subTab,
                holidayCount = plannerState.holidays.size,
                onSelect = { subTabName = it.name }
            )
        }

        when (subTab) {
            HolidaySubTab.CALENDAR -> {
                item(key = "holiday_month_grid") {
                    HolidayMonthGridCard(
                        year = year,
                        month = month,
                        selectedDay = selectedDay,
                        holidayByDate = holidayByDate,
                        appliedLeaveMap = appliedLeaveMap,
                        onPrevMonth = {
                            if (month == 0) {
                                month = 11
                                year -= 1
                            } else {
                                month -= 1
                            }
                            selectedDay = 1
                        },
                        onNextMonth = {
                            if (month == 11) {
                                month = 0
                                year += 1
                            } else {
                                month += 1
                            }
                            selectedDay = 1
                        },
                        onSelectDay = { selectedDay = it }
                    )
                }
                item(key = "holiday_selected_day") {
                    val selectedIso = formatIso(year, month, selectedDay)
                    HolidaySelectedDayCard(
                        dateIso = selectedIso,
                        holiday = holidayByDate[selectedIso],
                        appliedLeave = appliedLeaveMap[selectedIso],
                        onAddHoliday = { showAddSheet = true },
                        onDeleteHoliday = onDeleteHoliday,
                        onUndoBoost = onToggleBoost
                    )
                }
            }

            HolidaySubTab.BOOST -> {
                item(key = "leave_boost_summary") {
                    LeaveBoostSummaryCard(
                        leaveBalance = plannerState.leaveBalance,
                        usedLeaves = usedLeaves,
                        remainingLeaves = remainingLeaves,
                        totalUnlockedDays = totalUnlockedDays,
                        onDecBalance = { onSetLeaveBalance(plannerState.leaveBalance - 1) },
                        onIncBalance = { onSetLeaveBalance(plannerState.leaveBalance + 1) }
                    )
                }
                if (boosts.isEmpty()) {
                    item(key = "leave_boost_empty") {
                        HolidayEmptyCard(
                            title = "No bridge-leave opportunities yet",
                            subtitle = "Import your official holiday PNG or add Thursday, Tuesday, or Wednesday holidays to see 4-day and 5-day long weekend tips.",
                            ctaLabel = "Import Holiday PNG",
                            onCta = { showPngImport = true }
                        )
                    }
                } else {
                    items(boosts, key = { it.id }) { boost ->
                        LeaveBoostSuggestionRow(
                            boost = boost,
                            isApplied = boost.id in plannerState.appliedBoostIds,
                            onToggle = { onToggleBoost(boost.id) }
                        )
                    }
                }
            }

            HolidaySubTab.ALL -> {
                item(key = "holiday_list_filters") {
                    HolidayListFilterRow(
                        activeFilter = listFilter,
                        onSelect = { listFilterName = it.name },
                        onImportPng = { showPngImport = true }
                    )
                }
                val filtered = plannerState.holidays.filter { entry ->
                    when (listFilter) {
                        HolidayListFilter.ALL -> true
                        HolidayListFilter.OFFICIAL -> entry.type == HolidayType.OFFICIAL
                        HolidayListFilter.OPTIONAL -> entry.type == HolidayType.OPTIONAL
                    }
                }
                if (filtered.isEmpty()) {
                    item(key = "holiday_list_empty") {
                        HolidayEmptyCard(
                            title = "No holidays added yet",
                            subtitle = "Upload a PNG holiday list or add holidays manually to build your yearly calendar.",
                            ctaLabel = "Import Holiday PNG",
                            onCta = { showPngImport = true }
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { entry ->
                        HolidayListRow(
                            entry = entry,
                            onJump = {
                                runCatching { LocalDate.parse(entry.dateIso) }.getOrNull()?.let { dt ->
                                    year = dt.year
                                    month = dt.monthValue - 1
                                    selectedDay = dt.dayOfMonth
                                    subTabName = HolidaySubTab.CALENDAR.name
                                }
                            },
                            onDelete = { onDeleteHoliday(entry.id) }
                        )
                    }
                }
            }
        }
    }

    if (showPngImport) {
        HolidayPngImportSheet(
            existingDates = holidayByDate.keys,
            defaultYear = year,
            onDismiss = { showPngImport = false },
            onImport = { entries ->
                onImportHolidays(entries)
                showPngImport = false
            }
        )
    }

    if (showAddSheet) {
        AddHolidayBottomSheet(
            defaultDateIso = formatIso(year, month, selectedDay),
            onDismiss = { showAddSheet = false },
            onSave = { entry ->
                onAddOrUpdateHoliday(entry)
                runCatching { LocalDate.parse(entry.dateIso) }.getOrNull()?.let { dt ->
                    year = dt.year
                    month = dt.monthValue - 1
                    selectedDay = dt.dayOfMonth
                }
                showAddSheet = false
            }
        )
    }
}

@Composable
private fun HolidayHeroCard(
    monthTitle: String,
    holidayCount: Int,
    remainingLeaves: Int,
    boostCount: Int,
    onOpenPngImport: () -> Unit,
    onOpenAdd: () -> Unit
) {
    val ink = TactileVelocityTokens.limeHeroInk()
    val subInk = TactileVelocityTokens.limeHeroSubInk()

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, TactileVelocityTokens.limeHeroBorder()),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(TactileVelocityTokens.limeHeroBrush())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = monthTitle,
                        color = subInk,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Holiday Planner",
                        color = ink,
                        fontSize = LedgeKitTextStyles.Heading5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = LedgeKitLetterSpacing.Tight
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TactileSegmentedDotRow(
                            filledCount = holidayCount.coerceIn(0, 7),
                            totalCount = 7,
                            filledColor = TactileVelocityTokens.limeMeterFilled(),
                            emptyBorderColor = subInk.copy(alpha = 0.45f),
                            dotSize = 6.dp
                        )
                        Text(
                            text = "$holidayCount holidays · $remainingLeaves leaves left",
                            color = subInk,
                            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                            fontWeight = FontWeight.SemiBold,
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
                        shape = RoundedCornerShape(999.dp),
                        color = TactileVelocityTokens.royalBlueCta,
                        modifier = Modifier.d3SpringPress(pressedScale = 0.94f, onClick = onOpenPngImport)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Image,
                                contentDescription = "Import PNG",
                                tint = CoreColors.Grayscale00,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Import PNG",
                                color = CoreColors.Grayscale00,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = TactileVelocityTokens.royalFrostedPillBg(),
                        modifier = Modifier.size(34.dp)
                    ) {
                        IconButton(onClick = onOpenAdd, modifier = Modifier.size(34.dp)) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Add Holiday",
                                tint = ink,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (boostCount > 0) {
                Text(
                    text = "$boostCount smart bridge-leave long weekend${if (boostCount == 1) "" else "s"} available",
                    color = subInk,
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun HolidaySubTabBar(
    activeSubTab: HolidaySubTab,
    holidayCount: Int,
    onSelect: (HolidaySubTab) -> Unit
) {
    val cs = LedgeKitDesign.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        HolidaySubTab.entries.forEach { tab ->
            val selected = tab == activeSubTab
            val label = if (tab == HolidaySubTab.ALL) "All ($holidayCount)" else tab.label
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (selected) CoreColors.Primary50 else cs.surfacePrimary,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) CoreColors.Primary500 else cs.borderPrimary
                ),
                modifier = Modifier
                    .weight(1f)
                    .d3SpringPress(pressedScale = 0.96f) { onSelect(tab) }
            ) {
                Text(
                    text = label,
                    color = if (selected) CoreColors.Primary500 else cs.textSecondary,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun HolidayMonthGridCard(
    year: Int,
    month: Int,
    selectedDay: Int,
    holidayByDate: Map<String, HolidayEntry>,
    appliedLeaveMap: Map<String, LeaveBoostSuggestion>,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDay: (Int) -> Unit
) {
    val cs = LedgeKitDesign.colors
    val firstOfMonth = remember(year, month) { LocalDate.of(year, month + 1, 1) }
    val daysInMonth = firstOfMonth.lengthOfMonth()
    val firstDow = firstOfMonth.dayOfWeek.value % 7
    val rows = (firstDow + daysInMonth + 6) / 7

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(0.8.dp, cs.borderPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPrevMonth, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Previous month", tint = cs.textSecondary)
                }
                Text(
                    text = HolidayStore.formatMonthYear(year, month),
                    color = cs.textPrimary,
                    fontSize = LedgeKitTextStyles.Body5.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(onClick = onNextMonth, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "Next month", tint = cs.textSecondary)
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach { d ->
                    Text(
                        text = d,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        color = cs.textTertiary,
                        fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (r in 0 until rows) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (c in 0 until 7) {
                            val dayNum = r * 7 + c - firstDow + 1
                            if (dayNum in 1..daysInMonth) {
                                val iso = formatIso(year, month, dayNum)
                                val hol = holidayByDate[iso]
                                val leave = appliedLeaveMap[iso]
                                val isSel = dayNum == selectedDay
                                HolidayDayCell(
                                    dayNum = dayNum,
                                    isSelected = isSel,
                                    holiday = hol,
                                    hasBridgeLeave = leave != null,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onSelectDay(dayNum) }
                                )
                            } else {
                                Spacer(modifier = Modifier.weight(1f).height(42.dp))
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendDot("Official", cs.textSuccess)
                LegendDot("Optional", cs.textWarning)
                LegendDot("Bridge Leave", BridgeLeaveTint)
            }
        }
    }
}

@Composable
private fun HolidayDayCell(
    dayNum: Int,
    isSelected: Boolean,
    holiday: HolidayEntry?,
    hasBridgeLeave: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    val bgColor = when {
        isSelected -> CoreColors.Primary500
        holiday?.type == HolidayType.OFFICIAL -> cs.surfaceSuccessSubtle
        holiday?.type == HolidayType.OPTIONAL -> cs.surfaceWarningSubtle
        hasBridgeLeave -> BridgeLeaveBgLight
        else -> Color.Transparent
    }
    val fgColor = when {
        isSelected -> CoreColors.Grayscale00
        holiday?.type == HolidayType.OFFICIAL -> cs.textSuccess
        holiday?.type == HolidayType.OPTIONAL -> cs.textWarning
        hasBridgeLeave -> BridgeLeaveTint
        else -> cs.textPrimary
    }
    val dotColor = when {
        isSelected && (holiday != null || hasBridgeLeave) -> CoreColors.Grayscale00
        holiday?.type == HolidayType.OFFICIAL -> cs.textSuccess
        holiday?.type == HolidayType.OPTIONAL -> cs.textWarning
        hasBridgeLeave -> BridgeLeaveTint
        else -> Color.Transparent
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(
                width = if (holiday != null || hasBridgeLeave) 0.8.dp else 0.dp,
                color = if (holiday != null || hasBridgeLeave) fgColor.copy(alpha = 0.35f) else Color.Transparent,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
    ) {
        Text(
            text = "$dayNum",
            color = fgColor,
            fontSize = LedgeKitTextStyles.Caption5.fontSize,
            fontWeight = if (isSelected || holiday != null) FontWeight.Bold else FontWeight.Medium
        )
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(5.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(
            text = label,
            color = LedgeKitDesign.colors.textSecondary,
            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun HolidaySelectedDayCard(
    dateIso: String,
    holiday: HolidayEntry?,
    appliedLeave: LeaveBoostSuggestion?,
    onAddHoliday: () -> Unit,
    onDeleteHoliday: (String) -> Unit,
    onUndoBoost: (String) -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(0.8.dp, cs.borderPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = HolidayStore.formatFullDate(dateIso),
                    color = cs.textPrimary,
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
                if (holiday == null) {
                    Text(
                        text = "+ Add Holiday",
                        color = CoreColors.Primary500,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable(onClick = onAddHoliday)
                    )
                }
            }

            if (holiday != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (holiday.type == HolidayType.OFFICIAL) cs.surfaceSuccessSubtle else cs.surfaceWarningSubtle,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = holiday.name,
                                color = if (holiday.type == HolidayType.OFFICIAL) cs.textSuccess else cs.textWarning,
                                fontSize = LedgeKitTextStyles.Body5.fontSize,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${holiday.type.label} Holiday",
                                color = if (holiday.type == HolidayType.OFFICIAL) cs.textSuccess else cs.textWarning,
                                fontSize = LedgeKitTextStyles.MicroSm.fontSize
                            )
                        }
                        IconButton(onClick = { onDeleteHoliday(holiday.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Holiday", tint = cs.textError)
                        }
                    }
                }
            } else if (appliedLeave != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = BridgeLeaveBgLight,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Bridge Leave Planned",
                                color = BridgeLeaveTint,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Unlocks ${appliedLeave.totalDaysOff}-day break (${HolidayStore.formatShortDate(appliedLeave.startDateIso)} – ${HolidayStore.formatShortDate(appliedLeave.endDateIso)})",
                                color = BridgeLeaveTint,
                                fontSize = LedgeKitTextStyles.MicroSm.fontSize
                            )
                        }
                        Text(
                            text = "Undo",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clickable { onUndoBoost(appliedLeave.id) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            } else {
                Text(
                    text = "Regular working day. Open Leave Boost to check long-weekend bridge suggestions.",
                    color = cs.textSecondary,
                    fontSize = LedgeKitTextStyles.Micro.fontSize
                )
            }
        }
    }
}

@Composable
private fun LeaveBoostSummaryCard(
    leaveBalance: Int,
    usedLeaves: Int,
    remainingLeaves: Int,
    totalUnlockedDays: Int,
    onDecBalance: () -> Unit,
    onIncBalance: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(0.8.dp, cs.borderPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Annual Leave Balance",
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Body5.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "$usedLeaves applied · $remainingLeaves remaining",
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Micro.fontSize
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = cs.surfaceSecondary,
                        modifier = Modifier
                            .size(30.dp)
                            .clickable(onClick = onDecBalance)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("−", color = cs.textPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text(
                        text = "$leaveBalance",
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Heading6.fontSize,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = CircleShape,
                        color = cs.surfaceSecondary,
                        modifier = Modifier
                            .size(30.dp)
                            .clickable(onClick = onIncBalance)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("+", color = cs.textPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = BridgeLeaveBgLight,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Leaves Planned", color = BridgeLeaveTint, fontSize = LedgeKitTextStyles.MicroSm.fontSize, fontWeight = FontWeight.SemiBold)
                        Text("$usedLeaves", color = BridgeLeaveTint, fontSize = LedgeKitTextStyles.Heading5.fontSize, fontWeight = FontWeight.Bold)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cs.surfaceSuccessSubtle,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Long-Weekend Days", color = cs.textSuccess, fontSize = LedgeKitTextStyles.MicroSm.fontSize, fontWeight = FontWeight.SemiBold)
                        Text("$totalUnlockedDays days", color = cs.textSuccess, fontSize = LedgeKitTextStyles.Heading5.fontSize, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun LeaveBoostSuggestionRow(
    boost: LeaveBoostSuggestion,
    isApplied: Boolean,
    onToggle: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(
            width = if (isApplied) 1.2.dp else 0.8.dp,
            color = if (isApplied) BridgeLeaveTint.copy(alpha = 0.55f) else cs.borderPrimary
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(shape = RoundedCornerShape(999.dp), color = cs.surfaceSuccessSubtle) {
                        Text(
                            text = "${boost.leavesNeeded} leave → ${boost.totalDaysOff} days off",
                            color = cs.textSuccess,
                            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = "${HolidayStore.formatShortDate(boost.startDateIso)} – ${HolidayStore.formatShortDate(boost.endDateIso)}",
                        color = cs.textTertiary,
                        fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                        fontWeight = FontWeight.Medium
                    )
                }
                Text(
                    text = boost.holiday.name,
                    color = cs.textPrimary,
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = boost.tip,
                    color = cs.textSecondary,
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isApplied) cs.surfaceSecondary else CoreColors.Primary500,
                modifier = Modifier.d3SpringPress(pressedScale = 0.94f, onClick = onToggle)
            ) {
                Text(
                    text = if (isApplied) "✓ Applied" else "+ Apply",
                    color = if (isApplied) cs.textPrimary else CoreColors.Grayscale00,
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
private fun HolidayListFilterRow(
    activeFilter: HolidayListFilter,
    onSelect: (HolidayListFilter) -> Unit,
    onImportPng: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            HolidayListFilter.entries.forEach { filter ->
                val selected = filter == activeFilter
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (selected) CoreColors.Primary500 else cs.surfacePrimary,
                    border = BorderStroke(0.8.dp, if (selected) CoreColors.Primary500 else cs.borderPrimary),
                    modifier = Modifier.clickable { onSelect(filter) }
                ) {
                    Text(
                        text = filter.label,
                        color = if (selected) CoreColors.Grayscale00 else cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
        Text(
            text = "+ Import PNG",
            color = CoreColors.Primary500,
            fontSize = LedgeKitTextStyles.Micro.fontSize,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clickable(onClick = onImportPng)
        )
    }
}

@Composable
private fun HolidayListRow(
    entry: HolidayEntry,
    onJump: () -> Unit,
    onDelete: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(0.8.dp, cs.borderPrimary),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onJump)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    color = cs.textPrimary,
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = HolidayStore.formatFullDate(entry.dateIso),
                    color = cs.textSecondary,
                    fontSize = LedgeKitTextStyles.MicroSm.fontSize
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (entry.type == HolidayType.OFFICIAL) cs.surfaceSuccessSubtle else cs.surfaceWarningSubtle
                ) {
                    Text(
                        text = entry.type.label,
                        color = if (entry.type == HolidayType.OFFICIAL) cs.textSuccess else cs.textWarning,
                        fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Remove Holiday",
                        tint = cs.textTertiary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HolidayEmptyCard(
    title: String,
    subtitle: String,
    ctaLabel: String,
    onCta: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(0.8.dp, cs.borderPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                color = cs.textPrimary,
                fontSize = LedgeKitTextStyles.Body5.fontSize,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                color = cs.textSecondary,
                fontSize = LedgeKitTextStyles.Micro.fontSize,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onCta,
                shape = LedgeKitButtonShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CoreColors.Primary500,
                    contentColor = CoreColors.Grayscale00
                )
            ) {
                Text(ctaLabel, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddHolidayBottomSheet(
    defaultDateIso: String,
    onDismiss: () -> Unit,
    onSave: (HolidayEntry) -> Unit
) {
    val cs = LedgeKitDesign.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf("") }
    var dateIso by remember { mutableStateOf(defaultDateIso) }
    var type by remember { mutableStateOf(HolidayType.OFFICIAL) }
    val dateValid = remember(dateIso) { runCatching { LocalDate.parse(dateIso.trim()) }.isSuccess }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cs.surfacePrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Add Holiday",
                    color = cs.textPrimary,
                    fontSize = LedgeKitTextStyles.Heading6.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = cs.textSecondary)
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Holiday Name") },
                placeholder = { Text("e.g., Pongal, Diwali, Mahashivratri") },
                singleLine = true,
                shape = LedgeKitInputShape,
                colors = ledgeKitOutlinedTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = dateIso,
                onValueChange = { dateIso = it },
                label = { Text("Date (YYYY-MM-DD)") },
                isError = !dateValid,
                singleLine = true,
                shape = LedgeKitInputShape,
                colors = ledgeKitOutlinedTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HolidayType.entries.forEach { option ->
                    val selected = option == type
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) CoreColors.Primary50 else cs.surfaceSecondary,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) CoreColors.Primary500 else cs.borderPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { type = option }
                    ) {
                        Text(
                            text = "${option.label} Holiday",
                            color = if (selected) CoreColors.Primary500 else cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )
                    }
                }
            }

            Button(
                onClick = {
                    onSave(HolidayEntry(dateIso = dateIso.trim(), name = name.trim(), type = type))
                },
                enabled = name.trim().isNotEmpty() && dateValid,
                shape = LedgeKitButtonShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CoreColors.Primary500,
                    contentColor = CoreColors.Grayscale00
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save to Calendar", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private fun formatIso(year: Int, monthZeroBased: Int, day: Int): String =
    "%04d-%02d-%02d".format(year, monthZeroBased + 1, day)
