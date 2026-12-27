package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.Hub2027Store
import com.ledgekit.app.data.Resolution2027Item
import com.ledgekit.app.data.Scorecard2027Item
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

@Composable
internal fun Hub2027ResolutionsSection(
    resolutions: List<Resolution2027Item>,
    scorecard: List<Scorecard2027Item>,
    onToggleScorecard: (String) -> Unit,
    onToggleResolutionAction: (String, String) -> Unit,
    onAddCustomGoal: (String, String) -> Unit,
    onResetTracker: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    var expandedId by remember { mutableStateOf(resolutions.firstOrNull()?.id ?: "") }
    var showAddGoalDialog by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val completedScoreCount = remember(scorecard) { scorecard.count { it.completed } }
    val scoreProgress = if (scorecard.isEmpty()) 0f else completedScoreCount.toFloat() / scorecard.size.toFloat()

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 1. Motto Hero Banner
        Surface(
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .background(Brush.linearGradient(listOf(CoreColors.Primary600, CoreColors.Primary800)))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "2027: THE YEAR I EXECUTE",
                    style = LedgeKitTextStyles.Micro,
                    fontWeight = FontWeight.SemiBold,
                    color = CoreColors.Grayscale00.copy(alpha = 0.82f)
                )
                Text(
                    text = "Stop collecting ideas. Start completing them.",
                    style = LedgeKitTextStyles.Title3,
                    fontWeight = FontWeight.SemiBold,
                    color = CoreColors.Grayscale00
                )
                Text(
                    text = "Consistency over urgency · Finish what you start · Keep promises to yourself.",
                    style = LedgeKitTextStyles.Caption5,
                    color = CoreColors.Grayscale00.copy(alpha = 0.85f)
                )
            }
        }

        // 2. 2027 Scorecard Card
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = cs.surfacePrimary,
            border = BorderStroke(1.dp, cs.borderPrimary),
            modifier = Modifier.fillMaxWidth()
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
                            color = cs.textSuccess
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Surface(
                            shape = CircleShape,
                            color = cs.surfacePrimarySubtle,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { showAddGoalDialog = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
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
                            shape = CircleShape,
                            color = cs.surfaceSecondary,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { showResetConfirm = true }
                        ) {
                            Box(modifier = Modifier.padding(6.dp)) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Reset tracker",
                                    tint = cs.textSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }

                LinearProgressIndicator(
                    progress = { scoreProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = cs.textSuccess,
                    trackColor = cs.surfaceSecondary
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

        // 3. Six 2027 Resolutions (Expandable Action Checklists)
        Text(
            text = "6 Resolutions for 2027",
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

        // 4. 3 Personal Rules Card
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = cs.surfacePrimary,
            border = BorderStroke(1.dp, cs.borderPrimary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "3 Personal Rules for 2027",
                    style = LedgeKitTextStyles.Body4,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.textPrimary
                )
                Hub2027Store.PERSONAL_RULES_2027.forEachIndexed { idx, rule ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = cs.surfacePrimarySubtle,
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

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset 2027 Tracker?", style = LedgeKitTextStyles.Title3) },
            text = {
                Text(
                    text = "This resets all 6 resolution checklists and the 2027 scorecard back to 0 completed. Your Blind Vault deposits are never touched.",
                    style = LedgeKitTextStyles.Caption5
                )
            },
            confirmButton = {
                Button(onClick = {
                    showResetConfirm = false
                    onResetTracker()
                }) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Cancel")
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
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (item.completed) cs.surfaceSuccessSubtle else cs.surfaceSecondary,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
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
                border = BorderStroke(1.dp, if (item.completed) cs.textSuccess else cs.borderPrimary),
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
                    color = if (item.completed) cs.textSuccess else cs.textPrimary,
                    textDecoration = if (item.completed) TextDecoration.LineThrough else TextDecoration.None
                )
                Text(
                    text = item.category,
                    style = LedgeKitTextStyles.MicroSm,
                    color = cs.textTertiary
                )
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

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = cs.surfacePrimarySubtle,
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "${item.number}",
                            style = LedgeKitTextStyles.Caption3,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.actionPrimary
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = item.category,
                            style = LedgeKitTextStyles.MicroSm,
                            color = cs.actionPrimary
                        )
                        if (item.priorityBadge.isNotBlank()) {
                            Surface(
                                shape = CircleShape,
                                color = cs.surfaceWarningSubtle
                            ) {
                                Text(
                                    text = item.priorityBadge,
                                    style = LedgeKitTextStyles.MicroXs,
                                    color = cs.textWarning,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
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
                        color = cs.textPrimary
                    )
                }
                Icon(
                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = cs.textSecondary
                )
            }

            if (isExpanded) {
                Column(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Goal: ${item.goalSummary}",
                        style = LedgeKitTextStyles.Caption4,
                        color = cs.textSecondary
                    )
                    item.actions.forEach { act ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onToggleAction(act.id) }
                                .padding(vertical = 5.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (act.done) cs.textSuccess else cs.surfaceSecondary,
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

@Composable
private fun AddScorecardGoalDialog(
    onDismiss: () -> Unit,
    onAdd: (String, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Personal") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add 2027 Goal", style = LedgeKitTextStyles.Title3) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Goal title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Category (Health, Career, Business…)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(title, category) },
                enabled = title.trim().isNotEmpty()
            ) {
                Text("Add Goal")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
