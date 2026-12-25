package com.ledgekit.app.ui.components

import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.ledgekit.app.ui.theme.D3Colors
import com.ledgekit.app.ui.theme.D3Radii
import com.ledgekit.app.ui.theme.D3SpringPreset
import com.ledgekit.app.ui.theme.D3Springs

/**
 * Tactile spring press-and-release modifier modeled on D3 Motion Pro's POP spring.
 * Compresses smoothly on pointer down and rebounds organically on release.
 */
fun Modifier.d3SpringPress(
    pressedScale: Float = 0.96f,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    this
        .d3SpringScale(interactionSource = interactionSource, pressedScale = pressedScale)
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            role = Role.Button,
            onClick = onClick
        )
}

/**
 * Observes an existing [InteractionSource] (e.g. from a Material3 FAB or Button)
 * and applies D3 Motion Pro's POP spring scale feedback.
 */
fun Modifier.d3SpringScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.94f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = D3Springs.spec(D3SpringPreset.POP),
        label = "d3SpringScale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Returns the D3 hairline border color adapted for dark or light theme. */
@Composable
fun d3HairlineBorderColor(): Color {
    val isDark = LedgeKitDesign.colors.background.luminance() < 0.5f
    return if (isDark) D3Colors.DarkBorderSubtle else D3Colors.LightBorderSubtle
}

/**
 * D3 Motion Pro hairline-bordered card with concentric corner radius and zero shadow slop.
 */
@Composable
fun D3SurfaceCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = D3Radii.Panel,
    containerColor: Color = LedgeKitDesign.colors.surfacePrimary,
    borderColor: Color = d3HairlineBorderColor(),
    borderWidth: Dp = 1.dp,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        border = BorderStroke(borderWidth, borderColor),
        content = content
    )
}

/**
 * Smooth spring-rolled monetary counter with mandatory tabular numerals (`tnum`)
 * so animated digits never jitter horizontally.
 */
@Composable
fun D3AnimatedMoneyText(
    amount: Double,
    modifier: Modifier = Modifier,
    prefix: String = "",
    formatter: (Double) -> String = { formatINR(it) },
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    style: TextStyle = LocalTextStyle.current,
    maxLines: Int = 1
) {
    val animatedAmount by animateFloatAsState(
        targetValue = amount.toFloat(),
        animationSpec = D3Springs.spec(D3SpringPreset.SETTLE),
        label = "d3AnimatedMoney"
    )
    val displayValue = if (kotlin.math.abs(animatedAmount - amount.toFloat()) < 0.01f) amount else animatedAmount.toDouble()
    Text(
        text = "$prefix${formatter(displayValue)}",
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        style = style.copy(fontFeatureSettings = "tnum"),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis
    )
}

/**
 * Spring-driven progress meter (`SOFT` spring) with concentric pill track.
 */
@Composable
fun D3SpringProgressBar(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    trackColor: Color = LedgeKitDesign.colors.surfaceSecondary,
    height: Dp = 10.dp
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = D3Springs.spec(D3SpringPreset.SOFT),
        label = "d3SpringProgress"
    )
    val pct = (progress.coerceIn(0f, 1f) * 100f).roundToInt()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .semantics(mergeDescendants = true) {
                contentDescription = "$pct percent progress"
            }
            .clip(RoundedCornerShape(D3Radii.Pill))
            .background(trackColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animatedProgress)
                .fillMaxHeight()
                .clip(RoundedCornerShape(D3Radii.Pill))
                .background(color)
        )
    }
}

/**
 * Uppercase 10sp section tag with 0.08em tracking and subtle hairline pill.
 */
@Composable
fun D3SectionTag(
    text: String,
    modifier: Modifier = Modifier,
    accentColor: Color = LedgeKitDesign.colors.actionPrimary
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(D3Radii.Pill),
        color = accentColor.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f))
    ) {
        Text(
            text = text.uppercase(),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            color = accentColor,
            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.08.em,
            maxLines = 1
        )
    }
}
