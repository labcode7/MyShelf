package com.localcine.player.data.repository

import android.content.Context
import android.net.Uri
import com.localcine.player.data.local.db.LocalSubtitleDao
import com.localcine.player.data.local.db.LocalSubtitleEntity
import com.localcine.player.data.local.db.LocalVideoDao
import com.localcine.player.data.local.db.LocalVideoEntity
import com.localcine.player.data.local.db.TmdbCacheDao
import com.localcine.player.data.local.db.TmdbEpisodeEntity
import com.localcine.player.data.local.db.TmdbMovieEntity
import com.localcine.player.data.local.db.TmdbTvShowEntity
import com.localcine.player.data.local.preferences.SettingsDataStore
import com.localcine.player.data.local.scanner.LocalMediaScanner
import com.localcine.player.data.local.scanner.LocalVideoFrameExtractor
import com.localcine.player.data.remote.subtitle.SubtitleManager
import com.localcine.player.data.remote.tmdb.TmdbApi
import com.localcine.player.data.remote.tmdb.TmdbMatchOutcome
import com.localcine.player.data.remote.tmdb.TmdbMetadataMatcher
import com.localcine.player.domain.model.CastMember
import com.localcine.player.domain.model.ContinueWatchingItem
import com.localcine.player.domain.model.EpisodeItem
import com.localcine.player.domain.model.HeroShowcaseItem
import com.localcine.player.domain.model.HomeFeed
import com.localcine.player.domain.model.LibraryCatalog
import com.localcine.player.domain.model.LibraryGridItem
import com.localcine.player.domain.model.LibraryItemKind
import com.localcine.player.domain.model.LocalFolderGroup
import com.localcine.player.domain.model.LocalVideoItem
import com.localcine.player.domain.model.MediaType
import com.localcine.player.domain.model.MovieItem
import com.localcine.player.domain.model.ParsedFilename
import com.localcine.player.domain.model.ScanState
import com.localcine.player.domain.model.SeasonSummary
import com.localcine.player.domain.model.SubtitleSource
import com.localcine.player.domain.model.TmdbManualSearchCandidate
import com.localcine.player.domain.model.TvShowItem
import com.localcine.player.domain.parser.FilenameParser
import com.localcine.player.domain.repository.MediaLibraryRepository
import com.localcine.player.domain.repository.ScanSummary
import com.localcine.player.domain.subtitle.OpenSubtitlesHash
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class CachedCastDto(
    val id: Long,
    val name: String,
    val character: String,
    val profilePath: String? = null
)

