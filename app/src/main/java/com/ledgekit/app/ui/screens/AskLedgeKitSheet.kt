package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.components.ledgeKitOutlinedTextFieldColors

import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

import androidx.compose.ui.res.stringResource
import com.ledgekit.app.R

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.ledgekit.app.data.AskLedgeKitAnswer
import com.ledgekit.app.data.AskLedgeKitEngine
import com.ledgekit.app.data.FxRateStore
import com.ledgekit.app.data.effectiveAmountPaise
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.theme.D3Colors
import com.ledgekit.app.ui.theme.D3Radii
import com.ledgekit.app.viewmodel.FinanceUiState

private data class AskChatTurn(
    val id: Long,
    val question: String,
    val answer: AskLedgeKitAnswer
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AskLedgeKitSheet(
    state: FinanceUiState,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draftQuery by remember { mutableStateOf("") }
    var nextTurnId by remember { mutableStateOf(1L) }
    val chatTurns = remember { mutableStateListOf<AskChatTurn>() }
    val listState = rememberLazyListState()

    val ctx = LocalContext.current
    val displayCurrencyCode = remember(ctx) { FxRateStore.getDisplayCurrencyCode(ctx) }
    val fxRates = remember(ctx) { FxRateStore.getEffectiveRatesToInr(ctx) }
    val sym = state.totalBalanceCurrencySymbol

    fun sendQuestion(raw: String) {
        val cleaned = raw.trim()
        if (cleaned.isBlank()) return
        val answer = AskLedgeKitEngine.answer(
            query = cleaned,
            wallets = state.wallets,
            categories = state.categories,
            transactions = state.transactions,
            selectedWalletId = state.selectedWalletId,
            displayCurrencyCode = displayCurrencyCode,
            ratesToInr = fxRates
        )
        chatTurns.add(AskChatTurn(id = nextTurnId++, question = cleaned, answer = answer))
        draftQuery = ""
    }

    LaunchedEffect(chatTurns.size) {
        if (chatTurns.isNotEmpty()) {
            listState.animateScrollToItem(chatTurns.lastIndex)
        }
    }

    val quickPrompts = listOf(
        "What is my net worth?",
        "Last year expenses",
        "Top merchants this month",
        "Which category increased vs last month?",
        "Forecast my spending",
        "Daily business closing",
        "Monthly business P&L",
        "Pending loans & IOUs"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = D3Radii.Sheet, topEnd = D3Radii.Sheet),
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = LedgeKitDesign.colors.borderTertiary) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp)
        ) {
            // Tactile Sky-Blue Velocity Header
            val askInk = TactileVelocityTokens.skyHeroInk()
            val askMuted = TactileVelocityTokens.skyHeroMutedInk()
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Transparent,
                border = BorderStroke(1.dp, TactileVelocityTokens.skyHeroBorder()),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TactileVelocityTokens.skyHeroBrush())
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(TactileVelocityTokens.skyInnerCardBg(), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = "Ask LedgeKit",
                                tint = TactileVelocityTokens.royalBlueCta,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.ask_ledgekit_title),
                                fontSize = LedgeKitTextStyles.Body3.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                color = askInk
                            )
                            Text(
                                text = stringResource(R.string.ask_ledgekit_subtitle),
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                color = askMuted
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (chatTurns.isNotEmpty()) {
                            IconButton(onClick = { chatTurns.clear() }) {
                                Icon(
                                    imageVector = Icons.Default.DeleteSweep,
                                    contentDescription = "Clear chat",
                                    tint = askMuted
                                )
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close Ask LedgeKit", tint = askInk)
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Interactive chat conversation thread (flex weight prevents overlap when IME opens)
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                if (chatTurns.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = LedgeKitDesign.colors.surfaceSecondary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "Ask me anything about your money",
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Type a merchant, category, or question below (like \"Swiggy this month\", \"net worth\", or \"daily closing\"), or tap any quick prompt.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LedgeKitDesign.colors.textSecondary
                                )
                            }
                        }
                    }
                }

                items(chatTurns, key = { it.id }) { turn ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // User message bubble (right-aligned)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp),
                                color = D3Colors.SignalSubtle,
                                modifier = Modifier.widthIn(max = 280.dp)
                            ) {
                                Text(
                                    text = turn.question,
                                    color = CoreColors.Primary50,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }

                        // Assistant answer card (left-aligned)
                        Card(
                            shape = RoundedCornerShape(4.dp, 16.dp, 16.dp, 16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = LedgeKitDesign.colors.surfaceSecondary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = turn.answer.headline,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = LedgeKitDesign.colors.actionPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = turn.answer.primaryValue,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.height(8.dp))
                                turn.answer.details.forEach { detail ->
                                    Text(
                                        text = "• $detail",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LedgeKitDesign.colors.textSecondary,
                                        modifier = Modifier.padding(vertical = 1.5.dp)
                                    )
                                }

                                if (turn.answer.matchingTransactions.isNotEmpty()) {
                                    Spacer(Modifier.height(8.dp))
                                    HorizontalDivider()
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "Matching transactions (${turn.answer.matchingTransactions.size})",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    turn.answer.matchingTransactions.take(5).forEach { tx ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 2.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = tx.title.ifBlank { "Transaction" },
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = AskLedgeKitEngine.formatMoney(tx.effectiveAmountPaise, sym),
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = LedgeKitDesign.colors.borderPrimary.copy(alpha = 0.5f))
            Spacer(Modifier.height(8.dp))

            // Horizontal tappable suggestion strip (acts as 1-tap chat replies)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(quickPrompts) { prompt ->
                    AssistChip(
                        onClick = { sendQuestion(prompt) },
                        label = { Text(prompt, fontSize = LedgeKitTextStyles.Caption5.fontSize, maxLines = 1) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Interactive chat composer at the bottom
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draftQuery,
                    onValueChange = { draftQuery = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Ask e.g. last year expense, Swiggy, net worth…") },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = { sendQuestion(draftQuery) }
                    ),
                    colors = ledgeKitOutlinedTextFieldColors()
                )
                Surface(
                    shape = CircleShape,
                    color = if (draftQuery.isNotBlank()) TactileVelocityTokens.royalBlueCta else LedgeKitDesign.colors.surfaceSecondary,
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(
                        onClick = { sendQuestion(draftQuery) },
                        enabled = draftQuery.isNotBlank()
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send question",
                            tint = if (draftQuery.isNotBlank()) CoreColors.Grayscale00 else LedgeKitDesign.colors.textSecondary
                        )
                    }
                }
            }
        }
    }
}
