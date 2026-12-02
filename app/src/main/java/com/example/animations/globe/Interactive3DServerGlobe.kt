package com.example.animations.globe

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.database.VpnServerEntity
import com.example.core.design.LiquidGlassCard
import com.example.ui.theme.AccentLavender
import com.example.ui.theme.DeepVioletGlow
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.SecondaryPurple
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class ProjectedGlobePoint(
    val x: Float,
    val y: Float,
    val z: Float, // > 0 means front hemisphere
    val isVisible: Boolean
)

/**
 * Pure 3D spherical projection math for the interactive Earth globe (also covered by unit tests).
 */
object GlobeProjectionMath {
    fun project(
        latitudeDeg: Double,
        longitudeDeg: Double,
        yawDeg: Float,
        pitchDeg: Float,
        centerX: Float,
        centerY: Float,
        radius: Float
    ): ProjectedGlobePoint {
        val latRad = Math.toRadians(latitudeDeg)
        val lonRad = Math.toRadians(longitudeDeg + yawDeg.toDouble())
        val pitchRad = Math.toRadians(pitchDeg.toDouble())

        // Unit sphere coordinates
        val x0 = (cos(latRad) * sin(lonRad)).toFloat()
        val y0 = (-sin(latRad)).toFloat()
        val z0 = (cos(latRad) * cos(lonRad)).toFloat()

        // Apply X-axis pitch tilt
        val cosP = cos(pitchRad).toFloat()
        val sinP = sin(pitchRad).toFloat()
        val y1 = y0 * cosP - z0 * sinP
        val z1 = y0 * sinP + z0 * cosP

        return ProjectedGlobePoint(
            x = centerX + x0 * radius,
            y = centerY + y1 * radius,
            z = z1,
            isVisible = z1 >= -0.08f
        )
    }

    fun findHitServer(
        tapOffset: Offset,
        servers: List<VpnServerEntity>,
        yawDeg: Float,
        pitchDeg: Float,
        centerX: Float,
        centerY: Float,
        radius: Float,
        hitRadiusPx: Float
    ): VpnServerEntity? {
        var bestMatch: VpnServerEntity? = null
        var bestDist = hitRadiusPx
        servers.forEach { server ->
            val projected = project(
                latitudeDeg = server.latitude,
                longitudeDeg = server.longitude,
                yawDeg = yawDeg,
                pitchDeg = pitchDeg,
                centerX = centerX,
                centerY = centerY,
                radius = radius
            )
            if (projected.isVisible) {
                val dist = hypot(tapOffset.x - projected.x, tapOffset.y - projected.y)
                if (dist < bestDist) {
                    bestDist = dist
                    bestMatch = server
                }
            }
        }
        return bestMatch
    }
}

/**
 * Interactive Animated 3D Server Globe with:
 * - Rotating 3D-style Earth graticule & stylized glowing continent constellations
 * - Purple & emerald glowing server markers accurately mapped by (lat, lon)
 * - Animated arched connection lines with traveling photon pulses
 * - Touch drag rotation, pinch-to-zoom, and tap-to-select server markers
 * - Smooth spring focus when selecting servers
 */
