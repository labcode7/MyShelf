package com.localcine.player.data.remote.gemini

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

@Serializable
data class GeminiInteractionRequest(
    val model: String,
    val input: List<GeminiInputBlock>,
    @SerialName("system_instruction") val systemInstruction: String? = null,
    @SerialName("response_format") val responseFormat: GeminiResponseFormat? = null,
    val store: Boolean = false
)

@Serializable
data class GeminiInputBlock(
    val type: String, // "text" | "audio"
    val text: String? = null,
    @SerialName("mime_type") val mimeType: String? = null,
    val data: String? = null
)

@Serializable
data class GeminiResponseFormat(
    val type: String = "text",
    @SerialName("mime_type") val mimeType: String = "application/json",
    val schema: JsonObject
)

@Serializable
data class GeminiInteractionResponse(
    val id: String? = null,
    val status: String? = null,
    val steps: List<GeminiInteractionStep> = emptyList()
)

@Serializable
data class GeminiInteractionStep(
    val type: String? = null,
    @SerialName("step_type") val stepType: String? = null,
    val content: List<GeminiOutputContent> = emptyList()
)

@Serializable
data class GeminiOutputContent(
    val type: String? = null,
    val text: String? = null
)

@Serializable
data class GeminiAlignmentPayload(
    @SerialName("alignment_mode") val alignmentMode: String = "constant",
    val anchors: List<GeminiAnchorDto> = emptyList(),
    val notes: String = ""
)

@Serializable
data class GeminiAnchorDto(
    @SerialName("cue_index") val cueIndex: Int,
    @SerialName("original_start_ms") val originalStartMs: Long,
    @SerialName("detected_audio_start_ms") val detectedAudioStartMs: Long,
    val confidence: Float = 0.9f,
    @SerialName("matched_text") val matchedText: String = ""
)

interface GeminiInteractionsApi {

    @POST("v1/interactions")
    suspend fun createInteraction(
        @Header("x-goog-api-key") apiKey: String,
        @Body request: GeminiInteractionRequest
    ): GeminiInteractionResponse

    companion object {
        const val BASE_URL = "https://generativelanguage.googleapis.com/"
    }
}
