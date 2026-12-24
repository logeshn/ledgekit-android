package com.ledgekit.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.CategoryEmojiHelper
import com.ledgekit.app.data.CategoryIconPack
import com.ledgekit.app.data.CategoryPackIcon
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

/**
 * Renders the 3D Category Pack drawable for any category:
 * - Explicit `pack:<id>` key always wins.
 * - Explicit custom keyboard emoji (`emoji:...`) renders as emoji when [prefer3dOverDefaultEmoji]
 *   is true and the user manually picked a custom emoji, OR auto-upgrades all existing default/legacy
 *   categories to their matching 3D clay icon when [categoryName] is provided.
 */
@Composable
fun CategoryIconBadge(
    iconKey: String?,
    fallbackEmoji: String,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    emojiFontSize: TextUnit = 18.sp,
    categoryName: String? = null,
    parentName: String? = null,
    isIncome: Boolean = false,
    prefer3dOverDefaultEmoji: Boolean = true,
    contentDescription: String? = null
) {
    val isExplicitCustomEmoji = iconKey?.startsWith(CategoryEmojiHelper.CUSTOM_EMOJI_PREFIX) == true
    val resolvedRes = remember(iconKey, categoryName, parentName, isIncome, prefer3dOverDefaultEmoji) {
        CategoryIconPack.drawableResForIconKey(iconKey)
            ?: if (prefer3dOverDefaultEmoji && !isExplicitCustomEmoji && !categoryName.isNullOrBlank()) {
                CategoryIconPack.resolveIconForCategory(categoryName, parentName, isIncome, iconKey).drawableRes
            } else if (prefer3dOverDefaultEmoji && isExplicitCustomEmoji && !categoryName.isNullOrBlank()) {
                // Upgrade previously imported Cashew normal emojis to 3D icons seamlessly
                CategoryIconPack.bestAutoMatch(categoryName, parentName, isIncome)?.drawableRes
            } else {
                null
            }
    }
    if (resolvedRes != null) {
        Image(
            painter = painterResource(id = resolvedRes),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(size * 0.22f))
        )
    } else {
        Text(
            text = fallbackEmoji,
            fontSize = emojiFontSize,
            modifier = modifier
        )
    }
}

