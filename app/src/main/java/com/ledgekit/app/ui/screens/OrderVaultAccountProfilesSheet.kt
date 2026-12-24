package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.components.ledgeKitOutlinedTextFieldColors

import android.content.Context
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.OrderVaultAccountProfileStore
import com.ledgekit.app.data.VaultAccountProfile
import com.ledgekit.app.data.VaultOrder
import com.ledgekit.app.data.VaultPlatform
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicReference
import com.ledgekit.app.ui.components.ledgeKitOutlinedButtonColors
import com.ledgekit.app.ui.components.ledgeKitPrimaryButtonColors
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OrderVaultAccountProfilesSheet(
    context: Context,
    platform: VaultPlatform,
    profiles: List<VaultAccountProfile>,
    currentPageUrl: String = "",
    onProfilesChanged: (List<VaultAccountProfile>) -> Unit,
    onSwitchToProfile: (VaultAccountProfile) -> Unit,
    onFetchAllProfiles: (List<VaultAccountProfile>) -> Unit,
    onSignOutForNewAccount: () -> Unit,
    onDismiss: () -> Unit
) {
    val currentLiveCookies = remember(platform, currentPageUrl, profiles) {
        OrderVaultAccountProfileStore.captureCurrentSessionCookies(platform, extraUrl = currentPageUrl)
    }
    val matchingSavedProfile = remember(profiles, currentLiveCookies) {
        if (currentLiveCookies.isEmpty()) {
            null
        } else {
            profiles.firstOrNull { saved ->
                saved.cookiesByOrigin.isNotEmpty() &&
                    saved.cookiesByOrigin.any { (origin, cookie) ->
                        currentLiveCookies[origin] == cookie
                    }
            }
        }
    }
    var justSavedLabel by remember(platform) { mutableStateOf<String?>(null) }
    var forceShowSaveForm by remember(platform) { mutableStateOf(false) }
    val showSaveCard = forceShowSaveForm || (justSavedLabel == null && matchingSavedProfile == null)
    var labelInput by remember(platform, showSaveCard, profiles.size) {
        mutableStateOf("Account ${profiles.size + 1}")
    }
    val cs = LedgeKitDesign.colors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = cs.background,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = LedgeKitDesign.colors.borderTertiary) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "${platform.label} Accounts",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = cs.textPrimary
            )
            Text(
                text = "Save multiple logged-in accounts encrypted on-device. Tapping Fetch will automatically swap through all saved accounts.",
                style = MaterialTheme.typography.bodySmall,
                color = LedgeKitDesign.colors.textSecondary
            )

            // Save Current Session Card (hidden automatically once current session is saved)
            if (showSaveCard) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cs.surfacePrimary,
                    border = BorderStroke(1.dp, cs.borderPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Save current ${platform.label} login",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.textPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = labelInput,
                                onValueChange = { labelInput = it.take(28) },
                                label = { Text("Account label") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f),
                                colors = ledgeKitOutlinedTextFieldColors()
                            )
                            FilledTonalButton(
                                onClick = {
                                    val created = OrderVaultAccountProfileStore.createProfileFromCurrentSession(
                                        platform = platform,
                                        label = labelInput,
                                        ordersUrl = currentPageUrl
                                    )
                                    if (created == null) {
                                        Toast.makeText(
                                            context,
                                            "No active ${platform.label} login cookies found — sign in first.",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    } else {
                                        val updated = OrderVaultAccountProfileStore.saveProfile(context, created)
                                        onProfilesChanged(updated)
                                        justSavedLabel = created.label
                                        forceShowSaveForm = false
                                        Toast.makeText(
                                            context,
                                            "Saved \"${created.label}\" for ${platform.label}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(52.dp)
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Save", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            } else {
                val activeLabel = justSavedLabel ?: matchingSavedProfile?.label ?: "Saved account"
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cs.surfaceSuccessSubtle,
                    border = BorderStroke(1.dp, cs.borderSuccess.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = cs.textSuccess,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Current session saved as $activeLabel",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(onClick = { forceShowSaveForm = true }, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) {
                            Text("Save new", fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Saved Accounts List
            if (profiles.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = LedgeKitDesign.colors.surfacePrimary,
                    border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        profiles.forEachIndexed { index, profile ->
                            if (index > 0) {
                                HorizontalDivider(
                                    color = LedgeKitDesign.colors.borderPrimary.copy(alpha = 0.5f)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = profile.label,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${profile.cookiesByOrigin.size} session origin(s) saved",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LedgeKitDesign.colors.textSecondary
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            onSwitchToProfile(profile)
                                            onDismiss()
                                        },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.SwapHoriz,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Use", fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                                    }
                                    IconButton(
                                        onClick = {
                                            val updated = OrderVaultAccountProfileStore.deleteProfile(
                                                context,
                                                profile.id,
                                                platform
                                            )
                                            onProfilesChanged(updated)
                                        }
                                    ) {
                                        Icon(
                                            Icons.Default.DeleteOutline,
                                            contentDescription = "Remove ${profile.label}",
                                            tint = cs.textError,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        onDismiss()
                        onFetchAllProfiles(profiles)
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    colors = ledgeKitPrimaryButtonColors()
                ) {
                    Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (profiles.size == 1) {
                            "Fetch Saved ${platform.label} Account"
                        } else {
                            "Fetch All ${profiles.size} ${platform.label} Accounts"
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onSignOutForNewAccount()
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                colors = ledgeKitOutlinedButtonColors()
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Text("Sign out & sign into another account", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

internal suspend fun runMultiAccountPlatformFetch(
    wv: WebView,
    platform: VaultPlatform,
    profiles: List<VaultAccountProfile>,
    getLatestOrders: () -> List<VaultOrder>,
    fullSyncMode: Boolean,
    isStillRunning: () -> Boolean,
    pendingPageLoadRef: AtomicReference<CompletableDeferred<String>?>,
    pendingSyncDoneRef: AtomicReference<CompletableDeferred<String>?>,
    onStatus: (String) -> Unit
) {
    val originalCookies = OrderVaultAccountProfileStore.captureCurrentSessionCookies(platform)
    try {
        for ((idx, profile) in profiles.withIndex()) {
            if (!isStillRunning()) break
            onStatus("${platform.label} • ${profile.label} (${idx + 1}/${profiles.size}): switching...")
            wv.evaluateJavascript("window.__ovStop = true;", null)
            OrderVaultAccountProfileStore.applyProfileCookies(platform, profile.cookiesByOrigin)

            val pageDeferred = CompletableDeferred<String>()
            pendingPageLoadRef.set(pageDeferred)
            wv.loadUrl(profile.ordersUrl.ifBlank { initialVaultUrl(platform) })
            withTimeoutOrNull(12_000L) { pageDeferred.await() }
            pendingPageLoadRef.set(null)
            if (!isStillRunning()) break
            delay(800L)
            if (!isStillRunning()) break

            onStatus("${platform.label} • ${profile.label} (${idx + 1}/${profiles.size}): fetching...")
            val syncDeferred = CompletableDeferred<String>()
            pendingSyncDoneRef.set(syncDeferred)
            val knownIds = extractKnownPlatformOrderIds(platform, getLatestOrders())
            wv.evaluateJavascript(buildFetchAllJs(platform, knownIds, fullSyncMode), null)
            withTimeoutOrNull(25_000L) { syncDeferred.await() }
            pendingSyncDoneRef.set(null)
            if (!isStillRunning()) break
            delay(400L)
        }
    } finally {
        pendingPageLoadRef.set(null)
        pendingSyncDoneRef.set(null)
        if (originalCookies.isNotEmpty()) {
            OrderVaultAccountProfileStore.applyProfileCookies(platform, originalCookies)
        }
    }
}

internal fun performSwitchAccountForPlatform(
    wv: WebView?,
    platform: VaultPlatform,
    onDesktopModeChanged: (Boolean) -> Unit
) {
    wv?.stopLoading()
    wv?.evaluateJavascript(
        "window.__ovStop = true; try { localStorage.clear(); sessionStorage.clear(); if (window.caches) { caches.keys().then(ks => ks.forEach(k => caches.delete(k))); } if (indexedDB && indexedDB.databases) { indexedDB.databases().then(dbs => dbs.forEach(d => d.name && indexedDB.deleteDatabase(d.name))); } } catch(e) {}",
        null
    )
    wv?.clearCache(true)
    wv?.clearFormData()
    wv?.clearHistory()
    wv?.tag = 0L
    clearPlatformWebSession(platform) {
        wv?.postDelayed({
            val useDesktop = shouldUseDesktopUa(platform)
            onDesktopModeChanged(useDesktop)
            wv.settings.userAgentString = if (useDesktop) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
            wv.settings.cacheMode = WebSettings.LOAD_NO_CACHE
            wv.loadUrl(platform.loginUrl)
            wv.postDelayed({ wv.settings.cacheMode = WebSettings.LOAD_DEFAULT }, 3000L)
        }, 250L)
    }
}

internal suspend fun runAllAppsVaultFetch(
    context: Context,
    wv: WebView,
    queue: List<VaultPlatform>,
    getSelectedPlatform: () -> VaultPlatform,
    getPageProgress: () -> Int,
    getLatestOrders: () -> List<VaultOrder>,
    fullSyncMode: Boolean,
    isStillRunning: () -> Boolean,
    pendingPageLoadRef: AtomicReference<CompletableDeferred<String>?>,
    pendingSyncDoneRef: AtomicReference<CompletableDeferred<String>?>,
    onSelectPlatform: (VaultPlatform, Boolean) -> Unit,
    onIndexChanged: (Int) -> Unit,
    onStatus: (String) -> Unit
) {
    for ((idx, platform) in queue.withIndex()) {
        if (!isStillRunning()) break
        onIndexChanged(idx + 1)
        val needNavigate = idx > 0 || getSelectedPlatform() != platform
        if (needNavigate) {
            val useDesktop = shouldUseDesktopUa(platform)
            onSelectPlatform(platform, useDesktop)
            val pageDeferred = CompletableDeferred<String>()
            pendingPageLoadRef.set(pageDeferred)
            onStatus("Opening ${platform.label} (${idx + 1}/${queue.size})...")
            wv.evaluateJavascript("window.__ovStop = true;", null)
            wv.settings.userAgentString = if (useDesktop) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
            wv.loadUrl(initialVaultUrl(platform))
            withTimeoutOrNull(12_000L) { pageDeferred.await() }
            pendingPageLoadRef.set(null)
            if (!isStillRunning()) break
            delay(800L)
        } else if (getPageProgress() < 100) {
            val pageDeferred = CompletableDeferred<String>()
            pendingPageLoadRef.set(pageDeferred)
            onStatus("Waiting for ${platform.label} to finish loading...")
            withTimeoutOrNull(6_000L) { pageDeferred.await() }
            pendingPageLoadRef.set(null)
            if (!isStillRunning()) break
        }
        if (!isStillRunning()) break
        val savedForPlatform = OrderVaultAccountProfileStore.getProfiles(context, platform)
        if (savedForPlatform.size >= 2) {
            runMultiAccountPlatformFetch(
                wv = wv,
                platform = platform,
                profiles = savedForPlatform,
                getLatestOrders = getLatestOrders,
                fullSyncMode = fullSyncMode,
                isStillRunning = isStillRunning,
                pendingPageLoadRef = pendingPageLoadRef,
                pendingSyncDoneRef = pendingSyncDoneRef,
                onStatus = onStatus
            )
        } else {
            onStatus("Fetching ${platform.label} (${idx + 1}/${queue.size})...")
            val syncDeferred = CompletableDeferred<String>()
            pendingSyncDoneRef.set(syncDeferred)
            val knownIds = extractKnownPlatformOrderIds(platform, getLatestOrders())
            wv.evaluateJavascript(buildFetchAllJs(platform, knownIds, fullSyncMode), null)
            withTimeoutOrNull(25_000L) { syncDeferred.await() }
            pendingSyncDoneRef.set(null)
        }
        if (!isStillRunning()) break
        delay(400L)
    }
}
