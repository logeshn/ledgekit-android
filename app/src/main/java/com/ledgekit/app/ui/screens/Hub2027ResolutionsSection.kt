package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.Motto2027
import com.ledgekit.app.data.Resolution2027Item
import com.ledgekit.app.data.Scorecard2027Item
import com.ledgekit.app.ui.components.LedgeKitButton
import com.ledgekit.app.ui.components.LedgeKitButtonSize
import com.ledgekit.app.ui.components.LedgeKitButtonType
import com.ledgekit.app.ui.components.LedgeKitCard
import com.ledgekit.app.ui.components.LedgeKitInputShape
import com.ledgekit.app.ui.components.LedgeKitModalDialog
import com.ledgekit.app.ui.components.LedgeKitProgressBar
import com.ledgekit.app.ui.components.ledgeKitOutlinedTextFieldColors
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitRadius
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import java.util.Locale

private val COLOR_FINANCE_TEAL = Color(0xFF0F766E)
private val COLOR_PROJECTS_VIOLET = Color(0xFF7C3AED)
private val COLOR_LIFE_ROSE = Color(0xFFDB2777)
private val COLOR_FAMILY_ORANGE = Color(0xFFEA580C)

private fun categoryAccentColor(category: String): Color {
    return when (category.trim().lowercase(Locale.US)) {
        "health" -> CoreColors.Green600
        "career" -> CoreColors.Primary500
        "business" -> CoreColors.Yellow700
        "finance" -> COLOR_FINANCE_TEAL
        "personal projects", "projects" -> COLOR_PROJECTS_VIOLET
        "life" -> COLOR_LIFE_ROSE
        "relationships", "family" -> COLOR_FAMILY_ORANGE
        else -> CoreColors.Primary500
    }
}

