package com.nh.offlinestudio.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nh.offlinestudio.runtime.ToolchainStatus
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun StartupMotionScreen(
    toolchain: ToolchainStatus,
    isStatusLoaded: Boolean,
    onFinished: () -> Unit,
) {
    // Vibrant neon studio palette
    val neonCyan = Color(0xFF06B6D4)
    val neonViolet = Color(0xFF8B5CF6)
    val neonAmber = Color(0xFFF59E0B)
    val neonPink = Color(0xFFEC4899)
    val neonEmerald = Color(0xFF10B981)
    val stageColors = listOf(neonCyan, neonViolet, neonAmber, neonPink, neonEmerald)

    val stepChecks = listOf(
        Pair("Storage Access", toolchain.storageReady),
        Pair("Linux ARM64 Runtime", toolchain.linuxReady),
        Pair("OpenJDK 17 • SDK 35 • AAPT2", toolchain.jdkAndSdkReady),
        Pair("Gradle 8.7 Offline Engine", toolchain.gradleReady),
        Pair(
            if (toolchain.ndkReady) "Maven Pack + NDK ${toolchain.ndkVersion}" else "Maven & Compose Cache",
            toolchain.offlinePackReady,
        ),
    )

    var revealedCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(isStatusLoaded) {
        if (!isStatusLoaded) return@LaunchedEffect
        for (i in 1..5) {
            delay(230L)
            revealedCount = i
        }
        delay(520L)
        onFinished()
    }

    val infinite = rememberInfiniteTransition(label = "startup_colorful")
    val orbitAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orbit_angle",
    )
    val auroraShift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "aurora_shift",
    )
    val progressAnim by animateFloatAsState(
        targetValue = revealedCount / 5f,
        animationSpec = tween(260, easing = FastOutSlowInEasing),
        label = "boot_progress",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0B1020),
                        Color(0xFF111827),
                        Color(0xFF0A0F1D),
                    )
                )
            ),
    ) {
        // Animated Colourful Aurora Background Orbs
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(neonCyan.copy(alpha = 0.24f), Color.Transparent),
                    center = Offset(w * (0.2f + auroraShift * 0.15f), h * 0.18f),
                    radius = w * 0.65f,
                ),
                radius = w * 0.65f,
                center = Offset(w * (0.2f + auroraShift * 0.15f), h * 0.18f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(neonViolet.copy(alpha = 0.26f), Color.Transparent),
                    center = Offset(w * (0.85f - auroraShift * 0.18f), h * 0.34f),
                    radius = w * 0.6f,
                ),
                radius = w * 0.6f,
                center = Offset(w * (0.85f - auroraShift * 0.18f), h * 0.34f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(neonEmerald.copy(alpha = 0.18f), Color.Transparent),
                    center = Offset(w * 0.5f, h * (0.84f - auroraShift * 0.06f)),
                    radius = w * 0.62f,
                ),
                radius = w * 0.62f,
                center = Offset(w * 0.5f, h * (0.84f - auroraShift * 0.06f)),
            )

            // Subtle halftone dot matrix
            val step = 22.dp.toPx()
            var gx = step * 0.5f
            while (gx < w) {
                var gy = step * 0.5f
                while (gy < h) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.045f),
                        radius = 1.dp.toPx(),
                        center = Offset(gx, gy),
                    )
                    gy += step
                }
                gx += step
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // Animated Colourful Orbital Emblem
            Box(
                modifier = Modifier.size(148.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val rOuter = size.minDimension * 0.46f
                    val rMid = size.minDimension * 0.36f

                    drawArc(
                        brush = Brush.sweepGradient(stageColors + listOf(neonCyan)),
                        startAngle = orbitAngle,
                        sweepAngle = 260f,
                        useCenter = false,
                        topLeft = Offset(cx - rOuter, cy - rOuter),
                        size = Size(rOuter * 2f, rOuter * 2f),
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = neonEmerald.copy(alpha = 0.65f),
                        startAngle = -orbitAngle * 1.35f,
                        sweepAngle = 150f,
                        useCenter = false,
                        topLeft = Offset(cx - rMid, cy - rMid),
                        size = Size(rMid * 2f, rMid * 2f),
                        style = Stroke(
                            width = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f),
                        ),
                    )

                    // Orbiting colourful satellite dots
                    for (i in 0..4) {
                        val rad = ((orbitAngle + i * 72f) * PI / 180.0)
                        val sx = cx + cos(rad).toFloat() * rOuter
                        val sy = cy + sin(rad).toFloat() * rOuter
                        drawCircle(color = stageColors[i], radius = 4.dp.toPx(), center = Offset(sx, sy))
                    }
                }

                Surface(
                    modifier = Modifier.size(72.dp),
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xFF0F172A),
                    border = BorderStroke(
                        1.5.dp,
                        Brush.linearGradient(listOf(neonCyan, neonViolet, neonPink)),
                    ),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "NH",
                            color = Color.White,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp,
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            Text(
                text = "NH Android Studio",
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.4).sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (revealedCount >= 5 && toolchain.allReady) {
                    "✓ All Systems Verified • Launching Studio"
                } else {
                    "Scanning ARM64 Engine & Local Toolchain..."
                },
                color = if (revealedCount >= 5 && toolchain.allReady) neonEmerald else Color(0xFF94A3B8),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
            )

            Spacer(Modifier.height(26.dp))

            // 5-Step Animated Check Cascade Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF0F172A).copy(alpha = 0.86f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    stepChecks.forEachIndexed { idx, (label, isReady) ->
                        val revealed = idx < revealedCount
                        val active = idx == revealedCount
                        val accent = stageColors[idx]

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            revealed && isReady -> neonEmerald
                                            revealed && !isReady -> neonAmber
                                            active -> accent
                                            else -> Color(0xFF1E293B)
                                        }
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (revealed && isReady) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                } else {
                                    Text(
                                        text = if (revealed) "!" else "${idx + 1}",
                                        color = if (active || revealed) Color.White else Color(0xFF64748B),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = label,
                                color = if (revealed || active) Color.White else Color(0xFF64748B),
                                fontSize = 13.5.sp,
                                fontWeight = if (active || (revealed && isReady)) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = when {
                                    revealed && isReady -> "READY"
                                    revealed && !isReady -> "SETUP"
                                    active -> "CHECK"
                                    else -> "WAIT"
                                },
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    revealed && isReady -> neonEmerald
                                    revealed && !isReady -> neonAmber
                                    active -> accent
                                    else -> Color(0xFF475569)
                                },
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    // Rainbow Animated Progress Bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawRoundRect(
                                color = Color(0xFF1E293B),
                                size = size,
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                            )
                            val fw = (size.width * progressAnim).coerceIn(0f, size.width)
                            if (fw > 2f) {
                                drawRoundRect(
                                    brush = Brush.horizontalGradient(stageColors),
                                    size = Size(fw, size.height),
                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                )
                            }
                        }
                    }
                }
            }

            if (toolchain.ndkReady) {
                Spacer(Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = neonEmerald.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, neonEmerald.copy(alpha = 0.4f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Memory,
                            contentDescription = null,
                            tint = neonEmerald,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "NDK ${toolchain.ndkVersion} • CMake ${toolchain.cmakeVersion}",
                            color = neonEmerald,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}
