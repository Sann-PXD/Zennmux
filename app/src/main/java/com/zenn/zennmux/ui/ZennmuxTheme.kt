package com.zenn.zennmux.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val ZennmuxColors = darkColorScheme(
    primary = Color(0xFFB8F3D0),
    onPrimary = Color(0xFF102117),
    secondary = Color(0xFFB5C9FF),
    background = Color(0xFF0A0A0F),
    surface = Color(0xFF1C1C1E),
    surfaceVariant = Color(0xFF26262B),
    onBackground = Color(0xFFF4F4F7),
    onSurface = Color(0xFFF4F4F7),
    onSurfaceVariant = Color(0xFFB3B3BE),
)

@Composable
internal fun ZennmuxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ZennmuxColors,
        content = content,
    )
}
