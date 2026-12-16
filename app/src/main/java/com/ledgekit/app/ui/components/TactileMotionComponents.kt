package com.ledgekit.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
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
import kotlin.math.roundToInt

/**
 * Tactile Velocity visual palette tokens (Light-first with cohesive Dark counterparts).
 * Inspired by tactile sky-blue velocity heroes, lime-green schedule headers,
 * chunked segmented meters, and floating pastel-tagged cards.
 */
object TactileVelocityTokens {
    // Sky-Blue Velocity Hero (Home)
    @Composable
    fun skyHeroBrush(): Brush {
        val isDark = LedgeKitDesign.colors.isDark
        return if (isDark) {
            Brush.verticalGradient(
                colors = listOf(Color(0xFF16325B), Color(0xFF16253E), Color(0xFF181D27))
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(Color(0xFF9AC5FF), Color(0xFFD4E6FF), Color(0xFFEEF6FF))
            )
        }
    }

    @Composable
    fun skyHeroBorder(): Color =
        if (LedgeKitDesign.colors.isDark) Color(0xFF284673) else Color(0xFFC5DCFF)

    @Composable
    fun skyHeroInk(): Color =
        if (LedgeKitDesign.colors.isDark) Color(0xFFF8FAFC) else Color(0xFF0F294A)

    @Composable
    fun skyHeroMutedInk(): Color =
        if (LedgeKitDesign.colors.isDark) Color(0xFFB4C9E8) else Color(0xFF284B78)

    @Composable
    fun skyInnerCardBg(): Color =
        if (LedgeKitDesign.colors.isDark) Color(0xFF1E293B).copy(alpha = 0.88f) else Color.White.copy(alpha = 0.90f)

    val royalBlueCta: Color = Color(0xFF1D63ED)

    // Lime-Green Schedule Hero (Activity / Calendar)
    @Composable
    fun limeHeroBrush(): Brush {
        val isDark = LedgeKitDesign.colors.isDark
        return if (isDark) {
            Brush.verticalGradient(
                colors = listOf(Color(0xFF284011), Color(0xFF1D2E0D))
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(Color(0xFFC4F567), Color(0xFFB1EE52))
            )
        }
    }

    @Composable
    fun limeHeroBorder(): Color =
        if (LedgeKitDesign.colors.isDark) Color(0xFF3E631B) else Color(0xFFA0E040)

    @Composable
    fun limeHeroInk(): Color =
        if (LedgeKitDesign.colors.isDark) Color(0xFFECFCCB) else Color(0xFF1A2E05)

    @Composable
    fun limeHeroSubInk(): Color =
        if (LedgeKitDesign.colors.isDark) Color(0xFFBEF264) else Color(0xFF365314)

    @Composable
    fun limeActiveDayBg(): Color =
        if (LedgeKitDesign.colors.isDark) Color(0xFF84CC16) else Color(0xFF2D5016)

    @Composable
    fun limeActiveDayText(): Color =
        if (LedgeKitDesign.colors.isDark) Color(0xFF102004) else Color.White

    @Composable
    fun limeMeterFilled(): Color =
        if (LedgeKitDesign.colors.isDark) Color(0xFFA3E635) else Color(0xFF3F6212)

    @Composable
    fun limeMeterTrack(): Color =
        if (LedgeKitDesign.colors.isDark) Color(0xFF3F6212).copy(alpha = 0.45f) else Color(0xFFECFCCB).copy(alpha = 0.72f)

    @Composable
    fun limeFloatingStripBg(): Color =
        if (LedgeKitDesign.colors.isDark) Color(0xFF141D0B).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.94f)

    // Soft pastel tag colors for transaction / category pills
    @Composable
    fun pastelBlueBg(): Color = if (LedgeKitDesign.colors.isDark) Color(0xFF1E3A5F) else Color(0xFFE0EDFF)
    @Composable
    fun pastelBlueText(): Color = if (LedgeKitDesign.colors.isDark) Color(0xFF93C5FD) else Color(0xFF1D4ED8)

    @Composable
    fun pastelGreenBg(): Color = if (LedgeKitDesign.colors.isDark) Color(0xFF143A24) else Color(0xFFDCFCE7)
    @Composable
    fun pastelGreenText(): Color = if (LedgeKitDesign.colors.isDark) Color(0xFF86EFAC) else Color(0xFF15803D)

    @Composable
    fun pastelAmberBg(): Color = if (LedgeKitDesign.colors.isDark) Color(0xFF3F2E12) else Color(0xFFFEF3C7)
    @Composable
    fun pastelAmberText(): Color = if (LedgeKitDesign.colors.isDark) Color(0xFFFCD34D) else Color(0xFFB45309)

    @Composable
    fun pastelRoseBg(): Color = if (LedgeKitDesign.colors.isDark) Color(0xFF3E1929) else Color(0xFFFCE7F3)
    @Composable
    fun pastelRoseText(): Color = if (LedgeKitDesign.colors.isDark) Color(0xFFF9A8D4) else Color(0xFFBE185D)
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
    trackColor: Color = Color.White.copy(alpha = 0.78f),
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
 * Tactile 14-block rounded-square capacity/intensity meter (Lime Schedule footer).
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
    containerColor: Color = Color.White.copy(alpha = 0.92f),
    contentColor: Color = Color(0xFF0F294A),
    borderColor: Color? = null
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
 * Spring-animated circular progress ring with tabular percentage label,
 * modeled on crisp Vesper-style completion rings.
 */
@Composable
fun TactileCircularProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    strokeWidth: Dp = 6.dp,
    activeColor: Color = TactileVelocityTokens.royalBlueCta,
    trackColor: Color = Color.White.copy(alpha = 0.55f),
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
    filledColor: Color = TactileVelocityTokens.limeMeterFilled(),
    emptyBorderColor: Color = TactileVelocityTokens.limeHeroSubInk().copy(alpha = 0.45f),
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
 * Staggered spring-animated horizontal breakdown bar (e.g. category or team share).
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
