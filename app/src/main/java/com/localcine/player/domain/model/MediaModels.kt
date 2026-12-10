package com.localcine.player.domain.model

/**
 * Classification of a local video file inferred from filename/folder heuristics and TMDb matching.
 */
enum class MediaType {
    MOVIE,
    EPISODE
}

/**
 * Structured metadata extracted purely from a local video filename and optional parent folder name.
 */
data class ParsedFilename(
    val originalFilename: String,
    val title: String,
    val year: Int? = null,
    val mediaType: MediaType = MediaType.MOVIE,
    val season: Int? = null,
    val episode: Int? = null,
    val endEpisode: Int? = null,
    val quality: String? = null,
    val source: String? = null,
    val videoCodec: String? = null,
    val audioCodec: String? = null,
    val releaseGroup: String? = null
) {
    val tagSummary: String
        get() = listOfNotNull(quality, source, videoCodec).joinToString(" • ")
}

data class CastMember(
    val id: Long,
    val name: String,
    val character: String,
    val profilePath: String?
)

data class LocalVideoItem(
    val id: Long,
    val uri: String,
    val filePath: String?,
    val fileName: String,
    val fileSizeBytes: Long,
    val openSubtitlesHash: String?,
    val durationMs: Long,
    val lastPositionMs: Long,
    val parsed: ParsedFilename,
    val mediaType: MediaType,
    val tmdbMovieId: Long?,
    val tmdbTvShowId: Long?,
    val seasonNumber: Int?,
    val episodeNumber: Int?,
    val imdbId: String?,
    val isWatchedTrakt: Boolean,
    val dateAddedSec: Long,
    val lastPlayedAtMs: Long?,
    val folderName: String? = null,
    val storageLocation: String = STORAGE_DEVICE,
    val localFramePath: String? = null,
    val isHiddenFromLibrary: Boolean = false
) {
    val isSdCard: Boolean get() = storageLocation == STORAGE_SD

    val localFrameUrl: String?
        get() = localFramePath?.let { "file://$it" }

    val remainingMs: Long get() = (durationMs - lastPositionMs).coerceAtLeast(0L)

    companion object {
        const val STORAGE_DEVICE = "On Device"
        const val STORAGE_SD = "SD Card"
    }

    val progressFraction: Float
        get() = if (durationMs > 0L) (lastPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val displayTitle: String
        get() = parsed.title
}

data class MovieItem(
    val tmdbId: Long,
    val imdbId: String?,
    val title: String,
    val overview: String,
    val releaseDate: String?,
    val releaseYear: Int?,
    val runtimeMinutes: Int?,
    val voteAverage: Double,
    val genres: List<String>,
    val posterUrl: String?,
    val backdropUrl: String?,
    val cast: List<CastMember>,
    val localVideo: LocalVideoItem,
    val trailerYoutubeKey: String? = null,
    val trailerTitle: String? = null,
    val imdbRating: String? = null,
    val rottenTomatoesScore: String? = null
)

data class TvShowItem(
    val tmdbId: Long,
    val imdbId: String?,
    val name: String,
    val overview: String,
    val firstAirDate: String?,
    val firstAirYear: Int?,
    val voteAverage: Double,
    val genres: List<String>,
    val posterUrl: String?,
    val backdropUrl: String?,
    val cast: List<CastMember>,
    val availableEpisodeCount: Int,
    val watchedEpisodeCount: Int,
    val seasons: List<SeasonSummary> = emptyList(),
    val trailerYoutubeKey: String? = null,
    val trailerTitle: String? = null,
    val imdbRating: String? = null,
    val rottenTomatoesScore: String? = null
)

data class TmdbManualSearchCandidate(
    val tmdbId: Long,
    val title: String,
    val year: Int?,
    val mediaType: MediaType,
    val posterUrl: String?,
    val voteAverage: Double
)

data class SeasonSummary(
    val seasonNumber: Int,
    val episodeCount: Int,
    val watchedCount: Int
)

data class EpisodeItem(
    val showTmdbId: Long,
    val showTitle: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val title: String,
    val overview: String,
    val airDate: String?,
    val runtimeMinutes: Int?,
    val stillUrl: String?,
    val voteAverage: Double,
    val localVideo: LocalVideoItem?
)

data class ContinueWatchingItem(
    val video: LocalVideoItem,
    val title: String,
    val subtitle: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val tmdbRating: Double?,
    val tmdbId: Long?,
    val mediaType: MediaType
)

data class HomeFeed(
    val heroItem: HeroShowcaseItem?,
    val continueWatching: List<ContinueWatchingItem>,
    val movies: List<MovieItem>,
    val tvShows: List<TvShowItem>,
    val unmatchedVideos: List<LocalVideoItem>
)

data class ScanState(
    val isScanning: Boolean = false,
    val isEnrichingMetadata: Boolean = false,
    val discoveredCount: Int = 0,
    val totalBytesIndexed: Long = 0L,
    val lastScannedAtMs: Long? = null,
    val errorMessage: String? = null
)

enum class LibraryItemKind { MOVIE, SHOW }

/** Unified library entry: TMDb-matched OR purely local (unmatched) so every file appears immediately. */
data class LibraryGridItem(
    val key: String,
    val kind: LibraryItemKind,
    val title: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val rating: Double?,
    val year: Int?,
    val tmdbId: Long?,
    val primaryVideoId: Long,
    val videoIds: List<Long>,
    val dateAddedSec: Long,
    val isWatched: Boolean,
    val is4kHdr: Boolean,
    val storageLocation: String,
    val episodeCount: Int = 0,
    val genres: List<String> = emptyList()
)

data class LocalFolderGroup(
    val key: String,
    val folderName: String,
    val storageLocation: String,
    val pathDisplay: String,
    val videoCount: Int,
    val totalBytes: Long,
    val videoIds: List<Long>
)

data class LibraryCatalog(
    val items: List<LibraryGridItem> = emptyList(),
    val folders: List<LocalFolderGroup> = emptyList(),
    val totalVideos: Int = 0,
    val totalBytes: Long = 0L
)

data class HeroShowcaseItem(
    val title: String,
    val subtitle: String,
    val overview: String,
    val backdropUrl: String?,
    val posterUrl: String?,
    val rating: Double?,
    val year: Int?,
    val mediaType: MediaType,
    val tmdbId: Long?,
    val playVideoId: Long,
    val runtimeLabel: String? = null,
    val qualityLabel: String? = null,
    val storageLocation: String = LocalVideoItem.STORAGE_DEVICE,
    val genres: List<String> = emptyList()
)
