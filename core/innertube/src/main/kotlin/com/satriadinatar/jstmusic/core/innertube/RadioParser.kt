package com.satriadinatar.jstmusic.core.innertube

import com.satriadinatar.jstmusic.core.model.RadioChip
import com.satriadinatar.jstmusic.core.model.Track
import kotlinx.serialization.json.JsonElement

/** Reads `/next`, the "up next" panel beside a playing song. */
internal object RadioParser {
    class Page(
        val songs: List<Track>,
        /** Videos by ordinary users, often re-uploads or covers. */
        val userUploads: List<Track>,
        val chips: List<RadioChip>,
        val continuation: String?,
    )

    fun page(response: JsonElement): Page {
        val queue = tabs(response).at(0, "tabRenderer", "content", "musicQueueRenderer")
        val panel = response.at("continuationContents", "playlistPanelContinuation")
            ?: queue.at("content", "playlistPanelRenderer")
        val (uploads, songs) = panel.at("contents").items
            .map { item ->
                item.at("playlistPanelVideoWrapperRenderer", "primaryRenderer", "playlistPanelVideoRenderer")
                    ?: item.at("playlistPanelVideoRenderer")
            }
            .partition { musicVideoType(it) == "MUSIC_VIDEO_TYPE_UGC" }
        return Page(
            songs = songs.mapNotNull(Renderers::panelTrack),
            userUploads = uploads.mapNotNull(Renderers::panelTrack),
            chips = queue.at("subHeaderChipCloud", "chipCloudRenderer", "chips").items.mapNotNull(::chip),
            continuation = continuationToken(panel),
        )
    }

    /** The page behind the Lyrics tab, when the song has one. */
    fun lyricsBrowseId(response: JsonElement): String? = tabs(response).items.firstNotNullOfOrNull { tab ->
        tab.at("tabRenderer", "endpoint", "browseEndpoint", "browseId").string?.takeIf { it.startsWith("MPLYt") }
    }

    private fun tabs(response: JsonElement): JsonElement? = response.at(
        "contents", "singleColumnMusicWatchNextResultsRenderer", "tabbedRenderer",
        "watchNextTabbedResultsRenderer", "tabs",
    )

    private fun musicVideoType(renderer: JsonElement?): String? = renderer.at(
        "navigationEndpoint", "watchEndpoint", "watchEndpointMusicSupportedConfigs",
        "watchEndpointMusicConfig", "musicVideoType",
    ).string

    private fun chip(entry: JsonElement): RadioChip? {
        val renderer = entry.at("chipCloudChipRenderer")
        val title = Renderers.text(renderer.at("text")).ifEmpty { return null }
        val navigation = renderer.at("navigationEndpoint")
        val command = navigation.at("queueUpdateCommand", "fetchContentsCommand")
        val watch = navigation.at("watchEndpoint") ?: command.at("watchEndpoint")
            ?: navigation.at("watchPlaylistEndpoint") ?: command.at("watchPlaylistEndpoint")
        val isSelected = renderer.at("isSelected").isTrue
        // Buttons such as "Save" are not stations.
        if (watch == null && !isSelected) return null
        return RadioChip(title, watch.at("params").string, watch.at("playlistId").string, isSelected)
    }
}
