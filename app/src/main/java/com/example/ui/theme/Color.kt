package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Light Ceramic Studio Palette
val StudioCreamBg = Color(0xFFF5F1E8)
val StudioSandBg = Color(0xFFE7DFD0)
val StudioSurface = Color(0xFFFFFDF9)
val StudioSurfaceVariant = Color(0xFFEDE6D9)
val StudioInkPrimary = Color(0xFF1A202C)
val StudioInkSecondary = Color(0xFF5A6270)
val StudioAccentPrimary = Color(0xFFE24A3B)
val StudioAccentSecondary = Color(0xFF2563EB)
val StudioAccentTertiary = Color(0xFF0E9F6E)
val StudioOutline = Color(0xFFD6CEC0)

// Dark Obsidian Studio Palette
val ObsidianDeepBg = Color(0xFF10141E)
val ObsidianMidBg = Color(0xFF181E2C)
val ObsidianSurface = Color(0xFF1E2536)
val ObsidianSurfaceVariant = Color(0xFF273046)
val ObsidianTextPrimary = Color(0xFFF3F5F8)
val ObsidianTextSecondary = Color(0xFFA0ABBE)
val ObsidianAccentPrimary = Color(0xFFFF6656)
val ObsidianAccentSecondary = Color(0xFF5B9BFF)
val ObsidianAccentTertiary = Color(0xFF2DD4A0)
val ObsidianOutline = Color(0xFF333F59)

// Glossy Enamel Arrow Palette (Vibrant & High-Contrast on both Ceramic Ivory and Dark Slate)
data class ArrowEnamelStyle(
    val fill: Color,
    val rim: Color,
    val highlight: Color,
    val particle: Color
)

val ArrowEnamelPalette = listOf(
    // 0: Crisp Crimson Red
    ArrowEnamelStyle(
        fill = Color(0xFFE53935),
        rim = Color(0xFFB71C1C),
        highlight = Color(0xFFFFCDD2),
        particle = Color(0xFFEF5350)
    ),
    // 1: Vibrant Cobalt Blue
    ArrowEnamelStyle(
        fill = Color(0xFF2563EB),
        rim = Color(0xFF1D4ED8),
        highlight = Color(0xFFBFDBFE),
        particle = Color(0xFF60A5FA)
    ),
    // 2: Emerald Leaf Green
    ArrowEnamelStyle(
        fill = Color(0xFF16A34A),
        rim = Color(0xFF15803D),
        highlight = Color(0xFFBBF7D0),
        particle = Color(0xFF4ADE80)
    ),
    // 3: Warm Marigold Amber
    ArrowEnamelStyle(
        fill = Color(0xFFF59E0B),
        rim = Color(0xFFD97706),
        highlight = Color(0xFFFEF3C7),
        particle = Color(0xFFFBBF24)
    ),
    // 4: Vivid Royal Purple
    ArrowEnamelStyle(
        fill = Color(0xFF8B5CF6),
        rim = Color(0xFF6D28D9),
        highlight = Color(0xFFDDD6FE),
        particle = Color(0xFFA78BFA)
    ),
    // 5: Bright Sky Teal
    ArrowEnamelStyle(
        fill = Color(0xFF0891B2),
        rim = Color(0xFF0E7490),
        highlight = Color(0xFFCFFAFE),
        particle = Color(0xFF22D3EE)
    ),
    // 6: Vivid Magenta Rose
    ArrowEnamelStyle(
        fill = Color(0xFFEC4899),
        rim = Color(0xFFBE185D),
        highlight = Color(0xFFFBCFE8),
        particle = Color(0xFFF472B6)
    )
)

val GoldStarColor = Color(0xFFF5A623)
val HeartFullColor = Color(0xFFE94E3D)
val HintGlowColor = Color(0xFFFFC107)
