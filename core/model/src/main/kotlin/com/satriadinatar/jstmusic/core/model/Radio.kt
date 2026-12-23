package com.satriadinatar.jstmusic.core.model

/** A tuner option of a radio station: Familiar, Popular, Discover, ... */
data class RadioChip(
    val title: String,
    val params: String? = null,
    val playlistId: String? = null,
    val isSelected: Boolean = false,
)

data class RadioPage(
    val tracks: List<Track>,
    val chips: List<RadioChip> = emptyList(),
)
