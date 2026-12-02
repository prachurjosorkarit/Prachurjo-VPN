package com.example.core.design

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AccentLavender
import com.example.ui.theme.DeepVioletGlow
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.LocalPrachurjoColors
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.SecondaryPurple
import com.example.ui.theme.SuccessGreen
import com.example.vpn.tunnel.VpnConnectionState

/**
 * Reusable iOS-inspired Liquid Glass card with layered translucent surface,
 * specular top highlight border, and soft purple ambient rim.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    highlightBorder: Boolean = false,
    accentColor: Color = PrimaryPurple,
    contentPadding: Dp = 18.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val extended = LocalPrachurjoColors.current
    val shape = RoundedCornerShape(cornerRadius)

    val borderBrush = remember(highlightBorder, accentColor, extended.glassBorder) {
        if (highlightBorder) {
            Brush.linearGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.85f),
                    AccentLavender.copy(alpha = 0.45f),
                    accentColor.copy(alpha = 0.25f)
                )
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.22f),
                    accentColor.copy(alpha = 0.16f),
                    Color.White.copy(alpha = 0.06f)
                )
            )
        }
    }

    val fillBrush = remember(extended.glassSurface, accentColor, highlightBorder) {
        Brush.verticalGradient(
            colors = listOf(
                if (highlightBorder) accentColor.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.08f),
                extended.glassSurface,
                Color(0xD90E0C16)
            )
        )
    }

    Box(
        modifier = modifier
            .shadow(
                elevation = if (highlightBorder) 16.dp else 8.dp,
                shape = shape,
                ambientColor = accentColor.copy(alpha = 0.35f),
                spotColor = accentColor.copy(alpha = 0.40f)
            )
            .clip(shape)
            .background(fillBrush)
            .border(width = if (highlightBorder) 1.25.dp else 1.dp, brush = borderBrush, shape = shape)
            .padding(contentPadding),
        content = content
    )
}

/**
 * Translucent glass pill badge for status indicators, Pro-style Free badge, and category chips.
 */
@Composable
fun GlassPillBadge(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    dotColor: Color? = null,
    accentColor: Color = PrimaryPurple,
    onClick: (() -> Unit)? = null
) {
    val shape = CircleShape
    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            role = Role.Button,
            onClick = onClick
        )
    } else {
        Modifier
    }

    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = if (onClick != null) 40.dp else 32.dp)
            .clip(shape)
            .then(clickModifier),
        shape = shape,
        color = accentColor.copy(alpha = 0.16f),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.24f),
                    accentColor.copy(alpha = 0.45f)
                )
            )
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = AccentLavender,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/**
 * Circular translucent glass icon button with 48dp minimum touch target and optional haptic feedback.
 */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hapticsEnabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onSurface
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "glass_icon_scale"
    )

    Box(
        modifier = modifier
            .size(48.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.12f),
                        Color(0xB3151320)
                    )
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = AccentLavender),
                role = Role.Button,
                onClick = {
                    if (hapticsEnabled) {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    }
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
    }
}

/**
 * Morphing purple-gradient primary VPN action button with spring press physics,
 * ripple indication, haptic feedback, loading spinner, and Disconnect state.
 */
@Composable
fun MorphingConnectButton(
    connectionState: VpnConnectionState,
    isServerConfigured: Boolean,
    hapticsEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val isConnecting = connectionState is VpnConnectionState.Connecting ||
        connectionState is VpnConnectionState.Disconnecting
    val isConnected = connectionState is VpnConnectionState.Connected

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "connect_btn_scale"
    )
    val cornerRadius by animateDpAsState(
        targetValue = if (isConnecting) 28.dp else 18.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "connect_btn_corner"
    )
    val startColor by animateColorAsState(
        targetValue = when {
            isConnected -> Color(0xFF1D4A3C)
            connectionState is VpnConnectionState.Error -> ErrorRed.copy(alpha = 0.85f)
            !isServerConfigured -> Color(0xFF2B2242)
            else -> PrimaryPurple
        },
        label = "connect_btn_start"
    )
    val endColor by animateColorAsState(
        targetValue = when {
            isConnected -> SuccessGreen.copy(alpha = 0.85f)
            connectionState is VpnConnectionState.Error -> Color(0xFFB71C1C)
            !isServerConfigured -> DeepVioletGlow
            else -> SecondaryPurple
        },
        label = "connect_btn_end"
    )

    val label = when {
        connectionState is VpnConnectionState.Connecting -> "Connecting…"
        connectionState is VpnConnectionState.Disconnecting -> "Disconnecting…"
        isConnected -> "Disconnect"
        !isServerConfigured -> "Configure Server Endpoint"
        else -> "Connect"
    }

    val shape: Shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .scale(scale)
            .testTag("vpn_connect_button")
            .drawBehind {
                drawRoundRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            endColor.copy(alpha = 0.42f),
                            Color.Transparent
                        ),
                        center = Offset(size.width / 2f, size.height / 2f),
                        radius = size.width * 0.65f
                    ),
                    cornerRadius = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx())
                )
            }
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(startColor, endColor)))
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.35f), Color.Transparent)
                ),
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = Color.White),
                role = Role.Button,
                onClick = {
                    if (hapticsEnabled) {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    }
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isConnecting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = Color.White,
                    strokeWidth = 2.4.dp
                )
            } else {
                Icon(
                    imageVector = if (isConnected) Icons.Rounded.PowerSettingsNew else Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White
            )
        }
    }
}

object TelemetryFormatters {
    fun formatSpeed(bytesPerSec: Long): String = when {
        bytesPerSec >= 1_000_000L -> String.format("%.2f MB/s", bytesPerSec / 1_000_000.0)
        bytesPerSec >= 1_000L -> String.format("%.1f KB/s", bytesPerSec / 1_000.0)
        else -> "$bytesPerSec B/s"
    }

    fun formatBytes(bytes: Long): String = when {
        bytes >= 1_073_741_824L -> String.format("%.2f GB", bytes / 1_073_741_824.0)
        bytes >= 1_048_576L -> String.format("%.2f MB", bytes / 1_048_576.0)
        bytes >= 1_024L -> String.format("%.1f KB", bytes / 1_024.0)
        else -> "$bytes B"
    }

    fun formatDuration(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return String.format("%02d:%02d:%02d", hours, minutes, seconds)
    }
}
