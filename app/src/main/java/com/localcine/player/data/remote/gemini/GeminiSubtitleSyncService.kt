package com.localcine.player.data.remote.gemini

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.localcine.player.data.local.audio.ExtractedAudioSegment
import com.localcine.player.data.local.audio.LocalAudioExtractor
import com.localcine.player.data.local.db.LocalSubtitleDao
import com.localcine.player.data.local.db.LocalSubtitleEntity
import com.localcine.player.data.local.db.LocalVideoDao
import com.localcine.player.data.local.preferences.ApiAlertMonitor
import com.localcine.player.data.local.preferences.SettingsDataStore
import com.localcine.player.domain.model.AlignmentMode
import com.localcine.player.domain.model.ApiServiceId
import com.localcine.player.domain.model.LocalSubtitleTrack
import com.localcine.player.domain.model.SubtitleCue
import com.localcine.player.domain.model.SubtitleSource
import com.localcine.player.domain.model.SubtitleSyncAnchor
import com.localcine.player.domain.model.SubtitleSyncResult
import com.localcine.player.domain.subtitle.SrtParser
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Uses the Gemini Interactions API with multimodal audio + SRT cue windows to detect both
 * constant subtitle offsets (e.g. +1.2s) and non-linear release drift (e.g. 23.976fps vs 25fps
 * or cut scenes), outputs a timestamp-aligned local `.srt`, and preserves a one-tap revert backup.
 */
