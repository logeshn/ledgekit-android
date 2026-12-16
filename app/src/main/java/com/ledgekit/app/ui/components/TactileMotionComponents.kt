package com.ledgekit.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.ui.theme.D3SpringPreset
import com.ledgekit.app.ui.theme.D3Springs
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import kotlinx.coroutines.delay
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
    val royalBlueCta: Color = Color(0xFF4F6EF7)
    val indigoAccentEnd: Color = Color(0xFF2563EB)

    // Pearl-White & Soft Lavender-Blue Hero Card (Light: #FFFFFF -> #F1F5FF, Dark: #171D2B -> #111622)
    @Composable
    fun skyHeroBrush(): Brush {
        val isDark = LedgeKitDesign.colors.isDark
        return if (isDark) {
            Brush.verticalGradient(
                colors = listOf(Color(0xFF1A2234), Color(0xFF141A28))
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(Color(0xFFFFFFFF), Color(0xFFF3F6FF))
            )
        }
    }

    @Composable
    fun skyHeroBorder(): Color =
        if (LedgeKitDesign.colors.isDark) Color(0xFF2A3650) else Color(0xFFDCE3F9)

    @Composable
    fun skyHeroInk(): Color =
        if (LedgeKitDesign.colors.isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)

    @Composable
    fun skyHeroMutedInk(): Color =
        if (LedgeKitDesign.colors.isDark) Color(0xFF94A3B8) else Color(0xFF64748B)

    @Composable
    fun royalFrostedPillBg(): Color =
        if (LedgeKitDesign.colors.isDark) Color(0xFF25324D) else Color(0xFFEEF2FF)

    @Composable
    fun royalFrostedPillBorder(): Color =
        if (LedgeKitDesign.colors.isDark) Color(0xFF3B4E75) else Color(0xFFD4DDFB)

    @Composable
    fun softIceBlueBg(): Color =
        if (LedgeKitDesign.colors.isDark) Color(0xFF1E3A5F) else Color(0xFFEEF2FF)

    @Composable
    fun softIceBlueInk(): Color =
        if (LedgeKitDesign.colors.isDark) Color(0xFF93C5FD) else Color(0xFF3B5BDB)

    @Composable
    fun skyInnerCardBg(): Color =
        if (LedgeKitDesign.colors.isDark) Color(0xFF1E273B) else Color(0xFFFFFFFF)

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
    fun limeActiveDayText(): Color = Color.White

    @Composable
    fun limeMeterFilled(): Color = royalBlueCta

    @Composable
    fun limeMeterTrack(): Color =
        if (LedgeKitDesign.colors.isDark) Color(0xFF2A3650) else Color(0xFFE2E8F0)

    @Composable
    fun limeFloatingStripBg(): Color = skyInnerCardBg()

    // Soft pastel tag colors for transaction / category pills
    @Composable
    fun pastelBlueBg(): Color = if (LedgeKitDesign.colors.isDark) Color(0xFF1E3A5F) else Color(0xFFEEF2FF)
    @Composable
    fun pastelBlueText(): Color = if (LedgeKitDesign.colors.isDark) Color(0xFF93C5FD) else Color(0xFF3B5BDB)

    @Composable
    fun pastelGreenBg(): Color = if (LedgeKitDesign.colors.isDark) Color(0xFF143A24) else Color(0xFFDCFCE7)
    @Composable
    fun pastelGreenText(): Color = if (LedgeKitDesign.colors.isDark) Color(0xFF86EFAC) else Color(0xFF15803D)

    @Composable
    fun pastelAmberBg(): Color = if (LedgeKitDesign.colors.isDark) Color(0xFF3F2E12) else Color(0xFFFEF3C7)
    @Composable
    fun pastelAmberText(): Color = if (LedgeKitDesign.colors.isDark) Color(0xFFFCD34D) else Color(0xFFB45309)

    @Composable
    fun pastelRoseBg(): Color = if (LedgeKitDesign.colors.isDark) Color(0xFF3E1929) else Color(0xFFFEE2E2)
    @Composable
    fun pastelRoseText(): Color = if (LedgeKitDesign.colors.isDark) Color(0xFFF9A8D4) else Color(0xFFB91C1C)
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
            fontSize = 11.sp,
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
                            colors = listOf(Color(0xFF818CF8), arcColor)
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
                    color = Color.White,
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
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    style = LedgeKitTextStyles.Heading4.copy(fontFeatureSettings = "tnum")
                )
                Text(
                    text = centerLabel,
                    color = cs.textSecondary,
                    fontSize = 11.5.sp,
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
        shape = RoundedCornerShape(20.dp),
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
                        .clip(RoundedCornerShape(10.dp))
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
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    color = cs.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = value,
                    color = cs.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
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
        targetValue = if (selected) Color.White else cs.textSecondary,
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
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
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
        shape = RoundedCornerShape(18.dp),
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
                        tint = Color.White,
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
        shape = RoundedCornerShape(20.dp),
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
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        color = cs.textSecondary,
                        fontSize = 12.sp,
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
                            tint = Color.White,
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
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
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

enum class TactileTimelineStepState { COMPLETED, ACTIVE, PENDING }

data class TactileTimelineStep(
    val title: String,
    val subtitle: String,
    val state: TactileTimelineStepState
)

/**
 * Animated vertical status timeline with staggered checkmark badges, animated indigo-blue rails,
 * and a pulsing active indicator.
 */
@Composable
fun TactileVerticalStatusTimeline(
    steps: List<TactileTimelineStep>,
    modifier: Modifier = Modifier
) {
    val cs = LedgeKitDesign.colors
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(steps.size) { revealed = true }
    val pulseTransition = rememberInfiniteTransition(label = "timelinePulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "timelinePulseAlpha"
    )

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, TactileVelocityTokens.skyHeroBorder()),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            steps.forEachIndexed { idx, step ->
                val isLast = idx == steps.lastIndex
                val dotScale by animateFloatAsState(
                    targetValue = if (revealed) 1f else 0.7f,
                    animationSpec = D3Springs.spec(D3SpringPreset.POP),
                    label = "timelineDot_$idx"
                )
                val stepStateLabel = when (step.state) {
                    TactileTimelineStepState.COMPLETED -> "Completed"
                    TactileTimelineStepState.ACTIVE -> "In progress"
                    TactileTimelineStepState.PENDING -> "Pending"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics(mergeDescendants = true) {
                            contentDescription = "${step.title}, ${step.subtitle}, $stepStateLabel"
                        },
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(22.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer {
                                    scaleX = dotScale
                                    scaleY = dotScale
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            when (step.state) {
                                TactileTimelineStepState.COMPLETED -> {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(TactileVelocityTokens.royalBlueCta),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                                TactileTimelineStepState.ACTIVE -> {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(TactileVelocityTokens.royalBlueCta.copy(alpha = pulseAlpha)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(TactileVelocityTokens.royalBlueCta)
                                        )
                                    }
                                }
                                TactileTimelineStepState.PENDING -> {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .border(1.5.dp, cs.borderSecondary, CircleShape)
                                    )
                                }
                            }
                        }
                        if (!isLast) {
                            val railColor = if (step.state == TactileTimelineStepState.COMPLETED) {
                                TactileVelocityTokens.royalBlueCta
                            } else {
                                cs.borderPrimary
                            }
                            Box(
                                modifier = Modifier
                                    .padding(vertical = 3.dp)
                                    .width(2.dp)
                                    .height(24.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(railColor)
                            )
                        }
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(bottom = if (isLast) 0.dp else 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = step.title,
                            color = cs.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = step.subtitle,
                            color = cs.textSecondary,
                            fontSize = 11.5.sp
                        )
                    }
                }
            }
        }
    }
}

