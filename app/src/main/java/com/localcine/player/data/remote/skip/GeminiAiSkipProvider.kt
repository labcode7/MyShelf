package com.localcine.player.data.remote.skip

import android.net.Uri
import android.util.Base64
import com.localcine.player.data.local.audio.LocalAudioExtractor
import com.localcine.player.data.local.preferences.ApiAlertMonitor
import com.localcine.player.data.local.preferences.SettingsDataStore
import com.localcine.player.domain.model.ApiServiceId
import com.localcine.player.data.remote.gemini.GeminiInputBlock
import com.localcine.player.data.remote.gemini.GeminiInteractionRequest
import com.localcine.player.data.remote.gemini.GeminiInteractionsApi
import com.localcine.player.data.remote.gemini.GeminiResponseFormat
import com.localcine.player.domain.model.MediaType
import com.localcine.player.domain.model.SkipProviderSource
import com.localcine.player.domain.model.SkipSegment
import com.localcine.player.domain.model.SkipSegmentQuery
import com.localcine.player.domain.model.SkipSegmentType
import com.localcine.player.domain.skip.SkipSegmentProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class GeminiSegmentsPayload(
    val segments: List<GeminiDetectedSegmentDto> = emptyList()
)

@Serializable
private data class GeminiDetectedSegmentDto(
    val type: String,
    val start_ms: Long,
    val end_ms: Long,
    val confidence: Float = 0.8f
)

/**
 * Optional AI/model-assisted segment detector fallback powered by Gemini Interactions API.
 * Samples lightweight opening and closing 16kHz mono WAV windows from the local video file
 * to detect theme music / intro sequences, recaps, and end credits when community APIs have no entry.
 */
@Singleton
class GeminiAiSkipProvider @Inject constructor(
    private val geminiApi: GeminiInteractionsApi,
    private val audioExtractor: LocalAudioExtractor,
    private val settingsDataStore: SettingsDataStore,
    private val apiAlertMonitor: ApiAlertMonitor,
    private val json: Json
) : SkipSegmentProvider {

    override val source: SkipProviderSource = SkipProviderSource.GEMINI_AI
    override val displayName: String = SkipProviderSource.GEMINI_AI.displayName
    override val isAiFallback: Boolean = true

    override suspend fun isConfigured(): Boolean {
        return settingsDataStore.getCurrentSettings().geminiApiKey.isNotBlank()
    }

    override suspend fun fetchSegments(query: SkipSegmentQuery): List<SkipSegment> = withContext(Dispatchers.IO) {
        val settings = settingsDataStore.getCurrentSettings()
        val apiKey = settings.geminiApiKey.trim()
        if (apiKey.isBlank() || query.durationMs < 120_000L) return@withContext emptyList()

        val openingEndMs = minOf(210_000L, (query.durationMs * 0.25).toLong())
        val closingStartMs = (query.durationMs - 180_000L).coerceAtLeast(openingEndMs + 10_000L)
        val windows = listOf(
            0L..openingEndMs,
            closingStartMs..query.durationMs
        )

        val audioSegments = runCatching {
            audioExtractor.extractSegments(Uri.parse(query.videoUri), windows)
        }.getOrDefault(emptyList())
        if (audioSegments.isEmpty()) return@withContext emptyList()

        val inputs = mutableListOf(
            GeminiInputBlock(
                type = "text",
                text = """
                    Analyze the opening and closing audio segments for "${query.title}" (duration ${query.durationMs}ms).
                    Identify any clear RECAP, INTRO (opening theme music/title sequence), and CREDITS (closing theme/score).
                    Compute absolute video timeline timestamps `start_ms = segmentStartMs + offsetInClipMs` and `end_ms`.
                    Only emit segments with confidence >= 0.65.
                """.trimIndent()
            )
        )

        audioSegments.forEachIndexed { idx, seg ->
            val b64 = Base64.encodeToString(seg.wavFile.readBytes(), Base64.NO_WRAP)
            inputs.add(
                GeminiInputBlock(
                    type = "text",
                    text = "Audio Clip #${idx + 1}: video timeline ${seg.startMs}ms to ${seg.endMs}ms."
                )
            )
            inputs.add(
                GeminiInputBlock(
                    type = "audio",
                    mimeType = "audio/wav",
                    data = b64
                )
            )
        }

        val request = GeminiInteractionRequest(
            model = settings.geminiModel,
            systemInstruction = "Detect TV/movie intro, recap, and credits boundaries accurately from audio cues. Output strict JSON.",
            input = inputs,
            responseFormat = GeminiResponseFormat(
                type = "text",
                mimeType = "application/json",
                schema = skipSchema()
            ),
            store = false
        )

        val response = runCatching {
            geminiApi.createInteraction(apiKey = apiKey, request = request)
        }.onSuccess {
            apiAlertMonitor.clearAlert(ApiServiceId.GEMINI)
        }.onFailure { ex ->
            apiAlertMonitor.reportFailure(ApiServiceId.GEMINI, ex)
        }.getOrNull() ?: return@withContext emptyList()

        val outputText = response.steps
            .filter { it.type == "model_output" || it.stepType == "model_output" }
            .flatMap { it.content }
            .filter { it.type == "text" && !it.text.isNullOrBlank() }
            .joinToString("") { it.text.orEmpty() }
        if (outputText.isBlank()) return@withContext emptyList()

        val payload = runCatching {
            json.decodeFromString<GeminiSegmentsPayload>(outputText)
        }.getOrNull() ?: return@withContext emptyList()

        payload.segments.mapNotNull { dto ->
            val segType = when (dto.type.uppercase()) {
                "INTRO" -> SkipSegmentType.INTRO
                "CREDITS" -> SkipSegmentType.CREDITS
                "RECAP" -> SkipSegmentType.RECAP
                else -> null
            } ?: return@mapNotNull null

            if (dto.confidence < 0.65f || dto.end_ms <= dto.start_ms) return@mapNotNull null
            SkipSegment(
                videoId = query.videoId,
                tmdbId = query.tmdbId,
                seasonNumber = if (query.mediaType == MediaType.EPISODE) query.seasonNumber else null,
                episodeNumber = if (query.mediaType == MediaType.EPISODE) query.episodeNumber else null,
                type = segType,
                startMs = dto.start_ms,
                endMs = dto.end_ms,
                source = source,
                confidence = dto.confidence.coerceIn(0f, 1f)
            )
        }
    }

    private fun skipSchema(): JsonObject = buildJsonObject {
        put("type", JsonPrimitive("object"))
        put("properties", buildJsonObject {
            put("segments", buildJsonObject {
                put("type", JsonPrimitive("array"))
                put("items", buildJsonObject {
                    put("type", JsonPrimitive("object"))
                    put("properties", buildJsonObject {
                        put("type", buildJsonObject {
                            put("type", JsonPrimitive("string"))
                            put("enum", JsonArray(listOf(JsonPrimitive("INTRO"), JsonPrimitive("RECAP"), JsonPrimitive("CREDITS"))))
                        })
                        put("start_ms", buildJsonObject { put("type", JsonPrimitive("integer")) })
                        put("end_ms", buildJsonObject { put("type", JsonPrimitive("integer")) })
                        put("confidence", buildJsonObject { put("type", JsonPrimitive("number")) })
                    })
                    put("required", buildJsonArray {
                        add(JsonPrimitive("type"))
                        add(JsonPrimitive("start_ms"))
                        add(JsonPrimitive("end_ms"))
                        add(JsonPrimitive("confidence"))
                    })
                })
            })
        })
        put("required", buildJsonArray { add(JsonPrimitive("segments")) })
    }
}
