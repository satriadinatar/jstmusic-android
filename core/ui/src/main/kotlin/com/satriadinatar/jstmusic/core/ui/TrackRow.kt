package com.satriadinatar.jstmusic.core.ui

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

/** Cover art, or a plain tile while it loads and when there is none. Decorative: the title is always next to it. */
@Composable
fun Artwork(url: String?, size: Dp, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(size / 12),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop)
    }
}

@Composable
fun TrackRow(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
) {
    ListItem(
        onClick = onClick,
        modifier = modifier,
        leadingContent = { Artwork(artworkUrl, 48.dp) },
        supportingContent = { Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = trailing,
    ) {
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
