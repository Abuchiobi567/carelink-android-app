package com.example.carelink.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = Light.Accent,
    onPrimary = Color.White,
    primaryContainer = Light.AccentContainer,
    onPrimaryContainer = Light.OnAccentContainer,
    secondary = Light.Accent,
    onSecondary = Color.White,
    secondaryContainer = Light.AccentContainer,
    onSecondaryContainer = Light.OnAccentContainer,
    background = Light.Ground,
    onBackground = Light.Ink,
    surface = Light.Surface,
    onSurface = Light.Ink,
    surfaceVariant = Color(0xFFEFEDFB),
    onSurfaceVariant = Light.InkMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFEFEDFB),
    outline = Light.LineStrong,
    outlineVariant = Light.Line,
    error = Light.Error,
    onError = Color.White,
    errorContainer = Light.ErrorContainer,
    onErrorContainer = Color(0xFF7A1A12),
)

private val DarkColors = darkColorScheme(
    primary = Dark.Accent,
    onPrimary = Dark.OnAccent,
    primaryContainer = Dark.AccentContainer,
    onPrimaryContainer = Dark.OnAccentContainer,
    secondary = Dark.Accent,
    onSecondary = Dark.OnAccent,
    secondaryContainer = Dark.AccentContainer,
    onSecondaryContainer = Dark.OnAccentContainer,
    background = Dark.Ground,
    onBackground = Dark.Ink,
    surface = Dark.Surface,
    onSurface = Dark.Ink,
    surfaceVariant = Dark.SurfaceHigh,
    onSurfaceVariant = Dark.InkMuted,
    surfaceContainerLowest = Dark.Ground,
    surfaceContainerLow = Dark.Surface,
    surfaceContainer = Dark.Surface,
    surfaceContainerHigh = Dark.SurfaceHigh,
    surfaceContainerHighest = Dark.SurfaceHigh,
    outline = Dark.LineStrong,
    outlineVariant = Dark.Line,
    error = Dark.Error,
    onError = Color(0xFF3B0A06),
    errorContainer = Dark.ErrorContainer,
    onErrorContainer = Color(0xFFFFDAD5),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private val LocalCareLinkColors = staticCompositionLocalOf { LightExtra }

// wraps the whole app in Material3. light/dark by default follows the system,
// but the settings screen can force one or the other via forceDarkMode.
@Composable
fun CareLinkTheme(
    forceDarkMode: Boolean? = null,
    content: @Composable () -> Unit
) {
    val useDark = forceDarkMode ?: isSystemInDarkTheme()
    CompositionLocalProvider(LocalCareLinkColors provides if (useDark) DarkExtra else LightExtra) {
        MaterialTheme(
            colorScheme = if (useDark) DarkColors else LightColors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}

object CareLinkTheme {
    /** Status, priority and overdue colours for the current light/dark mode. */
    val colors: CareLinkColors
        @Composable @ReadOnlyComposable get() = LocalCareLinkColors.current
}
