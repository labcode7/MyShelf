package com.localcine.player.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.localcine.player.domain.model.GlassIntensity
import com.localcine.player.domain.model.ThemeMode

@Immutable
data class MyShelfGlassTokens(
    val isDark: Boolean,
    val glassSurface: Color,
    val glassSurfaceElevated: Color,
    val glassBorder: Color,
    val glassInnerHighlight: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color
)

val LocalMyShelfGlass = staticCompositionLocalOf {
    MyShelfGlassTokens(
        isDark = true,
        glassSurface = DarkSurfaceContainer.copy(alpha = 0.78f),
        glassSurfaceElevated = DarkSurfaceContainerHigh.copy(alpha = 0.84f),
        glassBorder = DarkOnSurface.copy(alpha = 0.14f),
        glassInnerHighlight = DarkOnSurface.copy(alpha = 0.08f),
        warning = DarkWarning,
        onWarning = DarkOnWarning,
        warningContainer = DarkWarningContainer.copy(alpha = 0.85f),
        onWarningContainer = DarkOnWarningContainer
    )
}

private val MyShelfDarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnPrimary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSurface,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceContainerHigh,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    surfaceDim = DarkSurfaceDim,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest
)

private val MyShelfLightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnPrimary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSurface,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceContainerHigh,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    surfaceDim = LightSurfaceDim,
    surfaceContainerLowest = LightSurfaceContainerLowest,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest
)

@Composable
fun LocalCineTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    glassIntensity: GlassIntensity = GlassIntensity.FROSTED,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
    }

    val colorScheme = if (useDark) MyShelfDarkColorScheme else MyShelfLightColorScheme
    val surfaceAlpha = if (glassIntensity == GlassIntensity.FROSTED) 0.78f else 0.56f
    val elevatedAlpha = if (glassIntensity == GlassIntensity.FROSTED) 0.86f else 0.66f

    val glassTokens = if (useDark) {
        MyShelfGlassTokens(
            isDark = true,
            glassSurface = DarkSurfaceContainer.copy(alpha = surfaceAlpha),
            glassSurfaceElevated = DarkSurfaceContainerHigh.copy(alpha = elevatedAlpha),
            glassBorder = DarkOnSurface.copy(alpha = 0.14f),
            glassInnerHighlight = DarkOnSurface.copy(alpha = 0.08f),
            warning = DarkWarning,
            onWarning = DarkOnWarning,
            warningContainer = DarkWarningContainer.copy(alpha = 0.82f),
            onWarningContainer = DarkOnWarningContainer
        )
    } else {
        MyShelfGlassTokens(
            isDark = false,
            glassSurface = LightSurface.copy(alpha = surfaceAlpha),
            glassSurfaceElevated = LightSurfaceContainerHigh.copy(alpha = elevatedAlpha),
            glassBorder = LightOutlineVariant.copy(alpha = 0.72f),
            glassInnerHighlight = LightSurface.copy(alpha = 0.65f),
            warning = LightWarning,
            onWarning = LightOnWarning,
            warningContainer = LightWarningContainer.copy(alpha = 0.92f),
            onWarningContainer = LightOnWarningContainer
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !useDark
            insetsController.isAppearanceLightNavigationBars = !useDark
        }
    }

    CompositionLocalProvider(LocalMyShelfGlass provides glassTokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LocalCineTypography,
            content = content
        )
    }
}
