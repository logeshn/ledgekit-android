package com.ledgekit.app.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CheckboxColors
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign

val LedgeKitInputShape = RoundedCornerShape(12.dp)

@Composable
fun ledgeKitOutlinedTextFieldColors(): TextFieldColors {
    val c = LedgeKitDesign.colors
    return OutlinedTextFieldDefaults.colors(
        focusedBorderColor = c.actionPrimary,
        unfocusedBorderColor = c.borderPrimary,
        focusedContainerColor = c.surfaceSecondary,
        unfocusedContainerColor = c.surfaceSecondary,
        focusedTextColor = c.textPrimary,
        unfocusedTextColor = c.textPrimary,
        focusedLabelColor = c.actionPrimary,
        unfocusedLabelColor = c.textSecondary,
        focusedPlaceholderColor = c.textTertiary,
        unfocusedPlaceholderColor = c.textTertiary,
        cursorColor = c.actionPrimary
    )
}

@Composable
fun ledgeKitSwitchColors(): SwitchColors {
    val c = LedgeKitDesign.colors
    return SwitchDefaults.colors(
        checkedThumbColor = CoreColors.Grayscale00,
        checkedTrackColor = c.actionPrimary,
        uncheckedThumbColor = CoreColors.Grayscale00,
        uncheckedTrackColor = if (c.isDark) c.surfacePrimary else CoreColors.Grayscale300,
        uncheckedBorderColor = Color.Transparent
    )
}

@Composable
fun ledgeKitCheckboxColors(): CheckboxColors {
    val c = LedgeKitDesign.colors
    return CheckboxDefaults.colors(
        checkedColor = c.actionPrimary,
        uncheckedColor = c.borderPrimary,
        checkmarkColor = CoreColors.Grayscale00
    )
}