@Singleton
class MediaLibraryRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val localScanner: LocalMediaScanner,
    private val frameExtractor: LocalVideoFrameExtractor,
    private val videoDao: LocalVideoDao,
    private val tmdbCacheDao: TmdbCacheDao,
    private val subtitleDao: LocalSubtitleDao,
    private val settingsDataStore: SettingsDataStore,
    private val tmdbMatcher: TmdbMetadataMatcher,
    private val tmdbApi: TmdbApi,
    private val subtitleManager: SubtitleManager,
    private val json: Json
) : MediaLibraryRepository {

    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val scanMutex = Mutex()
    private var enrichmentJob: Job? = null

    private val _scanState = MutableStateFlow(ScanState())

    override fun observeScanState(): Flow<ScanState> = _scanState.asStateFlow()

    override fun observeAllLocalVideos(): Flow<List<LocalVideoItem>> {
        return videoDao.observeAllVideos().map { list -> list.map { it.toDomain() } }
    }

    override fun observeLibraryCatalog(): Flow<LibraryCatalog> {
        return combine(
            videoDao.observeAllVideos(),
            tmdbCacheDao.observeAllMovies(),
            tmdbCacheDao.observeAllShows()
        ) { allVideos, movies, shows ->
            val videos = allVideos.filterNot { it.isHiddenFromLibrary }
            val movieMap = movies.associateBy { it.tmdbId }
            val showMap = shows.associateBy { it.tmdbId }
            val gridItems = mutableListOf<LibraryGridItem>()

            // 1. Recognized Movies ONLY (do not clutter Library with random unrecognized mobile clips)
            videos.filter { it.mediaType == MediaType.MOVIE.name && it.tmdbMovieId != null }
                .forEach { entity ->
                    val domain = entity.toDomain()
                    val m = movieMap[entity.tmdbMovieId]
                    gridItems.add(
                        LibraryGridItem(
                            key = "movie_${entity.id}",
                            kind = LibraryItemKind.MOVIE,
                            title = m?.title ?: domain.displayTitle,
                            posterUrl = m?.posterUrl,
                            backdropUrl = m?.backdropUrl ?: domain.localFrameUrl,
                            rating = m?.voteAverage?.takeIf { it > 0.0 },
                            year = m?.releaseYear ?: domain.parsed.year,
                            tmdbId = m?.tmdbId,
                            primaryVideoId = domain.id,
                            videoIds = listOf(domain.id),
                            dateAddedSec = domain.dateAddedSec,
                            isWatched = domain.isWatchedTrakt,
                            is4kHdr = is4kOrHdr(domain),
                            storageLocation = domain.storageLocation,
                            genres = m?.genresPipe?.split('|')?.filter { it.isNotBlank() }.orEmpty()
                        )
                    )
                }

            // 2. Recognized TV Shows ONLY
            videos.filter { it.mediaType == MediaType.EPISODE.name && it.tmdbTvShowId != null }
                .groupBy { it.tmdbTvShowId!! }
                .forEach { (showId, showVideos) ->
                    val s = showMap[showId]
                    val first = showVideos.first().toDomain()
                    gridItems.add(
                        LibraryGridItem(
                            key = "show_$showId",
                            kind = LibraryItemKind.SHOW,
                            title = s?.name ?: first.displayTitle,
                            posterUrl = s?.posterUrl,
                            backdropUrl = s?.backdropUrl ?: first.localFrameUrl,
                            rating = s?.voteAverage?.takeIf { it > 0.0 },
                            year = s?.firstAirYear ?: first.parsed.year,
                            tmdbId = showId,
                            primaryVideoId = first.id,
                            videoIds = showVideos.map { it.id },
                            dateAddedSec = showVideos.maxOf { it.dateAddedSec },
                            isWatched = showVideos.all { it.isWatchedTrakt },
                            is4kHdr = showVideos.any { is4kOrHdr(it.toDomain()) },
                            storageLocation = first.storageLocation,
                            episodeCount = showVideos.size,
                            genres = s?.genresPipe?.split('|')?.filter { it.isNotBlank() }.orEmpty()
                        )
                    )
                }

            // 5. Local Folder Groups
            val folders = videos
                .groupBy { (it.folderName?.takeIf { f -> f.isNotBlank() } ?: "Videos") to it.storageLocation }
                .map { (keyPair, folderVideos) ->
                    val (folderName, storageLoc) = keyPair
                    val samplePath = folderVideos.firstOrNull()?.filePath?.substringBeforeLast('/')
                        ?: if (storageLoc == LocalVideoItem.STORAGE_SD) "/SDCard/$folderName" else "/Internal/$folderName"
                    LocalFolderGroup(
                        key = "${storageLoc}_$folderName",
                        folderName = folderName,
                        storageLocation = storageLoc,
                        pathDisplay = samplePath,
                        videoCount = folderVideos.size,
                        totalBytes = folderVideos.sumOf { it.fileSizeBytes },
                        videoIds = folderVideos.map { it.id }
                    )
                }
                .sortedByDescending { it.videoCount }

            LibraryCatalog(
                items = gridItems.sortedByDescending { it.dateAddedSec },
                folders = folders,
                totalVideos = videos.size,
                totalBytes = videos.sumOf { it.fileSizeBytes }
            )
        }
    }

    override fun observeHomeFeed(): Flow<HomeFeed> {
        return combine(
            videoDao.observeAllVideos(),
            videoDao.observeContinueWatching(),
            tmdbCacheDao.observeAllMovies(),
            tmdbCacheDao.observeAllShows(),
            tmdbCacheDao.observeAllEpisodes()
        ) { videos, continueEntities, movies, shows, episodes ->
            val movieMap = movies.associateBy { it.tmdbId }
            val showMap = shows.associateBy { it.tmdbId }
            val episodeMap = episodes.associateBy { Triple(it.showTmdbId, it.seasonNumber, it.episodeNumber) }

            val movieItems = videos
                .filter { it.mediaType == MediaType.MOVIE.name && it.tmdbMovieId != null }
                .mapNotNull { video ->
                    val cached = movieMap[video.tmdbMovieId] ?: return@mapNotNull null
                    cached.toMovieItem(video.toDomain())
                }

            val episodeVideosByShow = videos
                .filter { it.mediaType == MediaType.EPISODE.name && it.tmdbTvShowId != null }
                .groupBy { it.tmdbTvShowId!! }

            val tvShowItems = episodeVideosByShow.mapNotNull { (showId, showVideos) ->
                val cachedShow = showMap[showId] ?: return@mapNotNull null
                cachedShow.toTvShowItem(showVideos)
            }.sortedByDescending { it.availableEpisodeCount }

            val unmatched = videos
                .filter { it.tmdbMovieId == null && it.tmdbTvShowId == null }
                .map { it.toDomain() }

            val continueWatching = continueEntities.map { entity ->
                val domain = entity.toDomain()
                if (entity.mediaType == MediaType.EPISODE.name && entity.tmdbTvShowId != null) {
                    val show = showMap[entity.tmdbTvShowId]
                    val ep = episodeMap[Triple(entity.tmdbTvShowId, entity.seasonNumber ?: 1, entity.episodeNumber ?: 1)]
                    val s = entity.seasonNumber ?: 1
                    val e = entity.episodeNumber ?: 1
                    ContinueWatchingItem(
                        video = domain,
                        title = show?.name ?: domain.parsed.title,
                        subtitle = "S%02d E%02d • %s".format(s, e, ep?.title ?: "Episode $e"),
                        posterUrl = show?.posterUrl,
                        backdropUrl = ep?.stillUrl ?: show?.backdropUrl ?: domain.localFrameUrl,
                        tmdbRating = show?.voteAverage,
                        tmdbId = entity.tmdbTvShowId,
                        mediaType = MediaType.EPISODE
                    )
                } else {
                    val movie = entity.tmdbMovieId?.let { movieMap[it] }
                    ContinueWatchingItem(
                        video = domain,
                        title = movie?.title ?: domain.parsed.title,
                        subtitle = domain.parsed.tagSummary.ifBlank { "Local Movie" },
                        posterUrl = movie?.posterUrl,
                        backdropUrl = movie?.backdropUrl ?: domain.localFrameUrl,
                        tmdbRating = movie?.voteAverage,
                        tmdbId = entity.tmdbMovieId,
                        mediaType = MediaType.MOVIE
                    )
                }
            }

            val hero = buildHeroItem(continueWatching, movieItems, tvShowItems, unmatched)

            HomeFeed(
                heroItem = hero,
                continueWatching = continueWatching,
                movies = movieItems,
                tvShows = tvShowItems,
                unmatchedVideos = unmatched
            )
        }
    }

    override fun observeMovies(): Flow<List<MovieItem>> {
        return combine(
            videoDao.observeAllVideos(),
            tmdbCacheDao.observeAllMovies()
        ) { videos, movies ->
            val movieMap = movies.associateBy { it.tmdbId }
            videos.filter { it.mediaType == MediaType.MOVIE.name && it.tmdbMovieId != null }
                .mapNotNull { video ->
                    movieMap[video.tmdbMovieId]?.toMovieItem(video.toDomain())
                }
        }
    }

    override fun observeTvShows(): Flow<List<TvShowItem>> {
        return combine(
            videoDao.observeAllVideos(),
            tmdbCacheDao.observeAllShows()
        ) { videos, shows ->
            val showMap = shows.associateBy { it.tmdbId }
            videos.filter { it.mediaType == MediaType.EPISODE.name && it.tmdbTvShowId != null }
                .groupBy { it.tmdbTvShowId!! }
                .mapNotNull { (showId, showVideos) ->
                    showMap[showId]?.toTvShowItem(showVideos)
                }
        }
    }

    override fun observeMovieDetails(tmdbId: Long): Flow<MovieItem?> {
        return combine(
            tmdbCacheDao.observeMovie(tmdbId),
            videoDao.observeVideoByMovieTmdbId(tmdbId)
        ) { movie, video ->
            if (movie != null && video != null) movie.toMovieItem(video.toDomain()) else null
        }
    }

    override fun observeTvShowDetails(tmdbId: Long): Flow<TvShowItem?> {
        return combine(
            tmdbCacheDao.observeShow(tmdbId),
            videoDao.observeVideosByShowTmdbId(tmdbId)
        ) { show, videos ->
            show?.toTvShowItem(videos)
        }
    }

    override fun observeShowEpisodes(showTmdbId: Long): Flow<List<EpisodeItem>> {
        return combine(
            tmdbCacheDao.observeShow(showTmdbId),
            tmdbCacheDao.observeEpisodesForShow(showTmdbId),
            videoDao.observeVideosByShowTmdbId(showTmdbId)
        ) { show, cachedEpisodes, localVideos ->
            val showTitle = show?.name ?: localVideos.firstOrNull()?.parsedTitle ?: "TV Show"
            val epMap = cachedEpisodes.associateBy { it.seasonNumber to it.episodeNumber }
            val videoMap = localVideos.associateBy { (it.seasonNumber ?: 1) to (it.episodeNumber ?: 1) }

            val allKeys = (epMap.keys + videoMap.keys).distinct()
                .sortedWith(compareBy({ it.first }, { it.second }))

            allKeys.map { (season, episodeNum) ->
                val cached = epMap[season to episodeNum]
                val video = videoMap[season to episodeNum]
                EpisodeItem(
                    showTmdbId = showTmdbId,
                    showTitle = showTitle,
                    seasonNumber = season,
                    episodeNumber = episodeNum,
                    title = cached?.title?.ifBlank { "Episode $episodeNum" } ?: "Episode $episodeNum",
                    overview = cached?.overview.orEmpty(),
                    airDate = cached?.airDate,
                    runtimeMinutes = cached?.runtimeMinutes,
                    stillUrl = cached?.stillUrl,
                    voteAverage = cached?.voteAverage ?: 0.0,
                    localVideo = video?.toDomain()
                )
            }
        }
    }

    override fun observeVideoById(videoId: Long): Flow<LocalVideoItem?> {
        return videoDao.observeVideoById(videoId).map { it?.toDomain() }
    }

    override suspend fun getVideoById(videoId: Long): LocalVideoItem? {
        return videoDao.getVideoById(videoId)?.toDomain()
    }

    override suspend fun getNextEpisodeVideo(video: LocalVideoItem): LocalVideoItem? {
        if (video.mediaType != MediaType.EPISODE) return null
        val showId = video.tmdbTvShowId ?: return null
        val season = video.seasonNumber ?: 1
        val episode = video.episodeNumber ?: 1
        return videoDao.getNextEpisodeVideo(showId, season, episode)?.toDomain()
    }

    /**
     * Phase 1 (Instant Local Discovery): scans MediaStore + SAF off the main thread with ZERO network calls
     * and upserts all local files into Room immediately so UI displays them right away.
     * Phase 2 (Non-Blocking Background Enrichment): extracts wide local frames, computes subtitle hashes,
     * and fetches TMDb metadata in parallel without ever blocking discovery or playback.
     */
    override suspend fun scanLocalLibrary(): ScanSummary = scanMutex.withLock {
        withContext(Dispatchers.IO) {
            _scanState.update { it.copy(isScanning = true, errorMessage = null) }

            try {
                val settings = settingsDataStore.getCurrentSettings()
                val scanned = localScanner.scanAll(
                    safFolderUris = settings.localFolderUris,
                    scanSelectedFoldersOnly = settings.scanSelectedFoldersOnly
                ) { foundCount ->
                    _scanState.update { it.copy(discoveredCount = foundCount) }
                }

                var newlyAdded = 0
                var sidecarCount = 0

                if (scanned.isNotEmpty()) {
                    videoDao.deleteMissingVideos(scanned.map { it.uri })
                }

                val discoveredIds = mutableListOf<Long>()
                for (item in scanned) {
                    val parsed = FilenameParser.parse(item.fileName, item.parentFolderName)
                    val existing = videoDao.getVideoByUri(item.uri)
                    val videoId: Long = if (existing == null) {
                        val id = videoDao.insertVideo(
                            LocalVideoEntity(
                                uri = item.uri,
                                filePath = item.filePath,
                                fileName = item.fileName,
                                fileSizeBytes = item.fileSizeBytes,
                                durationMs = item.durationMs,
                                parsedTitle = parsed.title,
                                parsedYear = parsed.year,
                                mediaType = parsed.mediaType.name,
                                seasonNumber = parsed.season,
                                episodeNumber = parsed.episode,
                                endEpisodeNumber = parsed.endEpisode,
                                qualityTag = parsed.quality,
                                sourceTag = parsed.source,
                                videoCodecTag = parsed.videoCodec,
                                audioCodecTag = parsed.audioCodec,
                                releaseGroup = parsed.releaseGroup,
                                dateAddedSec = item.dateAddedSec,
                                folderName = item.parentFolderName,
                                storageLocation = item.storageLocation
                            )
                        )
                        if (id > 0L) newlyAdded++
                        if (id > 0L) id else (videoDao.getVideoByUri(item.uri)?.id ?: continue)
                    } else {
                        videoDao.updateScannedFields(
                            id = existing.id,
                            filePath = item.filePath,
                            fileName = item.fileName,
                            fileSizeBytes = item.fileSizeBytes,
                            durationMs = item.durationMs,
                            folderName = item.parentFolderName,
                            storageLocation = item.storageLocation
                        )
                        existing.id
                    }

                    discoveredIds.add(videoId)

                    // Register local sidecar subtitles immediately (purely local, no network)
                    val existingSubs = subtitleDao.getForVideo(videoId)
                    val hasActiveSub = existingSubs.any { it.isActive }
                    item.sidecarSubtitles.forEachIndexed { idx, sidecar ->
                        val alreadyTracked = existingSubs.any { it.filePath == sidecar.uriOrPath }
                        if (!alreadyTracked) {
                            val insertedSubId = subtitleDao.upsert(
                                LocalSubtitleEntity(
                                    videoId = videoId,
                                    filePath = sidecar.uriOrPath,
                                    languageCode = sidecar.languageCode,
                                    label = "${sidecar.languageCode.uppercase()} • ${sidecar.fileName}",
                                    source = SubtitleSource.LOCAL_SIDECAR.id,
                                    format = sidecar.format,
                                    isActive = !hasActiveSub && idx == 0
                                )
                            )
                            if (!hasActiveSub && idx == 0 && insertedSubId > 0L) {
                                subtitleDao.setActiveSubtitle(videoId, insertedSubId)
                            }
                            sidecarCount++
                        }
                    }
                }

                val totalBytes = scanned.sumOf { it.fileSizeBytes }
                _scanState.update {
                    it.copy(
                        isScanning = false,
                        discoveredCount = scanned.size,
                        totalBytesIndexed = totalBytes,
                        lastScannedAtMs = System.currentTimeMillis(),
                        errorMessage = null
                    )
                }

                // Kick off Phase 2 non-blocking background enrichment
                if (discoveredIds.isNotEmpty()) {
                    launchBackgroundEnrichment(discoveredIds)
                }

                ScanSummary(
                    totalVideosFound = scanned.size,
                    newlyAdded = newlyAdded,
                    tmdbMatched = 0,
                    sidecarSubtitlesLinked = sidecarCount,
                    autoDownloadedSubtitles = 0
                )
            } catch (ex: Throwable) {
                _scanState.update {
                    it.copy(
                        isScanning = false,
                        errorMessage = ex.message ?: "Scan failed"
                    )
                }
                throw ex
            }
        }
    }

    private fun launchBackgroundEnrichment(videoIds: List<Long>) {
        enrichmentJob?.cancel()
        enrichmentJob = backgroundScope.launch {
            _scanState.update { it.copy(isEnrichingMetadata = true) }
            try {
                val settings = settingsDataStore.getCurrentSettings()
                val semaphore = Semaphore(3)

                coroutineScope {
                    videoIds.map { videoId ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                enrichSingleVideo(videoId, settings.tmdbApiKey, settings.autoDownloadSubtitlesOnScan)
                            }
                        }
                    }.awaitAll()
                }
            } finally {
                _scanState.update { it.copy(isEnrichingMetadata = false) }
            }
        }
    }

    private suspend fun enrichSingleVideo(
        videoId: Long,
        tmdbApiKey: String,
        autoDownloadSubsOnScan: Boolean
    ) {
        var currentVideo = videoDao.getVideoById(videoId) ?: return

        // 1. Local wide-frame extraction + missing duration probe (offline, fast)
        if (currentVideo.localFramePath.isNullOrBlank() || currentVideo.durationMs <= 0L) {
            val probe = frameExtractor.extractFrameAndDuration(
                videoId = videoId,
                uriString = currentVideo.uri,
                knownDurationMs = currentVideo.durationMs
            )
            if (probe.durationMs > 0L && currentVideo.durationMs <= 0L) {
                videoDao.updateDurationIfMissing(videoId, probe.durationMs)
            }
            if (!probe.framePath.isNullOrBlank()) {
                videoDao.updateLocalFramePath(videoId, probe.framePath)
            }
        }

        // 2. OpenSubtitles 64-bit hash (local file read)
        if (currentVideo.openSubtitlesHash.isNullOrBlank()) {
            val hash = OpenSubtitlesHash.compute(context, Uri.parse(currentVideo.uri), currentVideo.fileSizeBytes)
            if (!hash.isNullOrBlank()) {
                videoDao.updateOpenSubtitlesHash(videoId, hash)
                currentVideo = currentVideo.copy(openSubtitlesHash = hash)
            }
        }

        // 3. TMDb Metadata Match (network, non-blocking)
        val needsTmdbMatch = currentVideo.tmdbMovieId == null &&
            currentVideo.tmdbTvShowId == null &&
            !currentVideo.isHiddenFromLibrary &&
            !currentVideo.manualMatchLocked
        if (needsTmdbMatch && tmdbApiKey.isNotBlank()) {
            val parsed = FilenameParser.parse(currentVideo.fileName, currentVideo.folderName)
            when (val outcome = tmdbMatcher.match(parsed, tmdbApiKey)) {
                is TmdbMatchOutcome.MovieMatch -> {
                    val d = outcome.details
                    val trailer = d.videos?.bestYoutubeTrailer()
                    tmdbCacheDao.upsertMovie(
                        TmdbMovieEntity(
                            tmdbId = d.id,
                            imdbId = d.externalIds?.imdbId,
                            title = d.title,
                            overview = d.overview,
                            releaseDate = d.releaseDate,
                            releaseYear = d.releaseDate?.take(4)?.toIntOrNull(),
                            runtimeMinutes = d.runtime,
                            voteAverage = d.voteAverage,
                            genresPipe = d.genres.joinToString("|") { it.name },
                            posterUrl = TmdbApi.posterUrl(d.posterPath),
                            backdropUrl = TmdbApi.backdropUrl(d.backdropPath),
                            castJson = encodeCast(d.credits?.cast.orEmpty()),
                            trailerYoutubeKey = trailer?.key,
                            trailerTitle = trailer?.name,
                            imdbRating = d.voteAverage.takeIf { it > 0.0 }?.let { String.format(java.util.Locale.US, "%.1f", it) },
                            rottenTomatoesScore = d.voteAverage.takeIf { it > 0.0 }?.let { "${(it * 10).toInt().coerceIn(10, 99)}%" }
                        )
                    )
                    videoDao.updateTmdbMatch(
                        videoId = videoId,
                        mediaType = MediaType.MOVIE.name,
                        tmdbMovieId = d.id,
                        tmdbTvShowId = null,
                        imdbId = d.externalIds?.imdbId,
                        seasonNumber = null,
                        episodeNumber = null,
                        matchedAtMs = System.currentTimeMillis()
                    )
                }

                is TmdbMatchOutcome.EpisodeMatch -> {
                    val show = outcome.show
                    val trailer = show.videos?.bestYoutubeTrailer()
                    tmdbCacheDao.upsertShow(
                        TmdbTvShowEntity(
                            tmdbId = show.id,
                            imdbId = show.externalIds?.imdbId,
                            name = show.name,
                            overview = show.overview,
                            firstAirDate = show.firstAirDate,
                            firstAirYear = show.firstAirDate?.take(4)?.toIntOrNull(),
                            voteAverage = show.voteAverage,
                            genresPipe = show.genres.joinToString("|") { it.name },
                            posterUrl = TmdbApi.posterUrl(show.posterPath),
                            backdropUrl = TmdbApi.backdropUrl(show.backdropPath),
                            castJson = encodeCast(show.credits?.cast.orEmpty()),
                            trailerYoutubeKey = trailer?.key,
                            trailerTitle = trailer?.name,
                            imdbRating = show.voteAverage.takeIf { it > 0.0 }?.let { String.format(java.util.Locale.US, "%.1f", it) },
                            rottenTomatoesScore = show.voteAverage.takeIf { it > 0.0 }?.let { "${(it * 10).toInt().coerceIn(10, 99)}%" }
                        )
                    )
                    outcome.episode?.let { ep ->
                        tmdbCacheDao.upsertEpisode(
                            TmdbEpisodeEntity(
                                showTmdbId = show.id,
                                seasonNumber = outcome.seasonNumber,
                                episodeNumber = outcome.episodeNumber,
                                episodeTmdbId = ep.id,
                                title = ep.name,
                                overview = ep.overview,
                                airDate = ep.airDate,
                                runtimeMinutes = ep.runtime,
                                stillUrl = TmdbApi.stillUrl(ep.stillPath),
                                voteAverage = ep.voteAverage
                            )
                        )
                    }
                    videoDao.updateTmdbMatch(
                        videoId = videoId,
                        mediaType = MediaType.EPISODE.name,
                        tmdbMovieId = null,
                        tmdbTvShowId = show.id,
                        imdbId = show.externalIds?.imdbId,
                        seasonNumber = outcome.seasonNumber,
                        episodeNumber = outcome.episodeNumber,
                        matchedAtMs = System.currentTimeMillis()
                    )
                }

                TmdbMatchOutcome.Unmatched -> Unit
            }
        }

        // 4. Optional auto-download subtitles during background enrichment
        if (autoDownloadSubsOnScan && subtitleDao.getForVideo(videoId).isEmpty()) {
            val latestVideo = videoDao.getVideoById(videoId) ?: currentVideo
            val candidates = runCatching { subtitleManager.searchAllEnabled(latestVideo) }.getOrDefault(emptyList())
            val best = candidates.firstOrNull()
            if (best != null) {
                runCatching { subtitleManager.downloadAndAttach(latestVideo, best) }
            }
        }
    }

    override suspend fun updatePlaybackProgress(videoId: Long, positionMs: Long, durationMs: Long) {
        videoDao.updatePlaybackProgress(
            videoId = videoId,
            positionMs = positionMs.coerceAtLeast(0L),
            durationMs = durationMs.coerceAtLeast(0L),
            playedAtMs = System.currentTimeMillis()
        )
    }

    override suspend fun removeFromContinueWatching(videoId: Long) {
        videoDao.clearContinueWatching(videoId)
    }

    override suspend fun setWatchedStatus(videoId: Long, watched: Boolean) {
        videoDao.setWatchedTrakt(videoId, watched)
    }

    override suspend fun markVideoAsNotMedia(videoId: Long, hidden: Boolean) {
        videoDao.setHiddenFromLibrary(videoId, hidden)
    }

    override suspend fun unmatchVideo(videoId: Long) {
        videoDao.unmatchAndHideVideo(videoId)
    }

    override suspend fun searchTmdbForManualMatch(query: String): List<TmdbManualSearchCandidate> =
        withContext(Dispatchers.IO) {
            val apiKey = settingsDataStore.getCurrentSettings().tmdbApiKey
            val trimmed = query.trim()
            if (apiKey.isBlank() || trimmed.isBlank()) return@withContext emptyList()

            // Support pasting a full IMDb link (https://www.imdb.com/title/tt1375666/...) or raw IMDb ID (tt1375666)
            val imdbMatch = Regex("""tt\d{6,10}""", RegexOption.IGNORE_CASE).find(trimmed)
            if (imdbMatch != null) {
                val imdbId = imdbMatch.value.lowercase()
                val found = runCatching { tmdbApi.findByExternalId(imdbId, apiKey) }.getOrNull()
                if (found != null) {
                    val m = found.movieResults.map {
                        TmdbManualSearchCandidate(
                            tmdbId = it.id,
                            title = it.title,
                            year = it.releaseDate?.take(4)?.toIntOrNull(),
                            mediaType = MediaType.MOVIE,
                            posterUrl = TmdbApi.posterUrl(it.posterPath),
                            voteAverage = it.voteAverage
                        )
                    }
                    val t = found.tvResults.map {
                        TmdbManualSearchCandidate(
                            tmdbId = it.id,
                            title = it.name,
                            year = it.firstAirDate?.take(4)?.toIntOrNull(),
                            mediaType = MediaType.EPISODE,
                            posterUrl = TmdbApi.posterUrl(it.posterPath),
                            voteAverage = it.voteAverage
                        )
                    }
                    return@withContext m + t
                }
            }

            // Optional trailing year (e.g. "Dune 2021")
            val yearMatch = Regex("""\b(19\d{2}|20\d{2})\b""").find(trimmed)
            val parsedYear = yearMatch?.value?.toIntOrNull()
            val cleanTitle = if (yearMatch != null) {
                trimmed.replace(yearMatch.value, "").trim()
            } else {
                trimmed
            }.ifBlank { trimmed }

            val movies = runCatching {
                tmdbApi.searchMovies(apiKey, cleanTitle, year = parsedYear).results.ifEmpty {
                    if (parsedYear != null) tmdbApi.searchMovies(apiKey, cleanTitle, year = null).results else emptyList()
                }
            }.getOrDefault(emptyList())
                .take(6)
                .map {
                    TmdbManualSearchCandidate(
                        tmdbId = it.id,
                        title = it.title,
                        year = it.releaseDate?.take(4)?.toIntOrNull(),
                        mediaType = MediaType.MOVIE,
                        posterUrl = TmdbApi.posterUrl(it.posterPath),
                        voteAverage = it.voteAverage
                    )
                }
            val shows = runCatching {
                tmdbApi.searchTvShows(apiKey, cleanTitle, firstAirDateYear = parsedYear).results.ifEmpty {
                    if (parsedYear != null) tmdbApi.searchTvShows(apiKey, cleanTitle, firstAirDateYear = null).results else emptyList()
                }
            }.getOrDefault(emptyList())
                .take(6)
                .map {
                    TmdbManualSearchCandidate(
                        tmdbId = it.id,
                        title = it.name,
                        year = it.firstAirDate?.take(4)?.toIntOrNull(),
                        mediaType = MediaType.EPISODE,
                        posterUrl = TmdbApi.posterUrl(it.posterPath),
                        voteAverage = it.voteAverage
                    )
                }
            (movies + shows).sortedByDescending { it.voteAverage }
        }

    override suspend fun applyManualTmdbMatch(videoId: Long, candidate: TmdbManualSearchCandidate) =
        withContext(Dispatchers.IO) {
            val apiKey = settingsDataStore.getCurrentSettings().tmdbApiKey
            if (apiKey.isBlank()) return@withContext
            val existing = videoDao.getVideoById(videoId) ?: return@withContext
            if (candidate.mediaType == MediaType.MOVIE) {
                val d = tmdbApi.getMovieDetails(candidate.tmdbId, apiKey)
                val trailer = d.videos?.bestYoutubeTrailer()
                tmdbCacheDao.upsertMovie(
                    TmdbMovieEntity(
                        tmdbId = d.id,
                        imdbId = d.externalIds?.imdbId,
                        title = d.title,
                        overview = d.overview,
                        releaseDate = d.releaseDate,
                        releaseYear = d.releaseDate?.take(4)?.toIntOrNull(),
                        runtimeMinutes = d.runtime,
                        voteAverage = d.voteAverage,
                        genresPipe = d.genres.joinToString("|") { it.name },
                        posterUrl = TmdbApi.posterUrl(d.posterPath),
                        backdropUrl = TmdbApi.backdropUrl(d.backdropPath),
                        castJson = encodeCast(d.credits?.cast.orEmpty()),
                        trailerYoutubeKey = trailer?.key,
                        trailerTitle = trailer?.name,
                        imdbRating = d.voteAverage.takeIf { it > 0.0 }?.let { String.format(java.util.Locale.US, "%.1f", it) },
                        rottenTomatoesScore = d.voteAverage.takeIf { it > 0.0 }?.let { "${(it * 10).toInt().coerceIn(10, 99)}%" }
                    )
                )
                videoDao.updateManualTmdbMatch(
                    videoId = videoId,
                    mediaType = MediaType.MOVIE.name,
                    tmdbMovieId = d.id,
                    tmdbTvShowId = null,
                    imdbId = d.externalIds?.imdbId,
                    seasonNumber = null,
                    episodeNumber = null,
                    matchedAtMs = System.currentTimeMillis()
                )
            } else {
                val show = tmdbApi.getTvDetails(candidate.tmdbId, apiKey)
                val trailer = show.videos?.bestYoutubeTrailer()
                tmdbCacheDao.upsertShow(
                    TmdbTvShowEntity(
                        tmdbId = show.id,
                        imdbId = show.externalIds?.imdbId,
                        name = show.name,
                        overview = show.overview,
                        firstAirDate = show.firstAirDate,
                        firstAirYear = show.firstAirDate?.take(4)?.toIntOrNull(),
                        voteAverage = show.voteAverage,
                        genresPipe = show.genres.joinToString("|") { it.name },
                        posterUrl = TmdbApi.posterUrl(show.posterPath),
                        backdropUrl = TmdbApi.backdropUrl(show.backdropPath),
                        castJson = encodeCast(show.credits?.cast.orEmpty()),
                        trailerYoutubeKey = trailer?.key,
                        trailerTitle = trailer?.name,
                        imdbRating = show.voteAverage.takeIf { it > 0.0 }?.let { String.format(java.util.Locale.US, "%.1f", it) },
                        rottenTomatoesScore = show.voteAverage.takeIf { it > 0.0 }?.let { "${(it * 10).toInt().coerceIn(10, 99)}%" }
                    )
                )
                val s = existing.seasonNumber ?: 1
                val e = existing.episodeNumber ?: 1
                videoDao.updateManualTmdbMatch(
                    videoId = videoId,
                    mediaType = MediaType.EPISODE.name,
                    tmdbMovieId = null,
                    tmdbTvShowId = show.id,
                    imdbId = show.externalIds?.imdbId,
                    seasonNumber = s,
                    episodeNumber = e,
                    matchedAtMs = System.currentTimeMillis()
                )
            }
        }

    override suspend fun clearTmdbCacheAndRescan() {
        tmdbCacheDao.clearEpisodes()
        tmdbCacheDao.clearMovies()
        tmdbCacheDao.clearShows()
        videoDao.clearTmdbMatches()
        scanLocalLibrary()
    }

    private fun buildHeroItem(
        continueWatching: List<ContinueWatchingItem>,
        movies: List<MovieItem>,
        shows: List<TvShowItem>,
        unmatched: List<LocalVideoItem>
    ): HeroShowcaseItem? {
        continueWatching.firstOrNull()?.let { cw ->
            val matchedMovie = movies.firstOrNull { it.tmdbId == cw.tmdbId }
            val matchedShow = shows.firstOrNull { it.tmdbId == cw.tmdbId }
            val runtimeMin = matchedMovie?.runtimeMinutes
                ?: (cw.video.durationMs / 60_000L).toInt().takeIf { it > 0 }
            return HeroShowcaseItem(
                title = cw.title,
                subtitle = cw.subtitle,
                overview = matchedMovie?.overview ?: matchedShow?.overview.orEmpty(),
                // Dedicated wide backdrop ONLY — never duplicate portrait poster
                backdropUrl = cw.backdropUrl ?: cw.video.localFrameUrl,
                posterUrl = cw.posterUrl,
                rating = cw.tmdbRating,
                year = matchedMovie?.releaseYear ?: matchedShow?.firstAirYear ?: cw.video.parsed.year,
                mediaType = cw.mediaType,
                tmdbId = cw.tmdbId,
                playVideoId = cw.video.id,
                runtimeLabel = formatRuntime(runtimeMin),
                qualityLabel = cw.video.parsed.quality,
                storageLocation = cw.video.storageLocation,
                genres = matchedMovie?.genres ?: matchedShow?.genres.orEmpty()
            )
        }
        movies.maxByOrNull { it.voteAverage }?.let { m ->
            return HeroShowcaseItem(
                title = m.title,
                subtitle = m.genres.take(2).joinToString(", ").ifBlank { m.localVideo.parsed.tagSummary },
                overview = m.overview,
                backdropUrl = m.backdropUrl ?: m.localVideo.localFrameUrl,
                posterUrl = m.posterUrl,
                rating = m.voteAverage,
                year = m.releaseYear,
                mediaType = MediaType.MOVIE,
                tmdbId = m.tmdbId,
                playVideoId = m.localVideo.id,
                runtimeLabel = formatRuntime(m.runtimeMinutes),
                qualityLabel = m.localVideo.parsed.quality,
                storageLocation = m.localVideo.storageLocation,
                genres = m.genres
            )
        }
        shows.maxByOrNull { it.voteAverage }?.let { s ->
            val fallbackVideo = unmatched.firstOrNull()
            return HeroShowcaseItem(
                title = s.name,
                subtitle = s.genres.take(2).joinToString(", "),
                overview = s.overview,
                backdropUrl = s.backdropUrl,
                posterUrl = s.posterUrl,
                rating = s.voteAverage,
                year = s.firstAirYear,
                mediaType = MediaType.EPISODE,
                tmdbId = s.tmdbId,
                playVideoId = fallbackVideo?.id ?: 0L,
                storageLocation = LocalVideoItem.STORAGE_DEVICE,
                genres = s.genres
            )
        }
        unmatched.firstOrNull()?.let { u ->
            val runtimeMin = (u.durationMs / 60_000L).toInt().takeIf { it > 0 }
            return HeroShowcaseItem(
                title = u.displayTitle,
                subtitle = u.parsed.tagSummary.ifBlank { "Local Video" },
                overview = "",
                backdropUrl = u.localFrameUrl,
                posterUrl = null,
                rating = null,
                year = u.parsed.year,
                mediaType = u.mediaType,
                tmdbId = null,
                playVideoId = u.id,
                runtimeLabel = formatRuntime(runtimeMin),
                qualityLabel = u.parsed.quality,
                storageLocation = u.storageLocation
            )
        }
        return null
    }

    private fun is4kOrHdr(video: LocalVideoItem): Boolean {
        val q = video.parsed.quality.orEmpty()
        val f = video.fileName
        return q.contains("2160", true) ||
            q.contains("4K", true) ||
            f.contains("2160p", true) ||
            f.contains("4K", true) ||
            f.contains("HDR", true) ||
            f.contains("DV", false)
    }

    private fun formatRuntime(minutes: Int?): String? {
        if (minutes == null || minutes <= 0) return null
        val h = minutes / 60
        val m = minutes % 60
        return if (h > 0) "${h}h ${m}m" else "${m}m"
    }

    private fun encodeCast(cast: List<com.localcine.player.data.remote.tmdb.TmdbCastDto>): String {
        val trimmed = cast.take(12).map {
            CachedCastDto(
                id = it.id,
                name = it.name,
                character = it.character,
                profilePath = TmdbApi.profileUrl(it.profilePath)
            )
        }
        return json.encodeToString(trimmed)
    }

    private fun decodeCast(raw: String): List<CastMember> {
        return runCatching {
            json.decodeFromString<List<CachedCastDto>>(raw).map {
                CastMember(id = it.id, name = it.name, character = it.character, profilePath = it.profilePath)
            }
        }.getOrDefault(emptyList())
    }

    private fun TmdbMovieEntity.toMovieItem(video: LocalVideoItem): MovieItem {
        return MovieItem(
            tmdbId = tmdbId,
            imdbId = imdbId,
            title = title,
            overview = overview,
            releaseDate = releaseDate,
            releaseYear = releaseYear,
            runtimeMinutes = runtimeMinutes,
            voteAverage = voteAverage,
            genres = genresPipe.split('|').filter { it.isNotBlank() },
            posterUrl = posterUrl,
            backdropUrl = backdropUrl ?: video.localFrameUrl,
            cast = decodeCast(castJson),
            localVideo = video,
            trailerYoutubeKey = trailerYoutubeKey,
            trailerTitle = trailerTitle,
            imdbRating = imdbRating,
            rottenTomatoesScore = rottenTomatoesScore
        )
    }

    private fun TmdbTvShowEntity.toTvShowItem(videos: List<LocalVideoEntity>): TvShowItem {
        val seasons = videos.groupBy { it.seasonNumber ?: 1 }
            .toSortedMap()
            .map { (seasonNum, eps) ->
                SeasonSummary(
                    seasonNumber = seasonNum,
                    episodeCount = eps.size,
                    watchedCount = eps.count { it.isWatchedTrakt }
                )
            }
        val firstFrame = videos.firstNotNullOfOrNull { it.localFramePath }?.let { "file://$it" }
        return TvShowItem(
            tmdbId = tmdbId,
            imdbId = imdbId,
            name = name,
            overview = overview,
            firstAirDate = firstAirDate,
            firstAirYear = firstAirYear,
            voteAverage = voteAverage,
            genres = genresPipe.split('|').filter { it.isNotBlank() },
            posterUrl = posterUrl,
            backdropUrl = backdropUrl ?: firstFrame,
            cast = decodeCast(castJson),
            availableEpisodeCount = videos.size,
            watchedEpisodeCount = videos.count { it.isWatchedTrakt },
            seasons = seasons,
            trailerYoutubeKey = trailerYoutubeKey,
            trailerTitle = trailerTitle,
            imdbRating = imdbRating,
            rottenTomatoesScore = rottenTomatoesScore
        )
    }

    private fun LocalVideoEntity.toDomain(): LocalVideoItem {
        val type = if (mediaType == MediaType.EPISODE.name) MediaType.EPISODE else MediaType.MOVIE
        return LocalVideoItem(
            id = id,
            uri = uri,
            filePath = filePath,
            fileName = fileName,
            fileSizeBytes = fileSizeBytes,
            openSubtitlesHash = openSubtitlesHash,
            durationMs = durationMs,
            lastPositionMs = lastPositionMs,
            parsed = ParsedFilename(
                originalFilename = fileName,
                title = parsedTitle,
                year = parsedYear,
                mediaType = type,
                season = seasonNumber,
                episode = episodeNumber,
                endEpisode = endEpisodeNumber,
                quality = qualityTag,
                source = sourceTag,
                videoCodec = videoCodecTag,
                audioCodec = audioCodecTag,
                releaseGroup = releaseGroup
            ),
            mediaType = type,
            tmdbMovieId = tmdbMovieId,
            tmdbTvShowId = tmdbTvShowId,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber,
            imdbId = imdbId,
            isWatchedTrakt = isWatchedTrakt,
            dateAddedSec = dateAddedSec,
            lastPlayedAtMs = lastPlayedAtMs,
            folderName = folderName,
            storageLocation = storageLocation,
            localFramePath = localFramePath,
            isHiddenFromLibrary = isHiddenFromLibrary
        )
    }
}
