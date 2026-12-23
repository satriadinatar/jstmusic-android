package com.satriadinatar.jstmusic.core.innertube

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** The `appendContinuationItemsAction`s of a later page, shaped like shelves with `contents`. */
internal fun appendedItems(response: JsonElement): List<JsonElement> =
    response.at("onResponseReceivedActions").items
        .mapNotNull { it.at("appendContinuationItemsAction", "continuationItems") }
        .map { JsonObject(mapOf("contents" to it)) }

/** The token for what follows [shelf]: either its last row or a field of the shelf itself. */
internal fun continuationToken(shelf: JsonElement?): String? {
    val fromRow = shelf.at("contents").items.firstNotNullOfOrNull { item ->
        val endpoint = item.at("continuationItemRenderer", "continuationEndpoint")
        endpoint.at("continuationCommand", "token")
            ?: endpoint.at("commandExecutorCommand", "commands").items
                .firstNotNullOfOrNull { it.at("continuationCommand", "token") }
    }
    val fromShelf = shelf.at("continuations").items.firstNotNullOfOrNull {
        it.at("nextContinuationData", "continuation") ?: it.at("nextRadioContinuationData", "continuation")
    }
    return (fromRow ?: fromShelf).string?.ifEmpty { null }
}
