package com.ledgekit.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ledgekit.app.ui.components.LedgeKitButton
import com.ledgekit.app.ui.components.LedgeKitButtonSize
import com.ledgekit.app.ui.components.LedgeKitButtonType
import com.ledgekit.app.ui.components.LedgeKitCard
import com.ledgekit.app.ui.components.LedgeKitHeroTitle
import com.ledgekit.app.ui.components.LedgeKitNestedTile
import com.ledgekit.app.ui.components.LedgeKitScrollReveal
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitRadius
import com.ledgekit.app.ui.theme.LedgeKitSpacing
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

@Composable
fun SignInScreen(
    isLoading: Boolean,
    errorMessage: String?,
    onSignInClick: () -> Unit,
    onContinueOfflineClick: () -> Unit = {}
) {
    val cs = LedgeKitDesign.colors
    Surface(modifier = Modifier.fillMaxSize(), color = cs.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = LedgeKitSpacing.S300, vertical = LedgeKitSpacing.S400),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            LedgeKitScrollReveal(delayMillis = 0) {
                LedgeKitCard(radius = LedgeKitRadius.R16) {
                    Box(
                        modifier = Modifier.size(LedgeKitSpacing.S700),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudDone,
                            contentDescription = null,
                            tint = cs.actionPrimary,
                            modifier = Modifier.size(LedgeKitSpacing.S400)
                        )
                    }
                }
            }

            Spacer(Modifier.height(LedgeKitSpacing.S300))

            LedgeKitScrollReveal(delayMillis = 60) {
                LedgeKitHeroTitle(
                    text = "Track every rupee\nKeep your ledger private",
                    style = LedgeKitTextStyles.Heading4,
                    textAlign = TextAlign.Center,
                    maxLines = 2
                )
            }

            Spacer(Modifier.height(LedgeKitSpacing.S100))

            LedgeKitScrollReveal(delayMillis = 120) {
                Text(
                    text = "Your accounts stay encrypted on this device with optional private backup to Google Drive",
                    style = LedgeKitTextStyles.Body6,
                    textAlign = TextAlign.Center,
                    color = cs.textTertiary,
                    modifier = Modifier.widthIn(max = 360.dp)
                )
            }

            Spacer(Modifier.height(LedgeKitSpacing.S300))

            LedgeKitScrollReveal(delayMillis = 180) {
                LedgeKitCard(
                    modifier = Modifier.fillMaxWidth(),
                    radius = LedgeKitRadius.R16
                ) {
                    Row(
                        modifier = Modifier.padding(LedgeKitSpacing.S200),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(LedgeKitSpacing.S100)
                    ) {
                        LedgeKitNestedTile(
                            parentRadius = LedgeKitRadius.R16,
                            parentGap = LedgeKitSpacing.S75
                        ) {
                            Box(
                                modifier = Modifier.size(40.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = cs.iconDefault,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(LedgeKitSpacing.S25)) {
                            Text(
                                text = "Private local storage",
                                style = LedgeKitTextStyles.Title4,
                                color = cs.textPrimary
                            )
                            Text(
                                text = "Encrypted on device with zero third party servers. Optional backup writes only to your private Drive App Data folder.",
                                style = LedgeKitTextStyles.Caption5,
                                color = cs.textTertiary
                            )
                        }
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Spacer(Modifier.height(LedgeKitSpacing.S200))
                LedgeKitCard(
                    modifier = Modifier.fillMaxWidth(),
                    radius = LedgeKitRadius.R12,
                    containerColor = cs.surfaceErrorSubtle,
                    borderColor = cs.borderError
                ) {
                    Text(
                        text = errorMessage,
                        color = cs.textError,
                        style = LedgeKitTextStyles.Caption4,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.padding(LedgeKitSpacing.S100)
                    )
                }
            }

            Spacer(Modifier.height(LedgeKitSpacing.S400))

            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(LedgeKitSpacing.S300),
                    strokeWidth = 2.dp,
                    color = cs.actionPrimary
                )
            } else {
                LedgeKitButton(
                    text = "Continue with Google",
                    onClick = onSignInClick,
                    type = LedgeKitButtonType.Primary,
                    size = LedgeKitButtonSize.Md,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(LedgeKitSpacing.S100))
                LedgeKitButton(
                    text = "Continue offline on this device",
                    onClick = onContinueOfflineClick,
                    type = LedgeKitButtonType.Secondary,
                    size = LedgeKitButtonSize.Md,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
