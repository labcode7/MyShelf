package com.localcine.player.domain.parser

import com.localcine.player.domain.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FilenameParserTest {

    @Test
    fun `parses S02E03 TV episode with quality and source tags`() {
        val parsed = FilenameParser.parse("Severance.S02E03.1080p.WEB-DL.mkv")
        assertEquals(MediaType.EPISODE, parsed.mediaType)
        assertEquals("Severance", parsed.title)
        assertEquals(2, parsed.season)
        assertEquals(3, parsed.episode)
        assertEquals("1080P", parsed.quality)
        assertEquals("WEB-DL", parsed.source)
    }

    @Test
    fun `parses multi-episode and release group`() {
        val parsed = FilenameParser.parse("Andor.S01E01E02.2160p.WEB-DL.H265-FLUX.mkv")
        assertEquals(MediaType.EPISODE, parsed.mediaType)
        assertEquals("Andor", parsed.title)
        assertEquals(1, parsed.season)
        assertEquals(1, parsed.episode)
        assertEquals(2, parsed.endEpisode)
        assertEquals("2160P", parsed.quality)
        assertEquals("FLUX", parsed.releaseGroup)
    }

    @Test
    fun `parses NxNN episode notation`() {
        val parsed = FilenameParser.parse("Dark.2x05.720p.BluRay.x264.mp4")
        assertEquals(MediaType.EPISODE, parsed.mediaType)
        assertEquals("Dark", parsed.title)
        assertEquals(2, parsed.season)
        assertEquals(5, parsed.episode)
        assertEquals("720P", parsed.quality)
        assertEquals("BluRay", parsed.source)
    }

    @Test
    fun `preserves numeric movie title 1917 with release year 2019`() {
        val parsed = FilenameParser.parse("1917.2019.1080p.BluRay.x265-RARBG.mkv")
        assertEquals(MediaType.MOVIE, parsed.mediaType)
        assertEquals("1917", parsed.title)
        assertEquals(2019, parsed.year)
        assertEquals("1080P", parsed.quality)
        assertEquals("RARBG", parsed.releaseGroup)
    }

    @Test
    fun `preserves numeric sequel title Blade Runner 2049`() {
        val parsed = FilenameParser.parse("Blade.Runner.2049.2017.2160p.UHD.BluRay.x265-SPARKS.mkv")
        assertEquals(MediaType.MOVIE, parsed.mediaType)
        assertEquals("Blade Runner 2049", parsed.title)
        assertEquals(2017, parsed.year)
        assertEquals("2160P", parsed.quality)
        assertEquals("SPARKS", parsed.releaseGroup)
    }

    @Test
    fun `parses movie missing release year cleanly`() {
        val parsed = FilenameParser.parse("Inception.1080p.REMUX.mkv")
        assertEquals(MediaType.MOVIE, parsed.mediaType)
        assertEquals("Inception", parsed.title)
        assertNull(parsed.year)
        assertEquals("REMUX", parsed.source)
    }
}
