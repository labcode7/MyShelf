package com.localcine.player.domain.subtitle

import com.localcine.player.domain.model.AlignmentMode
import com.localcine.player.domain.model.SubtitleCue
import com.localcine.player.domain.model.SubtitleSyncAnchor
import java.io.File
import java.nio.charset.Charset
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Parses, formats, shifts, and non-linearly aligns SRT (and basic VTT) subtitle files.
 */
object SrtParser {

    private val srtTimeLineRegex = Regex(
        """(\d{1,2}):(\d{2}):(\d{2})[,.](\d{3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{3})"""
    )

    fun readSubtitleFile(file: File): List<SubtitleCue> {
        val bytes = file.readBytes()
        val text = decodeTextWithArabicSupport(bytes)
        return parse(text)
    }

    /**
     * Decodes UTF-8 (with optional BOM) cleanly; if invalid UTF-8 sequences appear (common in legacy
     * Arabic Windows-1256 SRT files), falls back to Windows-1256 so Arabic glyphs are preserved.
     */
    fun decodeTextWithArabicSupport(bytes: ByteArray): String {
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        val utf8 = String(bytes, Charsets.UTF_8)
        return if (utf8.contains('\uFFFD')) {
            String(bytes, Charset.forName("windows-1256"))
        } else {
            utf8
        }
    }

    fun parse(rawContent: String): List<SubtitleCue> {
        val normalized = rawContent
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .removePrefix("WEBVTT")
            .trim()
        if (normalized.isBlank()) return emptyList()

        val blocks = normalized.split(Regex("""\n{2,}"""))
        val cues = ArrayList<SubtitleCue>(blocks.size)
        var fallbackIndex = 1

        for (block in blocks) {
            val lines = block.lines().map { it.trimEnd() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) continue

            val timeLineIdx = lines.indexOfFirst { srtTimeLineRegex.containsMatchIn(it) }
            if (timeLineIdx == -1) continue

            val match = srtTimeLineRegex.find(lines[timeLineIdx]) ?: continue
            val startMs = toMillis(
                match.groupValues[1].toLong(),
                match.groupValues[2].toLong(),
                match.groupValues[3].toLong(),
                match.groupValues[4].toLong()
            )
            val endMs = toMillis(
                match.groupValues[5].toLong(),
                match.groupValues[6].toLong(),
                match.groupValues[7].toLong(),
                match.groupValues[8].toLong()
            ).coerceAtLeast(startMs + 200L)

            val parsedIndex = if (timeLineIdx > 0) lines[0].trim().toIntOrNull() else null
            val textLines = lines.drop(timeLineIdx + 1)
            if (textLines.isEmpty()) continue

            cues.add(
                SubtitleCue(
                    index = parsedIndex ?: fallbackIndex,
                    startMs = startMs,
                    endMs = endMs,
                    text = textLines.joinToString("\n")
                )
            )
            fallbackIndex++
        }
        return cues
    }

    fun format(cues: List<SubtitleCue>): String {
        val sb = StringBuilder()
        cues.forEachIndexed { idx, cue ->
            if (idx > 0) sb.append("\n")
            sb.append(idx + 1).append('\n')
            sb.append(formatTimestamp(cue.startMs))
                .append(" --> ")
                .append(formatTimestamp(cue.endMs))
                .append('\n')
            sb.append(cue.text.trimEnd()).append('\n')
        }
        return sb.toString()
    }

    fun shiftByOffset(cues: List<SubtitleCue>, offsetMs: Long): List<SubtitleCue> {
        if (offsetMs == 0L) return cues
        return cues.map { cue ->
            val duration = (cue.endMs - cue.startMs).coerceAtLeast(200L)
            val newStart = (cue.startMs + offsetMs).coerceAtLeast(0L)
            cue.copy(startMs = newStart, endMs = newStart + duration)
        }
    }

