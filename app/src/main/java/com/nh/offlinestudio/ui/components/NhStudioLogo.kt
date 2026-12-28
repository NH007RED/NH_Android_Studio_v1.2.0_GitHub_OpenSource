package com.nh.offlinestudio.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun NhStudioLogo(
    isDark: Boolean,
    size: Dp = 112.dp,
    modifier: Modifier = Modifier,
) {
    val ink = if (isDark) Color(0xFFFFFFFF) else Color(0xFF111111)
    val innerTop = if (isDark) Color(0xFF111111) else Color(0xFFFFFFFF)
    val innerBottom = if (isDark) Color(0xFF6B6B6B) else Color(0xFFBDBDBD)

    Canvas(modifier = modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val maxR = this.size.minDimension * 0.48f
        val step = 7.dp.toPx()
        var y = 0f
        while (y <= this.size.height) {
            var x = 0f
            while (x <= this.size.width) {
                val dist = hypot(x - cx, y - cy)
                if (dist > maxR * 0.42f && dist < maxR) {
                    val norm = 1f - ((dist - maxR * 0.42f) / (maxR * 0.58f))
                    val angle = atan2(y - cy, x - cx) + 1.5708f
                    val len = 2.4.dp.toPx() * norm
                    drawLine(
                        color = ink.copy(alpha = (norm * 0.35f).coerceIn(0f, 0.35f)),
                        start = Offset(x - cos(angle) * len, y - sin(angle) * len),
                        end = Offset(x + cos(angle) * len, y + sin(angle) * len),
                        strokeWidth = 1.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                x += step
            }
            y += step
        }

        val rw = this.size.width * 0.34f
        val rh = this.size.height * 0.44f
        val left = cx - rw / 2f
        val top = cy - rh / 2f
        drawRect(color = ink, topLeft = Offset(left, top), size = Size(rw, rh))

        val pad = rw * 0.19f
        val iw = rw - pad * 2f
        val ih = rh - pad * 2f
        drawRect(color = innerTop, topLeft = Offset(left + pad, top + pad), size = Size(iw, ih * 0.42f))
        drawRect(color = innerBottom, topLeft = Offset(left + pad, top + pad + ih * 0.42f), size = Size(iw, ih * 0.58f))
    }
}
