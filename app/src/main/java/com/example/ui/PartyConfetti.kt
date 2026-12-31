package com.example.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import com.example.ui.theme.*
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class ConfettiPiece(
    val startXFraction: Float,
    val vx: Float,
    val vy: Float,
    val size: Float,
    val color: Color,
    val spinSpeed: Float,
    val initialAngle: Float,
    val isCircle: Boolean
)

/**
 * Lightweight 60fps pure-Compose celebratory confetti burst overlay.
 * Increment [triggerKey] to fire a fresh 2.2s celebration burst.
 */
@Composable
fun ConfettiBurstOverlay(
    triggerKey: Int,
    modifier: Modifier = Modifier
) {
    if (triggerKey <= 0) return

    val progress = remember(triggerKey) { Animatable(0f) }
    val palette = remember {
        listOf(NeonMint, SolarGold, ElectricViolet, IosPurple, SunsetOrange, SkyCyan, Color.White)
    }
    val pieces = remember(triggerKey) {
        val rng = Random(triggerKey * 9973 + 42)
        List(64) {
            val angle = rng.nextDouble(-Math.PI * 0.88, -Math.PI * 0.12)
            val speed = rng.nextFloat() * 0.85f + 0.45f
            ConfettiPiece(
                startXFraction = 0.2f + rng.nextFloat() * 0.6f,
                vx = (cos(angle) * speed).toFloat(),
                vy = (sin(angle) * speed * 1.15f).toFloat(),
                size = 8f + rng.nextFloat() * 10f,
                color = palette[rng.nextInt(palette.size)],
                spinSpeed = (rng.nextFloat() - 0.5f) * 720f,
                initialAngle = rng.nextFloat() * 360f,
                isCircle = rng.nextFloat() > 0.65f
            )
        }
    }

    LaunchedEffect(triggerKey) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 2200, easing = LinearEasing)
        )
    }

    val t = progress.value
    if (t >= 1f) return

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val gravity = 2.4f
        val alpha = ((1f - t) * 1.45f).coerceIn(0f, 1f)

        pieces.forEach { p ->
            val x = w * (p.startXFraction + p.vx * t * 0.85f)
            val y = h * (0.38f + p.vy * t + 0.5f * gravity * t * t)
            if (y in -40f..(h + 40f) && x in -40f..(w + 40f)) {
                val c = p.color.copy(alpha = alpha)
                if (p.isCircle) {
                    drawCircle(color = c, radius = p.size * 0.48f, center = Offset(x, y))
                } else {
                    rotate(degrees = p.initialAngle + p.spinSpeed * t, pivot = Offset(x, y)) {
                        drawRect(
                            color = c,
                            topLeft = Offset(x - p.size * 0.6f, y - p.size * 0.35f),
                            size = Size(p.size * 1.2f, p.size * 0.7f)
                        )
                    }
                }
            }
        }
    }
}
