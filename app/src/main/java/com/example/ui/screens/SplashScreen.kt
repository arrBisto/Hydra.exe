package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.NeonGreenGlow
import com.example.ui.theme.OledBlack

@Composable
fun SplashScreen(
    onStartClick: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "hydra_splash_pulse")

    val titleGlow by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "title_glow"
    )

    val titleScale by infiniteTransition.animateFloat(
        initialValue = 0.985f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "title_scale"
    )

    val ctaPulse by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cta_pulse"
    )

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
    ) {
        // Full-screen bundled cyber hydra splash artwork on pure black
        Image(
            painter = painterResource(R.drawable.img_splash_hydra),
            contentDescription = stringResource(R.string.splash_image_cd),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .align(Alignment.Center)
        )

        // Subtle edge vignettes so text stays crisp on any aspect ratio
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            OledBlack.copy(alpha = 0.92f),
                            OledBlack.copy(alpha = 0.45f),
                            Color.Transparent
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            OledBlack.copy(alpha = 0.55f),
                            OledBlack.copy(alpha = 0.96f)
                        )
                    )
                )
        )

        // Top-centered pulsing neon green Hydra.exe title
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 28.dp, start = 24.dp, end = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            // Soft neon halo behind text
            Box(
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .fillMaxWidth()
                    .height(64.dp)
                    .alpha(titleGlow * 0.42f)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                NeonGreenGlow.copy(alpha = 0.55f),
                                NeonGreen.copy(alpha = 0.14f),
                                Color.Transparent
                            )
                        )
                    )
            )

            Text(
                text = stringResource(R.string.splash_title),
                textAlign = TextAlign.Center,
                style = TextStyle(
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 36.sp,
                    letterSpacing = 2.5.sp,
                    color = NeonGreen.copy(alpha = 0.85f + 0.15f * titleGlow),
                    shadow = Shadow(
                        color = NeonGreenGlow.copy(alpha = titleGlow),
                        offset = Offset.Zero,
                        blurRadius = 18f + 22f * titleGlow
                    )
                ),
                modifier = Modifier
                    .scale(titleScale)
                    .testTag("splash_title_text")
            )
        }

        // Bottom-centered required "TAP TO START" button
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 36.dp, start = 24.dp, end = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(OledBlack.copy(alpha = 0.78f))
                    .border(
                        width = 1.5.dp,
                        color = NeonGreen.copy(alpha = 0.45f + 0.55f * ctaPulse),
                        shape = RoundedCornerShape(14.dp)
                    )
                    .clickable(
                        interactionSource = interactionSource,
                        indication = ripple(color = NeonGreen),
                        onClick = onStartClick
                    )
                    .padding(horizontal = 36.dp, vertical = 14.dp)
                    .testTag("splash_tap_to_start_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.splash_tap_to_start),
                    textAlign = TextAlign.Center,
                    style = TextStyle(
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        letterSpacing = 3.sp,
                        color = NeonGreen.copy(alpha = 0.72f + 0.28f * ctaPulse),
                        shadow = Shadow(
                            color = NeonGreenGlow.copy(alpha = ctaPulse * 0.9f),
                            offset = Offset.Zero,
                            blurRadius = 12f + 10f * ctaPulse
                        )
                    )
                )
            }
        }
    }
}
