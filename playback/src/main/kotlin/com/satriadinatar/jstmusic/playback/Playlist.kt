package com.satriadinatar.jstmusic.playback

import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.satriadinatar.jstmusic.core.model.QueueItem
import com.satriadinatar.jstmusic.core.model.RepeatMode
import com.satriadinatar.jstmusic.core.model.Track

/** What [QueueEngine] needs of the player. The player's playlist is the queue; there is no second copy. */
internal interface Playlist {
    val items: List<QueueItem>

    /** Null when the queue is empty. */
    val current: QueueItem?
    val currentIndex: Int
    val repeatMode: RepeatMode

    /** The last song finished and nothing followed it, although the user wants music. */
    val hasRunOut: Boolean

    /** Replaces the queue with [track] and plays it. */
    fun start(track: Track)

    /**
     * Makes [items] the queue without disturbing the current song, which must be among them.
     * A row is recognised by its id.
     */
    fun rearrange(items: List<QueueItem>)

    /** False when no song follows. */
    fun skipToNext(): Boolean
}

@OptIn(UnstableApi::class)
internal class PlayerPlaylist(private val player: Player) : Playlist {
    override val items: List<QueueItem> get() = player.mediaItems().map(MediaItem::toQueueItem)
    override val current: QueueItem? get() = player.currentMediaItem?.toQueueItem()
    override val currentIndex: Int get() = player.currentMediaItemIndex
    override val repeatMode: RepeatMode get() = player.repeatMode.toRepeatMode()
    override val hasRunOut: Boolean
        get() = player.playbackState == Player.STATE_ENDED && player.playWhenReady && player.mediaItemCount > 0

    override fun start(track: Track) {
        player.setMediaItem(QueueItem(track).toMediaItem())
        player.prepare()
        player.play()
    }

    override fun rearrange(items: List<QueueItem>) {
        // Existing media items are reused, because they remember which stream format works.
        val queued = player.mediaItems().associateBy { it.mediaId }
        val wanted = items.map { queued[it.id] ?: it.toMediaItem() }
        val playing = wanted.indexOfFirst { it.mediaId == player.currentMediaItem?.mediaId }
        check(playing >= 0) { "The current song must stay in the queue" }

        // Songs that stay next in line are left alone, so what is preloaded of them is kept.
        val upcoming = wanted.drop(playing + 1)
        val firstUpcoming = player.currentMediaItemIndex + 1
        val unchanged = upcoming.indices.takeWhile { index ->
            firstUpcoming + index < player.mediaItemCount &&
                player.getMediaItemAt(firstUpcoming + index).mediaId == upcoming[index].mediaId
        }.size
        replace(firstUpcoming + unchanged, player.mediaItemCount, upcoming.drop(unchanged))
        replace(0, player.currentMediaItemIndex, wanted.take(playing))
    }

    override fun skipToNext(): Boolean {
        if (!player.hasNextMediaItem()) return false
        player.seekToNextMediaItem()
        player.recoverFromIdle()
        return true
    }

    private fun replace(from: Int, to: Int, items: List<MediaItem>) {
        val existing = player.mediaItems().subList(from, to)
        if (existing.map { it.mediaId } != items.map { it.mediaId }) player.replaceMediaItems(from, to, items)
    }
}

private fun Player.mediaItems(): List<MediaItem> = List(mediaItemCount, ::getMediaItemAt)

/** A failed player stays idle until it is prepared again, also after moving to another song. */
internal fun Player.recoverFromIdle() {
    if (playbackState == Player.STATE_IDLE && playWhenReady) prepare()
}

internal fun Int.toRepeatMode(): RepeatMode = when (this) {
    Player.REPEAT_MODE_ALL -> RepeatMode.ALL
    Player.REPEAT_MODE_ONE -> RepeatMode.ONE
    else -> RepeatMode.OFF
}

@Player.RepeatMode
internal fun RepeatMode.toPlayerMode(): Int = when (this) {
    RepeatMode.OFF -> Player.REPEAT_MODE_OFF
    RepeatMode.ALL -> Player.REPEAT_MODE_ALL
    RepeatMode.ONE -> Player.REPEAT_MODE_ONE
}