/**
 * 2-tab Category Icon Picker supporting all 200 illustrated 3D Category Pack icons
 * (with dynamic category-name suggestions & group filter chips) and the full existing Emoji picker.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryIconPickerSection(
    categoryName: String,
    parentName: String?,
    isIncome: Boolean,
    selectedColor: Color,
    selectedPackIconId: String?,
    customEmoji: String,
    keyboardEmojiInput: String,
    onSelectPackIcon: (String) -> Unit,
    onSelectEmoji: (String) -> Unit,
    onResetAuto: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    var activeTab by remember(selectedPackIconId != null, customEmoji.isNotEmpty()) {
        mutableIntStateOf(if (customEmoji.isNotEmpty() && selectedPackIconId == null) 1 else 0)
    }
    var selectedPackGroup by remember { mutableStateOf("All") }
    var iconSearchQuery by remember { mutableStateOf("") }
    var selectedEmojiGroupIdx by remember { mutableIntStateOf(0) }
    val suggestedPackIcons = remember(categoryName, parentName, isIncome) {
        CategoryIconPack.suggestPackIcons(categoryName, parentName, isIncome, limit = 8)
    }
    val visiblePackIcons = remember(selectedPackGroup, iconSearchQuery) {
        val tokens = iconSearchQuery.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) {
            CategoryIconPack.iconsInGroup(selectedPackGroup)
        } else {
            CategoryIconPack.ALL_ICONS.filter { icon ->
                val haystack = buildString {
                    append(icon.id.lowercase()).append(' ')
                    append(icon.label.lowercase()).append(' ')
                    append(icon.group.lowercase()).append(' ')
                    icon.keywords.forEach { kw -> append(kw.lowercase()).append(' ') }
                }
                tokens.all { tok -> haystack.contains(tok) }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Category Icon",
                color = cs.textSecondary,
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                fontWeight = FontWeight.SemiBold
            )
            if (selectedPackIconId != null || customEmoji.isNotEmpty()) {
                TextButton(
                    onClick = onResetAuto,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    colors = ledgeKitTextButtonColors(),
                    shape = LedgeKitButtonShape
                ) {
                    Text("Reset Auto", fontSize = LedgeKitTextStyles.Micro.fontSize)
                }
            }
        }

        // 2-tab segmented switcher: 3D Pack (500) vs Emojis
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = cs.surfaceSecondary,
            border = BorderStroke(1.dp, cs.borderPrimary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.padding(3.dp)) {
                listOf("3D Pack (${CategoryIconPack.ALL_ICONS.size})" to 0, "Emojis" to 1).forEach { (title, idx) ->
                    val isSel = activeTab == idx
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSel) TactileVelocityTokens.royalBlueCta else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { activeTab = idx }
                    ) {
                        Text(
                            text = title,
                            color = if (isSel) CoreColors.Grayscale00 else cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }
            }
        }

        if (activeTab == 0) {
            if (categoryName.isNotBlank()) {
                Text(
                    text = "Suggested for \"${categoryName.trim()}\"",
                    color = cs.textTertiary,
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(suggestedPackIcons, key = { "sug_${it.id}" }) { icon ->
                        PackIconTile(
                            icon = icon,
                            isSelected = selectedPackIconId == icon.id,
                            selectedColor = selectedColor,
                            onClick = { onSelectPackIcon(icon.id) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = iconSearchQuery,
                onValueChange = { iconSearchQuery = it },
                placeholder = { Text("Search icons (e.g. pen, notebook, coffee…)", fontSize = LedgeKitTextStyles.Caption5.fontSize) },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                trailingIcon = {
                    if (iconSearchQuery.isNotEmpty()) {
                        IconButton(onClick = { iconSearchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear icon search", modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                colors = ledgeKitOutlinedTextFieldColors()
            )

            // Group filter chips for fast browsing across all icons
            if (iconSearchQuery.isBlank()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(CategoryIconPack.PACK_GROUPS, key = { "grp_$it" }) { group ->
                    FilterChip(
                        selected = selectedPackGroup == group,
                        onClick = { selectedPackGroup = group },
                        label = { Text(group, fontSize = LedgeKitTextStyles.Micro.fontSize) }
                    )
                }
            }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = cs.surfaceSecondary.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, cs.borderPrimary),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (visiblePackIcons.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No icons match \"${iconSearchQuery.trim()}\"",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize
                        )
                    }
                } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(232.dp)
                ) {
                    items(visiblePackIcons, key = { "pack_${it.id}" }) { icon ->
                        PackIconTile(
                            icon = icon,
                            isSelected = selectedPackIconId == icon.id,
                            selectedColor = selectedColor,
                            onClick = { onSelectPackIcon(icon.id) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                }
            }
        } else {
            OutlinedTextField(
                value = keyboardEmojiInput,
                onValueChange = { typed ->
                    val encoded = CategoryEmojiHelper.encodeCustomEmoji(typed)
                    val decoded = CategoryEmojiHelper.extractCustomEmoji(encoded).orEmpty()
                    onSelectEmoji(decoded)
                },
                label = { Text("Use any emoji from mobile keyboard") },
                placeholder = { Text("Tap here & pick emoji 😊") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                colors = ledgeKitOutlinedTextFieldColors()
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(CategoryEmojiHelper.PREDEFINED_EMOJI_GROUPS.indices.toList()) { idx ->
                    val groupName = CategoryEmojiHelper.PREDEFINED_EMOJI_GROUPS[idx].first
                    FilterChip(
                        selected = selectedEmojiGroupIdx == idx,
                        onClick = { selectedEmojiGroupIdx = idx },
                        label = { Text(groupName, fontSize = LedgeKitTextStyles.Micro.fontSize) }
                    )
                }
            }

            val emojis = CategoryEmojiHelper.PREDEFINED_EMOJI_GROUPS
                .getOrElse(selectedEmojiGroupIdx) { CategoryEmojiHelper.PREDEFINED_EMOJI_GROUPS.first() }
                .second
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = cs.surfaceSecondary.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, cs.borderPrimary),
                modifier = Modifier.fillMaxWidth()
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(8.dp)
                ) {
                    emojis.forEach { em ->
                        val isSel = selectedPackIconId == null && customEmoji == em
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSel) selectedColor.copy(alpha = if (cs.isDark) 0.35f else 0.22f)
                                    else cs.surfacePrimary
                                )
                                .border(
                                    width = if (isSel) 2.dp else 1.dp,
                                    color = if (isSel) selectedColor else cs.borderPrimary,
                                    shape = CircleShape
                                )
                                .clickable { onSelectEmoji(em) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = em, fontSize = LedgeKitTextStyles.Title1.fontSize)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PackIconTile(
    icon: CategoryPackIcon,
    isSelected: Boolean,
    selectedColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.width(68.dp)
) {
    val cs = LedgeKitDesign.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isSelected) selectedColor.copy(alpha = if (cs.isDark) 0.28f else 0.16f)
                else Color.Transparent
            )
            .border(
                width = if (isSelected) 1.8.dp else 0.8.dp,
                color = if (isSelected) selectedColor else cs.borderPrimary.copy(alpha = 0.6f),
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp)
    ) {
        Image(
            painter = painterResource(id = icon.drawableRes),
            contentDescription = icon.label,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(8.dp))
        )
        Text(
            text = icon.label,
            color = if (isSelected) cs.textPrimary else cs.textSecondary,
            fontSize = LedgeKitTextStyles.MicroXs.fontSize,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
