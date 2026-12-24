package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.components.ledgeKitOutlinedTextFieldColors

import com.ledgekit.app.ui.components.TactileChunkedProgressBar
import com.ledgekit.app.ui.components.TactileFloatingPillBadge
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.theme.D3Colors
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitBrandColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitLetterSpacing
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ledgekit.app.ui.components.ledgeKitOutlinedButtonColors
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape

private data class WalkthroughHighlight(
    val title: String,
    val subtitle: String
)

private data class WalkthroughPage(
    val badge: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val accent: Color,
    val highlights: List<WalkthroughHighlight>
)

private val WALKTHROUGH_PAGES = listOf(
    WalkthroughPage(
        badge = "QUICK LOGGING",
        title = "Track Every Rupee Effortlessly",
        description = "Log expenses, income, transfers, and recurring bills in seconds with a fast keypad built for daily use.",
        icon = Icons.Default.AccountBalanceWallet,
        accent = D3Colors.SignalPrimary,
        highlights = listOf(
            WalkthroughHighlight("Smart Calculator Keypad", "Type amounts or quick expressions like 250+40 directly with Indian number formatting."),
            WalkthroughHighlight("Inline Category & Subcategory Chips", "Pick parent categories and subcategories in one tap without extra dialogs."),
            WalkthroughHighlight("Wallets, Recurring & Upcoming", "Track Cash, UPI, Bank, and Cards with upcoming bills right on your Home screen.")
        )
    ),
    WalkthroughPage(
        badge = "ORDERVAULT",
        title = "Auto-Import Swiggy, Zomato & More",
        description = "Capture your entire food and grocery order history from Swiggy, Zomato, Zepto, and Blinkit automatically.",
        icon = Icons.AutoMirrored.Filled.ReceiptLong,
        accent = LedgeKitBrandColors.SwiggyOrange,
        highlights = listOf(
            WalkthroughHighlight("Web & Native Swiggy App Capture", "Fetch years of past orders cleanly with automatic deduplication and multi-year dates."),
            WalkthroughHighlight("Smart Meal Categorization", "Automatically matches Breakfast, Lunch, Dinner, Snacks, and Groceries into your ledger."),
            WalkthroughHighlight("Rich Insights & Items Tree Export", "Explore Yearly, District, Shop, and Dish Trees — and export to CSV or JSON anytime.")
        )
    ),
    WalkthroughPage(
        badge = "INSIGHTS & PLANNING",
        title = "Budgets, Calendar & Deep Analytics",
        description = "See exactly where your money goes with visual breakdowns, monthly caps, and savings goals.",
        icon = Icons.Default.BarChart,
        accent = CoreColors.Green500,
        highlights = listOf(
            WalkthroughHighlight("Category → Subcategory Trees", "Drill down from top-level spending into every subcategory and individual transaction."),
            WalkthroughHighlight("Budgets & Savings Goals", "Set monthly category limits and track progress toward personal savings targets."),
            WalkthroughHighlight("Visual Spending Calendar", "Spot high-spend days and upcoming scheduled payments at a glance.")
        )
    ),
    WalkthroughPage(
        badge = "100% PRIVATE",
        title = "Local-First & Always Under Your Control",
        description = "All your financial data stays on your device by default — no account required unless you want cloud backup.",
        icon = Icons.Default.Lock,
        accent = CoreColors.Primary400,
        highlights = listOf(
            WalkthroughHighlight("Biometric / Fingerprint Lock", "Optionally lock LedgeKit with your phone's fingerprint or screen lock in Settings."),
            WalkthroughHighlight("Full JSON, CSV & Cashew Backup", "Export or restore your complete ledger anytime, or connect Google Drive when you choose."),
            WalkthroughHighlight("Replay Anytime", "You can update your name or replay this walkthrough anytime from Settings.")
        )
    )
)