@Composable
fun Interactive3DServerGlobe(
    servers: List<VpnServerEntity>,
    selectedServerId: String,
    isConnected: Boolean,
    hapticsEnabled: Boolean,
    reduceMotion: Boolean,
    onSelectServer: (VpnServerEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val selectedServer = remember(servers, selectedServerId) {
        servers.firstOrNull { it.id == selectedServerId } ?: servers.firstOrNull()
    }

    var targetYaw by remember { mutableFloatStateOf(-25f) }
    var targetPitch by remember { mutableFloatStateOf(-18f) }
    var targetZoom by remember { mutableFloatStateOf(1.0f) }
    var userInteracting by remember { mutableStateOf(false) }

    // Smoothly rotate globe to face the newly selected server
    LaunchedEffect(selectedServer?.id) {
        selectedServer?.let { server ->
            targetYaw = (-server.longitude).toFloat()
            targetPitch = (server.latitude * 0.45).toFloat().coerceIn(-38f, 38f)
        }
    }

    val animatedYaw by animateFloatAsState(
        targetValue = targetYaw,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "globe_yaw"
    )
    val animatedPitch by animateFloatAsState(
        targetValue = targetPitch,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "globe_pitch"
    )
    val animatedZoom by animateFloatAsState(
        targetValue = targetZoom,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "globe_zoom"
    )

    val infinite = rememberInfiniteTransition(label = "globe_pulse")
    val autoSpinOffset by if (reduceMotion || userInteracting) {
        remember { mutableFloatStateOf(0f) }
    } else {
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 48_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "globe_auto_spin"
        )
    }

    val pulsePhase by if (reduceMotion) {
        remember { mutableFloatStateOf(0.5f) }
    } else {
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2_400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "globe_arc_pulse"
        )
    }

    val effectiveYaw = animatedYaw + autoSpinOffset * 0.12f

    // Keep last measured canvas geometry for accurate tap hit-testing
    var canvasWidth by remember { mutableFloatStateOf(0f) }
    var canvasHeight by remember { mutableFloatStateOf(0f) }

    LiquidGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("interactive_3d_server_globe"),
        cornerRadius = 26.dp,
        highlightBorder = isConnected,
        accentColor = if (isConnected) SuccessGreen else PrimaryPurple,
        contentPadding = 14.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top bar inside globe card
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "3D Server Globe",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = selectedServer?.let {
                            "${it.flagEmoji} ${it.countryName} — ${it.city}"
                        } ?: "Drag to rotate • Pinch to zoom • Tap node",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isConnected) SuccessGreen else AccentLavender
                    )
                }

                // Compact glass zoom + center controls
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlobeControlMiniButton(
                        icon = Icons.Rounded.Remove,
                        contentDescription = "Zoom out globe",
                        onClick = { targetZoom = (targetZoom - 0.2f).coerceIn(0.85f, 1.85f) }
                    )
                    GlobeControlMiniButton(
                        icon = Icons.Rounded.Add,
                        contentDescription = "Zoom in globe",
                        onClick = { targetZoom = (targetZoom + 0.2f).coerceIn(0.85f, 1.85f) }
                    )
                    GlobeControlMiniButton(
                        icon = Icons.Rounded.MyLocation,
                        contentDescription = "Center on selected server",
                        onClick = {
                            userInteracting = false
                            targetZoom = 1.0f
                            selectedServer?.let {
                                targetYaw = (-it.longitude).toFloat()
                                targetPitch = (it.latitude * 0.45).toFloat().coerceIn(-38f, 38f)
                            }
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(235.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF07050E))
                    .pointerInput(servers) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            userInteracting = true
                            targetYaw += pan.x * 0.35f
                            targetPitch = (targetPitch + pan.y * 0.28f).coerceIn(-65f, 65f)
                            targetZoom = (targetZoom * zoom).coerceIn(0.85f, 1.85f)
                        }
                    }
                    .pointerInput(servers, effectiveYaw, animatedPitch, animatedZoom) {
                        detectTapGestures { tapOffset ->
                            if (canvasWidth <= 0f || canvasHeight <= 0f) return@detectTapGestures
                            val radius = (minOf(canvasWidth, canvasHeight) * 0.41f) * animatedZoom
                            val hit = GlobeProjectionMath.findHitServer(
                                tapOffset = tapOffset,
                                servers = servers,
                                yawDeg = effectiveYaw,
                                pitchDeg = animatedPitch,
                                centerX = canvasWidth / 2f,
                                centerY = canvasHeight / 2f,
                                radius = radius,
                                hitRadiusPx = 36f * density
                            )
                            if (hit != null) {
                                if (hapticsEnabled) {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                }
                                onSelectServer(hit)
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    canvasWidth = size.width
                    canvasHeight = size.height

                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val baseR = minOf(size.width, size.height) * 0.41f
                    val r = baseR * animatedZoom
                    val auraColor = if (isConnected) SuccessGreen else PrimaryPurple

                    // 1. Atmospheric outer bloom
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                auraColor.copy(alpha = 0.28f),
                                DeepVioletGlow.copy(alpha = 0.14f),
                                Color.Transparent
                            ),
                            center = Offset(cx, cy),
                            radius = r * 1.38f
                        ),
                        radius = r * 1.38f,
                        center = Offset(cx, cy)
                    )

                    // 2. 3D Sphere body with top-left specular shading
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF281A4E),
                                Color(0xFF130B27),
                                Color(0xFF06040C)
                            ),
                            center = Offset(cx - r * 0.30f, cy - r * 0.30f),
                            radius = r * 1.3f
                        ),
                        radius = r,
                        center = Offset(cx, cy)
                    )

                    // 3. 3D Latitude & Longitude Graticule
                    draw3DGraticule(
                        cx = cx,
                        cy = cy,
                        radius = r,
                        yawDeg = effectiveYaw,
                        pitchDeg = animatedPitch
                    )

                    // 4. Stylized Glowing Continent Constellation Dots
                    drawStylizedContinents(
                        cx = cx,
                        cy = cy,
                        radius = r,
                        yawDeg = effectiveYaw,
                        pitchDeg = animatedPitch
                    )

                    // 5. Animated Arched Connection Lines to Selected Server
                    val selectedProj = selectedServer?.let {
                        GlobeProjectionMath.project(
                            it.latitude, it.longitude, effectiveYaw, animatedPitch, cx, cy, r
                        )
                    }
                    if (selectedProj != null && selectedProj.isVisible) {
                        val originCandidates = servers
                            .filter { it.id != selectedServer.id }
                            .take(3)

                        originCandidates.forEachIndexed { idx, peer ->
                            val peerProj = GlobeProjectionMath.project(
                                peer.latitude, peer.longitude, effectiveYaw, animatedPitch, cx, cy, r
                            )
                            if (peerProj.isVisible) {
                                drawAnimatedConnectionArc(
                                    from = Offset(peerProj.x, peerProj.y),
                                    to = Offset(selectedProj.x, selectedProj.y),
                                    center = Offset(cx, cy),
                                    arcColor = if (isConnected) SuccessGreen else SecondaryPurple,
                                    pulsePhase = (pulsePhase + idx * 0.28f) % 1f
                                )
                            }
                        }
                    }

                    // 6. Server Location Markers (sorted back-to-front by Z depth)
                    val projectedNodes = servers.map { server ->
                        server to GlobeProjectionMath.project(
                            server.latitude, server.longitude, effectiveYaw, animatedPitch, cx, cy, r
                        )
                    }.sortedBy { it.second.z }

                    projectedNodes.forEach { (server, pt) ->
                        if (!pt.isVisible) return@forEach
                        val isSelected = server.id == selectedServerId
                        val depthFactor = ((pt.z + 0.1f) / 1.1f).coerceIn(0.25f, 1f)
                        val markerColor = when {
                            isSelected && isConnected -> SuccessGreen
                            server.isConfiguredAndAvailable -> SuccessGreen
                            isSelected -> AccentLavender
                            else -> PrimaryPurple
                        }

                        if (isSelected) {
                            val haloR = (10f + 7f * pulsePhase) * density
                            drawCircle(
                                color = markerColor.copy(alpha = (1f - pulsePhase) * 0.55f),
                                radius = haloR,
                                center = Offset(pt.x, pt.y),
                                style = Stroke(width = 1.8f * density)
                            )
                        }

                        // Soft glow
                        drawCircle(
                            color = markerColor.copy(alpha = 0.34f * depthFactor),
                            radius = (if (isSelected) 11f else 7.5f) * density,
                            center = Offset(pt.x, pt.y)
                        )
                        // Core node
                        drawCircle(
                            color = markerColor.copy(alpha = 0.95f * depthFactor),
                            radius = (if (isSelected) 5.2f else 3.6f) * density,
                            center = Offset(pt.x, pt.y)
                        )
                        // Bright inner pinpoint
                        drawCircle(
                            color = Color.White.copy(alpha = 0.9f * depthFactor),
                            radius = (if (isSelected) 2.2f else 1.4f) * density,
                            center = Offset(pt.x, pt.y)
                        )
                    }

                    // 7. Crisp Liquid Glass Sphere Rim
                    drawCircle(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.42f),
                                AccentLavender.copy(alpha = 0.35f),
                                auraColor.copy(alpha = 0.25f),
                                Color.White.copy(alpha = 0.08f)
                            ),
                            start = Offset(cx - r, cy - r),
                            end = Offset(cx + r, cy + r)
                        ),
                        radius = r,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.4f * density)
                    )
                }

                // Bottom-left selected node status pill overlay
                if (selectedServer != null) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp)
                            .clip(CircleShape)
                            .background(Color(0xCC120E1E))
                            .border(1.dp, AccentLavender.copy(alpha = 0.32f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selectedServer.isConfiguredAndAvailable) SuccessGreen else PrimaryPurple
                                )
                        )
                        Text(
                            text = "${selectedServer.countryCode} • ${selectedServer.city}" +
                                (selectedServer.pingMs?.let { " • ${it}ms" } ?: ""),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GlobeControlMiniButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = AccentLavender,
            modifier = Modifier.size(16.dp)
        )
    }
}

