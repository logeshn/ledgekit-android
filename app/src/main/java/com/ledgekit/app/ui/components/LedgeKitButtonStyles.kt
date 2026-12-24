package com.ledgekit.app.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign

val LedgeKitButtonShape = RoundedCornerShape(12.dp)

@Composable
fun ledgeKitPrimaryButtonColors(): ButtonColors {
    val cs = LedgeKitDesign.colors
    return ButtonDefaults.buttonColors(
        containerColor = cs.actionPrimary,
        contentColor = CoreColors.Grayscale00,
        disabledContainerColor = cs.actionPrimaryDisabled,
        disabledContentColor = cs.textDisabled
    )
}

@Composable
fun ledgeKitOutlinedButtonColors(): ButtonColors {
    val cs = LedgeKitDesign.colors
    return ButtonDefaults.outlinedButtonColors(
        contentColor = cs.textPrimary,
        disabledContentColor = cs.textDisabled
    )
}

@Composable
fun ledgeKitTextButtonColors(): ButtonColors {
    val cs = LedgeKitDesign.colors
    return ButtonDefaults.textButtonColors(
        contentColor = cs.actionPrimary,
        disabledContentColor = cs.textDisabled
    )
}
