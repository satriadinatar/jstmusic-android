package com.satriadinatar.jstmusic.core.queue

import com.satriadinatar.jstmusic.core.model.QueueItem
import com.satriadinatar.jstmusic.core.model.Track
import kotlin.random.Random

/*
 * Rules for reordering a queue. Each returns a new list that still holds the `playing` row, so the
 * player can change the rows around that one without touching the song being heard.
 *
 * `recent` lists the video ids of recently played songs, latest first.
 */

/** [playing] first, then every other song in a shuffled order that puts recently played ones late. */
fun List<QueueItem>.shuffledAround(
    playing: QueueItem,
    recent: List<String>,
    random: Random = Random.Default,
): List<QueueItem> = listOf(playing) + freshShuffle(filter { it.id != playing.id }, playing, recent, random)

/** Shuffles only the songs after [playing]. */
fun List<QueueItem>.withUpcomingShuffled(
    playing: QueueItem,
    recent: List<String>,
    random: Random = Random.Default,
): List<QueueItem> = upTo(playing) + freshShuffle(after(playing), playing, recent, random)

/**
 * Undoes a shuffle. [originalIds] are the row ids in the order from before it. Rows added since
 * then follow after the original ones.
 */
fun List<QueueItem>.restored(playing: QueueItem, originalIds: List<String>): List<QueueItem> {
    val places = originalIds.withIndex().associate { (place, id) -> id to place }
    val (original, added) = partition { it.id in places }
    val ordered = original.sortedBy { places.getValue(it.id) }
    val isRadio = playing.isRecommended && !playing.isSmart
    if (playing.id in places || isRadio) return ordered + added

    // A song mixed in between is playing. At the end of the queue it would cut off the songs still
    // to come, so it stays behind the song it followed.
    val previous = upTo(playing).lastOrNull { it.id in places }
    val place = ordered.indexOf(previous) + 1
    return ordered.take(place) + playing + ordered.drop(place) + added.filter { it.id != playing.id }
}

/** Mixes one of [suggestions] in after every [interval] upcoming songs, leaving out songs already queued. */
fun List<QueueItem>.withSmartSongs(
    playing: QueueItem,
    suggestions: List<Track>,
    interval: Int = SMART_INTERVAL,
): List<QueueItem> {
    require(interval > 0)
    val fresh = suggestions.notIn(this).map { QueueItem(it, isRecommended = true, isSmart = true) }
    val upcoming = after(playing)
    // Too few songs to mix into.
    if (upcoming.size < interval) return this + fresh.take(SMART_TAIL)
    val songs = fresh.iterator()
    return upTo(playing) + upcoming.chunked(interval).flatMap { chunk ->
        if (chunk.size == interval && songs.hasNext()) chunk + songs.next() else chunk
    }
}

/** Removes what [withSmartSongs] added, except the song playing now. */
fun List<QueueItem>.withoutSmartSongs(playing: QueueItem): List<QueueItem> =
    filter { !it.isSmart || it.id == playing.id }

/** Replaces everything after [playing] with [tracks], leaving out songs already played from this queue. */
fun List<QueueItem>.withUpcoming(playing: QueueItem, tracks: List<Track>): List<QueueItem> {
    val played = upTo(playing)
    return played + tracks.notIn(played).map { QueueItem(it, isRecommended = true) }
}

/** The songs of this list that [queue] does not have yet, each once. */
fun List<Track>.notIn(queue: List<QueueItem>): List<Track> {
    val queued = queue.mapTo(HashSet()) { it.track.id }
    return filter { queued.add(it.id) }
}

/** Moves songs heard recently behind the others. */
fun List<Track>.unheardFirst(recent: List<String>): List<Track> {
    val heard = recent.toSet()
    return sortedBy { it.id in heard }
}

private fun List<QueueItem>.upTo(playing: QueueItem) = take(indexOfFirst { it.id == playing.id } + 1)

private fun List<QueueItem>.after(playing: QueueItem) = drop(indexOfFirst { it.id == playing.id } + 1)

/** Shuffles a few times and keeps the order that plays recently heard songs latest. */
private fun freshShuffle(
    items: List<QueueItem>,
    playing: QueueItem,
    recent: List<String>,
    random: Random,
): List<QueueItem> {
    val ranks = recent.withIndex().associate { (rank, id) -> id to rank }

    fun penalty(order: List<QueueItem>): Double = order.withIndex().sumOf { (index, item) ->
        val rank = ranks[item.track.id] ?: return@sumOf 0.0
        val earliness = (order.size - index).toDouble() / order.size
        earliness / (1 + rank / 10.0)
    }
    return List(SHUFFLE_ATTEMPTS) { ditheredShuffle(items, playing.track.artist, random) }.minBy(::penalty)
}

private const val SHUFFLE_ATTEMPTS = 8
private const val SMART_INTERVAL = 3
private const val SMART_TAIL = 10
