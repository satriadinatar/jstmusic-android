package com.satriadinatar.jstmusic.core.queue

import com.satriadinatar.jstmusic.core.model.QueueItem
import java.util.PriorityQueue
import kotlin.random.Random

/**
 * A shuffle that sounds random: the songs of one artist, and within it of one album, are spaced
 * evenly over the queue with some jitter instead of landing wherever chance puts them.
 * [previousArtist] is the artist playing now, which the result avoids starting with.
 */
internal fun ditheredShuffle(items: List<QueueItem>, previousArtist: String?, random: Random): List<QueueItem> {
    if (items.size < 2) return items
    val byArtist = items.groupBy { normalize(it.track.artist) }
    val groups = byArtist.values.map { spreadAlbums(it, random) }
    val previous = previousArtist?.let { byArtist.keys.indexOf(normalize(it)) } ?: NONE
    return merge(groups, previous, random)
}

private fun spreadAlbums(items: List<QueueItem>, random: Random): List<QueueItem> {
    if (items.size < 2) return items
    // A song without an album counts as its own album.
    val byAlbum = items.groupBy { item -> item.track.album?.let(::normalize) ?: item }
    return merge(byAlbum.values.map { it.shuffled(random) }, NONE, random)
}

/** Interleaves [groups], taking the earliest slot each time but not twice from one group when avoidable. */
private fun merge(groups: List<List<QueueItem>>, previousGroup: Int, random: Random): List<QueueItem> {
    val slots = groups.map { group ->
        val offset = random.nextDouble()
        group.indices.map { index -> (index + offset + (random.nextDouble() - 0.5) * JITTER) / group.size }
    }
    val taken = IntArray(groups.size)
    val total = groups.sumOf { it.size }
    val result = ArrayList<QueueItem>(total)
    var last = previousGroup

    fun left(group: Int) = groups[group].size - taken[group]

    // The groups with songs left, by the slot of their next song.
    val upNext = PriorityQueue(compareBy<Int> { slots[it][taken[it]] }).apply { addAll(groups.indices) }

    // How many groups have a given number of songs left, to know the largest without searching.
    val groupsLeft = IntArray(total + 1)
    groups.forEach { groupsLeft[it.size]++ }
    var most = groups.maxOf { it.size }

    for (remaining in total downTo 1) {
        while (groupsLeft[most] == 0) most--
        // A group holding more than half of what is left must go now, or its songs pile up at the end.
        val dominant = if (most * 2 > remaining) groups.indices.first { left(it) == most } else NONE
        val next = if (dominant != NONE && (dominant != last || most == remaining)) {
            dominant.also(upNext::remove)
        } else {
            val first = upNext.remove()
            if (first == last && upNext.isNotEmpty()) upNext.remove().also { upNext += first } else first
        }
        groupsLeft[left(next)]--
        result += groups[next][taken[next]]
        taken[next]++
        groupsLeft[left(next)]++
        if (left(next) > 0) upNext += next
        last = next
    }
    return result
}

private fun normalize(name: String): String = name.trim().lowercase()

private const val NONE = -1
private const val JITTER = 0.2
