package com.localcine.player.domain.subtitle

import com.localcine.player.domain.model.AlignmentMode
import com.localcine.player.domain.model.SubtitleCue
import com.localcine.player.domain.model.SubtitleSyncAnchor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

class SrtParserAndSyncTest {

    @Test
    fun `parses UTF-8 BOM and Arabic text cleanly`() {
        val raw = "\uFEFF1\r\n00:00:02,500 --> 00:00:05,000\r\nمرحباً بكم في الفيلم\r\n\r\n2\r\n00:00:10,000 --> 00:00:12,250\r\nLine two\r\n"
        val cues = SrtParser.parse(raw)
        assertEquals(2, cues.size)
        assertEquals(2_500L, cues[0].startMs)
        assertEquals(5_000L, cues[0].endMs)
        assertEquals("مرحباً بكم في الفيلم", cues[0].text)
        assertEquals(10_000L, cues[1].startMs)
    }

    @Test
    fun `decodes Windows-1256 Arabic subtitles when not UTF-8`() {
        val arabic = "أهلا بك"
        val win1256Bytes = arabic.toByteArray(Charset.forName("windows-1256"))
        val decoded = SrtParser.decodeTextWithArabicSupport(win1256Bytes)
        assertEquals(arabic, decoded)
    }

    @Test
    fun `shifts subtitle cues safely clamping negative timestamps to zero`() {
        val cues = listOf(
            SubtitleCue(1, 1_000L, 3_000L, "Early"),
            SubtitleCue(2, 10_000L, 12_000L, "Later")
        )
        val shifted = SrtParser.shiftByOffset(cues, -2_500L)
        assertEquals(0L, shifted[0].startMs)
        assertEquals(2_000L, shifted[0].endMs)
        assertEquals(7_500L, shifted[1].startMs)
        assertEquals(9_500L, shifted[1].endMs)
    }

    @Test
    fun `applies constant offset alignment when anchors agree`() {
        val cues = listOf(
            SubtitleCue(1, 10_000L, 12_000L, "A"),
            SubtitleCue(2, 100_000L, 102_000L, "B")
        )
        val anchors = listOf(
            SubtitleSyncAnchor(1, 10_000L, 11_500L, 0.95f),
            SubtitleSyncAnchor(2, 100_000L, 101_550L, 0.92f)
        )
        val (aligned, outcome) = SrtParser.applyAnchorAlignment(cues, anchors)
        assertEquals(AlignmentMode.CONSTANT_OFFSET, outcome.mode)
        assertEquals(1_525L, outcome.averageShiftMs)
        assertEquals(11_525L, aligned[0].startMs)
    }

    @Test
    fun `corrects linear drift across 23_976 vs 25 fps mismatch`() {
        val cues = listOf(
            SubtitleCue(1, 10_000L, 12_000L, "Start"),
            SubtitleCue(2, 1_000_000L, 1_002_000L, "Mid"),
            SubtitleCue(3, 2_000_000L, 2_002_000L, "End")
        )
        // 4% faster playback + 500ms initial offset
        val anchors = listOf(
            SubtitleSyncAnchor(1, 10_000L, 10_900L, 0.9f),
            SubtitleSyncAnchor(2, 1_000_000L, 1_040_500L, 0.9f),
            SubtitleSyncAnchor(3, 2_000_000L, 2_080_500L, 0.9f)
        )
        val (aligned, outcome) = SrtParser.applyAnchorAlignment(cues, anchors)
        assertEquals(AlignmentMode.LINEAR_DRIFT, outcome.mode)
        assertTrue(kotlin.math.abs(aligned[2].startMs - 2_080_500L) < 100L)
    }

    @Test
    fun `handles non-linear scene cut drift with piecewise interpolation`() {
        val cues = listOf(
            SubtitleCue(1, 10_000L, 12_000L, "Before cut"),
            SubtitleCue(2, 500_000L, 502_000L, "Middle"),
            SubtitleCue(3, 1_000_000L, 1_002_000L, "After cut")
        )
        // Sudden +8 second jump between cue 2 and cue 3
        val anchors = listOf(
            SubtitleSyncAnchor(1, 10_000L, 10_000L, 0.95f),
            SubtitleSyncAnchor(2, 500_000L, 500_000L, 0.95f),
            SubtitleSyncAnchor(3, 1_000_000L, 1_008_000L, 0.95f)
        )
        val (aligned, outcome) = SrtParser.applyAnchorAlignment(cues, anchors)
        assertEquals(AlignmentMode.PIECEWISE_NONLINEAR, outcome.mode)
        assertEquals(10_000L, aligned[0].startMs)
        assertEquals(1_008_000L, aligned[2].startMs)
    }
}
