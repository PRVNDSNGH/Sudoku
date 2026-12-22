package com.sudoku.game.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.sudoku.game.game.Palette
import com.sudoku.game.game.Settings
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

/** Tints the standard scheme, so every palette stays readable by construction. */
private fun ColorScheme.tinted(primary: Color, onPrimary: Color, container: Color, background: Color, surface: Color, variant: Color) =
    copy(
        primary = primary, onPrimary = onPrimary,
        primaryContainer = container, secondaryContainer = container,
        background = background, surface = surface, surfaceVariant = variant,
    )

private fun light(primary: Long, container: Long, background: Long) = LightColors.tinted(
    Color(primary), Color.White, Color(container), Color(background), Color.White, Color(container),
).copy(onPrimaryContainer = Color(0xFF1C1B1F), onSecondaryContainer = Color(0xFF1C1B1F), onSurfaceVariant = Color(0xFF55555C))

private fun dark(primary: Long, container: Long, background: Long, surface: Long) = DarkColors.tinted(
    Color(primary), Color(0xFF111111), Color(container), Color(background), Color(surface), Color(container),
).copy(onPrimaryContainer = Color.White, onSecondaryContainer = Color.White, onSurfaceVariant = Color(0xFFC4C6CC))

private val AmoledColors = dark(0xFFB4BCFF, 0xFF1C1F2E, 0xFF000000, 0xFF0A0A0A)
private val PaperColors = light(0xFF7A4B1E, 0xFFEADBC0, 0xFFF6EEDD).copy(
    surface = Color(0xFFFFFAEF), onSurface = Color(0xFF33261A), outlineVariant = Color(0xFFD5C4A3),
)

/** AMOLED is always dark and Paper always light. The others follow the day or night setting. */
fun paletteColors(palette: Palette, dark: Boolean): ColorScheme = when (palette) {
    Palette.CLASSIC -> if (dark) DarkColors else LightColors
    Palette.AMOLED -> AmoledColors
    Palette.PAPER -> PaperColors
    Palette.OCEAN -> if (dark) dark(0xFF76C6DB, 0xFF12414D, 0xFF08191E, 0xFF10272E) else light(0xFF00687A, 0xFFC9EBF2, 0xFFF1F9FB)
    Palette.FOREST -> if (dark) dark(0xFF9BD49B, 0xFF1F4524, 0xFF0C170D, 0xFF162418) else light(0xFF2E6B34, 0xFFD3EBD2, 0xFFF3F9F2)
    Palette.SUNSET -> if (dark) dark(0xFFFFB68C, 0xFF5A2C10, 0xFF1C100A, 0xFF2A1A12) else light(0xFFA8430B, 0xFFFFDFCE, 0xFFFFF7F2)
    Palette.ROSE -> if (dark) dark(0xFFFFB0C8, 0xFF5C2038, 0xFF1C0E13, 0xFF2A171E) else light(0xFFA62D5A, 0xFFFFDAE4, 0xFFFFF6F8)
}

/** Whether the chosen theme ends up dark. */
@Composable
fun isDark(settings: Settings): Boolean = when {
    settings.palette == Palette.AMOLED -> true
    settings.palette == Palette.PAPER -> false
    settings.themeMode == ThemeMode.SYSTEM -> isSystemInDarkTheme()
    else -> settings.themeMode == ThemeMode.DARK
}

@Composable
fun SudokuTheme(settings: Settings, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = paletteColors(settings.palette, isDark(settings)), content = content)
}
