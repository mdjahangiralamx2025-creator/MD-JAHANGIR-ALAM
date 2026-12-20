package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class JzThemeColors(
    val obsidianBg: Color,
    val surfaceDock: Color,
    val surfaceCard: Color,
    val surfaceElevated: Color,
    val borderSubtle: Color,
    val cyanPrimary: Color,
    val cyanContainer: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val pillHighlightBorder: Color
)

val JzDarkColors = JzThemeColors(
    obsidianBg = Color(0xFF0B0F17),
    surfaceDock = Color(0xFF131924),
    surfaceCard = Color(0xFF1B2332),
    surfaceElevated = Color(0xFF232D40),
    borderSubtle = Color(0xFF2C384E),
    cyanPrimary = Color(0xFF00E5FF),
    cyanContainer = Color(0xFF003844),
    textPrimary = Color(0xFFF3F6FC),
    textSecondary = Color(0xFF9AA8C1),
    textMuted = Color(0xFF6B7994),
    pillHighlightBorder = Color(0x47FFFFFF)
)

val JzLightColors = JzThemeColors(
    obsidianBg = Color(0xFFF1F5F9),
    surfaceDock = Color(0xFFFFFFFF),
    surfaceCard = Color(0xFFF1F5F9),
    surfaceElevated = Color(0xFFE2E8F0),
    borderSubtle = Color(0xFFCBD5E1),
    cyanPrimary = Color(0xFF0284C7),
    cyanContainer = Color(0xFFE0F2FE),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    textMuted = Color(0xFF64748B),
    pillHighlightBorder = Color(0x28000000)
)

val LocalJzColors = staticCompositionLocalOf { JzDarkColors }

// Dynamic theme-aware color tokens (Dark Mode & Light Mode)
val ObsidianBg: Color
    @Composable @ReadOnlyComposable get() = LocalJzColors.current.obsidianBg
val SurfaceDock: Color
    @Composable @ReadOnlyComposable get() = LocalJzColors.current.surfaceDock
val SurfaceCard: Color
    @Composable @ReadOnlyComposable get() = LocalJzColors.current.surfaceCard
val SurfaceElevated: Color
    @Composable @ReadOnlyComposable get() = LocalJzColors.current.surfaceElevated
val BorderSubtle: Color
    @Composable @ReadOnlyComposable get() = LocalJzColors.current.borderSubtle
val CyanPrimary: Color
    @Composable @ReadOnlyComposable get() = LocalJzColors.current.cyanPrimary
val CyanContainer: Color
    @Composable @ReadOnlyComposable get() = LocalJzColors.current.cyanContainer
val TextPrimary: Color
    @Composable @ReadOnlyComposable get() = LocalJzColors.current.textPrimary
val TextSecondary: Color
    @Composable @ReadOnlyComposable get() = LocalJzColors.current.textSecondary
val TextMuted: Color
    @Composable @ReadOnlyComposable get() = LocalJzColors.current.textMuted
val PillHighlightBorder: Color
    @Composable @ReadOnlyComposable get() = LocalJzColors.current.pillHighlightBorder

val CoralAccent = Color(0xFFFF6B35)
val EmeraldLive = Color(0xFF10B981)
val AmberWarn = Color(0xFFF59E0B)
val CrimsonDanger = Color(0xFFE11D48)

// Restored vivid action grid semantic colors (bright & unmistakable in both Dark and Light mode)
val BtnDeleteData = Color(0xFFD92D47)
val BtnIg = Color(0xFFD62976)
val BtnFb = Color(0xFF1877F2)
val BtnFbUid = Color(0xFF0891B2)
val BtnCopyCookies = Color(0xFF7C3AED)
val BtnMacChanger = Color(0xFF2563EB)
val BtnDesktopActive = Color(0xFF059669)
val BtnDesktopOff = Color(0xFF0D9488)
val BtnCustomDevice = Color(0xFF4F5D75)
val BtnProxyOn = Color(0xFF0284C7)
val BtnProxyOff = Color(0xFF0EA5E9)
val BtnClearView = Color(0xFF6D28D9)
val BtnSheet = Color(0xFF16A34A)
val BtnNext = Color(0xFFF97316)
val BtnReload = Color(0xFF475569)
