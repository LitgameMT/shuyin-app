package com.baijiu.shuyin.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// 极简柔和墨绿 + 暖纸白配色，刻意与抖音喧闹高饱和风格区隔
private val ShuyinColorScheme = lightColorScheme(
    primary = Color(0xFF2D5A4C),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD5E8DF),
    onPrimaryContainer = Color(0xFF102A22),
    secondary = Color(0xFF4E635A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE3ECE7),
    onSecondaryContainer = Color(0xFF1E2D26),
    background = Color(0xFFF6F7F4),
    onBackground = Color(0xFF1B1F1D),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B1F1D),
    surfaceVariant = Color(0xFFECEFE9),
    onSurfaceVariant = Color(0xFF4B5550),
    outline = Color(0xFFC8D0CA)
)

@Composable
fun ShuyinTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ShuyinColorScheme,
        content = content
    )
}
