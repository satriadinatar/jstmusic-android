package com.satriadinatar.jstmusic.feature.player

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.satriadinatar.jstmusic.core.model.QueueItem

/**
 * Dragging one queue row to another place. The new order lives here while the finger is down, and the
 * player is told once, on release. Needs a [list] that shows only queue rows, keyed by [QueueItem.id].
 */
@Stable
internal class QueueReorder(private val list: LazyListState) {
    /** Shown instead of the player's queue while not null. */
    var order: List<QueueItem>? by mutableStateOf(null)
        private set
    var draggedId: String? by mutableStateOf(null)
        private set

    /** Where the finger wants the top of the row, in the list's viewport. */
    private var top by mutableFloatStateOf(0f)

    fun start(queue: List<QueueItem>, id: String) {
        top = row(id)?.offset?.toFloat() ?: return
        order = queue
        draggedId = id
    }

    fun dragBy(pixels: Float) {
        if (draggedId == null) return
        top += pixels
        follow()
    }

    /** Ends the drag and returns the move to ask the player for. [order] stays until [reset]. */
    fun drop(queue: List<QueueItem>): Pair<Int, Int>? {
        val id = draggedId ?: return null
        draggedId = null
        return moveOf(id, from = queue, to = order.orEmpty()).also { if (it == null) reset() }
    }

    fun reset() {
        order = null
        draggedId = null
    }

    /** How far to draw the row [id] from where the list placed it. */
    fun translation(id: String): Float = if (id == draggedId) top - (row(id)?.offset ?: 0) else 0f

    /** Scrolls while the row is held against the top or bottom edge. Runs until cancelled. */
    suspend fun scrollAtEdges() {
        while (true) {
            withFrameNanos {}
            val size = draggedId?.let(::row)?.size ?: continue
            val layout = list.layoutInfo
            val overshoot = when {
                top < layout.viewportStartOffset -> top - layout.viewportStartOffset
                top + size > layout.viewportEndOffset -> top + size - layout.viewportEndOffset
                else -> continue
            }
            list.scrollBy(overshoot.coerceIn(-size / MAX_SCROLL_FRACTION, size / MAX_SCROLL_FRACTION))
            follow()
        }
    }

    private fun follow() {
        val id = draggedId ?: return
        val rows = order ?: return
        val dragged = row(id) ?: return
        // Measured before the previous move took effect; the next event will see the new places.
        if (rows.getOrNull(dragged.index)?.id != id) return
        val visible = list.layoutInfo.visibleItemsInfo
        val middle = (top + dragged.size / 2f).toInt()
            .coerceIn(visible.first().offset, visible.last().run { offset + size - 1 })
        val target = visible.firstOrNull { middle in it.offset until it.offset + it.size } ?: return
        if (target.index == dragged.index) return
        // The list keeps its first row in place by key and would scroll along when that row moves.
        if (list.firstVisibleItemIndex in listOf(dragged.index, target.index)) {
            list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        }
        order = rows.withMoved(dragged.index, target.index)
    }

    private fun row(id: String) = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id }

    private companion object {
        const val MAX_SCROLL_FRACTION = 5f
    }
}

internal fun <T> List<T>.withMoved(from: Int, to: Int): List<T> = toMutableList().apply { add(to, removeAt(from)) }

/** The indices for `PlayerController.move`, or null when [id] is gone or did not move. */
internal fun moveOf(id: String, from: List<QueueItem>, to: List<QueueItem>): Pair<Int, Int>? {
    val old = from.indexOfFirst { it.id == id }
    val new = to.indexOfFirst { it.id == id }
    return if (old < 0 || new < 0 || old == new) null else old to new
}
