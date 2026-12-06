package com.example.fieldsync.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary = FieldPrimaryBlue,
    onPrimary = Color.White,
    primaryContainer = FieldPrimaryContainer,
    onPrimaryContainer = Color(0xFF001E3C),
    secondary = FieldSecondaryAmber,
    onSecondary = Color.White,
    secondaryContainer = FieldSecondaryContainer,
    onSecondaryContainer = Color(0xFF3E1A00),
    tertiary = FieldTertiaryGreen,
    onTertiary = Color.White,
    tertiaryContainer = FieldTertiaryContainer,
    onTertiaryContainer = Color(0xFF002204),
    background = FieldBackgroundLight,
    surface = Color.White,
    surfaceVariant = FieldSurfaceVariantLight,
    onSurfaceVariant = Color(0xFF1E293B)
)

private val DarkColorScheme = darkColorScheme(
    primary = FieldPrimaryBlueDark,
    onPrimary = Color(0xFF002D62),
    primaryContainer = FieldPrimaryContainerDark,
    onPrimaryContainer = Color(0xFFD0E4FF),
    secondary = Color(0xFFFFB74D),
    onSecondary = Color(0xFF4A1A00),
    secondaryContainer = Color(0xFF6D2800),
    onSecondaryContainer = Color(0xFFFFDCC8),
    tertiary = Color(0xFF81C784),
    onTertiary = Color(0xFF00390A),
    background = Color(0xFF121212),
    surface = Color(0xFF1E1E1E),
    surfaceVariant = Color(0xFF2C2C2C),
    onSurfaceVariant = Color(0xFFE0E0E0)
)

@Composable
fun FieldSyncTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
