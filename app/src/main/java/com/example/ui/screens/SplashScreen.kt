package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.NeonGreenGlow
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OrbitronFont

private const val MATRIX_CHARS = "0179ABCDEFXHY01"

private data class RainColumn(
    val fractionX: Float,
    val speed: Float,
    val phaseOffset: Float,
    val length: Int,
    val alphaScale: Float
)

/**
 * Generates a tileable glowing green code texture once in memory so the HYDRA.EXE
 * wordmark renders dense falling code strictly inside the letterforms with zero per-frame allocations.
 */
private fun buildMatrixCodeTile(widthPx: Int = 360, heightPx: Int = 240): Bitmap {
    val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    // Rich dark emerald base so letters stay thick and high-contrast even between glyphs
    canvas.drawColor(AndroidColor.rgb(3, 46, 22))

    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textSize = 15f
    }

    val colWidth = 12f
    val rowHeight = 14f
    val cols = (widthPx / colWidth).toInt() + 1
    val rows = (heightPx / rowHeight).toInt() + 1

    for (c in 0 until cols) {
        val brightRow = (c * 5) % rows
        for (r in 0 until rows) {
            val ch = MATRIX_CHARS[(c * 7 + r * 3) % MATRIX_CHARS.length].toString()
            val distFromHead = (brightRow - r + rows) % rows
            paint.color = when {
                distFromHead == 0 -> AndroidColor.argb(255, 228, 255, 238)
                distFromHead <= 2 -> AndroidColor.argb(245, 72, 255, 148)
                distFromHead <= 6 -> AndroidColor.argb(215, 0, 230, 108)
                else -> AndroidColor.argb(125, 0, 142, 68)
            }
            canvas.drawText(ch, c * colWidth, (r + 1) * rowHeight - 2f, paint)
        }
    }
    return bmp
}