@Composable
fun OnboardingScreen(
    initialName: String,
    onFinish: (String) -> Unit
) {
    val totalSteps = WALKTHROUGH_PAGES.size + 1 // Step 0 = Name setup, Steps 1..4 = Walkthrough
    var currentStep by remember { mutableIntStateOf(0) }
    var nameInput by remember {
        mutableStateOf(
            initialName.takeIf { it.isNotBlank() && !it.equals("Local User", ignoreCase = true) }.orEmpty()
        )
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val cleanedName = nameInput.trim()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = LedgeKitDesign.colors.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar: step counter + Skip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TactileFloatingPillBadge(
                    text = if (currentStep == 0) "Step 1 of $totalSteps • Welcome" else "Step ${currentStep + 1} of $totalSteps",
                    containerColor = TactileVelocityTokens.pastelBlueBg(),
                    contentColor = TactileVelocityTokens.pastelBlueText()
                )
                TextButton(
                    onClick = {
                        keyboard?.hide()
                        onFinish(cleanedName)
                    },
                    colors = ledgeKitTextButtonColors(),
                    shape = LedgeKitButtonShape
                ) {
                    Text("Skip", fontWeight = FontWeight.SemiBold)
                }
            }

            // Main step content
            AnimatedContent(
                targetState = currentStep,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                label = "onboarding_step"
            ) { step ->
                if (step == 0) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(LedgeKitDesign.colors.actionPrimary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = CoreColors.Grayscale00,
                                modifier = Modifier.size(40.dp)
                            )
                        }

                        Spacer(Modifier.height(20.dp))

                        Text(
                            text = "Welcome to LedgeKit",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Your private, on-device expense tracker and OrderVault. Let's personalize your space first.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LedgeKitDesign.colors.textSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )

                        Spacer(Modifier.height(26.dp))

                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = LedgeKitDesign.colors.surfacePrimary),
                            border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "What should we call you?",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                OutlinedTextField(
                                    value = nameInput,
                                    onValueChange = { if (it.length <= 40) nameInput = it },
                                    singleLine = true,
                                    leadingIcon = {
                                        Icon(Icons.Default.Person, contentDescription = null)
                                    },
                                    placeholder = { Text("Enter your name (e.g. Logesh)") },
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Words,
                                        imeAction = ImeAction.Next
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onNext = {
                                            keyboard?.hide()
                                            currentStep = 1
                                        }
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ledgeKitOutlinedTextFieldColors()
                                )

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = LedgeKitDesign.colors.actionPrimary.copy(alpha = 0.10f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = if (cleanedName.isNotEmpty()) {
                                            "Home greeting preview: Hello, $cleanedName!"
                                        } else {
                                            "Stored only on your phone — no Google sign-in required."
                                        },
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        color = LedgeKitDesign.colors.actionPrimary,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val page = WALKTHROUGH_PAGES[step - 1]
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(page.accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = page.icon,
                                contentDescription = null,
                                tint = page.accent,
                                modifier = Modifier.size(38.dp)
                            )
                        }

                        Spacer(Modifier.height(14.dp))

                        Text(
                            text = page.badge,
                            color = page.accent,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = LedgeKitLetterSpacing.Widest
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = page.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = page.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = LedgeKitDesign.colors.textSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )

                        Spacer(Modifier.height(20.dp))

                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            page.highlights.forEach { item ->
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = LedgeKitDesign.colors.surfacePrimary),
                                    border = BorderStroke(0.8.dp, LedgeKitDesign.colors.borderPrimary.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = page.accent,
                                            modifier = Modifier
                                                .padding(top = 2.dp)
                                                .size(18.dp)
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(
                                                text = item.title,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = LedgeKitTextStyles.Body6.fontSize
                                            )
                                            Text(
                                                text = item.subtitle,
                                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                                color = LedgeKitDesign.colors.textSecondary,
                                                lineHeight = LedgeKitTextStyles.Caption5.lineHeight
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom indicator dots + Back / Next / Get Started buttons
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                TactileChunkedProgressBar(
                    progress = (currentStep + 1).toFloat() / totalSteps.toFloat(),
                    segments = totalSteps,
                    activeColor = TactileVelocityTokens.royalBlueCta,
                    trackColor = LedgeKitDesign.colors.surfaceSecondary,
                    height = 7.dp,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (currentStep > 0) {
                        OutlinedButton(
                            onClick = { currentStep-- },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.weight(0.9f).height(50.dp),
                            colors = ledgeKitOutlinedButtonColors()
                        ) {
                            Text("Back", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Button(
                        onClick = {
                            keyboard?.hide()
                            if (currentStep < totalSteps - 1) {
                                currentStep++
                            } else {
                                onFinish(cleanedName)
                            }
                        },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TactileVelocityTokens.royalBlueCta,
                            contentColor = CoreColors.Grayscale00
                        ),
                        modifier = Modifier.weight(1.4f).height(50.dp)
                    ) {
                        Text(
                            text = when {
                                currentStep == 0 -> if (cleanedName.isNotEmpty()) "Continue as $cleanedName" else "Start Quick Tour"
                                currentStep < totalSteps - 1 -> "Next"
                                else -> "Start Using LedgeKit"
                            },
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
