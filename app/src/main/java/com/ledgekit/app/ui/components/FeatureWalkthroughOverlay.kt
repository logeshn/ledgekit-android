package com.ledgekit.app.ui.components

import com.ledgekit.app.ui.theme.LedgeKitDesign

import com.ledgekit.app.ui.theme.D3Colors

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
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF121622),
            border = BorderStroke(1.dp, Color(0xFF2B344D)),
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = D3Colors.SignalPrimary.copy(alpha = 0.2f),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                                    contentDescription = null,
                                    tint = D3Colors.SignalBright,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "$screenTitle Guide",
                                color = D3Colors.DarkTextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Swipe cards or tap Next to explore",
                                color = LedgeKitDesign.colors.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close Guide", tint = LedgeKitDesign.colors.textSecondary)
                    }
                }

                // Purpose Banner
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = D3Colors.DarkBgElevated,
                    border = BorderStroke(1.dp, D3Colors.SignalPrimary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("WHY THIS SCREEN EXISTS", color = D3Colors.SignalBright, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                        Text(screenPurpose, color = D3Colors.DarkTextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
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
                            shape = RoundedCornerShape(10.dp),
                            color = if (sel) D3Colors.SignalPrimary else D3Colors.DarkBgElevated,
                            border = BorderStroke(1.dp, if (sel) D3Colors.SignalBright else D3Colors.DarkBorderSubtle),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { viewAllMode = all }
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (sel) Color.White else LedgeKitDesign.colors.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                if (!viewAllMode && steps.isNotEmpty()) {
                    val currentIdx = pagerState.currentPage.coerceIn(0, steps.lastIndex)
                    val activeStep = steps[currentIdx]

                    // Progress bar
                    D3SpringProgressBar(
                        progress = (currentIdx + 1).toFloat() / steps.size.toFloat(),
                        color = activeStep.accent,
                        trackColor = D3Colors.DarkBgElevated,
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
                                color = Color(0xFF171C2A),
                                border = BorderStroke(1.dp, step.accent.copy(alpha = 0.45f)),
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
                                            color = step.accent.copy(alpha = 0.18f),
                                            modifier = Modifier.size(42.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(step.icon, contentDescription = null, tint = step.accent, modifier = Modifier.size(22.dp))
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "STEP ${pageIndex + 1} OF ${steps.size} • ${step.badge.uppercase()}",
                                                color = step.accent,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            Text(
                                                text = step.title,
                                                color = D3Colors.DarkTextPrimary,
                                                fontSize = 17.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    }

                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("What it does", color = LedgeKitDesign.colors.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        Text(step.whyItExists, color = D3Colors.DarkTextSecondary, fontSize = 13.sp, lineHeight = 19.sp)
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = D3Colors.DarkBgApp,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text("How to use it", color = step.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            Text(step.howToUse, color = D3Colors.DarkTextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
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
                                    .background(if (isSel) activeStep.accent else D3Colors.DarkBorderStrong)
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
                            enabled = currentIdx > 0
                        ) {
                            Text("Previous")
                        }
                        Button(
                            onClick = {
                                if (currentIdx < steps.lastIndex) {
                                    scope.launch { pagerState.animateScrollToPage(currentIdx + 1) }
                                } else {
                                    onDismiss()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = activeStep.accent)
                        ) {
                            Text(
                                text = if (currentIdx < steps.lastIndex) "Next →" else "Got It!",
                                color = Color(0xFF05131A),
                                fontWeight = FontWeight.ExtraBold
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
                                shape = RoundedCornerShape(14.dp),
                                color = D3Colors.DarkBgElevated,
                                border = BorderStroke(1.dp, D3Colors.DarkBorderSubtle),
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
                                        Icon(step.icon, contentDescription = null, tint = step.accent, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = "${idx + 1}. ${step.title}",
                                            color = D3Colors.DarkTextPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = step.accent.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = step.badge,
                                                color = step.accent,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(step.whyItExists, color = D3Colors.DarkTextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
                                    Text("Tip: ${step.howToUse}", color = LedgeKitDesign.colors.textSecondary, fontSize = 11.sp, lineHeight = 16.sp)
                                }
                            }
                        }
                    }

                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Close Guide", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
