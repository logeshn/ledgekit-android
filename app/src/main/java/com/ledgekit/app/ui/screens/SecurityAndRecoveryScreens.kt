package com.ledgekit.app.ui.screens

import androidx.compose.ui.res.stringResource
import com.ledgekit.app.R

import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

import com.ledgekit.app.ui.components.TactileVelocityTokens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ledgekit.app.ui.components.ledgeKitPrimaryButtonColors

@Composable
fun FingerprintLockScreen(
    errorMessage: String?,
    onUnlockClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LedgeKitDesign.colors.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        val heroInk = TactileVelocityTokens.skyHeroInk()
        val heroMuted = TactileVelocityTokens.skyHeroMutedInk()
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.Transparent,
            border = BorderStroke(1.dp, TactileVelocityTokens.skyHeroBorder()),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TactileVelocityTokens.skyHeroBrush())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = TactileVelocityTokens.skyInnerCardBg(),
                    modifier = Modifier.size(80.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Fingerprint,
                            contentDescription = "Fingerprint",
                            tint = TactileVelocityTokens.royalBlueCta,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.lock_screen_title),
                    color = heroInk,
                    fontSize = LedgeKitTextStyles.Heading5.fontSize,
                    fontWeight = FontWeight.SemiBold
                )

                Text(
                    text = stringResource(R.string.lock_screen_subtitle),
                    color = heroMuted,
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    textAlign = TextAlign.Center
                )

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        color = CoreColors.Red500,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Button(
                    onClick = onUnlockClick,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TactileVelocityTokens.royalBlueCta,
                        contentColor = CoreColors.Grayscale00
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Unlock with Fingerprint", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}


@Composable
fun StartupCrashRecoveryScreen(errorTrace: String) {
    val ctx = LocalContext.current
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = LedgeKitDesign.colors.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "LedgeKit Startup Diagnostic",
                color = CoreColors.Red400,
                fontSize = LedgeKitTextStyles.Title1.fontSize,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "The database could not initialize safely. Your data was not deleted. Tap Copy Error below and share it so we can fix it immediately.",
                color = LedgeKitDesign.colors.textSecondary,
                fontSize = LedgeKitTextStyles.Body6.fontSize
            )
            Button(
                onClick = {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("LedgeKit Startup Error", errorTrace))
                    Toast.makeText(ctx, "Copied error trace", Toast.LENGTH_SHORT).show()
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                colors = ledgeKitPrimaryButtonColors()
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Copy Error Trace", fontWeight = FontWeight.SemiBold)
            }
            SelectionContainer(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(LedgeKitDesign.colors.surfacePrimary, RoundedCornerShape(8.dp))
                    .padding(10.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = errorTrace,
                    color = LedgeKitDesign.colors.textError,
                    fontFamily = FontFamily.Monospace,
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    lineHeight = LedgeKitTextStyles.Caption5.lineHeight
                )
            }
        }
    }
}
