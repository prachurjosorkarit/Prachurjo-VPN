package com.example.animations.orb

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.example.R
import com.example.core.design.TelemetryFormatters
import com.example.core.preferences.AnimationIntensity
import com.example.ui.theme.AccentLavender
import com.example.ui.theme.DeepVioletGlow
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.SecondaryPurple
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextSecondary
import com.example.vpn.tunnel.VpnConnectionState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Centerpiece animated 3D-style Earth Globe & Purple Energy Wave Orb.
 * - Disconnected: Rotating holographic Earth inside glowing purple glass orb + "Not Connected"
 * - Connecting: Accelerated rotating purple energy waves + Lottie pulse + progress arc + "Connecting..."
 * - Connected: Shifted emerald-violet luminous aura + Lottie success ring + live session duration inside orb
 */
@Composable
fun VpnEarthOrb(
    connectionState: VpnConnectionState,
    reduceMotion: Boolean,
    intensity: AnimationIntensity,
    onOrbClick: () -> Unit,
    modifier: Modifier = Modifier,
    orbSize: Dp = 256.dp
) {
    val isConnecting = connectionState is VpnConnectionState.Connecting ||
        connectionState is VpnConnectionState.Disconnecting
    val isConnected = connectionState is VpnConnectionState.Connected
    val isError = connectionState is VpnConnectionState.Error

    val primaryAuraColor by animateColorAsState(
        targetValue = when {
            isConnected -> SuccessGreen
            isError -> ErrorRed
            isConnecting -> SecondaryPurple
            else -> PrimaryPurple
        },
        animationSpec = tween(durationMillis = 550),
        label = "orb_primary_aura"
    )
    val rimColor by animateColorAsState(
        targetValue = when {
            isConnected -> Color(0xFF7CF2C6)
            isError -> Color(0xFFFF8A80)
            else -> AccentLavender
        },
        animationSpec = tween(durationMillis = 550),
        label = "orb_rim_color"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "vpn_earth_orb")

    val globeRotation by if (reduceMotion) {
        remember { androidx.compose.runtime.mutableFloatStateOf(0.35f) }
    } else {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (isConnecting) 4_200 else 14_000,
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "globe_rotation"
        )
    }

    val waveRotation by if (reduceMotion) {
        remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    } else {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (isConnecting) 2_600 else 9_000,
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "wave_rotation"
        )
    }

    val breatheScale by if (reduceMotion) {
        remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    } else {
        infiniteTransition.animateFloat(
            initialValue = 0.96f,
            targetValue = 1.04f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (isConnecting) 1_100 else 3_200,
                    easing = FastOutSlowInEasing
                ),
                repeatMode = RepeatMode.Reverse
            ),
            label = "orb_breathe"
        )
    }

    val connectingComposition by rememberLottieComposition(
        LottieCompositionSpec.RawRes(R.raw.lottie_connecting)
    )
    val connectedComposition by rememberLottieComposition(
        LottieCompositionSpec.RawRes(R.raw.lottie_connected)
    )

    val orbSemanticLabel = when (connectionState) {
        is VpnConnectionState.Connected ->
            "Connected to ${connectionState.server.countryName}. Tap to disconnect."
        is VpnConnectionState.Connecting ->
            "Connecting to ${connectionState.server.countryName}."
        is VpnConnectionState.Disconnecting -> "Disconnecting VPN."
        is VpnConnectionState.Error -> "VPN Error. Tap to retry."
        VpnConnectionState.Disconnected -> "Not connected. Tap to connect."
    }

    Box(
        modifier = modifier
            .size(orbSize)
            .testTag("vpn_earth_orb")
            .semantics { contentDescription = orbSemanticLabel }
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onOrbClick
            ),
        contentAlignment = Alignment.Center
    ) {
        // Custom 60 FPS Canvas: Volumetric Glow + Energy Waves + 3D Earth Globe + Orbiting Sparks
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension / 2f
            val globeR = maxR * 0.64f * breatheScale

            // 1. Deep volumetric glow halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryAuraColor.copy(alpha = 0.42f),
                        DeepVioletGlow.copy(alpha = 0.22f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxR
                ),
                radius = maxR,
                center = center
            )

            // 2. Rotating circular purple energy waves
            val waveCount = if (intensity == AnimationIntensity.MINIMAL) 1 else 3
            for (i in 0 until waveCount) {
                val ringRadius = globeR * (1.13f + i * 0.13f)
                val direction = if (i % 2 == 0) 1f else -1f
                rotate(degrees = waveRotation * direction + i * 55f, pivot = center) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                Color.Transparent,
                                primaryAuraColor.copy(alpha = 0.65f - i * 0.16f),
                                rimColor.copy(alpha = 0.85f - i * 0.18f),
                                Color.Transparent
                            ),
                            center = center
                        ),
                        startAngle = 0f,
                        sweepAngle = if (isConnecting) 240f else 175f,
                        useCenter = false,
                        topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                        size = Size(ringRadius * 2f, ringRadius * 2f),
                        style = Stroke(width = (3.2f - i * 0.6f) * density, cap = StrokeCap.Round)
                    )
                }
            }

            // 3. Connecting progress arc when available
            if (connectionState is VpnConnectionState.Connecting) {
                val progressR = globeR * 1.07f
                drawArc(
                    color = rimColor,
                    startAngle = -90f,
                    sweepAngle = 360f * connectionState.progress.coerceIn(0.08f, 1f),
                    useCenter = false,
                    topLeft = Offset(center.x - progressR, center.y - progressR),
                    size = Size(progressR * 2f, progressR * 2f),
                    style = Stroke(width = 3.5f * density, cap = StrokeCap.Round)
                )
            }

            // 4. Glass Sphere Base (3D radial sphere shading)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        if (isConnected) Color(0xFF153B34) else Color(0xFF2B1B54),
                        Color(0xFF110A22),
                        Color(0xFF06040C)
                    ),
                    center = Offset(center.x - globeR * 0.28f, center.y - globeR * 0.30f),
                    radius = globeR * 1.25f
                ),
                radius = globeR,
                center = center
            )

            // 5. 3D-style Rotating Earth Graticule & Stylized Glowing Continent Nodes
            drawHolographicEarth(
                center = center,
                radius = globeR * 0.92f,
                phase = globeRotation,
                lineColor = rimColor,
                accentColor = primaryAuraColor
            )

            // 6. Specular iOS Liquid Glass Rim & Top Crescent Reflection
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.50f),
                        rimColor.copy(alpha = 0.45f),
                        primaryAuraColor.copy(alpha = 0.35f),
                        Color.White.copy(alpha = 0.14f)
                    ),
                    start = Offset(center.x - globeR, center.y - globeR),
                    end = Offset(center.x + globeR, center.y + globeR)
                ),
                radius = globeR,
                center = center,
                style = Stroke(width = 1.6f * density)
            )

            drawArc(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.28f),
                        Color.Transparent
                    ),
                    startY = center.y - globeR,
                    endY = center.y - globeR * 0.25f
                ),
                startAngle = 205f,
                sweepAngle = 130f,
                useCenter = false,
                topLeft = Offset(center.x - globeR * 0.88f, center.y - globeR * 0.88f),
                size = Size(globeR * 1.76f, globeR * 1.76f),
                style = Stroke(width = 4.5f * density, cap = StrokeCap.Round)
            )
        }

        // Lottie animation overlay when connecting or connected (respects Reduce Motion)
        if (!reduceMotion && isConnecting && connectingComposition != null) {
            LottieAnimation(
                composition = connectingComposition,
                iterations = LottieConstants.IterateForever,
                modifier = Modifier.size(orbSize * 0.96f)
            )
        } else if (!reduceMotion && isConnected && connectedComposition != null) {
            LottieAnimation(
                composition = connectedComposition,
                iterations = LottieConstants.IterateForever,
                modifier = Modifier.size(orbSize * 0.96f)
            )
        }

        // Center Status / Live Duration Overlay inside the Orb
        AnimatedContent(
            targetState = connectionState,
            transitionSpec = {
                fadeIn(tween(260)) togetherWith fadeOut(tween(200))
            },
            label = "orb_center_label"
        ) { state ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                when (state) {
                    is VpnConnectionState.Disconnected -> {
                        Text(
                            text = "Not Connected",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier.testTag("orb_status_text")
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tap to Protect",
                            style = MaterialTheme.typography.bodySmall,
                            color = AccentLavender
                        )
                    }

                    is VpnConnectionState.Connecting -> {
                        Text(
                            text = "Connecting…",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier.testTag("orb_status_text")
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${(state.progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = AccentLavender
                        )
                    }

                    is VpnConnectionState.Connected -> {
                        Text(
                            text = "Connected",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = SuccessGreen,
                            modifier = Modifier.testTag("orb_status_text")
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = TelemetryFormatters.formatDuration(state.durationSeconds),
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White,
                            modifier = Modifier.testTag("orb_duration_text")
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = state.server.city,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }

                    is VpnConnectionState.Disconnecting -> {
                        Text(
                            text = "Disconnecting…",
                            style = MaterialTheme.typography.titleMedium,
                            color = AccentLavender,
                            modifier = Modifier.testTag("orb_status_text")
                        )
                    }

                    is VpnConnectionState.Error -> {
                        Text(
                            text = "Action Needed",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = ErrorRed,
                            modifier = Modifier.testTag("orb_status_text")
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tap to Retry",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawHolographicEarth(
    center: Offset,
    radius: Float,
    phase: Float,
    lineColor: Color,
    accentColor: Color
) {
    // Latitude rings (projected ellipses)
    val latitudes = listOf(-0.62f, -0.32f, 0f, 0.32f, 0.62f)
    latitudes.forEach { lat ->
        val y = center.y + radius * lat
        val halfWidth = radius * kotlin.math.sqrt((1f - lat * lat).coerceAtLeast(0.01f))
        val ellipseHeight = halfWidth * 0.24f
        drawOval(
            color = lineColor.copy(alpha = if (lat == 0f) 0.30f else 0.16f),
            topLeft = Offset(center.x - halfWidth, y - ellipseHeight / 2f),
            size = Size(halfWidth * 2f, ellipseHeight),
            style = Stroke(width = 1.0f * density)
        )
    }

    // Rotating longitude meridians (6 meridians across 180 degrees)
    val meridianCount = 6
    for (i in 0 until meridianCount) {
        val theta = ((phase + i.toFloat() / meridianCount) % 1f) * PI.toFloat()
        val rx = radius * kotlin.math.abs(cos(theta))
        val frontAlpha = 0.12f + 0.24f * sin(theta)
        drawOval(
            color = lineColor.copy(alpha = frontAlpha),
            topLeft = Offset(center.x - rx, center.y - radius),
            size = Size(rx * 2f, radius * 2f),
            style = Stroke(width = 1.0f * density)
        )
    }

    // Luminous global server coordinates orbiting on the visible hemisphere of the 3D Earth
    val worldPoints = listOf(
        Pair(0.18f, -0.28f), // North America
        Pair(0.32f, -0.36f), // UK / Europe
        Pair(0.42f, -0.24f), // Central Europe
        Pair(0.60f, -0.10f), // India
        Pair(0.72f, 0.08f),  // Singapore
        Pair(0.84f, -0.26f), // Japan
        Pair(0.26f, 0.25f),  // South America
        Pair(0.52f, 0.18f)   // Africa / Middle East
    )

    worldPoints.forEach { (lonNorm, latNorm) ->
        val angle = ((lonNorm + phase) % 1f) * 2f * PI.toFloat()
        val z = cos(angle)
        if (z > -0.1f) {
            val depth = ((z + 0.1f) / 1.1f).coerceIn(0f, 1f)
            val latScale = kotlin.math.sqrt((1f - latNorm * latNorm).coerceAtLeast(0.05f))
            val px = center.x + sin(angle) * radius * latScale * 0.92f
            val py = center.y + latNorm * radius * 0.92f
            drawCircle(
                color = accentColor.copy(alpha = 0.35f * depth),
                radius = (5.5f * depth + 2f) * density,
                center = Offset(px, py)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.85f * depth),
                radius = (2.2f * depth + 0.8f) * density,
                center = Offset(px, py)
            )
        }
    }
}