/**
 * Tactile 6-segment rounded pill progress bar with spring-animated fill.
 */
@Composable
fun TactileChunkedProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    segments: Int = 6,
    activeColor: Color = TactileVelocityTokens.royalBlueCta,
    trackColor: Color = TactileVelocityTokens.limeMeterTrack(),
    height: Dp = 8.dp
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = D3Springs.spec(D3SpringPreset.SETTLE),
        label = "tactileChunkedProgress"
    )
    val pctValue = (progress.coerceIn(0f, 1f) * 100f).roundToInt()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "$pctValue percent progress"
            },
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        val segSpan = 1f / segments.coerceAtLeast(1)
        for (i in 0 until segments) {
            val segFill = ((animatedProgress - i * segSpan) / segSpan).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(height)
                    .clip(RoundedCornerShape(999.dp))
                    .background(trackColor)
            ) {
                if (segFill > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(segFill)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(999.dp))
                            .background(activeColor)
                    )
                }
            }
        }
    }
}

/**
 * Tactile 14-block rounded-square capacity/intensity meter.
 */
@Composable
fun TactileChunkedSquareMeter(
    fillFraction: Float,
    modifier: Modifier = Modifier,
    blocks: Int = 14,
    filledColor: Color = TactileVelocityTokens.limeMeterFilled(),
    emptyColor: Color = TactileVelocityTokens.limeMeterTrack(),
    blockSize: Dp = 9.dp
) {
    val animatedFill by animateFloatAsState(
        targetValue = fillFraction.coerceIn(0f, 1f),
        animationSpec = D3Springs.spec(D3SpringPreset.SETTLE),
        label = "tactileSquareMeter"
    )
    val filledCount = (animatedFill * blocks).toInt().coerceIn(0, blocks)
    val meterPct = (fillFraction.coerceIn(0f, 1f) * 100f).roundToInt()
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "$meterPct percent intensity"
        },
        horizontalArrangement = Arrangement.spacedBy(3.5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until blocks) {
            val color by animateColorAsState(
                targetValue = if (i < filledCount) filledColor else emptyColor,
                animationSpec = D3Springs.spec(D3SpringPreset.FADE),
                label = "squareMeterBlock_$i"
            )
            Box(
                modifier = Modifier
                    .size(blockSize)
                    .clip(RoundedCornerShape(3.dp))
                    .background(color)
            )
        }
    }
}

