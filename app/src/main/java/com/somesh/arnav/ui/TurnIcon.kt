package com.somesh.arnav.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.somesh.arnav.data.Step

/** Kinds of maneuver we draw an icon for. */
enum class Turn { STRAIGHT, SLIGHT_RIGHT, RIGHT, SHARP_RIGHT, UTURN, SLIGHT_LEFT, LEFT, SHARP_LEFT, ARRIVE, DEPART }

fun Step.turn(): Turn = when {
    type == "arrive" -> Turn.ARRIVE
    type == "depart" -> Turn.DEPART
    else -> when (modifier) {
        "slight right" -> Turn.SLIGHT_RIGHT
        "right" -> Turn.RIGHT
        "sharp right" -> Turn.SHARP_RIGHT
        "uturn" -> Turn.UTURN
        "slight left" -> Turn.SLIGHT_LEFT
        "left" -> Turn.LEFT
        "sharp left" -> Turn.SHARP_LEFT
        else -> Turn.STRAIGHT
    }
}

/** A road-sign style turn arrow drawn with strokes. */
@Composable
fun TurnIcon(turn: Turn, color: Color, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val stroke = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (turn) {
            Turn.ARRIVE -> drawPin(color, w)
            Turn.UTURN -> {
                val p = Path().apply {
                    moveTo(w * 0.62f, w * 0.88f)
                    lineTo(w * 0.62f, w * 0.40f)
                    cubicTo(w * 0.62f, w * 0.12f, w * 0.30f, w * 0.12f, w * 0.30f, w * 0.40f)
                    lineTo(w * 0.30f, w * 0.62f)
                }
                drawPath(p, color, style = stroke)
                arrowHead(Offset(w * 0.30f, w * 0.72f), 180f, w, color)
            }
            else -> {
                val angle = when (turn) {
                    Turn.SLIGHT_RIGHT -> 40f; Turn.RIGHT -> 90f; Turn.SHARP_RIGHT -> 135f
                    Turn.SLIGHT_LEFT -> -40f; Turn.LEFT -> -90f; Turn.SHARP_LEFT -> -135f
                    else -> 0f
                }
                val mirror = angle < 0
                scale(if (mirror) -1f else 1f, 1f) {
                    val a = kotlin.math.abs(angle)
                    val elbow = Offset(w * 0.42f, w * 0.48f)
                    val p = Path().apply {
                        moveTo(w * 0.42f, w * 0.92f)
                        lineTo(elbow.x, elbow.y)
                    }
                    val rad = Math.toRadians(a.toDouble())
                    val len = w * 0.34f
                    val end = Offset(
                        elbow.x + (len * kotlin.math.sin(rad)).toFloat(),
                        elbow.y - (len * kotlin.math.cos(rad)).toFloat(),
                    )
                    p.lineTo(end.x, end.y)
                    drawPath(p, color, style = stroke)
                    arrowHead(end, a, w, color)
                }
            }
        }
    }
}

private fun DrawScope.arrowHead(tip: Offset, angleDeg: Float, w: Float, color: Color) {
    rotate(angleDeg, pivot = tip) {
        val head = Path().apply {
            moveTo(tip.x, tip.y - w * 0.12f)
            lineTo(tip.x + w * 0.17f, tip.y + w * 0.10f)
            lineTo(tip.x - w * 0.17f, tip.y + w * 0.10f)
            close()
        }
        drawPath(head, color)
    }
}

private fun DrawScope.drawPin(color: Color, w: Float) {
    val c = Offset(w / 2, w * 0.40f)
    val r = w * 0.28f
    val p = Path().apply {
        moveTo(w / 2, w * 0.94f)
        lineTo(c.x - r * 0.86f, c.y + r * 0.5f)
        lineTo(c.x + r * 0.86f, c.y + r * 0.5f)
        close()
    }
    drawPath(p, color)
    drawCircle(color, r, c)
    drawCircle(Color.Black.copy(alpha = 0.35f), r * 0.40f, c)
}
