package com.satriadinatar.jstmusic.feature.collection

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.satriadinatar.jstmusic.core.model.Track
import com.satriadinatar.jstmusic.core.ui.TrackRow

/** The songs of a playlist, album or artist. */
@Composable
fun CollectionScreen(
    tracks: List<Track>,
    onPlay: (index: Int) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
) {
    LazyColumn(modifier, contentPadding = contentPadding) {
        itemsIndexed(tracks) { index, track ->
            TrackRow(track.title, track.artist, track.artworkUrl, onClick = { onPlay(index) })
        }
    }
}
