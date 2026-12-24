package com.ledgekit.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitMotion
import com.ledgekit.app.ui.theme.LedgeKitRadius
import com.ledgekit.app.ui.theme.LedgeKitSpacing
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

enum class LedgeKitButtonType { Primary, Secondary, Tertiary, Error, Warning }
enum class LedgeKitButtonSize { Lg, Md, Sm, Xsm }

/**
 * Unified Design System Button:
 * - 5 semantic types x full interactive states (Default, Pressed scale(0.98), Disabled)
 * - Main buttons: 8dp vertical (S75) x 12dp horizontal (S100), minimum 44dp touch target
 * - Flat fills, full-around 1dp borders, weighted cubic-bezier(0.22,1,0.36,1) transitions.
 */
@Composable
fun LedgeKitButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    type: LedgeKitButtonType = LedgeKitButtonType.Primary,
    size: LedgeKitButtonSize = LedgeKitButtonSize.Md,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null
) {
    val cs = LedgeKitDesign.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.98f else 1f,
        animationSpec = LedgeKitMotion.stateTween(),
        label = "lkButtonScale"
    )

    val targetContainer = when (type) {
        LedgeKitButtonType.Primary -> when {
            !enabled -> cs.actionPrimaryDisabled
            isPressed -> cs.actionPrimaryClick
            else -> cs.actionPrimary
        }
        LedgeKitButtonType.Secondary -> when {
            !enabled -> cs.surfacePrimarySubtle
            isPressed -> cs.actionSecondaryHover
            else -> cs.actionSecondary
        }
        LedgeKitButtonType.Tertiary -> if (isPressed && enabled) cs.surfacePrimaryHover else Color.Transparent
        LedgeKitButtonType.Error -> if (!enabled) cs.actionPrimaryDisabled else cs.actionError
        LedgeKitButtonType.Warning -> if (!enabled) cs.actionPrimaryDisabled else cs.actionWarning
    }
    val containerColor by animateColorAsState(
        targetValue = targetContainer,
        animationSpec = LedgeKitMotion.stateTween(),
        label = "lkButtonBg"
    )

    val contentColor = when {
        !enabled -> cs.textDisabled
        type == LedgeKitButtonType.Primary -> CoreColors.Grayscale00
        type == LedgeKitButtonType.Error -> CoreColors.Grayscale00
        type == LedgeKitButtonType.Warning -> cs.textInverted
        else -> cs.textPrimary
    }

    val borderStroke = when (type) {
        LedgeKitButtonType.Secondary, LedgeKitButtonType.Tertiary ->
            BorderStroke(1.dp, if (enabled) cs.borderPrimary else cs.borderSecondary)
        else -> null
    }

    val textStyle = when (size) {
        LedgeKitButtonSize.Lg -> LedgeKitTextStyles.ButtonLg
        LedgeKitButtonSize.Md -> LedgeKitTextStyles.ButtonMd
        LedgeKitButtonSize.Sm -> LedgeKitTextStyles.ButtonSm
        LedgeKitButtonSize.Xsm -> LedgeKitTextStyles.ButtonXsm
    }

    val minHeight = when (size) {
        LedgeKitButtonSize.Lg -> LedgeKitSpacing.S600
        LedgeKitButtonSize.Md -> 44.dp
        LedgeKitButtonSize.Sm -> 44.dp
        LedgeKitButtonSize.Xsm -> 36.dp
    }

    Surface(
        modifier = modifier
            .defaultMinSize(minWidth = 44.dp, minHeight = minHeight)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(LedgeKitRadius.R12))
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        shape = RoundedCornerShape(LedgeKitRadius.R12),
        color = containerColor,
        border = borderStroke
    ) {
        Row(
            modifier = Modifier.padding(horizontal = LedgeKitSpacing.S100, vertical = LedgeKitSpacing.S75),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(LedgeKitSpacing.S75))
            }
            Text(
                text = text,
                style = textStyle,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Flat Design System Card:
 * - Zero background gradients, full-around 1dp Border/Primary stroke, Tailwind radius (default R16).
 */
@Composable
fun LedgeKitCard(
    modifier: Modifier = Modifier,
    radius: Dp = LedgeKitRadius.R16,
    containerColor: Color = LedgeKitDesign.colors.surfacePrimary,
    borderColor: Color = LedgeKitDesign.colors.borderPrimary,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(radius),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        content = content
    )
}