/**
 * Tactile pill counter badge (e.g. "16 days left", "5 of 6").
 */
@Composable
fun TactileFloatingPillBadge(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = TactileVelocityTokens.royalFrostedPillBg(),
    contentColor: Color = TactileVelocityTokens.softIceBlueInk(),
    borderColor: Color? = TactileVelocityTokens.royalFrostedPillBorder()
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        border = borderColor?.let { BorderStroke(0.8.dp, it) },
        modifier = modifier
    ) {
        Text(
            text = text,
            color = contentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

/**
 * Spring-animated circular progress ring with tabular percentage label.
 */
@Composable
fun TactileCircularProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    strokeWidth: Dp = 6.dp,
    activeColor: Color = TactileVelocityTokens.royalBlueCta,
    trackColor: Color = TactileVelocityTokens.limeMeterTrack(),
    labelColor: Color = TactileVelocityTokens.skyHeroInk(),
    labelOverride: String? = null
) {
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { revealed = true }
    val target = if (revealed) progress.coerceIn(0f, 1f) else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = target,
        animationSpec = D3Springs.spec(D3SpringPreset.SETTLE),
        label = "tactileRingProgress"
    )
    val animatedColor by animateColorAsState(
        targetValue = activeColor,
        animationSpec = D3Springs.spec(D3SpringPreset.FADE),
        label = "tactileRingColor"
    )
    val pctInt = (animatedProgress * 100f).roundToInt()

    val ringA11yLabel = labelOverride ?: "$pctInt percent"
    Box(
        modifier = modifier
            .size(size)
            .semantics(mergeDescendants = true) {
                contentDescription = ringA11yLabel
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            if (animatedProgress > 0.005f) {
                drawArc(
                    color = animatedColor,
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
        Text(
            text = labelOverride ?: "$pctInt%",
            color = labelColor,
            fontSize = if (size >= 60.dp) 15.sp else 12.sp,
            fontWeight = FontWeight.ExtraBold,
            style = LedgeKitTextStyles.Caption3.copy(fontFeatureSettings = "tnum"),
            maxLines = 1
        )
    }
}

/**
 * Segmented status dot row (e.g. 4 of 6 on-track) with staggered spring pop-in
 * and crisp outlined dots for remaining/unfilled items.
 */
@Composable
fun TactileSegmentedDotRow(
    filledCount: Int,
    totalCount: Int,
    modifier: Modifier = Modifier,
    maxDots: Int = 10,
    filledColor: Color = TactileVelocityTokens.royalBlueCta,
    emptyBorderColor: Color = TactileVelocityTokens.skyHeroMutedInk().copy(alpha = 0.45f),
    dotSize: Dp = 10.dp
) {
    val safeTotal = totalCount.coerceIn(1, maxDots)
    val safeFilled = filledCount.coerceIn(0, safeTotal)
    var revealed by remember(safeTotal, safeFilled) { mutableStateOf(false) }
    LaunchedEffect(safeTotal, safeFilled) {
        revealed = false
        delay(40L)
        revealed = true
    }

    Row(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "$safeFilled of $safeTotal"
        },
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until safeTotal) {
            val isFilled = i < safeFilled
            val dotScale by animateFloatAsState(
                targetValue = if (revealed) 1f else 0.65f,
                animationSpec = D3Springs.spec(D3SpringPreset.POP),
                label = "dotScale_$i"
            )
            val dotBg by animateColorAsState(
                targetValue = if (isFilled && revealed) filledColor else Color.Transparent,
                animationSpec = D3Springs.spec(D3SpringPreset.FADE),
                label = "dotBg_$i"
            )
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .graphicsLayer {
                        scaleX = dotScale
                        scaleY = dotScale
                    }
                    .clip(CircleShape)
                    .background(dotBg)
                    .then(
                        if (!isFilled) {
                            Modifier.border(1.3.dp, emptyBorderColor, CircleShape)
                        } else {
                            Modifier
                        }
                    )
            )
        }
    }
}

