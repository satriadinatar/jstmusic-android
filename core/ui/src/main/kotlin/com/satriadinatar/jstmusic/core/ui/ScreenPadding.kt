package com.satriadinatar.jstmusic.core.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Applies [contentPadding] and then only what is still missing to stay clear of the system bars,
 * the camera cutout and the keyboard.
 */
@Composable
fun Modifier.screenPadding(contentPadding: PaddingValues): Modifier =
    padding(contentPadding).consumeWindowInsets(contentPadding).windowInsetsPadding(WindowInsets.safeDrawing)
