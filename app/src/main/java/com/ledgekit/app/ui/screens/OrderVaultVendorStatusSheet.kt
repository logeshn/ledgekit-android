package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.VaultPlatform
import com.ledgekit.app.data.VendorSessionStatus
import com.ledgekit.app.ui.components.d3SpringPress
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

private enum class VendorStatusFilter { ALL, LOGGED_IN, LOGGED_OUT }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun OrderVaultVendorStatusSheet(
    statuses: List<VendorSessionStatus>,
    onLoginVendor: (VaultPlatform) -> Unit,
    onAddAnotherLogin: (VaultPlatform) -> Unit,
    onManageVendor: (VaultPlatform) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    val accent = if (cs.isDark) CoreColors.Primary400 else CoreColors.Primary500
    val accentSoft = if (cs.isDark) CoreColors.Primary400.copy(alpha = 0.18f) else CoreColors.Primary50
    val accentText = if (cs.isDark) CoreColors.Primary200 else CoreColors.Primary700
    val successSoft = if (cs.isDark) CoreColors.Green400.copy(alpha = 0.16f) else CoreColors.Green100
    val successText = if (cs.isDark) CoreColors.Green400 else CoreColors.Green700

    var filter by remember { mutableStateOf(VendorStatusFilter.ALL) }
    val loggedInCount = statuses.count { it.isEffectivelyLoggedIn }
    val loggedOutCount = statuses.size - loggedInCount
    val visibleStatuses = remember(statuses, filter) {
        when (filter) {
            VendorStatusFilter.ALL -> statuses
            VendorStatusFilter.LOGGED_IN -> statuses.filter { it.isEffectivelyLoggedIn }
            VendorStatusFilter.LOGGED_OUT -> statuses.filter { !it.isEffectivelyLoggedIn }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = cs.surfacePrimary,
        contentColor = cs.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = LedgeKitDesign.colors.borderTertiary) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Vendor Logins & Accounts",
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Body3.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "$loggedInCount logged in • $loggedOutCount logged out",
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = cs.textSecondary)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    VendorStatusFilter.ALL to "All (${statuses.size})",
                    VendorStatusFilter.LOGGED_IN to "Logged In ($loggedInCount)",
                    VendorStatusFilter.LOGGED_OUT to "Logged Out ($loggedOutCount)"
                ).forEach { (tab, label) ->
                    val selected = filter == tab
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) accent else cs.surfaceSecondary,
                        border = BorderStroke(1.dp, if (selected) accent else cs.borderPrimary),
                        modifier = Modifier.d3SpringPress(pressedScale = 0.95f) { filter = tab }
                    ) {
                        Text(
                            text = label,
                            color = if (selected) CoreColors.Grayscale00 else cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                items(visibleStatuses, key = { it.platform.name }) { status ->
                    val brandColor = Color(status.platform.accentHex)
                    val isLoggedIn = status.isEffectivelyLoggedIn
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.surfaceSecondary,
                        border = BorderStroke(
                            1.dp,
                            if (isLoggedIn) successText.copy(alpha = 0.35f) else cs.borderPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(brandColor.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(11.dp)
                                            .clip(CircleShape)
                                            .background(brandColor)
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = status.platform.label,
                                        color = cs.textPrimary,
                                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val detail = when {
                                        status.savedProfiles.isNotEmpty() && status.hasLiveSessionCookie ->
                                            "Active session • ${status.savedProfiles.size} saved"
                                        status.savedProfiles.isNotEmpty() ->
                                            "${status.savedProfiles.size} encrypted ${if (status.savedProfiles.size == 1) "profile" else "profiles"} saved"
                                        status.hasLiveSessionCookie ->
                                            "Active WebView session (tap Manage to label)"
                                        else ->
                                            "Not signed in yet"
                                    }
                                    Text(
                                        text = detail,
                                        color = cs.textSecondary,
                                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isLoggedIn) successSoft else cs.surfacePrimary,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isLoggedIn) Color.Transparent else cs.borderPrimary
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isLoggedIn) Icons.Default.CheckCircle else Icons.Default.PersonOutline,
                                            contentDescription = null,
                                            tint = if (isLoggedIn) successText else cs.textTertiary,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = if (isLoggedIn) "Logged In" else "Logged Out",
                                            color = if (isLoggedIn) successText else cs.textSecondary,
                                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            if (status.savedProfiles.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    status.savedProfiles.forEach { prof ->
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = accentSoft
                                        ) {
                                            Text(
                                                text = prof.label,
                                                color = accentText,
                                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!isLoggedIn) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = accent,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(36.dp)
                                            .d3SpringPress(pressedScale = 0.96f) {
                                                onDismiss()
                                                onLoginVendor(status.platform)
                                            }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Login,
                                                contentDescription = "Login",
                                                tint = CoreColors.Grayscale00,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(Modifier.size(5.dp))
                                            Text(
                                                text = "Login & Save Cookies",
                                                color = CoreColors.Grayscale00,
                                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = cs.surfacePrimary,
                                        border = BorderStroke(1.dp, cs.borderPrimary),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(34.dp)
                                            .d3SpringPress(pressedScale = 0.96f) {
                                                onDismiss()
                                                onManageVendor(status.platform)
                                            }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.SwapHoriz,
                                                contentDescription = "Manage",
                                                tint = cs.textPrimary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(Modifier.size(4.dp))
                                            Text(
                                                text = "Manage",
                                                color = cs.textPrimary,
                                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = accentSoft,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(34.dp)
                                            .d3SpringPress(pressedScale = 0.96f) {
                                                onDismiss()
                                                onAddAnotherLogin(status.platform)
                                            }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Add,
                                                contentDescription = "Add Login",
                                                tint = accentText,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(Modifier.size(4.dp))
                                            Text(
                                                text = "Add Account",
                                                color = accentText,
                                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
