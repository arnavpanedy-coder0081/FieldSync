package com.example.fieldsync.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.fieldsync.data.models.ThemeMode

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
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = FieldSurfaceVariantLight,
    onSurfaceVariant = Color(0xFF1E293B),
    error = Color(0xFFB71C1C),
    onError = Color.White,
    errorContainer = Color(0xFFFFEBEE),
    onErrorContainer = Color(0xFF7F0000)
)

private val DarkColorScheme = darkColorScheme(
    primary = FieldPrimaryBlueDark,
    onPrimary = Color(0xFF002D62),
    primaryContainer = FieldPrimaryContainerDark,
    onPrimaryContainer = Color(0xFFD0E4FF),
    secondary = Color(0xFFFFB74D),
    onSecondary = Color(0xFF4A1A00),
    secondaryContainer = Color(0xFF5D2700),
    onSecondaryContainer = Color(0xFFFFDCC8),
    tertiary = Color(0xFF81C784),
    onTertiary = Color(0xFF00390A),
    tertiaryContainer = Color(0xFF1B431E),
    onTertiaryContainer = Color(0xFFC8E6C9),
    background = Color(0xFF101418),
    onBackground = Color(0xFFE6EBF0),
    surface = Color(0xFF181D23),
    onSurface = Color(0xFFE6EBF0),
    surfaceVariant = Color(0xFF232A32),
    onSurfaceVariant = Color(0xFFD5DCE4),
    error = Color(0xFFEF9A9A),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF5A1515),
    onErrorContainer = Color(0xFFFFDAD6)
)

@Composable
fun FieldSyncTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
