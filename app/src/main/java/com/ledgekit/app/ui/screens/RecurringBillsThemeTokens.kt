package com.ledgekit.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.BillTag
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign

@Immutable
internal data class RecurringBillsPalette(
    val bgPage: Color,
    val bgCard: Color,
    val royalBlue: Color,
    val royalBlueDark: Color,
    val royalBlueTint: Color,
    val pillBg: Color,
    val trackBg: Color,
    val guideTrackBg: Color,
    val inkPrimary: Color,
    val inkMuted: Color,
    val inkSubtle: Color,
    val borderInput: Color,
    val divider: Color,
    val switchOffTrack: Color,
    val heroTrack: Color,
    val barInterest: Color,
    val dangerBg: Color,
    val dangerFg: Color,
    val dangerBorder: Color,
    val warnBg: Color,
    val warnFg: Color,
    val okBg: Color,
    val okFg: Color,
    val dragHandle: Color,
    val toastBg: Color,
    val toastFg: Color,
    val selectedDarkPillBg: Color,
    val selectedDarkPillFg: Color
)

@Composable
internal fun rememberRecurringBillsPalette(): RecurringBillsPalette {
    val cs = LedgeKitDesign.colors
    return remember(cs) {
        RecurringBillsPalette(
            bgPage = cs.background,
            bgCard = cs.surfacePrimary,
            royalBlue = cs.actionPrimary,
            royalBlueDark = if (cs.isDark) CoreColors.Primary200 else CoreColors.Primary700,
            royalBlueTint = cs.actionPrimary.copy(alpha = if (cs.isDark) 0.24f else 0.14f),
            pillBg = cs.surfaceSecondary,
            trackBg = cs.surfaceSecondarySubtle,
            guideTrackBg = cs.surfaceSecondary,
            inkPrimary = cs.textPrimary,
            inkMuted = cs.textSecondary,
            inkSubtle = cs.textTertiary,
            borderInput = cs.borderPrimary,
            divider = cs.borderSecondary,
            switchOffTrack = cs.borderPrimary,
            heroTrack = cs.actionPrimary.copy(alpha = 0.65f),
            barInterest = CoreColors.Primary200,
            dangerBg = cs.surfaceErrorSubtle,
            dangerFg = cs.textError,
            dangerBorder = cs.borderError,
            warnBg = cs.surfaceWarningSubtle,
            warnFg = cs.textWarning,
            okBg = cs.surfaceSuccessSubtle,
            okFg = cs.textSuccess,
            dragHandle = cs.borderPrimary,
            toastBg = cs.surfaceInverted,
            toastFg = cs.textInverted,
            selectedDarkPillBg = cs.surfaceInverted,
            selectedDarkPillFg = cs.textInverted
        )
    }
}

internal fun billTagVectorIcon(tag: BillTag): ImageVector = when (tag) {
    BillTag.EMI -> Icons.Outlined.AccountBalance
    BillTag.RENT -> Icons.Outlined.Home
    BillTag.BROADBAND -> Icons.Outlined.Wifi
    BillTag.OTT -> Icons.Outlined.LiveTv
    BillTag.MOBILE -> Icons.Outlined.Smartphone
    BillTag.ELECTRICITY -> Icons.Outlined.Bolt
    BillTag.INSURANCE -> Icons.Outlined.Shield
    BillTag.OTHER -> Icons.Outlined.ReceiptLong
}

@Composable
internal fun PrototypePillSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    palette: RecurringBillsPalette,
    modifier: Modifier = Modifier
) {
    val trackColor by animateColorAsState(
        targetValue = if (checked) palette.royalBlue else palette.switchOffTrack,
        animationSpec = tween(durationMillis = 160),
        label = "switchTrack"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 0.dp,
        animationSpec = tween(durationMillis = 160),
        label = "switchThumb"
    )

    Box(
        modifier = modifier
            .size(width = 52.dp, height = 44.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch
            ) { onCheckedChange(!checked) },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 52.dp, height = 30.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(trackColor)
                .padding(3.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(CoreColors.Grayscale00)
            )
        }
    }
}
