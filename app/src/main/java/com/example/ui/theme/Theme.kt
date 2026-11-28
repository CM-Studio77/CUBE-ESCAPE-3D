package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val StudioLightColorScheme = lightColorScheme(
    primary = StudioAccentPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD5),
    onPrimaryContainer = Color(0xFF410002),
    secondary = StudioAccentSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE7FF),
    onSecondaryContainer = Color(0xFF001B47),
    tertiary = StudioAccentTertiary,
    onTertiary = Color.White,
    background = StudioCreamBg,
    onBackground = StudioInkPrimary,
    surface = StudioSurface,
    onSurface = StudioInkPrimary,
    surfaceVariant = StudioSurfaceVariant,
    onSurfaceVariant = StudioInkSecondary,
    outline = StudioOutline
)

private val StudioDarkColorScheme = darkColorScheme(
    primary = ObsidianAccentPrimary,
    onPrimary = Color(0xFF3E0501),
    primaryContainer = Color(0xFF5D1811),
    onPrimaryContainer = Color(0xFFFFDAD5),
    secondary = ObsidianAccentSecondary,
    onSecondary = Color(0xFF002154),
    secondaryContainer = Color(0xFF1A3466),
    onSecondaryContainer = Color(0xFFDCE7FF),
    tertiary = ObsidianAccentTertiary,
    onTertiary = Color(0xFF003826),
    background = ObsidianDeepBg,
    onBackground = ObsidianTextPrimary,
    surface = ObsidianSurface,
    onSurface = ObsidianTextPrimary,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = ObsidianTextSecondary,
    outline = ObsidianOutline
)

@Composable
fun ArrowCubeTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) StudioDarkColorScheme else StudioLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = ArrowCubeTypography,
        content = content
    )
}
