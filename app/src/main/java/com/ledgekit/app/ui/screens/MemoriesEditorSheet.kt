package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.MemoriesStore
import com.ledgekit.app.data.MemoryCategory
import com.ledgekit.app.data.MemoryEntry
import com.ledgekit.app.ui.components.LedgeKitDatePickerDialog
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitBrandColors
import com.ledgekit.app.ui.theme.LedgeKitCategoryColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

private const val MAX_STARS = 5

internal fun memoryCategoryAccent(category: MemoryCategory, isDark: Boolean): Color = when (category) {
    MemoryCategory.MOVIE -> if (isDark) CoreColors.Red400 else CoreColors.Red500
    MemoryCategory.PLACE -> if (isDark) CoreColors.Green400 else CoreColors.Green600
    MemoryCategory.BIRTHDAY -> if (isDark) LedgeKitBrandColors.SwiggyOrangeAlt else LedgeKitBrandColors.SwiggyOrangeDeep
    MemoryCategory.MOMENT -> LedgeKitCategoryColors.Violet
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MemoryEditorSheet(
    initialEntry: MemoryEntry?,
    defaultDate: LocalDate,
    defaultCategory: MemoryCategory?,
    onDismiss: () -> Unit,
    onSave: (MemoryEntry) -> Unit,
    onDelete: ((String) -> Unit)? = null
) {
    val c = LedgeKitDesign.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var category by remember(initialEntry, defaultCategory) {
        mutableStateOf(initialEntry?.category ?: defaultCategory ?: MemoryCategory.MOVIE)
    }
    var title by remember(initialEntry) { mutableStateOf(initialEntry?.title.orEmpty()) }
    var dateIso by remember(initialEntry, defaultDate) {
        mutableStateOf(initialEntry?.dateIso ?: MemoriesStore.formatIsoDate(defaultDate))
    }
    var subtitle by remember(initialEntry) { mutableStateOf(initialEntry?.subtitle.orEmpty()) }
    var rating by remember(initialEntry) { mutableIntStateOf(initialEntry?.rating ?: 0) }
    var repeatYearly by remember(initialEntry, defaultCategory) {
        mutableStateOf(
            initialEntry?.repeatYearly
                ?: ((defaultCategory ?: MemoryCategory.MOVIE) == MemoryCategory.BIRTHDAY)
        )
    }
    var costText by remember(initialEntry) {
        mutableStateOf(initialEntry?.costInr?.takeIf { it > 0 }?.toString().orEmpty())
    }
    var notes by remember(initialEntry) { mutableStateOf(initialEntry?.notes.orEmpty()) }
    var showDatePicker by remember { mutableStateOf(false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = c.actionPrimary,
        unfocusedBorderColor = c.borderPrimary,
        focusedContainerColor = c.surfacePrimarySubtle,
        unfocusedContainerColor = c.surfacePrimarySubtle,
        focusedTextColor = c.textPrimary,
        unfocusedTextColor = c.textPrimary,
        cursorColor = c.actionPrimary
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surfacePrimary,
        contentColor = c.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (initialEntry == null) "Add memory" else "Edit memory",
                    color = c.textPrimary,
                    fontSize = LedgeKitTextStyles.Title1.fontSize,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = c.textSecondary)
                }
            }

            // Category selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MemoryCategory.entries.forEach { cat ->
                    val selected = cat == category
                    val accent = memoryCategoryAccent(cat, c.isDark)
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                category = cat
                                if (initialEntry == null) {
                                    repeatYearly = (cat == MemoryCategory.BIRTHDAY)
                                }
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) accent.copy(alpha = 0.14f) else c.surfacePrimarySubtle,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) accent else c.borderPrimary
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(text = cat.emoji, fontSize = 16.sp)
                            Text(
                                text = cat.label,
                                color = if (selected) accent else c.textSecondary,
                                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Title input
            val titlePlaceholder = when (category) {
                MemoryCategory.MOVIE -> "Movie name (e.g., Coolie, Amaran)"
                MemoryCategory.PLACE -> "Place visited (e.g., Kolli Hills, Yercaud)"
                MemoryCategory.BIRTHDAY -> "Friend or family member's name"
                MemoryCategory.MOMENT -> "What happened? (e.g., First bike ride)"
            }
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(if (category == MemoryCategory.BIRTHDAY) "Name" else "Title") },
                placeholder = { Text(titlePlaceholder, color = c.textTertiary) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                colors = fieldColors
            )

            // Date selector row with quick presets
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showDatePicker = true },
                    shape = RoundedCornerShape(12.dp),
                    color = c.surfacePrimarySubtle,
                    border = BorderStroke(1.dp, c.borderPrimary)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.CalendarMonth,
                                contentDescription = null,
                                tint = c.actionPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = MemoriesStore.formatFullDate(dateIso),
                                color = c.textPrimary,
                                fontSize = LedgeKitTextStyles.Body4.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "Change",
                            color = c.actionPrimary,
                            fontSize = LedgeKitTextStyles.Caption4.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val today = remember { LocalDate.now() }
                    QuickMemoryChip(
                        label = "Today",
                        selected = dateIso == MemoriesStore.formatIsoDate(today),
                        onClick = { dateIso = MemoriesStore.formatIsoDate(today) }
                    )
                    QuickMemoryChip(
                        label = "Yesterday",
                        selected = dateIso == MemoriesStore.formatIsoDate(today.minusDays(1)),
                        onClick = { dateIso = MemoriesStore.formatIsoDate(today.minusDays(1)) }
                    )
                }
            }

            // Subtitle / Context input
            val subtitleLabel = when (category) {
                MemoryCategory.MOVIE -> "Where watched (Theatre / OTT)"
                MemoryCategory.PLACE -> "Location / Companion"
                MemoryCategory.BIRTHDAY -> "Relation (e.g., College friend, Family)"
                MemoryCategory.MOMENT -> "Tag / Context (optional)"
            }
            OutlinedTextField(
                value = subtitle,
                onValueChange = { subtitle = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(subtitleLabel) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                colors = fieldColors
            )

            // Quick chips for Movie or Birthday
            if (category == MemoryCategory.MOVIE) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Theatre", "Netflix", "Prime Video", "JioHotstar", "Home").forEach { preset ->
                        QuickMemoryChip(
                            label = preset,
                            selected = subtitle.equals(preset, ignoreCase = true),
                            onClick = { subtitle = preset }
                        )
                    }
                }

                // 5-star rating row
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = c.surfacePrimarySubtle,
                    border = BorderStroke(1.dp, c.borderPrimary)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (rating > 0) "Rating · $rating/$MAX_STARS" else "Rating (optional)",
                            color = c.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption4.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (star in 1..MAX_STARS) {
                                val filled = star <= rating
                                IconButton(
                                    onClick = { rating = if (rating == star) 0 else star },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = if (filled) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                        contentDescription = "$star star",
                                        tint = if (filled) CoreColors.Yellow500 else c.textTertiary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (category == MemoryCategory.BIRTHDAY) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("College friend", "School buddy", "Family", "Work colleague").forEach { preset ->
                        QuickMemoryChip(
                            label = preset,
                            selected = subtitle.equals(preset, ignoreCase = true),
                            onClick = { subtitle = preset }
                        )
                    }
                }
            }

            // Repeat yearly toggle (always shown for birthdays & moments/places)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = c.surfacePrimarySubtle,
                border = BorderStroke(1.dp, c.borderPrimary)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Repeat every year",
                            color = c.textPrimary,
                            fontSize = LedgeKitTextStyles.Caption4.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Show on Calendar every year & countdown",
                            color = c.textSecondary,
                            fontSize = LedgeKitTextStyles.MicroSm.fontSize
                        )
                    }
                    Switch(
                        checked = repeatYearly,
                        onCheckedChange = { repeatYearly = it }
                    )
                }
            }

            // Optional cost + Notes
            OutlinedTextField(
                value = costText,
                onValueChange = { raw -> costText = raw.filter { it.isDigit() }.take(7) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Amount spent in ₹ (optional)") },
                placeholder = { Text("e.g., 420", color = c.textTertiary) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = fieldColors
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Notes (optional)") },
                placeholder = { Text("Add a quick note, gift idea, or memory...", color = c.textTertiary) },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                colors = fieldColors
            )

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (initialEntry != null && onDelete != null) {
                    OutlinedButton(
                        onClick = { onDelete(initialEntry.id) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, c.borderError),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = c.textError),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                    }
                }
                Button(
                    onClick = {
                        val trimmedTitle = title.trim()
                        if (trimmedTitle.isNotEmpty()) {
                            val entry = MemoryEntry(
                                id = initialEntry?.id ?: UUID.randomUUID().toString(),
                                category = category,
                                title = trimmedTitle,
                                dateIso = dateIso,
                                subtitle = subtitle.trim(),
                                rating = if (category == MemoryCategory.MOVIE) rating else 0,
                                repeatYearly = repeatYearly,
                                costInr = costText.toIntOrNull()?.takeIf { it > 0 },
                                notes = notes.trim(),
                                createdAtMs = initialEntry?.createdAtMs ?: System.currentTimeMillis()
                            )
                            onSave(entry)
                        }
                    },
                    enabled = title.trim().isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.actionPrimary,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = if (initialEntry == null) "Save memory" else "Update memory",
                        fontSize = LedgeKitTextStyles.Body4.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        val currentMillis = remember(dateIso) {
            val ld = MemoriesStore.parseLocalDate(dateIso) ?: LocalDate.now()
            ld.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }
        LedgeKitDatePickerDialog(
            initialMillis = currentMillis,
            title = "Memory Date",
            onSelectDate = { year, month1Based, dayOfMonth ->
                dateIso = MemoriesStore.formatIsoDate(LocalDate.of(year, month1Based, dayOfMonth))
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false }
        )
    }
}

@Composable
private fun QuickMemoryChip(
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
        color = if (selected) c.actionPrimary.copy(alpha = 0.14f) else c.surfacePrimarySubtle,
        border = BorderStroke(
            1.dp,
            if (selected) c.actionPrimary else c.borderPrimary
        )
    ) {
        Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) {
            Text(
                text = label,
                color = if (selected) c.actionPrimary else c.textSecondary,
                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        }
    }
}