@Composable
internal fun Hub2027ResolutionsSection(
    motto: Motto2027,
    personalRules: List<String>,
    resolutions: List<Resolution2027Item>,
    scorecard: List<Scorecard2027Item>,
    onImportJsonFile: () -> Unit,
    onImportPastedJson: (String) -> Unit,
    onExportJsonFile: () -> Unit,
    onToggleScorecard: (String) -> Unit,
    onToggleResolutionAction: (String, String) -> Unit,
    onAddCustomGoal: (String, String) -> Unit,
    onResetCheckmarks: () -> Unit,
    onClearPlan: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    var expandedId by remember(resolutions) { mutableStateOf(resolutions.firstOrNull()?.id ?: "") }
    var showAddGoalDialog by remember { mutableStateOf(false) }
    var showPasteJsonDialog by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val hasAnyPlan = resolutions.isNotEmpty() || scorecard.isNotEmpty() || personalRules.isNotEmpty()
    val completedScoreCount = remember(scorecard) { scorecard.count { it.completed } }
    val scoreProgress = if (scorecard.isEmpty()) 0f else completedScoreCount.toFloat() / scorecard.size.toFloat()
    val scorePct = (scoreProgress * 100f).toInt()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Flat LedgeKit Motto & JSON Toolbar Card (zero blue gradient box)
        LedgeKitCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = cs.surfacePrimarySubtle,
                        border = BorderStroke(1.dp, cs.borderPrimary)
                    ) {
                        Text(
                            text = motto.badge.ifBlank { "2027 Execution Plan" },
                            style = LedgeKitTextStyles.Micro,
                            fontWeight = FontWeight.Medium,
                            color = cs.actionPrimary,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                    if (scorecard.isNotEmpty()) {
                        Text(
                            text = "$scorePct% scorecard",
                            style = LedgeKitTextStyles.Micro,
                            color = cs.textTertiary
                        )
                    }
                }
                Text(
                    text = motto.headline,
                    style = LedgeKitTextStyles.Title3,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.textPrimary
                )
                if (motto.subtitle.isNotBlank()) {
                    Text(
                        text = motto.subtitle,
                        style = LedgeKitTextStyles.Caption5,
                        color = cs.textSecondary
                    )
                }
                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LedgeKitButton(
                        text = "Import JSON",
                        onClick = onImportJsonFile,
                        type = LedgeKitButtonType.Secondary,
                        size = LedgeKitButtonSize.Xsm,
                        leadingIcon = Icons.Default.UploadFile
                    )
                    if (hasAnyPlan) {
                        LedgeKitButton(
                            text = "Export JSON",
                            onClick = onExportJsonFile,
                            type = LedgeKitButtonType.Secondary,
                            size = LedgeKitButtonSize.Xsm,
                            leadingIcon = Icons.Default.Download
                        )
                    }
                }
            }
        }

        // Empty State (privacy-safe for fresh installs & shared APKs)
        if (!hasAnyPlan) {
            LedgeKitCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Your 2027 plan starts clean",
                        style = LedgeKitTextStyles.Body4,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.textPrimary
                    )
                    Text(
                        text = "Nothing is pre-filled so your personal plans stay private if you share LedgeKit with others. Import your 2027 JSON file or start adding goals manually.",
                        style = LedgeKitTextStyles.Caption5,
                        color = cs.textSecondary
                    )
                    LedgeKitButton(
                        text = "Import 2027 Plan (.json)",
                        onClick = onImportJsonFile,
                        type = LedgeKitButtonType.Primary,
                        size = LedgeKitButtonSize.Sm,
                        leadingIcon = Icons.Default.UploadFile,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LedgeKitButton(
                            text = "Paste JSON",
                            onClick = { showPasteJsonDialog = true },
                            type = LedgeKitButtonType.Secondary,
                            size = LedgeKitButtonSize.Xsm,
                            modifier = Modifier.weight(1f)
                        )
                        LedgeKitButton(
                            text = "+ Add Goal",
                            onClick = { showAddGoalDialog = true },
                            type = LedgeKitButtonType.Secondary,
                            size = LedgeKitButtonSize.Xsm,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2. 2027 Scorecard Card
        if (scorecard.isNotEmpty()) {
            LedgeKitCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "My 2027 Scorecard",
                                style = LedgeKitTextStyles.Body4,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.textPrimary
                            )
                            Text(
                                text = "$completedScoreCount / ${scorecard.size} completed",
                                style = LedgeKitTextStyles.Micro,
                                color = cs.textSecondary
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                shape = RoundedCornerShape(LedgeKitRadius.R8),
                                color = cs.surfacePrimarySubtle,
                                border = BorderStroke(1.dp, cs.borderPrimary),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(LedgeKitRadius.R8))
                                    .clickable { showAddGoalDialog = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "Add goal",
                                        tint = cs.actionPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Add",
                                        style = LedgeKitTextStyles.ButtonXsm,
                                        color = cs.actionPrimary
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(LedgeKitRadius.R8),
                                color = cs.surfaceSecondary,
                                border = BorderStroke(1.dp, cs.borderPrimary),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(LedgeKitRadius.R8))
                                    .clickable { showResetConfirm = true }
                            ) {
                                Box(modifier = Modifier.padding(6.dp)) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Reset tracker",
                                        tint = cs.textSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }

                    LedgeKitProgressBar(
                        progress = scoreProgress,
                        color = if (completedScoreCount == scorecard.size) cs.textSuccess else cs.actionPrimary,
                        trackColor = cs.surfaceSecondary,
                        height = 6.dp
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        scorecard.forEach { item ->
                            ScorecardRow(
                                item = item,
                                onToggle = { onToggleScorecard(item.id) }
                            )
                        }
                    }
                }
            }
        }

        // 3. Resolutions Accordion Cards
        if (resolutions.isNotEmpty()) {
            Text(
                text = "2027 Resolutions (${resolutions.size})",
                style = LedgeKitTextStyles.Body4,
                fontWeight = FontWeight.SemiBold,
                color = cs.textPrimary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            resolutions.forEach { res ->
                ResolutionCard(
                    item = res,
                    isExpanded = expandedId == res.id,
                    onToggleExpand = {
                        expandedId = if (expandedId == res.id) "" else res.id
                    },
                    onToggleAction = { actId -> onToggleResolutionAction(res.id, actId) }
                )
            }
        }

        // 4. Personal Rules Card
        if (personalRules.isNotEmpty()) {
            LedgeKitCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Personal Rules",
                        style = LedgeKitTextStyles.Body4,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.textPrimary
                    )
                    personalRules.forEachIndexed { idx, rule ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Surface(
                                shape = RoundedCornerShape(LedgeKitRadius.R8),
                                color = cs.surfacePrimarySubtle,
                                border = BorderStroke(1.dp, cs.borderPrimary),
                                modifier = Modifier.size(22.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${idx + 1}",
                                        style = LedgeKitTextStyles.Micro,
                                        fontWeight = FontWeight.SemiBold,
                                        color = cs.actionPrimary
                                    )
                                }
                            }
                            Text(
                                text = rule,
                                style = LedgeKitTextStyles.Caption5,
                                color = cs.textSecondary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (idx < personalRules.lastIndex) {
                            HorizontalDivider(thickness = 1.dp, color = cs.borderPrimary)
                        }
                    }
                }
            }
        }
    }

    if (showAddGoalDialog) {
        AddScorecardGoalDialog(
            onDismiss = { showAddGoalDialog = false },
            onAdd = { title, cat ->
                onAddCustomGoal(title, cat)
                showAddGoalDialog = false
            }
        )
    }

    if (showPasteJsonDialog) {
        PastePlanJsonDialog(
            onDismiss = { showPasteJsonDialog = false },
            onImport = { raw ->
                onImportPastedJson(raw)
                showPasteJsonDialog = false
            }
        )
    }

    if (showResetConfirm) {
        LedgeKitModalDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset or Clear 2027 Plan?") },
            text = {
                Text(
                    text = "Reset checkmarks back to 0 completed, or clear all imported goals & resolutions. Your Blind Vault deposits are never affected.",
                    style = LedgeKitTextStyles.Caption5
                )
            },
            confirmButton = {
                LedgeKitButton(
                    text = "Reset",
                    onClick = {
                        showResetConfirm = false
                        onResetCheckmarks()
                    },
                    type = LedgeKitButtonType.Primary,
                    size = LedgeKitButtonSize.Sm
                )
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LedgeKitButton(
                        text = "Clear All",
                        onClick = {
                            showResetConfirm = false
                            onClearPlan()
                        },
                        type = LedgeKitButtonType.Error,
                        size = LedgeKitButtonSize.Sm
                    )
                    LedgeKitButton(
                        text = "Cancel",
                        onClick = { showResetConfirm = false },
                        type = LedgeKitButtonType.Tertiary,
                        size = LedgeKitButtonSize.Sm
                    )
                }
            }
        )
    }
}

