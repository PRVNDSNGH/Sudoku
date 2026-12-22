package com.sudoku.game.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.sudoku.game.game.ThemeMode

private val LightColors = lightColorScheme(
    primary = Color(0xFF3F51B5),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDEE1FF),
    onPrimaryContainer = Color(0xFF0F1B5C),
    secondaryContainer = Color(0xFFE3E6F7),
    onSecondaryContainer = Color(0xFF1B2250),
    background = Color(0xFFF5F6FC),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE6E8F4),
    onSurfaceVariant = Color(0xFF52566B),
    outlineVariant = Color(0xFFC9CCDF),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB4BCFF),
    onPrimary = Color(0xFF14206B),
    primaryContainer = Color(0xFF2C3A8C),
    onPrimaryContainer = Color(0xFFDEE1FF),
    secondaryContainer = Color(0xFF2B3050),
    onSecondaryContainer = Color(0xFFDEE1FF),
    background = Color(0xFF11131C),
    surface = Color(0xFF1A1D2B),
    surfaceVariant = Color(0xFF2A2E42),
    onSurfaceVariant = Color(0xFFB5B9D0),
    outlineVariant = Color(0xFF3D4260),
)

/** Accent colour per difficulty, used on the menu cards and game header. */
fun difficultyColor(index: Int): Color = when (index) {
    0 -> Color(0xFF00897B)
    1 -> Color(0xFF43A047)
    2 -> Color(0xFF1E88E5)
    3 -> Color(0xFFFB8C00)
    4 -> Color(0xFFE53935)
    else -> Color(0xFF8E24AA)
}

@Composable
fun SudokuTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val scheme = if (dark) DarkColors else LightColors
    MaterialTheme(colorScheme = scheme, content = content)
}
