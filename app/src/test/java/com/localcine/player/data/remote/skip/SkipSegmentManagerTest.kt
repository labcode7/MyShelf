package com.localcine.player.data.remote.skip

import com.localcine.player.data.local.db.SkipSegmentDao
import com.localcine.player.data.local.db.SkipSegmentEntity
import com.localcine.player.data.local.preferences.SettingsDataStore
import com.localcine.player.domain.model.AppSettings
import com.localcine.player.domain.model.LocalVideoItem
import com.localcine.player.domain.model.MediaType
import com.localcine.player.domain.model.ParsedFilename
import com.localcine.player.domain.model.SkipProviderSource
import com.localcine.player.domain.model.SkipSegment
import com.localcine.player.domain.model.SkipSegmentQuery
import com.localcine.player.domain.model.SkipSegmentType
import com.localcine.player.domain.skip.SkipSegmentProvider
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class SkipSegmentManagerTest {

    private val video = LocalVideoItem(
        id = 42L,
        uri = "content://media/external/video/42",
        filePath = "/storage/emulated/0/Shows/Severance.S02E03.mkv",
        fileName = "Severance.S02E03.mkv",
        fileSizeBytes = 1_500_000_000L,
        openSubtitlesHash = null,
        durationMs = 3_000_000L,
        lastPositionMs = 0L,
        parsed = ParsedFilename("Severance.S02E03.mkv", "Severance", mediaType = MediaType.EPISODE, season = 2, episode = 3),
        mediaType = MediaType.EPISODE,
        tmdbMovieId = null,
        tmdbTvShowId = 95396L,
        seasonNumber = 2,
        episodeNumber = 3,
        imdbId = "tt11280740",
        isWatchedTrakt = false,
        dateAddedSec = 1000L,
        lastPlayedAtMs = null
    )

    @Test
    fun `returns cached Room segments offline without calling remote providers`() = runTest {
        val dao = mockk<SkipSegmentDao>(relaxed = true)
        val settingsStore = mockk<SettingsDataStore>()
        val remoteProvider = mockk<SkipSegmentProvider>()

        coEvery { dao.getForVideo(42L) } returns listOf(
            SkipSegmentEntity(
                id = 7L,
                videoId = 42L,
                tmdbId = 95396L,
                seasonNumber = 2,
                episodeNumber = 3,
                type = "INTRO",
                startMs = 15_000L,
                endMs = 95_000L,
                source = "introdb"
            )
        )

        val manager = SkipSegmentManager(setOf(remoteProvider), dao, settingsStore)
        val result = manager.resolveAndCache(video)

        assertEquals(1, result.size)
        assertEquals(SkipSegmentType.INTRO, result[0].type)
        coVerify(exactly = 0) { remoteProvider.fetchSegments(any()) }
    }

    @Test
    fun `falls back to AI provider only when non-AI providers return empty`() = runTest {
        val dao = mockk<SkipSegmentDao>(relaxed = true)
        val settingsStore = mockk<SettingsDataStore>()
        val introDbProvider = mockk<SkipSegmentProvider>()
        val aiProvider = mockk<SkipSegmentProvider>()

        coEvery { dao.getForVideo(42L) } returnsMany listOf(
            emptyList(),
            listOf(
                SkipSegmentEntity(
                    id = 9L,
                    videoId = 42L,
                    tmdbId = 95396L,
                    seasonNumber = 2,
                    episodeNumber = 3,
                    type = "INTRO",
                    startMs = 20_000L,
                    endMs = 85_000L,
                    source = "gemini_ai",
                    confidence = 0.88f
                )
            )
        )
        coEvery { dao.getByTmdbKey(95396L, 2, 3) } returns emptyList()
        coEvery { settingsStore.getCurrentSettings() } returns AppSettings(
            enabledSkipProviders = setOf(SkipProviderSource.INTRODB, SkipProviderSource.GEMINI_AI),
            preferredSkipProvider = SkipProviderSource.INTRODB
        )

        coEvery { introDbProvider.source } returns SkipProviderSource.INTRODB
        coEvery { introDbProvider.isAiFallback } returns false
        coEvery { introDbProvider.isConfigured() } returns true
        coEvery { introDbProvider.fetchSegments(any<SkipSegmentQuery>()) } returns emptyList()

        coEvery { aiProvider.source } returns SkipProviderSource.GEMINI_AI
        coEvery { aiProvider.isAiFallback } returns true
        coEvery { aiProvider.isConfigured() } returns true
        coEvery { aiProvider.fetchSegments(any<SkipSegmentQuery>()) } returns listOf(
            SkipSegment(
                videoId = 42L,
                tmdbId = 95396L,
                seasonNumber = 2,
                episodeNumber = 3,
                type = SkipSegmentType.INTRO,
                startMs = 20_000L,
                endMs = 85_000L,
                source = SkipProviderSource.GEMINI_AI,
                confidence = 0.88f
            )
        )

        val manager = SkipSegmentManager(setOf(introDbProvider, aiProvider), dao, settingsStore)
        val result = manager.resolveAndCache(video)

        assertEquals(1, result.size)
        assertEquals(SkipProviderSource.GEMINI_AI, result[0].source)
        coVerify(exactly = 1) { introDbProvider.fetchSegments(any()) }
        coVerify(exactly = 1) { aiProvider.fetchSegments(any()) }
        coVerify(exactly = 1) { dao.insertAll(any()) }
    }
}
