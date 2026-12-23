package com.satriadinatar.jstmusic.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

/** Cover art, or a plain tile while it loads and when there is none. Decorative: the title is always next to it. */
@Composable
fun Artwork(url: String?, size: Dp, modifier: Modifier = Modifier, isRound: Boolean = false) {
    Surface(
        modifier = modifier.size(size),
        shape = if (isRound) CircleShape else RoundedCornerShape((size / 12).coerceAtMost(16.dp)),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        if (url == null) {
            Box(contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_music_note), null, Modifier.size(size / 2))
            }
        } else {
            AsyncImage(
                model = artworkUrl(url, if (size > 80.dp) LARGE_PX else SMALL_PX),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

private const val SMALL_PX = 226
private const val LARGE_PX = 720
private val SizeInUrl = Regex("=w\\d+-h\\d+")

/** Google's image servers scale to the size named in the URL. Other URLs are returned unchanged. */
fun artworkUrl(url: String, px: Int): String = url.replace(SizeInUrl, "=w$px-h$px")
