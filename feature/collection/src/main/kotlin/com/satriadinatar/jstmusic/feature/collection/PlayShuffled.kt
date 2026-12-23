package com.satriadinatar.jstmusic.feature.collection

import com.satriadinatar.jstmusic.core.model.PlayerController
import com.satriadinatar.jstmusic.core.model.Track
import kotlin.random.Random

/** Starts on a random song with shuffle on. */
internal fun PlayerController.playShuffled(tracks: List<Track>, random: Random = Random) {
    if (tracks.isEmpty()) return
    play(tracks, random.nextInt(tracks.size))
    // A new queue always starts unshuffled.
    cycleShuffleMode()
}
