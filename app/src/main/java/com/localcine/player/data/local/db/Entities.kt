package com.localcine.player.data.local.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "local_videos",
    indices = [
        Index(value = ["uri"], unique = true),
        Index(value = ["tmdbMovieId"]),
        Index(value = ["tmdbTvShowId", "seasonNumber", "episodeNumber"])
    ]
)
data class LocalVideoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val uri: String,
    val filePath: String? = null,
    val fileName: String,
    val fileSizeBytes: Long,
    val openSubtitlesHash: String? = null,
    val durationMs: Long = 0L,
    val lastPositionMs: Long = 0L,
    val parsedTitle: String,
    val parsedYear: Int? = null,
    val mediaType: String, // "MOVIE" | "EPISODE"
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val endEpisodeNumber: Int? = null,
    val qualityTag: String? = null,
    val sourceTag: String? = null,
    val videoCodecTag: String? = null,
    val audioCodecTag: String? = null,
    val releaseGroup: String? = null,
    val tmdbMovieId: Long? = null,
    val tmdbTvShowId: Long? = null,
    val imdbId: String? = null,
    val isWatchedTrakt: Boolean = false,
    val dateAddedSec: Long = 0L,
    val lastPlayedAtMs: Long? = null,
    val tmdbMatchedAtMs: Long? = null,
    val folderName: String? = null,
    val storageLocation: String = "On Device",
    val localFramePath: String? = null,
    val isHiddenFromLibrary: Boolean = false,
    val manualMatchLocked: Boolean = false
)

@Entity(tableName = "tmdb_movies")
data class TmdbMovieEntity(
    @PrimaryKey val tmdbId: Long,
    val imdbId: String? = null,
    val title: String,
    val overview: String,
    val releaseDate: String? = null,
    val releaseYear: Int? = null,
    val runtimeMinutes: Int? = null,
    val voteAverage: Double = 0.0,
    val genresPipe: String = "",
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val castJson: String = "[]",
    val trailerYoutubeKey: String? = null,
    val trailerTitle: String? = null,
    val imdbRating: String? = null,
    val rottenTomatoesScore: String? = null,
    val cachedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "tmdb_tv_shows")
data class TmdbTvShowEntity(
    @PrimaryKey val tmdbId: Long,
    val imdbId: String? = null,
    val name: String,
    val overview: String,
    val firstAirDate: String? = null,
    val firstAirYear: Int? = null,
    val voteAverage: Double = 0.0,
    val genresPipe: String = "",
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val castJson: String = "[]",
    val trailerYoutubeKey: String? = null,
    val trailerTitle: String? = null,
    val imdbRating: String? = null,
    val rottenTomatoesScore: String? = null,
    val cachedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "tmdb_episodes",
    primaryKeys = ["showTmdbId", "seasonNumber", "episodeNumber"]
)
data class TmdbEpisodeEntity(
    val showTmdbId: Long,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val episodeTmdbId: Long? = null,
    val title: String,
    val overview: String,
    val airDate: String? = null,
    val runtimeMinutes: Int? = null,
    val stillUrl: String? = null,
    val voteAverage: Double = 0.0,
    val cachedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "local_subtitles",
    indices = [
        Index(value = ["videoId"]),
        Index(value = ["videoId", "filePath"], unique = true)
    ]
)
data class LocalSubtitleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val videoId: Long,
    val filePath: String,
    val originalBackupPath: String? = null,
    val languageCode: String,
    val label: String,
    val source: String,
    val format: String = "srt",
    val offsetMs: Long = 0L,
    val isAiSynced: Boolean = false,
    val isActive: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "trakt_pending_scrobbles",
    indices = [Index(value = ["syncStatus", "createdAtMs"])]
)
data class TraktPendingScrobbleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val videoId: Long,
    val mediaType: String, // "MOVIE" | "EPISODE"
    val tmdbId: Long?,
    val imdbId: String?,
    val title: String,
    val year: Int?,
    val seasonNumber: Int?,
    val episodeNumber: Int?,
    val progressPercent: Float,
    val action: String, // "start" | "pause" | "stop"
    val markWatched: Boolean,
    val watchedAtIso: String,
    val syncStatus: String = "PENDING", // "PENDING" | "SYNCED" | "FAILED"
    val retryCount: Int = 0,
    val lastError: String? = null,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "skip_segments",
    indices = [
        Index(value = ["videoId"]),
        Index(value = ["tmdbId", "seasonNumber", "episodeNumber"])
    ]
)
data class SkipSegmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val videoId: Long,
    val tmdbId: Long? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val type: String, // "INTRO" | "CREDITS" | "RECAP"
    val startMs: Long,
    val endMs: Long,
    val source: String,
    val confidence: Float = 1.0f,
    val cachedAtMs: Long = System.currentTimeMillis()
)
