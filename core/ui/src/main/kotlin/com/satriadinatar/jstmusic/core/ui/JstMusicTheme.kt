package com.satriadinatar.jstmusic.core.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(primary = Color(0xFF1A4D9E), secondaryContainer = Color(0xFFD8E2FF))
private val Dark = darkColorScheme(primary = Color(0xFFADC6FF), secondaryContainer = Color(0xFF2B4678))

@Composable
fun JstMusicTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
