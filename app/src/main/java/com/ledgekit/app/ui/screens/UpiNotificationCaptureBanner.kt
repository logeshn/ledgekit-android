package com.ledgekit.app.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ledgekit.app.data.ParsedStatementEntry
import com.ledgekit.app.data.UpiNotificationCaptureStore
import com.ledgekit.app.service.UpiNotificationListenerService
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.ui.components.ledgeKitOutlinedButtonColors
import com.ledgekit.app.ui.components.ledgeKitPrimaryButtonColors

@Composable
internal fun UpiNotificationCaptureBanner(
    onLoadPendingEntries: (List<ParsedStatementEntry>, Set<String>) -> Unit
) {
    val ctx = LocalContext.current
    val cs = LedgeKitDesign.colors
    val pending by remember(ctx) { UpiNotificationCaptureStore.queueFlow(ctx) }.collectAsStateWithLifecycle()
    val captureEnabled by remember(ctx) { UpiNotificationCaptureStore.enabledFlow(ctx) }.collectAsStateWithLifecycle()
    val accessGranted = remember(pending.size, captureEnabled) {
        UpiNotificationListenerService.isNotificationAccessGranted(ctx)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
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
                    Icon(
                        Icons.Default.NotificationsActive,
                        contentDescription = null,
                        tint = if (accessGranted && captureEnabled) CoreColors.Green600 else TactileVelocityTokens.royalBlueCta,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "Live UPI / Bank Capture",
                            color = cs.textPrimary,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (accessGranted) {
                                "On-device queue • Never auto-adds • ${pending.size} pending"
                            } else {
                                "Capture GPay, PhonePe, Paytm & bank alerts into this review queue"
                            },
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize
                        )
                    }
                }
                if (accessGranted) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (captureEnabled) CoreColors.Green600.copy(alpha = 0.14f) else cs.surfaceSecondary,
                        modifier = Modifier.clickable {
                            UpiNotificationCaptureStore.setCaptureEnabled(ctx, !captureEnabled)
                        }
                    ) {
                        Text(
                            text = if (captureEnabled) "ON" else "PAUSED",
                            color = if (captureEnabled) CoreColors.Green600 else cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (!accessGranted) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ledgeKitOutlinedButtonColors()
                ) {
                    Text("Enable Notification Access", fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                }
            } else if (pending.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val entries = UpiNotificationCaptureStore.toParsedStatementEntries(pending)
                            val ids = pending.map { it.id }.toSet()
                            onLoadPendingEntries(entries, ids)
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ledgeKitPrimaryButtonColors()
                    ) {
                        Text("Review Pending (${pending.size})", fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = { UpiNotificationCaptureStore.clearAll(ctx) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ledgeKitOutlinedButtonColors()
                    ) {
                        Text("Clear", fontSize = LedgeKitTextStyles.Caption5.fontSize)
                    }
                }
            }
        }
    }
}