private fun DrawScope.draw3DGraticule(
    cx: Float,
    cy: Float,
    radius: Float,
    yawDeg: Float,
    pitchDeg: Float
) {
    // Latitude parallels
    val latitudes = listOf(-60.0, -30.0, 0.0, 30.0, 60.0)
    latitudes.forEach { lat ->
        val path = Path()
        var started = false
        for (lon in -180..180 step 12) {
            val pt = GlobeProjectionMath.project(lat, lon.toDouble(), yawDeg, pitchDeg, cx, cy, radius)
            if (pt.z >= 0f) {
                if (!started) {
                    path.moveTo(pt.x, pt.y)
                    started = true
                } else {
                    path.lineTo(pt.x, pt.y)
                }
            } else {
                started = false
            }
        }
        drawPath(
            path = path,
            color = AccentLavender.copy(alpha = if (lat == 0.0) 0.22f else 0.11f),
            style = Stroke(width = 0.9f * density)
        )
    }

    // Longitude meridians
    for (lon in -150..180 step 30) {
        val path = Path()
        var started = false
        for (lat in -84..84 step 12) {
            val pt = GlobeProjectionMath.project(lat.toDouble(), lon.toDouble(), yawDeg, pitchDeg, cx, cy, radius)
            if (pt.z >= 0f) {
                if (!started) {
                    path.moveTo(pt.x, pt.y)
                    started = true
                } else {
                    path.lineTo(pt.x, pt.y)
                }
            } else {
                started = false
            }
        }
        drawPath(
            path = path,
            color = AccentLavender.copy(alpha = 0.11f),
            style = Stroke(width = 0.9f * density)
        )
    }
}

