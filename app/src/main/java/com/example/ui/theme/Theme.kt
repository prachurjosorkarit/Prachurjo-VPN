package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class ThemeStyle(val id: String, val label: String) {
    PURE_BLACK("pure_black", "Pure Black Liquid Glass"),
    DEEP_OBSIDIAN("deep_obsidian", "Deep Obsidian"),
    VIOLET_NEBULA("violet_nebula", "Violet Nebula");

    companion object {
        fun fromId(id: String): ThemeStyle = entries.firstOrNull { it.id == id } ?: PURE_BLACK
    }
}

@Immutable
data class PrachurjoExtendedColors(
    val glassSurface: Color,
    val glassBorder: Color,
    val glassHighlight: Color,
    val purpleGlow: Color,
    val success: Color,
    val successGlow: Color,
    val errorGlow: Color,
    val warning: Color,
    val textMuted: Color
)

val LocalPrachurjoColors = staticCompositionLocalOf {
    PrachurjoExtendedColors(
        glassSurface = ElevatedGlassSurface,
        glassBorder = GlassBorder,
        glassHighlight = GlassHighlightTop,
        purpleGlow = DeepVioletGlow,
        success = SuccessGreen,
        successGlow = SuccessGlow,
        errorGlow = ErrorGlow,
        warning = WarningAmber,
        textMuted = TextMuted
    )
}

val PrachurjoShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

@Composable
fun PrachurjoVpnTheme(
    themeStyle: ThemeStyle = ThemeStyle.PURE_BLACK,
    content: @Composable () -> Unit
) {
    val backgroundColor = when (themeStyle) {
        ThemeStyle.PURE_BLACK -> PureBlackBackground
        ThemeStyle.DEEP_OBSIDIAN -> DeepObsidianBackground
        ThemeStyle.VIOLET_NEBULA -> VioletNebulaBackground
    }

    val colorScheme = darkColorScheme(
        primary = PrimaryPurple,
        onPrimary = Color.White,
        primaryContainer = DeepVioletGlow,
        onPrimaryContainer = AccentLavender,
        secondary = SecondaryPurple,
        onSecondary = PureBlackBackground,
        secondaryContainer = Color(0xFF24193E),
        onSecondaryContainer = AccentLavender,
        tertiary = AccentLavender,
        onTertiary = PureBlackBackground,
        background = backgroundColor,
        onBackground = TextPrimary,
        surface = ObsidianSurface,
        onSurface = TextPrimary,
        surfaceVariant = Color(0xFF1D1A29),
        onSurfaceVariant = TextSecondary,
        outline = GlassBorder,
        outlineVariant = Color(0x18FFFFFF),
        error = ErrorRed,
        onError = Color.White
    )

    val extendedColors = PrachurjoExtendedColors(
        glassSurface = when (themeStyle) {
            ThemeStyle.PURE_BLACK -> Color(0xC413131A)
            ThemeStyle.DEEP_OBSIDIAN -> Color(0xCC171424)
            ThemeStyle.VIOLET_NEBULA -> Color(0xCC1D1533)
        },
        glassBorder = GlassBorder,
        glassHighlight = GlassHighlightTop,
        purpleGlow = DeepVioletGlow,
        success = SuccessGreen,
        successGlow = SuccessGlow,
        errorGlow = ErrorGlow,
        warning = WarningAmber,
        textMuted = TextMuted
    )

    CompositionLocalProvider(LocalPrachurjoColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PrachurjoTypography,
            shapes = PrachurjoShapes,
            content = content
        )
    }
}
