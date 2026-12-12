package com.ledgekit.app.ui.components

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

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

    fun markSeen(context: Context, screenKey: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("seen_$screenKey", true)
            .apply()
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
    var currentStep by remember { mutableIntStateOf(0) }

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
                .fillMaxHeight(0.82f)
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
                            color = Color(0xFF6366F1).copy(alpha = 0.2f),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.HelpOutline,
                                    contentDescription = null,
                                    tint = Color(0xFF818CF8),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "$screenTitle Guide",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Every button & action explained",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close Guide", tint = Color(0xFF94A3B8))
                    }
                }

                // Purpose Banner
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF1A2033),
                    border = BorderStroke(1.dp, Color(0xFF6366F1).copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("WHY THIS SCREEN EXISTS", color = Color(0xFF818CF8), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                        Text(screenPurpose, color = Color(0xFFE2E8F0), fontSize = 12.sp, lineHeight = 17.sp)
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
                            color = if (sel) Color(0xFF6366F1) else Color(0xFF1A1F2E),
                            border = BorderStroke(1.dp, if (sel) Color(0xFF818CF8) else Color(0xFF283046)),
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
                                    color = if (sel) Color.White else Color(0xFF94A3B8),
                                    fontSize = 12.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                if (!viewAllMode && steps.isNotEmpty()) {
                    val step = steps[currentStep.coerceIn(0, steps.lastIndex)]
                    // Progress bar
                    LinearProgressIndicator(
                        progress = { (currentStep + 1).toFloat() / steps.size.toFloat() },
                        color = step.accent,
                        trackColor = Color(0xFF1E2433),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                    )

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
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
                                                text = "STEP ${currentStep + 1} OF ${steps.size} • ${step.badge.uppercase()}",
                                                color = step.accent,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            Text(
                                                text = step.title,
                                                color = Color.White,
                                                fontSize = 17.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    }

                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("What it does", color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        Text(step.whyItExists, color = Color(0xFFE2E8F0), fontSize = 13.sp, lineHeight = 19.sp)
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFF0E121B),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text("How to use it", color = step.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            Text(step.howToUse, color = Color(0xFFCBD5E1), fontSize = 12.sp, lineHeight = 18.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Bottom Tour Navigation
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { if (currentStep > 0) currentStep-- },
                            enabled = currentStep > 0
                        ) {
                            Text("Previous")
                        }
                        Button(
                            onClick = {
                                if (currentStep < steps.lastIndex) currentStep++ else onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = step.accent)
                        ) {
                            Text(
                                text = if (currentStep < steps.lastIndex) "Next →" else "Got It!",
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
                                color = Color(0xFF171C2A),
                                border = BorderStroke(1.dp, Color(0xFF252D42)),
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
                                            color = Color.White,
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
                                    Text(step.whyItExists, color = Color(0xFFE2E8F0), fontSize = 12.sp, lineHeight = 17.sp)
                                    Text("Tip: ${step.howToUse}", color = Color(0xFF94A3B8), fontSize = 11.sp, lineHeight = 16.sp)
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
