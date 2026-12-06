package com.khetantechnologies.urjaadmin.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp

/** Window width classes from `docs/design-system.md` → Layout and navigation. */
enum class WindowWidthClass { COMPACT, MEDIUM, EXPANDED }

fun widthClassFor(width: Dp, sizes: UrjaSizes = UrjaSizes()): WindowWidthClass = when {
    width < sizes.mediumBreakpoint -> WindowWidthClass.COMPACT
    width < sizes.expandedBreakpoint -> WindowWidthClass.MEDIUM
    else -> WindowWidthClass.EXPANDED
}

private val LocalUrjaColors = staticCompositionLocalOf { LightUrjaColors }
private val LocalUrjaTypography = staticCompositionLocalOf { DefaultUrjaTypography }
private val LocalUrjaSpacing = staticCompositionLocalOf { UrjaSpacing() }
private val LocalUrjaSizes = staticCompositionLocalOf { UrjaSizes() }
private val LocalUrjaShapes = staticCompositionLocalOf { UrjaShapes() }

/** Set by the app shell; components use it for density (e.g. table row height). */
val LocalWindowWidthClass = staticCompositionLocalOf { WindowWidthClass.COMPACT }

/** Entry point for design tokens: `UrjaTheme.colors.primary`, `UrjaTheme.spacing.lg`, … */
object UrjaTheme {
    val colors: UrjaColors
        @Composable @ReadOnlyComposable get() = LocalUrjaColors.current
    val type: UrjaTypography
        @Composable @ReadOnlyComposable get() = LocalUrjaTypography.current
    val spacing: UrjaSpacing
        @Composable @ReadOnlyComposable get() = LocalUrjaSpacing.current
    val sizes: UrjaSizes
        @Composable @ReadOnlyComposable get() = LocalUrjaSizes.current
    val shapes: UrjaShapes
        @Composable @ReadOnlyComposable get() = LocalUrjaShapes.current
    val widthClass: WindowWidthClass
        @Composable @ReadOnlyComposable get() = LocalWindowWidthClass.current
}

/**
 * Provides the URJA Admin tokens and maps them onto Material 3, so Material components used
 * inside our wrappers pick up the same palette and type.
 */
@Composable
fun UrjaAdminTheme(
    colors: UrjaColors = LightUrjaColors,
    typography: UrjaTypography = DefaultUrjaTypography,
    content: @Composable () -> Unit,
) {
    val scheme = lightColorScheme(
        primary = colors.primary,
        onPrimary = colors.onPrimary,
        primaryContainer = colors.primaryContainer,
        onPrimaryContainer = colors.primary,
        secondary = colors.textSecondary,
        onSecondary = colors.surface,
        background = colors.background,
        onBackground = colors.textPrimary,
        surface = colors.surface,
        onSurface = colors.textPrimary,
        surfaceVariant = colors.surfaceAlt,
        onSurfaceVariant = colors.textSecondary,
        surfaceContainer = colors.surface,
        surfaceContainerHigh = colors.surface,
        surfaceContainerLow = colors.surface,
        outline = colors.outline,
        outlineVariant = colors.divider,
        error = colors.danger,
        onError = colors.onDanger,
        errorContainer = colors.dangerContainer,
        onErrorContainer = colors.dangerInk,
        scrim = colors.scrim,
    )
    val materialType = Typography(
        headlineSmall = typography.headline,
        titleLarge = typography.title,
        titleMedium = typography.subtitle,
        bodyLarge = typography.body,
        bodyMedium = typography.bodySmall,
        labelLarge = typography.label,
        labelMedium = typography.caption,
    )
    CompositionLocalProvider(
        LocalUrjaColors provides colors,
        LocalUrjaTypography provides typography,
    ) {
        MaterialTheme(colorScheme = scheme, typography = materialType, content = content)
    }
}
