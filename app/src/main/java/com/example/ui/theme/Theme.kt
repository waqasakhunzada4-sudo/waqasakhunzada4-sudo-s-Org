package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

val LocalAppThemeColors = staticCompositionLocalOf { ObsidianBlueColors }

object AppTheme {
    val colors: AppThemeColors
        @Composable
        @ReadOnlyComposable
        get() = LocalAppThemeColors.current
}

fun themeColorsFor(mode: AppThemeMode): AppThemeColors = when (mode) {
    AppThemeMode.OBSIDIAN_BLUE -> ObsidianBlueColors
    AppThemeMode.ROYAL_LIGHT -> RoyalLightColors
    AppThemeMode.BLACK_AND_WHITE -> BlackAndWhiteColors
}

private fun toMaterialColorScheme(c: AppThemeColors) = if (c.isDark) {
    darkColorScheme(
        primary = c.primary,
        onPrimary = c.onPrimary,
        primaryContainer = c.primaryContainer,
        onPrimaryContainer = c.onPrimaryContainer,
        secondary = c.primaryGlow,
        onSecondary = c.background,
        secondaryContainer = c.primaryContainer,
        onSecondaryContainer = c.onPrimaryContainer,
        tertiary = c.success,
        onTertiary = c.background,
        tertiaryContainer = c.successContainer,
        onTertiaryContainer = c.success,
        background = c.background,
        onBackground = c.textPrimary,
        surface = c.surface,
        onSurface = c.textPrimary,
        surfaceVariant = c.card,
        onSurfaceVariant = c.textSecondary,
        surfaceContainerLowest = c.background,
        surfaceContainerLow = c.surface,
        surfaceContainer = c.card,
        surfaceContainerHigh = c.elevatedCard,
        surfaceContainerHighest = c.elevatedCard,
        outline = c.strongBorder,
        outlineVariant = c.border,
        error = c.error,
        onError = c.onPrimary,
        errorContainer = c.errorContainer,
        onErrorContainer = c.error
    )
} else {
    lightColorScheme(
        primary = c.primary,
        onPrimary = c.onPrimary,
        primaryContainer = c.primaryContainer,
        onPrimaryContainer = c.onPrimaryContainer,
        secondary = c.primaryDeep,
        onSecondary = c.onPrimary,
        secondaryContainer = c.primaryContainer,
        onSecondaryContainer = c.onPrimaryContainer,
        tertiary = c.success,
        onTertiary = c.onPrimary,
        tertiaryContainer = c.successContainer,
        onTertiaryContainer = c.success,
        background = c.background,
        onBackground = c.textPrimary,
        surface = c.surface,
        onSurface = c.textPrimary,
        surfaceVariant = c.card,
        onSurfaceVariant = c.textSecondary,
        surfaceContainerLowest = c.surface,
        surfaceContainerLow = c.background,
        surfaceContainer = c.card,
        surfaceContainerHigh = c.elevatedCard,
        surfaceContainerHighest = c.elevatedCard,
        outline = c.strongBorder,
        outlineVariant = c.border,
        error = c.error,
        onError = c.onPrimary,
        errorContainer = c.errorContainer,
        onErrorContainer = c.error
    )
}

private val GymShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun GymSalesTrackerTheme(
    themeMode: AppThemeMode = AppThemeMode.OBSIDIAN_BLUE,
    isUrdu: Boolean = false,
    content: @Composable () -> Unit
) {
    val colors = themeColorsFor(themeMode)
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !colors.isDark
                controller.isAppearanceLightNavigationBars = !colors.isDark
            }
        }
    }

    CompositionLocalProvider(LocalAppThemeColors provides colors) {
        MaterialTheme(
            colorScheme = toMaterialColorScheme(colors),
            typography = buildAppTypography(isUrdu = isUrdu),
            shapes = GymShapes,
            content = content
        )
    }
}
