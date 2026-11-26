package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.OrbitronFontFamily
import com.example.ui.theme.RajdhaniFontFamily
import com.example.ui.theme.StrikeZoneColors
import com.example.ui.theme.VazirmatnFontFamily
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun LoadingScreen(
    onFinished: () -> Unit
) {
    val progress = remember { Animatable(0f) }
    var exiting by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // Staged realistic tactical boot cadence from 0% to 100%
        progress.animateTo(0.24f, tween(420, easing = FastOutSlowInEasing))
        progress.animateTo(0.56f, tween(560, easing = FastOutSlowInEasing))
        progress.animateTo(0.84f, tween(640, easing = FastOutSlowInEasing))
        progress.animateTo(1.00f, tween(480, easing = FastOutSlowInEasing))
        delay(240L)
        exiting = true
        delay(280L)
        onFinished()
    }

    val infinite = rememberInfiniteTransition(label = "loading_anim")
    val radarAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing)),
        label = "radar_angle"
    )
    val counterRotateAngle by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(5200, easing = LinearEasing)),
        label = "counter_rotate"
    )
    val scanY by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "scanline"
    )

    val pct = (progress.value * 100f).roundToInt().coerceIn(0, 100)
    val statusTextEn = when {
        pct < 22 -> "INITIALIZING TACTICAL COMBAT SYSTEMS..."
        pct < 48 -> "LOADING BATTLEFIELD TERRAIN & LIGHTING..."
        pct < 74 -> "ARMING WEAPONS, SKINS & SQUAD AI..."
        pct < 96 -> "CALIBRATING SPATIAL AUDIO & MULTI-TOUCH HUD..."
        else -> "DEPLOYMENT READY • WELCOME, COMMANDER"
    }
    val statusCodeEn = when {
        pct < 22 -> "SYS.BOOT // TACTICAL COMBAT LINK"
        pct < 48 -> "RECON // SATELLITE TERRAIN SYNC"
        pct < 74 -> "ARSENAL // BALLISTICS & SQUAD AI"
        pct < 96 -> "COMMS // TACTICAL AUDIO LINK"
        else -> "DEPLOYMENT // READY FOR COMBAT"
    }

    AnimatedVisibility(
        visible = !exiting,
        exit = fadeOut(tween(260))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF101B2E), Color(0xFF070B12), Color(0xFF04060A))
                    )
                )
                .testTag("loading_screen")
        ) {
            // Animated Tactical Grid + Scanline Backdrop
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 42.dp.toPx()
                var x = 0f
                while (x < size.width) {
                    drawLine(Color(0x0D38BDF8), Offset(x, 0f), Offset(x, size.height), 1f)
                    x += step
                }
                var y = 0f
                while (y < size.height) {
                    drawLine(Color(0x0D38BDF8), Offset(0f, y), Offset(size.width, y), 1f)
                    y += step
                }

                // Moving horizontal tactical scanline
                val lineY = scanY * size.height
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color(0x2838BDF8), Color.Transparent),
                        startY = lineY - 36f,
                        endY = lineY + 36f
                    ),
                    topLeft = Offset(0f, lineY - 36f),
                    size = Size(size.width, 72f)
                )

                // Corner HUD Brackets
                val pad = 18.dp.toPx()
                val brLen = 28.dp.toPx()
                val brColor = Color(0x88F5B82E)
                val sw = 2.5f
                // Top-left
                drawLine(brColor, Offset(pad, pad), Offset(pad + brLen, pad), sw)
                drawLine(brColor, Offset(pad, pad), Offset(pad, pad + brLen), sw)
                // Top-right
                drawLine(brColor, Offset(size.width - pad, pad), Offset(size.width - pad - brLen, pad), sw)
                drawLine(brColor, Offset(size.width - pad, pad), Offset(size.width - pad, pad + brLen), sw)
                // Bottom-left
                drawLine(brColor, Offset(pad, size.height - pad), Offset(pad + brLen, size.height - pad), sw)
                drawLine(brColor, Offset(pad, size.height - pad), Offset(pad, size.height - pad - brLen), sw)
                // Bottom-right
                drawLine(brColor, Offset(size.width - pad, size.height - pad), Offset(size.width - pad - brLen, size.height - pad), sw)
                drawLine(brColor, Offset(size.width - pad, size.height - pad), Offset(size.width - pad, size.height - pad - brLen), sw)
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top badge
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xAA0D1522))
                        .border(1.dp, Color(0x4438BDF8), RoundedCornerShape(999.dp))
                        .padding(horizontal = 14.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "STRIKEZONE 1.0.0 BETA",
                        fontFamily = RajdhaniFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = StrikeZoneColors.Cyan
                    )
                    Text("•", color = StrikeZoneColors.Gold, fontSize = 11.sp)
                    Text(
                        text = statusCodeEn,
                        fontFamily = RajdhaniFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        color = StrikeZoneColors.TextSecondary
                    )
                }

                // Center Emblem: Rotating Tactical Radar + Reticle + Brand Title
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier.size(138.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val c = Offset(size.width * 0.5f, size.height * 0.5f)
                            val rOuter = size.minDimension * 0.46f
                            val rMid = rOuter * 0.74f
                            val rInner = rOuter * 0.46f

                            // Outer glowing sweep track
                            drawCircle(Color(0x2238BDF8), rOuter, c, style = Stroke(width = 2.dp.toPx()))
                            drawArc(
                                color = StrikeZoneColors.Gold,
                                startAngle = -90f,
                                sweepAngle = 360f * progress.value,
                                useCenter = false,
                                topLeft = Offset(c.x - rOuter, c.y - rOuter),
                                size = Size(rOuter * 2f, rOuter * 2f),
                                style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round)
                            )

                            // Rotating radar sweep sector
                            rotate(radarAngle, c) {
                                drawArc(
                                    brush = Brush.sweepGradient(
                                        colors = listOf(Color.Transparent, Color(0x5538BDF8), Color(0xAA38BDF8))
                                    ),
                                    startAngle = -60f,
                                    sweepAngle = 60f,
                                    useCenter = true,
                                    topLeft = Offset(c.x - rMid, c.y - rMid),
                                    size = Size(rMid * 2f, rMid * 2f)
                                )
                                val rad = Math.toRadians(0.0)
                                drawLine(
                                    color = StrikeZoneColors.Cyan,
                                    start = c,
                                    end = Offset(c.x + (cos(rad) * rMid).toFloat(), c.y + (sin(rad) * rMid).toFloat()),
                                    strokeWidth = 2.dp.toPx()
                                )
                            }

                            // Counter-rotating segmented tactical ring
                            rotate(counterRotateAngle, c) {
                                for (i in 0 until 6) {
                                    drawArc(
                                        color = if (i % 2 == 0) StrikeZoneColors.Gold else StrikeZoneColors.Cyan,
                                        startAngle = i * 60f + 10f,
                                        sweepAngle = 34f,
                                        useCenter = false,
                                        topLeft = Offset(c.x - rInner, c.y - rInner),
                                        size = Size(rInner * 2f, rInner * 2f),
                                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                                    )
                                }
                            }

                            // Center crosshair dot
                            drawCircle(Color(0x33F5B82E), 10.dp.toPx(), c)
                            drawCircle(StrikeZoneColors.Gold, 3.5.dp.toPx(), c)
                        }

                        Text(
                            text = "$pct%",
                            fontFamily = OrbitronFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 21.sp,
                            color = Color.White,
                            modifier = Modifier.testTag("loading_progress_text")
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "STRIKEZONE ",
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 26.sp,
                                color = Color.White
                            )
                            Text(
                                text = "OPS",
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 26.sp,
                                color = StrikeZoneColors.Gold
                            )
                        }
                        Text(
                            text = "3D TACTICAL FIRST-PERSON COMBAT",
                            fontFamily = RajdhaniFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = StrikeZoneColors.TextSecondary
                        )
                    }
                }

                // Bottom Progress Bar + Dynamic Status + Developer Credit
                Column(
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = statusTextEn,
                            fontFamily = RajdhaniFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = StrikeZoneColors.Gold
                        )
                        Text(
                            text = "$pct / 100%",
                            fontFamily = OrbitronFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = StrikeZoneColors.Cyan
                        )
                    }

                    // Segmented Glowing Progress Bar
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color(0xFF0E1726))
                            .border(1.dp, Color(0x4438BDF8), RoundedCornerShape(7.dp))
                    ) {
                        val fillW = (size.width * progress.value).coerceIn(0f, size.width)
                        if (fillW > 2f) {
                            drawRoundRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(StrikeZoneColors.GoldOrange, StrikeZoneColors.Gold, StrikeZoneColors.Cyan)
                                ),
                                topLeft = Offset.Zero,
                                size = Size(fillW, size.height),
                                cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx())
                            )
                        }
                        // Tactical tick dividers
                        val segments = 20
                        val segW = size.width / segments
                        for (i in 1 until segments) {
                            val sx = i * segW
                            drawLine(Color(0x88070B12), Offset(sx, 0f), Offset(sx, size.height), 1.5.dp.toPx())
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "CREATED BY REZA ZENDEDEL",
                        fontFamily = RajdhaniFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = StrikeZoneColors.TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
