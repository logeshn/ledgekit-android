package com.ledgekit.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.components.d3SpringPress
import com.ledgekit.app.ui.theme.D3SpringPreset
import com.ledgekit.app.ui.theme.D3Springs
import com.ledgekit.app.ui.theme.LedgeKitDesign

@Composable
internal fun OrderVaultFloatingControlDock(
    lastCapturedMsg: String,
    autoSyncEnabled: Boolean,
    desktopMode: Boolean,
    fullSyncMode: Boolean = false,
    onToggleFullSyncMode: () -> Unit = {},
    onToggleAutoSync: () -> Unit,
    onGoBack: () -> Unit,
    onGoForward: () -> Unit,
    onReload: () -> Unit,
    onOpenLoginPage: () -> Unit,
    onSwitchAccount: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onOpenOrdersPage: () -> Unit
) {
    val fetchCs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = fetchCs.surfacePrimary,
        border = BorderStroke(1.dp, fetchCs.borderPrimary),
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(D3Springs.spec(D3SpringPreset.SETTLE))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = lastCapturedMsg,
                    color = fetchCs.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (fullSyncMode) TactileVelocityTokens.pastelBlueBg() else fetchCs.surfaceSecondary,
                    border = BorderStroke(
                        1.dp,
                        if (fullSyncMode) TactileVelocityTokens.pastelBlueText().copy(alpha = 0.45f) else fetchCs.borderPrimary
                    ),
                    modifier = Modifier.d3SpringPress(pressedScale = 0.94f) { onToggleFullSyncMode() }
                ) {
                    Text(
                        text = if (fullSyncMode) "Full Sync" else "New Only",
                        color = if (fullSyncMode) TactileVelocityTokens.pastelBlueText() else fetchCs.textSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
                Spacer(Modifier.width(5.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (autoSyncEnabled) TactileVelocityTokens.pastelGreenBg() else fetchCs.surfaceSecondary,
                    border = BorderStroke(
                        1.dp,
                        if (autoSyncEnabled) Color(0xFF10B981).copy(alpha = 0.5f) else fetchCs.borderPrimary
                    ),
                    modifier = Modifier.d3SpringPress(pressedScale = 0.94f) { onToggleAutoSync() }
                ) {
                    Text(
                        text = if (autoSyncEnabled) "Auto-Sync ON" else "Auto-Sync OFF",
                        color = if (autoSyncEnabled) TactileVelocityTokens.pastelGreenText() else fetchCs.textSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = fetchCs.surfaceSecondary,
                        modifier = Modifier.size(34.dp).d3SpringPress(pressedScale = 0.92f) { onGoBack() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = fetchCs.textPrimary, modifier = Modifier.size(16.dp))
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = fetchCs.surfaceSecondary,
                        modifier = Modifier.size(34.dp).d3SpringPress(pressedScale = 0.92f) { onGoForward() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward", tint = fetchCs.textPrimary, modifier = Modifier.size(16.dp))
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = fetchCs.surfaceSecondary,
                        modifier = Modifier.size(34.dp).d3SpringPress(pressedScale = 0.92f) { onReload() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Refresh, contentDescription = "Reload", tint = fetchCs.textPrimary, modifier = Modifier.size(16.dp))
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = TactileVelocityTokens.pastelBlueBg(),
                        modifier = Modifier.size(34.dp).d3SpringPress(pressedScale = 0.92f) { onOpenLoginPage() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Filled.Login, contentDescription = "Login Page", tint = TactileVelocityTokens.pastelBlueText(), modifier = Modifier.size(16.dp))
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = fetchCs.surfaceSecondary,
                        modifier = Modifier.size(34.dp).d3SpringPress(pressedScale = 0.92f) { onSwitchAccount() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.SwapHoriz, contentDescription = "Switch Account", tint = fetchCs.textPrimary, modifier = Modifier.size(16.dp))
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (desktopMode) TactileVelocityTokens.pastelGreenBg() else fetchCs.surfaceSecondary,
                        modifier = Modifier.size(34.dp).d3SpringPress(pressedScale = 0.92f) { onToggleDesktopMode() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (desktopMode) Icons.Default.DesktopWindows else Icons.Default.PhoneAndroid,
                                contentDescription = "Toggle Desktop Site",
                                tint = if (desktopMode) TactileVelocityTokens.pastelGreenText() else fetchCs.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = fetchCs.surfaceSecondary,
                    border = BorderStroke(1.dp, fetchCs.borderPrimary),
                    modifier = Modifier.d3SpringPress(pressedScale = 0.94f) { onOpenOrdersPage() }
                ) {
                    Text(
                        text = "Orders Page",
                        color = fetchCs.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}
