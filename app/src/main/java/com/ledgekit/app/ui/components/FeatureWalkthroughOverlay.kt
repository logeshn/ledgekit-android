package com.ledgekit.app.ui.components

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class WalkthroughStep(
    val title: String,
    val badge: String,
    val whyItExists: String,
    val howToUse: String,
    val icon: ImageVector,
    val accent: Color
)

object WalkthroughPrefs {
    private const val PREFS_NAME = "ledgekit_walkthrough_seen_v1"

    fun hasSeen(context: Context, screenKey: String): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean("seen_$screenKey", false)

    suspend fun hasSeenSuspend(context: Context, screenKey: String): Boolean =
        withContext(Dispatchers.IO) { hasSeen(context, screenKey) }

    fun markSeen(context: Context, screenKey: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("seen_$screenKey", true)
            .apply()
    }

    suspend fun markSeenSuspend(context: Context, screenKey: String) {
        withContext(Dispatchers.IO) { markSeen(context, screenKey) }
    }
}

@Composable
fun FeatureWalkthroughDialog(
    screenTitle: String,
    screenPurpose: String,
    steps: List<WalkthroughStep>,
    onDismiss: () -> Unit
) {
    var viewAllMode by remember { mutableStateOf(false) }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { steps.size.coerceAtLeast(1) })
    val scope = rememberCoroutineScope()
    val cs = LedgeKitDesign.colors
    val primaryBlue = TactileVelocityTokens.royalBlueCta

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = cs.surfacePrimary,
            border = BorderStroke(1.dp, cs.borderPrimary),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.84f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = primaryBlue.copy(alpha = if (cs.isDark) 0.22f else 0.12f),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                                    contentDescription = null,
                                    tint = primaryBlue,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "$screenTitle Guide",
                                color = cs.textPrimary,
                                fontSize = LedgeKitTextStyles.Body3.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Swipe cards or tap Next to explore",
                                color = cs.textSecondary,
                                fontSize = LedgeKitTextStyles.Micro.fontSize
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Guide",
                            tint = cs.textSecondary
                        )
                    }
                }

                // Purpose Banner
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.surfaceSecondary,
                    border = BorderStroke(1.dp, primaryBlue.copy(alpha = if (cs.isDark) 0.35f else 0.22f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "WHY THIS SCREEN EXISTS",
                            color = primaryBlue,
                            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = screenPurpose,
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            lineHeight = LedgeKitTextStyles.Caption5.lineHeight
                        )
                    }
                }

                // Mode Switcher: Step-by-Step Tour | View All Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Step-by-Step Tour" to false, "View All (${steps.size})" to true).forEach { (label, all) ->
                        val sel = viewAllMode == all
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (sel) primaryBlue else cs.surfaceSecondary,
                            border = BorderStroke(1.dp, if (sel) primaryBlue else cs.borderPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { viewAllMode = all }
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (sel) CoreColors.Grayscale00 else cs.textSecondary,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                if (!viewAllMode && steps.isNotEmpty()) {
                    val currentIdx = pagerState.currentPage.coerceIn(0, steps.lastIndex)

                    // Progress bar
                    D3SpringProgressBar(
                        progress = (currentIdx + 1).toFloat() / steps.size.toFloat(),
                        color = primaryBlue,
                        trackColor = cs.surfaceSecondary,
                        height = 5.dp
                    )

                    // Swipeable Horizontal Pager for walkthrough banners
                    HorizontalPager(
                        state = pagerState,
                        pageSpacing = 12.dp,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) { pageIndex ->
                        val step = steps[pageIndex.coerceIn(0, steps.lastIndex)]
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = cs.surfaceSecondary,
                                border = BorderStroke(1.dp, step.accent.copy(alpha = if (cs.isDark) 0.45f else 0.30f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = step.accent.copy(alpha = if (cs.isDark) 0.22f else 0.14f),
                                            modifier = Modifier.size(42.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = step.icon,
                                                    contentDescription = null,
                                                    tint = step.accent,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "STEP ${pageIndex + 1} OF ${steps.size} • ${step.badge.uppercase()}",
                                                color = primaryBlue,
                                                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = step.title,
                                                color = cs.textPrimary,
                                                fontSize = LedgeKitTextStyles.Body3.fontSize,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }

                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "What it does",
                                            color = cs.textTertiary,
                                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = step.whyItExists,
                                            color = cs.textSecondary,
                                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                                            lineHeight = LedgeKitTextStyles.Body6.lineHeight
                                        )
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = cs.surfacePrimary,
                                        border = BorderStroke(1.dp, cs.borderPrimary),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "How to use it",
                                                color = primaryBlue,
                                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = step.howToUse,
                                                color = cs.textSecondary,
                                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                                lineHeight = LedgeKitTextStyles.Body6.lineHeight
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Tappable Dot Indicator
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        steps.indices.forEach { idx ->
                            val isSel = idx == currentIdx
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .height(7.dp)
                                    .width(if (isSel) 20.dp else 7.dp)
                                    .clip(CircleShape)
                                    .background(if (isSel) primaryBlue else cs.borderPrimary)
                                    .clickable {
                                        scope.launch { pagerState.animateScrollToPage(idx) }
                                    }
                            )
                        }
                    }

                    // Bottom Tour Navigation (works alongside horizontal swipe)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (currentIdx > 0) {
                                    scope.launch { pagerState.animateScrollToPage(currentIdx - 1) }
                                }
                            },
                            enabled = currentIdx > 0,
                            border = BorderStroke(1.dp, cs.borderPrimary),
                            colors = ledgeKitOutlinedButtonColors(),
                            shape = LedgeKitButtonShape
                        ) {
                            Text(
                                text = "Previous",
                                color = if (currentIdx > 0) cs.textPrimary else cs.textTertiary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Button(
                            onClick = {
                                if (currentIdx < steps.lastIndex) {
                                    scope.launch { pagerState.animateScrollToPage(currentIdx + 1) }
                                } else {
                                    onDismiss()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = primaryBlue,
                                contentColor = CoreColors.Grayscale00
                            ),
                            shape = LedgeKitButtonShape
                        ) {
                            Text(
                                text = if (currentIdx < steps.lastIndex) "Next →" else "Got It!",
                                color = CoreColors.Grayscale00,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(steps) { idx, step ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = cs.surfaceSecondary,
                                border = BorderStroke(1.dp, cs.borderPrimary),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = step.icon,
                                            contentDescription = null,
                                            tint = step.accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "${idx + 1}. ${step.title}",
                                            color = cs.textPrimary,
                                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = primaryBlue.copy(alpha = if (cs.isDark) 0.20f else 0.12f)
                                        ) {
                                            Text(
                                                text = step.badge,
                                                color = primaryBlue,
                                                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = step.whyItExists,
                                        color = cs.textSecondary,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        lineHeight = LedgeKitTextStyles.Caption5.lineHeight
                                    )
                                    Text(
                                        text = "Tip: ${step.howToUse}",
                                        color = cs.textTertiary,
                                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                                        lineHeight = LedgeKitTextStyles.Caption5.lineHeight
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = primaryBlue,
                            contentColor = CoreColors.Grayscale00
                        ),
                        shape = LedgeKitButtonShape
                    ) {
                        Text("Close Guide", color = CoreColors.Grayscale00, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