@Composable
private fun ScorecardRow(
    item: Scorecard2027Item,
    onToggle: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    val dotColor = remember(item.category) { categoryAccentColor(item.category) }
    Surface(
        shape = RoundedCornerShape(LedgeKitRadius.R12),
        color = if (item.completed) cs.surfaceSuccessSubtle else cs.surfaceSecondary,
        border = BorderStroke(
            1.dp,
            if (item.completed) cs.borderSuccess.copy(alpha = 0.35f) else cs.borderPrimary
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(LedgeKitRadius.R12))
            .clickable(onClick = onToggle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = if (item.completed) cs.textSuccess else cs.surfacePrimary,
                border = BorderStroke(1.5.dp, if (item.completed) cs.textSuccess else cs.borderPrimary),
                modifier = Modifier.size(20.dp)
            ) {
                if (item.completed) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = CoreColors.Grayscale00,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = LedgeKitTextStyles.Caption3,
                    fontWeight = FontWeight.Medium,
                    color = if (item.completed) cs.textSecondary else cs.textPrimary,
                    textDecoration = if (item.completed) TextDecoration.LineThrough else TextDecoration.None
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = item.category,
                        style = LedgeKitTextStyles.MicroSm,
                        color = cs.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun ResolutionCard(
    item: Resolution2027Item,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onToggleAction: (String) -> Unit
) {
    val cs = LedgeKitDesign.colors
    val doneCount = item.actions.count { it.done }
    val progress = if (item.actions.isEmpty()) 0f else doneCount.toFloat() / item.actions.size.toFloat()
    val dotColor = remember(item.category) { categoryAccentColor(item.category) }

    LedgeKitCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(LedgeKitRadius.R8),
                    color = cs.surfaceSecondary,
                    border = BorderStroke(1.dp, cs.borderPrimary),
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "${item.number}",
                            style = LedgeKitTextStyles.Caption3,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.textPrimary
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Text(
                            text = item.category,
                            style = LedgeKitTextStyles.MicroSm,
                            color = cs.textSecondary
                        )
                        if (item.priorityBadge.isNotBlank()) {
                            Surface(
                                shape = CircleShape,
                                color = cs.surfaceWarningSubtle,
                                border = BorderStroke(1.dp, cs.borderWarning.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = item.priorityBadge,
                                    style = LedgeKitTextStyles.MicroXs,
                                    color = cs.textWarning,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "$doneCount/${item.actions.size}",
                            style = LedgeKitTextStyles.MicroSm,
                            color = cs.textTertiary
                        )
                    }
                    Text(
                        text = item.title,
                        style = LedgeKitTextStyles.Body4,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.textPrimary,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    LedgeKitProgressBar(
                        progress = progress,
                        color = if (doneCount == item.actions.size && item.actions.isNotEmpty()) {
                            cs.textSuccess
                        } else {
                            cs.actionPrimary
                        },
                        trackColor = cs.surfaceSecondary,
                        height = 4.dp
                    )
                }
                Icon(
                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = cs.textTertiary
                )
            }

            if (isExpanded) {
                HorizontalDivider(thickness = 1.dp, color = cs.borderPrimary)
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (item.goalSummary.isNotBlank()) {
                        Text(
                            text = "Goal: ${item.goalSummary}",
                            style = LedgeKitTextStyles.Caption4,
                            color = cs.textSecondary,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                    item.actions.forEach { act ->
                        Surface(
                            shape = RoundedCornerShape(LedgeKitRadius.R8),
                            color = cs.surfaceSecondary,
                            border = BorderStroke(1.dp, cs.borderPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(LedgeKitRadius.R8))
                                .clickable { onToggleAction(act.id) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (act.done) cs.textSuccess else cs.surfacePrimary,
                                    border = BorderStroke(1.5.dp, if (act.done) cs.textSuccess else cs.borderPrimary),
                                    modifier = Modifier.size(18.dp)
                                ) {
                                    if (act.done) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = CoreColors.Grayscale00,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = act.text,
                                    style = LedgeKitTextStyles.Caption5,
                                    color = if (act.done) cs.textTertiary else cs.textPrimary,
                                    textDecoration = if (act.done) TextDecoration.LineThrough else TextDecoration.None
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
private fun AddScorecardGoalDialog(
    onDismiss: () -> Unit,
    onAdd: (String, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Personal") }

    LedgeKitModalDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add 2027 Goal") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Goal title") },
                    singleLine = true,
                    shape = LedgeKitInputShape,
                    colors = ledgeKitOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Category (Health, Career, Business…)") },
                    singleLine = true,
                    shape = LedgeKitInputShape,
                    colors = ledgeKitOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            LedgeKitButton(
                text = "Add Goal",
                onClick = { onAdd(title, category) },
                enabled = title.trim().isNotEmpty(),
                type = LedgeKitButtonType.Primary,
                size = LedgeKitButtonSize.Sm
            )
        },
        dismissButton = {
            LedgeKitButton(
                text = "Cancel",
                onClick = onDismiss,
                type = LedgeKitButtonType.Tertiary,
                size = LedgeKitButtonSize.Sm
            )
        }
    )
}

@Composable
private fun PastePlanJsonDialog(
    onDismiss: () -> Unit,
    onImport: (String) -> Unit
) {
    var jsonText by remember { mutableStateOf("") }

    LedgeKitModalDialog(
        onDismissRequest = onDismiss,
        title = { Text("Paste 2027 Plan JSON") },
        text = {
            OutlinedTextField(
                value = jsonText,
                onValueChange = { jsonText = it },
                placeholder = { Text("{ \"resolutions\": [...], \"scorecard\": [...] }") },
                minLines = 5,
                maxLines = 8,
                shape = LedgeKitInputShape,
                colors = ledgeKitOutlinedTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            LedgeKitButton(
                text = "Import",
                onClick = { onImport(jsonText) },
                enabled = jsonText.trim().startsWith("{"),
                type = LedgeKitButtonType.Primary,
                size = LedgeKitButtonSize.Sm
            )
        },
        dismissButton = {
            LedgeKitButton(
                text = "Cancel",
                onClick = onDismiss,
                type = LedgeKitButtonType.Tertiary,
                size = LedgeKitButtonSize.Sm
            )
        }
    )
}
