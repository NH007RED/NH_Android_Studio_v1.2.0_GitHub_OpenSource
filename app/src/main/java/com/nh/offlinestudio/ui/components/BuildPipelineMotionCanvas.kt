package com.nh.offlinestudio.ui.components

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nh.offlinestudio.runtime.OfflineBuildResult
import com.nh.offlinestudio.ui.theme.LocalStudioPalette
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun BuildPipelineMotionCanvas(
    isBuilding: Boolean,
    buildStage: Int,
    buildProgress: Float,
    lastBuildResult: OfflineBuildResult?,
    isRelease: Boolean,
    offlineMode: Boolean,
    projectName: String = "",
    activeTaskName: String = "",
    completedTaskCount: Int = 0,
    totalFileCount: Int = 0,
    modifier: Modifier = Modifier,
) {
    val pal = LocalStudioPalette.current
    val isSuccess = !isBuilding && lastBuildResult?.success == true
    val isFailed = !isBuilding && lastBuildResult != null && !lastBuildResult.success

    // Vibrant Studio Stage Palette (Cyan -> Violet -> Amber -> Magenta -> Emerald)
    val stageColors = listOf(
        Color(0xFF06B6D4), // ZIP / Patch
        Color(0xFF8B5CF6), // Kotlin / Compose
        Color(0xFFF59E0B), // AAPT2 Resources
        Color(0xFFEC4899), // D8 Dex
        Color(0xFF10B981), // APK Sign & Package
    )
    val activeAccent = stageColors[buildStage.coerceIn(0, 4)]
    val doneGreen = Color(0xFF10B981)
    val errorRed = pal.errorRed

    var elapsedSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isBuilding) {
        if (isBuilding) {
            val start = System.currentTimeMillis()
            while (true) {
                elapsedSec = (System.currentTimeMillis() - start) / 1000f
                delay(100L)
            }
        }
    }

    val infinite = rememberInfiniteTransition(label = "colorful_build_motion")
    val flowPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "flow_phase",
    )
    val radarAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "radar_angle",
    )
    val pulseScale by infinite.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.55f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse_scale",
    )
    val scanX by infinite.animateFloat(
        initialValue = -0.18f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "scan_x",
    )

    val animatedProgress by animateFloatAsState(
        targetValue = buildProgress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
        label = "smooth_progress",
    )

    val stageShortNames = listOf("ZIP", "KOTLIN", "AAPT2", "D8 DEX", "APK")
    val stageBanner = when {
        isBuilding -> when (buildStage) {
            0 -> "PATCHING ARM64"
            1 -> "COMPILING KOTLIN"
            2 -> "PACKAGING AAPT2"
            3 -> "D8 DEX ENGINE"
            else -> if (isRelease) "SIGNING RELEASE" else "PACKAGING APK"
        }
        isSuccess -> "BUILD COMPLETE"
        isFailed -> "BUILD HALTED"
        else -> "ENGINE READY"
    }

    val liveConnectedText = when {
        isBuilding -> {
            val taskDisplay = activeTaskName.ifBlank {
                when (buildStage) {
                    0 -> "local.properties & aapt2"
                    1 -> ":app:compileKotlin"
                    2 -> ":app:processResources"
                    3 -> ":app:dexBuilder"
                    else -> ":app:packageApk"
                }
            }
            val projPart = projectName.ifBlank { "Project" }
            "$projPart → $taskDisplay"
        }
        isSuccess -> {
            val apkName = lastBuildResult?.apkFile?.name ?: "app.apk"
            "$projectName → $apkName ready"
        }
        isFailed -> "$projectName → failed at ${stageShortNames[buildStage.coerceIn(0, 4)]}"
        else -> {
            if (projectName.isNotBlank()) "$projectName ($totalFileCount files) connected"
            else "Select a project ZIP to connect"
        }
    }

    val trackBg = pal.borderSubtle
    val cardBg = pal.bgSurface
    val dotMatrixColor = pal.textSecondary.copy(alpha = 0.13f)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = BorderStroke(
            1.dp,
            when {
                isBuilding -> activeAccent.copy(alpha = 0.55f)
                isSuccess -> doneGreen.copy(alpha = 0.55f)
                isFailed -> errorRed.copy(alpha = 0.45f)
                else -> pal.borderSubtle
            },
        ),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Top Telemetry HUD Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val dotColor = when {
                        isBuilding -> activeAccent
                        isSuccess -> doneGreen
                        isFailed -> errorRed
                        else -> stageColors[0]
                    }
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(dotColor.copy(alpha = if (isBuilding) (1.35f - pulseScale * 0.5f).coerceIn(0.35f, 1f) else 1f)),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = stageBanner,
                        color = if (isBuilding) activeAccent else pal.textPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.sp,
                        letterSpacing = 0.6.sp,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isBuilding) activeAccent.copy(alpha = 0.14f) else pal.bgCard,
                        border = BorderStroke(1.dp, if (isBuilding) activeAccent.copy(alpha = 0.4f) else pal.borderSubtle),
                    ) {
                        Text(
                            text = buildString {
                                append(if (isRelease) "REL" else "DBG")
                                append(" • ")
                                append(if (offlineMode) "OFFLINE" else "SYNC")
                            },
                            color = if (isBuilding) activeAccent else pal.textSecondary,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.5.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    val timerText = when {
                        isBuilding -> "${"%.1f".format(elapsedSec)}s"
                        lastBuildResult != null -> "${"%.1f".format(lastBuildResult.durationSec)}s"
                        else -> "ARM64"
                    }
                    Text(
                        text = timerText,
                        color = pal.textPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Colourful Motion Graphics Pipeline Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(118.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(pal.bgCard),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val centerY = h * 0.44f

                    // 1. Subtle Halftone Grid
                    val gridStep = 14.dp.toPx()
                    var gx = gridStep * 0.7f
                    while (gx < w) {
                        var gy = gridStep * 0.7f
                        while (gy < h) {
                            drawCircle(
                                color = dotMatrixColor,
                                radius = 1.05.dp.toPx(),
                                center = Offset(gx, gy),
                            )
                            gy += gridStep
                        }
                        gx += gridStep
                    }

                    // 2. Colourful Scanning Sweep Beam while building
                    if (isBuilding) {
                        val beamCenter = w * scanX
                        val beamHalf = w * 0.18f
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    activeAccent.copy(alpha = 0.14f),
                                    Color.Transparent,
                                ),
                                startX = beamCenter - beamHalf,
                                endX = beamCenter + beamHalf,
                            ),
                            topLeft = Offset(beamCenter - beamHalf, 0f),
                            size = Size(beamHalf * 2f, h),
                        )
                    }

                    // 3. 5 Node Positions
                    val padX = 28.dp.toPx()
                    val usableW = (w - padX * 2f).coerceAtLeast(1f)
                    val nodePoints = List(5) { idx ->
                        val frac = idx / 4f
                        val waveY = if (isBuilding) {
                            sin((flowPhase * 2f * PI + idx * 0.95).toDouble()).toFloat() * 2.5.dp.toPx()
                        } else 0f
                        Offset(padX + usableW * frac, centerY + waveY)
                    }

                    // 4. Ambient Colourful Glow behind active / completed node
                    val focusIdx = when {
                        isBuilding -> buildStage.coerceIn(0, 4)
                        isSuccess -> 4
                        isFailed -> buildStage.coerceIn(0, 4)
                        else -> 0
                    }
                    val focusPt = nodePoints[focusIdx]
                    val focusColor = when {
                        isFailed -> errorRed
                        isSuccess -> doneGreen
                        else -> stageColors[focusIdx]
                    }
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(focusColor.copy(alpha = 0.24f), Color.Transparent),
                            center = focusPt,
                            radius = 44.dp.toPx(),
                        ),
                        radius = 44.dp.toPx(),
                        center = focusPt,
                    )

                    // 5. Animated Wire Connector from Active Node down to Live File/Task HUD
                    val cableTarget = Offset(w * 0.5f, h - 13.dp.toPx())
                    val cablePath = Path().apply {
                        moveTo(focusPt.x, focusPt.y + 12.dp.toPx())
                        cubicTo(
                            focusPt.x, centerY + 34.dp.toPx(),
                            cableTarget.x, centerY + 26.dp.toPx(),
                            cableTarget.x, cableTarget.y,
                        )
                    }
                    drawPath(
                        path = cablePath,
                        color = focusColor.copy(alpha = if (isBuilding) 0.55f else 0.25f),
                        style = Stroke(
                            width = 1.8.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), -flowPhase * 28f),
                        ),
                    )
                    // Travelling pulse dot down the connector wire
                    if (isBuilding) {
                        val t = flowPhase
                        val bx = focusPt.x + (cableTarget.x - focusPt.x) * t
                        val by = (focusPt.y + 12.dp.toPx()) + (cableTarget.y - (focusPt.y + 12.dp.toPx())) * t
                        drawCircle(color = focusColor, radius = 2.6.dp.toPx(), center = Offset(bx, by))
                    }

                    // 6. Multi-Color Pipeline Segments + Comet Energy Packets
                    for (i in 0 until 4) {
                        val p0 = nodePoints[i]
                        val p1 = nodePoints[i + 1]
                        val c0 = stageColors[i]
                        val c1 = stageColors[i + 1]
                        val segmentDone = isSuccess || (buildStage > i)
                        val segmentActive = isBuilding && buildStage == i

                        if (segmentDone || segmentActive) {
                            drawLine(
                                brush = Brush.linearGradient(
                                    colors = listOf(c0, c1),
                                    start = p0,
                                    end = p1,
                                ),
                                start = p0,
                                end = p1,
                                strokeWidth = if (segmentDone) 3.4.dp.toPx() else 2.6.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        } else {
                            drawLine(
                                color = trackBg,
                                start = p0,
                                end = p1,
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }

                        // Glowing comet packets with fading tails
                        if (isBuilding && (segmentDone || i == buildStage)) {
                            for (pkt in 0..1) {
                                val t = (flowPhase + pkt * 0.5f) % 1f
                                for (tail in 0..3) {
                                    val tt = (t - tail * 0.055f).coerceIn(0f, 1f)
                                    val px = p0.x + (p1.x - p0.x) * tt
                                    val py = p0.y + (p1.y - p0.y) * tt
                                    val alpha = (1f - tail * 0.24f).coerceIn(0.15f, 1f)
                                    val r = (3.4f - tail * 0.6f).dp.toPx()
                                    drawCircle(
                                        color = c1.copy(alpha = alpha),
                                        radius = r,
                                        center = Offset(px, py),
                                    )
                                }
                            }
                        }
                    }

                    // 7. Render 5 Colourful Stage Nodes
                    val nodeRadius = 11.5.dp.toPx()
                    nodePoints.forEachIndexed { idx, pt ->
                        val stageCol = stageColors[idx]
                        val nodeDone = isSuccess || buildStage > idx
                        val nodeActive = isBuilding && buildStage == idx
                        val nodeFailed = isFailed && buildStage == idx

                        if (nodeActive) {
                            val haloAlpha = (1.55f - pulseScale).coerceIn(0f, 0.6f)
                            drawCircle(
                                color = stageCol.copy(alpha = haloAlpha * 0.45f),
                                radius = nodeRadius * (1.25f + (pulseScale - 0.85f) * 1.15f),
                                center = pt,
                            )
                            val orbitR = nodeRadius + 6.5.dp.toPx()
                            drawArc(
                                color = stageCol,
                                startAngle = radarAngle,
                                sweepAngle = 230f,
                                useCenter = false,
                                topLeft = Offset(pt.x - orbitR, pt.y - orbitR),
                                size = Size(orbitR * 2f, orbitR * 2f),
                                style = Stroke(
                                    width = 2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f),
                                ),
                            )
                            val outerOrbitR = nodeRadius + 10.5.dp.toPx()
                            drawArc(
                                color = stageColors[(idx + 1) % 5].copy(alpha = 0.55f),
                                startAngle = -radarAngle * 1.4f,
                                sweepAngle = 140f,
                                useCenter = false,
                                topLeft = Offset(pt.x - outerOrbitR, pt.y - outerOrbitR),
                                size = Size(outerOrbitR * 2f, outerOrbitR * 2f),
                                style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round),
                            )
                        } else if (isSuccess && idx == 4) {
                            val burstAlpha = (1.55f - pulseScale).coerceIn(0f, 0.7f)
                            drawCircle(
                                color = doneGreen.copy(alpha = burstAlpha * 0.45f),
                                radius = nodeRadius * (1.15f + (pulseScale - 0.85f) * 1.25f),
                                center = pt,
                                style = Stroke(width = 2.dp.toPx()),
                            )
                            for (sp in 0 until 8) {
                                val ang = (sp * 45f + radarAngle * 0.4f) * (PI / 180.0)
                                val dist = nodeRadius + 5.dp.toPx() + (pulseScale - 0.85f) * 11.dp.toPx()
                                val sx = pt.x + cos(ang).toFloat() * dist
                                val sy = pt.y + sin(ang).toFloat() * dist
                                drawCircle(
                                    color = stageColors[sp % stageColors.size].copy(alpha = burstAlpha),
                                    radius = 2.1.dp.toPx(),
                                    center = Offset(sx, sy),
                                )
                            }
                        } else if (nodeFailed) {
                            drawCircle(
                                color = errorRed.copy(alpha = 0.25f),
                                radius = nodeRadius + 7.dp.toPx(),
                                center = pt,
                            )
                        }

                        val fill = when {
                            nodeDone -> stageCol
                            nodeFailed -> errorRed
                            nodeActive -> stageCol
                            else -> cardBg
                        }
                        drawCircle(color = fill, radius = nodeRadius, center = pt)
                        if (!nodeDone && !nodeActive && !nodeFailed) {
                            drawCircle(
                                color = stageCol.copy(alpha = 0.4f),
                                radius = nodeRadius,
                                center = pt,
                                style = Stroke(width = 1.6.dp.toPx()),
                            )
                        }

                        when {
                            nodeDone -> {
                                val checkPath = Path().apply {
                                    moveTo(pt.x - 4.2.dp.toPx(), pt.y + 0.5.dp.toPx())
                                    lineTo(pt.x - 1.dp.toPx(), pt.y + 3.6.dp.toPx())
                                    lineTo(pt.x + 4.6.dp.toPx(), pt.y - 3.1.dp.toPx())
                                }
                                drawPath(
                                    path = checkPath,
                                    color = Color.White,
                                    style = Stroke(width = 2.1.dp.toPx(), cap = StrokeCap.Round),
                                )
                            }
                            nodeActive -> {
                                drawCircle(color = Color.White, radius = 3.8.dp.toPx(), center = pt)
                            }
                            nodeFailed -> {
                                val d = 3.6.dp.toPx()
                                drawLine(Color.White, Offset(pt.x - d, pt.y - d), Offset(pt.x + d, pt.y + d), 2.dp.toPx(), StrokeCap.Round)
                                drawLine(Color.White, Offset(pt.x + d, pt.y - d), Offset(pt.x - d, pt.y + d), 2.dp.toPx(), StrokeCap.Round)
                            }
                            else -> {
                                drawCircle(color = stageCol.copy(alpha = 0.5f), radius = 2.8.dp.toPx(), center = pt)
                            }
                        }
                    }

                    // 8. Multi-Color Rainbow Gradient Shimmer Progress Bar at bottom of Canvas
                    val barH = 5.dp.toPx()
                    val barY = h - 7.5.dp.toPx()
                    val barW = w - 24.dp.toPx()
                    val barX = 12.dp.toPx()
                    drawRoundRect(
                        color = trackBg.copy(alpha = 0.65f),
                        topLeft = Offset(barX, barY),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barH / 2f, barH / 2f),
                    )
                    val filledW = (barW * animatedProgress).coerceIn(0f, barW)
                    if (filledW > 1f) {
                        if (isFailed) {
                            drawRoundRect(
                                color = errorRed,
                                topLeft = Offset(barX, barY),
                                size = Size(filledW, barH),
                                cornerRadius = CornerRadius(barH / 2f, barH / 2f),
                            )
                        } else {
                            drawRoundRect(
                                brush = Brush.horizontalGradient(
                                    colors = stageColors,
                                    startX = barX,
                                    endX = barX + barW,
                                ),
                                topLeft = Offset(barX, barY),
                                size = Size(filledW, barH),
                                cornerRadius = CornerRadius(barH / 2f, barH / 2f),
                            )
                        }
                        if (isBuilding) {
                            val shimmerX = barX + (filledW * flowPhase)
                            drawRoundRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.75f), Color.Transparent),
                                    startX = shimmerX - 20.dp.toPx(),
                                    endX = shimmerX + 20.dp.toPx(),
                                ),
                                topLeft = Offset(barX, barY),
                                size = Size(filledW, barH),
                                cornerRadius = CornerRadius(barH / 2f, barH / 2f),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Stage Labels Row (colour-coded per stage)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                stageShortNames.forEachIndexed { idx, name ->
                    val highlighted = isSuccess || (isBuilding && buildStage == idx) || buildStage > idx
                    Text(
                        text = name,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.5.sp,
                        fontWeight = if (isBuilding && buildStage == idx) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = if (highlighted) stageColors[idx] else pal.textSecondary.copy(alpha = 0.6f),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Live File / Task Connection Telemetry Strip
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = pal.bgCard,
                border = BorderStroke(1.dp, if (isBuilding) activeAccent.copy(alpha = 0.35f) else pal.borderSubtle),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (isFailed) errorRed else if (isSuccess) doneGreen else activeAccent),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = liveConnectedText,
                            color = pal.textPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${completedTaskCount}t • ${(animatedProgress * 100).toInt()}%",
                        color = if (isSuccess) doneGreen else activeAccent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }
    }
}
