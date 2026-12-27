package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.components.TactileFloatingPillBadge
import com.ledgekit.app.ui.components.TactileSegmentedDotRow
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.components.LedgeKitModalDialog
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitBrandColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhoneAndroid
import com.ledgekit.app.ui.components.d3SpringPress
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.ledgekit.app.accessibility.SwiggyCaptureController
import com.ledgekit.app.ui.components.ledgeKitOutlinedButtonColors
import com.ledgekit.app.ui.components.ledgeKitPrimaryButtonColors
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape
import com.ledgekit.app.ui.components.ledgeKitSwitchColors

@Composable
internal fun SwiggyAppCaptureDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val captureState by SwiggyCaptureController.state.collectAsStateWithLifecycle()
    var isServiceEnabled by remember { mutableStateOf(SwiggyCaptureController.isAccessibilityServiceEnabled(context)) }
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }
    val swiggyInstalled = remember { SwiggyCaptureController.isSwiggyInstalled(context) }

    DisposableEffect(lifecycleOwner, captureState.serviceConnected) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isServiceEnabled = SwiggyCaptureController.isAccessibilityServiceEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(captureState.serviceConnected) {
        isServiceEnabled = SwiggyCaptureController.isAccessibilityServiceEnabled(context)
    }

    LedgeKitModalDialog(
        onDismissRequest = onDismiss,
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = LedgeKitBrandColors.SwiggyOrange)
                Text("Swiggy App Capture", fontWeight = FontWeight.SemiBold, fontSize = LedgeKitTextStyles.Title2.fontSize)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Optional alternative to web capture: reads all Swiggy & Instamart orders directly from the native Swiggy app's Past Orders screen.",
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    color = LedgeKitDesign.colors.textSecondary
                )

                // Tactile Readiness Status Card with 3-step Segmented Dot Row
                val isServiceBound = captureState.serviceConnected
                val readinessSteps = (if (swiggyInstalled) 1 else 0) + (if (isServiceBound) 1 else 0) + (if (captureState.isCapturing) 1 else 0)
                val readyLabel = when {
                    isServiceBound -> "Accessibility Connected"
                    isServiceEnabled -> "Re-toggle Service Required"
                    else -> "Setup Required"
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isServiceBound) TactileVelocityTokens.pastelGreenBg() else TactileVelocityTokens.pastelAmberBg(),
                    border = BorderStroke(1.dp, if (isServiceBound) LedgeKitDesign.colors.borderSuccess.copy(alpha = 0.5f) else LedgeKitDesign.colors.borderWarning.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = readyLabel,
                                color = if (isServiceBound) TactileVelocityTokens.pastelGreenText() else TactileVelocityTokens.pastelAmberText(),
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            TactileFloatingPillBadge(
                                text = if (captureState.isCapturing) "LIVE" else "$readinessSteps/3 ready",
                                containerColor = LedgeKitDesign.colors.surfacePrimary,
                                contentColor = if (captureState.isCapturing) LedgeKitDesign.colors.textSuccess else LedgeKitDesign.colors.textPrimary
                            )
                        }
                        TactileSegmentedDotRow(
                            filledCount = readinessSteps,
                            totalCount = 3,
                            filledColor = if (isServiceBound) LedgeKitDesign.colors.textSuccess else LedgeKitDesign.colors.textWarning,
                            emptyBorderColor = LedgeKitDesign.colors.textTertiary.copy(alpha = 0.5f),
                            dotSize = 9.dp
                        )
                    }
                }

                if (isServiceEnabled && !isServiceBound) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = LedgeKitDesign.colors.background,
                        border = BorderStroke(0.8.dp, LedgeKitDesign.colors.borderWarning.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "Service enabled in Settings, but Android has not connected it (common after an APK update).",
                                color = TactileVelocityTokens.pastelAmberText(),
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                "Open Accessibility Settings → LedgeKit Swiggy Order Capture → turn OFF, then ON again.",
                                color = LedgeKitDesign.colors.textSecondary,
                                fontSize = LedgeKitTextStyles.Micro.fontSize
                            )
                            OutlinedButton(
                                onClick = { SwiggyCaptureController.openAccessibilitySettings(context) },
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                colors = ledgeKitOutlinedButtonColors(),
                                shape = LedgeKitButtonShape
                            ) {
                                Text("Open Accessibility Settings", fontSize = LedgeKitTextStyles.Micro.fontSize)
                            }
                        }
                    }
                }

                if (!isServiceEnabled) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = LedgeKitDesign.colors.background,
                        border = BorderStroke(0.8.dp, LedgeKitDesign.colors.borderPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("One-time setup:", color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                            Text(
                                "1. Android 13+ (APK install): tap Open App Info → ⋮ (top-right) → Allow restricted settings.",
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                color = LedgeKitDesign.colors.textSecondary
                            )
                            Text(
                                "2. Tap Accessibility Settings → Downloaded apps → LedgeKit Swiggy Order Capture → ON.",
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                color = LedgeKitDesign.colors.textSecondary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { SwiggyCaptureController.openAppInfoSettings(context) },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    colors = ledgeKitOutlinedButtonColors(),
                                    shape = LedgeKitButtonShape
                                ) {
                                    Text("Open App Info", fontSize = LedgeKitTextStyles.Micro.fontSize, maxLines = 1)
                                }
                                Button(
                                    onClick = { showAccessibilityDisclosure = true },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    colors = ledgeKitPrimaryButtonColors(),
                                    shape = LedgeKitButtonShape
                                ) {
                                    Text("Accessibility", fontSize = LedgeKitTextStyles.Micro.fontSize, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                if (showAccessibilityDisclosure) {
                    LedgeKitModalDialog(
                        onDismissRequest = { showAccessibilityDisclosure = false },
                        containerColor = LedgeKitDesign.colors.surfacePrimary,
                        titleContentColor = LedgeKitDesign.colors.textPrimary,
                        textContentColor = LedgeKitDesign.colors.textSecondary,
                        title = { Text("Accessibility Service Disclosure", fontWeight = FontWeight.SemiBold) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "LedgeKit uses Android's AccessibilityService API solely when you explicitly start a Swiggy Order Capture session.",
                                    fontSize = LedgeKitTextStyles.Body6.fontSize
                                )
                                Text(
                                    "• Data read: Only visible Swiggy Past Orders cards (restaurant/store name, order total, date, and item titles) while you are inside the Swiggy app.",
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    color = LedgeKitDesign.colors.textSecondary
                                )
                                Text(
                                    "• Purpose: Automatically import your food & grocery order history into your local OrderVault ledger.",
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    color = LedgeKitDesign.colors.textSecondary
                                )
                                Text(
                                    "• Privacy & Sharing: All captured data stays 100% on your device (and your own optional Google Drive backup). Nothing is ever sent to third-party servers.",
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    color = LedgeKitDesign.colors.textSuccess
                                )
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    showAccessibilityDisclosure = false
                                    SwiggyCaptureController.openAccessibilitySettings(context)
                                },
                                colors = ledgeKitPrimaryButtonColors(),
                                shape = LedgeKitButtonShape
                            ) {
                                Text("I Understand & Agree")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showAccessibilityDisclosure = false }, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) {
                                Text("Decline")
                            }
                        }
                    )
                }

                // Auto-scroll toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-scroll & tap 'View More'", color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.Medium)
                        Text("Turn off to scroll Swiggy manually while LedgeKit captures.", color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.Micro.fontSize)
                    }
                    Switch(
                        checked = captureState.autoScrollEnabled,
                        onCheckedChange = { SwiggyCaptureController.setAutoScrollEnabled(it) },
                        colors = ledgeKitSwitchColors()
                    )
                }

                // Live status box
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = LedgeKitDesign.colors.background,
                    border = BorderStroke(0.8.dp, LedgeKitDesign.colors.borderPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(captureState.statusMessage, color = LedgeKitDesign.colors.textInfo, fontSize = LedgeKitTextStyles.Micro.fontSize)
                        Text(
                            "Session: ${captureState.capturedThisSession} seen • +${captureState.newlyAddedThisSession} new • ${captureState.scrollSteps} scrolls",
                            color = LedgeKitDesign.colors.textSecondary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize
                        )
                    }
                }

                Text(
                    "Privacy: Strictly scoped to Swiggy only while capture is active. Ignores OTP/payment screens and all other apps. Data stays 100% on-device.",
                    fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                    color = LedgeKitDesign.colors.textSecondary
                )
            }
        },
        confirmButton = {
            if (captureState.isCapturing) {
                Button(
                    onClick = { SwiggyCaptureController.stopCapture("Stopped by user") },
                    colors = ButtonDefaults.buttonColors(containerColor = CoreColors.Red700),
                    shape = LedgeKitButtonShape
                ) {
                    Text("Stop Capture", fontWeight = FontWeight.SemiBold)
                }
            } else {
                Button(
                    enabled = captureState.serviceConnected,
                    onClick = {
                        SwiggyCaptureController.startCapture()
                        val launched = SwiggyCaptureController.launchSwiggyApp(context)
                        if (launched) {
                            Toast.makeText(
                                context,
                                "Swiggy opened — go to Account → Past Orders to capture all orders.",
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            Toast.makeText(
                                context,
                                if (swiggyInstalled) "Capture started — open Swiggy → Account → Past Orders."
                                else "Capture started — Swiggy app not detected; open it manually if installed.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LedgeKitBrandColors.SwiggyOrange),
                    shape = LedgeKitButtonShape
                ) {
                    Text("Start & Open Swiggy", fontWeight = FontWeight.SemiBold, color = CoreColors.Grayscale00)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) {
                Text("Close", color = LedgeKitDesign.colors.textSecondary)
            }
        }
    )
}

@Composable
internal fun SwiggyAppCaptureChip(
    active: Boolean,
    capturedThisSession: Int,
    onClick: () -> Unit
) {
    val fetchCs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (active) LedgeKitDesign.colors.surfaceSuccessSubtle else LedgeKitBrandColors.SwiggyOrange.copy(alpha = 0.12f),
        border = BorderStroke(1.2.dp, if (active) LedgeKitDesign.colors.borderSuccess else LedgeKitBrandColors.SwiggyOrange),
        modifier = Modifier.d3SpringPress(pressedScale = 0.95f) { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                Icons.Default.PhoneAndroid,
                contentDescription = "Swiggy App Capture",
                tint = if (active) LedgeKitDesign.colors.textSuccess else LedgeKitBrandColors.SwiggyOrange,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = if (active) "Swiggy App • $capturedThisSession" else "Swiggy App",
                color = fetchCs.textPrimary,
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
internal fun SwiggyStatementChip(
    label: String,
    onClick: () -> Unit
) {
    val fetchCs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = LedgeKitDesign.colors.actionPrimary.copy(alpha = 0.14f),
        border = BorderStroke(1.1.dp, LedgeKitDesign.colors.actionPrimary),
        modifier = Modifier.d3SpringPress(pressedScale = 0.95f) { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = label,
                color = fetchCs.textPrimary,
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
