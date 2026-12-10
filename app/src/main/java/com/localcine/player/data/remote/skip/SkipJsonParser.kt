package com.localcine.player.data.remote.skip

import com.localcine.player.domain.model.MediaType
import com.localcine.player.domain.model.SkipProviderSource
import com.localcine.player.domain.model.SkipSegment
import com.localcine.player.domain.model.SkipSegmentQuery
import com.localcine.player.domain.model.SkipSegmentType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Parses flexible JSON segment responses supporting:
 * 1) Keyed object style: { "intro": { "start_ms": ..., "end_ms": ... }, "credits": { ... }, "recap": { ... } }
 *    (or `outro`, `start_sec` / `end_sec`, `start` / `end` in seconds)
 * 2) Array style: { "segments": [ { "type": "intro", "start_ms": ..., "end_ms": ... } ] } or root array `[...]`.
 */
internal object SkipJsonParser {

    fun parseSegments(
        rawJson: String,
        query: SkipSegmentQuery,
        source: SkipProviderSource,
        json: Json
    ): List<SkipSegment> {
        val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() ?: return emptyList()
        return when (root) {
            is JsonArray -> root.mapNotNull { parseSegmentObject(it, null, query, source) }
            is JsonObject -> {
                val list = mutableListOf<SkipSegment>()
                val segmentsArray = root["segments"] as? JsonArray ?: root["data"] as? JsonArray
                if (segmentsArray != null) {
                    segmentsArray.mapNotNullTo(list) { parseSegmentObject(it, null, query, source) }
                }
                parseKeyedSection(root["intro"], SkipSegmentType.INTRO, query, source)?.let(list::add)
                parseKeyedSection(root["recap"], SkipSegmentType.RECAP, query, source)?.let(list::add)
                parseKeyedSection(root["credits"] ?: root["outro"], SkipSegmentType.CREDITS, query, source)?.let(list::add)
                list
            }
            else -> emptyList()
        }
    }

    private fun parseKeyedSection(
        element: JsonElement?,
        type: SkipSegmentType,
        query: SkipSegmentQuery,
        source: SkipProviderSource
    ): SkipSegment? {
        if (element == null || element !is JsonObject) return null
        return parseSegmentObject(element, type, query, source)
    }

    private fun parseSegmentObject(
        element: JsonElement,
        forcedType: SkipSegmentType?,
        query: SkipSegmentQuery,
        source: SkipProviderSource
    ): SkipSegment? {
        val obj = element as? JsonObject ?: return null
        val type = forcedType ?: parseType(obj["type"]?.jsonPrimitive?.content ?: obj["segment_type"]?.jsonPrimitive?.content)
            ?: return null

        val startMs = extractTimeMs(obj, isStart = true) ?: return null
        val endMs = extractTimeMs(obj, isStart = false) ?: return null
        if (endMs <= startMs) return null

        val confidence = obj["confidence"]?.jsonPrimitive?.floatOrNull ?: 1.0f
        return SkipSegment(
            videoId = query.videoId,
            tmdbId = query.tmdbId,
            seasonNumber = if (query.mediaType == MediaType.EPISODE) query.seasonNumber else null,
            episodeNumber = if (query.mediaType == MediaType.EPISODE) query.episodeNumber else null,
            type = type,
            startMs = startMs,
            endMs = endMs,
            source = source,
            confidence = confidence.coerceIn(0f, 1f)
        )
    }

    private fun parseType(raw: String?): SkipSegmentType? {
        return when (raw?.trim()?.lowercase()) {
            "intro", "op", "opening" -> SkipSegmentType.INTRO
            "credits", "outro", "ed", "ending" -> SkipSegmentType.CREDITS
            "recap", "previously" -> SkipSegmentType.RECAP
            else -> null
        }
    }

    private fun extractTimeMs(obj: JsonObject, isStart: Boolean): Long? {
        val msKeys = if (isStart) listOf("start_ms", "startMs") else listOf("end_ms", "endMs")
        for (key in msKeys) {
            val v = obj[key]?.jsonPrimitive?.longOrNull
            if (v != null) return v
        }
        val secKeys = if (isStart) listOf("start_sec", "startSec", "start") else listOf("end_sec", "endSec", "end")
        for (key in secKeys) {
            val v = obj[key]?.jsonPrimitive?.doubleOrNull
            if (v != null) return (v * 1_000.0).toLong()
        }
        return null
    }
}
