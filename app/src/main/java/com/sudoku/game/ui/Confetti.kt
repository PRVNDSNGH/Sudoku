package com.sudoku.game.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.random.Random

private class Piece(
    val x: Float, val offset: Float, val speed: Float,
    val w: Float, val h: Float, val spin: Float, val color: Color,
)

private val confettiColors = listOf(
    Color(0xFFFFC107), Color(0xFFFF5C8A), Color(0xFF4DD0E1),
    Color(0xFF9CCC65), Color(0xFFB39DDB), Color(0xFFFFFFFF),
)

/** Endless falling confetti, drawn on one canvas and driven by a single animation clock. */
@Composable
fun Confetti(modifier: Modifier = Modifier.fillMaxSize(), count: Int = 70) {
    val pieces = remember {
        val r = Random(7)
        List(count) {
            Piece(
                x = r.nextFloat(), offset = r.nextFloat(), speed = 0.6f + r.nextFloat() * 0.8f,
                w = 6f + r.nextFloat() * 8f, h = 12f + r.nextFloat() * 10f,
                spin = (r.nextFloat() - 0.5f) * 720f, color = confettiColors[r.nextInt(confettiColors.size)],
            )
        }
    }
    val t by rememberInfiniteTransition(label = "confetti").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Restart),
        label = "t",
    )
    Canvas(modifier) {
        val dens = density
        for (p in pieces) {
            val prog = (t * p.speed + p.offset) % 1f
            val cx = p.x * size.width + kotlin.math.sin(prog * 12f + p.offset * 6f) * 18f * dens
            val cy = -40f + prog * (size.height + 80f)
            rotate(degrees = prog * p.spin, pivot = Offset(cx, cy)) {
                drawRect(p.color, Offset(cx - p.w * dens / 2, cy - p.h * dens / 2), Size(p.w * dens, p.h * dens))
            }
        }
    }
}
