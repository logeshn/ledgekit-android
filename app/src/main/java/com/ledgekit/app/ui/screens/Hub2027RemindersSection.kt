package com.ledgekit.app.ui.screens

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.DailyReminderNotificationManager
import com.ledgekit.app.data.DailyReminderService
import com.ledgekit.app.data.DailyReminderSettings
import com.ledgekit.app.data.Hub2027Store
import com.ledgekit.app.ui.components.LedgeKitCard
import com.ledgekit.app.ui.components.LedgeKitNestedTile
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitRadius
import com.ledgekit.app.ui.theme.LedgeKitSpacing
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

private val VAULT_HOURS = listOf(9, 18, 20, 21)
private val EXPENSE_HOURS = listOf(20, 21, 22)
private val BILLS_HOURS = listOf(9, 10, 18)

@Composable
internal fun Hub2027RemindersSection(
    settings: DailyReminderSettings,
    depositedToday: Boolean,
    onUpdateSettings: (DailyReminderSettings) -> Unit
) {
    val ctx = LocalContext.current
    val cs = LedgeKitDesign.colors
    var pendingTestService by remember { mutableStateOf<DailyReminderService?>(null) }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val svc = pendingTestService
        pendingTestService = null
        if (granted && svc != null) {
            DailyReminderNotificationManager.rescheduleAll(ctx)
            DailyReminderNotificationManager.postNotification(ctx, svc, isTest = true)
            Toast.makeText(ctx, "Sent normal test notification", Toast.LENGTH_SHORT).show()
        } else if (!granted) {
            Toast.makeText(ctx, "Enable Notifications permission in Android Settings", Toast.LENGTH_LONG).show()
        }
    }

    val fireTest: (DailyReminderService) -> Unit = { service ->
        if (DailyReminderNotificationManager.hasNotificationPermission(ctx)) {
            DailyReminderNotificationManager.postNotification(ctx, service, isTest = true)
            Toast.makeText(ctx, "Sent test notification for ${service.displayTitle}", Toast.LENGTH_SHORT).show()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pendingTestService = service
            permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val switchColors = SwitchDefaults.colors(
        checkedThumbColor = CoreColors.Grayscale00,
        checkedTrackColor = cs.actionPrimary,
        uncheckedThumbColor = CoreColors.Grayscale00,
        uncheckedTrackColor = if (cs.isDark) cs.surfacePrimary else CoreColors.Grayscale300,
        uncheckedBorderColor = Color.Transparent
    )

    LedgeKitCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Daily Reminders & Notifications",
                        style = LedgeKitTextStyles.Body4,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.textPrimary
                    )
                    Text(
                        text = "Normal swipe-to-dismiss Android alerts · Works offline",
                        style = LedgeKitTextStyles.Micro,
                        color = cs.textTertiary
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = cs.surfaceSuccessSubtle
                ) {
                    Text(
                        text = "Non-sticky",
                        style = LedgeKitTextStyles.MicroSm,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.textSuccess,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // 1. 2027 Investment Vault Reminder
            ReminderServiceCard(
                title = "2027 Investment Vault",
                subtitle = if (depositedToday) {
                    "Silenced for today ✓ · Next at ${Hub2027Store.formatTime12h(settings.vaultHour, settings.vaultMinute)}"
                } else {
                    "Auto-silences once today's unique deposit is sealed"
                },
                enabled = settings.vaultEnabled,
                timeLabel = Hub2027Store.formatTime12h(settings.vaultHour, settings.vaultMinute),
                onToggleEnabled = { onUpdateSettings(settings.copy(vaultEnabled = it)) },
                onCycleTime = {
                    val nextIdx = (VAULT_HOURS.indexOf(settings.vaultHour) + 1) % VAULT_HOURS.size
                    onUpdateSettings(settings.copy(vaultHour = VAULT_HOURS[nextIdx], vaultMinute = 0))
                },
                onTest = { fireTest(DailyReminderService.VAULT_DAILY) },
                extraContent = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "10:30 PM urgent streak alert if pending",
                            style = LedgeKitTextStyles.Micro,
                            color = cs.textSecondary
                        )
                        Switch(
                            checked = settings.vaultUrgentEnabled,
                            onCheckedChange = { onUpdateSettings(settings.copy(vaultUrgentEnabled = it)) },
                            colors = switchColors
                        )
                    }
                }
            )

            // 2. Daily Expense Reminder
            ReminderServiceCard(
                title = "Daily Expense Reminder",
                subtitle = "Evening nudge to log cash & manual spends",
                enabled = settings.expenseEnabled,
                timeLabel = Hub2027Store.formatTime12h(settings.expenseHour, settings.expenseMinute),
                onToggleEnabled = { onUpdateSettings(settings.copy(expenseEnabled = it)) },
                onCycleTime = {
                    val nextIdx = (EXPENSE_HOURS.indexOf(settings.expenseHour) + 1) % EXPENSE_HOURS.size
                    onUpdateSettings(settings.copy(expenseHour = EXPENSE_HOURS[nextIdx], expenseMinute = 0))
                },
                onTest = { fireTest(DailyReminderService.DAILY_EXPENSE) },
                extraContent = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onUpdateSettings(
                                    settings.copy(expenseSkipIfLoggedToday = !settings.expenseSkipIfLoggedToday)
                                )
                            }
                    ) {
                        Checkbox(
                            checked = settings.expenseSkipIfLoggedToday,
                            onCheckedChange = {
                                onUpdateSettings(settings.copy(expenseSkipIfLoggedToday = it))
                            },
                            colors = CheckboxDefaults.colors(
                                checkedColor = cs.actionPrimary,
                                uncheckedColor = cs.borderPrimary,
                                checkmarkColor = CoreColors.Grayscale00
                            )
                        )
                        Text(
                            text = "Skip automatically if expenses already logged today",
                            style = LedgeKitTextStyles.Micro,
                            color = cs.textSecondary
                        )
                    }
                }
            )

            // 3. Fuel Log & Odometer Reminder
            ReminderServiceCard(
                title = "Fuel Log & Odometer",
                subtitle = "Weekly Sunday check-in for pending fill-ups",
                enabled = settings.fuelEnabled,
                timeLabel = "Sun · ${Hub2027Store.formatTime12h(settings.fuelHour, settings.fuelMinute)}",
                onToggleEnabled = { onUpdateSettings(settings.copy(fuelEnabled = it)) },
                onCycleTime = {
                    val nextHour = if (settings.fuelHour == 19) 20 else 19
                    onUpdateSettings(settings.copy(fuelHour = nextHour))
                },
                onTest = { fireTest(DailyReminderService.FUEL_LOG) }
            )

            // 4. Bills & Debt Check-In
            ReminderServiceCard(
                title = "Bills & Debt Check-In",
                subtitle = "Morning alert for due bills & pending debt follow-ups",
                enabled = settings.billsEnabled,
                timeLabel = Hub2027Store.formatTime12h(settings.billsHour, settings.billsMinute),
                onToggleEnabled = { onUpdateSettings(settings.copy(billsEnabled = it)) },
                onCycleTime = {
                    val nextIdx = (BILLS_HOURS.indexOf(settings.billsHour) + 1) % BILLS_HOURS.size
                    onUpdateSettings(settings.copy(billsHour = BILLS_HOURS[nextIdx], billsMinute = 0))
                },
                onTest = { fireTest(DailyReminderService.BILLS_DEBTS) }
            )
        }
    }
}

