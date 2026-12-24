package com.ledgekit.app.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.ledgekit.app.ui.theme.LedgeKitDesign

val LedgeKitInputShape = RoundedCornerShape(14.dp)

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
