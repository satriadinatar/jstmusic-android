package com.satriadinatar.jstmusic.core.innertube

/*
 * Small InnerTube JSON builders. They keep the real nesting and field names, with invented
 * ids and without the tracking parameters.
 */

internal fun runs(vararg runs: String) = """{"runs":[${runs.joinToString(",")}]}"""

internal fun plain(text: String) = """{"text":"$text"}"""

internal fun link(text: String, browseId: String, pageType: String) =
    """{"text":"$text","navigationEndpoint":{"browseEndpoint":${browse(browseId, pageType)}}}"""

internal fun artist(name: String) = link(name, "UC_$name", "ARTIST")

internal fun album(name: String) = link(name, "MPREb_$name", "ALBUM")

internal val dot = plain(" • ")

internal fun browse(browseId: String, pageType: String) =
    """{"browseId":"$browseId","browseEndpointContextSupportedConfigs":{"browseEndpointContextMusicConfig":""" +
        """{"pageType":"MUSIC_PAGE_TYPE_$pageType"}}}"""

private fun columns(columns: List<String>) = columns.joinToString(",") {
    """{"musicResponsiveListItemFlexColumnRenderer":{"text":$it}}"""
}

/** A song row. [columns] follow the title; [extra] is more JSON fields. */
internal fun songRow(id: String, title: String, vararg columns: String, extra: String = "") =
    """{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"$id"},$extra
       "flexColumns":[${columns(listOf(runs(plain(title))) + columns)}]}}"""

internal fun cardRow(browseId: String, pageType: String, title: String, subtitle: String) =
    """{"musicResponsiveListItemRenderer":{"navigationEndpoint":{"browseEndpoint":${browse(browseId, pageType)}},
       "flexColumns":[${columns(listOf(runs(plain(title)), runs(plain(subtitle))))}]}}"""

internal fun fixedColumn(text: String) =
    """"fixedColumns":[{"musicResponsiveListItemFixedColumnRenderer":{"text":${runs(plain(text))}}}],"""

internal const val GREYED_OUT = """"musicItemRendererDisplayPolicy":"MUSIC_ITEM_RENDERER_DISPLAY_POLICY_GREY_OUT","""

internal fun thumbnail(url: String) =
    """"thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
       {"url":"$url-small","width":60},{"url":"$url","width":544},{"url":"$url-medium","width":120}]}}},"""

internal fun nextRow(token: String) =
    """{"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"$token"}}}}"""

internal fun shelf(vararg items: String, extra: String = "") =
    """{"musicShelfRenderer":{$extra"contents":[${items.joinToString(",")}]}}"""

internal fun nextShelfPage(token: String) =
    """"continuations":[{"nextContinuationData":{"continuation":"$token"}}],"""

internal fun searchResponse(vararg sections: String) =
    """{"contents":{"tabbedSearchResultsRenderer":{"tabs":[{"tabRenderer":{"selected":true,"content":
       {"sectionListRenderer":{"contents":[${sections.joinToString(",")}]}}}}]}}}"""

internal fun suggestionsResponse(vararg items: String) =
    """{"contents":[{"searchSuggestionsSectionRenderer":{"contents":[${items.joinToString(",")}]}}]}"""

internal fun collectionResponse(header: String, vararg items: String) =
    """{"contents":{"twoColumnBrowseResultsRenderer":{
       "tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
         {"musicResponsiveHeaderRenderer":$header}]}}}}],
       "secondaryContents":{"sectionListRenderer":{"contents":[
         {"musicPlaylistShelfRenderer":{"contents":[${items.joinToString(",")}]}}]}}}}}"""

internal fun artistResponse(vararg sections: String) =
    """{"contents":{"singleColumnBrowseResultsRenderer":{"tabs":[{"tabRenderer":{"content":
       {"sectionListRenderer":{"contents":[${sections.joinToString(",")}]}}}}]}}}"""

internal fun appendedResponse(vararg items: String) =
    """{"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":[${items.joinToString(",")}]}}]}"""

internal fun panelItem(id: String, title: String, vararg byline: String, type: String = "ATV", extra: String = "") =
    """{"playlistPanelVideoRenderer":{"videoId":"$id","title":${runs(plain(title))},$extra
       "longBylineText":${runs(*byline)},"lengthText":${runs(plain("3:35"))},
       "navigationEndpoint":{"watchEndpoint":{"watchEndpointMusicSupportedConfigs":{"watchEndpointMusicConfig":
         {"musicVideoType":"MUSIC_VIDEO_TYPE_$type"}}}}}}"""

internal fun radioResponse(chips: String, items: List<String>, next: String? = null) =
    """{"contents":{"singleColumnMusicWatchNextResultsRenderer":{"tabbedRenderer":{"watchNextTabbedResultsRenderer":
       {"tabs":[{"tabRenderer":{"content":{"musicQueueRenderer":{
         "subHeaderChipCloud":{"chipCloudRenderer":{"chips":[$chips]}},
         "content":{"playlistPanelRenderer":{"contents":[${items.joinToString(",")}]${radioToken(next)}}}}}}}]}}}}}"""

internal fun radioContinuation(items: List<String>, next: String? = null) =
    """{"continuationContents":{"playlistPanelContinuation":{"contents":[${items.joinToString(",")}]${radioToken(next)}}}}"""

private fun radioToken(token: String?) =
    token?.let { ""","continuations":[{"nextRadioContinuationData":{"continuation":"$it"}}]""" }.orEmpty()
