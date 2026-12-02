package com.example.animations.particles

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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.example.core.preferences.AnimationIntensity
import com.example.ui.theme.AccentLavender
import com.example.ui.theme.DeepVioletGlow
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.SuccessGreen
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class AmbientParticle(
    val xFraction: Float,
    val yFraction: Float,
    val radiusDp: Float,
    val speedFactor: Float,
    val phase: Float,
    val alpha: Float,
    val layer: Int // 0 = far, 1 = mid, 2 = near
)

/**
 * Multi-layer cosmic liquid-glass ambient backdrop with drifting particles,
 * volumetric top purple aura, and subtle parallax offset.
 * Automatically pauses drift when Reduce Motion is active.
 */
@Composable
fun LiquidParticleBackground(
    isConnected: Boolean,
    reduceMotion: Boolean,
    intensity: AnimationIntensity,
    parallaxOffsetY: Float = 0f,
    modifier: Modifier = Modifier
) {
    val particleCount = when {
        reduceMotion || intensity == AnimationIntensity.MINIMAL -> 14
        intensity == AnimationIntensity.BALANCED -> 26
        else -> 42
    }

    val particles = remember(particleCount) {
        List(particleCount) { i ->
            val seed = (i + 1) * 37
            AmbientParticle(
                xFraction = ((seed * 19) % 1000) / 1000f,
                yFraction = ((seed * 43) % 1000) / 1000f,
                radiusDp = 1.1f + ((i % 4) * 0.7f),
                speedFactor = 0.5f + ((i % 3) * 0.35f),
                phase = (i * 0.73f) % (2f * PI.toFloat()),
                alpha = 0.16f + ((i % 5) * 0.08f),
                layer = i % 3
            )
        }
    }

    val driftProgress = if (reduceMotion) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "particle_field")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 18_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "particle_drift"
        )
        value
    }

    val glowColor = if (isConnected) SuccessGreen else PrimaryPurple

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Upper atmospheric violet nebula glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    glowColor.copy(alpha = 0.24f),
                    DeepVioletGlow.copy(alpha = 0.12f),
                    Color.Transparent
                ),
                center = Offset(w * 0.5f, h * 0.26f - parallaxOffsetY * 0.12f),
                radius = w * 0.85f
            ),
            radius = w * 0.85f,
            center = Offset(w * 0.5f, h * 0.26f - parallaxOffsetY * 0.12f)
        )

        // Subtle secondary lower-right accent bloom
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    PrimaryPurple.copy(alpha = 0.14f),
                    Color.Transparent
                ),
                center = Offset(w * 0.88f, h * 0.78f - parallaxOffsetY * 0.06f),
                radius = w * 0.55f
            ),
            radius = w * 0.55f,
            center = Offset(w * 0.88f, h * 0.78f - parallaxOffsetY * 0.06f)
        )

        // Multi-layer drifting luminous particles with depth-based parallax
        val angleBase = driftProgress * 2f * PI.toFloat()
        particles.forEach { p ->
            val depthMultiplier = when (p.layer) {
                0 -> 0.04f
                1 -> 0.09f
                else -> 0.15f
            }
            val dx = cos(angleBase * p.speedFactor + p.phase) * 14f * (p.layer + 1)
            val dy = sin(angleBase * p.speedFactor + p.phase) * 18f * (p.layer + 1)
            val cx = (p.xFraction * w + dx).mod(w)
            val cy = (p.yFraction * h + dy - parallaxOffsetY * depthMultiplier).mod(h)
            val color = if (p.layer == 2 && isConnected) SuccessGreen else AccentLavender

            drawCircle(
                color = color.copy(alpha = p.alpha),
                radius = p.radiusDp * density,
                center = Offset(cx, cy)
            )
        }
    }
}
