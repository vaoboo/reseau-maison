package fr.maison.reseau.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import fr.maison.reseau.ThemeMode

@Immutable
class AppColors(
    val background: Color,
    val surface: Color,
    val outlineCard: Color,
    val divider: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val outline: Color,
    val primary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val navBar: Color,
    val neutralChip: Color,
    val okContainer: Color,
    val onOkContainer: Color,
    val okBorder: Color,
    val okBar: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val error: Color,
    val warning: Color,
)

val LightColors = AppColors(
    background = Color(0xFFF8FAFD),
    surface = Color(0xFFFFFFFF),
    outlineCard = Color(0xFFE3E8EF),
    divider = Color(0xFFEEF1F5),
    onSurface = Color(0xFF1F1F1F),
    onSurfaceVariant = Color(0xFF444746),
    outline = Color(0xFF747775),
    primary = Color(0xFF0B57D0),
    primaryContainer = Color(0xFFD3E3FD),
    onPrimaryContainer = Color(0xFF041E49),
    navBar = Color(0xFFF0F4F9),
    neutralChip = Color(0xFFE9EEF6),
    okContainer = Color(0xFFC4EED0),
    onOkContainer = Color(0xFF0D3A1C),
    okBorder = Color(0xFF3C7A53),
    okBar = Color(0xFF188038),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF8C1D18),
    error = Color(0xFFB3261C),
    warning = Color(0xFF8A5A00),
)

val DarkColors = AppColors(
    background = Color(0xFF131314),
    surface = Color(0xFF1E1F20),
    outlineCard = Color(0xFF333537),
    divider = Color(0xFF2B2D30),
    onSurface = Color(0xFFE3E3E3),
    onSurfaceVariant = Color(0xFFC4C7C5),
    outline = Color(0xFF8E918F),
    primary = Color(0xFFA8C7FA),
    primaryContainer = Color(0xFF0842A0),
    onPrimaryContainer = Color(0xFFD3E3FD),
    navBar = Color(0xFF1E1F20),
    neutralChip = Color(0xFF2B2D30),
    okContainer = Color(0xFF0F5223),
    onOkContainer = Color(0xFFC4EED0),
    okBorder = Color(0xFF6DD58C),
    okBar = Color(0xFF6DD58C),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    error = Color(0xFFF2B8B5),
    warning = Color(0xFFFDD663),
)

val LocalAppColors = staticCompositionLocalOf { LightColors }

@Composable
fun AppTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = mode == ThemeMode.Dark || (mode == ThemeMode.System && isSystemInDarkTheme())
    val c = if (dark) DarkColors else LightColors
    val scheme = if (dark) {
        darkColorScheme(primary = c.primary, primaryContainer = c.primaryContainer, background = c.background, surface = c.surface)
    } else {
        lightColorScheme(primary = c.primary, primaryContainer = c.primaryContainer, background = c.background, surface = c.surface)
    }
    val activity = LocalContext.current as? ComponentActivity
    SideEffect {
        // Bars take the background color; status bar icons flip with the theme.
        val bar = c.background.toArgb()
        val style = if (dark) SystemBarStyle.dark(bar) else SystemBarStyle.light(bar, bar)
        activity?.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }
    CompositionLocalProvider(LocalAppColors provides c) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

object StatusColors {
    val Good = Color(0xFF1E8E3E)
    val Warn = Color(0xFFF9AB00)
    val Bad = Color(0xFFD93025)
    val Unknown = Color(0xFF80868B)

    // Variantes « conteneur » claires pour les bandeaux.
    val GoodContainer = Color(0xFFC4EED0)
    val WarnContainer = Color(0xFFFEEFC3)
    val BadContainer = Color(0xFFFAD2CF)
    val UnknownContainer = Color(0xFFE3E8EF)

    // Variantes sombres des conteneurs.
    val GoodContainerDark = Color(0xFF0F3D1C)
    val WarnContainerDark = Color(0xFF4A3A00)
    val BadContainerDark = Color(0xFF5C1A15)
    val UnknownContainerDark = Color(0xFF2E3238)
}

@Composable
fun Thresholds.Level.containerColor(): Color {
    val dark = isSystemInDarkTheme()
    return when (this) {
        Thresholds.Level.Good -> if (dark) StatusColors.GoodContainerDark else StatusColors.GoodContainer
        Thresholds.Level.Warn -> if (dark) StatusColors.WarnContainerDark else StatusColors.WarnContainer
        Thresholds.Level.Bad -> if (dark) StatusColors.BadContainerDark else StatusColors.BadContainer
        Thresholds.Level.Unknown -> if (dark) StatusColors.UnknownContainerDark else StatusColors.UnknownContainer
    }
}

@Composable
fun onContainerColor(): Color = if (isSystemInDarkTheme()) Color(0xFFE6E6E6) else Color(0xFF1F1F1F)

fun Thresholds.Level.color(): Color = when (this) {
    Thresholds.Level.Good -> StatusColors.Good
    Thresholds.Level.Warn -> StatusColors.Warn
    Thresholds.Level.Bad -> StatusColors.Bad
    Thresholds.Level.Unknown -> StatusColors.Unknown
}
