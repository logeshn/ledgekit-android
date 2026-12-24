package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

import com.ledgekit.app.ui.theme.D3Colors

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.ledgekit.app.ui.components.ledgeKitOutlinedButtonColors
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape

@Composable
internal fun UpwardPointerTriangle(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(width = 22.dp, height = 11.dp)) {
        val path = Path().apply {
            moveTo(size.width / 2f, 0f)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(path = path, color = color)
    }
}

@Composable
internal fun OrderVaultGuideOverlay(
    orderCount: Int,
    onDismiss: () -> Unit,
    onOpenAnalyze: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "guideArrowBounce")
    val arrowOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "guideArrowOffset"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(10f)
            .background(CoreColors.Grayscale1000.copy(alpha = 0.72f))
            .clickable { onDismiss() }
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .fillMaxWidth()
                .clickable(enabled = false) {},
            horizontalAlignment = Alignment.End
        ) {
            // Animated pointer aimed directly at the "Analyze" button in the TopAppBar
            Row(
                modifier = Modifier
                    .padding(end = 18.dp, top = arrowOffset.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = CoreColors.Green700
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowUpward,
                            contentDescription = null,
                            tint = CoreColors.Grayscale00,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Analyze button is right here",
                            color = CoreColors.Grayscale00,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            UpwardPointerTriangle(
                color = LedgeKitDesign.colors.textSuccess,
                modifier = Modifier.padding(end = 26.dp, top = 2.dp)
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = LedgeKitDesign.colors.surfacePrimary,
                border = BorderStroke(1.3.dp, LedgeKitDesign.colors.borderSuccess),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "How OrderVault Works",
                            color = LedgeKitDesign.colors.textPrimary,
                            fontSize = LedgeKitTextStyles.Body3.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        IconButton(onClick = onDismiss, modifier = Modifier.size(26.dp)) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = LedgeKitDesign.colors.textSecondary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }

                    VaultGuideStepRow(
                        step = "1",
                        title = "Sign in to a delivery app",
                        body = "Pick Zomato, Swiggy, Zepto, or Blinkit below — or use Swiggy App for full native history."
                    )
                    VaultGuideStepRow(
                        step = "2",
                        title = "Tap 'Fetch App' or 'Fetch All Apps'",
                        body = "Use the floating button to fetch the current app, or tap Fetch All Apps to sweep every delivery app in one go — privately on your device."
                    )
                    VaultGuideStepRow(
                        step = "3",
                        title = "Tap 'Analyze' at top-right ↑",
                        body = "Once fetching finishes, switch to Analyze for Yearly Spend, Top Shops, Districts, Dish Tree, and Ledger Sync."
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary),
                            colors = ledgeKitOutlinedButtonColors(),
                            shape = LedgeKitButtonShape
                        ) {
                            Text("Got it", color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                        }
                        if (orderCount > 0) {
                            Button(
                                onClick = onOpenAnalyze,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = CoreColors.Green700, contentColor = CoreColors.Grayscale00),
                                shape = LedgeKitButtonShape
                            ) {
                                Text("Open Analyze →", color = CoreColors.Grayscale00, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultGuideStepRow(step: String, title: String, body: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = CircleShape,
            color = D3Colors.SignalPrimary.copy(alpha = 0.25f),
            border = BorderStroke(1.dp, D3Colors.SignalBright),
            modifier = Modifier.size(24.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(step, color = LedgeKitDesign.colors.textInfo, fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold)
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
            Text(body, color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.Micro.fontSize, lineHeight = LedgeKitTextStyles.Caption5.lineHeight)
        }
    }
}

@Composable
internal fun AnalyzeReadyCoachmark(
    orderCount: Int,
    newCount: Int,
    onDismiss: () -> Unit,
    onOpenAnalyze: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "fetchDoneBounce")
    val bounceDp by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 600),
            repeatMode = RepeatMode.Reverse
        ),
        label = "fetchDoneBounceDp"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(10f)
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .widthIn(max = 310.dp)
                .padding(top = bounceDp.dp),
            horizontalAlignment = Alignment.End
        ) {
            UpwardPointerTriangle(
                color = LedgeKitDesign.colors.textSuccess,
                modifier = Modifier.padding(end = 26.dp)
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = LedgeKitDesign.colors.surfacePrimary,
                border = BorderStroke(1.3.dp, LedgeKitDesign.colors.borderSuccess),
                shadowElevation = 10.dp
            ) {
                Column(
                    modifier = Modifier.padding(13.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = LedgeKitDesign.colors.textSuccess,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = if (newCount > 0) "Fetch Complete! (+$newCount new)" else "Fetch Complete!",
                                color = LedgeKitDesign.colors.textSuccess,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(22.dp)) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss",
                                tint = LedgeKitDesign.colors.textSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    Text(
                        text = "$orderCount orders are ready. Tap Analyze right above ↑ to explore Yearly Spend, Top Shops, Districts & Dish Tree.",
                        color = LedgeKitDesign.colors.textPrimary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        lineHeight = LedgeKitTextStyles.Caption5.lineHeight
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                            colors = ledgeKitTextButtonColors(),
                            shape = LedgeKitButtonShape
                        ) {
                            Text("Later", color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.Caption5.fontSize)
                        }
                        Button(
                            onClick = onOpenAnalyze,
                            modifier = Modifier.weight(1.3f),
                            colors = ButtonDefaults.buttonColors(containerColor = CoreColors.Green700, contentColor = CoreColors.Grayscale00),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = LedgeKitButtonShape
                        ) {
                            Text("Open Analyze →", color = CoreColors.Grayscale00, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}


private data class SyncWalkthroughStep(
    val title: String,
    val badgeLabel: String,
    val accent: Color,
    val icon: ImageVector,
    val whatItDoes: String,
    val tip: String
)

@Composable
internal fun OrdersSyncWalkthroughOverlay(
    onDismiss: () -> Unit
) {
    val steps = remember {
        listOf(
            SyncWalkthroughStep(
                title = "Action Required Banner",
                badgeLabel = "Action Required • Review →",
                accent = CoreColors.Red500,
                icon = Icons.Default.Info,
                whatItDoes = "Appears when OrderVault finds orders that aren't linked to your ledger yet. Tap Review to Auto-Match them against existing expenses, Add New, or Dismiss.",
                tip = "Use Auto-Match first so old bank/UPI entries get rich item notes without creating duplicates."
            ),
            SyncWalkthroughStep(
                title = "Sync Controls",
                badgeLabel = "Controls",
                accent = D3Colors.SignalBright,
                icon = Icons.Default.Tune,
                whatItDoes = "Configure where and how orders sync: pick your target Wallet, choose Smart Auto-Category or a fixed category, set a Sync Start Date (or include all older orders), and toggle Auto-Sync.",
                tip = "Smart Auto-Category automatically routes food to Food & Dining and Instamart/Zepto/Blinkit to Home & Groceries."
            ),
            SyncWalkthroughStep(
                title = "Primary Sync Button",
                badgeLabel = "Sync New / Sync Selected",
                accent = CoreColors.Green500,
                icon = Icons.Default.Sync,
                whatItDoes = "The main green button pushes orders into your ledger. If you ticked specific checkboxes below, it syncs only those (Sync Selected); otherwise it syncs all unsynced orders in your current filter and date range.",
                tip = "Already-synced or cancelled orders are skipped automatically."
            ),
            SyncWalkthroughStep(
                title = "Insert Last 2 Years",
                badgeLabel = "Insert Last 2 Years",
                accent = CoreColors.Primary400,
                icon = Icons.Default.CloudDownload,
                whatItDoes = "One-tap shortcut to add every unsynced order from the past 2 years straight into your chosen wallet, even if your Sync Start Date in Controls is newer.",
                tip = "Great right after your first big Swiggy or Zomato history fetch."
            ),
            SyncWalkthroughStep(
                title = "2+ Yr Old Buttons",
                badgeLabel = "Fix 2+ Yr Old  •  Insert 2+ Yr Old",
                accent = CoreColors.Primary400,
                icon = Icons.Default.Build,
                whatItDoes = "Handles historical orders older than 2 years. 'Fix 2+ Yr Old' matches them to existing old ledger transactions and updates their notes; 'Insert 2+ Yr Old' adds remaining unmatched old orders as new transactions.",
                tip = "Run 'Fix 2+ Yr Old' before 'Insert 2+ Yr Old' if you already imported old Cashew history."
            ),
            SyncWalkthroughStep(
                title = "Fix Synced & Undo Synced",
                badgeLabel = "Fix Synced  •  Undo Synced",
                accent = CoreColors.Yellow500,
                icon = Icons.Default.Build,
                whatItDoes = "Shown once you have synced orders in your ledger. 'Fix Synced' repairs titles, notes, and smart categories on existing OrderVault transactions. 'Undo Synced' removes OrderVault-synced transactions from your ledger so you can re-sync cleanly.",
                tip = "Undo Synced only removes OrderVault-created ledger entries—your captured vault orders stay safe."
            ),
            SyncWalkthroughStep(
                title = "Checkboxes, Select All & Clear",
                badgeLabel = "☐ Unsynced  vs  • Synced",
                accent = CoreColors.Primary350,
                icon = Icons.Default.CheckCircle,
                whatItDoes = "Checkboxes appear ONLY on unsynced orders. Rows marked '• Synced' have no checkbox because they're already in your ledger (locked to prevent duplicates). Tap any unsynced row or 'Select All' to pick orders, or 'Clear' to deselect.",
                tip = "Filter by a single platform first, then tap Select All to bulk-sync just that app."
            ),
            SyncWalkthroughStep(
                title = "CSV, JSON & Clear Vault",
                badgeLabel = "CSV  •  JSON  •  Trash",
                accent = CoreColors.Primary500,
                icon = Icons.Default.Download,
                whatItDoes = "Export the currently filtered orders to a CSV spreadsheet or JSON backup file. The red Trash icon clears saved OrderVault cache only (it does not delete transactions already in your ledger).",
                tip = "Exports respect your active platform filter and search query."
            ),
            SyncWalkthroughStep(
                title = "Platform Filters, Sort & Search",
                badgeLabel = "Filter  •  Sort  •  Search",
                accent = CoreColors.Green400,
                icon = Icons.Default.Search,
                whatItDoes = "Filter orders by All, Zomato, Swiggy, Instamart, Zepto, or Blinkit; sort by Date (Newest/Oldest) or Amount (High/Low); and search by restaurant, dish name, or city.",
                tip = "The Total Spend, Avg Order, and primary Sync button all adapt to your active filter."
            )
        )
    }
    var stepIndex by remember { mutableIntStateOf(0) }
    var showAllMode by remember { mutableStateOf(false) }
    val current = steps[stepIndex]

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(12f)
            .background(CoreColors.Grayscale1000.copy(alpha = 0.78f))
            .clickable { onDismiss() }
            .padding(horizontal = 14.dp, vertical = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = LedgeKitDesign.colors.surfacePrimary,
            border = BorderStroke(1.2.dp, LedgeKitDesign.colors.borderSuccess.copy(alpha = 0.75f)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .clickable(enabled = false) {}
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Orders & Sync Walkthrough",
                            color = LedgeKitDesign.colors.textPrimary,
                            fontSize = LedgeKitTextStyles.Body3.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (showAllMode) "All ${steps.size} buttons & controls" else "Step ${stepIndex + 1} of ${steps.size}",
                            color = LedgeKitDesign.colors.textSecondary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = LedgeKitDesign.colors.surfaceSecondary,
                            border = BorderStroke(0.8.dp, LedgeKitDesign.colors.borderPrimary),
                            modifier = Modifier.clickable { showAllMode = !showAllMode }
                        ) {
                            Text(
                                text = if (showAllMode) "Tour View" else "View All",
                                color = LedgeKitDesign.colors.textSuccess,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(26.dp)) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = LedgeKitDesign.colors.textSecondary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }

                if (!showAllMode) {
                    // Progress bar segments
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        steps.indices.forEach { idx ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(
                                        when {
                                            idx == stepIndex -> LedgeKitDesign.colors.textSuccess
                                            idx < stepIndex -> LedgeKitDesign.colors.textSuccess.copy(alpha = 0.45f)
                                            else -> LedgeKitDesign.colors.borderPrimary
                                        }
                                    )
                                    .clickable { stepIndex = idx }
                            )
                        }
                    }

                    // Active Step Card
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = LedgeKitDesign.colors.surfaceSecondary,
                        border = BorderStroke(1.dp, current.accent.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Visual button badge preview
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = current.accent.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, current.accent.copy(alpha = 0.65f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = current.icon,
                                        contentDescription = null,
                                        tint = current.accent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = current.badgeLabel,
                                        color = LedgeKitDesign.colors.textPrimary,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            Text(
                                text = current.title,
                                color = LedgeKitDesign.colors.textPrimary,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = current.whatItDoes,
                                color = LedgeKitDesign.colors.textSecondary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                lineHeight = LedgeKitTextStyles.Body6.lineHeight
                            )

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = LedgeKitDesign.colors.surfacePrimary,
                                border = BorderStroke(0.7.dp, LedgeKitDesign.colors.borderPrimary),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Tip: ${current.tip}",
                                    color = LedgeKitDesign.colors.textInfo,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    lineHeight = LedgeKitTextStyles.Caption5.lineHeight,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    // Footer navigation
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (stepIndex > 0) stepIndex-- else onDismiss()
                            },
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary),
                            colors = ledgeKitOutlinedButtonColors(),
                            shape = LedgeKitButtonShape
                        ) {
                            Text(
                                text = if (stepIndex > 0) "← Back" else "Skip",
                                color = LedgeKitDesign.colors.textPrimary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Button(
                            onClick = {
                                if (stepIndex < steps.lastIndex) stepIndex++ else onDismiss()
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = CoreColors.Green700, contentColor = CoreColors.Grayscale00),
                            shape = LedgeKitButtonShape
                        ) {
                            Text(
                                text = if (stepIndex < steps.lastIndex) "Next →" else "Got it ✓",
                                color = CoreColors.Grayscale00,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else {
                    // Scrollable cheat-sheet of all 9 buttons
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        steps.forEachIndexed { idx, step ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = LedgeKitDesign.colors.surfaceSecondary,
                                border = BorderStroke(0.8.dp, step.accent.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        stepIndex = idx
                                        showAllMode = false
                                    }
                            ) {
                                Column(
                                    modifier = Modifier.padding(11.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = step.icon,
                                            contentDescription = null,
                                            tint = step.accent,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "${idx + 1}. ${step.badgeLabel}",
                                            color = LedgeKitDesign.colors.textPrimary,
                                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Text(
                                        text = step.whatItDoes,
                                        color = LedgeKitDesign.colors.textSecondary,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        lineHeight = LedgeKitTextStyles.Caption5.lineHeight
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = CoreColors.Green700, contentColor = CoreColors.Grayscale00),
                        shape = LedgeKitButtonShape
                    ) {
                        Text("Got it ✓", color = CoreColors.Grayscale00, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
