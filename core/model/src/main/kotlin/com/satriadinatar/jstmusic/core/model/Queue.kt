package com.satriadinatar.jstmusic.core.model

import java.util.UUID

enum class RepeatMode {
    OFF,
    ALL,
    ONE,
    ;

    val next: RepeatMode
        get() = when (this) {
            OFF -> ALL
            ALL -> ONE
            ONE -> OFF
        }
}

/** The single shuffle button cycles through these in order. */
enum class ShuffleMode {
    OFF,

    /** Dithered shuffle: artists spread apart, recently played songs pushed back. */
    SHUFFLE,

    /** [SHUFFLE] with recommended songs mixed in. */
    SMART,
}

/**
 * One row of the queue. [id] is unique per row, so the same song can be queued twice
 * without confusing the current position or list diffs.
 */
data class QueueItem(
    val track: Track,
    val id: String = UUID.randomUUID().toString(),
    val isRecommended: Boolean = false,
    /** Added by Smart Shuffle, so it is marked in the queue and removed with it. */
    val isSmart: Boolean = false,
)
