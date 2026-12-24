package com.ledgekit.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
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
import com.ledgekit.app.data.VaultPlatform
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.components.d3SpringPress
import com.ledgekit.app.ui.theme.D3SpringPreset
import com.ledgekit.app.ui.theme.D3Springs
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

@Composable
internal fun OrderVaultFloatingControlDock(
    selectedPlatform: VaultPlatform,
    savedProfileCount: Int,
    isFetchingAll: Boolean,
    isFetchingAllApps: Boolean,
    multiAppCurrentIndex: Int,
    multiAppTotalCount: Int,
    lastCapturedMsg: String,
    autoSyncEnabled: Boolean,
    desktopMode: Boolean,
    fullSyncMode: Boolean = false,
    onStartSingleAppFetch: () -> Unit,
    onStartAllAppsFetch: () -> Unit,
    onStopFetching: (String) -> Unit,
    onToggleFullSyncMode: () -> Unit = {},
    onToggleAutoSync: () -> Unit,
    onGoBack: () -> Unit,
    onGoForward: () -> Unit,
    onReload: () -> Unit,
    onOpenLoginPage: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onOpenOrdersPage: () -> Unit
) {
    val fetchCs = LedgeKitDesign.colors
    val primaryBg = if (isFetchingAll) {
        CoreColors.Red700
    } else if (fetchCs.isDark) {
        CoreColors.Primary400
    } else {
        CoreColors.Primary500
    }
    val fetchLabel = when {
        isFetchingAll && isFetchingAllApps -> "Stop ($multiAppCurrentIndex/$multiAppTotalCount)"
        isFetchingAll -> "Stop Fetch"
        savedProfileCount >= 2 -> "Fetch ${selectedPlatform.label} ($savedProfileCount Accts)"
        else -> "Fetch ${selectedPlatform.label}"
    }

    Surface(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = fetchCs.surfacePrimary,
        border = BorderStroke(1.dp, fetchCs.borderPrimary),
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(D3Springs.spec(D3SpringPreset.SETTLE))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (lastCapturedMsg.isNotBlank()) {
                Text(
                    text = lastCapturedMsg,
                    color = fetchCs.textSecondary,
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Primary Fetch Row: Fetch Platform (or Stop) + All Apps
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = primaryBg,
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .d3SpringPress(pressedScale = 0.97f) {
                            if (isFetchingAll) {
                                onStopFetching("Stopped by user")
                            } else {
                                onStartSingleAppFetch()
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (isFetchingAll) Icons.Default.Stop else Icons.Default.CloudDownload,
                            contentDescription = fetchLabel,
                            tint = CoreColors.Grayscale00,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = fetchLabel,
                            color = CoreColors.Grayscale00,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = fetchCs.surfaceSecondary,
                    border = BorderStroke(1.dp, fetchCs.borderPrimary),
                    modifier = Modifier
                        .height(42.dp)
                        .d3SpringPress(pressedScale = 0.96f) {
                            if (!isFetchingAll) onStartAllAppsFetch()
                        }
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 13.dp)
                    ) {
                        Text(
                            text = "All Apps",
                            color = if (isFetchingAll) fetchCs.textTertiary else fetchCs.textPrimary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Secondary Row: New Only / Full Sync + Auto-Sync + Compact Browser Tools
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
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
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (autoSyncEnabled) TactileVelocityTokens.pastelGreenBg() else fetchCs.surfaceSecondary,
                        border = BorderStroke(
                            1.dp,
                            if (autoSyncEnabled) TactileVelocityTokens.pastelGreenText().copy(alpha = 0.4f) else fetchCs.borderPrimary
                        ),
                        modifier = Modifier.d3SpringPress(pressedScale = 0.94f) { onToggleAutoSync() }
                    ) {
                        Text(
                            text = if (autoSyncEnabled) "Auto-Sync On" else "Auto-Sync Off",
                            color = if (autoSyncEnabled) TactileVelocityTokens.pastelGreenText() else fetchCs.textSecondary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DockMiniIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = fetchCs.textSecondary,
                        onClick = onGoBack
                    )
                    DockMiniIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Forward",
                        tint = fetchCs.textSecondary,
                        onClick = onGoForward
                    )
                    DockMiniIconButton(
                        icon = Icons.AutoMirrored.Filled.Login,
                        contentDescription = "Login Page",
                        tint = TactileVelocityTokens.pastelBlueText(),
                        onClick = onOpenLoginPage
                    )
                    DockMiniIconButton(
                        icon = if (desktopMode) Icons.Default.DesktopWindows else Icons.Default.PhoneAndroid,
                        contentDescription = "Desktop Mode",
                        tint = if (desktopMode) TactileVelocityTokens.pastelGreenText() else fetchCs.textSecondary,
                        onClick = onToggleDesktopMode
                    )
                    DockMiniIconButton(
                        icon = Icons.Default.Refresh,
                        contentDescription = "Reload",
                        tint = fetchCs.textSecondary,
                        onClick = onReload
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = fetchCs.surfaceSecondary,
                        border = BorderStroke(1.dp, fetchCs.borderPrimary),
                        modifier = Modifier
                            .height(30.dp)
                            .d3SpringPress(pressedScale = 0.94f) { onOpenOrdersPage() }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        ) {
                            Text(
                                text = "Orders",
                                color = fetchCs.textPrimary,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DockMiniIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit
) {
    val fetchCs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = fetchCs.surfaceSecondary,
        border = BorderStroke(1.dp, fetchCs.borderPrimary),
        modifier = Modifier
            .size(30.dp)
            .d3SpringPress(pressedScale = 0.92f) { onClick() }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}
