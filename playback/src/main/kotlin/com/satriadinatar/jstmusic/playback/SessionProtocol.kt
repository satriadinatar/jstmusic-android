package com.satriadinatar.jstmusic.playback

import android.os.Bundle
import androidx.core.os.BundleCompat
import androidx.media3.session.SessionCommand
import com.satriadinatar.jstmusic.core.model.RadioChip
import com.satriadinatar.jstmusic.core.model.ShuffleMode
import com.satriadinatar.jstmusic.core.model.Track

/*
 * What MediaPlayerController and PlaybackService tell each other beyond the standard player
 * commands: requests as custom session commands, EngineState as the session extras.
 */

internal enum class SessionAction {
    PLAY_WITH_RADIO,
    SELECT_RADIO_CHIP,
    CYCLE_SHUFFLE_MODE,
    RESHUFFLE_UPCOMING,
    ;

    val command = SessionCommand("com.satriadinatar.jstmusic.playback.$name", Bundle.EMPTY)

    companion object {
        fun of(command: SessionCommand): SessionAction? =
            entries.firstOrNull { it.command.customAction == command.customAction }
    }
}

private const val TRACK_ID = "id"
private const val TRACK_TITLE = "title"
private const val TRACK_ARTIST = "artist"
private const val TRACK_ALBUM = "album"
private const val TRACK_DURATION_MS = "durationMs"
private const val TRACK_ARTWORK_URL = "artworkUrl"
private const val TRACK_EXPLICIT = "explicit"

internal fun Track.toBundle() = Bundle().apply {
    putString(TRACK_ID, id)
    putString(TRACK_TITLE, title)
    putString(TRACK_ARTIST, artist)
    putString(TRACK_ALBUM, album)
    putLong(TRACK_DURATION_MS, durationMs)
    putString(TRACK_ARTWORK_URL, artworkUrl)
    putBoolean(TRACK_EXPLICIT, isExplicit)
}

internal fun Bundle.toTrack() = Track(
    id = getString(TRACK_ID).orEmpty(),
    title = getString(TRACK_TITLE).orEmpty(),
    artist = getString(TRACK_ARTIST).orEmpty(),
    album = getString(TRACK_ALBUM),
    durationMs = getLong(TRACK_DURATION_MS),
    artworkUrl = getString(TRACK_ARTWORK_URL),
    isExplicit = getBoolean(TRACK_EXPLICIT),
)

private const val CHIP_TITLE = "title"
private const val CHIP_PARAMS = "params"
private const val CHIP_PLAYLIST_ID = "playlistId"
private const val CHIP_SELECTED = "selected"

internal fun RadioChip.toBundle() = Bundle().apply {
    putString(CHIP_TITLE, title)
    putString(CHIP_PARAMS, params)
    putString(CHIP_PLAYLIST_ID, playlistId)
    putBoolean(CHIP_SELECTED, isSelected)
}

internal fun Bundle.toRadioChip() = RadioChip(
    title = getString(CHIP_TITLE).orEmpty(),
    params = getString(CHIP_PARAMS),
    playlistId = getString(CHIP_PLAYLIST_ID),
    isSelected = getBoolean(CHIP_SELECTED),
)

private const val SHUFFLE_MODE = "shuffleMode"
private const val RADIO_CHIPS = "radioChips"
private const val NOTICE_KIND = "noticeKind"
private const val NOTICE_ID = "noticeId"

internal fun EngineState.toBundle() = Bundle().apply {
    putString(SHUFFLE_MODE, shuffleMode.name)
    putParcelableArrayList(RADIO_CHIPS, ArrayList(radioChips.map { it.toBundle() }))
    putString(NOTICE_KIND, notice?.kind?.name)
    putString(NOTICE_ID, notice?.id)
}

internal fun Bundle.toEngineState(): EngineState {
    val kind = Notice.Kind.entries.firstOrNull { it.name == getString(NOTICE_KIND) }
    return EngineState(
        shuffleMode = ShuffleMode.entries.firstOrNull { it.name == getString(SHUFFLE_MODE) } ?: ShuffleMode.OFF,
        radioChips = BundleCompat.getParcelableArrayList(this, RADIO_CHIPS, Bundle::class.java)
            .orEmpty()
            .map(Bundle::toRadioChip),
        notice = kind?.let { Notice(it, getString(NOTICE_ID).orEmpty()) },
    )
}
