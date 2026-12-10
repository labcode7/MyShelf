package com.localcine.player.domain.skip

import com.localcine.player.domain.model.SkipProviderSource
import com.localcine.player.domain.model.SkipSegment
import com.localcine.player.domain.model.SkipSegmentType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SkipSegmentMatcherTest {

    private fun segment(
        id: Long,
        type: SkipSegmentType,
        startMs: Long,
        endMs: Long,
        confidence: Float = 1.0f
    ) = SkipSegment(
        id = id,
        videoId = 1L,
        type = type,
        startMs = startMs,
        endMs = endMs,
        source = SkipProviderSource.INTRODB,
        confidence = confidence
    )

    @Test
    fun `matches active segment inside half-open startMs to endMs range`() {
        val intro = segment(1L, SkipSegmentType.INTRO, 30_000L, 90_000L)
        assertNull(SkipSegmentMatcher.findActiveSegment(listOf(intro), 29_999L, emptySet()))
        assertEquals(intro, SkipSegmentMatcher.findActiveSegment(listOf(intro), 30_000L, emptySet()))
        assertEquals(intro, SkipSegmentMatcher.findActiveSegment(listOf(intro), 60_000L, emptySet()))
        assertNull(SkipSegmentMatcher.findActiveSegment(listOf(intro), 90_000L, emptySet()))
    }

    @Test
    fun `prioritizes INTRO over RECAP and CREDITS and respects dismissed IDs`() {
        val recap = segment(1L, SkipSegmentType.RECAP, 0L, 60_000L)
        val intro = segment(2L, SkipSegmentType.INTRO, 20_000L, 80_000L)

        val picked = SkipSegmentMatcher.findActiveSegment(listOf(recap, intro), 45_000L, emptySet())
        assertEquals(SkipSegmentType.INTRO, picked?.type)

        val afterDismiss = SkipSegmentMatcher.findActiveSegment(listOf(recap, intro), 45_000L, setOf(2L))
        assertEquals(SkipSegmentType.RECAP, afterDismiss?.type)
    }

    @Test
    fun `normalizes boundaries, drops tiny segments, and deduplicates overlaps`() {
        val raw = listOf(
            segment(1L, SkipSegmentType.INTRO, -500L, 45_000L, confidence = 0.7f),
            segment(2L, SkipSegmentType.INTRO, 5_000L, 50_000L, confidence = 0.95f),
            segment(3L, SkipSegmentType.RECAP, 1_000L, 2_500L, confidence = 1.0f), // < 3000ms -> dropped
            segment(4L, SkipSegmentType.CREDITS, 280_000L, 350_000L, confidence = 0.9f)
        )

        val normalized = SkipSegmentMatcher.validateAndNormalizeSegments(raw, durationMs = 300_000L)
        assertEquals(2, normalized.size)
        assertEquals(5_000L, normalized[0].startMs)
        assertEquals(50_000L, normalized[0].endMs)
        assertEquals(280_000L, normalized[1].startMs)
        assertEquals(300_000L, normalized[1].endMs)
    }
}