/**
 * Nested inner surface applying the exact nested radius formula:
 * innerRadius = snapToTailwindRadius(outerRadius - gap).
 */
@Composable
fun LedgeKitNestedTile(
    modifier: Modifier = Modifier,
    parentRadius: Dp = LedgeKitRadius.R16,
    parentGap: Dp = LedgeKitSpacing.S75,
    containerColor: Color = LedgeKitDesign.colors.surfaceSecondary,
    borderColor: Color = LedgeKitDesign.colors.borderPrimary,
    content: @Composable () -> Unit
) {
    val innerRadius = LedgeKitRadius.nested(parentRadius, parentGap)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(innerRadius),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        content = content
    )
}

/**
 * Hero Heading with the sole permitted gradient (left-to-right text gradient only):
 * Dark: #FFFFFF -> #9B9B9B, Light: #000000 -> #666666. Capped at 680dp width.
 */
@Composable
fun LedgeKitHeroTitle(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LedgeKitTextStyles.Heading4,
    textAlign: TextAlign = TextAlign.Start,
    maxLines: Int = 2
) {
    val cs = LedgeKitDesign.colors
    Text(
        text = text,
        modifier = modifier.widthIn(max = 680.dp),
        style = style.copy(
            brush = Brush.horizontalGradient(listOf(cs.heroGradientStart, cs.heroGradientEnd))
        ),
        textAlign = textAlign,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis
    )
}

/**
 * Flat progress bar animated with weighted cubic-bezier(0.22, 1, 0.36, 1) (500ms).
 */
@Composable
fun LedgeKitProgressBar(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    trackColor: Color = LedgeKitDesign.colors.surfaceSecondary,
    height: Dp = LedgeKitSpacing.S75
) {
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = LedgeKitMotion.layoutTween(),
        label = "lkProgress"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(LedgeKitRadius.Full))
            .background(trackColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animated)
                .fillMaxHeight()
                .clip(RoundedCornerShape(LedgeKitRadius.Full))
                .background(color)
        )
    }
}

/**
 * Monospace tabular monetary figure animated smoothly on EaseOutExpo (500ms).
 */
@Composable
fun LedgeKitAnimatedAmount(
    amount: Double,
    modifier: Modifier = Modifier,
    prefix: String = "",
    formatter: (Double) -> String = { formatINR(it) },
    color: Color = LedgeKitDesign.colors.textPrimary,
    style: TextStyle = LocalTextStyle.current,
    maxLines: Int = 1
) {
    val animated by animateFloatAsState(
        targetValue = amount.toFloat(),
        animationSpec = LedgeKitMotion.layoutTween(),
        label = "lkAnimatedAmount"
    )
    val displayValue = if (kotlin.math.abs(animated - amount.toFloat()) < 0.01f) amount else animated.toDouble()
    Text(
        text = "$prefix${formatter(displayValue)}",
        modifier = modifier,
        color = color,
        style = LedgeKitTextStyles.numeric(style),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis
    )
}

/**
 * Composed getting-started empty state (never a blank screen or plain 1-line text).
 */
@Composable
fun LedgeKitEmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val cs = LedgeKitDesign.colors
    LedgeKitCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(LedgeKitSpacing.S300),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(LedgeKitSpacing.S100)
        ) {
            LedgeKitNestedTile(
                parentRadius = LedgeKitRadius.R16,
                parentGap = LedgeKitSpacing.S75
            ) {
                Box(
                    modifier = Modifier.size(44.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = cs.iconSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Text(
                text = title,
                style = LedgeKitTextStyles.Title2,
                color = cs.textPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = description,
                style = LedgeKitTextStyles.Body6,
                color = cs.textTertiary,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 320.dp)
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(LedgeKitSpacing.S50))
                LedgeKitButton(
                    text = actionLabel,
                    onClick = onAction,
                    type = LedgeKitButtonType.Primary,
                    size = LedgeKitButtonSize.Sm
                )
            }
        }
    }
}

/**
 * One-shot entrance reveal animating only transform (translateY 24dp -> 0) and opacity (0 -> 1)
 * on cubic-bezier(0.22, 1, 0.36, 1) over 500ms.
 */
@Composable
fun LedgeKitScrollReveal(
    delayMillis: Int = 0,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = LedgeKitMotion.layoutTween(delayMillis = delayMillis),
        label = "lkRevealAlpha"
    )
    val offsetY by animateFloatAsState(
        targetValue = if (visible) 0f else 24f,
        animationSpec = LedgeKitMotion.layoutTween(delayMillis = delayMillis),
        label = "lkRevealOffset"
    )
    Box(
        modifier = modifier.graphicsLayer {
            this.alpha = alpha
            this.translationY = offsetY
        }
    ) {
        content()
    }
}

