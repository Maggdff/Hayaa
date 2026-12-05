package com.inspector.pro.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Scheme = darkColorScheme(
    primary = Color(0xFF00E5FF),
    onPrimary = Color(0xFF00363D),
    primaryContainer = Color(0xFF0B3B44),
    onPrimaryContainer = Color(0xFFB6F3FF),
    secondary = Color(0xFF7C4DFF),
    background = Color(0xFF0D1117),
    onBackground = Color(0xFFE6EDF3),
    surface = Color(0xFF161B22),
    onSurface = Color(0xFFE6EDF3),
    surfaceVariant = Color(0xFF1F2733),
    onSurfaceVariant = Color(0xFF9AA7B4),
    outline = Color(0xFF30363D),
    error = Color(0xFFFF6B6B)
)

@Composable
fun InspectorTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}
