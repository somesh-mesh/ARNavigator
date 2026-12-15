package com.somesh.arnav.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.somesh.arnav.data.DeviceOrientation
import com.somesh.arnav.data.LatLng
import com.somesh.arnav.nav.ArPath
import com.somesh.arnav.nav.Enu
import com.somesh.arnav.nav.ScreenPoint
import com.somesh.arnav.ui.theme.ArColors

/**
 * "Sensor AR" layer over the camera image: a flowing trail of dots on the ground along the
 * route, chevrons painted on the ground at the next turn, and a pin over the destination.
 * Everything is placed from GPS + phone orientation, so it wobbles with GPS error, but it
 * needs no ARCore.
 */
@Composable
fun GroundOverlay(
    user: LatLng,
    points: List<LatLng>,
    targetIndex: Int,
    turnPointIndex: Int?,
    destination: LatLng,
    orientation: DeviceOrientation,
    fovDeg: Float,
    modifier: Modifier = Modifier,
) {
    val flow = rememberInfiniteTransition(label = "trail")
    val phase by flow.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "phase",
    )
    val pulse by flow.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
        label = "pulse",
    )

    Canvas(modifier) {
        val f = focalPx(fovDeg, size.width, size.height)
        val cx = size.width / 2
        val cy = size.height / 2
        fun proj(p: Enu, up: Double = -ArPath.CAMERA_HEIGHT_M) =
            ArPath.project(p, orientation.rotation, orientation.declinationDeg, f, cx, cy, up)

        // 1. Turn chevrons on the ground (drawn first so dots sit on top).
        if (turnPointIndex != null && turnPointIndex < points.lastIndex) {
            val turnAt = ArPath.toEnu(user, points[turnPointIndex])
            val after = ArPath.toEnu(user, points[turnPointIndex + 1])
            val outBearing = ArPath.bearing(turnAt, after)
            for (k in 0..2) {
                val c = ArPath.offset(turnAt, outBearing, 1.5 + k * 2.6)
                val poly = ArPath.chevron(c, outBearing).map { proj(it) }
                if (poly.any { it == null }) continue
                drawGroundPolygon(poly.filterNotNull(), ArColors.Amber.copy(alpha = 0.55f + 0.35f * pulse))
            }
        }

        // 2. Flowing dot trail.
        val dots = ArPath.dots(user, points, targetIndex, spacingM = DOT_SPACING_M, maxM = TRAIL_M, phase = phase.toDouble())
        for (d in dots.asReversed()) { // far to near, so near dots overlap far ones
            val s = proj(d.pos) ?: continue
            if (s.x < -100 || s.x > size.width + 100 || s.y < -100 || s.y > size.height + 100) continue
            val r = (f * DOT_RADIUS_M / s.depthM).coerceIn(2f, 46f)
            val fade = (1.0 - d.alongM / TRAIL_M).toFloat().coerceIn(0f, 1f)
            drawDot(s, r, fade)
        }

        // 3. Destination pin floating above the destination.
        val dest = ArPath.toEnu(user, destination)
        proj(dest, up = -ArPath.CAMERA_HEIGHT_M + 1.6)?.let { top ->
            val h = (f * 1.2f / top.depthM).coerceIn(28f, 140f)
            drawDestinationPin(Offset(top.x, top.y), h, pulse)
        }
    }
}

private fun DrawScope.drawDot(s: ScreenPoint, r: Float, fade: Float) {
    val center = Offset(s.x, s.y)
    drawCircle(
        brush = Brush.radialGradient(
            listOf(ArColors.Mint.copy(alpha = 0.45f * fade), Color.Transparent),
            center = center, radius = r * 2.4f,
        ),
        radius = r * 2.4f, center = center,
    )
    drawCircle(ArColors.Mint.copy(alpha = 0.95f * fade), r, center)
    drawCircle(Color.White.copy(alpha = 0.85f * fade), r * 0.42f, center)
}

private fun DrawScope.drawGroundPolygon(pts: List<ScreenPoint>, color: Color) {
    val path = Path().apply {
        moveTo(pts[0].x, pts[0].y)
        for (p in pts.drop(1)) lineTo(p.x, p.y)
        close()
    }
    drawPath(path, color)
    drawPath(path, Color.White.copy(alpha = 0.7f), style = Stroke(width = 3f))
}

private fun DrawScope.drawDestinationPin(tip: Offset, h: Float, pulse: Float) {
    val r = h * 0.32f
    val c = Offset(tip.x, tip.y - h + r)
    // Halo on the ground below the pin.
    drawCircle(ArColors.Coral.copy(alpha = 0.25f * (1 - pulse)), r * (1.2f + pulse), Offset(tip.x, tip.y))
    val body = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(c.x - r * 0.88f, c.y + r * 0.48f)
        lineTo(c.x + r * 0.88f, c.y + r * 0.48f)
        close()
    }
    drawPath(body, ArColors.Coral)
    drawCircle(ArColors.Coral, r, c)
    drawCircle(Color.White, r * 0.42f, c)
}

private const val DOT_SPACING_M = 1.6
private const val DOT_RADIUS_M = 0.16f
private const val TRAIL_M = 40.0
