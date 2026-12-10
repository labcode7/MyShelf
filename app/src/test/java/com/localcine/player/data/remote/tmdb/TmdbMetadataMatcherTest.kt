package com.localcine.player.data.remote.tmdb

import org.junit.Assert.assertEquals
import org.junit.Test

class TmdbMetadataMatcherTest {

    @Test
    fun `selects exact year match over remakes with same title`() {
        val candidates = listOf(
            TmdbMovieSummaryDto(id = 78L, title = "Dune", releaseDate = "1984-12-14", popularity = 60.0),
            TmdbMovieSummaryDto(id = 438631L, title = "Dune", releaseDate = "2021-09-15", popularity = 95.0)
        )
        val best2021 = TmdbMetadataMatcher.selectBestMovieCandidate("Dune", 2021, candidates)
        val best1984 = TmdbMetadataMatcher.selectBestMovieCandidate("Dune", 1984, candidates)

        assertEquals(438631L, best2021?.id)
        assertEquals(78L, best1984?.id)
    }

    @Test
    fun `selects closest TV show candidate when year is absent`() {
        val candidates = listOf(
            TmdbTvSummaryDto(id = 100L, name = "Severed", firstAirDate = "2018-01-01", popularity = 5.0),
            TmdbTvSummaryDto(id = 95396L, name = "Severance", firstAirDate = "2022-02-18", popularity = 120.0)
        )
        val best = TmdbMetadataMatcher.selectBestTvCandidate("Severance", null, candidates)
        assertEquals(95396L, best?.id)
    }
}