@Composable
fun SplashScreen(
    onStartClick: () -> Unit
) {
    val context = LocalContext.current
    val infiniteTransition = rememberInfiniteTransition(label = "hydra_splash_cinematic")

    val titleGlow by infiniteTransition.animateFloat(
        initialValue = 0.65f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "title_glow"
    )

    val titleScale by infiniteTransition.animateFloat(
        initialValue = 0.99f,
        targetValue = 1.022f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "title_scale"
    )

    val codeScroll by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "code_rain_scroll"
    )

    val scanSweep by infiniteTransition.animateFloat(
        initialValue = -0.2f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "laser_sweep"
    )

    val ctaPulse by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cta_pulse"
    )

    // Cache heavy resources once so draw frames are near-zero allocation and rock-solid on emulators
    val orbitronTypeface = remember(context) {
        val loaded = runCatching { ResourcesCompat.getFont(context, R.font.orbitron) }.getOrNull()
        Typeface.create(loaded ?: Typeface.SANS_SERIF, Typeface.BOLD)
    }

    val codeTileBitmap = remember { buildMatrixCodeTile(360, 240) }

    val codeShader = remember(codeTileBitmap) {
        BitmapShader(codeTileBitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }
    val shaderMatrix = remember { Matrix() }

    val wordFillPaint = remember(orbitronTypeface, codeShader) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = orbitronTypeface
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
            style = Paint.Style.FILL
            shader = codeShader
        }
    }

    val wordOutlinePaint = remember(orbitronTypeface) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = orbitronTypeface
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
    }

    val wordGlowPaint = remember(orbitronTypeface) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = orbitronTypeface
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
    }

    val rainGlyphPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }

    val rainColumns = remember {
        List(18) { idx ->
            RainColumn(
                fractionX = (idx + 0.5f) / 18f,
                speed = 0.55f + ((idx * 37) % 100) / 110f,
                phaseOffset = ((idx * 53) % 100) / 100f,
                length = 6 + (idx % 5),
                alphaScale = 0.25f + ((idx * 19) % 100) / 220f
            )
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val titleText = stringResource(R.string.splash_title)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
    ) {
        // Lightweight falling green matrix code rain (zero Compose TextMeasurer allocations)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val h = size.height
            val w = size.width
            val stepY = 22.dp.toPx()
            val frameShift = (codeScroll * 16f).toInt()
            rainGlyphPaint.textSize = 11.sp.toPx()

            drawIntoCanvas { canvas ->
                val nc = canvas.nativeCanvas
                for (colIdx in rainColumns.indices) {
                    val col = rainColumns[colIdx]
                    val x = w * col.fractionX
                    val headY = ((codeScroll * col.speed + col.phaseOffset) % 1.25f) * h - 40f
                    for (row in 0 until col.length) {
                        val y = headY - row * stepY
                        if (y < -24f || y > h + 24f) continue
                        val fade = (1f - row.toFloat() / col.length).coerceIn(0f, 1f)
                        val ch = MATRIX_CHARS[(colIdx * 7 + row * 3 + frameShift) % MATRIX_CHARS.length].toString()
                        rainGlyphPaint.color = if (row == 0) {
                            AndroidColor.argb((fade * col.alphaScale * 185f).toInt().coerceIn(0, 255), 214, 255, 230)
                        } else {
                            AndroidColor.argb((fade * fade * col.alphaScale * 95f).toInt().coerceIn(0, 255), 0, 255, 120)
                        }
                        nc.drawText(ch, x, y, rainGlyphPaint)
                    }
                }
            }
        }

        // Full-screen bundled cyber hydra splash artwork on pure black
        Image(
            painter = painterResource(R.drawable.img_splash_hydra),
            contentDescription = stringResource(R.string.splash_image_cd),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .align(Alignment.Center)
        )

        // Deep top & bottom OLED vignettes so cinematic wordmark and CTA stay crisp
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            OledBlack.copy(alpha = 0.96f),
                            OledBlack.copy(alpha = 0.68f),
                            Color.Transparent
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            OledBlack.copy(alpha = 0.62f),
                            OledBlack.copy(alpha = 0.96f)
                        )
                    )
                )
        )

        // Top-centered thick cinematic HYDRA.EXE wordmark forged from scrolling green code
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 24.dp, start = 16.dp, end = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .height(90.dp)
                    .scale(titleScale)
                    .semantics { contentDescription = titleText }
                    .testTag("splash_title_text"),
                contentAlignment = Alignment.Center
            ) {
                // Soft emerald cinematic aura behind the thick wordmark
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(80.dp)
                        .alpha(titleGlow * 0.65f)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    NeonGreenGlow.copy(alpha = 0.44f),
                                    NeonGreen.copy(alpha = 0.16f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                // Hardware-safe native Canvas wordmark filled with scrolling BitmapShader green code
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val maxUsableWidth = size.width * 0.94f
                    var textSizePx = 46.sp.toPx()
                    wordFillPaint.textSize = textSizePx
                    wordFillPaint.letterSpacing = 0.08f
                    val measured = wordFillPaint.measureText(titleText)
                    if (measured > maxUsableWidth && measured > 0f) {
                        textSizePx *= (maxUsableWidth / measured)
                        wordFillPaint.textSize = textSizePx
                    }

                    wordOutlinePaint.textSize = textSizePx
                    wordOutlinePaint.letterSpacing = 0.08f
                    wordGlowPaint.textSize = textSizePx
                    wordGlowPaint.letterSpacing = 0.08f

                    val centerX = size.width / 2f
                    val fm = wordFillPaint.fontMetrics
                    val baselineY = size.height / 2f - (fm.ascent + fm.descent) / 2f

                    // Scroll the green code tile smoothly inside the letterforms
                    val scrollY = codeScroll * codeTileBitmap.height
                    shaderMatrix.setTranslate(codeScroll * 40f, scrollY)
                    codeShader.setLocalMatrix(shaderMatrix)

                    drawIntoCanvas { canvas ->
                        val nc = canvas.nativeCanvas

                        // Wide soft outer neon bloom
                        wordGlowPaint.strokeWidth = 10.dp.toPx()
                        wordGlowPaint.color = AndroidColor.argb((68 * titleGlow).toInt(), 0, 255, 110)
                        nc.drawText(titleText, centerX, baselineY, wordGlowPaint)

                        wordGlowPaint.strokeWidth = 5.5.dp.toPx()
                        wordGlowPaint.color = AndroidColor.argb((120 * titleGlow).toInt(), 0, 255, 130)
                        nc.drawText(titleText, centerX, baselineY, wordGlowPaint)

                        // Heavy forged dark-emerald outer silhouette for bold cinematic thickness
                        wordOutlinePaint.strokeWidth = 4.dp.toPx()
                        wordOutlinePaint.color = AndroidColor.rgb(2, 34, 16)
                        nc.drawText(titleText, centerX, baselineY, wordOutlinePaint)

                        // Crisp neon rim highlight
                        wordOutlinePaint.strokeWidth = 1.6.dp.toPx()
                        wordOutlinePaint.color = AndroidColor.argb((210 + (45 * titleGlow).toInt()).coerceAtMost(255), 88, 255, 160)
                        nc.drawText(titleText, centerX, baselineY, wordOutlinePaint)

                        // Primary thick fill forged from scrolling green matrix code
                        nc.drawText(titleText, centerX, baselineY, wordFillPaint)
                    }
                }

                // Subtle sweeping laser sheen bar gliding over the title band
                val center = scanSweep.coerceIn(0.10f, 0.90f)
                val leftEdge = (center - 0.10f).coerceAtLeast(0.01f)
                val rightEdge = (center + 0.10f).coerceAtMost(0.99f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .alpha(0.28f * (if (scanSweep in 0f..1f) 1f else 0f))
                        .background(
                            Brush.horizontalGradient(
                                0.0f to Color.Transparent,
                                leftEdge to Color.Transparent,
                                center to Color(0xFFB8FFD4),
                                rightEdge to Color.Transparent,
                                1.0f to Color.Transparent
                            )
                        )
                )
            }

            // Sleek glowing divider + tactical subtitle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(1.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color.Transparent, NeonGreen.copy(alpha = 0.85f * titleGlow))
                            )
                        )
                )
                Text(
                    text = "NEURAL WORKSTATION // SYS.ONLINE",
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Medium,
                    fontSize = 9.5.sp,
                    letterSpacing = 2.2.sp,
                    color = Color(0xFF96FFBF).copy(alpha = 0.72f + 0.25f * titleGlow)
                )
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(1.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(NeonGreen.copy(alpha = 0.85f * titleGlow), Color.Transparent)
                            )
                        )
                )
            }
        }

        // Bottom-centered cinematic "TAP TO START" button
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 36.dp, start = 24.dp, end = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFF03180D).copy(alpha = 0.90f),
                                Color(0xFF062716).copy(alpha = 0.92f),
                                Color(0xFF03180D).copy(alpha = 0.90f)
                            )
                        )
                    )
                    .border(
                        width = 1.6.dp,
                        color = NeonGreen.copy(alpha = 0.50f + 0.50f * ctaPulse),
                        shape = RoundedCornerShape(14.dp)
                    )
                    .clickable(
                        interactionSource = interactionSource,
                        indication = ripple(color = NeonGreen),
                        onClick = onStartClick
                    )
                    .padding(horizontal = 38.dp, vertical = 15.dp)
                    .testTag("splash_tap_to_start_button"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(NeonGreen.copy(alpha = 0.65f + 0.35f * ctaPulse))
                    )
                    Text(
                        text = stringResource(R.string.splash_tap_to_start),
                        textAlign = TextAlign.Center,
                        style = TextStyle(
                            fontFamily = OrbitronFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            letterSpacing = 3.2.sp,
                            color = Color(0xFFD6FFE5).copy(alpha = 0.80f + 0.20f * ctaPulse),
                            shadow = Shadow(
                                color = NeonGreenGlow.copy(alpha = ctaPulse * 0.95f),
                                offset = Offset.Zero,
                                blurRadius = 14f + 12f * ctaPulse
                            )
                        )
                    )
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(NeonGreen.copy(alpha = 0.65f + 0.35f * ctaPulse))
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}