    /**
     * Applies Gemini-detected dialogue anchors to a list of cues, supporting:
     * - Constant shift when drift across anchors is negligible (< 250ms variance)
     * - Linear drift (e.g., 23.976fps vs 25fps release mismatch) via least-squares regression
     * - Piecewise linear interpolation when non-linear cuts/commercial edits exist between anchors
     */
    fun applyAnchorAlignment(
        cues: List<SubtitleCue>,
        anchors: List<SubtitleSyncAnchor>
    ): Pair<List<SubtitleCue>, AlignmentOutcome> {
        if (cues.isEmpty() || anchors.isEmpty()) {
            return cues to AlignmentOutcome(AlignmentMode.CONSTANT_OFFSET, 0L, 0.0)
        }

        val validAnchors = anchors
            .filter { it.confidence >= 0.35f && it.originalStartMs >= 0L && it.detectedAudioStartMs >= 0L }
            .sortedBy { it.originalStartMs }

        if (validAnchors.isEmpty()) {
            return cues to AlignmentOutcome(AlignmentMode.CONSTANT_OFFSET, 0L, 0.0)
        }

        val offsets = validAnchors.map { it.detectedAudioStartMs - it.originalStartMs }
        val avgOffset = offsets.average().roundToLong()

        // 1. Single anchor or consistent constant offset
        if (validAnchors.size == 1 || (offsets.max() - offsets.min()) <= 250L) {
            val shifted = shiftByOffset(cues, avgOffset)
            return shifted to AlignmentOutcome(AlignmentMode.CONSTANT_OFFSET, avgOffset, 0.0)
        }

        // 2. Fit linear model t' = slope * t + intercept
        val (slope, intercept, maxLinearResidualMs) = fitLinearModel(validAnchors)
        val driftPercent = (slope - 1.0) * 100.0

        // If linear residuals are small (< 350ms) and slope is plausible (0.90 .. 1.10), use clean linear drift
        if (maxLinearResidualMs <= 350L && slope in 0.90..1.10) {
            val aligned = cues.map { cue ->
                val duration = ((cue.endMs - cue.startMs) * slope).roundToLong().coerceAtLeast(200L)
                val newStart = (cue.startMs * slope + intercept).roundToLong().coerceAtLeast(0L)
                cue.copy(startMs = newStart, endMs = newStart + duration)
            }
            return aligned to AlignmentOutcome(AlignmentMode.LINEAR_DRIFT, avgOffset, driftPercent)
        }

        // 3. Piecewise linear interpolation across ordered anchors for non-linear scene/cut drift
        val aligned = cues.map { cue ->
            val duration = (cue.endMs - cue.startMs).coerceAtLeast(200L)
            val newStart = interpolatePiecewise(cue.startMs, validAnchors, slope, intercept).coerceAtLeast(0L)
            cue.copy(startMs = newStart, endMs = newStart + duration)
        }
        return aligned to AlignmentOutcome(AlignmentMode.PIECEWISE_NONLINEAR, avgOffset, driftPercent)
    }

    private fun fitLinearModel(anchors: List<SubtitleSyncAnchor>): Triple<Double, Double, Long> {
        val n = anchors.size.toDouble()
        val sumX = anchors.sumOf { it.originalStartMs.toDouble() }
        val sumY = anchors.sumOf { it.detectedAudioStartMs.toDouble() }
        val meanX = sumX / n
        val meanY = sumY / n

        var num = 0.0
        var den = 0.0
        for (a in anchors) {
            val dx = a.originalStartMs - meanX
            val dy = a.detectedAudioStartMs - meanY
            num += dx * dy
            den += dx * dx
        }
        val slope = if (den > 1.0) num / den else 1.0
        val intercept = meanY - slope * meanX

        val maxResidual = anchors.maxOf { a ->
            val predicted = (slope * a.originalStartMs + intercept).roundToLong()
            abs(predicted - a.detectedAudioStartMs)
        }
        return Triple(slope, intercept, maxResidual)
    }

    private fun interpolatePiecewise(
        t: Long,
        anchors: List<SubtitleSyncAnchor>,
        fallbackSlope: Double,
        fallbackIntercept: Double
    ): Long {
        val first = anchors.first()
        val last = anchors.last()
        if (t <= first.originalStartMs) {
            val offset = first.detectedAudioStartMs - first.originalStartMs
            return t + offset
        }
        if (t >= last.originalStartMs) {
            val offset = last.detectedAudioStartMs - last.originalStartMs
            return t + offset
        }
        for (i in 0 until anchors.size - 1) {
            val a = anchors[i]
            val b = anchors[i + 1]
            if (t in a.originalStartMs..b.originalStartMs) {
                val span = (b.originalStartMs - a.originalStartMs).toDouble()
                if (span <= 0.0) {
                    return (t * fallbackSlope + fallbackIntercept).roundToLong()
                }
                val ratio = (t - a.originalStartMs) / span
                val mapped = a.detectedAudioStartMs + ratio * (b.detectedAudioStartMs - a.detectedAudioStartMs)
                return mapped.roundToLong()
            }
        }
        return (t * fallbackSlope + fallbackIntercept).roundToLong()
    }

    fun formatTimestamp(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val hours = clamped / 3_600_000L
        val minutes = (clamped % 3_600_000L) / 60_000L
        val seconds = (clamped % 60_000L) / 1_000L
        val millis = clamped % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis)
    }

    private fun toMillis(h: Long, m: Long, s: Long, ms: Long): Long {
        return h * 3_600_000L + m * 60_000L + s * 1_000L + ms
    }

    data class AlignmentOutcome(
        val mode: AlignmentMode,
        val averageShiftMs: Long,
        val driftRatePercent: Double
    )
}
