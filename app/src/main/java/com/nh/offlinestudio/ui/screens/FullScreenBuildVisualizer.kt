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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nh.offlinestudio.runtime.BuildLiveState
import com.nh.offlinestudio.runtime.LiveBuildSnapshot
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun FullScreenBuildVisualizer(
    snapshot: LiveBuildSnapshot,
    fallbackProjectName: String,
    onDismiss: () -> Unit,
    onCancelBuild: () -> Unit,
    onInstallApk: (File) -> Unit,
    onShareApk: (File) -> Unit,
) {
    val stageColors = listOf(
        Color(0xFF06B6D4), // ZIP
        Color(0xFF8B5CF6), // Kotlin
        Color(0xFFF59E0B), // AAPT2
        Color(0xFFEC4899), // D8
        Color(0xFF10B981), // APK
    )
    val stageLabels = listOf("ZIP", "KOTLIN", "AAPT2", "D8 DEX", "APK")
    val activeIdx = snapshot.buildStage.coerceIn(0, 4)
    val activeColor = stageColors[activeIdx]
    val isSuccess = !snapshot.isBuilding && snapshot.lastBuildResult?.success == true
    val isFailed = !snapshot.isBuilding && snapshot.lastBuildResult != null && !snapshot.lastBuildResult.success
    val statusColor = when {
        isSuccess -> Color(0xFF10B981)
        isFailed -> Color(0xFFEF4444)
        else -> activeColor
    }

    val infinite = rememberInfiniteTransition(label = "fullscreen_build_motion")
    val flowPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "fs_flow",
    )
    val orbitDeg by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "fs_orbit",
    )
    val animProgress by animateFloatAsState(
        targetValue = snapshot.buildProgress.coerceIn(0f, 1f),
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "fs_prog",
    )

    val projectName = snapshot.projectName.ifBlank { fallbackProjectName.ifBlank { "Project" } }
    val activeFile = snapshot.activeFileName.ifBlank {
        when (activeIdx) {
            0 -> "build.gradle.kts"
            1 -> "MainActivity.kt"
            2 -> "AndroidManifest.xml"
            3 -> "classes.dex"
            else -> if (snapshot.isRelease) "app-release.apk" else "app-debug.apk"
        }
    }
    val activeTask = snapshot.activeTaskName.ifBlank { BuildLiveState.stageLabel(activeIdx) }
    val outputApkName = snapshot.lastBuildResult?.apkFile?.name
        ?: if (snapshot.isRelease) "app-release.apk" else "app-debug.apk"

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF070C18), Color(0xFF0F172A), Color(0xFF070C18))
                    )
                ),
        ) {
            // Subtle colourful background aura
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(statusColor.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.28f),
                        radius = size.width * 0.72f,
                    ),
                    radius = size.width * 0.72f,
                    center = Offset(size.width * 0.5f, size.height * 0.28f),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            ) {
                // Header Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "NH Android Studio",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            text = buildString {
                                append(if (snapshot.isBuilding) "LIVE BUILD • " else if (isSuccess) "COMPLETE • " else if (isFailed) "FAILED • " else "READY • ")
                                append(if (snapshot.isRelease) "RELEASE" else "DEBUG")
                                append(" • ")
                                append(if (snapshot.offlineMode) "OFFLINE" else "SYNC")
                            },
                            color = statusColor,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                        ) {
                            Text(
                                text = "${(animProgress * 100).toInt()}% • ${"%.1f".format(snapshot.elapsedSec)}s",
                                color = Color.White,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.5.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.1f)),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Minimize", tint = Color.White)
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Flow Map Card ("Kahan se Kahan Tak")
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF0F172A).copy(alpha = 0.9f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "LIVE DATA FLOW  •  ${snapshot.completedTaskCount} tasks processed",
                            color = Color(0xFF94A3B8),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(10.dp))

                        // 2-column animated flow: Source -> Active File -> Task -> Output APK
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FlowEndpointBox(
                                icon = Icons.Rounded.FolderZip,
                                caption = "SOURCE",
                                title = projectName,
                                accent = stageColors[0],
                                modifier = Modifier.weight(1f),
                            )
                            FlowConnectorArrow(
                                color = stageColors[1],
                                phase = flowPhase,
                                active = snapshot.isBuilding,
                            )
                            FlowEndpointBox(
                                icon = Icons.Rounded.Android,
                                caption = "TARGET",
                                title = outputApkName,
                                accent = stageColors[4],
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Spacer(Modifier.height(12.dp))

                        // Big Animated Bezier Stage Canvas
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(138.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF090E1B)),
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val w = size.width
                                val h = size.height
                                val cy = h * 0.48f
                                val padX = 28.dp.toPx()
                                val span = (w - padX * 2f).coerceAtLeast(1f)
                                val pts = List(5) { idx ->
                                    val wave = if (snapshot.isBuilding) {
                                        sin((flowPhase * 2 * PI + idx * 0.9).toDouble()).toFloat() * 4.dp.toPx()
                                    } else 0f
                                    Offset(padX + span * (idx / 4f), cy + wave)
                                }

                                // Curved neon cables between stages
                                for (i in 0 until 4) {
                                    val p0 = pts[i]
                                    val p1 = pts[i + 1]
                                    val done = isSuccess || activeIdx > i
                                    val segActive = snapshot.isBuilding && activeIdx == i
                                    val ctrlY = if (i % 2 == 0) cy - 22.dp.toPx() else cy + 22.dp.toPx()
                                    val path = Path().apply {
                                        moveTo(p0.x, p0.y)
                                        quadraticBezierTo((p0.x + p1.x) / 2f, ctrlY, p1.x, p1.y)
                                    }
                                    if (done || segActive) {
                                        drawPath(
                                            path = path,
                                            brush = Brush.linearGradient(
                                                colors = listOf(stageColors[i], stageColors[i + 1]),
                                                start = p0,
                                                end = p1,
                                            ),
                                            style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round),
                                        )
                                        if (snapshot.isBuilding) {
                                            val t = flowPhase
                                            val inv = 1f - t
                                            val mx = inv * inv * p0.x + 2 * inv * t * ((p0.x + p1.x) / 2f) + t * t * p1.x
                                            val my = inv * inv * p0.y + 2 * inv * t * ctrlY + t * t * p1.y
                                            drawCircle(color = Color.White, radius = 3.8.dp.toPx(), center = Offset(mx, my))
                                            drawCircle(color = stageColors[i + 1].copy(alpha = 0.55f), radius = 7.dp.toPx(), center = Offset(mx, my))
                                        }
                                    } else {
                                        drawPath(
                                            path = path,
                                            color = Color(0xFF1E293B),
                                            style = Stroke(
                                                width = 2.dp.toPx(),
                                                cap = StrokeCap.Round,
                                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f),
                                            ),
                                        )
                                    }
                                }

                                // 5 glowing nodes
                                val rNode = 14.dp.toPx()
                                pts.forEachIndexed { idx, pt ->
                                    val col = stageColors[idx]
                                    val done = isSuccess || activeIdx > idx
                                    val active = snapshot.isBuilding && activeIdx == idx
                                    if (active || (isSuccess && idx == 4)) {
                                        val orbitR = rNode + 8.dp.toPx()
                                        drawArc(
                                            color = col,
                                            startAngle = orbitDeg,
                                            sweepAngle = 220f,
                                            useCenter = false,
                                            topLeft = Offset(pt.x - orbitR, pt.y - orbitR),
                                            size = Size(orbitR * 2f, orbitR * 2f),
                                            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
                                        )
                                        for (sp in 0..5) {
                                            val ang = (orbitDeg + sp * 60f) * PI / 180.0
                                            drawCircle(
                                                color = stageColors[sp % 5].copy(alpha = 0.7f),
                                                radius = 2.2.dp.toPx(),
                                                center = Offset(
                                                    pt.x + cos(ang).toFloat() * (orbitR + 4.dp.toPx()),
                                                    pt.y + sin(ang).toFloat() * (orbitR + 4.dp.toPx()),
                                                ),
                                            )
                                        }
                                    }
                                    drawCircle(
                                        color = if (done || active) col else Color(0xFF1E293B),
                                        radius = rNode,
                                        center = pt,
                                    )
                                    if (done) {
                                        val check = Path().apply {
                                            moveTo(pt.x - 5.dp.toPx(), pt.y + 0.5.dp.toPx())
                                            lineTo(pt.x - 1.dp.toPx(), pt.y + 4.5.dp.toPx())
                                            lineTo(pt.x + 5.5.dp.toPx(), pt.y - 4.dp.toPx())
                                        }
                                        drawPath(check, Color.White, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round))
                                    } else if (active) {
                                        drawCircle(Color.White, 4.5.dp.toPx(), pt)
                                    }
                                }

                                // Rainbow Bottom Bar
                                val barY = h - 10.dp.toPx()
                                val barX = 14.dp.toPx()
                                val barW = w - 28.dp.toPx()
                                drawRoundRect(
                                    color = Color(0xFF1E293B),
                                    topLeft = Offset(barX, barY),
                                    size = Size(barW, 5.dp.toPx()),
                                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                                )
                                val fw = (barW * animProgress).coerceIn(0f, barW)
                                if (fw > 2f) {
                                    drawRoundRect(
                                        brush = Brush.horizontalGradient(stageColors, barX, barX + barW),
                                        topLeft = Offset(barX, barY),
                                        size = Size(fw, 5.dp.toPx()),
                                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            stageLabels.forEachIndexed { i, lbl ->
                                Text(
                                    text = lbl,
                                    color = if (i <= activeIdx || isSuccess) stageColors[i] else Color(0xFF64748B),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    fontWeight = if (i == activeIdx) FontWeight.ExtraBold else FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Hero Active File & Code Name Readout
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = statusColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.InsertDriveFile,
                                contentDescription = null,
                                tint = statusColor,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "ACTIVE FILE",
                                color = statusColor,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = activeFile,
                            color = Color.White,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Code,
                                contentDescription = null,
                                tint = Color(0xFFCBD5E1),
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = activeTask,
                                color = Color(0xFFCBD5E1),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                Text(
                    text = "LIVE PIPELINE TIMELINE",
                    color = Color(0xFF94A3B8),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(6.dp))

                // Scrollable Recent File & Code Events
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    val events = snapshot.flowEvents.asReversed()
                    items(events, key = { it.id }) { evt ->
                        val col = stageColors[evt.stage.coerceIn(0, 4)]
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF0F172A).copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, col.copy(alpha = 0.25f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(col),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = evt.label,
                                        color = Color.White,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = evt.detail,
                                        color = Color(0xFF94A3B8),
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = "${"%.1f".format(evt.elapsedSec)}s",
                                    color = col,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Bottom Action Bar
                val apkFile = snapshot.lastBuildResult?.apkFile
                if (isSuccess && apkFile != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onInstallApk(apkFile) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF10B981),
                                contentColor = Color.White,
                            ),
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Install APK", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { onShareApk(apkFile) },
                            modifier = Modifier.height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                } else if (snapshot.isBuilding) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                        ) {
                            Text("Run in Background", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = onCancelBuild,
                            modifier = Modifier.height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFEF4444),
                                contentColor = Color.White,
                            ),
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Stop", fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color(0xFF0F172A),
                        ),
                    ) {
                        Text("Back to Studio", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun FlowEndpointBox(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    caption: String,
    title: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Column {
                Text(caption, color = accent, fontFamily = FontFamily.Monospace, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun FlowConnectorArrow(
    color: Color,
    phase: Float,
    active: Boolean,
) {
    Canvas(
        modifier = Modifier
            .width(34.dp)
            .height(20.dp)
            .padding(horizontal = 4.dp),
    ) {
        val cy = size.height / 2f
        drawLine(
            color = color.copy(alpha = 0.45f),
            start = Offset(0f, cy),
            end = Offset(size.width, cy),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), if (active) -phase * 22f else 0f),
        )
        if (active) {
            drawCircle(
                color = Color.White,
                radius = 2.6.dp.toPx(),
                center = Offset(size.width * phase, cy),
            )
        }
    }
}
