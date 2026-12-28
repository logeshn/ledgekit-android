package com.ledgekit.app.ui.screens

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.DailyReminderNotificationManager
import com.ledgekit.app.data.DailyReminderService
import com.ledgekit.app.data.DailyReminderSettings
import com.ledgekit.app.data.Hub2027Store
import com.ledgekit.app.ui.components.LedgeKitCard
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitMotion
import com.ledgekit.app.ui.theme.LedgeKitRadius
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

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Header summary card
        LedgeKitCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 15.dp, vertical = 13.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Daily Reminders & Alerts",
                        style = LedgeKitTextStyles.Body4,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.textPrimary
                    )
                    Text(
                        text = "Swipe-to-dismiss Android alerts · Works offline",
                        style = LedgeKitTextStyles.Micro,
                        color = cs.textSecondary
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = cs.surfaceSuccessSubtle,
                    border = BorderStroke(1.dp, cs.borderSuccess.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "Non-sticky",
                        style = LedgeKitTextStyles.MicroSm,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.textSuccess,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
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
                HorizontalDivider(thickness = 1.dp, color = cs.borderPrimary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "10:30 PM urgent streak alert if pending",
                        style = LedgeKitTextStyles.Micro,
                        color = cs.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    LedgeKitCompactPillSwitch(
                        checked = settings.vaultUrgentEnabled,
                        onCheckedChange = { onUpdateSettings(settings.copy(vaultUrgentEnabled = it)) }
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
                HorizontalDivider(thickness = 1.dp, color = cs.borderPrimary)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(LedgeKitRadius.R8))
                        .clickable {
                            onUpdateSettings(
                                settings.copy(expenseSkipIfLoggedToday = !settings.expenseSkipIfLoggedToday)
                            )
                        }
                        .padding(vertical = 2.dp)
                ) {
                    LedgeKitCompactCheckbox(
                        checked = settings.expenseSkipIfLoggedToday,
                        onCheckedChange = {
                            onUpdateSettings(settings.copy(expenseSkipIfLoggedToday = it))
                        }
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
    LedgeKitCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp)
                ) {
                    Text(
                        text = title,
                        style = LedgeKitTextStyles.Body4,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.textPrimary
                    )
                    Text(
                        text = subtitle,
                        style = LedgeKitTextStyles.Micro,
                        color = cs.textSecondary
                    )
                }
                LedgeKitCompactPillSwitch(
                    checked = enabled,
                    onCheckedChange = onToggleEnabled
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
                        color = cs.surfaceSecondary,
                        border = BorderStroke(1.dp, cs.borderPrimary),
                        modifier = Modifier
                            .clip(RoundedCornerShape(LedgeKitRadius.R8))
                            .clickable(onClick = onCycleTime)
                    ) {
                        Text(
                            text = timeLabel,
                            style = LedgeKitTextStyles.Caption3,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.textPrimary,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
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
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }
                }
                extraContent?.invoke()
            }
        }
    }
}

/**
 * Compact 42x24dp LedgeKit pill switch replacing chunky stock Material 3 Switch.
 */
@Composable
private fun LedgeKitCompactPillSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val cs = LedgeKitDesign.colors
    val trackColor by animateColorAsState(
        targetValue = if (checked) {
            cs.actionPrimary
        } else if (cs.isDark) {
            CoreColors.Grayscale700
        } else {
            CoreColors.Grayscale300
        },
        animationSpec = LedgeKitMotion.stateTween(),
        label = "lkSwitchTrack"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 18.dp else 0.dp,
        animationSpec = LedgeKitMotion.stateTween(),
        label = "lkSwitchThumb"
    )
    Box(
        modifier = Modifier
            .size(width = 42.dp, height = 24.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(18.dp)
                .clip(CircleShape)
                .background(CoreColors.Grayscale00)
        )
    }
}

/**
 * Compact 20x20dp LedgeKit Royal Blue checkbox replacing chunky stock Material 3 Checkbox.
 */
@Composable
private fun LedgeKitCompactCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (checked) cs.actionPrimary else cs.surfacePrimary,
        border = BorderStroke(1.5.dp, if (checked) cs.actionPrimary else cs.borderPrimary),
        modifier = Modifier
            .size(20.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(role = Role.Checkbox) { onCheckedChange(!checked) }
    ) {
        if (checked) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = CoreColors.Grayscale00,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}
