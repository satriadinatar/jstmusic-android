package com.satriadinatar.jstmusic.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * The player as controllers see it, including the notification and headsets: Next is always
 * available, and past the last song calls [onNextAtEnd].
 */
@OptIn(UnstableApi::class)
internal class EndlessPlayer(player: Player, private val onNextAtEnd: () -> Unit) :
    ForwardingSimpleBasePlayer(player) {
    override fun getState(): State {
        val state = super.getState()
        val commands = state.availableCommands.buildUpon()
            // Also for an empty queue: a controller drops Next until it hears that the queue was filled.
            .addAll(Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            // The queue is shuffled by reordering it. ExoPlayer's own shuffle would come on top of that.
            .remove(Player.COMMAND_SET_SHUFFLE_MODE)
            .build()
        return state.buildUpon().setAvailableCommands(commands).build()
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        val isNext = seekCommand == Player.COMMAND_SEEK_TO_NEXT ||
            seekCommand == Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM
        if (isNext && mediaItemIndex == C.INDEX_UNSET) {
            onNextAtEnd()
            return Futures.immediateVoidFuture()
        }
        return super.handleSeek(mediaItemIndex, positionMs, seekCommand).also { player.recoverFromIdle() }
    }
}
