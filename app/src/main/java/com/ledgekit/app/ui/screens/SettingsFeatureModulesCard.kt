package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.FeatureFlagsStore
import com.ledgekit.app.ui.components.ledgeKitOutlinedButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape
import com.ledgekit.app.ui.components.ledgeKitSwitchColors

@Composable
internal fun SettingsFeatureModulesCard(
    ctx: Context,
    orderVaultWebCaptureEnabled: Boolean,
    onOrderVaultWebCaptureChange: (Boolean) -> Unit,
    budgetRolloverEnabled: Boolean,
    onBudgetRolloverChange: (Boolean) -> Unit,
    mileageEnabled: Boolean,
    onMileageEnabledChange: (Boolean) -> Unit,
    weightEnabled: Boolean,
    onWeightEnabledChange: (Boolean) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = LedgeKitDesign.colors.surfacePrimary)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Feature Modules & Kill Switches", fontWeight = FontWeight.SemiBold)
            val incomeTrackingEnabled by FeatureFlagsStore.incomeTrackingFlow(ctx).collectAsState()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Include Income Tracking", fontWeight = FontWeight.SemiBold, fontSize = LedgeKitTextStyles.Body6.fontSize)
                    Text(
                        "Turn off to run LedgeKit as a 100% pure expense tracker. Existing income records stay safely preserved in backups.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LedgeKitDesign.colors.textSecondary
                    )
                }
                Switch(
                    checked = incomeTrackingEnabled,
                    onCheckedChange = {
                        FeatureFlagsStore.setIncomeTrackingEnabled(ctx, it)
                        Toast.makeText(
                            ctx,
                            if (it) "Income tracking enabled" else "Pure Expense Mode enabled",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    colors = ledgeKitSwitchColors()
                )
            }
            val debtInExpenseTrackerEnabled by FeatureFlagsStore.debtInExpenseTrackerFlow(ctx).collectAsState()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Include Debt in Expense Tracker", fontWeight = FontWeight.SemiBold, fontSize = LedgeKitTextStyles.Body6.fontSize)
                    Text(
                        "When off, lend & borrow records stay isolated inside Debt Manager and never count toward monthly balance, Home, or Activity.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LedgeKitDesign.colors.textSecondary
                    )
                }
                Switch(
                    checked = debtInExpenseTrackerEnabled,
                    onCheckedChange = {
                        FeatureFlagsStore.setDebtInExpenseTrackerEnabled(ctx, it)
                        Toast.makeText(
                            ctx,
                            if (it) "Debt included in Expense Tracker" else "Debt isolated in Debt Manager",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    colors = ledgeKitSwitchColors()
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("OrderVault Live WebView Capture", fontWeight = FontWeight.SemiBold, fontSize = LedgeKitTextStyles.Body6.fontSize)
                    Text(
                        "Turn off to run OrderVault in offline archive & import-only mode.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LedgeKitDesign.colors.textSecondary
                    )
                }
                Switch(
                    checked = orderVaultWebCaptureEnabled,
                    onCheckedChange = {
                        onOrderVaultWebCaptureChange(it)
                        FeatureFlagsStore.setOrderVaultWebCaptureEnabled(ctx, it)
                    },
                    colors = ledgeKitSwitchColors()
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Monthly Budget Rollover", fontWeight = FontWeight.SemiBold, fontSize = LedgeKitTextStyles.Body6.fontSize)
                    Text(
                        "Carry unused budget surplus from last month into this month.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LedgeKitDesign.colors.textSecondary
                    )
                }
                Switch(
                    checked = budgetRolloverEnabled,
                    onCheckedChange = {
                        onBudgetRolloverChange(it)
                        FeatureFlagsStore.setBudgetRolloverEnabled(ctx, it)
                    },
                    colors = ledgeKitSwitchColors()
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Mileage Calculator Module", fontWeight = FontWeight.SemiBold, fontSize = LedgeKitTextStyles.Body6.fontSize)
                    Text(
                        "Show Mileage shortcut on Home and More.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LedgeKitDesign.colors.textSecondary
                    )
                }
                Switch(
                    checked = mileageEnabled,
                    onCheckedChange = {
                        onMileageEnabledChange(it)
                        FeatureFlagsStore.setMileageModuleEnabled(ctx, it)
                    },
                    colors = ledgeKitSwitchColors()
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Weight Tracker Module", fontWeight = FontWeight.SemiBold, fontSize = LedgeKitTextStyles.Body6.fontSize)
                    Text(
                        "Show Weight Tracker card in More.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LedgeKitDesign.colors.textSecondary
                    )
                }
                Switch(
                    checked = weightEnabled,
                    onCheckedChange = {
                        onWeightEnabledChange(it)
                        FeatureFlagsStore.setWeightTrackerEnabled(ctx, it)
                    },
                    colors = ledgeKitSwitchColors()
                )
            }
            OutlinedButton(
                onClick = {
                    FeatureFlagsStore.clearOrderVaultWebSession {
                        Toast.makeText(ctx, "OrderVault WebView cookies & storage cleared", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ledgeKitOutlinedButtonColors(),
                shape = LedgeKitButtonShape
            ) {
                Text("Clear OrderVault WebView Cookies & Cache", fontSize = LedgeKitTextStyles.Caption5.fontSize)
            }
        }
    }
}