private val stylizedLandmassClusters: List<Pair<Double, Double>> = listOf(
    // North America
    49.0 to -123.0, 45.0 to -110.0, 42.0 to -95.0, 38.0 to -85.0, 34.0 to -118.0, 29.0 to -98.0, 20.0 to -100.0,
    // South America
    4.0 to -74.0, -6.0 to -65.0, -15.0 to -52.0, -23.0 to -46.0, -34.0 to -58.0, -45.0 to -70.0,
    // Europe
    59.0 to 10.0, 55.0 to 20.0, 46.0 to 15.0, 41.0 to -3.0, 42.0 to 12.0, 52.0 to 25.0,
    // Africa
    32.0 to 5.0, 26.0 to 22.0, 15.0 to 10.0, 8.0 to 34.0, -2.0 to 25.0, -18.0 to 24.0, -30.0 to 24.0,
    // Asia
    55.0 to 45.0, 52.0 to 75.0, 45.0 to 100.0, 38.0 to 118.0, 31.0 to 121.0, 24.0 to 90.0, 28.0 to 77.0, 14.0 to 101.0,
    // Australia
    -18.0 to 132.0, -25.0 to 142.0, -33.0 to 150.0, -31.0 to 118.0
)

private fun DrawScope.drawStylizedContinents(
    cx: Float,
    cy: Float,
    radius: Float,
    yawDeg: Float,
    pitchDeg: Float
) {
    stylizedLandmassClusters.forEach { (lat, lon) ->
        val pt = GlobeProjectionMath.project(lat, lon, yawDeg, pitchDeg, cx, cy, radius)
        if (pt.z > 0.05f) {
            val alpha = (pt.z * 0.42f).coerceIn(0.06f, 0.42f)
            drawCircle(
                color = PrimaryPurple.copy(alpha = alpha),
                radius = 2.0f * density,
                center = Offset(pt.x, pt.y)
            )
        }
    }
}

private fun DrawScope.drawAnimatedConnectionArc(
    from: Offset,
    to: Offset,
    center: Offset,
    arcColor: Color,
    pulsePhase: Float
) {
    val midX = (from.x + to.x) / 2f
    val midY = (from.y + to.y) / 2f
    // Elevate control point outward from globe center for a 3D orbital curve
    val dirX = midX - center.x
    val dirY = midY - center.y
    val ctrlX = midX + dirX * 0.36f
    val ctrlY = midY + dirY * 0.36f - 18f * density

    val arcPath = Path().apply {
        moveTo(from.x, from.y)
        quadraticTo(ctrlX, ctrlY, to.x, to.y)
    }

    drawPath(
        path = arcPath,
        brush = Brush.linearGradient(
            colors = listOf(
                arcColor.copy(alpha = 0.16f),
                AccentLavender.copy(alpha = 0.65f),
                arcColor.copy(alpha = 0.85f)
            ),
            start = from,
            end = to
        ),
        style = Stroke(width = 1.6f * density, cap = StrokeCap.Round)
    )

    // Animated traveling photon pulse along quadratic Bezier
    val t = pulsePhase.coerceIn(0f, 1f)
    val oneMinusT = 1f - t
    val px = oneMinusT * oneMinusT * from.x + 2f * oneMinusT * t * ctrlX + t * t * to.x
    val py = oneMinusT * oneMinusT * from.y + 2f * oneMinusT * t * ctrlY + t * t * to.y

    drawCircle(
        color = arcColor.copy(alpha = 0.45f),
        radius = 5.5f * density,
        center = Offset(px, py)
    )
    drawCircle(
        color = Color.White,
        radius = 2.2f * density,
        center = Offset(px, py)
    )
}