@Composable
private fun ReminderServiceCard(
    title: String,
    subtitle: String,
    enabled: Boolean,
    timeLabel: String,
    onToggleEnabled: (Boolean) -> Unit,
    onCycleTime: () -> Unit,
    onTest: () -> Unit,
    extraContent: (@Composable () -> Unit)? = null
) {
    val cs = LedgeKitDesign.colors
    LedgeKitNestedTile(
        parentRadius = LedgeKitRadius.R16,
        parentGap = LedgeKitSpacing.S75,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = LedgeKitTextStyles.Caption3,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.textPrimary
                    )
                    Text(
                        text = subtitle,
                        style = LedgeKitTextStyles.MicroSm,
                        color = cs.textTertiary
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = CoreColors.Grayscale00,
                        checkedTrackColor = cs.actionPrimary,
                        uncheckedThumbColor = CoreColors.Grayscale00,
                        uncheckedTrackColor = if (cs.isDark) cs.surfacePrimary else CoreColors.Grayscale300,
                        uncheckedBorderColor = Color.Transparent
                    )
                )
            }

            if (enabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(LedgeKitRadius.R8),
                        color = cs.surfacePrimary,
                        border = BorderStroke(1.dp, cs.borderPrimary),
                        modifier = Modifier
                            .clip(RoundedCornerShape(LedgeKitRadius.R8))
                            .clickable(onClick = onCycleTime)
                    ) {
                        Text(
                            text = timeLabel,
                            style = LedgeKitTextStyles.Caption3,
                            color = cs.textPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(LedgeKitRadius.R8),
                        color = cs.surfacePrimarySubtle,
                        border = BorderStroke(1.dp, cs.borderPrimary),
                        modifier = Modifier
                            .clip(RoundedCornerShape(LedgeKitRadius.R8))
                            .clickable(onClick = onTest)
                    ) {
                        Text(
                            text = "Test Alert",
                            style = LedgeKitTextStyles.ButtonXsm,
                            color = cs.actionPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                extraContent?.invoke()
            }
        }
    }
}
