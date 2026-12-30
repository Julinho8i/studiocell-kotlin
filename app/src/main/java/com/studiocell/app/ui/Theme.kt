package com.studiocell.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Tema escuro do StudioCell (Material 3).
 *
 * Azul-céu (#4FC3F7) sobre fundo azul-petróleo bem escuro (#0E141C) —
 * leitura confortável no editor e contraste com a barra de abas estilo
 * Sketchware. Único tema por enquanto (dark-only, como o editor Monaco).
 */
private val StudioCellColorScheme = darkColorScheme(
    primary = Color(0xFF4FC3F7),
    onPrimary = Color(0xFF00344D),
    primaryContainer = Color(0xFF0D3B52),
    onPrimaryContainer = Color(0xFFC9E9F7),

    secondary = Color(0xFF29B6F6),
    onSecondary = Color(0xFF00344D),
    secondaryContainer = Color(0xFF12303F),
    onSecondaryContainer = Color(0xFFB3E5FC),

    tertiary = Color(0xFFFFAB91),
    onTertiary = Color(0xFF4A1900),
    tertiaryContainer = Color(0xFF3D2314),
    onTertiaryContainer = Color(0xFFFFD9CC),

    background = Color(0xFF0E141C),
    onBackground = Color(0xFFE3EBF4),

    surface = Color(0xFF141E29),
    onSurface = Color(0xFFE3EBF4),
    surfaceVariant = Color(0xFF1E2B3A),
    onSurfaceVariant = Color(0xFF9FB2C5),

    surfaceContainer = Color(0xFF182432),
    surfaceContainerHigh = Color(0xFF1E2B3A),
    surfaceContainerHighest = Color(0xFF26364A),
    surfaceContainerLow = Color(0xFF121B27),
    surfaceContainerLowest = Color(0xFF0A1018),

    outline = Color(0xFF3A4D63),
    outlineVariant = Color(0xFF2A3A4E),

    error = Color(0xFFFF8A80),
    onError = Color(0xFF3D0A06),
    errorContainer = Color(0xFF3D1713),
    onErrorContainer = Color(0xFFFFDAD6)
)

@Composable
fun StudioCellTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StudioCellColorScheme,
        typography = Typography(),
        content = content
    )
}
