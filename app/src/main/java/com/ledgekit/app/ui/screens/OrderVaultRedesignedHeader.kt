package com.ledgekit.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.VaultAccountProfile
import com.ledgekit.app.data.VaultPlatform
import com.ledgekit.app.ui.components.D3SpringProgressBar
import com.ledgekit.app.ui.components.d3SpringPress
import com.ledgekit.app.ui.theme.D3SpringPreset
import com.ledgekit.app.ui.theme.D3Springs
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

@Composable
internal fun OrderVaultTopWorkspaceBar(
    orderCount: Int,
    pendingSyncCount: Int,
    savedAccountsCount: Int,
    loggedInVendorsCount: Int = 0,
    subTab: Int,
    analyzeMode: Int,
    highlightAnalyze: Boolean,
    analyzeGlowAlpha: Float,
    isGuideActive: Boolean,
    pageProgress: Int,
    selectedPlatform: VaultPlatform,
    onBack: () -> Unit,
    onSelectCapture: () -> Unit,
    onSelectOrders: () -> Unit,
    onSelectInsights: () -> Unit,
    onOpenVendorLogins: () -> Unit = {},
    onToggleGuide: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    val accentColor = cs.actionPrimary
    val accentSoft = if (cs.isDark) cs.actionPrimary.copy(alpha = 0.18f) else CoreColors.Primary50
    val accentText = if (cs.isDark) CoreColors.Primary200 else CoreColors.Primary700
    val successSoft = cs.surfaceSuccessSubtle
    val successText = cs.textSuccess

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(cs.surfacePrimary)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = cs.surfaceSecondary,
                border = BorderStroke(1.dp, cs.borderPrimary),
                modifier = Modifier
                    .size(34.dp)
                    .d3SpringPress(pressedScale = 0.92f) { onBack() }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = cs.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "OrderVault",
                    color = cs.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = LedgeKitTextStyles.Body3.fontSize,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val acctSuffix = if (savedAccountsCount > 0) {
                    "$savedAccountsCount saved ${if (savedAccountsCount == 1) "account" else "accounts"}"
                } else {
                    "On-device private vault"
                }
                Text(
                    text = "${VaultPlatform.entries.size} apps • $acctSuffix",
                    color = cs.textSecondary,
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (loggedInVendorsCount > 0) successSoft else cs.surfaceSecondary,
                border = BorderStroke(
                    1.dp,
                    if (loggedInVendorsCount > 0) Color.Transparent else cs.borderPrimary
                ),
                modifier = Modifier.d3SpringPress(pressedScale = 0.94f) { onOpenVendorLogins() }
            ) {
                Text(
                    text = "$loggedInVendorsCount/${VaultPlatform.entries.size}",
                    color = if (loggedInVendorsCount > 0) successText else cs.textSecondary,
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (pendingSyncCount > 0) accentSoft else successSoft,
                border = BorderStroke(
                    1.dp,
                    if (pendingSyncCount > 0) accentColor.copy(alpha = 0.25f) else Color.Transparent
                ),
                modifier = Modifier.d3SpringPress(pressedScale = 0.94f) { onSelectOrders() }
            ) {
                Text(
                    text = if (pendingSyncCount > 0) "$pendingSyncCount to sync" else "All synced",
                    color = if (pendingSyncCount > 0) accentText else successText,
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isGuideActive) successSoft else cs.surfaceSecondary,
                border = BorderStroke(1.dp, cs.borderPrimary),
                modifier = Modifier
                    .size(34.dp)
                    .d3SpringPress(pressedScale = 0.92f) { onToggleGuide() }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "OrderVault guide",
                        tint = if (isGuideActive) successText else cs.textSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        // Unified 3-Destination Segmented Control: Capture | Orders | Insights
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = cs.surfaceSecondary,
            border = BorderStroke(1.dp, cs.borderPrimary),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                val activeIndex = when {
                    subTab == 0 -> 0
                    analyzeMode == 0 -> 1
                    else -> 2
                }
                val tabs = listOf(
                    Triple(0, "Capture", null),
                    Triple(1, "Orders", orderCount),
                    Triple(2, "Insights", null)
                )
                tabs.forEach { (idx, label, badge) ->
                    val isSel = activeIndex == idx
                    val isSpotlight = idx == 1 && highlightAnalyze && !isSel
                    val pillBg by animateColorAsState(
                        targetValue = when {
                            isSel -> cs.surfacePrimary
                            isSpotlight -> cs.textSuccess.copy(alpha = 0.22f + 0.30f * analyzeGlowAlpha)
                            else -> Color.Transparent
                        },
                        animationSpec = D3Springs.spec(D3SpringPreset.FADE),
                        label = "ovWorkspaceTabBg_$idx"
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = pillBg,
                        shadowElevation = if (isSel) 1.dp else 0.dp,
                        border = if (isSpotlight) {
                            BorderStroke(1.2.dp, cs.borderSuccess.copy(alpha = analyzeGlowAlpha))
                        } else {
                            null
                        },
                        modifier = Modifier
                            .weight(1f)
                            .d3SpringPress(pressedScale = 0.96f) {
                                when (idx) {
                                    0 -> onSelectCapture()
                                    1 -> onSelectOrders()
                                    else -> onSelectInsights()
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = label,
                                color = when {
                                    isSel -> cs.textPrimary
                                    isSpotlight -> successText
                                    else -> cs.textSecondary
                                },
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = if (isSel || isSpotlight) FontWeight.SemiBold else FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                            if (badge != null && badge > 0) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = accentSoft,
                                    modifier = Modifier.padding(start = 5.dp)
                                ) {
                                    Text(
                                        text = "$badge",
                                        color = accentText,
                                        fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (subTab == 0 && pageProgress in 1..99) {
            D3SpringProgressBar(
                progress = pageProgress / 100f,
                color = Color(selectedPlatform.accentHex),
                trackColor = cs.surfaceSecondary,
                height = 3.dp
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(cs.borderPrimary)
            )
        }
    }
}

@Composable
internal fun OrderVaultActiveAccountStrip(
    platform: VaultPlatform,
    profiles: List<VaultAccountProfile>,
    onOpenAccounts: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    val brandColor = Color(platform.accentHex)
    val primaryProfile = profiles.firstOrNull()
    val titleText = when {
        profiles.size >= 2 -> "${profiles.size} ${platform.label} accounts saved"
        primaryProfile != null -> primaryProfile.label
        else -> "Active ${platform.label} session"
    }
    val subText = when {
        profiles.size >= 2 -> "Tap Fetch to auto-swap & fetch all ${profiles.size} accounts"
        primaryProfile != null -> "1 encrypted profile saved • Tap Accounts to add another"
        else -> "Sign in below, then tap Accounts to save this login"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(cs.surfaceSecondary)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(brandColor),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = (primaryProfile?.label?.firstOrNull() ?: platform.label.first()).uppercaseChar().toString(),
                color = CoreColors.Grayscale00,
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                fontWeight = FontWeight.SemiBold
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = titleText,
                color = cs.textPrimary,
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subText,
                color = cs.textSecondary,
                fontSize = LedgeKitTextStyles.Micro.fontSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Surface(
            shape = RoundedCornerShape(8.dp),
            color = cs.surfacePrimary,
            border = BorderStroke(1.dp, cs.borderPrimary),
            modifier = Modifier.d3SpringPress(pressedScale = 0.94f) { onOpenAccounts() }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.SwapHoriz,
                    contentDescription = "Manage accounts",
                    tint = cs.textPrimary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (profiles.isNotEmpty()) "Accounts (${profiles.size})" else "Accounts",
                    color = cs.textPrimary,
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
