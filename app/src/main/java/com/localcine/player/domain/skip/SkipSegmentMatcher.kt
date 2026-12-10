package com.localcine.player.domain.skip

import com.localcine.player.domain.model.SkipSegment
import com.localcine.player.domain.model.SkipSegmentType

/**
 * Pure domain matcher and normalizer for Skip Intro / Recap / Credits segments.
 */
object SkipSegmentMatcher {

    private const val MIN_SEGMENT_DURATION_MS = 3_000L

    private val typePriority = mapOf(
        SkipSegmentType.INTRO to 0,
        SkipSegmentType.RECAP to 1,
        SkipSegmentType.CREDITS to 2
    )

    fun findActiveSegment(
        segments: List<SkipSegment>,
        positionMs: Long,
        dismissedIds: Set<Long>
    ): SkipSegment? {
        if (segments.isEmpty() || positionMs < 0L) return null
        return segments
            .asSequence()
            .filter { it.id !in dismissedIds && it.contains(positionMs) }
            .sortedWith(
                compareBy<SkipSegment> { typePriority[it.type] ?: Int.MAX_VALUE }
                    .thenByDescending { it.confidence }
                    .thenBy { it.startMs }
            )
            .firstOrNull()
    }

    fun validateAndNormalizeSegments(
        segments: List<SkipSegment>,
        durationMs: Long
    ): List<SkipSegment> {
        val cleaned = segments.mapNotNull { seg ->
            val clampedStart = seg.startMs.coerceAtLeast(0L)
            val clampedEnd = if (durationMs > 0L) {
                seg.endMs.coerceAtMost(durationMs)
            } else {
                seg.endMs
            }
            if (clampedEnd - clampedStart < MIN_SEGMENT_DURATION_MS) {
                null
            } else {
                seg.copy(startMs = clampedStart, endMs = clampedEnd)
            }
        }

        // Deduplicate overlapping segments of the same type, preserving highest confidence
        val result = mutableListOf<SkipSegment>()
        for (candidate in cleaned.sortedWith(
            compareBy<SkipSegment> { it.type }
                .thenByDescending { it.confidence }
                .thenBy { it.startMs }
        )) {
            val overlapsExisting = result.any { existing ->
                existing.type == candidate.type &&
                    candidate.startMs < existing.endMs &&
                    candidate.endMs > existing.startMs
            }
            if (!overlapsExisting) {
                result.add(candidate)
            }
        }
        return result.sortedBy { it.startMs }
    }
}
