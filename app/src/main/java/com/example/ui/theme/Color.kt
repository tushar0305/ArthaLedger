package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Sovereign Emerald & Burnished Gold Palette — Refined Apple-level restraint
val EmeraldPrimaryLight = Color(0xFF0A5C48)
val EmeraldOnPrimaryLight = Color(0xFFFFFFFF)
val EmeraldContainerLight = Color(0xFFD6F1E7)
val EmeraldOnContainerLight = Color(0xFF052B21)

val GoldSecondaryLight = Color(0xFF9A6D0A)
val GoldOnSecondaryLight = Color(0xFFFFFFFF)
val GoldContainerLight = Color(0xFFFAF0D4)
val GoldOnContainerLight = Color(0xFF332100)

val SlateTertiaryLight = Color(0xFF24547A)
val SlateOnTertiaryLight = Color(0xFFFFFFFF)
val SlateContainerLight = Color(0xFFD8EBFB)
val SlateOnContainerLight = Color(0xFF0A243B)

val AlabasterBackgroundLight = Color(0xFFF5F4EF)
val SurfaceLight = Color(0xFFFFFFFF)
val SurfaceVariantLight = Color(0xFFECEBE5)
val OnSurfaceLight = Color(0xFF111816)
val OnSurfaceVariantLight = Color(0xFF54615C)
val OutlineLight = Color(0xFFD2D7D4)

val ErrorLight = Color(0xFFC23030)
val OnErrorLight = Color(0xFFFFFFFF)
val ErrorContainerLight = Color(0xFFFCE6E6)
val OnErrorContainerLight = Color(0xFF470808)

// Dark Theme Palette — Obsidian & Sovereign Emerald
val EmeraldPrimaryDark = Color(0xFF4AD9AD)
val EmeraldOnPrimaryDark = Color(0xFF00382A)
val EmeraldContainerDark = Color(0xFF0B4637)
val EmeraldOnContainerDark = Color(0xFFC6F5E5)

val GoldSecondaryDark = Color(0xFFE8BE5A)
val GoldOnSecondaryDark = Color(0xFF3C2A00)
val GoldContainerDark = Color(0xFF4D3706)
val GoldOnContainerDark = Color(0xFFFFE5A8)

val SlateTertiaryDark = Color(0xFF92C5F2)
val SlateOnTertiaryDark = Color(0xFF003354)
val SlateContainerDark = Color(0xFF184264)
val SlateOnContainerDark = Color(0xFFD7ECFF)

val ObsidianBackgroundDark = Color(0xFF0A0F11)
val SurfaceDark = Color(0xFF121A1D)
val SurfaceVariantDark = Color(0xFF1A2529)
val OnSurfaceDark = Color(0xFFEDF2F0)
val OnSurfaceVariantDark = Color(0xFF9AA9A4)
val OutlineDark = Color(0xFF2B393E)

val ErrorDark = Color(0xFFFF867F)
val OnErrorDark = Color(0xFF600B0B)
val ErrorContainerDark = Color(0xFF6E1A16)
val OnErrorContainerDark = Color(0xFFFFDAD6)

@Immutable
data class FinanceSemanticColors(
    val positive: Color,
    val positiveContainer: Color,
    val negative: Color,
    val negativeContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val goldAccent: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val heroOnSurface: Color,
    val heroMuted: Color,
    val heroNegative: Color,
    val hairline: Color,
    val surfaceSubtle: Color,
    val shimmerBase: Color,
    val shimmerHighlight: Color,
    val chartIncome: Color,
    val chartExpense: Color,
    val chartEmi: Color,
    val chartReceivable: Color
)

val LightFinanceColors = FinanceSemanticColors(
    positive = Color(0xFF0B7A57),
    positiveContainer = Color(0xFFE0F5ED),
    negative = Color(0xFFC23030),
    negativeContainer = Color(0xFFFCE8E8),
    warning = Color(0xFFB56A00),
    warningContainer = Color(0xFFFEF1D8),
    goldAccent = Color(0xFFB88614),
    heroStart = Color(0xFF0A3329),
    heroEnd = Color(0xFF0E4436),
    heroOnSurface = Color(0xFFF7FAF9),
    heroMuted = Color(0xFFA8CEC3),
    heroNegative = Color(0xFFFFB4AB),
    hairline = Color(0x16111816),
    surfaceSubtle = Color(0xFFEFEEE8),
    shimmerBase = Color(0xFFE7E6E0),
    shimmerHighlight = Color(0xFFF6F5F0),
    chartIncome = Color(0xFF0D8760),
    chartExpense = Color(0xFFD14B40),
    chartEmi = Color(0xFFC28416),
    chartReceivable = Color(0xFF266C9F)
)

val DarkFinanceColors = FinanceSemanticColors(
    positive = Color(0xFF4AD9AD),
    positiveContainer = Color(0xFF0D382C),
    negative = Color(0xFFFF7B74),
    negativeContainer = Color(0xFF421717),
    warning = Color(0xFFFFBE55),
    warningContainer = Color(0xFF3E2A06),
    goldAccent = Color(0xFFE8BE5A),
    heroStart = Color(0xFF0B2720),
    heroEnd = Color(0xFF10372D),
    heroOnSurface = Color(0xFFF2F7F5),
    heroMuted = Color(0xFF93BFB2),
    heroNegative = Color(0xFFFFB4AB),
    hairline = Color(0x1DEDF2F0),
    surfaceSubtle = Color(0xFF172226),
    shimmerBase = Color(0xFF192428),
    shimmerHighlight = Color(0xFF233237),
    chartIncome = Color(0xFF4AD9AD),
    chartExpense = Color(0xFFFF7B74),
    chartEmi = Color(0xFFE8BE5A),
    chartReceivable = Color(0xFF7CB8F0)
)

val LocalFinanceColors = staticCompositionLocalOf { LightFinanceColors }
