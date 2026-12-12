package com.shiguang.study.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF0F766E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF99F6E4),
    onPrimaryContainer = Color(0xFF042F2E),
    secondary = Color(0xFFB45309),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFDE68A),
    onSecondaryContainer = Color(0xFF451A03),
    background = Color(0xFFFFFBF5),
    onBackground = Color(0xFF1C1B1F),
    surface = Color(0xFFFFFBF5),
    onSurface = Color(0xFF1C1B1F),
    surfaceVariant = Color(0xFFF1EDE4),
    onSurfaceVariant = Color(0xFF4A463F),
    error = Color(0xFFB3261E),
    onError = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF5EEAD4),
    onPrimary = Color(0xFF042F2E),
    primaryContainer = Color(0xFF115E59),
    onPrimaryContainer = Color(0xFF99F6E4),
    secondary = Color(0xFFFBBF24),
    onSecondary = Color(0xFF451A03),
    secondaryContainer = Color(0xFF78350F),
    onSecondaryContainer = Color(0xFFFDE68A),
    background = Color(0xFF141413),
    onBackground = Color(0xFFE6E1E6),
    surface = Color(0xFF141413),
    onSurface = Color(0xFFE6E1E6),
    surfaceVariant = Color(0xFF2A2825),
    onSurfaceVariant = Color(0xFFCDC7BC),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
)

@Composable
fun ShiguangTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography(),
        content = content,
    )
}
