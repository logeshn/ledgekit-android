package com.ledgekit.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import java.text.DateFormatSymbols
import java.util.Calendar
import java.util.Locale

private const val CALENDAR_SWIPE_THRESHOLD_PX = 72f
private const val CALENDAR_MAX_DRAG_PREVIEW_PX = 96f
private const val MONTHS_IN_YEAR = 12
private const val MONTH_JUMP_COLUMNS = 3

private fun shiftCalendarMonth(year: Int, month: Int, delta: Int): Pair<Int, Int> {
    val total = year * MONTHS_IN_YEAR + month + delta
    val newYear = Math.floorDiv(total, MONTHS_IN_YEAR)
    val newMonth = Math.floorMod(total, MONTHS_IN_YEAR)
    return newYear to newMonth
}

@Composable
fun LedgeKitDatePickerDialog(
    initialMillis: Long,
    onSelectDate: (year: Int, month1Based: Int, dayOfMonth: Int) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Select Date"
) {
    val c = LedgeKitDesign.colors
    val initCal = remember(initialMillis) {
        Calendar.getInstance().apply { timeInMillis = initialMillis }
    }
    var selYear by remember(initialMillis) { mutableIntStateOf(initCal.get(Calendar.YEAR)) }
    var selMonth by remember(initialMillis) { mutableIntStateOf(initCal.get(Calendar.MONTH)) }
    var selDay by remember(initialMillis) { mutableIntStateOf(initCal.get(Calendar.DAY_OF_MONTH)) }
    var calYear by remember(initialMillis) { mutableIntStateOf(selYear) }
    var calMonth by remember(initialMillis) { mutableIntStateOf(selMonth) }
    var showMonthJump by remember(initialMillis) { mutableStateOf(false) }

    val monthFullName = remember(calMonth) { DateFormatSymbols(Locale.US).months[calMonth] }
    val today = remember { Calendar.getInstance() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            shape = RoundedCornerShape(22.dp),
            color = c.surfacePrimary,
            border = BorderStroke(1.dp, c.borderPrimary)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        color = c.textPrimary,
                        fontSize = LedgeKitTextStyles.Title2.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = c.actionPrimary.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, c.actionPrimary.copy(alpha = 0.28f))
                    ) {
                        Text(
                            text = "← Swipe month →",
                            color = c.actionPrimary,
                            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                // Quick date chips
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Today" to 0, "Yesterday" to -1, "2 days ago" to -2).forEach { (lbl, offset) ->
                        val chipCal = remember(offset) {
                            Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, offset) }
                        }
                        val isChipSel = selYear == chipCal.get(Calendar.YEAR) &&
                            selMonth == chipCal.get(Calendar.MONTH) &&
                            selDay == chipCal.get(Calendar.DAY_OF_MONTH)
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isChipSel) c.actionPrimary.copy(alpha = 0.12f) else c.surfaceSecondary,
                            border = BorderStroke(1.dp, if (isChipSel) c.actionPrimary else c.borderPrimary),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    selYear = chipCal.get(Calendar.YEAR)
                                    selMonth = chipCal.get(Calendar.MONTH)
                                    selDay = chipCal.get(Calendar.DAY_OF_MONTH)
                                    calYear = selYear
                                    calMonth = selMonth
                                    showMonthJump = false
                                }
                        ) {
                            Text(
                                text = lbl,
                                color = if (isChipSel) c.actionPrimary else c.textSecondary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                // Month navigation
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = c.surfaceSecondary,
                        border = BorderStroke(1.dp, c.borderPrimary),
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                val (ny, nm) = shiftCalendarMonth(calYear, calMonth, -1)
                                calYear = ny
                                calMonth = nm
                                showMonthJump = false
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("‹", color = c.textPrimary, fontSize = LedgeKitTextStyles.Title2.fontSize, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Transparent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showMonthJump = !showMonthJump }
                    ) {
                        Text(
                            text = "$monthFullName $calYear ▾",
                            color = c.textPrimary,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = c.surfaceSecondary,
                        border = BorderStroke(1.dp, c.borderPrimary),
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                val (ny, nm) = shiftCalendarMonth(calYear, calMonth, 1)
                                calYear = ny
                                calMonth = nm
                                showMonthJump = false
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("›", color = c.textPrimary, fontSize = LedgeKitTextStyles.Title2.fontSize, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                if (showMonthJump) {
                    CalendarMonthJumpGrid(
                        activeMonth = calMonth,
                        onPickMonth = { picked ->
                            calMonth = picked
                            showMonthJump = false
                        }
                    )
                } else {
                    CalendarSwipeableMonthGrid(
                        calYear = calYear,
                        calMonth = calMonth,
                        selYear = selYear,
                        selMonth = selMonth,
                        selDay = selDay,
                        today = today,
                        onSwipeMonth = { delta ->
                            val (ny, nm) = shiftCalendarMonth(calYear, calMonth, delta)
                            calYear = ny
                            calMonth = nm
                        },
                        onSelectDay = { day ->
                            selYear = calYear
                            selMonth = calMonth
                            selDay = day
                        }
                    )
                }

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = c.surfaceSecondary,
                        border = BorderStroke(1.dp, c.borderPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onDismiss)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Cancel", color = c.textSecondary, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Button(
                        onClick = { onSelectDate(selYear, selMonth + 1, selDay) },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.actionPrimary),
                        modifier = Modifier
                            .weight(1.2f)
                            .height(40.dp)
                    ) {
                        Text("Set Date", color = CoreColors.Grayscale00, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarMonthJumpGrid(
    activeMonth: Int,
    onPickMonth: (Int) -> Unit
) {
    val c = LedgeKitDesign.colors
    val shortMonths = remember { DateFormatSymbols(Locale.US).shortMonths.take(MONTHS_IN_YEAR) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in 0 until MONTHS_IN_YEAR / MONTH_JUMP_COLUMNS) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (col in 0 until MONTH_JUMP_COLUMNS) {
                    val mIdx = row * MONTH_JUMP_COLUMNS + col
                    val isActive = mIdx == activeMonth
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (isActive) c.actionPrimary else c.surfaceSecondary,
                        border = BorderStroke(1.dp, if (isActive) c.actionPrimary else c.borderPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .clickable { onPickMonth(mIdx) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = shortMonths[mIdx],
                                color = if (isActive) CoreColors.Grayscale00 else c.textPrimary,
                                fontSize = LedgeKitTextStyles.Caption3.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarSwipeableMonthGrid(
    calYear: Int,
    calMonth: Int,
    selYear: Int,
    selMonth: Int,
    selDay: Int,
    today: Calendar,
    onSwipeMonth: (Int) -> Unit,
    onSelectDay: (Int) -> Unit
) {
    val c = LedgeKitDesign.colors
    val monthCal = remember(calYear, calMonth) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, calYear)
            set(Calendar.MONTH, calMonth)
            set(Calendar.DAY_OF_MONTH, 1)
        }
    }
    val firstDowOffset = monthCal.get(Calendar.DAY_OF_WEEK) - 1
    val daysInMonth = monthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val totalCells = firstDowOffset + daysInMonth
    val rows = (totalCells + 6) / 7

    var dragOffsetX by remember(calYear, calMonth) { mutableFloatStateOf(0f) }

    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(calYear, calMonth) {
                var accumulatedDrag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { accumulatedDrag = 0f },
                    onHorizontalDrag = { _, dragAmount ->
                        accumulatedDrag += dragAmount
                        dragOffsetX = accumulatedDrag.coerceIn(
                            -CALENDAR_MAX_DRAG_PREVIEW_PX,
                            CALENDAR_MAX_DRAG_PREVIEW_PX
                        )
                    },
                    onDragCancel = { dragOffsetX = 0f },
                    onDragEnd = {
                        when {
                            accumulatedDrag <= -CALENDAR_SWIPE_THRESHOLD_PX -> onSwipeMonth(1)
                            accumulatedDrag >= CALENDAR_SWIPE_THRESHOLD_PX -> onSwipeMonth(-1)
                        }
                        dragOffsetX = 0f
                    }
                )
            }
            .graphicsLayer {
                translationX = dragOffsetX * 0.45f
            }
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("S", "M", "T", "W", "T", "F", "S").forEach { d ->
                Text(
                    text = d,
                    color = c.textTertiary,
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        for (r in 0 until rows) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (col in 0 until 7) {
                    val idx = r * 7 + col
                    val dayNum = idx - firstDowOffset + 1
                    if (dayNum in 1..daysInMonth) {
                        val isSel = calYear == selYear && calMonth == selMonth && dayNum == selDay
                        val isToday = calYear == today.get(Calendar.YEAR) &&
                            calMonth == today.get(Calendar.MONTH) &&
                            dayNum == today.get(Calendar.DAY_OF_MONTH)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSel) c.actionPrimary else Color.Transparent)
                                .then(
                                    if (!isSel && isToday) {
                                        Modifier.border(1.dp, c.actionPrimary, RoundedCornerShape(8.dp))
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable { onSelectDay(dayNum) }
                        ) {
                            Text(
                                text = dayNum.toString(),
                                color = when {
                                    isSel -> CoreColors.Grayscale00
                                    isToday -> c.actionPrimary
                                    else -> c.textPrimary
                                },
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else {
                        Spacer(
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LedgeKitTimePickerDialog(
    initialHour24: Int,
    initialMinute: Int,
    onSelectTime: (hour24: Int, minute: Int) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Select Time"
) {
    val c = LedgeKitDesign.colors
    var isPm by remember(initialHour24) { mutableStateOf(initialHour24 >= 12) }
    var hour12 by remember(initialHour24) {
        val h = initialHour24 % 12
        mutableIntStateOf(if (h == 0) 12 else h)
    }
    var minute by remember(initialMinute) { mutableIntStateOf(initialMinute.coerceIn(0, 59)) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = c.surfacePrimary,
            border = BorderStroke(1.dp, c.borderPrimary)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = title,
                    color = c.textPrimary,
                    fontSize = LedgeKitTextStyles.Title2.fontSize,
                    fontWeight = FontWeight.SemiBold
                )

                // Quick time presets
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Now", "9:00 AM", "1:30 PM", "7:00 PM").forEach { lbl ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = c.surfaceSecondary,
                            border = BorderStroke(1.dp, c.borderPrimary),
                            modifier = Modifier.clickable {
                                when (lbl) {
                                    "Now" -> {
                                        val now = Calendar.getInstance()
                                        val h24 = now.get(Calendar.HOUR_OF_DAY)
                                        isPm = h24 >= 12
                                        val h = h24 % 12
                                        hour12 = if (h == 0) 12 else h
                                        minute = now.get(Calendar.MINUTE)
                                    }
                                    "9:00 AM" -> {
                                        hour12 = 9
                                        minute = 0
                                        isPm = false
                                    }
                                    "1:30 PM" -> {
                                        hour12 = 1
                                        minute = 30
                                        isPm = true
                                    }
                                    "7:00 PM" -> {
                                        hour12 = 7
                                        minute = 0
                                        isPm = true
                                    }
                                }
                            }
                        ) {
                            Text(
                                text = lbl,
                                color = c.textSecondary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Hour : Minute + AM/PM controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PickerStepperBox(
                        value = String.format(Locale.US, "%02d", hour12),
                        onMinus = { hour12 = if (hour12 == 1) 12 else hour12 - 1 },
                        onPlus = { hour12 = if (hour12 == 12) 1 else hour12 + 1 },
                        modifier = Modifier.weight(1f)
                    )
                    Text(":", color = c.textSecondary, fontSize = LedgeKitTextStyles.Title1.fontSize, fontWeight = FontWeight.SemiBold)
                    PickerStepperBox(
                        value = String.format(Locale.US, "%02d", minute),
                        onMinus = { minute = if (minute == 0) 59 else minute - 1 },
                        onPlus = { minute = if (minute == 59) 0 else minute + 1 },
                        modifier = Modifier.weight(1f)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (!isPm) c.actionPrimary else c.surfaceSecondary,
                            border = BorderStroke(1.dp, if (!isPm) c.actionPrimary else c.borderPrimary),
                            modifier = Modifier.clickable { isPm = false }
                        ) {
                            Text(
                                text = "AM",
                                color = if (!isPm) CoreColors.Grayscale00 else c.textSecondary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isPm) c.actionPrimary else c.surfaceSecondary,
                            border = BorderStroke(1.dp, if (isPm) c.actionPrimary else c.borderPrimary),
                            modifier = Modifier.clickable { isPm = true }
                        ) {
                            Text(
                                text = "PM",
                                color = if (isPm) CoreColors.Grayscale00 else c.textSecondary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = c.surfaceSecondary,
                        border = BorderStroke(1.dp, c.borderPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clickable(onClick = onDismiss)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Cancel", color = c.textSecondary, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Button(
                        onClick = {
                            val h24 = when {
                                isPm && hour12 < 12 -> hour12 + 12
                                !isPm && hour12 == 12 -> 0
                                else -> hour12
                            }
                            onSelectTime(h24, minute)
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.actionPrimary),
                        modifier = Modifier
                            .weight(1.2f)
                            .height(44.dp)
                    ) {
                        Text("Set Time", color = CoreColors.Grayscale00, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerStepperBox(
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = c.surfaceSecondary,
        border = BorderStroke(1.dp, c.borderPrimary),
        modifier = modifier.height(60.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onMinus)
            ) {
                Text("−", color = c.textPrimary, fontSize = LedgeKitTextStyles.Title2.fontSize, fontWeight = FontWeight.SemiBold)
            }
            Text(
                text = value,
                color = c.textPrimary,
                fontSize = LedgeKitTextStyles.Title1.fontSize,
                fontWeight = FontWeight.SemiBold
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onPlus)
            ) {
                Text("+", color = c.textPrimary, fontSize = LedgeKitTextStyles.Title2.fontSize, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