/**
 * Staggered spring-animated horizontal breakdown bar (e.g. category or platform share).
 */
@Composable
fun TactileAnimatedBreakdownBar(
    label: String,
    valueText: String,
    fraction: Float,
    barColor: Color,
    modifier: Modifier = Modifier,
    staggerIndex: Int = 0,
    trackColor: Color = LedgeKitDesign.colors.surfaceSecondary
) {
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (staggerIndex > 0) delay(staggerIndex * 45L)
        started = true
    }
    val animatedFraction by animateFloatAsState(
        targetValue = if (started) fraction.coerceIn(0.03f, 1f) else 0f,
        animationSpec = D3Springs.spec(D3SpringPreset.SETTLE),
        label = "breakdownBar_$staggerIndex"
    )
    val cs = LedgeKitDesign.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "$label, $valueText"
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = label,
            color = cs.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(0.36f)
        )
        Box(
            modifier = Modifier
                .weight(0.42f)
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(trackColor)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedFraction)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(barColor)
            )
        }
        Text(
            text = valueText,
            color = cs.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            style = LedgeKitTextStyles.Caption3.copy(fontFeatureSettings = "tnum"),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(0.22f)
        )
    }
}

/**
 * Expandable accordion card with spring-rotated chevron and smooth vertical reveal.
 */
@Composable
fun TactileExpandableAccordionCard(
    title: String,
    countLabel: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val cs = LedgeKitDesign.colors
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = D3Springs.spec(D3SpringPreset.FOLLOW),
        label = "accordionChevron"
    )
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        stateDescription = if (expanded) "Expanded" else "Collapsed"
                    }
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 14.dp, vertical = 13.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = cs.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = countLabel,
                        color = cs.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = LedgeKitTextStyles.Caption4.copy(fontFeatureSettings = "tnum")
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                        tint = cs.textTertiary,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer { rotationZ = chevronRotation }
                    )
                }
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(D3Springs.spec(D3SpringPreset.SETTLE)) + fadeIn(D3Springs.spec(D3SpringPreset.FADE)),
                exit = shrinkVertically(D3Springs.spec(D3SpringPreset.FOLLOW)) + fadeOut(D3Springs.spec(D3SpringPreset.FADE))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = content
                )
            }
        }
    }
}
