package com.satriadinatar.jstmusic.core.innertube

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/*
 * InnerTube JSON is deep, undocumented and changes without notice, so it is walked leniently:
 * a missing or differently typed value reads as null instead of throwing.
 */

/** Follows object keys and array indices: `json.at("contents", 0, "title")`. */
internal fun JsonElement?.at(vararg path: Any): JsonElement? = path.fold(this) { element, step ->
    when (step) {
        is String -> (element as? JsonObject)?.get(step)
        is Int -> (element as? JsonArray)?.getOrNull(step)
        else -> throw IllegalArgumentException("Path steps are String or Int")
    }
}

internal val JsonElement?.string: String? get() = (this as? JsonPrimitive)?.contentOrNull

/** Numbers arrive both bare and quoted. */
internal val JsonElement?.double: Double? get() = (this as? JsonPrimitive)?.doubleOrNull

internal val JsonElement?.int: Int? get() = double?.toInt()

internal val JsonElement?.isTrue: Boolean get() = string == "true"

internal val JsonElement?.items: List<JsonElement> get() = (this as? JsonArray).orEmpty()