@Singleton
class GeminiSubtitleSyncService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val geminiApi: GeminiInteractionsApi,
    private val audioExtractor: LocalAudioExtractor,
    private val videoDao: LocalVideoDao,
    private val subtitleDao: LocalSubtitleDao,
    private val settingsDataStore: SettingsDataStore,
    private val apiAlertMonitor: ApiAlertMonitor,
    private val json: Json
) {

    suspend fun autoSyncSubtitle(videoId: Long, subtitleId: Long): SubtitleSyncResult = withContext(Dispatchers.IO) {
        val settings = settingsDataStore.getCurrentSettings()
        val apiKey = settings.geminiApiKey.trim()
        if (apiKey.isBlank()) {
            apiAlertMonitor.reportFailure(
                service = ApiServiceId.GEMINI,
                fallbackMessage = "Gemini API key is missing or expired. Update key to enable AI Auto-Sync.",
                forceAlert = true
            )
            error("Gemini API key required. Open Settings to update the API key.")
        }

        val video = videoDao.getVideoById(videoId) ?: error("Local video not found.")
        val subtitle = subtitleDao.getById(subtitleId) ?: error("Subtitle track not found.")

        val sourceFile = resolveReadableSubtitleFile(subtitle)
        val cues = SrtParser.readSubtitleFile(sourceFile)
        require(cues.isNotEmpty()) { "Selected subtitle file has no readable SRT/VTT cues." }

        // Back up original file once so one-tap Revert always restores the untouched subtitle
        val backupPath = subtitle.originalBackupPath ?: createOriginalBackup(videoId, sourceFile)

        val videoDurationMs = video.durationMs.takeIf { it > 0L } ?: (cues.last().endMs + 30_000L)
        val anchorWindows = selectDialogueWindows(cues, videoDurationMs)
        val audioSegments = audioExtractor.extractSegments(Uri.parse(video.uri), anchorWindows)
        require(audioSegments.isNotEmpty()) {
            "Could not extract an audio track from this local video file for Gemini alignment."
        }

        val cueSampleText = buildCueWindowPrompt(cues, audioSegments)
        val inputBlocks = mutableListOf<GeminiInputBlock>()
        inputBlocks.add(
            GeminiInputBlock(
                type = "text",
                text = """
                    Align the subtitle cues below to the spoken dialogue in the attached WAV audio segments.
                    Each audio segment corresponds to a known video timeline window [windowStartMs .. windowEndMs].
                    For each segment, listen carefully for the exact spoken lines matching the provided SRT cues
                    (even if the subtitles are translated, e.g. Arabic subtitles for English dialogue, match meaning,
                    speaker turns, pauses, and cadence).
                    Return accurate absolute video timeline timestamps `detected_audio_start_ms = windowStartMs + offsetInsideAudioMs`.

                    $cueSampleText
                """.trimIndent()
            )
        )

        audioSegments.forEachIndexed { idx, seg ->
            val audioBytes = seg.wavFile.readBytes()
            val base64 = Base64.encodeToString(audioBytes, Base64.NO_WRAP)
            inputBlocks.add(
                GeminiInputBlock(
                    type = "text",
                    text = "Audio Segment #${idx + 1}: covers video timeline ${seg.startMs}ms to ${seg.endMs}ms (${(seg.endMs - seg.startMs) / 1000}s)."
                )
            )
            inputBlocks.add(
                GeminiInputBlock(
                    type = "audio",
                    mimeType = "audio/wav",
                    data = base64
                )
            )
        }

        val request = GeminiInteractionRequest(
            model = settings.geminiModel,
            systemInstruction = "You are a precision audiovisual subtitle synchronization engine. Output strictly JSON matching the schema.",
            input = inputBlocks,
            responseFormat = GeminiResponseFormat(
                type = "text",
                mimeType = "application/json",
                schema = alignmentJsonSchema()
            ),
            store = false
        )

        val response = runCatching {
            geminiApi.createInteraction(apiKey = apiKey, request = request)
        }.onSuccess {
            apiAlertMonitor.clearAlert(ApiServiceId.GEMINI)
        }.onFailure { ex ->
            apiAlertMonitor.reportFailure(
                service = ApiServiceId.GEMINI,
                throwable = ex,
                fallbackMessage = "Gemini AI Sync key expired or quota reached."
            )
        }.getOrThrow()
        val responseJsonText = extractOutputText(response)
            ?: error("Gemini returned an empty alignment response.")

        val parsedAlignment = json.decodeFromString<GeminiAlignmentPayload>(responseJsonText)
        val anchors = parsedAlignment.anchors.map {
            SubtitleSyncAnchor(
                cueIndex = it.cueIndex,
                originalStartMs = it.originalStartMs,
                detectedAudioStartMs = it.detectedAudioStartMs,
                confidence = it.confidence,
                matchedText = it.matchedText
            )
        }
        require(anchors.isNotEmpty()) { "Gemini could not confidently match dialogue cues in the audio track." }

        val (alignedCues, outcome) = SrtParser.applyAnchorAlignment(cues, anchors)
        val syncedDir = File(context.filesDir, "subtitles/${video.id}").apply { mkdirs() }
        val baseName = sourceFile.nameWithoutExtension.removeSuffix(".ai_synced")
        val syncedFile = File(syncedDir, "${baseName}.ai_synced.srt")
        syncedFile.writeText(SrtParser.format(alignedCues), Charsets.UTF_8)

        val updatedEntity = subtitle.copy(
            filePath = syncedFile.absolutePath,
            originalBackupPath = backupPath,
            label = if (subtitle.label.startsWith("AI Synced")) subtitle.label else "AI Synced • ${subtitle.label}",
            format = "srt",
            offsetMs = 0L,
            isAiSynced = true,
            isActive = true
        )
        subtitleDao.upsert(updatedEntity)
        subtitleDao.setActiveSubtitle(videoId, updatedEntity.id)

        val refreshed = subtitleDao.getById(updatedEntity.id) ?: updatedEntity
        val summary = buildString {
            val modeLabel = when (outcome.mode) {
                AlignmentMode.CONSTANT_OFFSET -> "Constant shift"
                AlignmentMode.LINEAR_DRIFT -> "Linear drift corrected"
                AlignmentMode.PIECEWISE_NONLINEAR -> "Non-linear scene drift corrected"
            }
            val sign = if (outcome.averageShiftMs >= 0) "+" else ""
            append("$modeLabel ($sign${outcome.averageShiftMs} ms")
            if (kotlin.math.abs(outcome.driftRatePercent) >= 0.05) {
                append(String.format(", %.2f%% drift", outcome.driftRatePercent))
            }
            append(") using ${anchors.size} dialogue anchors.")
        }

        SubtitleSyncResult(
            alignedTrack = refreshed.toDomain(),
            alignmentMode = outcome.mode,
            averageShiftMs = outcome.averageShiftMs,
            driftRatePercent = outcome.driftRatePercent,
            anchors = anchors,
            summary = summary
        )
    }

    suspend fun revertSubtitle(subtitleId: Long): LocalSubtitleTrack = withContext(Dispatchers.IO) {
        val subtitle = subtitleDao.getById(subtitleId) ?: error("Subtitle track not found.")
        val backupPath = subtitle.originalBackupPath
            ?: error("No original subtitle backup found to revert.")
        val backupFile = File(backupPath)
        require(backupFile.exists()) { "Original subtitle backup file no longer exists." }

        val restoredLabel = subtitle.label.removePrefix("AI Synced • ")
        val restored = subtitle.copy(
            filePath = backupFile.absolutePath,
            label = restoredLabel,
            offsetMs = 0L,
            isAiSynced = false,
            isActive = true
        )
        subtitleDao.upsert(restored)
        subtitleDao.setActiveSubtitle(subtitle.videoId, restored.id)
        (subtitleDao.getById(restored.id) ?: restored).toDomain()
    }

    private fun resolveReadableSubtitleFile(subtitle: LocalSubtitleEntity): File {
        if (subtitle.filePath.startsWith("content://")) {
            val tempDir = File(context.cacheDir, "sub_read").apply { mkdirs() }
            val tempFile = File(tempDir, "sub_${subtitle.id}.${subtitle.format}")
            context.contentResolver.openInputStream(Uri.parse(subtitle.filePath))?.use { input ->
                tempFile.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Cannot read subtitle URI: ${subtitle.filePath}")
            return tempFile
        }
        val file = File(subtitle.filePath)
        require(file.exists() && file.canRead()) { "Subtitle file missing: ${subtitle.filePath}" }
        return file
    }

    private fun createOriginalBackup(videoId: Long, sourceFile: File): String {
        val backupDir = File(context.filesDir, "subtitles/$videoId/originals").apply { mkdirs() }
        val backupFile = File(backupDir, "orig_${sourceFile.name}")
        if (!backupFile.exists()) {
            sourceFile.copyTo(backupFile, overwrite = true)
        }
        return backupFile.absolutePath
    }

    /**
     * Picks up to 3 dialogue-dense 30-second windows spanning early, middle, and late playback
     * so Gemini can measure both constant shift and progressive/non-linear drift.
     */
    private fun selectDialogueWindows(cues: List<SubtitleCue>, totalDurationMs: Long): List<LongRange> {
        if (cues.isEmpty()) return emptyList()
        val windowDuration = 30_000L
        val halfSearchMargin = 10_000L

        val fractions = if (totalDurationMs > 180_000L) listOf(0.12, 0.50, 0.85) else listOf(0.25, 0.75)
        val windows = mutableListOf<LongRange>()

        for (fraction in fractions) {
            val targetMs = (totalDurationMs * fraction).toLong()
            val nearestCue = cues.minByOrNull { kotlin.math.abs(it.startMs - targetMs) } ?: continue
            val start = (nearestCue.startMs - halfSearchMargin).coerceAtLeast(0L)
            val end = (start + windowDuration).coerceAtMost(totalDurationMs)
            if (end - start >= 8_000L) {
                windows.add(start..end)
            }
        }
        return windows.distinct()
    }

    private fun buildCueWindowPrompt(
        cues: List<SubtitleCue>,
        segments: List<ExtractedAudioSegment>
    ): String {
        val sb = StringBuilder()
        segments.forEachIndexed { idx, seg ->
            val windowStart = (seg.startMs - 25_000L).coerceAtLeast(0L)
            val windowEnd = seg.endMs + 25_000L
            val nearbyCues = cues.filter { it.startMs in windowStart..windowEnd }.take(18)
            sb.appendLine("### Cues near Audio Segment #${idx + 1} (${seg.startMs}ms .. ${seg.endMs}ms):")
            nearbyCues.forEach { cue ->
                sb.appendLine("cue_index=${cue.index} | original_start_ms=${cue.startMs} | original_end_ms=${cue.endMs} | text=${cue.text.replace('\n', ' ')}")
            }
            sb.appendLine()
        }
        return sb.toString()
    }

    private fun extractOutputText(response: GeminiInteractionResponse): String? {
        val outputSteps = response.steps.filter {
            it.type == "model_output" || it.stepType == "model_output"
        }
        val texts = outputSteps.flatMap { it.content }
            .filter { it.type == "text" && !it.text.isNullOrBlank() }
            .mapNotNull { it.text }
        return texts.joinToString("").takeIf { it.isNotBlank() }
    }

    private fun alignmentJsonSchema(): JsonObject = buildJsonObject {
        put("type", JsonPrimitive("object"))
        put("properties", buildJsonObject {
            put("alignment_mode", buildJsonObject {
                put("type", JsonPrimitive("string"))
                put("enum", JsonArray(listOf(JsonPrimitive("constant"), JsonPrimitive("linear"), JsonPrimitive("nonlinear"))))
            })
            put("notes", buildJsonObject { put("type", JsonPrimitive("string")) })
            put("anchors", buildJsonObject {
                put("type", JsonPrimitive("array"))
                put("items", buildJsonObject {
                    put("type", JsonPrimitive("object"))
                    put("properties", buildJsonObject {
                        put("cue_index", buildJsonObject { put("type", JsonPrimitive("integer")) })
                        put("original_start_ms", buildJsonObject { put("type", JsonPrimitive("integer")) })
                        put("detected_audio_start_ms", buildJsonObject { put("type", JsonPrimitive("integer")) })
                        put("confidence", buildJsonObject { put("type", JsonPrimitive("number")) })
                        put("matched_text", buildJsonObject { put("type", JsonPrimitive("string")) })
                    })
                    put("required", buildJsonArray {
                        add(JsonPrimitive("cue_index"))
                        add(JsonPrimitive("original_start_ms"))
                        add(JsonPrimitive("detected_audio_start_ms"))
                        add(JsonPrimitive("confidence"))
                    })
                })
            })
        })
        put("required", buildJsonArray {
            add(JsonPrimitive("alignment_mode"))
            add(JsonPrimitive("anchors"))
        })
    }

    private fun LocalSubtitleEntity.toDomain(): LocalSubtitleTrack {
        val src = SubtitleSource.entries.firstOrNull { it.id == source } ?: SubtitleSource.LOCAL_SIDECAR
        return LocalSubtitleTrack(
            id = id,
            videoId = videoId,
            filePath = filePath,
            originalBackupPath = originalBackupPath,
            languageCode = languageCode,
            label = label,
            source = src,
            format = format,
            offsetMs = offsetMs,
            isAiSynced = isAiSynced,
            isActive = isActive
        )
    }
}
