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
    val isDark = cs.isDark
    val accent = cs.actionPrimary
    return remember(isDark, accent) {
        if (!isDark) {
            RecurringBillsPalette(
                bgPage = Color(0xFFF5F6FB),
                bgCard = Color(0xFFFFFFFF),
                royalBlue = accent,
                royalBlueDark = Color(0xFF2A3FB8),
                royalBlueTint = Color(0xFFDDE3FF),
                pillBg = Color(0xFFEEF0FA),
                trackBg = Color(0xFFE7E9F4),
                guideTrackBg = Color(0xFFF0F1F8),
                inkPrimary = Color(0xFF11142B),
                inkMuted = Color(0xFF5B6075),
                inkSubtle = Color(0xFF6B7088),
                borderInput = Color(0xFFE1E4F0),
                divider = Color(0xFFECEEF6),
                switchOffTrack = Color(0xFFA9AEC6),
                heroTrack = Color(0xFF6A80F4),
                barInterest = Color(0xFFAEBBFF),
                dangerBg = Color(0xFFFBE5E5),
                dangerFg = Color(0xFFC23636),
                dangerBorder = Color(0xFFE4A3A3),
                warnBg = Color(0xFFFFF0D6),
                warnFg = Color(0xFF8A5300),
                okBg = Color(0xFFE1F2EC),
                okFg = Color(0xFF17795A),
                dragHandle = Color(0xFFAEB5D6),
                toastBg = Color(0xFF11142B),
                toastFg = Color(0xFFFFFFFF),
                selectedDarkPillBg = Color(0xFF11142B),
                selectedDarkPillFg = Color(0xFFFFFFFF)
            )
        } else {
            RecurringBillsPalette(
                bgPage = Color(0xFF12131A),
                bgCard = Color(0xFF1C1E28),
                royalBlue = accent,
                royalBlueDark = Color(0xFF9EB0FF),
                royalBlueTint = Color(0xFF252D52),
                pillBg = Color(0xFF262938),
                trackBg = Color(0xFF242736),
                guideTrackBg = Color(0xFF242736),
                inkPrimary = Color(0xFFF4F6FF),
                inkMuted = Color(0xFFA0A6BE),
                inkSubtle = Color(0xFF868CA6),
                borderInput = Color(0xFF33384D),
                divider = Color(0xFF2B2F42),
                switchOffTrack = Color(0xFF4D526B),
                heroTrack = Color(0xFF7B90FA),
                barInterest = Color(0xFFAEBBFF),
                dangerBg = Color(0xFF3C1E24),
                dangerFg = Color(0xFFFF8A8A),
                dangerBorder = Color(0xFF8F454E),
                warnBg = Color(0xFF3D2E15),
                warnFg = Color(0xFFFFC971),
                okBg = Color(0xFF16352C),
                okFg = Color(0xFF5CE1B5),
                dragHandle = Color(0xFF4D526B),
                toastBg = Color(0xFFF4F6FF),
                toastFg = Color(0xFF11142B),
                selectedDarkPillBg = Color(0xFFF4F6FF),
                selectedDarkPillFg = Color(0xFF11142B)
            )
        }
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
                .clip(RoundedCornerShape(15.dp))
                .background(trackColor)
                .padding(3.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.White)
            )
        }
    }
}
