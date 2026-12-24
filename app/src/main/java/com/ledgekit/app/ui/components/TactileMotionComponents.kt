package com.ledgekit.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.ui.theme.D3SpringPreset
import com.ledgekit.app.ui.theme.D3Springs
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Tactile Pearl-White & Indigo-Blue Bento Design System Tokens.
 * Inspired by clean porcelain surfaces (#F7F8FC), soft lavender-blue hairline borders (#DCE3FA),
 * subtle pearl hero gradients (#FFFFFF -> #F1F4FF), and vibrant Indigo-Blue (#4F6EF7)
 * reserved for gauges, dot matrices, progress rings, and primary CTAs.
 */
object TactileVelocityTokens {
    val royalBlueCta: Color = CoreColors.Primary500
    val indigoAccentEnd: Color = CoreColors.Primary600

    // Pearl-White & Soft Lavender-Blue Hero Card mapped to semantic LedgeKitDesign surfaces
    @Composable
    fun skyHeroBrush(): Brush {
        val cs = LedgeKitDesign.colors
        return if (cs.isDark) {
            Brush.verticalGradient(
                colors = listOf(cs.surfaceSecondary, cs.surfacePrimary)
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(cs.surfacePrimary, CoreColors.Primary50)
            )
        }
    }

    @Composable
    fun skyHeroBorder(): Color = LedgeKitDesign.colors.borderPrimary

    @Composable
    fun skyHeroInk(): Color = LedgeKitDesign.colors.textPrimary

    @Composable
    fun skyHeroMutedInk(): Color = LedgeKitDesign.colors.textSecondary

    @Composable
    fun royalFrostedPillBg(): Color {
        val cs = LedgeKitDesign.colors
        return if (cs.isDark) cs.actionPrimary.copy(alpha = 0.20f) else CoreColors.Primary50
    }

    @Composable
    fun royalFrostedPillBorder(): Color {
        val cs = LedgeKitDesign.colors
        return if (cs.isDark) cs.actionPrimary.copy(alpha = 0.40f) else CoreColors.Primary150
    }

    @Composable
    fun softIceBlueBg(): Color {
        val cs = LedgeKitDesign.colors
        return if (cs.isDark) cs.actionPrimary.copy(alpha = 0.22f) else CoreColors.Primary50
    }

    @Composable
    fun softIceBlueInk(): Color =
        if (LedgeKitDesign.colors.isDark) CoreColors.Primary200 else CoreColors.Primary700

    @Composable
    fun skyInnerCardBg(): Color =
        if (LedgeKitDesign.colors.isDark) LedgeKitDesign.colors.surfaceSecondary else LedgeKitDesign.colors.surfacePrimary

    // Unified Pearl-White Hero for Calendar, Recurring Bills & More Summary
    @Composable
    fun limeHeroBrush(): Brush = skyHeroBrush()

    @Composable
    fun limeHeroBorder(): Color = skyHeroBorder()

    @Composable
    fun limeHeroInk(): Color = skyHeroInk()

    @Composable
    fun limeHeroSubInk(): Color = skyHeroMutedInk()

    @Composable
    fun limeActiveDayBg(): Color = royalBlueCta

    @Composable
    fun limeActiveDayText(): Color = CoreColors.Grayscale00

    @Composable
    fun limeMeterFilled(): Color = royalBlueCta

    @Composable
    fun limeMeterTrack(): Color = LedgeKitDesign.colors.surfaceSecondarySubtle

    @Composable
    fun limeFloatingStripBg(): Color = skyInnerCardBg()

    // Soft pastel tag colors for transaction / category pills
    @Composable
    fun pastelBlueBg(): Color = softIceBlueBg()
    @Composable
    fun pastelBlueText(): Color = softIceBlueInk()

    @Composable
    fun pastelGreenBg(): Color = LedgeKitDesign.colors.surfaceSuccessSubtle
    @Composable
    fun pastelGreenText(): Color = LedgeKitDesign.colors.textSuccess

    @Composable
    fun pastelAmberBg(): Color = LedgeKitDesign.colors.surfaceWarningSubtle
    @Composable
    fun pastelAmberText(): Color = LedgeKitDesign.colors.textWarning

    @Composable
    fun pastelRoseBg(): Color = LedgeKitDesign.colors.surfaceErrorSubtle
    @Composable
    fun pastelRoseText(): Color = LedgeKitDesign.colors.textError
}

/**
 * Soft indigo-tinted pill badge for Pearl-White hero cards.
 */
@Composable
fun TactileFrostedPill(
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = TactileVelocityTokens.royalFrostedPillBg(),
        border = BorderStroke(0.8.dp, TactileVelocityTokens.royalFrostedPillBorder()),
        modifier = modifier
    ) {
        Text(
            text = text,
            color = TactileVelocityTokens.softIceBlueInk(),
            fontSize = LedgeKitTextStyles.Micro.fontSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

/**
 * Clean 180-degree Indigo-Blue semi-circular arc gauge with a floating white thumb dot
 * and tabular center metric (inspired by On-time delivery & Screen-time arc gauges).
 */
@Composable
fun TactileSemiCircularArcGauge(
    progress: Float,
    centerValue: String,
    centerLabel: String,
    modifier: Modifier = Modifier,
    targetPillText: String? = null,
    arcColor: Color = TactileVelocityTokens.royalBlueCta,
    trackColor: Color = TactileVelocityTokens.limeMeterTrack()
) {
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { revealed = true }
    val animatedProgress by animateFloatAsState(
        targetValue = if (revealed) progress.coerceIn(0f, 1f) else 0f,
        animationSpec = D3Springs.spec(D3SpringPreset.SETTLE),
        label = "semiArcGauge"
    )
    val cs = LedgeKitDesign.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "$centerValue, $centerLabel"
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (targetPillText != null) {
            TactileFrostedPill(text = targetPillText, modifier = Modifier.padding(bottom = 6.dp))
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(128.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Canvas(
                modifier = Modifier
                    .width(216.dp)
                    .height(114.dp)
            ) {
                val strokePx = 14.dp.toPx()
                val arcDiameter = size.width - strokePx
                val topLeft = Offset(strokePx / 2f, strokePx / 2f)
                val arcSize = Size(arcDiameter, arcDiameter)

                drawArc(
                    color = trackColor,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
                if (animatedProgress > 0.005f) {
                    drawArc(
                        brush = Brush.horizontalGradient(
                            colors = listOf(CoreColors.Primary350, arcColor)
                        ),
                        startAngle = 180f,
                        sweepAngle = 180f * animatedProgress,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
                val angleRad = PI + (PI * animatedProgress)
                val radius = arcDiameter / 2f
                val centerX = size.width / 2f
                val centerY = strokePx / 2f + radius
                val thumbX = centerX + (radius * cos(angleRad)).toFloat()
                val thumbY = centerY + (radius * sin(angleRad)).toFloat()
                drawCircle(
                    color = CoreColors.Grayscale00,
                    radius = 9.dp.toPx(),
                    center = Offset(thumbX, thumbY)
                )
                drawCircle(
                    color = arcColor,
                    radius = 4.dp.toPx(),
                    center = Offset(thumbX, thumbY)
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                Text(
                    text = centerValue,
                    color = cs.textPrimary,
                    fontSize = LedgeKitTextStyles.Heading5.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    style = LedgeKitTextStyles.Heading4.copy(fontFeatureSettings = "tnum")
                )
                Text(
                    text = centerLabel,
                    color = cs.textSecondary,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

/**
 * Tactile 2-row dot-matrix progress bar with animated indigo-blue filled dots.
 */
@Composable
fun TactileDotMatrixProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    columns: Int = 20,
    rows: Int = 2,
    activeColor: Color = TactileVelocityTokens.royalBlueCta,
    trackColor: Color = TactileVelocityTokens.limeMeterTrack()
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = D3Springs.spec(D3SpringPreset.SETTLE),
        label = "dotMatrixProgress"
    )
    val filledCols = (animatedProgress * columns).roundToInt().coerceIn(0, columns)
    val pctValue = (progress.coerceIn(0f, 1f) * 100f).roundToInt()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "$pctValue percent progress"
            },
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        for (r in 0 until rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                for (c in 0 until columns) {
                    val isFilled = c < filledCols
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(if (isFilled) activeColor else trackColor)
                    )
                }
            }
        }
    }
}

/**
 * Clean 2x2 Bento Metric Tile with rounded-square tinted icon badge, tabular figure, and delta pill.
 */
@Composable
fun TactileBentoMetricTile(
    title: String,
    value: String,
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    modifier: Modifier = Modifier,
    deltaBadge: String? = null,
    deltaBg: Color = TactileVelocityTokens.pastelBlueBg(),
    deltaInk: Color = TactileVelocityTokens.pastelBlueText(),
    onClick: (() -> Unit)? = null
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, TactileVelocityTokens.skyHeroBorder()),
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(iconBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (deltaBadge != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = deltaBg
                    ) {
                        Text(
                            text = deltaBadge,
                            color = deltaInk,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    color = cs.textSecondary,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = value,
                    color = cs.textPrimary,
                    fontSize = LedgeKitTextStyles.Title2.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    style = LedgeKitTextStyles.Title1.copy(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Solid Indigo-Blue active / crisp white-bordered inactive filter pill chip with spring press
 * and merged TalkBack selected state.
 */
@Composable
fun TactileFilterPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = LedgeKitDesign.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = D3Springs.spec(D3SpringPreset.POP),
        label = "filterPillScale"
    )
    val bg by animateColorAsState(
        targetValue = if (selected) TactileVelocityTokens.royalBlueCta else cs.surfacePrimary,
        animationSpec = D3Springs.spec(D3SpringPreset.FADE),
        label = "filterPillBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) CoreColors.Grayscale00 else cs.textSecondary,
        animationSpec = D3Springs.spec(D3SpringPreset.FADE),
        label = "filterPillFg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) TactileVelocityTokens.royalBlueCta else cs.borderPrimary,
        animationSpec = D3Springs.spec(D3SpringPreset.FADE),
        label = "filterPillBorder"
    )

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics(mergeDescendants = true) {
                this.selected = selected
                this.role = Role.Tab
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = LedgeKitTextStyles.Caption5.fontSize,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
        )
    }
}

/**
 * Tactile spring-tilting selectable card with animated Indigo-Blue border and checkmark badge.
 */
@Composable
fun TactileSelectableTiltCard(
    selected: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    tiltDegrees: Float = -1.6f,
    content: @Composable BoxScope.() -> Unit
) {
    val cs = LedgeKitDesign.colors
    val rotation by animateFloatAsState(
        targetValue = if (selected) tiltDegrees else 0f,
        animationSpec = D3Springs.spec(D3SpringPreset.POP),
        label = "tiltCardRotation"
    )
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.015f else 1f,
        animationSpec = D3Springs.spec(D3SpringPreset.POP),
        label = "tiltCardScale"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) TactileVelocityTokens.royalBlueCta else cs.borderPrimary,
        animationSpec = D3Springs.spec(D3SpringPreset.FADE),
        label = "tiltCardBorder"
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(if (selected) 1.6.dp else 1.dp, borderColor),
        shadowElevation = if (selected) 4.dp else 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                rotationZ = rotation
                scaleX = scale
                scaleY = scale
            }
            .semantics(mergeDescendants = true) {
                this.selected = selected
                this.role = Role.Checkbox
                stateDescription = if (selected) "Selected" else "Not selected"
            }
            .clickable(onClick = onToggle)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            content()
            AnimatedVisibility(
                visible = selected,
                enter = scaleIn(D3Springs.spec(D3SpringPreset.POP)) + fadeIn(),
                exit = scaleOut(D3Springs.spec(D3SpringPreset.FOLLOW)) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(TactileVelocityTokens.royalBlueCta),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Selected",
                        tint = CoreColors.Grayscale00,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

/**
 * Live Selection Dock that displays selected count/summary and morphs the CTA pill
 * from neutral -> soft ice-blue (ready) -> Indigo-Blue active.
 */
@Composable
fun TactileSelectionDock(
    selectedCount: Int,
    title: String,
    subtitle: String,
    ctaLabel: String,
    onCtaClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = LedgeKitDesign.colors
    val isReady = selectedCount > 0
    val ctaBg by animateColorAsState(
        targetValue = if (isReady) TactileVelocityTokens.softIceBlueBg() else cs.surfaceSecondary,
        animationSpec = D3Springs.spec(D3SpringPreset.FADE),
        label = "selectionDockCtaBg"
    )
    val ctaFg by animateColorAsState(
        targetValue = if (isReady) TactileVelocityTokens.softIceBlueInk() else cs.textTertiary,
        animationSpec = D3Springs.spec(D3SpringPreset.FADE),
        label = "selectionDockCtaFg"
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, if (isReady) TactileVelocityTokens.royalBlueCta.copy(alpha = 0.35f) else cs.borderPrimary),
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(D3Springs.spec(D3SpringPreset.SETTLE))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                AnimatedVisibility(
                    visible = isReady,
                    enter = scaleIn(D3Springs.spec(D3SpringPreset.POP)) + fadeIn(),
                    exit = scaleOut(D3Springs.spec(D3SpringPreset.FOLLOW)) + fadeOut()
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(TactileVelocityTokens.royalBlueCta),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Ready",
                            tint = CoreColors.Grayscale00,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = ctaBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = isReady, onClick = onCtaClick)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = ctaLabel,
                        color = ctaFg,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (isReady) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = ctaFg,
                            modifier = Modifier
                                .padding(start = 6.dp)
                                .size(15.dp)
                        )
                    }
                }
            }
        }
    }
}
