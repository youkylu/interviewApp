package com.interview.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// 扁平现代配色：靛蓝主色 + 青绿辅色
private val LightColors = lightColorScheme(
    primary = Color(0xFF3B5BDB),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE0E7FF),
    onPrimaryContainer = Color(0xFF1E2A78),
    secondary = Color(0xFF0E9F8A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCCF5EE),
    onSecondaryContainer = Color(0xFF005048),
    tertiary = Color(0xFF7C5CBF),
    background = Color(0xFFFAFAFC),
    surface = Color(0xFFFAFAFC),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFEEF0F5),
    outlineVariant = Color(0xFFE2E5EC),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA5B4FF),
    onPrimary = Color(0xFF1B2A6B),
    primaryContainer = Color(0xFF33409E),
    onPrimaryContainer = Color(0xFFE0E7FF),
    secondary = Color(0xFF6ED9C8),
    onSecondary = Color(0xFF003730),
    secondaryContainer = Color(0xFF005048),
    onSecondaryContainer = Color(0xFFCCF5EE),
    tertiary = Color(0xFFC3AEF0),
    background = Color(0xFF121318),
    surface = Color(0xFF121318),
    surfaceVariant = Color(0xFF262933),
    outlineVariant = Color(0xFF3A3E4A),
)

@Composable
fun InterviewTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
