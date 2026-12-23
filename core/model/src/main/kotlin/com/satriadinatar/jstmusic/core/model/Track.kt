package com.satriadinatar.jstmusic.core.model

import kotlinx.serialization.Serializable

/** A song. [id] is the YouTube `videoId`. */
@Serializable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long = 0,
    val artworkUrl: String? = null,
    val isExplicit: Boolean = false,
)