data class LedgeKitNavItem(
    val index: Int,
    val label: String,
    val icon: ImageVector
)

/**
 * Floating translucent navigation bar lifted off the bottom edge with full-around 1dp border,
 * R24 pill container, 44dp touch targets, and smooth 300ms EaseOutExpo active pill transition.
 */
@Composable
fun LedgeKitFloatingNavBar(
    items: List<LedgeKitNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onCenterAction: (() -> Unit)? = null,
    centerActionContentDescription: String = "Add Transaction"
) {
    val cs = LedgeKitDesign.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = LedgeKitSpacing.S200, vertical = LedgeKitSpacing.S100),
        contentAlignment = Alignment.Center
    ) {
        val navSurface = if (cs.isDark) CoreColors.Grayscale900 else CoreColors.Grayscale00
        val navBorder = if (cs.isDark) CoreColors.Grayscale800 else CoreColors.Grayscale100
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = navSurface.copy(alpha = 0.98f),
            border = BorderStroke(1.dp, navBorder),
            shadowElevation = 10.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = LedgeKitSpacing.S75, vertical = LedgeKitSpacing.S75),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val centerSplitIndex = items.size / 2
                items.forEachIndexed { listPos, item ->
                    if (onCenterAction != null && listPos == centerSplitIndex) {
                        val centerInteraction = remember { MutableInteractionSource() }
                        val centerPressed by centerInteraction.collectIsPressedAsState()
                        val centerScale by animateFloatAsState(
                            targetValue = if (centerPressed) 0.92f else 1f,
                            animationSpec = com.ledgekit.app.ui.theme.D3Springs.spec(com.ledgekit.app.ui.theme.D3SpringPreset.POP),
                            label = "lkNavCenterFabScale"
                        )
                        Surface(
                            shape = CircleShape,
                            color = cs.actionPrimary,
                            shadowElevation = 8.dp,
                            modifier = Modifier
                                .padding(horizontal = LedgeKitSpacing.S50)
                                .size(48.dp)
                                .graphicsLayer {
                                    scaleX = centerScale
                                    scaleY = centerScale
                                }
                                .semantics {
                                    this.role = Role.Button
                                    this.contentDescription = centerActionContentDescription
                                }
                                .clickable(
                                    interactionSource = centerInteraction,
                                    indication = null,
                                    onClick = onCenterAction
                                )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    tint = CoreColors.Grayscale00,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                    val selected = item.index == selectedIndex
                    val activePillBg = if (cs.isDark) CoreColors.Primary800 else CoreColors.Primary150
                    val activeTintColor = if (cs.isDark) CoreColors.Primary350 else CoreColors.Primary700
                    val pillColor by animateColorAsState(
                        targetValue = if (selected) activePillBg else Color.Transparent,
                        animationSpec = LedgeKitMotion.stateTween(),
                        label = "lkNavPill"
                    )
                    val tint by animateColorAsState(
                        targetValue = if (selected) activeTintColor else cs.textTertiary,
                        animationSpec = LedgeKitMotion.stateTween(),
                        label = "lkNavTint"
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.08f else 1f,
                        animationSpec = com.ledgekit.app.ui.theme.D3Springs.spec(com.ledgekit.app.ui.theme.D3SpringPreset.POP),
                        label = "lkNavIconScale"
                    )
                    val interaction = remember { MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    val scale by animateFloatAsState(
                        targetValue = if (pressed) 0.96f else 1f,
                        animationSpec = LedgeKitMotion.stateTween(),
                        label = "lkNavScale"
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 44.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                            .clip(RoundedCornerShape(999.dp))
                            .background(pillColor)
                            .semantics(mergeDescendants = true) {
                                this.selected = selected
                                this.role = Role.Tab
                            }
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                role = Role.Tab,
                                onClick = { onSelect(item.index) }
                            )
                            .padding(vertical = LedgeKitSpacing.S50, horizontal = LedgeKitSpacing.S25),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(LedgeKitSpacing.S25)
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = tint,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                }
                        )
                        Text(
                            text = item.label,
                            style = if (selected) LedgeKitTextStyles.Caption3 else LedgeKitTextStyles.Caption5,
                            color = tint,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
