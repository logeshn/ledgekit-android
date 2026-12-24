package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.VaultPlatform
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.components.d3SpringPress
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

@Composable
internal fun OrderVaultFloatingFetchActions(
    selectedPlatform: VaultPlatform,
    isFetchingAll: Boolean,
    isFetchingAllApps: Boolean,
    multiAppCurrentIndex: Int,
    multiAppTotalCount: Int,
    onStartSingleAppFetch: () -> Unit,
    onStartAllAppsFetch: () -> Unit,
    onStopFetching: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val fetchCs = LedgeKitDesign.colors
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!isFetchingAllApps) {
            val isSingleRunning = isFetchingAll
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isSingleRunning) CoreColors.Red500 else fetchCs.surfacePrimary,
                border = BorderStroke(
                    1.2.dp,
                    if (isSingleRunning) CoreColors.Red500 else Color(selectedPlatform.accentHex)
                ),
                shadowElevation = 6.dp,
                modifier = Modifier.d3SpringPress(pressedScale = 0.94f) {
                    if (isSingleRunning) {
                        onStopFetching("Stopped ${selectedPlatform.label}")
                    } else {
                        onStartSingleAppFetch()
                    }
                }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isSingleRunning) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = null,
                            tint = CoreColors.Grayscale00,
                            modifier = Modifier.size(15.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(selectedPlatform.accentHex))
                        )
                    }
                    Text(
                        text = if (isSingleRunning) "Stop" else "Fetch ${selectedPlatform.label}",
                        color = if (isSingleRunning) CoreColors.Grayscale00 else fetchCs.textPrimary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (isFetchingAllApps) CoreColors.Red500 else TactileVelocityTokens.royalBlueCta,
            shadowElevation = 8.dp,
            modifier = Modifier.d3SpringPress(pressedScale = 0.94f) {
                if (isFetchingAllApps) {
                    onStopFetching("Stopped All Apps sync")
                } else {
                    onStartAllAppsFetch()
                }
            }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (isFetchingAllApps) Icons.Default.Stop else Icons.Default.CloudDownload,
                    contentDescription = null,
                    tint = CoreColors.Grayscale00,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (isFetchingAllApps) "Stop ($multiAppCurrentIndex/$multiAppTotalCount)" else "Fetch All Apps",
                    color = CoreColors.Grayscale00,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
