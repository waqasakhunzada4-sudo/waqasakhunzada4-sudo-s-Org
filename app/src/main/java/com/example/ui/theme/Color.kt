package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class AppThemeMode(val storageKey: String) {
    OBSIDIAN_BLUE("obsidian_blue"),
    ROYAL_LIGHT("royal_light"),
    BLACK_AND_WHITE("black_and_white");

    companion object {
        fun fromKey(key: String?): AppThemeMode =
            entries.firstOrNull { it.storageKey == key } ?: OBSIDIAN_BLUE
    }
}

// Exact canvas background of the official uploaded GST logo (#212727) so framed brand marks render seamlessly
val BrandLogoCanvas = Color(0xFF212727)

@Immutable
data class AppThemeColors(
    val mode: AppThemeMode,
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val card: Color,
    val elevatedCard: Color,
    val border: Color,
    val strongBorder: Color,
    val divider: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryGlow: Color,
    val primaryDeep: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val authGradientMid: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val error: Color,
    val errorContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val secondaryButtonBg: Color,
    val secondaryButtonText: Color,
    val secondaryButtonBorder: Color,
    val cardElevation: Dp
)

// THEME 1 — EXISTING THEME ONE (Obsidian Dark + Shiny Blue Accent) — Preserved exact hex palette
val ObsidianBlueColors = AppThemeColors(
    mode = AppThemeMode.OBSIDIAN_BLUE,
    isDark = true,
    background = Color(0xFF070B14),
    surface = Color(0xFF0E1525),
    card = Color(0xFF141E33),
    elevatedCard = Color(0xFF1A2742),
    border = Color(0xFF253556),
    strongBorder = Color(0xFF334873),
    divider = Color(0xFF253556),
    primary = Color(0xFF2E90FA),
    onPrimary = Color(0xFFFFFFFF),
    primaryGlow = Color(0xFF53B1FD),
    primaryDeep = Color(0xFF155EEF),
    primaryContainer = Color(0xFF102A56),
    onPrimaryContainer = Color(0xFF53B1FD),
    authGradientMid = Color(0xFF0C1A36),
    textPrimary = Color(0xFFF2F4F7),
    textSecondary = Color(0xFF98A2B3),
    textMuted = Color(0xFF667085),
    success = Color(0xFF12B76A),
    successContainer = Color(0xFF083923),
    warning = Color(0xFFF79009),
    warningContainer = Color(0xFF3E2406),
    error = Color(0xFFF04438),
    errorContainer = Color(0xFF421210),
    info = Color(0xFF36BFFA),
    infoContainer = Color(0xFF0B3247),
    secondaryButtonBg = Color(0xFF141E33),
    secondaryButtonText = Color(0xFF53B1FD),
    secondaryButtonBorder = Color(0xFF253556),
    cardElevation = 0.dp
)

// THEME 2 — EXISTING THEME TWO (Royal Blue Light) — Clean high-contrast light athletic SaaS palette
val RoyalLightColors = AppThemeColors(
    mode = AppThemeMode.ROYAL_LIGHT,
    isDark = false,
    background = Color(0xFFF4F7FC),
    surface = Color(0xFFFFFFFF),
    card = Color(0xFFFFFFFF),
    elevatedCard = Color(0xFFF8FAFF),
    border = Color(0xFFD8E2F2),
    strongBorder = Color(0xFF94A8CB),
    divider = Color(0xFFE3EAF5),
    primary = Color(0xFF155EEF),
    onPrimary = Color(0xFFFFFFFF),
    primaryGlow = Color(0xFF155EEF),
    primaryDeep = Color(0xFF0E44B8),
    primaryContainer = Color(0xFFE5EEFF),
    onPrimaryContainer = Color(0xFF103F99),
    authGradientMid = Color(0xFFE6EEFF),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    textMuted = Color(0xFF64748B),
    success = Color(0xFF079455),
    successContainer = Color(0xFFE6F7EE),
    warning = Color(0xFFD97706),
    warningContainer = Color(0xFFFEF3C7),
    error = Color(0xFFD92D20),
    errorContainer = Color(0xFFFEE4E2),
    info = Color(0xFF0284C7),
    infoContainer = Color(0xFFE0F2FE),
    secondaryButtonBg = Color(0xFFFFFFFF),
    secondaryButtonText = Color(0xFF155EEF),
    secondaryButtonBorder = Color(0xFFBBD0F7),
    cardElevation = 2.dp
)

// THEME 3 — BLACK & WHITE PROFESSIONAL THEME — Strict monochrome white, charcoal, black & grey
val BlackAndWhiteColors = AppThemeColors(
    mode = AppThemeMode.BLACK_AND_WHITE,
    isDark = false,
    background = Color(0xFFF7F7F8),
    surface = Color(0xFFFFFFFF),
    card = Color(0xFFFFFFFF),
    elevatedCard = Color(0xFFFFFFFF),
    border = Color(0xFFE2E2E5),
    strongBorder = Color(0xFF18181B),
    divider = Color(0xFFE4E4E7),
    primary = Color(0xFF0A0A0A),
    onPrimary = Color(0xFFFFFFFF),
    primaryGlow = Color(0xFF0A0A0A),
    primaryDeep = Color(0xFF000000),
    primaryContainer = Color(0xFFEDEDEF),
    onPrimaryContainer = Color(0xFF0A0A0A),
    authGradientMid = Color(0xFFEEEEF0),
    textPrimary = Color(0xFF0A0A0A),
    textSecondary = Color(0xFF3F3F46),
    textMuted = Color(0xFF666666),
    success = Color(0xFF18181B),
    successContainer = Color(0xFFEDEDEF),
    warning = Color(0xFF3F3F46),
    warningContainer = Color(0xFFF1F1F3),
    error = Color(0xFF0A0A0A),
    errorContainer = Color(0xFFE5E5E7),
    info = Color(0xFF27272A),
    infoContainer = Color(0xFFF2F2F4),
    secondaryButtonBg = Color(0xFFFFFFFF),
    secondaryButtonText = Color(0xFF0A0A0A),
    secondaryButtonBorder = Color(0xFF0A0A0A),
    cardElevation = 3.dp
)
