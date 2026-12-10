package fr.maison.reseau.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF0B57D0),
    primaryContainer = Color(0xFFD3E3FD),
    onPrimaryContainer = Color(0xFF041E49),
    surface = Color(0xFFFDFBFF),
    surfaceVariant = Color(0xFFE1E2EC),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA8C7FA),
    primaryContainer = Color(0xFF0842A0),
    onPrimaryContainer = Color(0xFFD3E3FD),
    surface = Color(0xFF1A1C1E),
    surfaceVariant = Color(0xFF44474F),
)

@Composable
fun VaoHomeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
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
