package com.satriadinatar.jstmusic.feature.collection

import com.satriadinatar.jstmusic.core.model.PlayerController
import com.satriadinatar.jstmusic.core.model.ShuffleMode
import com.satriadinatar.jstmusic.core.model.Track
import kotlin.random.Random

/** Starts on a random song with shuffle on. Smart Shuffle stays on if it was. */
internal fun PlayerController.playShuffled(tracks: List<Track>, random: Random = Random) {
    if (tracks.isEmpty()) return
    val wasOff = state.value.shuffleMode == ShuffleMode.OFF
    play(tracks, random.nextInt(tracks.size))
    if (wasOff) cycleShuffleMode()
}
