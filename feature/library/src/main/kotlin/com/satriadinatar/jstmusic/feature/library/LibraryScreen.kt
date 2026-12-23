package com.satriadinatar.jstmusic.feature.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

/** Placeholder until phase 4. */
@Composable
fun LibraryScreen(modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues()) {
    Box(modifier.fillMaxSize().padding(contentPadding), contentAlignment = Alignment.Center) {
        Text(stringResource(R.string.library_empty))
    }
}
